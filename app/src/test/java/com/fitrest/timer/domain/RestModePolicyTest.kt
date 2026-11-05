package com.fitrest.timer.domain

import com.fitrest.timer.domain.model.ActiveRest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestModePolicyTest {

    private fun rest(sessionId: String?, auto: Boolean) = ActiveRest(
        recordId = "r",
        presetId = null,
        presetName = "组间休息",
        targetDurationMillis = 5_000,
        adjustmentMillis = 0,
        startedAtWall = 0,
        startedAtElapsed = 0,
        endAtWall = 5_000,
        endAtElapsed = 5_000,
        sessionId = sessionId,
        autoStartNextSet = auto,
    )

    @Test
    fun workoutRestWithAutoModeSwitches() {
        assertTrue(RestModePolicy.shouldAutoSwitch(rest("session", true)))
    }

    @Test
    fun workoutRestWithManualModeDoesNotSwitch() {
        assertFalse(RestModePolicy.shouldAutoSwitch(rest("session", false)))
    }

    @Test
    fun standaloneTimerNeverAutoSwitches() {
        assertFalse(RestModePolicy.shouldAutoSwitch(rest(null, true)))
    }
}
