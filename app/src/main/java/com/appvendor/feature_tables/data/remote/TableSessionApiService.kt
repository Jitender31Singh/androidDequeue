package com.appvendor.feature_tables.data.remote

import com.appvendor.core.network.ApiResponse
import com.appvendor.feature_tables.data.remote.dto.*
import com.google.gson.JsonElement
import retrofit2.http.*

interface TableSessionApiService {

    @GET("api/v1/tables")
    suspend fun getTables(): ApiResponse<JsonElement>

    @PATCH("api/v1/tables/{id}/status")
    suspend fun updateTableStatus(
        @Path("id") tableId: String,
        @Body request: UpdateTableStatusRequest
    ): ApiResponse<TableDto>

    @GET("api/v1/tables/{id}/merged-bill")
    suspend fun getMergedBill(@Path("id") tableId: String): ApiResponse<MergedBillDto>

    @POST("api/v1/tables/{id}/merge-bill/complete")
    suspend fun completeMergedBill(
        @Path("id") tableId: String,
        @Body request: CompleteMergedBillRequest
    ): ApiResponse<Any>

    @GET("api/v1/sessions")
    suspend fun getSessions(
        @Query("status") status: String? = null,
        @Query("type") type: String? = null
    ): ApiResponse<JsonElement>

    @GET("api/v1/sessions/{id}")
    suspend fun getSession(@Path("id") sessionId: String): ApiResponse<OrderSessionDto>

    @POST("api/v1/sessions/{id}/payments")
    suspend fun recordSessionPayment(
        @Path("id") sessionId: String,
        @Body request: SessionPaymentRequest
    ): ApiResponse<OrderSessionDto>

    @POST("api/v1/sessions/{id}/close")
    suspend fun closeSession(
        @Path("id") sessionId: String,
        @Body request: CloseSessionRequest
    ): ApiResponse<Any>

    @POST("api/v1/sessions/{id}/transfer-table")
    suspend fun transferTable(
        @Path("id") sessionId: String,
        @Body request: TransferTableRequest
    ): ApiResponse<OrderSessionDto>

    @POST("api/v1/sessions/{targetSessionId}/merge")
    suspend fun mergeSessions(
        @Path("targetSessionId") targetSessionId: String,
        @Body request: MergeSessionRequest
    ): ApiResponse<OrderSessionDto>

    @POST("api/v1/sessions/{id}/split/{shareId}/record-payment")
    suspend fun recordSplitPayment(
        @Path("id") sessionId: String,
        @Path("shareId") shareId: String,
        @Body request: RecordSplitPaymentRequest
    ): ApiResponse<Any>

    @DELETE("api/v1/sessions/{id}/split")
    suspend fun cancelSplit(@Path("id") sessionId: String): ApiResponse<Any>
}
