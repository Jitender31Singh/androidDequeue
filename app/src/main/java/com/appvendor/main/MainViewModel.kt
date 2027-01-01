package com.appvendor.main

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appvendor.core.datastore.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

import com.appvendor.core.network.safeApiCall
import com.appvendor.core.network.ApiResult
import com.appvendor.feature_auth.data.remote.AuthApiService
import com.appvendor.feature_auth.data.remote.dto.RefreshTokenRequest
import com.appvendor.feature_auth.domain.model.AppRolePolicy
import com.appvendor.feature_dashboard.data.remote.VendorApiService
import com.appvendor.feature_dashboard.data.remote.UpdateShopStatusRequest
import com.appvendor.feature_shop_profile.data.remote.ShopProfileApiService
import com.appvendor.feature_workflow.domain.cache.WorkflowCache
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.firstOrNull

@HiltViewModel
@SuppressLint("HardwareIds")
class MainViewModel @Inject constructor(
    private val userPreferences: UserPreferences,
    private val vendorApi: VendorApiService,
    private val shopProfileApi: ShopProfileApiService,
    private val authApiService: AuthApiService,
    private val workflowCache: WorkflowCache,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _isBusinessActive = MutableStateFlow(false)

    init {
        bootstrapVendorState()
        enforceStaffRole()
    }

    private fun enforceStaffRole() {
        viewModelScope.launch {
            userPreferences.userRoles.collect { roles ->
                if (roles.isNotEmpty() && !AppRolePolicy.isAllowedStaffRole(roles)) {
                    logout()
                }
            }
        }
    }

    private fun bootstrapVendorState() {
        viewModelScope.launch {
            when (val res = safeApiCall { shopProfileApi.getVendorDetails() }) {
                is ApiResult.Success -> {
                    val vendor = res.data.data ?: return@launch
                    _isBusinessActive.value = vendor.shopStatus.equals("OPEN", ignoreCase = true)
                    vendor.vendorCode?.let { userPreferences.setVendorCode(it) }
                    vendor.tableConfigEnabled?.let { userPreferences.setTableConfigEnabled(it) }
                    vendor.logo?.let { userPreferences.setLogoUrl(it) }
                }
                else -> {}
            }
        }
    }

    val state: StateFlow<MainState> = combine(
        userPreferences.userShopName,
        userPreferences.userName,
        _isBusinessActive,
        userPreferences.userEmail,
        userPreferences.logoUrl,
        userPreferences.userPermissions,
        userPreferences.userRoles,
        userPreferences.tableConfigEnabled,
        userPreferences.userVendorCode
    ) { args: Array<Any?> ->
        @Suppress("UNCHECKED_CAST")
        MainState(
            shopName = args[0] as String?,
            userName = args[1] as String?,
            isBusinessActive = args[2] as Boolean,
            userEmail = args[3] as String?,
            logoUrl = args[4] as String?,
            userPermissions = args[5] as Set<String>,
            userRoles = args[6] as Set<String>,
            tableConfigEnabled = args[7] as? Boolean ?: false,
            vendorCode = args[8] as? String,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainState(isLoading = true)
    )

    fun toggleBusinessActive() {
        val newStatus = !_isBusinessActive.value
        val statusString = if (newStatus) "OPEN" else "PAUSED"
        
        viewModelScope.launch {
            // Optimistically update UI
            _isBusinessActive.value = newStatus
            
            val result = safeApiCall { vendorApi.updateStatus(UpdateShopStatusRequest(statusString)) }
            if (result !is ApiResult.Success) {
                // Revert on failure
                _isBusinessActive.value = !newStatus
            }
        }
    }

    fun logout() {
        val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        viewModelScope.launch {
            val savedRefreshToken = userPreferences.refreshToken.firstOrNull()
            // Clear session immediately so AppNavigation navigates to SignIn right away
            workflowCache.clear()
            userPreferences.clearSession()

            // Perform network cleanup in an independent scope so navigation clearing this ViewModel doesn't cancel it
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
                try {
                    if (!savedRefreshToken.isNullOrBlank()) {
                        authApiService.logout(RefreshTokenRequest(savedRefreshToken))
                    }
                    authApiService.unregisterDevice(deviceId)
                    FirebaseMessaging.getInstance().deleteToken()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }
}
