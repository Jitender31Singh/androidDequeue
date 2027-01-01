package com.appvendor.feature_workflow.data.remote.dto

data class WorkflowStatusDto(
    val id: String = "",
    val label: String = "",
    val color: String = "#6b7280",
    val sequenceOrder: Int = 0,
    val systemBucket: String = "PENDING",
    val terminal: Boolean = false,
    val cancellable: Boolean = true,
    val allowedNextStatusIds: List<String> = emptyList(),
    val visibleToRoleIds: List<String> = emptyList()
)

data class WorkflowResponseDto(
    val mode: String = "DEFAULT",
    val updatedAt: String? = null,
    val statuses: List<WorkflowStatusDto> = emptyList()
)
