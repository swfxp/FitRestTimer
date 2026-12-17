package com.fitrest.timer.domain

import com.fitrest.timer.domain.model.ActiveRest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompletionPolicyTest {

    private fun rest(
        recordId: String = "rest-1",
        targetDurationMillis: Long = 180_000L,
        adjustmentMillis: Long = 0L,
        startedAtElapsed: Long = 1_000L,
        endAtElapsed: Long = 181_000L,
        startedAtWall: Long = 10_000L,
        endAtWall: Long = 190_000L,
    ) = ActiveRest(
        recordId = recordId,
        presetId = 1L,
        presetName = "长休",
        targetDurationMillis = targetDurationMillis,
        adjustmentMillis = adjustmentMillis,
        startedAtWall = startedAtWall,
        startedAtElapsed = startedAtElapsed,
        endAtWall = endAtWall,
        endAtElapsed = endAtElapsed,
    )

    @Test
    fun nullExpectationsAcceptCurrentRest() {
        assertTrue(CompletionPolicy.matchesExpected(rest(), null, null))
    }

    @Test
    fun matchingRecordAndDeadlineAreAccepted() {
        assertTrue(
            CompletionPolicy.matchesExpected(
                rest = rest(recordId = "rest-1", endAtElapsed = 181_000L),
                expectedRecordId = "rest-1",
                expectedEndAtElapsed = 181_000L,
            )
        )
    }

    @Test
    fun staleRecordIsRejected() {
        assertFalse(
            CompletionPolicy.matchesExpected(
                rest = rest(recordId = "rest-2"),
                expectedRecordId = "rest-1",
                expectedEndAtElapsed = 181_000L,
            )
        )
    }

    @Test
    fun staleDeadlineAfterAddTimeIsRejected() {
        val extended = rest(
            adjustmentMillis = 30_000L,
            endAtElapsed = 211_000L,
            endAtWall = 220_000L,
        )
        assertFalse(
            CompletionPolicy.matchesExpected(
                rest = extended,
                expectedRecordId = "rest-1",
                expectedEndAtElapsed = 181_000L,
            )
        )
        assertTrue(
            CompletionPolicy.matchesExpected(
                rest = extended,
                expectedRecordId = "rest-1",
                expectedEndAtElapsed = 211_000L,
            )
        )
    }

    @Test
    fun countdownIsNotReachedBeforeDeadline() {
        val current = rest()
        assertFalse(CompletionPolicy.hasReached(current, nowElapsed = 180_999L, nowWall = 189_999L))
    }

    @Test
    fun countdownIsReachedAtDeadline() {
        val current = rest()
        assertTrue(CompletionPolicy.hasReached(current, nowElapsed = 181_000L, nowWall = 190_000L))
    }

    @Test
    fun addTimeMovesDeadlineForward() {
        val extended = rest(
            adjustmentMillis = 30_000L,
            endAtElapsed = 211_000L,
            endAtWall = 220_000L,
        )
        assertFalse(CompletionPolicy.hasReached(extended, nowElapsed = 181_000L, nowWall = 190_000L))
        assertTrue(CompletionPolicy.hasReached(extended, nowElapsed = 211_000L, nowWall = 220_000L))
    }

    @Test
    fun wallClockFallbackAfterReboot() {
        val beforeReboot = rest(
            startedAtElapsed = 820_000L,
            endAtElapsed = 1_000_000L,
            endAtWall = 200_000L,
        )
        // 重启后 elapsedRealtime 从很小的值开始，远小于保存的 endAtElapsed。
        assertFalse(
            CompletionPolicy.hasReached(
                rest = beforeReboot,
                nowElapsed = 1_000L,
                nowWall = 199_999L,
            )
        )
        assertTrue(
            CompletionPolicy.hasReached(
                rest = beforeReboot,
                nowElapsed = 1_000L,
                nowWall = 200_000L,
            )
        )
    }
}
