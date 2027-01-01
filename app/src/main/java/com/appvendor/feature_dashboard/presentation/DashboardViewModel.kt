package com.appvendor.feature_dashboard.presentation

import android.annotation.SuppressLint
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appvendor.core.datastore.UserPreferences
import com.appvendor.core.network.ApiResult
import com.appvendor.core.network.safeApiCall
import com.appvendor.feature_dashboard.data.remote.DashboardApiService
import com.appvendor.feature_orders.data.repository.OrderRepository
import com.appvendor.feature_workflow.domain.cache.WorkflowCache
import com.appvendor.feature_workflow.domain.WorkflowStateLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import ua.naiksoftware.stomp.Stomp
import ua.naiksoftware.stomp.StompClient
import android.content.Context
import android.media.RingtoneManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

import com.appvendor.core.notifications.NotificationHelper
import com.appvendor.core.notifications.NotificationSoundType
import com.appvendor.core.notifications.OrderNotificationPolicy
import com.appvendor.feature_workflow.data.repository.WorkflowRepository

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val dashboardApi: DashboardApiService,
    private val orderRepository: OrderRepository,
    private val workflowRepository: WorkflowRepository,
    private val userPreferences: UserPreferences,
    private val workflowCache: WorkflowCache,
    private val workflowStateLoader: WorkflowStateLoader,
    private val notificationHelper: NotificationHelper
) : ViewModel() {

    private val _state = MutableStateFlow(DashboardState())
    val state: StateFlow<DashboardState> = _state.asStateFlow()

    private var stompClient: StompClient? = null
    @Volatile
    private var isDisposed = false
    private var lifecycleDisposable: io.reactivex.disposables.Disposable? = null
    private var topicDisposable: io.reactivex.disposables.Disposable? = null
    private var reconnectJob: Job? = null

    init {
        loadDashboard()
        setupWebSocket()
        observePreferences()
        // Wait for preferences to be collected, then load workflow
        viewModelScope.launch {
            loadWorkflow()
        }
    }

    private suspend fun loadWorkflow() {
        // 1. Load from persisted data first for immediate UI
        val mode = userPreferences.workflowMode.firstOrNull() ?: "DEFAULT"
        val json = userPreferences.workflowJson.firstOrNull()
        workflowStateLoader.loadFromPersistedData(mode, json)
        _state.update {
            it.copy(
                workflowMode = workflowCache.mode,
                workflowStatuses = workflowCache.sortedStatuses
            )
        }
        
        // 2. Fetch fresh from API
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
            }
            else -> { /* Use cached */ }
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            combine(
                userPreferences.userRoles,
                userPreferences.userRoleIds,
                userPreferences.orderVisibilityStatuses
            ) { roles, roleIds, visibilityStatuses ->
                listOf(roles, roleIds, visibilityStatuses)
            }.collect { values ->
                @Suppress("UNCHECKED_CAST")
                _state.update {
                    it.copy(
                        userRoles = values[0] as Set<String>,
                        userRoleIds = values[1] as Set<String>,
                        orderVisibilityStatuses = values[2] as Set<String>
                    )
                }
            }
        }
    }

    private fun loadDashboard() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            
            val dashboardResult = safeApiCall { dashboardApi.getDashboard() }
            val ordersResult = orderRepository.getActiveOrders()

            if (dashboardResult is ApiResult.Success) {
                _state.update { it.copy(dashboardData = dashboardResult.data.data) }
            } else if (dashboardResult is ApiResult.Error) {
                _state.update { it.copy(error = dashboardResult.message) }
            }

            if (ordersResult is ApiResult.Success) {
                _state.update { it.copy(activeOrders = ordersResult.data) }
            }
            
            _state.update { it.copy(isLoading = false) }
        }
    }

    fun refreshOrders() {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true, error = null) }
            
            val dashboardResult = safeApiCall { dashboardApi.getDashboard() }
            val ordersResult = orderRepository.getActiveOrders()

            if (dashboardResult is ApiResult.Success) {
                _state.update { it.copy(dashboardData = dashboardResult.data.data) }
            } else if (dashboardResult is ApiResult.Error) {
                _state.update { it.copy(error = dashboardResult.message) }
            }

            if (ordersResult is ApiResult.Success) {
                _state.update { it.copy(activeOrders = ordersResult.data) }
            }
            
            _state.update { it.copy(isRefreshing = false) }
        }
    }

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
                        println("STOMP connection opened")
                    }
                    ua.naiksoftware.stomp.dto.LifecycleEvent.Type.CLOSED -> {
                        if (isDisposed) return@subscribe
                        println("STOMP connection closed, attempting to reconnect...")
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
                        println("STOMP connection error")
                        event.exception?.printStackTrace()
                    }
                    else -> {}
                }
            }

            val headers = listOf(ua.naiksoftware.stomp.dto.StompHeader("Authorization", "Bearer $token"))
            stompClient?.connect(headers)

            val currentUserId = userPreferences.userId.firstOrNull()
            topicDisposable = stompClient?.topic("/topic/vendor/$vendorId")?.subscribe({ stompMessage ->
                val payload = stompMessage.payload ?: ""
                val json = runCatching { org.json.JSONObject(payload) }.getOrNull()
                fun extractField(vararg keys: String): String? {
                    val candidates = listOfNotNull(
                        json,
                        json?.optJSONObject("order"),
                        json?.optJSONObject("data")
                    )
                    for (obj in candidates) {
                        for (key in keys) {
                            val value = obj.optString(key, "")
                                .trim()
                                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                            if (value != null) return value
                        }
                    }
                    return null
                }

                val type = extractField("type") ?: "ORDER_UPDATE"
                val eventType = extractField("eventType") ?: ""
                val status = extractField("status", "orderStatus", "newStatus", "toStatus", "currentStatus", "updatedStatus") ?: ""
                val orderId = extractField("orderId", "id")
                val queueNumber = extractField("queueNumber", "orderNumber") ?: ""
                val roles = _state.value.userRoles

                when (type) {
                    "WAITER_CALLED" -> {
                        val targets = json?.optJSONArray("targetWaiterIds")
                        val isTargeted = targets == null || targets.length() == 0 ||
                            (currentUserId != null && (0 until targets.length()).any { targets.optString(it) == currentUserId })
                        if (isTargeted && com.appvendor.feature_auth.domain.model.AppRolePolicy.isWaiter(roles)) {
                            val tableNum = json?.optString("tableNumber", json.optString("tableName", "")) ?: ""
                            val dedupKey = "WAITER_CALLED:${orderId ?: ""}:$tableNum:$queueNumber"
                            notificationHelper.notifyEvent(
                                dedupKey = dedupKey,
                                notificationId = dedupKey.hashCode(),
                                title = "Waiter Called",
                                body = "${if (tableNum.isNotBlank()) "Table $tableNum" else "A table"}${if (queueNumber.isNotBlank()) " (Order #$queueNumber)" else ""} is calling a waiter!",
                                orderId = orderId,
                                soundType = NotificationSoundType.WAITER_CALL
                            )
                        }
                    }
                    "ORDER_SESSION_UPDATE" -> {
                        if (eventType == "BILL_REQUESTED" && com.appvendor.feature_auth.domain.model.AppRolePolicy.hasPriceAccess(roles)) {
                            val billNumber = json?.optString("billNumber", "") ?: ""
                            val dueAmount = json?.optDouble("dueAmount", 0.0) ?: 0.0
                            val dedupKey = "BILL_REQUESTED:${orderId ?: ""}:$billNumber"
                            notificationHelper.notifyEvent(
                                dedupKey = dedupKey,
                                notificationId = dedupKey.hashCode(),
                                title = "Bill Requested",
                                body = "Bill${if (billNumber.isNotBlank()) " #$billNumber" else ""} requested" +
                                    if (dueAmount > 0) " (₹${"%.2f".format(dueAmount)})" else "",
                                orderId = orderId,
                                soundType = NotificationSoundType.NONE
                            )
                        }
                        refreshOrders()
                    }
                    "TABLE_UPDATE" -> {
                        if (eventType == "TABLE_ORDERS_COMPLETED") {
                            refreshOrders()
                        }
                    }
                    else -> {
                        val customStatusObj = json?.optJSONObject("customStatus")
                            ?: json?.optJSONObject("order")?.optJSONObject("customStatus")
                            ?: json?.optJSONObject("data")?.optJSONObject("customStatus")
                        val customStatusId = extractField(
                            "customStatusId", "customToStatusId", "newCustomStatusId", "toCustomStatusId", "statusId", "toStatusId"
                        ) ?: customStatusObj?.optString("id", "")
                            ?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                        val customStatusLabel = extractField(
                            "customStatusLabel", "customToStatusLabel", "newCustomStatusLabel", "toCustomStatusLabel"
                        ) ?: customStatusObj?.optString("label", "")
                            ?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

                        viewModelScope.launch {
                            if (workflowCache.workflow == null) {
                                val mode = userPreferences.workflowMode.firstOrNull() ?: "DEFAULT"
                                val workflowJson = userPreferences.workflowJson.firstOrNull()
                                workflowStateLoader.loadFromPersistedData(mode, workflowJson)
                            }
                            val currentRoles = userPreferences.userRoles.firstOrNull() ?: _state.value.userRoles
                            val currentRoleIds = userPreferences.userRoleIds.firstOrNull() ?: _state.value.userRoleIds
                            val visibilityStatuses = userPreferences.orderVisibilityStatuses.firstOrNull()
                                ?: _state.value.orderVisibilityStatuses

                            val decision = OrderNotificationPolicy.resolveOrderNotification(
                                workflowMode = workflowCache.mode,
                                workflowStatuses = workflowCache.sortedStatuses,
                                orderVisibilityStatuses = visibilityStatuses,
                                userRoles = currentRoles,
                                userRoleIds = currentRoleIds,
                                type = type,
                                eventType = eventType,
                                orderId = orderId,
                                queueNumber = queueNumber,
                                status = status,
                                customStatusId = customStatusId,
                                customStatusLabel = customStatusLabel
                            )

                            Log.i(
                                "OrderNotify",
                                "WS payload=$payload mode=${workflowCache.mode} roles=$currentRoles " +
                                    "roleIds=$currentRoleIds visibility=$visibilityStatuses " +
                                    "resolvedStatus='$status' customStatusId=$customStatusId " +
                                    "-> ${decision?.let { "${it.title} (${it.soundType})" } ?: "SUPPRESSED"}"
                            )

                            if (decision != null) {
                                notificationHelper.notifyEvent(
                                    dedupKey = decision.dedupKey,
                                    notificationId = (orderId ?: decision.dedupKey).hashCode(),
                                    title = decision.title,
                                    body = decision.body,
                                    orderId = orderId,
                                    soundType = decision.soundType
                                )
                            }
                        }
                        refreshOrders()
                    }
                }
            }, { error ->
                error.printStackTrace()
            })
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    override fun onCleared() {
        super.onCleared()
        isDisposed = true
        reconnectJob?.cancel()
        lifecycleDisposable?.dispose()
        topicDisposable?.dispose()
        stompClient?.disconnect()
    }
}
