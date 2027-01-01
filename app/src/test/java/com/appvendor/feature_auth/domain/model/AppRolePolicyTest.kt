package com.appvendor.feature_auth.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRolePolicyTest {

    @Test
    fun `allows waiter, counter, and kitchen roles`() {
        assertTrue(AppRolePolicy.isAllowedStaffRole(setOf("ROLE_VENDOR_WAITER")))
        assertTrue(AppRolePolicy.isAllowedStaffRole(setOf("ROLE_VENDOR_COUNTER")))
        assertTrue(AppRolePolicy.isAllowedStaffRole(setOf("VENDORCOUNTER_STAFF")))
        assertTrue(AppRolePolicy.isAllowedStaffRole(setOf("ROLE_VENDOR_KITCHEN")))
    }

    @Test
    fun `rejects admin, manager, empty, and unknown roles`() {
        assertFalse(AppRolePolicy.isAllowedStaffRole(emptySet()))
        assertFalse(AppRolePolicy.isAllowedStaffRole(setOf("ROLE_VENDOR_ADMIN")))
        assertFalse(AppRolePolicy.isAllowedStaffRole(setOf("ROLE_VENDOR_MANAGER")))
        assertFalse(AppRolePolicy.isAllowedStaffRole(setOf("ROLE_CUSTOMER")))
        assertFalse(AppRolePolicy.isAllowedStaffRole(setOf("ROLE_VENDOR_ADMIN", "ROLE_VENDOR_WAITER")))
    }

    @Test
    fun `price access and order creation match role rules`() {
        assertFalse(AppRolePolicy.hasPriceAccess(setOf("ROLE_VENDOR_KITCHEN")))
        assertTrue(AppRolePolicy.hasPriceAccess(setOf("ROLE_VENDOR_WAITER")))
        assertTrue(AppRolePolicy.hasPriceAccess(setOf("ROLE_VENDOR_COUNTER")))

        assertFalse(AppRolePolicy.canCreateOrder(setOf("ROLE_VENDOR_KITCHEN")))
        assertTrue(AppRolePolicy.canCreateOrder(setOf("ROLE_VENDOR_WAITER")))
        assertTrue(AppRolePolicy.canCreateOrder(setOf("ROLE_VENDOR_COUNTER")))
        assertTrue(AppRolePolicy.canCreateOrder(setOf("VENDORCOUNTER_STAFF")))
    }
}
