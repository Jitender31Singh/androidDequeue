package com.appvendor.feature_pos.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appvendor.feature_pos.data.remote.dto.PosCustomizationGroupDto
import com.appvendor.feature_pos.data.remote.dto.PosCustomizationOptionDto
import com.appvendor.feature_pos.data.remote.dto.PosMenuItemDto

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    viewModel: PosViewModel,
    onOrderCreated: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showCheckoutSheet by remember { mutableStateOf(false) }

    LaunchedEffect(state.createdOrderQueueNumber) {
        if (state.createdOrderQueueNumber != null) {
            showCheckoutSheet = false
        }
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("New POS Order", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    state.selectedTableNumber?.let {
                        Text("Table $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
                IconButton(onClick = viewModel::loadPosData) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = MaterialTheme.colorScheme.primary)
                }
            }

            // Search
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearch,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text("Search menu items...", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(Modifier.height(10.dp))

            // Category Tabs
            if (state.categories.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.categories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = state.selectedCategoryId == cat.id,
                            onClick = { viewModel.selectCategory(cat.id) },
                            label = { Text(cat.name) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val query = state.searchQuery.trim()
                val visibleItems = if (query.isNotEmpty()) {
                    state.categories.flatMap { it.items }.filter {
                        it.visible && it.available && it.name.contains(query, ignoreCase = true)
                    }
                } else {
                    state.categories.find { it.id == state.selectedCategoryId }?.items?.filter { it.visible && it.available } ?: emptyList()
                }

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(visibleItems, key = { it.id }) { item ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { viewModel.openCustomization(item) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    item.description?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                    if (item.customizations.isNotEmpty()) {
                                        Text("Customizable", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("₹${item.price}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    IconButton(onClick = { viewModel.openCustomization(item) }) {
                                        Icon(Icons.Default.AddCircle, contentDescription = "Add", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Cart Bar
        if (state.cart.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showCheckoutSheet = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${state.cart.sumOf { it.quantity }} items",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Review & Place Order • ₹${"%.2f".format(state.grandTotal)}",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        state.error?.let { err ->
            Snackbar(
                modifier = Modifier.align(Alignment.TopCenter).padding(16.dp),
                action = { TextButton(onClick = viewModel::clearStatus) { Text("OK") } }
            ) { Text(err) }
        }
    }

    // Customization Sheet
    state.customizingItem?.let { item ->
        CustomizationSheet(
            item = item,
            onDismiss = viewModel::dismissCustomization,
            onConfirm = { selected -> viewModel.addItemToCart(item, selected) }
        )
    }

    // Checkout Sheet
    if (showCheckoutSheet) {
        PosCheckoutSheet(
            state = state,
            onDismiss = { showCheckoutSheet = false },
            onSelectTable = { id, num -> viewModel.bindTable(id, num) },
            onUpdateQuantity = viewModel::updateQuantity,
            onNoteChange = viewModel::updateCustomerNote,
            onCustomFieldChange = viewModel::updateCustomField,
            isFieldVisible = { field -> viewModel.isFieldVisible(field, state.customFieldValues) },
            onSubmit = viewModel::submitOrder
        )
    }

    // Success Dialog
    state.createdOrderQueueNumber?.let { qNum ->
        AlertDialog(
            onDismissRequest = {
                viewModel.clearStatus()
                onOrderCreated()
            },
            title = { Text("Order Placed!") },
            text = { Text("Order #$qNum has been created successfully.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.clearStatus()
                    onOrderCreated()
                }) {
                    Text("View Orders")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::clearStatus) { Text("New Order") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomizationSheet(
    item: PosMenuItemDto,
    onDismiss: () -> Unit,
    onConfirm: (Map<String, List<PosCustomizationOptionDto>>) -> Unit
) {
    val selections = remember { mutableStateMapOf<String, List<PosCustomizationOptionDto>>() }

    val isValid = item.customizations.all { group ->
        val count = selections[group.id]?.size ?: 0
        val minReq = if (group.required && group.minSelection == 0) 1 else group.minSelection
        count >= minReq && (group.maxSelection <= 0 || count <= group.maxSelection)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(item.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            item.customizations.forEach { group: PosCustomizationGroupDto ->
                val current = selections[group.id] ?: emptyList()
                Text(
                    text = "${group.name} (${if (group.required) "Required" else "Optional"})",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                group.options.filter { it.available }.forEach { opt ->
                    val checked = current.any { it.name == opt.name }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selections[group.id] = if (group.maxSelection == 1) {
                                    listOf(opt)
                                } else if (checked) {
                                    current.filterNot { it.name == opt.name }
                                } else if (group.maxSelection <= 0 || current.size < group.maxSelection) {
                                    current + opt
                                } else current
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Text(opt.name)
                        }
                        if (opt.additionalPrice > 0) {
                            Text("+₹${opt.additionalPrice}", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            Button(
                onClick = { onConfirm(selections.toMap()) },
                enabled = isValid,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Add to Order")
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PosCheckoutSheet(
    state: PosState,
    onDismiss: () -> Unit,
    onSelectTable: (String?, String?) -> Unit,
    onUpdateQuantity: (String, Int) -> Unit,
    onNoteChange: (String) -> Unit,
    onCustomFieldChange: (String, String) -> Unit,
    isFieldVisible: (com.appvendor.feature_pos.data.remote.dto.PublicCustomFieldDto) -> Boolean,
    onSubmit: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Order Summary", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            // Cart items
            state.cart.forEach { ci ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ci.item.name, fontWeight = FontWeight.SemiBold)
                        Text("₹${"%.2f".format(ci.unitPriceWithCustomizations)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onUpdateQuantity(ci.key, -1) }) { Icon(Icons.Default.Remove, contentDescription = null) }
                        Text("${ci.quantity}", fontWeight = FontWeight.Bold)
                        IconButton(onClick = { onUpdateQuantity(ci.key, 1) }) { Icon(Icons.Default.Add, contentDescription = null) }
                    }
                }
            }

            // Table selector
            if (state.tables.isNotEmpty()) {
                val allowedStatuses = state.vendor?.orderAllowedTableStatuses ?: emptyList()
                val selectableTables = if (allowedStatuses.isEmpty()) state.tables else state.tables.filter { it.status in allowedStatuses }
                Text("Select Table", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = state.selectedTableId == null,
                            onClick = { onSelectTable(null, null) },
                            label = { Text("Takeaway") }
                        )
                    }
                    items(selectableTables) { tbl ->
                        FilterChip(
                            selected = state.selectedTableId == tbl.id,
                            onClick = { onSelectTable(tbl.id, tbl.tableNumber) },
                            label = { Text("Table ${tbl.tableNumber}") }
                        )
                    }
                }
            }

            // Dynamic custom fields
            state.vendor?.customFields?.filter(isFieldVisible)?.forEach { field ->
                OutlinedTextField(
                    value = state.customFieldValues[field.id] ?: "",
                    onValueChange = { onCustomFieldChange(field.id, it) },
                    label = { Text(field.label + if (field.required) " *" else "") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = state.customerNote,
                onValueChange = onNoteChange,
                label = { Text("Customer Note (optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Subtotal")
                Text("₹${"%.2f".format(state.subtotal)}")
            }
            if (state.taxAmount > 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(state.vendor?.taxName ?: "Tax")
                    Text("₹${"%.2f".format(state.taxAmount)}")
                }
            }
            if (state.serviceChargeAmount > 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(state.vendor?.serviceChargeName ?: "Service Charge")
                    Text("₹${"%.2f".format(state.serviceChargeAmount)}")
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Grand Total (Cash)", fontWeight = FontWeight.Bold)
                Text("₹${"%.2f".format(state.grandTotal)}", fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = onSubmit,
                enabled = !state.isSubmitting,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (state.isSubmitting) CircularProgressIndicator(modifier = Modifier.size(20.dp))
                else Text("Place Order", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
