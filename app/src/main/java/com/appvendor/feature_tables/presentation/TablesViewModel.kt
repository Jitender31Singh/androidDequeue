package com.appvendor.feature_tables.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appvendor.core.datastore.UserPreferences
import com.appvendor.core.network.ApiResult
import com.appvendor.feature_tables.data.remote.dto.MergedBillDto
import com.appvendor.feature_tables.data.remote.dto.TableDto
import com.appvendor.feature_tables.data.repository.TableSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TablesState(
    val tables: List<TableDto> = emptyList(),
    val filteredTables: List<TableDto> = emptyList(),
    val sections: List<String> = emptyList(),
    val selectedSection: String? = null,
    val selectedStatus: String? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null,
    val selectedTable: TableDto? = null,
    val mergedBill: MergedBillDto? = null,
    val isActionLoading: Boolean = false,
    val userRoles: Set<String> = emptySet(),
    val userPermissions: Set<String> = emptySet()
) {
    val occupancyPercent: Int
        get() = if (tables.isEmpty()) 0 else (tables.count { it.status == "OCCUPIED" } * 100) / tables.size
}

@HiltViewModel
class TablesViewModel @Inject constructor(
    private val repository: TableSessionRepository,
    private val userPreferences: UserPreferences
) : ViewModel() {

    private val _state = MutableStateFlow(TablesState())
    val state: StateFlow<TablesState> = _state.asStateFlow()

    init {
        observeAuth()
        loadTables()
    }

    private fun observeAuth() {
        viewModelScope.launch {
            combine(userPreferences.userRoles, userPreferences.userPermissions) { roles, perms ->
                roles to perms
            }.collect { (roles, perms) ->
                _state.update { it.copy(userRoles = roles, userPermissions = perms) }
            }
        }
    }

    fun loadTables(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = !isRefresh && it.tables.isEmpty(),
                    isRefreshing = isRefresh,
                    error = null
                )
            }
            when (val res = repository.getTables()) {
                is ApiResult.Success -> {
                    val tables = res.data
                    val sections = tables.mapNotNull { it.section?.takeIf { s -> s.isNotBlank() } }.distinct().sorted()
                    _state.update {
                        it.copy(
                            tables = tables,
                            sections = sections,
                            isLoading = false,
                            isRefreshing = false,
                            selectedTable = it.selectedTable?.let { sel -> tables.find { t -> t.id == sel.id } }
                        )
                    }
                    applyFilters()
                }
                is ApiResult.Error -> _state.update {
                    it.copy(isLoading = false, isRefreshing = false, error = res.message)
                }
                is ApiResult.Loading -> {}
            }
        }
    }

    fun updateSearch(query: String) {
        _state.update { it.copy(searchQuery = query) }
        applyFilters()
    }

    fun selectSection(section: String?) {
        _state.update { it.copy(selectedSection = section) }
        applyFilters()
    }

    fun selectStatus(status: String?) {
        _state.update { it.copy(selectedStatus = status) }
        applyFilters()
    }

    private fun applyFilters() {
        val s = _state.value
        val q = s.searchQuery.trim()
        val filtered = s.tables.filter { t ->
            val matchQuery = q.isEmpty() ||
                t.tableNumber.contains(q, ignoreCase = true) ||
                (t.tableName?.contains(q, ignoreCase = true) == true) ||
                (t.section?.contains(q, ignoreCase = true) == true)
            val matchSection = s.selectedSection == null || t.section == s.selectedSection
            val matchStatus = s.selectedStatus == null || t.status.equals(s.selectedStatus, ignoreCase = true)
            matchQuery && matchSection && matchStatus
        }
        _state.update { it.copy(filteredTables = filtered) }
    }

    fun selectTable(table: TableDto?) {
        _state.update { it.copy(selectedTable = table, mergedBill = null) }
    }

    fun updateTableStatus(tableId: String, status: String) {
        viewModelScope.launch {
            _state.update { it.copy(isActionLoading = true, error = null) }
            when (val res = repository.updateTableStatus(tableId, status)) {
                is ApiResult.Success -> {
                    _state.update { it.copy(isActionLoading = false, successMessage = "Table marked $status") }
                    loadTables(isRefresh = true)
                }
                is ApiResult.Error -> _state.update { it.copy(isActionLoading = false, error = res.message) }
                is ApiResult.Loading -> {}
            }
        }
    }

    fun loadMergedBill(tableId: String) {
        viewModelScope.launch {
            _state.update { it.copy(isActionLoading = true, error = null) }
            when (val res = repository.getMergedBill(tableId)) {
                is ApiResult.Success -> _state.update { it.copy(isActionLoading = false, mergedBill = res.data) }
                is ApiResult.Error -> _state.update { it.copy(isActionLoading = false, error = res.message) }
                is ApiResult.Loading -> {}
            }
        }
    }

    fun completeMergedBill(tableId: String, billId: String?, markPaid: Boolean = true, markTableFree: Boolean = true) {
        viewModelScope.launch {
            _state.update { it.copy(isActionLoading = true, error = null) }
            when (val res = repository.completeMergedBill(tableId, markPaid, markTableFree, billId)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            isActionLoading = false,
                            mergedBill = null,
                            selectedTable = null,
                            successMessage = "Table bill settled & completed"
                        )
                    }
                    loadTables(isRefresh = true)
                }
                is ApiResult.Error -> _state.update { it.copy(isActionLoading = false, error = res.message) }
                is ApiResult.Loading -> {}
            }
        }
    }

    fun recordSessionPayment(sessionId: String, amount: Double, source: String) {
        viewModelScope.launch {
            _state.update { it.copy(isActionLoading = true, error = null) }
            when (val res = repository.recordSessionPayment(sessionId, amount, source)) {
                is ApiResult.Success -> {
                    _state.update { it.copy(isActionLoading = false, successMessage = "Payment recorded ($source)") }
                    loadTables(isRefresh = true)
                }
                is ApiResult.Error -> _state.update { it.copy(isActionLoading = false, error = res.message) }
                is ApiResult.Loading -> {}
            }
        }
    }

    fun transferTable(sessionId: String, targetTableId: String) {
        viewModelScope.launch {
            _state.update { it.copy(isActionLoading = true, error = null) }
            when (val res = repository.transferTable(sessionId, targetTableId)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(isActionLoading = false, selectedTable = null, successMessage = "Table transferred")
                    }
                    loadTables(isRefresh = true)
                }
                is ApiResult.Error -> _state.update { it.copy(isActionLoading = false, error = res.message) }
                is ApiResult.Loading -> {}
            }
        }
    }

    fun dismissMergedBill() = _state.update { it.copy(mergedBill = null) }
    fun clearMessages() = _state.update { it.copy(error = null, successMessage = null) }
}
