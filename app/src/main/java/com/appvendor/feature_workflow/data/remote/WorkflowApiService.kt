package com.appvendor.feature_workflow.data.remote

import com.appvendor.core.network.ApiResponse
import com.appvendor.feature_workflow.data.remote.dto.WorkflowResponseDto
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface WorkflowApiService {

    @GET("api/v1/workflow")
    suspend fun getWorkflow(): ApiResponse<WorkflowResponseDto>

    @POST("api/v1/workflow/enable")
    suspend fun enableCustomWorkflow(): ApiResponse<WorkflowResponseDto>

    @POST("api/v1/workflow/disable")
    suspend fun disableCustomWorkflow(): ApiResponse<WorkflowResponseDto>
}
