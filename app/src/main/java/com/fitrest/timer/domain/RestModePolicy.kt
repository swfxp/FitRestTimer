package com.fitrest.timer.domain

import com.fitrest.timer.domain.model.ActiveRest

/**
 * “休息到点后”行为只对计划内的组间休息生效。
 * 独立计时器即使误带自动标记也不自动切组。
 */
object RestModePolicy {
    fun shouldAutoSwitch(rest: ActiveRest): Boolean =
        rest.isWorkoutRest && rest.autoStartNextSet
}
