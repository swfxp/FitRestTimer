package com.fitrest.timer.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompletionNotificationPolicyTest {

    @Test
    fun standaloneRestSuppressedWhileTimerPageVisible() {
        assertFalse(
            CompletionNotificationPolicy.shouldPostCompleted(
                isWorkoutRest = false,
                timerPageVisible = true,
                workoutRestVisible = false,
            )
        )
    }

    @Test
    fun standaloneRestPostsWhenTimerPageHidden() {
        assertTrue(
            CompletionNotificationPolicy.shouldPostCompleted(
                isWorkoutRest = false,
                timerPageVisible = false,
                workoutRestVisible = false,
            )
        )
    }

    @Test
    fun workoutRestSuppressedWhileWorkoutScreenVisible() {
        assertFalse(
            CompletionNotificationPolicy.shouldPostCompleted(
                isWorkoutRest = true,
                timerPageVisible = false,
                workoutRestVisible = true,
            )
        )
    }

    @Test
    fun workoutRestPostsWhenWorkoutScreenHidden() {
        assertTrue(
            CompletionNotificationPolicy.shouldPostCompleted(
                isWorkoutRest = true,
                timerPageVisible = false,
                workoutRestVisible = false,
            )
        )
    }

    @Test
    fun timerPageVisibilityDoesNotSuppressWorkoutRest() {
        assertTrue(
            CompletionNotificationPolicy.shouldPostCompleted(
                isWorkoutRest = true,
                timerPageVisible = true,
                workoutRestVisible = false,
            )
        )
    }

    @Test
    fun workoutVisibilityDoesNotSuppressStandaloneRest() {
        assertTrue(
            CompletionNotificationPolicy.shouldPostCompleted(
                isWorkoutRest = false,
                timerPageVisible = false,
                workoutRestVisible = true,
            )
        )
    }
}
