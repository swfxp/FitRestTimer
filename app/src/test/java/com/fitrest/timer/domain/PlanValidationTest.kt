package com.fitrest.timer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanValidationTest {

    @Test
    fun planAndExerciseNames() {
        assertFalse(PlanValidation.isValidPlanName(""))
        assertFalse(PlanValidation.isValidPlanName("   "))
        assertTrue(PlanValidation.isValidPlanName("推拉腿"))
        assertTrue(PlanValidation.isValidPlanName("a".repeat(30)))
        assertFalse(PlanValidation.isValidPlanName("a".repeat(31)))

        assertFalse(PlanValidation.isValidExerciseName(" "))
        assertTrue(PlanValidation.isValidExerciseName("深蹲"))
    }

    @Test
    fun setsAndRestBounds() {
        assertFalse(PlanValidation.isValidSets(0))
        assertTrue(PlanValidation.isValidSets(1))
        assertTrue(PlanValidation.isValidSets(20))
        assertFalse(PlanValidation.isValidSets(21))

        assertTrue(PlanValidation.isValidRestSeconds(0))
        assertTrue(PlanValidation.isValidRestSeconds(5_999))
        assertFalse(PlanValidation.isValidRestSeconds(6_000))
    }

    @Test
    fun restSecondsAcceptsMoreThan59Seconds() {
        assertEquals(90, PlanValidation.restSeconds(0, 90))
        assertEquals(150, PlanValidation.restSeconds(1, 90))
        assertEquals(5_999, PlanValidation.restSeconds(99, 59))
    }

    @Test
    fun optionalTargets() {
        assertTrue(PlanValidation.isValidTargetReps(null))
        assertFalse(PlanValidation.isValidTargetReps(0))
        assertTrue(PlanValidation.isValidTargetReps(8))
        assertFalse(PlanValidation.isValidTargetReps(1_000))

        assertTrue(PlanValidation.isValidTargetWeight(null))
        assertTrue(PlanValidation.isValidTargetWeight(0.0))
        assertTrue(PlanValidation.isValidTargetWeight(999.9))
        assertFalse(PlanValidation.isValidTargetWeight(1_000.0))

        assertTrue(PlanValidation.isValidNote(null))
        assertTrue(PlanValidation.isValidNote("a".repeat(200)))
        assertFalse(PlanValidation.isValidNote("a".repeat(201)))
    }
}
