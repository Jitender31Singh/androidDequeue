package com.appvendor.feature_pos.data.remote.dto

data class CustomFieldVisibilityRuleDto(
    val dependsOnFieldId: String? = null,
    val operator: String? = null, // "equals" | "not_equals"
    val value: String? = null
)

data class PublicCustomFieldDto(
    val id: String = "",
    val label: String = "",
    val type: String = "TEXT", // TEXT, SELECT, NUMBER, BOOLEAN
    val required: Boolean = false,
    val options: List<String> = emptyList(),
    val visibilityRule: CustomFieldVisibilityRuleDto? = null
)

data class PublicVendorDto(
    val vendorId: String? = null,
    val vendorCode: String? = null,
    val shopName: String? = null,
    val taxEnabled: Boolean = false,
    val taxName: String? = null,
    val taxPercentage: Double = 0.0,
    val serviceChargeEnabled: Boolean = false,
    val serviceChargeName: String? = null,
    val serviceChargePercentage: Double = 0.0,
    val tableConfigEnabled: Boolean = false,
    val requireTableSelection: Boolean = false,
    val orderAllowedTableStatuses: List<String> = emptyList(),
    val customFields: List<PublicCustomFieldDto> = emptyList()
)

data class PosCustomizationOptionDto(
    val id: String = "",
    val name: String = "",
    val additionalPrice: Double = 0.0,
    val available: Boolean = true
)

data class PosCustomizationGroupDto(
    val id: String = "",
    val name: String = "",
    val required: Boolean = false,
    val minSelection: Int = 0,
    val maxSelection: Int = 1,
    val options: List<PosCustomizationOptionDto> = emptyList()
)

data class PosMenuItemDto(
    val id: String = "",
    val name: String = "",
    val description: String? = null,
    val price: Double = 0.0,
    val imageUrl: String? = null,
    val available: Boolean = true,
    val visible: Boolean = true,
    val customizations: List<PosCustomizationGroupDto> = emptyList()
)

data class PosCategoryDto(
    val id: String = "",
    val name: String = "",
    val items: List<PosMenuItemDto> = emptyList()
)

data class PosSelectedCustomizationRequest(
    val groupId: String,
    val selectedOptionNames: List<String>
)

data class PosOrderItemRequest(
    val menuItemId: String,
    val quantity: Int,
    val customizations: List<PosSelectedCustomizationRequest> = emptyList()
)

data class PosCreateOrderRequest(
    val paymentSource: String = "CASH",
    val items: List<PosOrderItemRequest>,
    val customerNote: String? = null,
    val customFields: Map<String, String> = emptyMap(),
    val tableId: String? = null,
    val tableNumber: String? = null,
    val subtotal: Double,
    val taxAmount: Double,
    val serviceChargeAmount: Double,
    val taxName: String? = null,
    val serviceChargeName: String? = null
)
