package com.fitrest.timer.data.repository

import com.fitrest.timer.data.db.dao.WorkoutDao
import com.fitrest.timer.domain.WorkoutHistoryCalculator
import com.fitrest.timer.domain.model.WorkoutHistoryDetail
import com.fitrest.timer.domain.model.WorkoutHistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * 只读的训练记录仓库。历史页不经过 WorkoutRepository 的运行时状态，
 * 因此进行中的训练不会出现在列表里，历史内容也不会受当前计划模板影响。
 */
class WorkoutHistoryRepository(
    private val workoutDao: WorkoutDao,
) {

    fun observeHistory(): Flow<List<WorkoutHistoryEntry>> =
        workoutDao.observeFinishedSessions().map { rows ->
            rows.map { row ->
                WorkoutHistoryCalculator.entry(
                    session = row.session,
                    totalSets = row.totalSets,
                    completedSets = row.completedSets,
                )
            }
        }

    fun observeDetail(sessionId: String): Flow<WorkoutHistoryDetail?> = combine(
        workoutDao.observeSession(sessionId),
        workoutDao.observeSessionItems(sessionId),
        workoutDao.observeCompletedSetCounts(sessionId),
        workoutDao.observeCompletedSetCount(sessionId),
    ) { session, items, counts, completedSets ->
        if (session == null) {
            null
        } else {
            val completedByItem = counts.mapNotNull { row ->
                row.sessionItemId?.let { it to row.completedCount }
            }.toMap()
            WorkoutHistoryCalculator.detail(
                session = session,
                items = items,
                completedByItem = completedByItem,
                completedSets = completedSets,
            )
        }
    }
}
