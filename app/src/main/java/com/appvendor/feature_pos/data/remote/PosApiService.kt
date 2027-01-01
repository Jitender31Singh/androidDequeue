package com.appvendor.feature_pos.data.remote

import com.appvendor.core.network.ApiResponse
import com.appvendor.feature_orders.data.remote.dto.OrderResponseDto
import com.appvendor.feature_pos.data.remote.dto.PosCreateOrderRequest
import com.appvendor.feature_pos.data.remote.dto.PublicVendorDto
import com.google.gson.JsonElement
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface PosApiService {

    @GET("api/v1/public/vendors/{vendorCode}")
    suspend fun getPublicVendor(@Path("vendorCode") vendorCode: String): ApiResponse<PublicVendorDto>

    @GET("api/v1/public/menu/{vendorCode}/categories")
    suspend fun getPublicMenuCategories(@Path("vendorCode") vendorCode: String): ApiResponse<JsonElement>

    @POST("api/v1/public/orders/{vendorCode}")
    suspend fun createOrder(
        @Path("vendorCode") vendorCode: String,
        @Body request: PosCreateOrderRequest
    ): ApiResponse<OrderResponseDto>
}
