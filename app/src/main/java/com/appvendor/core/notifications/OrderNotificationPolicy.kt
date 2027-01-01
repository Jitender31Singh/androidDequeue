package com.appvendor.core.notifications

import com.appvendor.feature_auth.domain.model.AppRolePolicy
import com.appvendor.feature_workflow.domain.model.WorkflowMode
import com.appvendor.feature_workflow.domain.model.WorkflowStatus

data class OrderNotificationDecision(
    val title: String,
    val body: String,
    val soundType: NotificationSoundType,
    val dedupKey: String
)

object OrderNotificationPolicy {

    private val TERMINAL_STATUSES = setOf("COMPLETED", "CANCELLED")
    private val KNOWN_STATUSES = setOf(
        "PENDING", "ACCEPTED", "PREPARING", "READY", "COMPLETED", "CANCELLED", "IN_PROGRESS"
    )

    private fun cleanValue(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

    private fun normalizeStatusToken(value: String): String =
        value.trim().uppercase().replace(' ', '_').replace('-', '_')

    private fun inferStatusFromEvent(type: String, eventType: String): String {
        for (candidate in listOf(eventType, type)) {
            val cleaned = cleanValue(candidate) ?: continue
            val upper = normalizeStatusToken(cleaned)
            when {
                upper == "NEW_ORDER" || upper == "ORDER_CREATED" || upper == "ORDER_PLACED" -> return "PENDING"
                upper in KNOWN_STATUSES -> return upper
                upper.startsWith("ORDER_") -> {
                    val stripped = upper.removePrefix("ORDER_")
                    if (stripped in KNOWN_STATUSES) return stripped
                }
            }
        }
        return ""
    }

    /**
     * Checks whether an order status event is visible to the current staff member
     * using the same DEFAULT / CUSTOM visibility rules as ActiveOrdersViewModel,
     * OrderDetailViewModel, and DashboardScreen.
     */
    fun isOrderVisible(
        workflowMode: WorkflowMode,
        workflowStatuses: List<WorkflowStatus>,
        orderVisibilityStatuses: Set<String>,
        userRoleIds: Set<String>,
        status: String?,
        customStatusId: String?
    ): Boolean {
        val normalizedStatus = cleanValue(status)?.let(::normalizeStatusToken).orEmpty()
        val normalizedCustomId = cleanValue(customStatusId)

        return if (workflowMode == WorkflowMode.CUSTOM) {
            if (normalizedCustomId != null) {
                val workflowStatus = workflowStatuses.find { it.id.equals(normalizedCustomId, ignoreCase = true) } ?: return true
                if (workflowStatus.visibleToRoleIds.isEmpty()) true
                else workflowStatus.visibleToRoleIds.any { it in userRoleIds }
            } else if (normalizedStatus.isNotEmpty()) {
                // Fallback when a CUSTOM mode event omits customStatusId:
                // evaluate workflow statuses mapped to that systemBucket (e.g. PENDING, IN_PROGRESS).
                val matchingStatuses = workflowStatuses.filter {
                    normalizeStatusToken(it.systemBucket) == normalizedStatus
                }
                if (matchingStatuses.isEmpty()) {
                    true
                } else {
                    matchingStatuses.any { ws ->
                        ws.visibleToRoleIds.isEmpty() || ws.visibleToRoleIds.any { it in userRoleIds }
                    }
                }
            } else {
                true
            }
        } else {
            if (orderVisibilityStatuses.isEmpty()) {
                true
            } else {
                orderVisibilityStatuses.any { normalizeStatusToken(it) == normalizedStatus }
            }
        }
    }

    /**
     * Evaluates an incoming order event (from FCM or WebSocket) and returns the notification
     * to display, or `null` if it should be suppressed due to order visibility rules.
     */
    fun resolveOrderNotification(
        workflowMode: WorkflowMode,
        workflowStatuses: List<WorkflowStatus>,
        orderVisibilityStatuses: Set<String>,
        userRoles: Set<String>,
        userRoleIds: Set<String>,
        type: String,
        eventType: String,
        orderId: String?,
        queueNumber: String,
        status: String?,
        customStatusId: String?,
        customStatusLabel: String? = null
    ): OrderNotificationDecision? {
        val rawStatus = cleanValue(status).orEmpty()
        val effectiveStatus = rawStatus.ifEmpty { inferStatusFromEvent(type, eventType) }
        val normalizedCustomId = cleanValue(customStatusId)

        if (!isOrderVisible(
                workflowMode = workflowMode,
                workflowStatuses = workflowStatuses,
                orderVisibilityStatuses = orderVisibilityStatuses,
                userRoleIds = userRoleIds,
                status = effectiveStatus,
                customStatusId = normalizedCustomId
            )
        ) {
            return null
        }

        val matchedCustomStatus = if (workflowMode == WorkflowMode.CUSTOM && normalizedCustomId != null) {
            workflowStatuses.find { it.id.equals(normalizedCustomId, ignoreCase = true) }
        } else {
            null
        }

        val isPending = effectiveStatus.equals("PENDING", ignoreCase = true) ||
            matchedCustomStatus?.systemBucket.equals("PENDING", ignoreCase = true)

        val isKitchen = AppRolePolicy.isKitchen(userRoles)
        if (workflowMode == WorkflowMode.DEFAULT &&
            isKitchen &&
            isPending &&
            orderVisibilityStatuses.isEmpty()
        ) {
            return null
        }

        val isTerminal = if (matchedCustomStatus != null) {
            matchedCustomStatus.terminal ||
                matchedCustomStatus.systemBucket.uppercase() in TERMINAL_STATUSES
        } else {
            effectiveStatus.uppercase() in TERMINAL_STATUSES
        }

        val isKitchenAlert = isKitchen && !isPending && !isTerminal &&
            (effectiveStatus.isNotEmpty() || normalizedCustomId != null)

        val displayStatus = customStatusLabel?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: matchedCustomStatus?.label?.takeIf { it.isNotBlank() }
            ?: effectiveStatus

        val orderRef = if (queueNumber.isNotBlank()) "Order $queueNumber" else "An order"

        val title: String
        val body: String
        val soundType: NotificationSoundType

        when {
            isPending -> {
                title = "New Order"
                body = if (queueNumber.isNotBlank()) {
                    "You have received a new pending order (Order $queueNumber)."
                } else {
                    "You have received a new pending order."
                }
                soundType = NotificationSoundType.NEW_ORDER
            }
            isKitchenAlert -> {
                title = "Kitchen Order Alert"
                body = if (displayStatus.isNotBlank()) {
                    "$orderRef is ready for preparation ($displayStatus)."
                } else {
                    "$orderRef is ready for preparation."
                }
                soundType = NotificationSoundType.NEW_ORDER
            }
            else -> {
                title = "Order Update"
                body = if (displayStatus.isNotBlank()) {
                    "$orderRef is now $displayStatus!"
                } else {
                    "An order status has been updated."
                }
                soundType = NotificationSoundType.NONE
            }
        }

        val statusKey = normalizedCustomId ?: effectiveStatus.uppercase()
        val dedupKey = "ORDER:${orderId ?: queueNumber}:$statusKey"

        return OrderNotificationDecision(
            title = title,
            body = body,
            soundType = soundType,
            dedupKey = dedupKey
        )
    }
}
