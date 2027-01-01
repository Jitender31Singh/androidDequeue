package com.appvendor

import android.util.Log
import com.appvendor.core.datastore.UserPreferences
import com.appvendor.core.notifications.NotificationHelper
import com.appvendor.core.notifications.NotificationSoundType
import com.appvendor.core.notifications.OrderNotificationPolicy
import com.appvendor.feature_workflow.domain.WorkflowStateLoader
import com.appvendor.feature_workflow.domain.cache.WorkflowCache
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@AndroidEntryPoint
class DeQueueFirebaseService : FirebaseMessagingService() {

    @Inject
    lateinit var notificationHelper: NotificationHelper

    @Inject
    lateinit var userPreferences: UserPreferences

    @Inject
    lateinit var workflowCache: WorkflowCache

    @Inject
    lateinit var workflowStateLoader: WorkflowStateLoader

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // TODO: Send this new token to your backend if it refreshes while logged in
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        // Extract the data payload sent from our Spring Boot backend
        val data = message.data
        if (data.isNotEmpty()) {
            fun firstValue(vararg keys: String): String? =
                keys.firstNotNullOfOrNull { key ->
                    data[key]?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                }

            val type = firstValue("type") ?: "ORDER_UPDATE"
            val eventType = firstValue("eventType") ?: ""
            val orderId = firstValue("orderId", "id")
            val status = firstValue("status", "orderStatus", "newStatus", "toStatus", "currentStatus", "updatedStatus") ?: ""
            val queueNumber = firstValue("queueNumber", "orderNumber") ?: ""
            val tableNumber = firstValue("tableNumber", "tableName") ?: ""

            when (type) {
                "WAITER_CALLED" -> {
                    val title = "Waiter Called"
                    val body = buildString {
                        if (tableNumber.isNotBlank()) append("Table $tableNumber") else append("A table")
                        if (queueNumber.isNotBlank()) append(" (Order #$queueNumber)")
                        append(" is calling a waiter!")
                    }
                    val dedupKey = "WAITER_CALLED:${orderId ?: ""}:$tableNumber:$queueNumber"
                    notificationHelper.notifyEvent(
                        dedupKey = dedupKey,
                        notificationId = dedupKey.hashCode(),
                        title = title,
                        body = body,
                        orderId = orderId,
                        soundType = NotificationSoundType.WAITER_CALL
                    )
                }
                "ORDER_SESSION_UPDATE" -> {
                    if (eventType == "BILL_REQUESTED") {
                        val billNumber = data["billNumber"] ?: ""
                        val dueAmount = data["dueAmount"] ?: ""
                        val title = "Bill Requested"
                        val body = "Bill${if (billNumber.isNotBlank()) " #$billNumber" else ""} requested" +
                            if (dueAmount.isNotBlank()) " (Due: ₹$dueAmount)" else ""
                        val dedupKey = "BILL_REQUESTED:${orderId ?: ""}:$billNumber"
                        notificationHelper.notifyEvent(
                            dedupKey = dedupKey,
                            notificationId = dedupKey.hashCode(),
                            title = title,
                            body = body,
                            orderId = orderId,
                            soundType = NotificationSoundType.NONE
                        )
                    }
                }
                else -> {
                    val customStatusId = firstValue(
                        "customStatusId", "customToStatusId", "newCustomStatusId", "toCustomStatusId", "statusId", "toStatusId"
                    )
                    val customStatusLabel = firstValue(
                        "customStatusLabel", "customToStatusLabel", "newCustomStatusLabel", "toCustomStatusLabel"
                    )

                    val (roles, roleIds, visibilityStatuses) = runBlocking {
                        if (workflowCache.workflow == null) {
                            val mode = userPreferences.workflowMode.firstOrNull() ?: "DEFAULT"
                            val json = userPreferences.workflowJson.firstOrNull()
                            workflowStateLoader.loadFromPersistedData(mode, json)
                        }
                        Triple(
                            userPreferences.userRoles.firstOrNull() ?: emptySet(),
                            userPreferences.userRoleIds.firstOrNull() ?: emptySet(),
                            userPreferences.orderVisibilityStatuses.firstOrNull() ?: emptySet()
                        )
                    }

                    val decision = OrderNotificationPolicy.resolveOrderNotification(
                        workflowMode = workflowCache.mode,
                        workflowStatuses = workflowCache.sortedStatuses,
                        orderVisibilityStatuses = visibilityStatuses,
                        userRoles = roles,
                        userRoleIds = roleIds,
                        type = type,
                        eventType = eventType,
                        orderId = orderId,
                        queueNumber = queueNumber,
                        status = status,
                        customStatusId = customStatusId,
                        customStatusLabel = customStatusLabel
                    )

                    Log.i(
                        "OrderNotify",
                        "FCM data=$data mode=${workflowCache.mode} roles=$roles roleIds=$roleIds " +
                            "visibility=$visibilityStatuses resolvedStatus='$status' customStatusId=$customStatusId " +
                            "-> ${decision?.let { "${it.title} (${it.soundType})" } ?: "SUPPRESSED"}"
                    )

                    if (decision == null) return

                    notificationHelper.notifyEvent(
                        dedupKey = decision.dedupKey,
                        notificationId = (orderId ?: decision.dedupKey).hashCode(),
                        title = decision.title,
                        body = decision.body,
                        orderId = orderId,
                        soundType = decision.soundType
                    )
                }
            }
        }
    }
}
