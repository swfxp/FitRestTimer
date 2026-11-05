package com.fitrest.timer.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 计划模板。删除计划只影响模板，不影响已经开始的训练记录。
 */
@Entity(tableName = "plans")
data class PlanEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,

    @ColumnInfo(name = "archived_at")
    val archivedAt: Long?,
)

/**
 * 计划中的动作条目。只描述“模板”，执行时的临时顺序调整不写回这里。
 */
@Entity(
    tableName = "plan_items",
    foreignKeys = [
        ForeignKey(
            entity = PlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["plan_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("plan_id"), Index("exercise_id")],
)
data class PlanItemEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "plan_id")
    val planId: String,

    @ColumnInfo(name = "exercise_id")
    val exerciseId: String,

    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,

    @ColumnInfo(name = "target_sets")
    val targetSets: Int,

    @ColumnInfo(name = "rest_seconds")
    val restSeconds: Int,

    /** 可选的计划目标次数；实际完成次数在 workout_sets 中单独记录。 */
    @ColumnInfo(name = "target_reps")
    val targetReps: Int?,

    /** 可选的计划目标重量（kg）；实际完成重量在 workout_sets 中单独记录。 */
    @ColumnInfo(name = "target_weight_kg")
    val targetWeightKg: Double?,

    @ColumnInfo(name = "note")
    val note: String?,
)
