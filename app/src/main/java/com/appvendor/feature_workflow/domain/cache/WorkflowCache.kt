package com.appvendor.feature_workflow.domain.cache

import com.appvendor.feature_workflow.domain.model.Workflow
import com.appvendor.feature_workflow.domain.model.WorkflowMode
import com.appvendor.feature_workflow.domain.model.WorkflowStatus
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory cache for the vendor's workflow configuration.
 * Populated at login and on app resume. Provides fast access without
 * re-parsing persisted JSON on every UI operation.
 */
@Singleton
class WorkflowCache @Inject constructor() {

    @Volatile
    private var _workflow: Workflow? = null

    val workflow: Workflow? get() = _workflow

    val mode: WorkflowMode get() = _workflow?.mode ?: WorkflowMode.DEFAULT

    val isCustomMode: Boolean get() = mode == WorkflowMode.CUSTOM

    fun update(workflow: Workflow) {
        _workflow = workflow
    }

    fun clear() {
        _workflow = null
    }

    /** Find a status by its slug ID (case-insensitive). */
    fun findStatus(id: String?): WorkflowStatus? {
        val cleaned = id?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return _workflow?.statuses?.find { it.id.equals(cleaned, ignoreCase = true) }
    }

    /** Get all statuses sorted by sequenceOrder. */
    val sortedStatuses: List<WorkflowStatus> get() = _workflow?.statuses ?: emptyList()

    /**
     * Determine if an order with the given customStatusId is visible to a user
     * with the given raw MongoDB roleIds.
     *
     * Rules:
     * - If customStatusId is null/blank (legacy DEFAULT-mode order) → hide in CUSTOM mode
     * - If status not found in workflow → show (safe default for newly added statuses)
     * - If visibleToRoleIds is empty → show (no restriction)
     * - Else show only if user's roleIds intersect visibleToRoleIds
     */
    fun isOrderVisibleForRoleIds(customStatusId: String?, userRoleIds: Set<String>): Boolean {
        if (customStatusId.isNullOrBlank()) return false
        val status = findStatus(customStatusId) ?: return true
        if (status.visibleToRoleIds.isEmpty()) return true
        return status.visibleToRoleIds.any { it in userRoleIds }
    }
}
