package com.fitrest.timer.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 动作库。id 是稳定 ID（UUID），计划、组记录都引用它。
 * 历史训练同时保存动作名称快照，改名不会改写历史。
 */
@Entity(
    tableName = "exercises",
    indices = [Index("name")],
)
data class ExerciseEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "note")
    val note: String?,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
