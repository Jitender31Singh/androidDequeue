package com.appvendor.feature_orders.data.remote.dto

// ── Responses ─────────────────────────────────────────────────────────────────

data class SelectedOptionDto(
    val id: String = "",
    val name: String = "",
    val additionalPrice: Double = 0.0
)

data class SelectedCustomizationDto(
    val customizationId: String = "",
    val name: String = "",
    val selectedOptions: List<SelectedOptionDto> = emptyList()
)

data class OrderItemDto(
    val menuItemId: String = "",
    val menuItemName: String = "",
    val quantity: Int = 0,
    val unitPrice: Double = 0.0,
    val totalPrice: Double = 0.0,
    val specialInstructions: String? = null,
    val selectedCustomizations: List<SelectedCustomizationDto>? = emptyList()
)

data class StatusHistoryEntryDto(
    val fromStatus: String? = null,
    val toStatus: String? = null,
    val customFromStatusId: String? = null,
    val customToStatusId: String? = null,
    val customToStatusLabel: String? = null,
    val changedBy: String? = null,
    val changedByName: String? = null,
    val changedAt: String = "",
    val note: String? = null
)

data class AllowedNextStatusDto(
    val id: String = "",
    val label: String = "",
    val color: String = "#3B82F6",
    val systemBucket: String = "IN_PROGRESS",
    val terminal: Boolean = false,
    val actionLabel: String? = null,
    val actionColor: String? = null
)

data class OrderResponseDto(
    val id: String = "",
    val queueNumber: String = "",
    val status: String = "",
    // Custom workflow fields
    val customStatusId: String? = null,
    val customStatusLabel: String? = null,
    val customStatusColor: String? = null,
    val allowedNextStatuses: List<AllowedNextStatusDto>? = null,
    val totalAmount: Double = 0.0,
    val customerNote: String? = null,
    val tableId: String? = null,
    val tableNumber: String? = null,
    val tableName: String? = null,
    val section: String? = null,
    val orderType: String? = null,
    val items: List<OrderItemDto> = emptyList(),
    val metadata: Map<String, String>? = null,
    val customFields: Map<String, String>? = null,
    val couponCode: String? = null,
    val couponDiscount: Double? = null,
    val taxName: String? = null,
    val taxAmount: Double? = null,
    val serviceChargeName: String? = null,
    val serviceChargeAmount: Double? = null,
    val statusHistory: List<StatusHistoryEntryDto>? = null,
    val paymentSource: String? = null,
    val paymentStatus: String? = null,
    val paymentMethod: String? = null,
    val feedbackRating: Int? = null,
    val feedbackComment: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
    val completedAt: String? = null,
    val estimatedReadyTime: String? = null
)

data class OrderSummaryDto(
    val id: String = "",
    val queueNumber: String = "",
    val totalAmount: Double = 0.0,
    val status: String = "",
    val itemCount: Int = 0,
    val items: List<OrderItemDto>? = null,
    val metadata: Map<String, String>? = null,
    val customFields: Map<String, String>? = null,
    val customerNote: String? = null,
    val tableId: String? = null,
    val tableNumber: String? = null,
    val tableName: String? = null,
    val section: String? = null,
    val orderType: String? = null,
    // Custom workflow fields
    val customStatusId: String? = null,
    val customStatusLabel: String? = null,
    val customStatusColor: String? = null,
    val allowedNextStatuses: List<AllowedNextStatusDto>? = null,
    val paymentSource: String? = null,
    val paymentStatus: String? = null,
    val paymentMethod: String? = null,
    val feedbackRating: Int? = null,
    val feedbackComment: String? = null,
    val createdAt: String = "",
    val completedAt: String? = null,
    val estimatedReadyTime: String? = null
)

data class PageResponseDto<T>(
    val content: List<T> = emptyList(),
    val totalElements: Long = 0,
    val totalPages: Int = 0,
    val number: Int = 0,
    val last: Boolean = true
)

// ── Requests ──────────────────────────────────────────────────────────────────

/** Used by CUSTOM mode: PATCH /orders/{id}/status */
data class UpdateCustomStatusRequest(
    val customStatusId: String,
    val note: String? = null
)

/** Legacy — kept for any remaining DEFAULT mode status update calls (not currently used in API endpoints) */
data class UpdateOrderStatusRequest(
    val status: String,
    val note: String? = null
)
