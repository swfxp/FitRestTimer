package com.fitrest.timer.domain

import com.fitrest.timer.data.db.entity.WorkoutSessionEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutSummaryCalculatorTest {

    private fun session(
        startedAt: Long = 1_000L,
        endedAt: Long? = 61_000L,
        pausedTotalMillis: Long = 10_000L,
        pausedStartedAt: Long? = null,
        status: String = "COMPLETED",
    ) = WorkoutSessionEntity(
        id = "session",
        planId = "plan",
        planNameSnapshot = "推拉腿",
        planSnapshotJson = "{}",
        startedAt = startedAt,
        endedAt = endedAt,
        pausedTotalMillis = pausedTotalMillis,
        pausedStartedAt = pausedStartedAt,
        status = status,
    )

    private fun item(
        id: String,
        name: String,
        sortOrder: Int,
        targetSets: Int,
        completedSets: Int,
        status: String,
    ) = WorkoutSessionItemEntity(
        id = id,
        sessionId = "session",
        planItemId = null,
        exerciseId = id,
        exerciseName = name,
        sortOrder = sortOrder,
        targetSets = targetSets,
        restSeconds = 90,
        targetReps = 8,
        targetWeightKg = 60.0,
        note = null,
        completedSets = completedSets,
        status = status,
    )

    @Test
    fun countsOnlyActuallyCompletedSets() {
        val items = listOf(
            item("1", "深蹲", 0, targetSets = 3, completedSets = 3, status = "COMPLETED"),
            item("2", "卧推", 1, targetSets = 4, completedSets = 2, status = "SKIPPED"),
            item("3", "硬拉", 2, targetSets = 2, completedSets = 0, status = "PENDING"),
        )

        val summary = WorkoutSummaryCalculator.build(
            session = session(),
            items = items,
            nowWall = 61_000L,
        )

        assertEquals("推拉腿", summary.planName)
        assertEquals(60_000L, summary.totalMillis)
        assertEquals(10_000L, summary.pausedMillis)
        assertEquals(50_000L, summary.activeMillis)
        assertEquals(1, summary.completedExercises)
        assertEquals(3, summary.totalExercises)
        assertEquals(5, summary.completedSets)
        assertEquals(9, summary.totalSets)
        assertEquals(2, summary.unfinishedItems.size)
        assertTrue(summary.unfinishedItems[0].skipped)
        assertEquals(2, summary.unfinishedItems[0].completedSets)
        assertEquals(4, summary.unfinishedItems[0].targetSets)
    }

    @Test
    fun ongoingPauseIsIncludedInPausedTime() {
        val summary = WorkoutSummaryCalculator.build(
            session = session(
                startedAt = 1_000L,
                endedAt = null,
                pausedTotalMillis = 5_000L,
                pausedStartedAt = 10_000L,
                status = "RUNNING",
            ),
            items = listOf(item("1", "深蹲", 0, 3, 1, "PENDING")),
            nowWall = 40_000L,
        )

        assertEquals(39_000L, summary.totalMillis)
        assertEquals(35_000L, summary.pausedMillis)
        assertEquals(4_000L, summary.activeMillis)
        assertEquals(1, summary.completedSets)
        assertEquals(1, summary.unfinishedItems.size)
    }

    @Test
    fun skippedItemWithAllSetsCountsAsCompletedExercise() {
        val summary = WorkoutSummaryCalculator.build(
            session = session(),
            items = listOf(item("1", "深蹲", 0, 3, 3, "COMPLETED")),
            nowWall = 61_000L,
        )
        assertEquals(1, summary.completedExercises)
        assertEquals(0, summary.unfinishedItems.size)
    }
}
