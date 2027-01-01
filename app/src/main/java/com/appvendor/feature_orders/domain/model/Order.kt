package com.appvendor.feature_orders.domain.model

data class AllowedNextStatus(
    val id: String,
    val label: String,
    val color: String,
    val systemBucket: String,
    val terminal: Boolean,
    val actionLabel: String?,
    val actionColor: String?
)

data class Order(
    val id: String,
    val queueNumber: String,
    val status: OrderStatus,       // system bucket: PENDING / IN_PROGRESS / COMPLETED / CANCELLED
    // Custom workflow fields (null in DEFAULT mode)
    val customStatusId: String?,
    val customStatusLabel: String?,
    val customStatusColor: String?,
    val allowedNextStatuses: List<AllowedNextStatus> = emptyList(),
    val totalAmount: Double,
    val customerNote: String?,
    val tableId: String? = null,
    val tableNumber: String? = null,
    val tableName: String? = null,
    val section: String? = null,
    val orderType: String? = null,
    val items: List<OrderItem>,
    val metadata: Map<String, String>?,
    val customFields: Map<String, String>?,
    val couponCode: String?,
    val couponDiscount: Double?,
    val taxName: String?,
    val taxAmount: Double?,
    val serviceChargeName: String?,
    val serviceChargeAmount: Double?,
    val statusHistory: List<StatusHistoryEntry>,
    val paymentSource: String?,
    val paymentStatus: String?,
    val paymentMethod: String?,
    val feedbackRating: Int? = null,
    val feedbackComment: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val completedAt: String?,
    val estimatedReadyTime: String?
)

data class SelectedOption(
    val id: String,
    val name: String,
    val additionalPrice: Double
)

data class SelectedCustomization(
    val customizationId: String,
    val name: String,
    val selectedOptions: List<SelectedOption>
)

data class OrderItem(
    val menuItemId: String,
    val menuItemName: String,
    val quantity: Int,
    val unitPrice: Double,
    val totalPrice: Double,
    val specialInstructions: String?,
    val selectedCustomizations: List<SelectedCustomization> = emptyList()
)

data class StatusHistoryEntry(
    val fromStatus: String?,
    val toStatus: String?,
    val customFromStatusId: String?,
    val customToStatusId: String?,
    val customToStatusLabel: String?,
    val changedByName: String?,
    val changedAt: String,
    val note: String?
)

data class OrderSummary(
    val id: String,
    val queueNumber: String,
    val totalAmount: Double,
    val status: OrderStatus,       // system bucket
    // Custom workflow fields (null in DEFAULT mode)
    val customStatusId: String?,
    val customStatusLabel: String?,
    val customStatusColor: String?,
    val allowedNextStatuses: List<AllowedNextStatus> = emptyList(),
    val itemCount: Int,
    val items: List<OrderItem> = emptyList(),
    val customerNote: String? = null,
    val tableId: String? = null,
    val tableNumber: String? = null,
    val tableName: String? = null,
    val section: String? = null,
    val orderType: String? = null,
    val metadata: Map<String, String>?,
    val customFields: Map<String, String>?,
    val paymentSource: String?,
    val paymentStatus: String?,
    val paymentMethod: String? = null,
    val feedbackRating: Int? = null,
    val feedbackComment: String? = null,
    val createdAt: String
)

/**
 * System-level order status (maps to systemBucket in CUSTOM mode).
 * In DEFAULT mode, this IS the order status.
 * In CUSTOM mode, this is a coarse grouping; use customStatusId for specifics.
 */
enum class OrderStatus {
    PENDING, ACCEPTED, PREPARING, READY, COMPLETED, CANCELLED,
    // CUSTOM mode system buckets (API returns IN_PROGRESS for ACCEPTED/PREPARING/READY equivalent)
    IN_PROGRESS;

    /** DEFAULT mode only: next status in the pipeline */
    fun nextStatus(): OrderStatus? = when (this) {
        PENDING -> ACCEPTED
        ACCEPTED -> PREPARING
        PREPARING -> READY
        READY -> COMPLETED
        else -> null
    }

    /** DEFAULT mode only: action button label */
    fun actionLabel(): String = when (this) {
        PENDING -> "Accept"
        ACCEPTED -> "Start Preparing"
        PREPARING -> "Mark Ready"
        READY -> "Mark Completed"
        else -> ""
    }

    /** DEFAULT mode only: action API path segment */
    fun actionEndpoint(): String? = when (this) {
        PENDING -> "accept"
        ACCEPTED -> "prepare"
        PREPARING -> "ready"
        READY -> "complete"
        else -> null
    }

    /** DEFAULT mode only: required permission for this action */
    fun requiredPermission(): String? = when (this) {
        PENDING -> "order.accept"
        ACCEPTED -> "order.prepare"
        PREPARING -> "order.ready"
        READY -> "order.complete"
        else -> null
    }

    fun displayLabel(): String = when (this) {
        PENDING -> "Pending"
        ACCEPTED -> "Accepted"
        PREPARING -> "Preparing"
        READY -> "Ready"
        COMPLETED -> "Completed"
        CANCELLED -> "Cancelled"
        IN_PROGRESS -> "In Progress"
    }

    /** True if no further transitions are possible in DEFAULT mode */
    val isTerminal: Boolean get() = this == COMPLETED || this == CANCELLED
}
