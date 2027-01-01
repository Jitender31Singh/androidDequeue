package com.appvendor.feature_dashboard.data.remote

import com.appvendor.core.network.ApiResponse
import retrofit2.http.Body
import retrofit2.http.PUT

data class UpdateShopStatusRequest(val status: String)

interface VendorApiService {
    @PUT("api/v1/vendors/status")
    suspend fun updateStatus(@Body request: UpdateShopStatusRequest): ApiResponse<Any>
}
