package com.fitrest.timer.domain.model

/**
 * 已结束训练在历史页中的状态。
 * UNKNOWN 表示旧记录没有保存“提前结束”字段，且缺少足够的组数信息来推断。
 */
enum class WorkoutEndStatus {
    COMPLETED,
    ENDED_EARLY,
    UNKNOWN,
}

/** 训练记录列表中的一条。 */
data class WorkoutHistoryEntry(
    val sessionId: String,
    val planName: String,
    val startedAt: Long,
    val endedAt: Long?,
    val totalMillis: Long,
    val pausedMillis: Long,
    val completedSets: Int,
    val totalSets: Int,
    val endStatus: WorkoutEndStatus,
)

/** 训练记录详情中的单个动作。 */
data class WorkoutHistoryItem(
    val itemId: String,
    val name: String,
    val completedSets: Int,
    val targetSets: Int,
    val skipped: Boolean,
    val targetReps: Int?,
    val targetWeightKg: Double?,
)

/** 训练记录详情。动作与目标值来自训练开始时的快照。 */
data class WorkoutHistoryDetail(
    val sessionId: String,
    val planName: String,
    val startedAt: Long,
    val endedAt: Long?,
    val totalMillis: Long,
    val pausedMillis: Long,
    val completedSets: Int,
    val totalSets: Int,
    val endStatus: WorkoutEndStatus,
    val items: List<WorkoutHistoryItem>,
)
