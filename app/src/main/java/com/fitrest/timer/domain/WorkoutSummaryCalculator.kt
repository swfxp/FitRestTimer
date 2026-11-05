package com.fitrest.timer.domain

import com.fitrest.timer.data.db.entity.WorkoutSessionEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionItemEntity
import com.fitrest.timer.domain.model.UnfinishedWorkoutItem
import com.fitrest.timer.domain.model.WorkoutSummary

/**
 * 摘要只根据真实保存的训练/动作/组进度计算。
 * 未完成的组不会被算作完成；跳过动作保留已完成组数。
 */
object WorkoutSummaryCalculator {

    fun build(
        session: WorkoutSessionEntity,
        items: List<WorkoutSessionItemEntity>,
        nowWall: Long,
    ): WorkoutSummary {
        val end = session.endedAt ?: nowWall
        val total = (end - session.startedAt).coerceAtLeast(0L)
        val paused = session.pausedTotalMillis +
            (session.pausedStartedAt?.let { (nowWall - it).coerceAtLeast(0L) } ?: 0L)
        val active = (total - paused).coerceAtLeast(0L)

        val completedExercises = items.count { it.completedSets >= it.targetSets }
        val completedSets = items.sumOf { it.completedSets }
        val totalSets = items.sumOf { it.targetSets }

        val unfinished = items
            .filter { it.completedSets < it.targetSets }
            .sortedBy { it.sortOrder }
            .map {
                UnfinishedWorkoutItem(
                    itemId = it.id,
                    name = it.exerciseName,
                    completedSets = it.completedSets,
                    targetSets = it.targetSets,
                    skipped = it.status == "SKIPPED",
                )
            }

        return WorkoutSummary(
            planName = session.planNameSnapshot,
            totalMillis = total,
            pausedMillis = paused,
            activeMillis = active,
            completedExercises = completedExercises,
            totalExercises = items.size,
            completedSets = completedSets,
            totalSets = totalSets,
            unfinishedItems = unfinished,
        )
    }
}
