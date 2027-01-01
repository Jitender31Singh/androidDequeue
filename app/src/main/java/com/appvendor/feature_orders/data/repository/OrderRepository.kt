package com.appvendor.feature_orders.data.repository

import com.appvendor.core.network.ApiResult
import com.appvendor.core.network.safeApiCall
import com.appvendor.feature_orders.data.remote.OrderApiService
import com.appvendor.feature_orders.data.remote.dto.AllowedNextStatusDto
import com.appvendor.feature_orders.data.remote.dto.OrderItemDto
import com.appvendor.feature_orders.data.remote.dto.OrderResponseDto
import com.appvendor.feature_orders.data.remote.dto.OrderSummaryDto
import com.appvendor.feature_orders.data.remote.dto.UpdateCustomStatusRequest
import com.appvendor.feature_orders.domain.model.AllowedNextStatus
import com.appvendor.feature_orders.domain.model.Order
import com.appvendor.feature_orders.domain.model.OrderItem
import com.appvendor.feature_orders.domain.model.OrderStatus
import com.appvendor.feature_orders.domain.model.OrderSummary
import com.appvendor.feature_orders.domain.model.SelectedCustomization
import com.appvendor.feature_orders.domain.model.SelectedOption
import com.appvendor.feature_orders.domain.model.StatusHistoryEntry
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OrderRepository @Inject constructor(
    private val api: OrderApiService
) {

    suspend fun getActiveOrders(): ApiResult<List<OrderSummary>> {
        return when (val result = safeApiCall { api.getActiveOrders() }) {
            is ApiResult.Success ->
                ApiResult.Success(
                    result.data.data?.map { it.toSummary() } ?: emptyList()
                )
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

    suspend fun getOrderHistory(
        status: String? = null,
        startDate: String? = null,
        endDate: String? = null,
        queueNumber: String? = null,
        page: Int = 0
    ): ApiResult<List<OrderSummary>> {
        return when (val result = safeApiCall {
            api.getOrderHistory(status, startDate, endDate, queueNumber, page)
        }) {
            is ApiResult.Success ->
                ApiResult.Success(
                    result.data.data?.content?.map { it.toSummary() } ?: emptyList()
                )
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

    suspend fun getOrderById(id: String): ApiResult<Order> {
        return when (val result = safeApiCall { api.getOrderById(id) }) {
            is ApiResult.Success -> {
                val dto = result.data.data
                if (dto != null) ApiResult.Success(dto.toDomain())
                else ApiResult.Error("Order not found")
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

    // ── CUSTOM Mode ────────────────────────────────────────────────────────────

    /** CUSTOM mode: advance to a specific custom status by slug ID */
    suspend fun updateCustomStatus(orderId: String, customStatusId: String, note: String? = null): ApiResult<Order> {
        return when (val result = safeApiCall {
            api.updateCustomStatus(orderId, UpdateCustomStatusRequest(customStatusId, note))
        }) {
            is ApiResult.Success -> {
                val dto = result.data.data
                if (dto != null) ApiResult.Success(dto.toDomain())
                else ApiResult.Error("No data returned")
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

    // ── DEFAULT Mode ───────────────────────────────────────────────────────────

    suspend fun acceptOrder(orderId: String): ApiResult<Order> =
        actionCall { api.acceptOrder(orderId) }

    suspend fun prepareOrder(orderId: String): ApiResult<Order> =
        actionCall { api.prepareOrder(orderId) }

    suspend fun markReady(orderId: String): ApiResult<Order> =
        actionCall { api.markReady(orderId) }

    suspend fun completeOrder(orderId: String): ApiResult<Order> =
        actionCall { api.completeOrder(orderId) }

    // ── Shared ─────────────────────────────────────────────────────────────────

    /** Cancel is the same endpoint in both modes */
    suspend fun cancelOrder(orderId: String): ApiResult<Order> =
        actionCall { api.cancelOrder(orderId) }

    // ── Helpers ────────────────────────────────────────────────────────────────

    private suspend fun actionCall(block: suspend () -> com.appvendor.core.network.ApiResponse<OrderResponseDto>): ApiResult<Order> {
        return when (val result = safeApiCall { block() }) {
            is ApiResult.Success -> {
                val dto = result.data.data
                if (dto != null) ApiResult.Success(dto.toDomain())
                else ApiResult.Error("No data returned")
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }
}

// ── Mappers ────────────────────────────────────────────────────────────────────

private fun String.toOrderStatus(): OrderStatus {
    return when (this) {
        "CONFIRMED" -> OrderStatus.ACCEPTED
        "IN_PROGRESS" -> OrderStatus.IN_PROGRESS
        else -> runCatching { OrderStatus.valueOf(this) }.getOrDefault(OrderStatus.PENDING)
    }
}

private fun AllowedNextStatusDto.toDomain() = AllowedNextStatus(
    id = id,
    label = label,
    color = color,
    systemBucket = systemBucket,
    terminal = terminal,
    actionLabel = actionLabel,
    actionColor = actionColor
)

private fun OrderItemDto.toDomain() = OrderItem(
    menuItemId = menuItemId,
    menuItemName = menuItemName,
    quantity = quantity,
    unitPrice = unitPrice,
    totalPrice = totalPrice,
    specialInstructions = specialInstructions,
    selectedCustomizations = selectedCustomizations?.map { cust ->
        SelectedCustomization(
            customizationId = cust.customizationId,
            name = cust.name,
            selectedOptions = cust.selectedOptions.map { opt ->
                SelectedOption(
                    id = opt.id,
                    name = opt.name,
                    additionalPrice = opt.additionalPrice
                )
            }
        )
    } ?: emptyList()
)

fun OrderResponseDto.toSummary() = OrderSummary(
    id = id,
    queueNumber = queueNumber,
    totalAmount = totalAmount,
    status = status.toOrderStatus(),
    customStatusId = customStatusId,
    customStatusLabel = customStatusLabel,
    customStatusColor = customStatusColor,
    allowedNextStatuses = allowedNextStatuses?.map { it.toDomain() } ?: emptyList(),
    itemCount = items.sumOf { it.quantity }.takeIf { it > 0 } ?: items.size,
    items = items.map { it.toDomain() },
    customerNote = customerNote,
    tableId = tableId,
    tableNumber = tableNumber,
    tableName = tableName,
    section = section,
    orderType = orderType,
    metadata = metadata,
    customFields = customFields,
    paymentSource = paymentSource,
    paymentStatus = paymentStatus,
    paymentMethod = paymentMethod,
    feedbackRating = feedbackRating,
    feedbackComment = feedbackComment,
    createdAt = createdAt
)

fun OrderSummaryDto.toSummary() = OrderSummary(
    id = id,
    queueNumber = queueNumber,
    totalAmount = totalAmount,
    status = status.toOrderStatus(),
    customStatusId = customStatusId,
    customStatusLabel = customStatusLabel,
    customStatusColor = customStatusColor,
    allowedNextStatuses = allowedNextStatuses?.map { it.toDomain() } ?: emptyList(),
    itemCount = if (itemCount > 0) itemCount else (items?.sumOf { it.quantity } ?: 0),
    items = items?.map { it.toDomain() } ?: emptyList(),
    customerNote = customerNote,
    tableId = tableId,
    tableNumber = tableNumber,
    tableName = tableName,
    section = section,
    orderType = orderType,
    metadata = metadata,
    customFields = customFields,
    paymentSource = paymentSource,
    paymentStatus = paymentStatus,
    paymentMethod = paymentMethod,
    feedbackRating = feedbackRating,
    feedbackComment = feedbackComment,
    createdAt = createdAt
)

fun OrderResponseDto.toDomain() = Order(
    id = id,
    queueNumber = queueNumber,
    status = status.toOrderStatus(),
    customStatusId = customStatusId,
    customStatusLabel = customStatusLabel,
    customStatusColor = customStatusColor,
    allowedNextStatuses = allowedNextStatuses?.map { it.toDomain() } ?: emptyList(),
    totalAmount = totalAmount,
    customerNote = customerNote,
    tableId = tableId,
    tableNumber = tableNumber,
    tableName = tableName,
    section = section,
    orderType = orderType,
    items = items.map { it.toDomain() },
    metadata = metadata,
    customFields = customFields,
    couponCode = couponCode,
    couponDiscount = couponDiscount,
    taxName = taxName,
    taxAmount = taxAmount,
    serviceChargeName = serviceChargeName,
    serviceChargeAmount = serviceChargeAmount,
    statusHistory = statusHistory?.map {
        StatusHistoryEntry(
            fromStatus = it.fromStatus,
            toStatus = it.toStatus,
            customFromStatusId = it.customFromStatusId,
            customToStatusId = it.customToStatusId,
            customToStatusLabel = it.customToStatusLabel,
            changedByName = it.changedByName,
            changedAt = it.changedAt,
            note = it.note
        )
    } ?: emptyList(),
    paymentSource = paymentSource,
    paymentStatus = paymentStatus,
    paymentMethod = paymentMethod,
    feedbackRating = feedbackRating,
    feedbackComment = feedbackComment,
    createdAt = createdAt,
    updatedAt = updatedAt,
    completedAt = completedAt,
    estimatedReadyTime = estimatedReadyTime
)
