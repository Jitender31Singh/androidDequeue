package com.appvendor.feature_workflow.domain.model

enum class WorkflowMode { DEFAULT, CUSTOM }

data class WorkflowStatus(
    val id: String,
    val label: String,
    val color: String,
    val sequenceOrder: Int,
    val systemBucket: String,
    val terminal: Boolean,
    val cancellable: Boolean,
    val allowedNextStatusIds: List<String>,
    val visibleToRoleIds: List<String>
)

data class Workflow(
    val mode: WorkflowMode,
    val statuses: List<WorkflowStatus>
)
