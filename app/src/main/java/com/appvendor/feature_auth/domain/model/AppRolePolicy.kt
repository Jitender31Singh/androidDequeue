package com.appvendor.feature_auth.domain.model

/**
 * Centralised role policy for the DeQueue Staff Android App.
 *
 * Only Waiter, Counter, and Kitchen staff are permitted to log in.
 * Admin and Manager roles are restricted to the web dashboard.
 */
object AppRolePolicy {

    val ALLOWED_APP_ROLES = setOf(
        "ROLE_VENDOR_WAITER",
        "ROLE_VENDOR_COUNTER",
        "VENDORCOUNTER_STAFF",
        "ROLE_VENDOR_KITCHEN"
    )

    val BLOCKED_ADMIN_ROLES = setOf(
        "ROLE_VENDOR_ADMIN",
        "ROLE_VENDOR_MANAGER"
    )

    fun isAllowedStaffRole(roles: Set<String>): Boolean {
        if (roles.isEmpty()) return false
        if (roles.any { it in BLOCKED_ADMIN_ROLES }) return false
        return roles.any { it in ALLOWED_APP_ROLES }
    }

    fun isKitchen(roles: Set<String>): Boolean =
        roles.contains("ROLE_VENDOR_KITCHEN")

    fun isWaiter(roles: Set<String>): Boolean =
        roles.contains("ROLE_VENDOR_WAITER")

    fun isCounter(roles: Set<String>): Boolean =
        roles.contains("ROLE_VENDOR_COUNTER") || roles.contains("VENDORCOUNTER_STAFF")

    fun canCreateOrder(roles: Set<String>): Boolean =
        isWaiter(roles) || isCounter(roles)

    fun hasPriceAccess(roles: Set<String>): Boolean =
        !isKitchen(roles)
}
