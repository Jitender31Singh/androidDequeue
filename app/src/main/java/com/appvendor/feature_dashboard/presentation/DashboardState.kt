package com.appvendor.feature_dashboard.presentation

import com.appvendor.feature_dashboard.data.remote.dto.DashboardResponse
import com.appvendor.feature_orders.domain.model.OrderSummary
import com.appvendor.feature_workflow.domain.model.WorkflowMode
import com.appvendor.feature_workflow.domain.model.WorkflowStatus

data class DashboardState(
    val dashboardData: DashboardResponse? = null,
    val activeOrders: List<OrderSummary> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val userRoles: Set<String> = emptySet(),
    val userRoleIds: Set<String> = emptySet(),
    val orderVisibilityStatuses: Set<String> = emptySet(),
    val workflowMode: WorkflowMode = WorkflowMode.DEFAULT,
    val workflowStatuses: List<WorkflowStatus> = emptyList()
)
