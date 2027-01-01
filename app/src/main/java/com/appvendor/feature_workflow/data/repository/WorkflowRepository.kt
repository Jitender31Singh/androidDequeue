package com.appvendor.feature_workflow.data.repository

import com.appvendor.core.network.ApiResult
import com.appvendor.core.network.safeApiCall
import com.appvendor.feature_workflow.data.remote.WorkflowApiService
import com.appvendor.feature_workflow.data.remote.dto.WorkflowResponseDto
import com.appvendor.feature_workflow.data.remote.dto.WorkflowStatusDto
import com.appvendor.feature_workflow.domain.model.Workflow
import com.appvendor.feature_workflow.domain.model.WorkflowMode
import com.appvendor.feature_workflow.domain.model.WorkflowStatus
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkflowRepository @Inject constructor(
    private val api: WorkflowApiService
) {

    suspend fun getWorkflow(): ApiResult<Workflow> {
        return when (val result = safeApiCall { api.getWorkflow() }) {
            is ApiResult.Success -> {
                val dto = result.data.data
                if (dto != null) ApiResult.Success(dto.toDomain())
                else ApiResult.Error("Workflow data not found")
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }
}

// ── Mappers ────────────────────────────────────────────────────────────────────

fun WorkflowStatusDto.toDomain() = WorkflowStatus(
    id = id,
    label = label,
    color = color,
    sequenceOrder = sequenceOrder,
    systemBucket = systemBucket,
    terminal = terminal,
    cancellable = cancellable,
    allowedNextStatusIds = allowedNextStatusIds,
    visibleToRoleIds = visibleToRoleIds
)

fun WorkflowResponseDto.toDomain() = Workflow(
    mode = runCatching { WorkflowMode.valueOf(mode) }.getOrDefault(WorkflowMode.DEFAULT),
    statuses = statuses.map { it.toDomain() }.sortedBy { it.sequenceOrder }
)
