package com.fitrest.timer.domain.model

/** 休息结束原因，与 rest_records.end_reason 对应。 */
enum class RestEndReason(val dbValue: String) {
    /** 倒计时真正走到 0。 */
    COMPLETED("COMPLETED"),

    /** 倒计时未到点，用户主动结束。 */
    USER_ENDED("USER_ENDED"),

    /** 倒计时未到点，用户点击其他预设重新开始。 */
    REPLACED("REPLACED");

    companion object {
        fun fromDb(value: String?): RestEndReason? =
            entries.firstOrNull { it.dbValue == value }
    }
}

/**
 * 计时器的一次休息。所有时刻同时保存墙钟与 elapsedRealtime：
 * - 墙钟用于跨进程/重启后的兜底与超时显示；
 * - elapsedRealtime 不受用户修改系统时间影响，是进程存活期间的主时间基准。
 */
data class ActiveRest(
    val recordId: String,
    val presetId: Long?,
    val presetName: String,
    val targetDurationMillis: Long,
    val adjustmentMillis: Long,
    val startedAtWall: Long,
    val startedAtElapsed: Long,
    val endAtWall: Long,
    val endAtElapsed: Long,
    /** 是否已经播放过到点提醒；用于保证只提醒一次。 */
    val alerted: Boolean = false,
    /** 用户是否已经看到这次休息的结束提醒；与 alerted 分开记录。 */
    val completionViewed: Boolean = false,
    /** 关联的训练 ID；独立计时器为 null。 */
    val sessionId: String? = null,
    /** 触发这次休息的组记录 ID；独立计时器为 null。 */
    val workoutSetId: String? = null,
    /** 本次休息开始时快照的到点行为：true=自动进入下一组。 */
    val autoStartNextSet: Boolean = false,
) {
    val totalPlannedMillis: Long
        get() = targetDurationMillis + adjustmentMillis

    val isWorkoutRest: Boolean
        get() = sessionId != null
}

sealed interface TimerPhase {
    data object Idle : TimerPhase
    data class Running(val rest: ActiveRest) : TimerPhase

    /**
     * 倒计时已经到点，但用户还没有结束/开启下一次。
     * endAtWall 是到点时刻，用于计算超时时间。
     */
    data class Finished(val rest: ActiveRest) : TimerPhase

    /**
     * 训练暂离时冻结的休息。remainingMillis 是冻结时的剩余时间，
     * 恢复时从该值重新开始，不会因为暂停期间时间流逝而触发过期提醒。
     */
    data class Paused(val rest: ActiveRest, val remainingMillis: Long) : TimerPhase
}
