package com.appvendor.feature_orders.data.remote

import com.appvendor.core.network.ApiResponse
import com.appvendor.feature_orders.data.remote.dto.OrderResponseDto
import com.appvendor.feature_orders.data.remote.dto.OrderSummaryDto
import com.appvendor.feature_orders.data.remote.dto.PageResponseDto
import com.appvendor.feature_orders.data.remote.dto.UpdateCustomStatusRequest
import retrofit2.http.*

interface OrderApiService {

    // ── Order Queries ──────────────────────────────────────────────────────────

    /** GET /api/v1/orders/active — Live order board */
    @GET("api/v1/orders/active")
    suspend fun getActiveOrders(): ApiResponse<List<OrderResponseDto>>

    /** GET /api/v1/orders — Paginated history with filters */
    @GET("api/v1/orders")
    suspend fun getOrderHistory(
        @Query("status") status: String? = null,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
        @Query("queueNumber") queueNumber: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): ApiResponse<PageResponseDto<OrderSummaryDto>>

    /** GET /api/v1/orders/{id} — Full order details */
    @GET("api/v1/orders/{id}")
    suspend fun getOrderById(@Path("id") id: String): ApiResponse<OrderResponseDto>

    // ── CUSTOM Mode Status Update ──────────────────────────────────────────────

    /** PATCH /api/v1/orders/{id}/status — CUSTOM mode, requires order.status permission */
    @PATCH("api/v1/orders/{id}/status")
    suspend fun updateCustomStatus(
        @Path("id") id: String,
        @Body request: UpdateCustomStatusRequest
    ): ApiResponse<OrderResponseDto>

    // ── DEFAULT Mode Action Endpoints ──────────────────────────────────────────

    /** POST /api/v1/orders/{id}/accept — PENDING → ACCEPTED */
    @POST("api/v1/orders/{id}/accept")
    suspend fun acceptOrder(@Path("id") id: String): ApiResponse<OrderResponseDto>

    /** POST /api/v1/orders/{id}/prepare — ACCEPTED → PREPARING */
    @POST("api/v1/orders/{id}/prepare")
    suspend fun prepareOrder(@Path("id") id: String): ApiResponse<OrderResponseDto>

    /** POST /api/v1/orders/{id}/ready — PREPARING → READY */
    @POST("api/v1/orders/{id}/ready")
    suspend fun markReady(@Path("id") id: String): ApiResponse<OrderResponseDto>

    /** POST /api/v1/orders/{id}/complete — READY → COMPLETED */
    @POST("api/v1/orders/{id}/complete")
    suspend fun completeOrder(@Path("id") id: String): ApiResponse<OrderResponseDto>

    /** POST /api/v1/orders/{id}/cancel — Cancel (both modes) */
    @POST("api/v1/orders/{id}/cancel")
    suspend fun cancelOrder(@Path("id") id: String): ApiResponse<OrderResponseDto>
}
