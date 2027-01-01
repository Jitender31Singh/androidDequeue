package com.appvendor.core.notifications

import com.appvendor.feature_workflow.domain.model.WorkflowMode
import com.appvendor.feature_workflow.domain.model.WorkflowStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OrderNotificationPolicyTest {

    private val kitchenRoles = setOf("ROLE_VENDOR_KITCHEN")
    private val counterRoles = setOf("ROLE_VENDOR_COUNTER")
    private val kitchenRoleId = "role_kitchen"
    private val counterRoleId = "role_counter"

    private val customStatuses = listOf(
        WorkflowStatus(
            id = "new_order",
            label = "New Order",
            color = "#f59e0b",
            sequenceOrder = 1,
            systemBucket = "PENDING",
            terminal = false,
            cancellable = true,
            allowedNextStatusIds = listOf("cooking"),
            visibleToRoleIds = listOf(counterRoleId)
        ),
        WorkflowStatus(
            id = "cooking",
            label = "Cooking",
            color = "#3b82f6",
            sequenceOrder = 2,
            systemBucket = "IN_PROGRESS",
            terminal = false,
            cancellable = false,
            allowedNextStatusIds = listOf("done"),
            visibleToRoleIds = listOf(kitchenRoleId)
        ),
        WorkflowStatus(
            id = "done",
            label = "Done",
            color = "#10b981",
            sequenceOrder = 3,
            systemBucket = "COMPLETED",
            terminal = true,
            cancellable = false,
            allowedNextStatusIds = emptyList(),
            visibleToRoleIds = emptyList()
        )
    )

    @Test
    fun `default mode suppresses PENDING notification for kitchen when not visible`() {
        val decision = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.DEFAULT,
            workflowStatuses = emptyList(),
            orderVisibilityStatuses = setOf("ACCEPTED", "PREPARING"),
            userRoles = kitchenRoles,
            userRoleIds = emptySet(),
            type = "ORDER_UPDATE",
            eventType = "",
            orderId = "ord-1",
            queueNumber = "101",
            status = "PENDING",
            customStatusId = null
        )
        assertNull(decision)
    }

    @Test
    fun `default mode alerts kitchen for visible non-terminal status`() {
        val decision = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.DEFAULT,
            workflowStatuses = emptyList(),
            orderVisibilityStatuses = setOf("ACCEPTED", "PREPARING"),
            userRoles = kitchenRoles,
            userRoleIds = emptySet(),
            type = "ORDER_UPDATE",
            eventType = "",
            orderId = "ord-1",
            queueNumber = "101",
            status = "ACCEPTED",
            customStatusId = null
        )
        assertNotNull(decision)
        assertEquals("Kitchen Order Alert", decision?.title)
        assertEquals(NotificationSoundType.NEW_ORDER, decision?.soundType)
    }

    @Test
    fun `default mode suppresses PENDING for kitchen when orderVisibilityStatuses is empty`() {
        val decision = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.DEFAULT,
            workflowStatuses = emptyList(),
            orderVisibilityStatuses = emptySet(),
            userRoles = kitchenRoles,
            userRoleIds = emptySet(),
            type = "ORDER_UPDATE",
            eventType = "",
            orderId = "ord-1",
            queueNumber = "101",
            status = "PENDING",
            customStatusId = null
        )
        assertNull(decision)

        val newOrderDecision = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.DEFAULT,
            workflowStatuses = emptyList(),
            orderVisibilityStatuses = emptySet(),
            userRoles = kitchenRoles,
            userRoleIds = emptySet(),
            type = "NEW_ORDER",
            eventType = "",
            orderId = "ord-1",
            queueNumber = "101",
            status = "",
            customStatusId = null
        )
        assertNull(newOrderDecision)
    }

    @Test
    fun `default mode does not label ACCEPTED event with NEW_ORDER type as pending`() {
        val decision = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.DEFAULT,
            workflowStatuses = emptyList(),
            orderVisibilityStatuses = setOf("ACCEPTED", "PREPARING"),
            userRoles = kitchenRoles,
            userRoleIds = emptySet(),
            type = "NEW_ORDER",
            eventType = "ORDER_CREATED",
            orderId = "ord-1",
            queueNumber = "101",
            status = "ACCEPTED",
            customStatusId = null
        )
        assertNotNull(decision)
        assertEquals("Kitchen Order Alert", decision?.title)
        assertEquals(NotificationSoundType.NEW_ORDER, decision?.soundType)
    }

    @Test
    fun `default mode infers PENDING from ORDER_PLACED eventType when status is blank`() {
        val suppressedForKitchen = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.DEFAULT,
            workflowStatuses = emptyList(),
            orderVisibilityStatuses = setOf("ACCEPTED", "PREPARING", "READY"),
            userRoles = kitchenRoles,
            userRoleIds = emptySet(),
            type = "ORDER_UPDATE",
            eventType = "ORDER_PLACED",
            orderId = "ord-9",
            queueNumber = "A099",
            status = "",
            customStatusId = null
        )
        assertNull(suppressedForKitchen)

        val shownForCounter = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.DEFAULT,
            workflowStatuses = emptyList(),
            orderVisibilityStatuses = setOf("PENDING", "READY"),
            userRoles = counterRoles,
            userRoleIds = emptySet(),
            type = "ORDER_UPDATE",
            eventType = "ORDER_PLACED",
            orderId = "ord-9",
            queueNumber = "A099",
            status = "",
            customStatusId = null
        )
        assertNotNull(shownForCounter)
        assertEquals("New Order", shownForCounter?.title)
        assertEquals(NotificationSoundType.NEW_ORDER, shownForCounter?.soundType)
    }

    @Test
    fun `default mode infers ACCEPTED status from eventType when status is blank`() {
        val decision = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.DEFAULT,
            workflowStatuses = emptyList(),
            orderVisibilityStatuses = setOf("ACCEPTED", "PREPARING"),
            userRoles = kitchenRoles,
            userRoleIds = emptySet(),
            type = "ORDER_UPDATE",
            eventType = "ORDER_ACCEPTED",
            orderId = "ord-1",
            queueNumber = "101",
            status = "",
            customStatusId = null
        )
        assertNotNull(decision)
        assertEquals("Kitchen Order Alert", decision?.title)
        assertEquals(NotificationSoundType.NEW_ORDER, decision?.soundType)
    }

    @Test
    fun `default mode suppresses NEW_ORDER event with blank status when PENDING is hidden`() {
        val decision = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.DEFAULT,
            workflowStatuses = emptyList(),
            orderVisibilityStatuses = setOf("PREPARING"),
            userRoles = kitchenRoles,
            userRoleIds = emptySet(),
            type = "NEW_ORDER",
            eventType = "",
            orderId = "ord-1",
            queueNumber = "101",
            status = "",
            customStatusId = null
        )
        assertNull(decision)
    }

    @Test
    fun `default mode shows PENDING notification when visible or visibility empty`() {
        val visibleDecision = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.DEFAULT,
            workflowStatuses = emptyList(),
            orderVisibilityStatuses = setOf("PENDING", "READY"),
            userRoles = counterRoles,
            userRoleIds = emptySet(),
            type = "ORDER_UPDATE",
            eventType = "",
            orderId = "ord-1",
            queueNumber = "101",
            status = "PENDING",
            customStatusId = null
        )
        assertNotNull(visibleDecision)
        assertEquals("New Order", visibleDecision?.title)
        assertEquals(NotificationSoundType.NEW_ORDER, visibleDecision?.soundType)

        val unrestrictedDecision = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.DEFAULT,
            workflowStatuses = emptyList(),
            orderVisibilityStatuses = emptySet(),
            userRoles = counterRoles,
            userRoleIds = emptySet(),
            type = "ORDER_UPDATE",
            eventType = "",
            orderId = "ord-1",
            queueNumber = "101",
            status = "PENDING",
            customStatusId = null
        )
        assertNotNull(unrestrictedDecision)
        assertEquals("New Order", unrestrictedDecision?.title)
    }

    @Test
    fun `default mode silences non-pending updates for non-kitchen roles`() {
        val decision = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.DEFAULT,
            workflowStatuses = emptyList(),
            orderVisibilityStatuses = setOf("PENDING", "READY"),
            userRoles = counterRoles,
            userRoleIds = emptySet(),
            type = "ORDER_UPDATE",
            eventType = "",
            orderId = "ord-1",
            queueNumber = "101",
            status = "READY",
            customStatusId = null
        )
        assertNotNull(decision)
        assertEquals("Order Update", decision?.title)
        assertEquals(NotificationSoundType.NONE, decision?.soundType)
    }

    @Test
    fun `custom mode suppresses status not visible to roleId`() {
        val pendingForKitchen = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.CUSTOM,
            workflowStatuses = customStatuses,
            orderVisibilityStatuses = emptySet(),
            userRoles = kitchenRoles,
            userRoleIds = setOf(kitchenRoleId),
            type = "ORDER_UPDATE",
            eventType = "",
            orderId = "ord-2",
            queueNumber = "202",
            status = "PENDING",
            customStatusId = "new_order"
        )
        assertNull(pendingForKitchen)

        val cookingForCounter = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.CUSTOM,
            workflowStatuses = customStatuses,
            orderVisibilityStatuses = emptySet(),
            userRoles = counterRoles,
            userRoleIds = setOf(counterRoleId),
            type = "ORDER_UPDATE",
            eventType = "",
            orderId = "ord-2",
            queueNumber = "202",
            status = "IN_PROGRESS",
            customStatusId = "cooking"
        )
        assertNull(cookingForCounter)
    }

    @Test
    fun `custom mode alerts kitchen using custom label and dedup key`() {
        val decision = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.CUSTOM,
            workflowStatuses = customStatuses,
            orderVisibilityStatuses = emptySet(),
            userRoles = kitchenRoles,
            userRoleIds = setOf(kitchenRoleId),
            type = "ORDER_UPDATE",
            eventType = "",
            orderId = "ord-2",
            queueNumber = "202",
            status = "IN_PROGRESS",
            customStatusId = "cooking"
        )
        assertNotNull(decision)
        assertEquals("Kitchen Order Alert", decision?.title)
        assertEquals("Order 202 is ready for preparation (Cooking).", decision?.body)
        assertEquals(NotificationSoundType.NEW_ORDER, decision?.soundType)
        assertEquals("ORDER:ord-2:cooking", decision?.dedupKey)
    }

    @Test
    fun `custom mode falls back to systemBucket when customStatusId is omitted`() {
        val pendingForKitchen = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.CUSTOM,
            workflowStatuses = customStatuses,
            orderVisibilityStatuses = emptySet(),
            userRoles = kitchenRoles,
            userRoleIds = setOf(kitchenRoleId),
            type = "ORDER_UPDATE",
            eventType = "",
            orderId = "ord-3",
            queueNumber = "303",
            status = "PENDING",
            customStatusId = null
        )
        assertNull(pendingForKitchen)

        val inProgressForKitchen = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.CUSTOM,
            workflowStatuses = customStatuses,
            orderVisibilityStatuses = emptySet(),
            userRoles = kitchenRoles,
            userRoleIds = setOf(kitchenRoleId),
            type = "ORDER_UPDATE",
            eventType = "",
            orderId = "ord-3",
            queueNumber = "303",
            status = "IN_PROGRESS",
            customStatusId = null
        )
        assertNotNull(inProgressForKitchen)
        assertEquals(NotificationSoundType.NEW_ORDER, inProgressForKitchen?.soundType)
    }

    @Test
    fun `custom mode treats empty visibleToRoleIds as unrestricted and terminal as silent`() {
        val decision = OrderNotificationPolicy.resolveOrderNotification(
            workflowMode = WorkflowMode.CUSTOM,
            workflowStatuses = customStatuses,
            orderVisibilityStatuses = emptySet(),
            userRoles = kitchenRoles,
            userRoleIds = setOf(kitchenRoleId),
            type = "ORDER_UPDATE",
            eventType = "",
            orderId = "ord-4",
            queueNumber = "404",
            status = "COMPLETED",
            customStatusId = "done"
        )
        assertNotNull(decision)
        assertEquals("Order Update", decision?.title)
        assertEquals(NotificationSoundType.NONE, decision?.soundType)
    }
}
