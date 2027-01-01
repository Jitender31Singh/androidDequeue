package com.appvendor.feature_orders.presentation.active

import com.appvendor.feature_orders.domain.model.OrderStatus
import com.appvendor.feature_orders.domain.model.OrderSummary
import com.appvendor.feature_workflow.domain.model.WorkflowMode
import com.appvendor.feature_workflow.domain.model.WorkflowStatus

enum class OrderViewMode { CARDS, COMPACT }

enum class OrderSortOption(val label: String) {
    WAITING("Waiting"),
    NEWEST("Newest"),
    OLDEST("Oldest"),
    VALUE("Value")
}

data class ActiveOrdersState(
    val orders: List<OrderSummary> = emptyList(),
    val filteredOrders: List<OrderSummary> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    // DEFAULT mode filter
    val filterStatus: OrderStatus? = null,
    // CUSTOM mode filter (null = show all)
    val filterCustomStatusId: String? = null,
    val filterOrderType: String? = null,
    val filterPayment: String? = null,
    val sortOption: OrderSortOption = OrderSortOption.WAITING,
    val viewMode: OrderViewMode = OrderViewMode.CARDS,
    val updatingOrderIds: Set<String> = emptySet(),
    val timerTick: Long = 0L,
    val waiterCallBanner: String? = null,
    val billRequestedBanner: String? = null,
    val userPermissions: Set<String> = emptySet(),
    // roleNames (e.g. ROLE_VENDOR_COUNTER) — used for UI role checks like price visibility
    val userRoles: Set<String> = emptySet(),
    // Raw MongoDB roleIds — used for CUSTOM mode visibleToRoleIds filtering
    val userRoleIds: Set<String> = emptySet(),
    // DEFAULT mode visibility filter (orderVisibilityStatuses from login)
    val orderVisibilityStatuses: Set<String> = emptySet(),
    // Workflow
    val workflowMode: WorkflowMode = WorkflowMode.DEFAULT,
    val workflowStatuses: List<WorkflowStatus> = emptyList()
)
