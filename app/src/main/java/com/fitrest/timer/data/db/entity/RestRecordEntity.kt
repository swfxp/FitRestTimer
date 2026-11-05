package com.fitrest.timer.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 一次休息的原始事件记录。计时器产生的休息 sessionId 为 null，
 * 允许不关联训练计划。
 *
 * 关键区分：
 * - countdownEndedAt：倒计时真正走到 0 的时刻（到点）。
 * - dismissedAt：用户结束/离开这次休息的时刻。
 * - endReason：COMPLETED（倒计时到点）、USER_ENDED（提前手动结束）、
 *   REPLACED（提前被另一个预设替换）。
 * - nextSetStartedAt：实际开始下一组的时刻。本版本不记录实际开组，
 *   因此始终为 null —— 不能把计时器时长直接当作真实组间休息时长。
 */
@Entity(
    tableName = "rest_records",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("session_id"),
        Index("preset_id"),
        Index("countdown_started_at"),
        Index("workout_set_id"),
    ],
)
data class RestRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    /** 关联的训练 ID；独立计时器休息为 null。 */
    @ColumnInfo(name = "session_id")
    val sessionId: String?,

    /** 由哪一组完成触发的休息；独立计时器/手动休息为 null。 */
    @ColumnInfo(name = "workout_set_id")
    val workoutSetId: String?,

    /** 预设 ID；预设以后被删除也不影响这条历史。 */
    @ColumnInfo(name = "preset_id")
    val presetId: Long?,

    @ColumnInfo(name = "preset_name_snapshot")
    val presetNameSnapshot: String,

    @ColumnInfo(name = "target_duration_millis")
    val targetDurationMillis: Long,

    /** 累计增加的时间（例如多次 ＋30 秒）。 */
    @ColumnInfo(name = "adjustment_millis")
    val adjustmentMillis: Long,

    @ColumnInfo(name = "countdown_started_at")
    val countdownStartedAt: Long,

    /** 最后一次调整后的计划结束时刻（墙钟）。 */
    @ColumnInfo(name = "planned_end_at")
    val plannedEndAt: Long,

    @ColumnInfo(name = "countdown_ended_at")
    val countdownEndedAt: Long?,

    @ColumnInfo(name = "dismissed_at")
    val dismissedAt: Long?,

    /** COMPLETED / USER_ENDED / REPLACED */
    @ColumnInfo(name = "end_reason")
    val endReason: String?,

    @ColumnInfo(name = "next_set_started_at")
    val nextSetStartedAt: Long?,

    /** 本次休息开始时采用的模式：true=自动进入下一组，false=手动。旧数据为 null。 */
    @ColumnInfo(name = "auto_start_next_set")
    val autoStartNextSet: Boolean?,

    /** 自动模式下，系统切换到下一组的时间；手动模式为 null。 */
    @ColumnInfo(name = "auto_switched_at")
    val autoSwitchedAt: Long?,
)
