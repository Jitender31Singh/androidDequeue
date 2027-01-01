package com.appvendor.feature_orders.presentation.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appvendor.core.datastore.UserPreferences
import com.appvendor.core.network.ApiResult
import com.appvendor.feature_orders.data.repository.OrderRepository
import com.appvendor.feature_orders.domain.model.Order
import com.appvendor.feature_orders.domain.model.OrderStatus
import com.appvendor.feature_settings.data.repository.SettingsRepository
import com.appvendor.feature_shop_profile.data.repository.ShopProfileRepository
import com.appvendor.feature_workflow.domain.WorkflowStateLoader
import com.appvendor.feature_workflow.domain.cache.WorkflowCache
import com.appvendor.feature_workflow.domain.model.WorkflowMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OrderDetailViewModel @Inject constructor(
    private val repository: OrderRepository,
    private val userPreferences: UserPreferences,
    private val shopProfileRepository: ShopProfileRepository,
    private val settingsRepository: SettingsRepository,
    private val workflowCache: WorkflowCache,
    private val workflowStateLoader: WorkflowStateLoader,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val orderId: String = checkNotNull(savedStateHandle["orderId"])

    private val _state = MutableStateFlow(OrderDetailState())
    val state: StateFlow<OrderDetailState> = _state.asStateFlow()

    init {
        loadOrder()
        observePermissions()
        loadVendorData()
    }

    // ── Vendor Data ───────────────────────────────────────────────────────────

    private fun loadVendorData() {
        viewModelScope.launch {
            var vendorCode: String? = null
            when (val result = shopProfileRepository.getVendorDetails()) {
                is ApiResult.Success -> {
                    _state.update { it.copy(vendorDetails = result.data) }
                    vendorCode = result.data.vendorCode
                }
                else -> {}
            }
            when (val result = settingsRepository.getSettings()) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            settingsData = result.data,
                            printerConfig = result.data.printerSettings ?: it.printerConfig
                        )
                    }
                }
                else -> {
                    if (!vendorCode.isNullOrBlank()) {
                        when (val pubResult = settingsRepository.getPublicSettings(vendorCode)) {
                            is ApiResult.Success -> {
                                _state.update {
                                    it.copy(
                                        settingsData = pubResult.data,
                                        printerConfig = pubResult.data.printerSettings ?: it.printerConfig
                                    )
                                }
                            }
                            else -> {}
                        }
                    }
                }
            }
            when (val result = shopProfileRepository.getPrinterConfig()) {
                is ApiResult.Success -> _state.update { it.copy(printerConfig = result.data) }
                else -> {}
            }
        }
    }

    // ── Permissions ───────────────────────────────────────────────────────────

    private fun observePermissions() {
        viewModelScope.launch {
            combine(
                userPreferences.userPermissions,
                userPreferences.userRoles,
                userPreferences.userRoleIds,
                userPreferences.userShopName,
                userPreferences.orderVisibilityStatuses
            ) { permissions, roles, roleIds, shopName, visibilityStatuses ->
                listOf(permissions, roles, roleIds, shopName, visibilityStatuses)
            }.collect { values ->
                @Suppress("UNCHECKED_CAST")
                _state.update {
                    it.copy(
                        userPermissions = values[0] as Set<String>,
                        userRoles = values[1] as Set<String>,
                        userRoleIds = values[2] as Set<String>,
                        shopName = values[3] as? String ?: "DeQueue Shop",
                        orderVisibilityStatuses = values[4] as Set<String>
                    )
                }
            }
        }
    }

    // ── Order ─────────────────────────────────────────────────────────────────

    private fun loadOrder() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            
            // Ensure workflow is loaded synchronously before checking visibility
            val modeStr = userPreferences.workflowMode.firstOrNull() ?: "DEFAULT"
            val json = userPreferences.workflowJson.firstOrNull()
            workflowStateLoader.loadFromPersistedData(modeStr, json)
            _state.update {
                it.copy(
                    workflowMode = workflowCache.mode,
                    workflowStatuses = workflowCache.sortedStatuses
                )
            }

            when (val result = repository.getOrderById(orderId)) {
                is ApiResult.Success -> {
                    val order = result.data
                    val isCustom = workflowCache.mode == WorkflowMode.CUSTOM

                    if (isCustom) {
                        // CUSTOM mode: check visibleToRoleIds
                        val userRoleIds = userPreferences.userRoleIds.firstOrNull() ?: emptySet()
                        val isVisible = workflowCache.isOrderVisibleForRoleIds(order.customStatusId, userRoleIds)
                        if (!isVisible) {
                            _state.update {
                                it.copy(
                                    isLoading = false,
                                    order = null,
                                    error = "This order is in '${order.customStatusLabel ?: order.customStatusId}' state, which is not visible to your role."
                                )
                            }
                        } else {
                            _state.update { it.copy(isLoading = false, order = order) }
                        }
                    } else {
                        // DEFAULT mode: check orderVisibilityStatuses
                        val visibilityStatuses = userPreferences.orderVisibilityStatuses.firstOrNull() ?: emptySet()
                        if (visibilityStatuses.isNotEmpty() && !visibilityStatuses.contains(order.status.name)) {
                            _state.update {
                                it.copy(
                                    isLoading = false,
                                    order = null,
                                    error = "This order is currently in ${order.status.displayLabel()} state, which is assigned to another role."
                                )
                            }
                        } else {
                            _state.update { it.copy(isLoading = false, order = order) }
                        }
                    }
                }
                is ApiResult.Error -> _state.update { it.copy(isLoading = false, error = result.message) }
                is ApiResult.Loading -> {}
            }
        }
    }

    // ── Status Updates ────────────────────────────────────────────────────────

    /**
     * CUSTOM mode: advance to a specific next status slug.
     * Called from the bottom bar with the chosen next customStatusId.
     */
    fun advanceCustomStatus(nextCustomStatusId: String) {
        viewModelScope.launch {
            _state.update { it.copy(isUpdating = true) }
            when (val result = repository.updateCustomStatus(orderId, nextCustomStatusId)) {
                is ApiResult.Success -> {
                    val nextLabel = workflowCache.findStatus(nextCustomStatusId)?.label ?: nextCustomStatusId
                    _state.update {
                        it.copy(
                            isUpdating = false,
                            order = result.data,
                            successMessage = "Status updated to $nextLabel"
                        )
                    }
                }
                is ApiResult.Error -> _state.update { it.copy(isUpdating = false, error = result.message) }
                is ApiResult.Loading -> {}
            }
        }
    }

    /**
     * DEFAULT mode: advance through the fixed 5-step pipeline.
     */
    fun advanceStatus() {
        val currentOrder = _state.value.order ?: return
        viewModelScope.launch {
            _state.update { it.copy(isUpdating = true) }
            val result = when (currentOrder.status) {
                OrderStatus.PENDING -> repository.acceptOrder(orderId)
                OrderStatus.ACCEPTED -> repository.prepareOrder(orderId)
                OrderStatus.PREPARING -> repository.markReady(orderId)
                OrderStatus.READY -> repository.completeOrder(orderId)
                else -> {
                    _state.update { it.copy(isUpdating = false) }
                    return@launch
                }
            }
            val nextStatus = currentOrder.status.nextStatus()
            when (result) {
                is ApiResult.Success -> {
                    val config = _state.value.printerConfig
                    val shouldAutoPrint = config?.enabled == true &&
                            ((nextStatus == OrderStatus.READY && config.autoPrintOnReady) ||
                                    (nextStatus == OrderStatus.COMPLETED && config.autoPrintOnComplete))
                    _state.update {
                        it.copy(
                            isUpdating = false,
                            order = result.data,
                            successMessage = "Order updated to ${nextStatus?.displayLabel() ?: "next status"}",
                            triggerAutoPrint = shouldAutoPrint
                        )
                    }
                }
                is ApiResult.Error -> _state.update { it.copy(isUpdating = false, error = result.message) }
                is ApiResult.Loading -> {}
            }
        }
    }

    fun clearAutoPrintTrigger() {
        _state.update { it.copy(triggerAutoPrint = false) }
    }

    fun cancelOrder() {
        viewModelScope.launch {
            _state.update { it.copy(isUpdating = true) }
            when (val result = repository.cancelOrder(orderId)) {
                is ApiResult.Success -> _state.update {
                    it.copy(isUpdating = false, order = result.data, successMessage = "Order cancelled")
                }
                is ApiResult.Error -> _state.update { it.copy(isUpdating = false, error = result.message) }
                is ApiResult.Loading -> {}
            }
        }
    }

    fun dismissMessages() = _state.update { it.copy(error = null, successMessage = null) }

    fun generateBill(order: Order) {
        _state.update { it.copy(successMessage = "Opening print dialog...") }
    }
}
