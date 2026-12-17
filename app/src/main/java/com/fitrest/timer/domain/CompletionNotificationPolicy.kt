package com.fitrest.timer.domain

/**
 * 决定到点后是否还发“休息已结束”通知。
 * 用户正在前台看对应的休息页面时，只保留页面提示和声音/振动，不留下结束通知。
 */
object CompletionNotificationPolicy {

    fun shouldPostCompleted(
        isWorkoutRest: Boolean,
        timerPageVisible: Boolean,
        workoutRestVisible: Boolean,
    ): Boolean = if (isWorkoutRest) {
        !workoutRestVisible
    } else {
        !timerPageVisible
    }
}
