package com.fitrest.timer.domain.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * 开始一次训练时写入 workout_sessions.plan_snapshot_json 的计划快照。
 * 本版本不执行计划，仅先定义结构：以后修改计划或动作名称，都不会影响历史训练。
 */
data class PlanSnapshot(
    val planId: String,
    val planName: String,
    val takenAt: Long,
    val items: List<PlanItemSnapshot>,
)

data class PlanItemSnapshot(
    val exerciseId: String,
    val exerciseName: String,
    val sortOrder: Int,
    val targetSets: Int,
    val restSeconds: Int,
    val targetReps: Int?,
    val targetWeightKg: Double?,
    val note: String?,
)

fun PlanSnapshot.toJson(): String {
    val root = JSONObject()
    root.put("planId", planId)
    root.put("planName", planName)
    root.put("takenAt", takenAt)
    val array = JSONArray()
    items.forEach { item ->
        array.put(
            JSONObject().apply {
                put("exerciseId", item.exerciseId)
                put("exerciseName", item.exerciseName)
                put("sortOrder", item.sortOrder)
                put("targetSets", item.targetSets)
                put("restSeconds", item.restSeconds)
                put("targetReps", item.targetReps ?: JSONObject.NULL)
                put("targetWeightKg", item.targetWeightKg ?: JSONObject.NULL)
                put("note", item.note ?: JSONObject.NULL)
            }
        )
    }
    root.put("items", array)
    return root.toString()
}
