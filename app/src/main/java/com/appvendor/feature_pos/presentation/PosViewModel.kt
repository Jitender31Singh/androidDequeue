package com.appvendor.feature_pos.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appvendor.core.datastore.UserPreferences
import com.appvendor.core.network.ApiResult
import com.appvendor.core.network.GsonListParser
import com.appvendor.core.network.safeApiCall
import com.appvendor.feature_pos.data.remote.PosApiService
import com.appvendor.feature_pos.data.remote.dto.*
import com.appvendor.feature_shop_profile.data.remote.ShopProfileApiService
import com.appvendor.feature_tables.data.remote.dto.TableDto
import com.appvendor.feature_tables.data.repository.TableSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PosCartItem(
    val key: String,
    val item: PosMenuItemDto,
    val quantity: Int,
    val selectedCustomizations: Map<String, List<PosCustomizationOptionDto>> = emptyMap()
) {
    val unitPriceWithCustomizations: Double
        get() = item.price + selectedCustomizations.values.flatten().sumOf { it.additionalPrice }
    val lineTotal: Double
        get() = unitPriceWithCustomizations * quantity
}

data class PosState(
    val vendorCode: String? = null,
    val vendor: PublicVendorDto? = null,
    val categories: List<PosCategoryDto> = emptyList(),
    val selectedCategoryId: String? = null,
    val searchQuery: String = "",
    val tables: List<TableDto> = emptyList(),
    val selectedTableId: String? = null,
    val selectedTableNumber: String? = null,
    val cart: List<PosCartItem> = emptyList(),
    val customerNote: String = "",
    val customFieldValues: Map<String, String> = emptyMap(),
    val customizingItem: PosMenuItemDto? = null,
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val createdOrderQueueNumber: String? = null
) {
    val subtotal: Double get() = cart.sumOf { it.lineTotal }
    val taxAmount: Double
        get() = if (vendor?.taxEnabled == true) (subtotal * vendor.taxPercentage / 100.0) else 0.0
    val serviceChargeAmount: Double
        get() = if (vendor?.serviceChargeEnabled == true) (subtotal * vendor.serviceChargePercentage / 100.0) else 0.0
    val grandTotal: Double get() = subtotal + taxAmount + serviceChargeAmount
}

@HiltViewModel
class PosViewModel @Inject constructor(
    private val posApi: PosApiService,
    private val shopProfileApi: ShopProfileApiService,
    private val tableRepository: TableSessionRepository,
    private val userPreferences: UserPreferences,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _state = MutableStateFlow(
        PosState(
            selectedTableId = savedStateHandle.get<String>("tableId")?.takeIf { it.isNotBlank() },
            selectedTableNumber = savedStateHandle.get<String>("tableNumber")?.takeIf { it.isNotBlank() }
        )
    )
    val state: StateFlow<PosState> = _state.asStateFlow()

    init {
        loadPosData()
    }

    fun bindTable(tableId: String?, tableNumber: String?) {
        _state.update { it.copy(selectedTableId = tableId, selectedTableNumber = tableNumber) }
    }

    fun loadPosData() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            var vendorCode = userPreferences.userVendorCode.firstOrNull()
            if (vendorCode.isNullOrBlank()) {
                val me = safeApiCall { shopProfileApi.getVendorDetails() }
                if (me is ApiResult.Success) {
                    vendorCode = me.data.data?.vendorCode
                    vendorCode?.let { userPreferences.setVendorCode(it) }
                }
            }
            if (vendorCode.isNullOrBlank()) {
                _state.update { it.copy(isLoading = false, error = "Vendor code unavailable") }
                return@launch
            }

            val vendorRes = safeApiCall { posApi.getPublicVendor(vendorCode) }
            val menuRes = safeApiCall { posApi.getPublicMenuCategories(vendorCode) }
            val vendor = (vendorRes as? ApiResult.Success)?.data?.data
            val categories = (menuRes as? ApiResult.Success)?.data?.data?.let {
                GsonListParser.parseList<PosCategoryDto>(it, "categories", "content", "items")
            } ?: emptyList()

            val tables = if (vendor?.tableConfigEnabled == true || (userPreferences.tableConfigEnabled.firstOrNull() == true)) {
                (tableRepository.getTables() as? ApiResult.Success)?.data ?: emptyList()
            } else emptyList()

            _state.update {
                it.copy(
                    vendorCode = vendorCode,
                    vendor = vendor,
                    categories = categories,
                    selectedCategoryId = categories.firstOrNull()?.id,
                    tables = tables,
                    isLoading = false,
                    error = if (menuRes is ApiResult.Error) menuRes.message else null
                )
            }
        }
    }

    fun selectCategory(categoryId: String?) = _state.update { it.copy(selectedCategoryId = categoryId) }
    fun updateSearch(query: String) = _state.update { it.copy(searchQuery = query) }
    fun updateCustomerNote(note: String) = _state.update { it.copy(customerNote = note) }
    fun updateCustomField(fieldId: String, value: String) =
        _state.update { it.copy(customFieldValues = it.customFieldValues + (fieldId to value)) }

    fun openCustomization(item: PosMenuItemDto) {
        if (item.customizations.isEmpty()) {
            addItemToCart(item, emptyMap())
        } else {
            _state.update { it.copy(customizingItem = item) }
        }
    }

    fun dismissCustomization() = _state.update { it.copy(customizingItem = null) }

    fun addItemToCart(item: PosMenuItemDto, selected: Map<String, List<PosCustomizationOptionDto>>) {
        val signature = selected.entries.sortedBy { it.key }.joinToString("|") { (gId, opts) ->
            "$gId:" + opts.joinToString(",") { it.name }
        }
        val key = "${item.id}#$signature"
        _state.update { s ->
            val existing = s.cart.find { it.key == key }
            val updated = if (existing != null) {
                s.cart.map { if (it.key == key) it.copy(quantity = it.quantity + 1) else it }
            } else {
                s.cart + PosCartItem(key, item, 1, selected)
            }
            s.copy(cart = updated, customizingItem = null)
        }
    }

    fun updateQuantity(key: String, delta: Int) {
        _state.update { s ->
            val updated = s.cart.mapNotNull { item ->
                if (item.key != key) item
                else {
                    val nextQty = item.quantity + delta
                    if (nextQty <= 0) null else item.copy(quantity = nextQty)
                }
            }
            s.copy(cart = updated)
        }
    }

    fun submitOrder() {
        val s = _state.value
        val vendorCode = s.vendorCode ?: return
        if (s.cart.isEmpty()) {
            _state.update { it.copy(error = "Cart is empty") }
            return
        }
        if (s.vendor?.requireTableSelection == true && s.selectedTableId.isNullOrBlank()) {
            _state.update { it.copy(error = "Please select a table") }
            return
        }

        // Validate required visible customFields
        val visibleFields = s.vendor?.customFields?.filter { isFieldVisible(it, s.customFieldValues) } ?: emptyList()
        val missingRequired = visibleFields.firstOrNull { it.required && s.customFieldValues[it.id].isNullOrBlank() }
        if (missingRequired != null) {
            _state.update { it.copy(error = "${missingRequired.label} is required") }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, error = null) }
            val request = PosCreateOrderRequest(
                paymentSource = "CASH",
                items = s.cart.map { cartItem ->
                    PosOrderItemRequest(
                        menuItemId = cartItem.item.id,
                        quantity = cartItem.quantity,
                        customizations = cartItem.selectedCustomizations.map { (groupId, opts) ->
                            PosSelectedCustomizationRequest(
                                groupId = groupId,
                                selectedOptionNames = opts.map { it.name }
                            )
                        }
                    )
                },
                customerNote = s.customerNote.takeIf { it.isNotBlank() },
                customFields = s.customFieldValues.filterKeys { id -> visibleFields.any { it.id == id } },
                tableId = s.selectedTableId,
                tableNumber = s.selectedTableNumber,
                subtotal = s.subtotal,
                taxAmount = s.taxAmount,
                serviceChargeAmount = s.serviceChargeAmount,
                taxName = s.vendor?.taxName,
                serviceChargeName = s.vendor?.serviceChargeName
            )
            when (val res = safeApiCall { posApi.createOrder(vendorCode, request) }) {
                is ApiResult.Success -> {
                    val queueNo = res.data.data?.queueNumber ?: "Created"
                    _state.update {
                        it.copy(
                            isSubmitting = false,
                            cart = emptyList(),
                            customerNote = "",
                            createdOrderQueueNumber = queueNo
                        )
                    }
                }
                is ApiResult.Error -> _state.update { it.copy(isSubmitting = false, error = res.message) }
                is ApiResult.Loading -> {}
            }
        }
    }

    fun isFieldVisible(field: PublicCustomFieldDto, values: Map<String, String>): Boolean {
        val rule = field.visibilityRule ?: return true
        val depId = rule.dependsOnFieldId ?: return true
        val actual = values[depId] ?: ""
        return when (rule.operator?.lowercase()) {
            "equals" -> actual.equals(rule.value, ignoreCase = true)
            "not_equals" -> !actual.equals(rule.value, ignoreCase = true)
            else -> true
        }
    }

    fun clearStatus() = _state.update { it.copy(error = null, createdOrderQueueNumber = null) }
}
