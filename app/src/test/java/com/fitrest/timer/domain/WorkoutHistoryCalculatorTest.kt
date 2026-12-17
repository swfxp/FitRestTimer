package com.fitrest.timer.domain

import com.fitrest.timer.data.db.entity.WorkoutSessionEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionItemEntity
import com.fitrest.timer.domain.model.WorkoutEndStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutHistoryCalculatorTest {

    private fun session(
        endedEarly: Boolean? = null,
        startedAt: Long = 1_000L,
        endedAt: Long? = 121_000L,
        pausedTotalMillis: Long = 0L,
    ) = WorkoutSessionEntity(
        id = "session-1",
        planId = "plan-1",
        planNameSnapshot = "A计划",
        planSnapshotJson = "{}",
        startedAt = startedAt,
        endedAt = endedAt,
        pausedTotalMillis = pausedTotalMillis,
        pausedStartedAt = null,
        status = "COMPLETED",
        endedEarly = endedEarly,
    )

    private fun item(
        id: String,
        name: String,
        targetSets: Int,
        completedSets: Int,
        status: String = "PENDING",
        sortOrder: Int = 0,
        targetReps: Int? = null,
        targetWeightKg: Double? = null,
    ) = WorkoutSessionItemEntity(
        id = id,
        sessionId = "session-1",
        planItemId = null,
        exerciseId = "exercise-$id",
        exerciseName = name,
        sortOrder = sortOrder,
        targetSets = targetSets,
        restSeconds = 60,
        targetReps = targetReps,
        targetWeightKg = targetWeightKg,
        note = null,
        completedSets = completedSets,
        status = status,
    )

    @Test
    fun explicitFlagsWinOverSetCounts() {
        assertEquals(
            WorkoutEndStatus.ENDED_EARLY,
            WorkoutHistoryCalculator.resolveEndStatus(true, 10, 10),
        )
        assertEquals(
            WorkoutEndStatus.COMPLETED,
            WorkoutHistoryCalculator.resolveEndStatus(false, 5, 10),
        )
    }

    @Test
    fun legacyRecordsAreInferredFromActualCompletedSets() {
        assertEquals(
            WorkoutEndStatus.COMPLETED,
            WorkoutHistoryCalculator.resolveEndStatus(null, 10, 10),
        )
        assertEquals(
            WorkoutEndStatus.ENDED_EARLY,
            WorkoutHistoryCalculator.resolveEndStatus(null, 5, 10),
        )
        // 旧版本没有动作快照时，不知道计划总组数，保持“已结束”而不猜。
        assertEquals(
            WorkoutEndStatus.UNKNOWN,
            WorkoutHistoryCalculator.resolveEndStatus(null, 5, 0),
        )
    }

    @Test
    fun entryUsesStoredTimesAndPausedTotal() {
        val entry = WorkoutHistoryCalculator.entry(
            session = session(endedEarly = true, pausedTotalMillis = 20_000L),
            totalSets = 15,
            completedSets = 12,
        )

        assertEquals("A计划", entry.planName)
        assertEquals(120_000L, entry.totalMillis)
        assertEquals(20_000L, entry.pausedMillis)
        assertEquals(12, entry.completedSets)
        assertEquals(15, entry.totalSets)
        assertEquals(WorkoutEndStatus.ENDED_EARLY, entry.endStatus)
    }

    @Test
    fun detailUsesActualSetCountsAndMarksTargets() {
        val detail = WorkoutHistoryCalculator.detail(
            session = session(endedEarly = false),
            items = listOf(
                item(
                    id = "i1",
                    name = "深蹲",
                    targetSets = 3,
                    completedSets = 3,
                    status = "COMPLETED",
                    sortOrder = 0,
                    targetReps = 10,
                    targetWeightKg = 60.0,
                ),
            ),
            completedByItem = mapOf("i1" to 3),
            completedSets = 3,
        )

        assertEquals(3, detail.completedSets)
        assertEquals(3, detail.totalSets)
        assertEquals(WorkoutEndStatus.COMPLETED, detail.endStatus)
        assertEquals(1, detail.items.size)
        val item = detail.items.first()
        assertEquals("深蹲", item.name)
        assertEquals(3, item.completedSets)
        assertEquals(10, item.targetReps)
        assertEquals(60.0, item.targetWeightKg!!, 0.0)
        assertFalse(item.skipped)
    }

    @Test
    fun detailFallsBackToItemProgressWhenSetRowsHaveNoItemId() {
        val detail = WorkoutHistoryCalculator.detail(
            session = session(),
            items = listOf(
                item(id = "i1", name = "卧推", targetSets = 4, completedSets = 2),
            ),
            completedByItem = emptyMap(),
            completedSets = 2,
        )

        assertEquals(2, detail.items.first().completedSets)
    }

    @Test
    fun detailKeepsSkippedAndUnfinishedItems() {
        val detail = WorkoutHistoryCalculator.detail(
            session = session(endedEarly = true),
            items = listOf(
                item(id = "i1", name = "硬拉", targetSets = 3, completedSets = 1, sortOrder = 1),
                item(
                    id = "i2",
                    name = "划船",
                    targetSets = 3,
                    completedSets = 0,
                    status = "SKIPPED",
                    sortOrder = 0,
                ),
            ),
            completedByItem = mapOf("i1" to 1),
            completedSets = 1,
        )

        assertEquals(listOf("划船", "硬拉"), detail.items.map { it.name })
        assertTrue(detail.items[0].skipped)
        assertFalse(detail.items[1].skipped)
        assertEquals(1, detail.items[1].completedSets)
        assertEquals(6, detail.totalSets)
        assertEquals(WorkoutEndStatus.ENDED_EARLY, detail.endStatus)
    }

    @Test
    fun unfinishedSessionWithoutEndTimeHasZeroDuration() {
        val entry = WorkoutHistoryCalculator.entry(
            session = session(endedAt = null),
            totalSets = 3,
            completedSets = 1,
        )

        assertEquals(0L, entry.totalMillis)
    }
}
