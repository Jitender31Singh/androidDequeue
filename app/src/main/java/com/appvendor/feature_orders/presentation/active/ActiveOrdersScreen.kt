package com.appvendor.feature_orders.presentation.active

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appvendor.feature_auth.domain.model.AppRolePolicy
import com.appvendor.feature_orders.domain.model.OrderStatus
import com.appvendor.feature_orders.domain.model.OrderSummary
import com.appvendor.feature_workflow.domain.model.WorkflowMode
import com.appvendor.feature_workflow.domain.model.WorkflowStatus
import com.appvendor.core.ui.components.CustomStatusBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveOrdersScreen(
    viewModel: ActiveOrdersViewModel,
    onOrderClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isCustom = state.workflowMode == WorkflowMode.CUSTOM

    // Re-fetch workflow on screen resume (covers app-from-background case)
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.refreshWorkflow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // Real-time Waiter Call / Bill Requested Banners
            state.waiterCallBanner?.let { banner ->
                AlertBanner(
                    text = banner,
                    containerColor = Color(0xFFFEF3C7),
                    contentColor = Color(0xFF92400E),
                    onDismiss = viewModel::dismissWaiterCallBanner
                )
            }
            state.billRequestedBanner?.let { banner ->
                AlertBanner(
                    text = banner,
                    containerColor = Color(0xFFDBEAFE),
                    contentColor = Color(0xFF1E40AF),
                    onDismiss = viewModel::dismissBillRequestedBanner
                )
            }

            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Orders",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    var sortMenuExpanded by remember { mutableStateOf(false) }
                    Box {
                        TextButton(
                            onClick = { sortMenuExpanded = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.SwapVert, contentDescription = "Sort", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(state.sortOption.label, fontSize = 12.sp)
                        }
                        DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                            OrderSortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        viewModel.updateSortOption(option)
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = { viewModel.toggleViewMode() }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (state.viewMode == OrderViewMode.CARDS) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                            contentDescription = "Toggle view",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { viewModel.refresh() }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Search Bar
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { viewModel.updateSearchQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .heightIn(min = 48.dp),
                placeholder = { Text("Search queue #, table, section...", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateSearchQuery("") }, modifier = Modifier.size(20.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedBorderColor = MaterialTheme.colorScheme.primary
                )
            )

            Spacer(Modifier.height(14.dp))

            // Filter Chips — mode-aware
            if (isCustom) {
                CustomWorkflowFilterChips(
                    currentFilter = state.filterCustomStatusId,
                    orders = state.orders,
                    workflowStatuses = state.workflowStatuses,
                    userRoleIds = state.userRoleIds,
                    onFilterSelected = { viewModel.updateFilterCustomStatus(it) }
                )
            } else {
                OrderFilterChips(
                    currentFilter = state.filterStatus,
                    orders = state.orders,
                    allowedStatuses = state.orderVisibilityStatuses,
                    onFilterSelected = { viewModel.updateFilterStatus(it) }
                )
            }

            // Secondary filters: Order Type & Payment (hidden for Kitchen)
            val canSeePrice = AppRolePolicy.hasPriceAccess(state.userRoles)
            if (!AppRolePolicy.isKitchen(state.userRoles)) {
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val orderTypes = listOf("DINE_IN" to "Dine-In", "TAKEAWAY" to "Takeaway", "DELIVERY" to "Delivery")
                    items(orderTypes) { (type, label) ->
                        FilterChipItem(
                            label = label,
                            isSelected = state.filterOrderType == type,
                            onClick = { viewModel.updateFilterOrderType(if (state.filterOrderType == type) null else type) }
                        )
                    }
                    if (canSeePrice) {
                        val paymentFilters = listOf("PAID" to "Paid", "UNPAID" to "Unpaid")
                        items(paymentFilters) { (key, label) ->
                            FilterChipItem(
                                label = label,
                                isSelected = state.filterPayment == key,
                                onClick = { viewModel.updateFilterPayment(if (state.filterPayment == key) null else key) }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Orders List
            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
                }
            } else if (state.filteredOrders.isEmpty()) {
                EmptyOrderState(
                    isCustomMode = isCustom,
                    defaultFilter = state.filterStatus,
                    customFilter = state.filterCustomStatusId?.let { id ->
                        state.workflowStatuses.find { it.id == id }?.label
                    }
                )
            } else {
                val sortedOrders = state.filteredOrders
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(sortedOrders, key = { it.id }) { order ->
                        val isUpdating = order.id in state.updatingOrderIds
                        if (state.viewMode == OrderViewMode.COMPACT) {
                            CompactOrderRow(
                                order = order,
                                isCustomMode = isCustom,
                                workflowStatuses = state.workflowStatuses,
                                canSeePrice = canSeePrice,
                                onClick = { onOrderClick(order.id) }
                            )
                        } else if (isCustom) {
                            CustomOrderCard(
                                order = order,
                                workflowStatuses = state.workflowStatuses,
                                userPermissions = state.userPermissions,
                                canSeePrice = canSeePrice,
                                isUpdating = isUpdating,
                                onClick = { onOrderClick(order.id) },
                                onStatusAction = { nextStatusId ->
                                    viewModel.updateCustomStatus(order.id, nextStatusId)
                                },
                                onCancel = { viewModel.cancelOrder(order.id) }
                            )
                        } else {
                            OrderCard(
                                order = order,
                                userPermissions = state.userPermissions,
                                canSeePrice = canSeePrice,
                                isUpdating = isUpdating,
                                onClick = { onOrderClick(order.id) },
                                onAccept = { viewModel.advanceDefaultStatus(order.id, OrderStatus.PENDING) },
                                onReject = { viewModel.cancelOrder(order.id) },
                                onAdvanceStatus = {
                                    viewModel.advanceDefaultStatus(order.id, order.status)
                                }
                            )
                        }
                    }
                }
            }
        }

        state.error?.let { error ->
            Snackbar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
            ) {
                Text(error)
            }
        }
    }
}

// ── Sorting ────────────────────────────────────────────────────────────────────

/** CUSTOM mode: sort by sequenceOrder of the current status, then oldest first within each group */
fun sortOrdersCustom(orders: List<OrderSummary>, workflowStatuses: List<WorkflowStatus>): List<OrderSummary> {
    val seqMap = workflowStatuses.associate { it.id to it.sequenceOrder }
    return orders.sortedWith(compareBy(
        { seqMap[it.customStatusId] ?: Int.MAX_VALUE },
        { it.createdAt } // oldest first within group
    ))
}

/** DEFAULT mode: sort by status pipeline order, oldest first within group */
fun sortOrdersDefault(orders: List<OrderSummary>): List<OrderSummary> {
    val statusOrder = listOf(
        OrderStatus.PENDING, OrderStatus.ACCEPTED, OrderStatus.PREPARING,
        OrderStatus.READY, OrderStatus.COMPLETED, OrderStatus.CANCELLED
    )
    return orders.sortedWith(compareBy({ statusOrder.indexOf(it.status) }, { it.createdAt }))
}

// ── CUSTOM Mode Filter Chips ───────────────────────────────────────────────────

@Composable
fun CustomWorkflowFilterChips(
    currentFilter: String?,
    orders: List<OrderSummary>,
    workflowStatuses: List<WorkflowStatus>,
    userRoleIds: Set<String>,
    onFilterSelected: (String?) -> Unit
) {
    // Only show chips for statuses that are visible to this user and have orders
    val visibleStatuses = workflowStatuses.filter { status ->
        status.visibleToRoleIds.isEmpty() || status.visibleToRoleIds.any { it in userRoleIds }
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            val count = orders.count { order ->
                val customId = order.customStatusId?.trim()?.takeIf { it.isNotEmpty() } ?: return@count false
                val status = workflowStatuses.find { it.id.equals(customId, ignoreCase = true) }
                status == null || status.visibleToRoleIds.isEmpty() || status.visibleToRoleIds.any { it in userRoleIds }
            }
            FilterChipItem(
                label = "All $count",
                isSelected = currentFilter == null,
                onClick = { onFilterSelected(null) }
            )
        }
        items(visibleStatuses) { status ->
            val count = orders.count { it.customStatusId == status.id }
            val chipColor = runCatching { Color(status.color.toColorInt()) }.getOrDefault(MaterialTheme.colorScheme.primary)
            FilterChipItem(
                label = "${status.label} $count",
                isSelected = currentFilter == status.id,
                selectedColor = chipColor,
                onClick = { onFilterSelected(if (currentFilter == status.id) null else status.id) }
            )
        }
    }
}

// ── DEFAULT Mode Filter Chips ──────────────────────────────────────────────────

@Composable
fun OrderFilterChips(
    currentFilter: OrderStatus?,
    orders: List<OrderSummary>,
    allowedStatuses: Set<String>,
    onFilterSelected: (OrderStatus?) -> Unit
) {
    val filters = listOf(
        null to "All",
        OrderStatus.PENDING to "Pending",
        OrderStatus.ACCEPTED to "Accepted",
        OrderStatus.PREPARING to "Preparing",
        OrderStatus.READY to "Ready",
        OrderStatus.COMPLETED to "Completed"
    ).filter { (status, _) ->
        if (status == null) true
        else if (allowedStatuses.isEmpty()) true
        else allowedStatuses.contains(status.name)
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(filters) { (status, label) ->
            val count = if (status == null) {
                orders.count { allowedStatuses.isEmpty() || allowedStatuses.contains(it.status.name) }
            } else {
                orders.count { it.status == status }
            }
            val isSelected = currentFilter == status
            FilterChipItem(
                label = "$label $count",
                isSelected = isSelected,
                onClick = { onFilterSelected(status) }
            )
        }
    }
}

@Composable
fun FilterChipItem(
    label: String,
    isSelected: Boolean,
    selectedColor: Color? = null,
    onClick: () -> Unit
) {
    val effectiveSelectedColor = selectedColor ?: MaterialTheme.colorScheme.primaryContainer
    val containerColor = if (isSelected) effectiveSelectedColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface
    val contentColor = if (isSelected) (selectedColor ?: MaterialTheme.colorScheme.primary) else MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor = if (isSelected) (selectedColor ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor
        )
    }
}

// ── Empty State ────────────────────────────────────────────────────────────────

@Composable
fun EmptyOrderState(
    isCustomMode: Boolean = false,
    defaultFilter: OrderStatus? = null,
    customFilter: String? = null
) {
    val message = when {
        isCustomMode && customFilter != null -> "No $customFilter orders"
        !isCustomMode && defaultFilter != null -> "No ${defaultFilter.displayLabel().lowercase()} orders"
        else -> "No active orders"
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "You're all caught up.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AlertBanner(
    text: String,
    containerColor: Color,
    contentColor: Color,
    onDismiss: () -> Unit
) {
    Surface(
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(text = text, color = contentColor, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = contentColor, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun CompactOrderRow(
    order: OrderSummary,
    isCustomMode: Boolean,
    workflowStatuses: List<WorkflowStatus>,
    canSeePrice: Boolean,
    onClick: () -> Unit
) {
    val waitMins = com.appvendor.core.util.DateUtils.waitingMinutes(order.createdAt)
    val isDelayed = waitMins >= 15 && !order.status.isTerminal
    val matchedWorkflowStatus = if (isCustomMode) {
        workflowStatuses.find { it.id == order.customStatusId }
    } else null
    val statusLabel = if (isCustomMode) {
        matchedWorkflowStatus?.label
            ?: order.customStatusLabel
            ?: order.status.displayLabel()
    } else {
        order.status.displayLabel()
    }
    val statusColor = if (isCustomMode) {
        val hex = order.customStatusColor?.takeIf { it.isNotBlank() }
            ?: matchedWorkflowStatus?.color?.takeIf { it.isNotBlank() }
        if (hex != null) {
            runCatching { Color(hex.toColorInt()) }.getOrDefault(getStatusColors(order.status).first)
        } else {
            getStatusColors(order.status).first
        }
    } else {
        getStatusColors(order.status).first
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(order.queueNumber, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    order.tableNumber?.takeIf { it.isNotBlank() }?.let { tbl ->
                        Text("T-$tbl", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    }
                    order.orderType?.takeIf { it.isNotBlank() }?.let { type ->
                        Text(type.replace("_", " "), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    text = "${order.itemCount} items • ${waitMins}m ago" +
                        if (order.feedbackRating != null) " • ★${order.feedbackRating}" else "",
                    fontSize = 12.sp,
                    color = if (isDelayed) Color(0xFFD32F2F) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canSeePrice) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("₹${order.totalAmount}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        order.paymentStatus?.let { ps ->
                            Text(
                                text = ps,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (ps.equals("PAID", true)) Color(0xFF2E7D32) else Color(0xFFF57C00)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(statusColor.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(statusLabel.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = statusColor)
                }
            }
        }
    }
}

@Composable
private fun OrderMetaRow(
    order: OrderSummary,
    canSeePrice: Boolean
) {
    val waitMins = com.appvendor.core.util.DateUtils.waitingMinutes(order.createdAt)
    val isDelayed = waitMins >= 15 && !order.status.isTerminal
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "${order.itemCount} ${if (order.itemCount == 1) "item" else "items"}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            order.tableNumber?.takeIf { it.isNotBlank() }?.let { tbl ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("Table $tbl", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                }
            }
            order.orderType?.takeIf { it.isNotBlank() }?.let { type ->
                Text(type.replace("_", " "), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = "${waitMins}m",
                fontSize = 11.sp,
                fontWeight = if (isDelayed) FontWeight.Bold else FontWeight.Medium,
                color = if (isDelayed) Color(0xFFD32F2F) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (canSeePrice) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                order.paymentStatus?.let { ps ->
                    Text(
                        text = ps,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (ps.equals("PAID", true)) Color(0xFF2E7D32) else Color(0xFFF57C00)
                    )
                }
                Text(
                    text = "₹${order.totalAmount}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
    order.customerNote?.takeIf { it.isNotBlank() }?.let { note ->
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Note: $note",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium
        )
    }
}

// ── CUSTOM Mode Order Card ─────────────────────────────────────────────────────

@Composable
fun CustomOrderCard(
    order: OrderSummary,
    workflowStatuses: List<WorkflowStatus>,
    userPermissions: Set<String>,
    canSeePrice: Boolean,
    isUpdating: Boolean = false,
    onClick: () -> Unit,
    onStatusAction: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentWorkflowStatus = workflowStatuses.find { it.id == order.customStatusId }
    val statusColorHex = order.customStatusColor?.takeIf { it.isNotBlank() }
        ?: currentWorkflowStatus?.color?.takeIf { it.isNotBlank() }
    val statusColor = if (statusColorHex != null) {
        runCatching { Color(statusColorHex.toColorInt()) }.getOrDefault(getStatusColors(order.status).first)
    } else {
        getStatusColors(order.status).first
    }
    val statusBg = statusColor.copy(alpha = 0.12f)

    Card(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            // Left accent line
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(statusColor)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = order.queueNumber,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        // Custom status badge using vendor color
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(statusBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = (currentWorkflowStatus?.label ?: order.customStatusLabel ?: order.status.displayLabel()).uppercase(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor
                            )
                        }
                    }
                    Text(
                        text = com.appvendor.core.util.DateUtils.formatToIstReadableTime(order.createdAt),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Items and price row
                // Items, Table, OrderType, Waiting Timer & Price row
                OrderMetaRow(order = order, canSeePrice = canSeePrice)

                // Metadata / custom fields
                val combinedFields = mutableMapOf<String, String>()
                order.metadata?.let { combinedFields.putAll(it) }
                order.customFields?.let { combinedFields.putAll(it) }

                if (combinedFields.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(8.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            combinedFields.forEach { (key, value) ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(text = key, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(text = value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }

                // Action buttons — primary source: order.allowedNextStatuses, fallback: workflowStatuses
                val isTerminal = currentWorkflowStatus?.terminal == true || order.status.isTerminal
                if (!isTerminal) {
                    val primaryActions = order.allowedNextStatuses.filter { it.systemBucket != "CANCELLED" }
                    val fallbackStatuses = if (primaryActions.isEmpty() && currentWorkflowStatus != null) {
                        workflowStatuses.filter {
                            it.id in currentWorkflowStatus.allowedNextStatusIds && it.id != "cancelled"
                        }
                    } else emptyList()

                    val canCancel = (currentWorkflowStatus?.cancellable ?: true) &&
                        userPermissions.contains("order.cancel")

                    if (primaryActions.isNotEmpty() || fallbackStatuses.isNotEmpty() || canCancel) {
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canCancel) {
                                OutlinedButton(
                                    onClick = onCancel,
                                    enabled = !isUpdating,
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(32.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE53935))
                                ) {
                                    Text("Cancel", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            val hasStatusPermission = userPermissions.contains("order.status") ||
                                userPermissions.contains("order.accept") ||
                                userPermissions.contains("order.prepare") ||
                                userPermissions.contains("order.ready") ||
                                userPermissions.contains("order.complete")

                            if (hasStatusPermission) {
                                primaryActions.forEach { next ->
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val btnColor = runCatching {
                                        Color((next.actionColor ?: next.color).toColorInt())
                                    }.getOrDefault(MaterialTheme.colorScheme.primary)
                                    Button(
                                        onClick = { onStatusAction(next.id) },
                                        enabled = !isUpdating,
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                        modifier = Modifier.height(32.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = btnColor)
                                    ) {
                                        Text(next.actionLabel ?: next.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                fallbackStatuses.forEach { nextStatus ->
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val btnColor = runCatching {
                                        Color(nextStatus.color.toColorInt())
                                    }.getOrDefault(MaterialTheme.colorScheme.primary)
                                    Button(
                                        onClick = { onStatusAction(nextStatus.id) },
                                        enabled = !isUpdating,
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                        modifier = Modifier.height(32.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = btnColor)
                                    ) {
                                        Text(nextStatus.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                } else if (currentWorkflowStatus?.terminal == true) {
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, tint = statusColor, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = currentWorkflowStatus.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor
                        )
                    }
                }
            }
        }
    }
}

// ── DEFAULT Mode Order Card (unchanged logic, kept here) ───────────────────────

@Composable
fun OrderCard(
    order: OrderSummary,
    userPermissions: Set<String>,
    canSeePrice: Boolean,
    isUpdating: Boolean = false,
    onClick: () -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onAdvanceStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (statusColor, statusBg) = getStatusColors(order.status)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(statusColor)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = order.queueNumber,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(statusBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = order.status.displayLabel().uppercase(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor
                            )
                        }
                    }
                    Text(
                        text = com.appvendor.core.util.DateUtils.formatToIstReadableTime(order.createdAt),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Items, Table, OrderType, Waiting Timer & Price row
                OrderMetaRow(order = order, canSeePrice = canSeePrice)

                val combinedFields = mutableMapOf<String, String>()
                order.metadata?.let { combinedFields.putAll(it) }
                order.customFields?.let { combinedFields.putAll(it) }

                if (combinedFields.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(8.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            combinedFields.forEach { (key, value) ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(text = key, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(text = value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (order.status == OrderStatus.PENDING) {
                        if (userPermissions.contains("order.cancel")) {
                            OutlinedButton(
                                onClick = onReject,
                                enabled = !isUpdating,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(32.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE53935))
                            ) {
                                Text("Reject", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (userPermissions.contains("order.accept") && userPermissions.contains("order.cancel")) {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        if (userPermissions.contains("order.accept")) {
                            Button(
                                onClick = onAccept,
                                enabled = !isUpdating,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                modifier = Modifier.height(32.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Text("Accept", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else if (order.status == OrderStatus.COMPLETED || order.status == OrderStatus.CANCELLED) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = statusColor, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(order.status.displayLabel(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = statusColor)
                        }
                    } else {
                        val actionLabel = order.status.actionLabel()
                        val canAdvance = when (order.status) {
                            OrderStatus.ACCEPTED -> userPermissions.contains("order.prepare")
                            OrderStatus.PREPARING -> userPermissions.contains("order.ready")
                            OrderStatus.READY -> userPermissions.contains("order.complete")
                            else -> false
                        }
                        if (actionLabel.isNotEmpty() && canAdvance) {
                            Button(
                                onClick = onAdvanceStatus,
                                enabled = !isUpdating,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                modifier = Modifier.height(32.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = statusColor)
                            ) {
                                Text(actionLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun getStatusColors(status: OrderStatus): Pair<Color, Color> {
    return when (status) {
        OrderStatus.PENDING -> Color(0xFFF57F17) to Color(0xFFFFFDE7)
        OrderStatus.ACCEPTED -> Color(0xFF0288D1) to Color(0xFFE1F5FE)
        OrderStatus.PREPARING -> Color(0xFF7B1FA2) to Color(0xFFF3E5F5)
        OrderStatus.READY -> Color(0xFF388E3C) to Color(0xFFE8F5E9)
        OrderStatus.COMPLETED -> Color(0xFF616161) to Color(0xFFF5F5F5)
        OrderStatus.CANCELLED -> Color(0xFFD32F2F) to Color(0xFFFFEBEE)
        OrderStatus.IN_PROGRESS -> Color(0xFF7B1FA2) to Color(0xFFF3E5F5)
    }
}
