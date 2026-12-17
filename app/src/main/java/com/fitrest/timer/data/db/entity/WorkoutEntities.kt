package com.fitrest.timer.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 一次独立训练。开始时保存计划快照（JSON），因此之后修改或删除计划、
 * 修改动作名称都不会篡改历史。
 */
@Entity(tableName = "workout_sessions")
data class WorkoutSessionEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    /** 计划模板 ID，可为空；不设外键，计划删除后历史仍然保留。 */
    @ColumnInfo(name = "plan_id")
    val planId: String?,

    @ColumnInfo(name = "plan_name_snapshot")
    val planNameSnapshot: String,

    /** 训练开始时的完整计划快照（含动作名称、组数、休息时长等）。 */
    @ColumnInfo(name = "plan_snapshot_json")
    val planSnapshotJson: String,

    @ColumnInfo(name = "started_at")
    val startedAt: Long,

    @ColumnInfo(name = "ended_at")
    val endedAt: Long?,

    /** 累计暂离时长。 */
    @ColumnInfo(name = "paused_total_millis")
    val pausedTotalMillis: Long,

    /** 当前暂离开始时间；null 表示未暂离。 */
    @ColumnInfo(name = "paused_started_at")
    val pausedStartedAt: Long?,

    /** RUNNING / COMPLETED / ABANDONED */
    @ColumnInfo(name = "status")
    val status: String,

    /**
     * 是否由用户提前结束。null 表示旧版本记录没有保存该字段；
     * 展示时只根据实际完成组数推断，不补造完成数据。
     */
    @ColumnInfo(name = "ended_early")
    val endedEarly: Boolean? = null,
)

/**
 * 一次训练中的动作快照与运行进度。开始训练时从计划模板复制，
 * 之后模板的修改/删除都不会影响它；本次训练的顺序调整只改这里。
 */
@Entity(
    tableName = "workout_session_items",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("session_id"), Index("sort_order")],
)
data class WorkoutSessionItemEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "session_id")
    val sessionId: String,

    /** 来源计划条目，可为空；模板删除后仍保留快照。 */
    @ColumnInfo(name = "plan_item_id")
    val planItemId: String?,

    @ColumnInfo(name = "exercise_id")
    val exerciseId: String,

    @ColumnInfo(name = "exercise_name_snapshot")
    val exerciseName: String,

    /** 本次训练中的顺序，可临时调整，不写回模板。 */
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,

    @ColumnInfo(name = "target_sets")
    val targetSets: Int,

    @ColumnInfo(name = "rest_seconds")
    val restSeconds: Int,

    @ColumnInfo(name = "target_reps")
    val targetReps: Int?,

    @ColumnInfo(name = "target_weight_kg")
    val targetWeightKg: Double?,

    @ColumnInfo(name = "note")
    val note: String?,

    @ColumnInfo(name = "completed_sets")
    val completedSets: Int,

    /** PENDING / COMPLETED / SKIPPED */
    @ColumnInfo(name = "status")
    val status: String,
)

/**
 * 一组完成记录。exercise_id 是稳定 ID，同时保存名称快照。
 * 重量/次数未填写时保存为 null，而不是 0。
 */
@Entity(
    tableName = "workout_sets",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("session_id"), Index("exercise_id"), Index("session_item_id")],
)
data class WorkoutSetEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "session_id")
    val sessionId: String,

    /** 本次训练中的动作条目 ID；用于同名动作出现多次时精确归属。 */
    @ColumnInfo(name = "session_item_id")
    val sessionItemId: String?,

    @ColumnInfo(name = "exercise_id")
    val exerciseId: String,

    @ColumnInfo(name = "exercise_name_snapshot")
    val exerciseNameSnapshot: String,

    @ColumnInfo(name = "plan_item_id")
    val planItemId: String?,

    /** 该动作内的第几组，从 1 开始。 */
    @ColumnInfo(name = "set_index")
    val setIndex: Int,

    /** COMPLETED / SKIPPED */
    @ColumnInfo(name = "status")
    val status: String,

    @ColumnInfo(name = "completed_at")
    val completedAt: Long?,

    @ColumnInfo(name = "weight_kg")
    val weightKg: Double?,

    @ColumnInfo(name = "reps")
    val reps: Int?,

    @ColumnInfo(name = "note")
    val note: String?,
)
