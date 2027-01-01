package com.appvendor.feature_workflow.domain

import com.appvendor.feature_workflow.domain.cache.WorkflowCache
import com.appvendor.feature_workflow.domain.model.Workflow
import com.appvendor.feature_workflow.domain.model.WorkflowMode
import com.appvendor.feature_workflow.domain.model.WorkflowStatus
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parses the JSON-serialized workflow from DataStore and populates [WorkflowCache].
 * Called on app launch and app resume.
 */
@Singleton
class WorkflowStateLoader @Inject constructor(
    private val workflowCache: WorkflowCache
) {

    /**
     * Parse the workflow from persisted mode + JSON strings and update the cache.
     * Uses a minimal hand-rolled JSON parser to avoid adding new dependencies.
     */
    fun loadFromPersistedData(mode: String, json: String?) {
        val workflowMode = runCatching { WorkflowMode.valueOf(mode) }.getOrDefault(WorkflowMode.DEFAULT)
        val statuses = if (!json.isNullOrBlank()) parseStatuses(json) else emptyList()
        workflowCache.update(Workflow(mode = workflowMode, statuses = statuses))
    }

    fun serializeStatuses(statuses: List<WorkflowStatus>): String {
        val sb = StringBuilder("[")
        statuses.forEachIndexed { index, s ->
            if (index > 0) sb.append(",")
            sb.append(
                """{"id":"${s.id}","label":"${s.label}","color":"${s.color}","sequenceOrder":${s.sequenceOrder},"systemBucket":"${s.systemBucket}","terminal":${s.terminal},"cancellable":${s.cancellable},"allowedNextStatusIds":${jsonStringArray(s.allowedNextStatusIds)},"visibleToRoleIds":${jsonStringArray(s.visibleToRoleIds)}}"""
            )
        }
        sb.append("]")
        return sb.toString()
    }

    private fun jsonStringArray(list: List<String>): String =
        "[" + list.joinToString(",") { "\"$it\"" } + "]"

    /**
     * Minimal JSON array parser for WorkflowStatus list.
     * Format produced by AuthRepositoryImpl.workflowStatusesToJson().
     */
    private fun parseStatuses(json: String): List<WorkflowStatus> {
        val statuses = mutableListOf<WorkflowStatus>()
        // Split objects by "},{"
        val trimmed = json.trim().removePrefix("[").removeSuffix("]")
        if (trimmed.isBlank()) return emptyList()

        val objects = splitJsonObjects(trimmed)
        for (obj in objects) {
            runCatching {
                val id = extractString(obj, "id") ?: return@runCatching
                val label = extractString(obj, "label") ?: ""
                val color = extractString(obj, "color") ?: "#6b7280"
                val sequenceOrder = extractInt(obj, "sequenceOrder") ?: 0
                val systemBucket = extractString(obj, "systemBucket") ?: "PENDING"
                val terminal = extractBoolean(obj, "terminal") ?: false
                val cancellable = extractBoolean(obj, "cancellable") ?: true
                val allowedNextStatusIds = extractStringArray(obj, "allowedNextStatusIds")
                val visibleToRoleIds = extractStringArray(obj, "visibleToRoleIds")
                statuses.add(
                    WorkflowStatus(
                        id = id, label = label, color = color,
                        sequenceOrder = sequenceOrder, systemBucket = systemBucket,
                        terminal = terminal, cancellable = cancellable,
                        allowedNextStatusIds = allowedNextStatusIds,
                        visibleToRoleIds = visibleToRoleIds
                    )
                )
            }
        }
        return statuses.sortedBy { it.sequenceOrder }
    }

    private fun splitJsonObjects(content: String): List<String> {
        val results = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in content.indices) {
            when (content[i]) {
                '{' -> {
                    if (depth == 0) start = i
                    depth++
                }
                '}' -> {
                    depth--
                    if (depth == 0) {
                        results.add(content.substring(start, i + 1))
                    }
                }
            }
        }
        return results
    }

    private fun extractString(json: String, key: String): String? {
        val pattern = "\"$key\":\"([^\"]*)\"".toRegex()
        return pattern.find(json)?.groupValues?.get(1)
    }

    private fun extractInt(json: String, key: String): Int? {
        val pattern = "\"$key\":(\\d+)".toRegex()
        return pattern.find(json)?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun extractBoolean(json: String, key: String): Boolean? {
        val pattern = "\"$key\":(true|false)".toRegex()
        return pattern.find(json)?.groupValues?.get(1)?.toBooleanStrictOrNull()
    }

    private fun extractStringArray(json: String, key: String): List<String> {
        val pattern = "\"$key\":\\[([^\\]]*)]" .toRegex()
        val arrayContent = pattern.find(json)?.groupValues?.get(1) ?: return emptyList()
        if (arrayContent.isBlank()) return emptyList()
        return arrayContent.split(",").map { it.trim().removeSurrounding("\"") }
    }
}
