package com.appvendor.feature_orders.presentation.active

import android.annotation.SuppressLint
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appvendor.core.datastore.UserPreferences
import com.appvendor.core.network.ApiResult
import com.appvendor.feature_auth.domain.model.AppRolePolicy
import com.appvendor.feature_orders.data.repository.OrderRepository
import com.appvendor.feature_orders.domain.model.OrderStatus
import com.appvendor.feature_orders.domain.model.OrderSummary
import com.appvendor.feature_workflow.data.repository.WorkflowRepository
import com.appvendor.feature_workflow.domain.WorkflowStateLoader
import com.appvendor.feature_workflow.domain.cache.WorkflowCache
import com.appvendor.feature_workflow.domain.model.WorkflowMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import ua.naiksoftware.stomp.Stomp
import ua.naiksoftware.stomp.StompClient
import javax.inject.Inject

@HiltViewModel
class ActiveOrdersViewModel @Inject constructor(
    private val repository: OrderRepository,
    private val workflowRepository: WorkflowRepository,
    private val workflowCache: WorkflowCache,
    private val workflowStateLoader: WorkflowStateLoader,
    private val userPreferences: UserPreferences
) : ViewModel() {

    private val _state = MutableStateFlow(ActiveOrdersState())
    val state: StateFlow<ActiveOrdersState> = _state.asStateFlow()

    private var stompClient: StompClient? = null
    @Volatile
    private var isWsConnected: Boolean = false
    @Volatile
    private var isDisposed: Boolean = false
    private var lifecycleDisposable: io.reactivex.disposables.Disposable? = null
    private var topicDisposable: io.reactivex.disposables.Disposable? = null
    private var reconnectJob: kotlinx.coroutines.Job? = null

    init {
        observePreferences()
        loadWorkflow()
        loadActiveOrders()
        setupWebSocket()
        startTimersAndFallbackPolling()
    }

    private fun startTimersAndFallbackPolling() {
        viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                _state.update { it.copy(timerTick = System.currentTimeMillis()) }
                if (!isWsConnected) {
                    loadActiveOrders()
                }
            }
        }
    }

    // ── Workflow ───────────────────────────────────────────────────────────────

    /** Re-fetches workflow from API and updates cache. Call on app resume. */
    fun refreshWorkflow() {
        viewModelScope.launch {
            when (val result = workflowRepository.getWorkflow()) {
                is ApiResult.Success -> {
                    val workflow = result.data
                    workflowCache.update(workflow)
                    userPreferences.saveWorkflow(
                        workflow.mode.name,
                        workflowStateLoader.serializeStatuses(workflow.statuses)
                    )
                    _state.update {
                        it.copy(
                            workflowMode = workflow.mode,
                            workflowStatuses = workflow.statuses
                        )
                    }
                    applyFilters()
                }
                else -> { /* Use cached */ }
            }
        }
    }

    private fun loadWorkflow() {
        viewModelScope.launch {
            // First: populate from persisted data for instant UI
            val mode = userPreferences.workflowMode.firstOrNull() ?: "DEFAULT"
            val json = userPreferences.workflowJson.firstOrNull()
            workflowStateLoader.loadFromPersistedData(mode, json)
            _state.update {
                it.copy(
                    workflowMode = workflowCache.mode,
                    workflowStatuses = workflowCache.sortedStatuses
                )
            }
            // Then: fetch fresh from API
            refreshWorkflow()
        }
    }

    // ── Preferences ───────────────────────────────────────────────────────────

    private fun observePreferences() {
        viewModelScope.launch {
            combine(
                userPreferences.userPermissions,
                userPreferences.userRoles,
                userPreferences.userRoleIds,
                userPreferences.orderVisibilityStatuses
            ) { permissions, roles, roleIds, visibilityStatuses ->
                listOf(permissions, roles, roleIds, visibilityStatuses)
            }.collect { values ->
                @Suppress("UNCHECKED_CAST")
                _state.update {
                    it.copy(
                        userPermissions = values[0] as Set<String>,
                        userRoles = values[1] as Set<String>,
                        userRoleIds = values[2] as Set<String>,
                        orderVisibilityStatuses = values[3] as Set<String>
                    )
                }
                applyFilters()
            }
        }
    }

    // ── Orders ────────────────────────────────────────────────────────────────

    fun loadActiveOrders() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = it.orders.isEmpty(), error = null) }
            when (val result = repository.getActiveOrders()) {
                is ApiResult.Success -> {
                    _state.update { it.copy(isLoading = false, orders = result.data) }
                    applyFilters()
                }
                is ApiResult.Error -> _state.update { it.copy(isLoading = false, error = result.message) }
                is ApiResult.Loading -> {}
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true) }
            when (val result = repository.getActiveOrders()) {
                is ApiResult.Success -> {
                    _state.update { it.copy(isRefreshing = false, orders = result.data) }
                    applyFilters()
                }
                is ApiResult.Error -> _state.update { it.copy(isRefreshing = false, error = result.message) }
                is ApiResult.Loading -> {}
            }
        }
    }

    // ── Filters ───────────────────────────────────────────────────────────────

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
        applyFilters()
    }

    /** Used in DEFAULT mode */
    fun updateFilterStatus(status: OrderStatus?) {
        _state.update { it.copy(filterStatus = status, filterCustomStatusId = null) }
        applyFilters()
    }

    /** Used in CUSTOM mode */
    fun updateFilterCustomStatus(customStatusId: String?) {
        _state.update { it.copy(filterCustomStatusId = customStatusId, filterStatus = null) }
        applyFilters()
    }

    fun updateFilterOrderType(orderType: String?) {
        _state.update { it.copy(filterOrderType = orderType) }
        applyFilters()
    }

    fun updateFilterPayment(payment: String?) {
        _state.update { it.copy(filterPayment = payment) }
        applyFilters()
    }

    fun updateSortOption(option: OrderSortOption) {
        _state.update { it.copy(sortOption = option) }
        applyFilters()
    }

    fun toggleViewMode() {
        _state.update {
            it.copy(viewMode = if (it.viewMode == OrderViewMode.CARDS) OrderViewMode.COMPACT else OrderViewMode.CARDS)
        }
    }

    fun dismissWaiterCallBanner() = _state.update { it.copy(waiterCallBanner = null) }
    fun dismissBillRequestedBanner() = _state.update { it.copy(billRequestedBanner = null) }

    private fun applyFilters() {
        val s = _state.value
        val query = s.searchQuery.trim()
        val isCustom = s.workflowMode == WorkflowMode.CUSTOM

        val filtered = s.orders.filter { order ->
            // 1. Search by queueNumber, tableNumber, tableName, section
            val matchesQuery = query.isEmpty() ||
                order.queueNumber.contains(query, ignoreCase = true) ||
                (order.tableNumber?.contains(query, ignoreCase = true) == true) ||
                (order.tableName?.contains(query, ignoreCase = true) == true) ||
                (order.section?.contains(query, ignoreCase = true) == true)

            // 2. Visibility
            val matchesVisibility = if (isCustom) {
                workflowCache.isOrderVisibleForRoleIds(order.customStatusId, s.userRoleIds)
            } else {
                isDefaultStatusVisible(order.status, s.orderVisibilityStatuses)
            }

            // 3. Active filter chip
            val matchesFilter = if (isCustom) {
                s.filterCustomStatusId == null || order.customStatusId == s.filterCustomStatusId
            } else {
                s.filterStatus == null || order.status == s.filterStatus
            }

            // 4. Order Type filter (ignored for Kitchen)
            val matchesOrderType = AppRolePolicy.isKitchen(s.userRoles) ||
                s.filterOrderType == null ||
                order.orderType.equals(s.filterOrderType, ignoreCase = true)

            // 5. Payment filter (ignored for Kitchen)
            val matchesPayment = if (!AppRolePolicy.hasPriceAccess(s.userRoles) || s.filterPayment == null) {
                true
            } else {
                when (s.filterPayment) {
                    "PAID" -> order.paymentStatus.equals("PAID", ignoreCase = true)
                    "UNPAID" -> !order.paymentStatus.equals("PAID", ignoreCase = true)
                    "ONLINE" -> order.paymentSource.equals("ONLINE", ignoreCase = true) || order.paymentSource.equals("CASHFREE", ignoreCase = true)
                    "OFFLINE" -> order.paymentSource.equals("CASH", ignoreCase = true) || order.paymentSource.equals("OFFLINE", ignoreCase = true)
                    else -> true
                }
            }

            matchesQuery && matchesVisibility && matchesFilter && matchesOrderType && matchesPayment
        }

        val sorted = when (s.sortOption) {
            OrderSortOption.WAITING -> filtered.sortedBy { it.createdAt }
            OrderSortOption.NEWEST -> filtered.sortedByDescending { it.createdAt }
            OrderSortOption.OLDEST -> filtered.sortedBy { it.createdAt }
            OrderSortOption.VALUE -> filtered.sortedByDescending { it.totalAmount }
        }

        _state.update { it.copy(filteredOrders = sorted) }
    }

    private fun isDefaultStatusVisible(status: OrderStatus, allowedStatuses: Set<String>): Boolean {
        if (allowedStatuses.isEmpty()) return true
        return allowedStatuses.contains(status.name)
    }

    // ── Status Updates ────────────────────────────────────────────────────────

    /** CUSTOM mode: advance to a specific next status */
    fun updateCustomStatus(orderId: String, customStatusId: String) {
        if (orderId in _state.value.updatingOrderIds) return
        viewModelScope.launch {
            _state.update { it.copy(updatingOrderIds = it.updatingOrderIds + orderId) }
            try {
                when (val result = repository.updateCustomStatus(orderId, customStatusId)) {
                    is ApiResult.Success -> loadActiveOrders()
                    is ApiResult.Error -> _state.update { it.copy(error = result.message) }
                    is ApiResult.Loading -> {}
                }
            } finally {
                _state.update { it.copy(updatingOrderIds = it.updatingOrderIds - orderId) }
            }
        }
    }

    /** DEFAULT mode: advance to next status using the correct action endpoint */
    fun advanceDefaultStatus(orderId: String, currentStatus: OrderStatus) {
        if (orderId in _state.value.updatingOrderIds) return
        viewModelScope.launch {
            _state.update { it.copy(updatingOrderIds = it.updatingOrderIds + orderId) }
            try {
                val result = when (currentStatus) {
                    OrderStatus.PENDING -> repository.acceptOrder(orderId)
                    OrderStatus.ACCEPTED -> repository.prepareOrder(orderId)
                    OrderStatus.PREPARING -> repository.markReady(orderId)
                    OrderStatus.READY -> repository.completeOrder(orderId)
                    else -> return@launch
                }
                when (result) {
                    is ApiResult.Success -> loadActiveOrders()
                    is ApiResult.Error -> _state.update { it.copy(error = result.message) }
                    is ApiResult.Loading -> {}
                }
            } finally {
                _state.update { it.copy(updatingOrderIds = it.updatingOrderIds - orderId) }
            }
        }
    }

    fun cancelOrder(orderId: String) {
        if (orderId in _state.value.updatingOrderIds) return
        viewModelScope.launch {
            _state.update { it.copy(updatingOrderIds = it.updatingOrderIds + orderId) }
            try {
                when (val result = repository.cancelOrder(orderId)) {
                    is ApiResult.Success -> loadActiveOrders()
                    is ApiResult.Error -> _state.update { it.copy(error = result.message) }
                    is ApiResult.Loading -> {}
                }
            } finally {
                _state.update { it.copy(updatingOrderIds = it.updatingOrderIds - orderId) }
            }
        }
    }

    // ── WebSocket ─────────────────────────────────────────────────────────────

    @SuppressLint("CheckResult")
    private fun setupWebSocket() {
        viewModelScope.launch {
            val vendorId = userPreferences.userVendorId.firstOrNull() ?: return@launch
            val token = userPreferences.userToken.firstOrNull() ?: ""

            val baseUrl = com.appvendor.core.utils.Constants.BASE_URL
            val wsUrl = baseUrl.replace("http://", "ws://").replace("https://", "wss://") + "ws/websocket"

            val httpHeaders = mapOf("Authorization" to "Bearer $token")
            stompClient = Stomp.over(Stomp.ConnectionProvider.OKHTTP, wsUrl, httpHeaders)
            stompClient?.withClientHeartbeat(10000)?.withServerHeartbeat(10000)

            lifecycleDisposable = stompClient?.lifecycle()?.subscribe { event ->
                when (event.type) {
                    ua.naiksoftware.stomp.dto.LifecycleEvent.Type.OPENED -> {
                        isWsConnected = true
                        println("STOMP active orders connection opened")
                    }
                    ua.naiksoftware.stomp.dto.LifecycleEvent.Type.CLOSED -> {
                        isWsConnected = false
                        if (isDisposed) return@subscribe
                        println("STOMP active orders connection closed, attempting to reconnect...")
                        reconnectJob?.cancel()
                        reconnectJob = viewModelScope.launch {
                            kotlinx.coroutines.delay(3000)
                            if (isDisposed) return@launch
                            val reconnectToken = userPreferences.userToken.firstOrNull()
                            if (!reconnectToken.isNullOrBlank()) {
                                val headers = listOf(ua.naiksoftware.stomp.dto.StompHeader("Authorization", "Bearer $reconnectToken"))
                                stompClient?.connect(headers)
                            }
                        }
                    }
                    ua.naiksoftware.stomp.dto.LifecycleEvent.Type.ERROR -> {
                        isWsConnected = false
                        event.exception?.printStackTrace()
                    }
                    else -> {}
                }
            }

            val headers = listOf(ua.naiksoftware.stomp.dto.StompHeader("Authorization", "Bearer $token"))
            stompClient?.connect(headers)

            val currentUserId = userPreferences.userId.firstOrNull()
            topicDisposable = stompClient?.topic("/topic/vendor/$vendorId")?.subscribe({ stompMessage ->
                handleWebSocketPayload(stompMessage.payload ?: "", currentUserId)
            }, { it.printStackTrace() })
        }
    }

    private fun handleWebSocketPayload(payload: String, currentUserId: String?) {
        runCatching {
            val json = JSONObject(payload)
            val type = json.optString("type", "ORDER_UPDATE")
            val eventType = json.optString("eventType", "")
            when (type) {
                "WAITER_CALLED" -> {
                    val targets = json.optJSONArray("targetWaiterIds")
                    val isTargeted = targets == null || targets.length() == 0 ||
                        (currentUserId != null && (0 until targets.length()).any { targets.optString(it) == currentUserId })
                    if (isTargeted && AppRolePolicy.isWaiter(_state.value.userRoles)) {
                        val tableNum = json.optString("tableNumber", json.optString("tableName", ""))
                        val queueNum = json.optString("queueNumber", "")
                        val banner = buildString {
                            if (tableNum.isNotBlank()) append("Table $tableNum") else append("A table")
                            if (queueNum.isNotBlank()) append(" (Order #$queueNum)")
                            append(" is calling a waiter!")
                        }
                        _state.update { it.copy(waiterCallBanner = banner) }
                    }
                }
                "ORDER_SESSION_UPDATE" -> {
                    if (eventType == "BILL_REQUESTED") {
                        val billNumber = json.optString("billNumber", "")
                        val dueAmount = json.optDouble("dueAmount", 0.0)
                        val msg = "Bill Requested${if (billNumber.isNotBlank()) " (#$billNumber)" else ""}" +
                            if (dueAmount > 0 && AppRolePolicy.hasPriceAccess(_state.value.userRoles)) " — ₹${"%.2f".format(dueAmount)}" else ""
                        _state.update { it.copy(billRequestedBanner = msg) }
                    }
                    loadActiveOrders()
                }
                "TABLE_UPDATE" -> {
                    if (eventType == "TABLE_ORDERS_COMPLETED") {
                        loadActiveOrders()
                    }
                }
                else -> loadActiveOrders()
            }
        }.onFailure {
            loadActiveOrders()
        }
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    override fun onCleared() {
        super.onCleared()
        isDisposed = true
        reconnectJob?.cancel()
        lifecycleDisposable?.dispose()
        topicDisposable?.dispose()
        stompClient?.disconnect()
    }
}
