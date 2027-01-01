package com.appvendor.feature_tables.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appvendor.feature_auth.domain.model.AppRolePolicy
import com.appvendor.feature_tables.data.remote.dto.TableDto

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TablesScreen(
    viewModel: TablesViewModel,
    onCreateOrderForTable: (tableId: String, tableNumber: String) -> Unit,
    onOrderClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.loadTables(isRefresh = true) },
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header with Live Occupancy %
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Tables & Floor",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Occupancy: ${state.occupancyPercent}% (${state.tables.count { it.status == "OCCUPIED" }}/${state.tables.size})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { viewModel.loadTables(isRefresh = true) }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = MaterialTheme.colorScheme.primary)
                }
            }

            // Search
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearch,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                placeholder = { Text("Search table #, name, section...", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(Modifier.height(10.dp))

            // Zone / Section Filter Chips
            if (state.sections.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = state.selectedSection == null,
                            onClick = { viewModel.selectSection(null) },
                            label = { Text("All Zones") }
                        )
                    }
                    items(state.sections) { sec ->
                        FilterChip(
                            selected = state.selectedSection == sec,
                            onClick = { viewModel.selectSection(if (state.selectedSection == sec) null else sec) },
                            label = { Text(sec) }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            // Table Status Filter Chips
            val statuses = listOf(null to "All", "FREE" to "Free", "OCCUPIED" to "Occupied", "RESERVED" to "Reserved", "CLEANING" to "Cleaning")
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(statuses) { (st, label) ->
                    FilterChip(
                        selected = state.selectedStatus == st,
                        onClick = { viewModel.selectStatus(st) },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (state.filteredTables.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No tables found", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 155.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.filteredTables, key = { it.id }) { table ->
                        TableCard(
                            table = table,
                            onClick = { viewModel.selectTable(table) }
                        )
                    }
                }
            }
        }

        state.error?.let { err ->
            Snackbar(
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                action = { TextButton(onClick = viewModel::clearMessages) { Text("OK") } }
            ) { Text(err) }
        }
        state.successMessage?.let { msg ->
            Snackbar(
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                action = { TextButton(onClick = viewModel::clearMessages) { Text("OK") } }
            ) { Text(msg) }
        }
    }

    // Table Detail Bottom Sheet
    state.selectedTable?.let { table ->
        TableDetailSheet(
            table = table,
            allTables = state.tables,
            userRoles = state.userRoles,
            userPermissions = state.userPermissions,
            isLoading = state.isActionLoading,
            onDismiss = { viewModel.selectTable(null) },
            onUpdateStatus = { status -> viewModel.updateTableStatus(table.id, status) },
            onNewOrder = {
                viewModel.selectTable(null)
                onCreateOrderForTable(table.id, table.tableNumber)
            },
            onViewMergedBill = { viewModel.loadMergedBill(table.id) },
            onOrderClick = { orderId ->
                viewModel.selectTable(null)
                onOrderClick(orderId)
            },
            onRecordPayment = { sessionId, amount -> viewModel.recordSessionPayment(sessionId, amount, "CASH") },
            onTransferTable = { sessionId, targetId -> viewModel.transferTable(sessionId, targetId) }
        )
    }

    // Merged Bill Dialog
    state.mergedBill?.let { bill ->
        AlertDialog(
            onDismissRequest = viewModel::dismissMergedBill,
            title = { Text("Merged Bill — Table ${bill.tableNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    bill.orders.forEach { o ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("#${o.queueNumber}", fontWeight = FontWeight.Medium)
                            Text("₹${"%.2f".format(o.totalAmount)}")
                        }
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Subtotal")
                        Text("₹${"%.2f".format(bill.subtotal)}")
                    }
                    if (bill.taxAmount > 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Tax")
                            Text("₹${"%.2f".format(bill.taxAmount)}")
                        }
                    }
                    if (bill.serviceChargeAmount > 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Service Charge")
                            Text("₹${"%.2f".format(bill.serviceChargeAmount)}")
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Due", fontWeight = FontWeight.Bold)
                        Text("₹${"%.2f".format(bill.dueAmount.takeIf { it > 0 } ?: bill.totalAmount)}", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !state.isActionLoading,
                    onClick = { viewModel.completeMergedBill(bill.tableId, bill.billId) }
                ) {
                    Text("Mark Paid & Complete All")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissMergedBill) { Text("Close") }
            }
        )
    }
}

@Composable
private fun TableCard(table: TableDto, onClick: () -> Unit) {
    val statusColor = when (table.status.uppercase()) {
        "FREE" -> Color(0xFF2E7D32)
        "OCCUPIED" -> Color(0xFFD32F2F)
        "RESERVED" -> Color(0xFFF57C00)
        "CLEANING" -> Color(0xFF0288D1)
        else -> Color(0xFF616161)
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, statusColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Table ${table.tableNumber}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusColor.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(table.status, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = statusColor)
                }
            }
            table.tableName?.takeIf { it.isNotBlank() }?.let {
                Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${table.capacity} seats", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                table.section?.takeIf { it.isNotBlank() }?.let {
                    Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (table.activeOrders.isNotEmpty()) {
                Text(
                    text = "${table.activeOrders.size} active order(s)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TableDetailSheet(
    table: TableDto,
    allTables: List<TableDto>,
    userRoles: Set<String>,
    userPermissions: Set<String>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onUpdateStatus: (String) -> Unit,
    onNewOrder: () -> Unit,
    onViewMergedBill: () -> Unit,
    onOrderClick: (String) -> Unit,
    onRecordPayment: (sessionId: String, amount: Double) -> Unit,
    onTransferTable: (sessionId: String, targetTableId: String) -> Unit
) {
    var showTransferPicker by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Table ${table.tableNumber}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            // Quick status change
            Text("Set Status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("FREE", "OCCUPIED", "RESERVED", "CLEANING")) { st ->
                    FilterChip(
                        selected = table.status.equals(st, ignoreCase = true),
                        enabled = !isLoading,
                        onClick = { onUpdateStatus(st) },
                        label = { Text(st) }
                    )
                }
            }

            if (table.activeOrders.isNotEmpty()) {
                Text("Active Orders", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                table.activeOrders.forEach { o ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { onOrderClick(o.id) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("#${o.queueNumber} • ${o.status}", fontWeight = FontWeight.SemiBold)
                            if (AppRolePolicy.hasPriceAccess(userRoles)) {
                                Text("₹${o.totalAmount}", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (AppRolePolicy.canCreateOrder(userRoles)) {
                    Button(
                        onClick = onNewOrder,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Order")
                    }
                }
                if (table.activeOrders.isNotEmpty() && (AppRolePolicy.isCounter(userRoles) || userPermissions.contains("order.complete"))) {
                    OutlinedButton(
                        onClick = onViewMergedBill,
                        enabled = !isLoading,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Merged Bill")
                    }
                }
            }

            val sessionId = table.activeSessionId
            if (!sessionId.isNullOrBlank() && AppRolePolicy.hasPriceAccess(userRoles)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val total = table.activeOrders.sumOf { it.totalAmount }
                    if (total > 0) {
                        OutlinedButton(
                            onClick = { onRecordPayment(sessionId, total) },
                            enabled = !isLoading,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Pay Cash ₹${"%.0f".format(total)}")
                        }
                    }
                    OutlinedButton(
                        onClick = { showTransferPicker = !showTransferPicker },
                        enabled = !isLoading,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Transfer Table")
                    }
                }
                if (showTransferPicker) {
                    val freeTables = allTables.filter { it.id != table.id && it.status == "FREE" }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(freeTables) { target ->
                            AssistChip(
                                onClick = { onTransferTable(sessionId, target.id) },
                                label = { Text("Table ${target.tableNumber}") }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
