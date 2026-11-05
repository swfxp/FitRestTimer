package com.fitrest.timer.data.repository

import com.fitrest.timer.data.db.dao.PresetDao
import com.fitrest.timer.data.db.entity.PresetEntity
import kotlinx.coroutines.flow.Flow

class PresetRepository(private val dao: PresetDao) {

    val presets: Flow<List<PresetEntity>> = dao.observeAll()

    suspend fun findById(id: Long): PresetEntity? = dao.findById(id)

    suspend fun update(id: Long, name: String, durationSeconds: Int) {
        dao.updateNameAndDuration(
            id = id,
            name = name.trim(),
            durationSeconds = durationSeconds,
            updatedAt = System.currentTimeMillis(),
        )
    }
}
