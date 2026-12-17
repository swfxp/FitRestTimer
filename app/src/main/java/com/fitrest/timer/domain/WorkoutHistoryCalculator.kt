package com.fitrest.timer.domain

import com.fitrest.timer.data.db.entity.WorkoutSessionEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionItemEntity
import com.fitrest.timer.domain.model.WorkoutEndStatus
import com.fitrest.timer.domain.model.WorkoutHistoryDetail
import com.fitrest.timer.domain.model.WorkoutHistoryEntry
import com.fitrest.timer.domain.model.WorkoutHistoryItem

/**
 * 把已保存的训练/动作/组记录转换成历史页模型。
 *
 * 只读取训练快照与实际完成记录：
 * - 计划名称、动作名称、目标组数来自 workout_session_items / plan_name_snapshot；
 * - 完成组数来自 workout_sets 中实际确认的 COMPLETED 记录；
 * - 不读取当前计划模板，因此修改或删除计划不会改变历史。
 */
object WorkoutHistoryCalculator {

    /**
     * 新记录直接使用保存的 endedEarly。
     * 旧记录该字段为 null：如果知道计划总组数，就按“是否完成全部组”推断；
     * 连总组数都没有（例如更早版本没有动作快照）时保持 UNKNOWN，不猜。
     */
    fun resolveEndStatus(
        endedEarly: Boolean?,
        completedSets: Int,
        totalSets: Int,
    ): WorkoutEndStatus = when {
        endedEarly == true -> WorkoutEndStatus.ENDED_EARLY
        endedEarly == false -> WorkoutEndStatus.COMPLETED
        totalSets <= 0 -> WorkoutEndStatus.UNKNOWN
        completedSets >= totalSets -> WorkoutEndStatus.COMPLETED
        else -> WorkoutEndStatus.ENDED_EARLY
    }

    fun entry(
        session: WorkoutSessionEntity,
        totalSets: Int,
        completedSets: Int,
    ): WorkoutHistoryEntry {
        val completed = completedSets.coerceAtLeast(0)
        val total = totalSets.coerceAtLeast(0)
        return WorkoutHistoryEntry(
            sessionId = session.id,
            planName = session.planNameSnapshot,
            startedAt = session.startedAt,
            endedAt = session.endedAt,
            totalMillis = totalMillis(session),
            pausedMillis = session.pausedTotalMillis.coerceAtLeast(0L),
            completedSets = completed,
            totalSets = total,
            endStatus = resolveEndStatus(session.endedEarly, completed, total),
        )
    }

    fun detail(
        session: WorkoutSessionEntity,
        items: List<WorkoutSessionItemEntity>,
        completedByItem: Map<String, Int>,
        completedSets: Int,
    ): WorkoutHistoryDetail {
        val historyItems = items
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .map { item ->
                WorkoutHistoryItem(
                    itemId = item.id,
                    name = item.exerciseName,
                    // 优先使用实际 COMPLETED 组记录；旧数据没有归属时退回条目进度。
                    completedSets = (completedByItem[item.id] ?: item.completedSets)
                        .coerceAtLeast(0),
                    targetSets = item.targetSets.coerceAtLeast(0),
                    skipped = item.status == "SKIPPED",
                    targetReps = item.targetReps,
                    targetWeightKg = item.targetWeightKg,
                )
            }
        val total = historyItems.sumOf { it.targetSets }
        val completed = completedSets.coerceAtLeast(0)
        return WorkoutHistoryDetail(
            sessionId = session.id,
            planName = session.planNameSnapshot,
            startedAt = session.startedAt,
            endedAt = session.endedAt,
            totalMillis = totalMillis(session),
            pausedMillis = session.pausedTotalMillis.coerceAtLeast(0L),
            completedSets = completed,
            totalSets = total,
            endStatus = resolveEndStatus(session.endedEarly, completed, total),
            items = historyItems,
        )
    }

    private fun totalMillis(session: WorkoutSessionEntity): Long =
        session.endedAt
            ?.let { (it - session.startedAt).coerceAtLeast(0L) }
            ?: 0L
}
