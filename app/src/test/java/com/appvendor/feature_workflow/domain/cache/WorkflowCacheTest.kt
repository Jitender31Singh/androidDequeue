package com.appvendor.feature_workflow.domain.cache

import com.appvendor.feature_workflow.domain.model.Workflow
import com.appvendor.feature_workflow.domain.model.WorkflowMode
import com.appvendor.feature_workflow.domain.model.WorkflowStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowCacheTest {

    private fun createCache(): WorkflowCache = WorkflowCache().apply {
        update(
            Workflow(
                mode = WorkflowMode.CUSTOM,
                statuses = listOf(
                    WorkflowStatus(
                        id = "Preparing",
                        label = "In Oven",
                        color = "#60892f",
                        sequenceOrder = 2,
                        systemBucket = "IN_PROGRESS",
                        terminal = false,
                        cancellable = true,
                        allowedNextStatusIds = listOf("completed"),
                        visibleToRoleIds = listOf("role_kitchen")
                    ),
                    WorkflowStatus(
                        id = "cancelled",
                        label = "Cancelled",
                        color = "#ef4444",
                        sequenceOrder = 104,
                        systemBucket = "CANCELLED",
                        terminal = true,
                        cancellable = false,
                        allowedNextStatusIds = emptyList(),
                        visibleToRoleIds = listOf("role_waiter", "role_counter", "role_manager")
                    ),
                    WorkflowStatus(
                        id = "completed",
                        label = "Completed",
                        color = "#059669",
                        sequenceOrder = 104,
                        systemBucket = "COMPLETED",
                        terminal = true,
                        cancellable = false,
                        allowedNextStatusIds = emptyList(),
                        visibleToRoleIds = listOf("role_waiter", "role_counter", "role_manager")
                    )
                )
            )
        )
    }

    @Test
    fun `hides legacy null or blank customStatusId in CUSTOM mode`() {
        val cache = createCache()
        assertFalse(cache.isOrderVisibleForRoleIds(null, setOf("role_kitchen")))
        assertFalse(cache.isOrderVisibleForRoleIds("", setOf("role_kitchen")))
        assertFalse(cache.isOrderVisibleForRoleIds("   ", setOf("role_kitchen")))
    }

    @Test
    fun `matches customStatusId case-insensitively against visibleToRoleIds`() {
        val cache = createCache()
        assertTrue(cache.isOrderVisibleForRoleIds("preparing", setOf("role_kitchen")))
        assertFalse(cache.isOrderVisibleForRoleIds("Cancelled", setOf("role_kitchen")))
        assertFalse(cache.isOrderVisibleForRoleIds("COMPLETED", setOf("role_kitchen")))
        assertTrue(cache.isOrderVisibleForRoleIds("cancelled", setOf("role_manager")))
    }
}
