package com.fitrest.timer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerMathTest {

    @Test
    fun countdownRoundsUpToWholeSecond() {
        assertEquals("3:00", TimerMath.formatCountdown(180_000L))
        assertEquals("3:00", TimerMath.formatCountdown(179_001L))
        assertEquals("2:59", TimerMath.formatCountdown(179_000L))
        assertEquals("0:01", TimerMath.formatCountdown(1L))
        assertEquals("0:00", TimerMath.formatCountdown(0L))
    }

    @Test
    fun countdownNeverNegative() {
        assertEquals("0:00", TimerMath.formatCountdown(-5_000L))
        assertEquals(0L, TimerMath.remainingMillis(endAtElapsed = 100L, nowElapsed = 500L))
        assertEquals(400L, TimerMath.remainingMillis(endAtElapsed = 900L, nowElapsed = 500L))
    }

    @Test
    fun overtimeRoundsDownAndNeverNegative() {
        assertEquals("0:00", TimerMath.formatOvertime(0L))
        assertEquals("0:00", TimerMath.formatOvertime(999L))
        assertEquals("0:01", TimerMath.formatOvertime(1_000L))
        assertEquals("1:00", TimerMath.formatOvertime(60_000L))
        assertEquals("0:00", TimerMath.formatOvertime(-5_000L))
        assertEquals(0L, TimerMath.overtimeMillis(endAtWall = 2_000L, nowWall = 1_000L))
    }

    @Test
    fun supportsHourFormatForLongOvertime() {
        assertEquals("1:01:01", TimerMath.formatSeconds(3_661L))
        assertEquals("1:39:59", TimerMath.formatSeconds(5_999L))
    }

    @Test
    fun progressIsClamped() {
        assertEquals(0f, TimerMath.progressFraction(1_000L, 4_000L, 500L), 0.0001f)
        assertEquals(0.5f, TimerMath.progressFraction(1_000L, 4_000L, 2_500L), 0.0001f)
        assertEquals(1f, TimerMath.progressFraction(1_000L, 4_000L, 9_000L), 0.0001f)
        assertEquals(1f, TimerMath.progressFraction(4_000L, 4_000L, 4_000L), 0.0001f)
    }

    @Test
    fun durationBounds() {
        assertFalse(TimerMath.isValidDurationSeconds(4))
        assertTrue(TimerMath.isValidDurationSeconds(5))
        assertTrue(TimerMath.isValidDurationSeconds(5_999))
        assertFalse(TimerMath.isValidDurationSeconds(6_000))
    }

    @Test
    fun nameValidation() {
        assertFalse(TimerMath.isValidName(""))
        assertFalse(TimerMath.isValidName("   "))
        assertTrue(TimerMath.isValidName("长休"))
        assertTrue(TimerMath.isValidName("a".repeat(20)))
        assertFalse(TimerMath.isValidName("a".repeat(21)))
    }
}
