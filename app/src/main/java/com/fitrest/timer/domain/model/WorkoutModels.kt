package com.fitrest.timer.domain.model

/** 训练执行阶段。IDLE 表示没有进行中的训练。 */
enum class WorkoutPhase {
    IDLE,
    EXERCISING,
    RESTING,
    REST_FINISHED,
    PREPARE_NEXT,
    PAUSED,
    SUMMARY,
}

/**
 * 训练执行的运行时状态。动作/组/顺序的持久数据在 Room，
 * 这里只保存“当前走到哪一步”，进程重建后据此恢复。
 */
data class WorkoutRuntime(
    val phase: WorkoutPhase = WorkoutPhase.IDLE,
    val sessionId: String? = null,
    val currentItemId: String? = null,
    /** 当前要完成/正在进行的组，从 1 开始。休息期间表示下一组。 */
    val currentSetIndex: Int = 1,
    val pausedFromPhase: WorkoutPhase? = null,
    val pausedAtWall: Long? = null,
    /** 最近一次组间休息的记录 ID，用于记录“用户实际开始下一组”的时间。 */
    val lastRestRecordId: String? = null,
) {
    val hasActiveWorkout: Boolean
        get() = phase != WorkoutPhase.IDLE
}

data class UnfinishedWorkoutItem(
    val itemId: String,
    val name: String,
    val completedSets: Int,
    val targetSets: Int,
    val skipped: Boolean,
)

/**
 * 结束摘要。totalMillis 是训练开始到结束的实际经过时间（含暂离），
 * activeMillis 只是“总时长减去暂离”，不代表真实运动时长。
 */
data class WorkoutSummary(
    val planName: String,
    val totalMillis: Long,
    val pausedMillis: Long,
    val activeMillis: Long,
    val completedExercises: Int,
    val totalExercises: Int,
    val completedSets: Int,
    val totalSets: Int,
    val unfinishedItems: List<UnfinishedWorkoutItem>,
)
