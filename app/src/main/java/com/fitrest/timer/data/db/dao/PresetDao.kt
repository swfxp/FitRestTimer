package com.fitrest.timer.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Update
import com.fitrest.timer.data.db.entity.PresetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PresetDao {

    @Query("SELECT * FROM presets ORDER BY sort_order ASC, id ASC")
    fun observeAll(): Flow<List<PresetEntity>>

    @Query("SELECT * FROM presets WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): PresetEntity?

    @Query(
        "UPDATE presets SET name = :name, duration_seconds = :durationSeconds, " +
            "updated_at = :updatedAt WHERE id = :id"
    )
    suspend fun updateNameAndDuration(
        id: Long,
        name: String,
        durationSeconds: Int,
        updatedAt: Long,
    )

    @Update
    suspend fun update(preset: PresetEntity)
}
