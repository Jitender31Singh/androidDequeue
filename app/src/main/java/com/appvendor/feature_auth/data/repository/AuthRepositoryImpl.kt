package com.appvendor.feature_auth.data.repository

import com.appvendor.core.datastore.UserPreferences
import com.appvendor.core.network.ApiResult
import com.appvendor.core.network.safeApiCall
import com.appvendor.feature_auth.data.remote.AuthApiService
import com.appvendor.feature_auth.data.remote.dto.LoginRequest
import com.appvendor.feature_auth.data.remote.dto.RefreshTokenRequest
import com.appvendor.feature_auth.data.remote.dto.RegisterRequest
import com.appvendor.core.network.ApiResponse
import com.appvendor.feature_auth.data.remote.dto.AuthData
import com.appvendor.feature_auth.data.remote.dto.toDomain
import com.appvendor.feature_auth.domain.model.AppRolePolicy
import com.appvendor.feature_auth.domain.model.AuthResult
import com.appvendor.feature_auth.domain.repository.AuthRepository
import com.appvendor.feature_workflow.data.repository.WorkflowRepository
import com.appvendor.feature_workflow.domain.model.WorkflowStatus
import javax.inject.Inject

import kotlinx.coroutines.flow.firstOrNull

class AuthRepositoryImpl @Inject constructor(
    private val apiService: AuthApiService,
    private val userPreferences: UserPreferences,
    private val workflowRepository: WorkflowRepository
) : AuthRepository {

    override suspend fun register(
        name: String,
        shopName: String,
        phone: String,
        email: String,
        password: String
    ): ApiResult<AuthResult> {
        return safeApiCall {
            val response = apiService.register(
                RegisterRequest(
                    email = email,
                    password = password,
                    name = name,
                    shopName = shopName,
                    phone = phone
                )
            )
            handleAuthResponse(response)
        }
    }

    override suspend fun login(email: String, password: String): ApiResult<AuthResult> {
        return safeApiCall {
            val response = apiService.login(LoginRequest(email, password))
            handleAuthResponse(response)
        }
    }

    override suspend fun refreshToken(refreshToken: String): ApiResult<AuthResult> {
        return safeApiCall {
            val response = apiService.refreshToken(RefreshTokenRequest(refreshToken))
            handleAuthResponse(response)
        }
    }

    override suspend fun fetchPermissions(): ApiResult<com.appvendor.feature_auth.data.remote.dto.PermissionsResponseData> {
        return safeApiCall {
            val response = apiService.getPermissions()
            if (response.success && response.data != null) {
                val data = response.data
                val roles = data.roles?.toSet() ?: emptySet()
                if (!AppRolePolicy.isAllowedStaffRole(roles)) {
                    userPreferences.clearSession()
                    throw Exception("Only Waiter, Counter, and Kitchen staff can log in to this app.")
                }
                val email = userPreferences.userEmail.firstOrNull() ?: ""
                val name = userPreferences.userName.firstOrNull() ?: ""
                val shopName = userPreferences.userShopName.firstOrNull() ?: ""
                val vendorId = userPreferences.userVendorId.firstOrNull() ?: ""
                val vendorCode = userPreferences.userVendorCode.firstOrNull()
                val logoUrl = userPreferences.logoUrl.firstOrNull()
                val roleIds = data.roleIds?.toSet() ?: (userPreferences.userRoleIds.firstOrNull() ?: emptySet())
                val departmentIds = userPreferences.departmentIds.firstOrNull() ?: emptySet()
                val tableConfigEnabled = userPreferences.tableConfigEnabled.firstOrNull() ?: false
                userPreferences.saveUserSession(
                    userId = data.userId,
                    name = name,
                    email = email,
                    shopName = shopName,
                    vendorId = vendorId,
                    logoUrl = logoUrl,
                    roles = roles,
                    permissions = data.permissions?.toSet() ?: emptySet(),
                    visibilityStatuses = data.orderVisibilityStatuses?.toSet() ?: emptySet(),
                    roleIds = roleIds,
                    vendorCode = vendorCode,
                    tableConfigEnabled = tableConfigEnabled,
                    departmentIds = departmentIds
                )
                // Refresh workflow after permission refresh
                fetchAndSaveWorkflow()
            }
            response.data ?: throw Exception(response.message ?: "Failed to fetch permissions")
        }
    }

    private suspend fun fetchAndSaveWorkflow() {
        when (val wf = workflowRepository.getWorkflow()) {
            is ApiResult.Success -> {
                val workflow = wf.data
                val json = workflowStatusesToJson(workflow.statuses)
                userPreferences.saveWorkflow(workflow.mode.name, json)
            }
            else -> { /* Silently fail — cached value will be used */ }
        }
    }

    private fun workflowStatusesToJson(statuses: List<WorkflowStatus>): String {
        // Manual JSON serialization to avoid adding new dependencies
        val sb = StringBuilder("[")
        statuses.forEachIndexed { index, s ->
            if (index > 0) sb.append(",")
            sb.append("""{"id":"${s.id}","label":"${s.label}","color":"${s.color}","sequenceOrder":${s.sequenceOrder},"systemBucket":"${s.systemBucket}","terminal":${s.terminal},"cancellable":${s.cancellable},"allowedNextStatusIds":${jsonStringArray(s.allowedNextStatusIds)},"visibleToRoleIds":${jsonStringArray(s.visibleToRoleIds)}}""")
        }
        sb.append("]")
        return sb.toString()
    }

    private fun jsonStringArray(list: List<String>): String {
        return "[" + list.joinToString(",") { "\"$it\"" } + "]"
    }

    private suspend fun handleAuthResponse(response: ApiResponse<AuthData>): AuthResult {
        if (response.success && response.data != null) {
            val token = response.data.accessToken
            val userDto = response.data.user
            if (token != null && userDto != null) {
                val roles = userDto.roleNames?.toSet() ?: emptySet()
                if (!AppRolePolicy.isAllowedStaffRole(roles)) {
                    return AuthResult.Error("Only Waiter, Counter, and Kitchen staff can log in to this app.")
                }

                // Raw MongoDB role IDs for CUSTOM mode visibility filtering
                val rawRoleIds = userDto.roleIds?.toSet() ?: emptySet()

                userPreferences.saveAuthToken(token)
                userPreferences.saveUserSession(
                    userId = userDto.id,
                    name = userDto.name,
                    email = userDto.email,
                    shopName = userDto.shopName,
                    vendorId = userDto.vendorId,
                    roles = roles,
                    permissions = userDto.effectivePermissions?.toSet() ?: emptySet(),
                    visibilityStatuses = userDto.orderVisibilityStatuses?.toSet() ?: emptySet(),
                    roleIds = rawRoleIds,
                    vendorCode = userDto.vendorCode,
                    tableConfigEnabled = userDto.tableConfigEnabled ?: false,
                    departmentIds = userDto.departmentIds?.toSet() ?: emptySet(),
                    refreshToken = response.data.refreshToken
                )
                // Fetch and cache workflow
                fetchAndSaveWorkflow()
                return AuthResult.Success(userDto.toDomain(), token)
            }
        }
        return AuthResult.Error(response.message ?: "Authentication failed")
    }
}
