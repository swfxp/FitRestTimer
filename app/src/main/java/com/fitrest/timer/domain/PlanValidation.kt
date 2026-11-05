package com.fitrest.timer.domain

/**
 * 计划表单的边界与校验。界面和仓库共用，避免两处规则不一致。
 */
object PlanValidation {
    const val MAX_PLAN_NAME = 30
    const val MAX_EXERCISE_NAME = 30
    const val MAX_SETS = 20
    const val MAX_REST_SECONDS = 99 * 60 + 59
    const val MAX_TARGET_REPS = 999
    const val MAX_TARGET_WEIGHT_KG = 999.9
    const val MAX_NOTE = 200

    fun isValidPlanName(name: String): Boolean =
        name.trim().isNotEmpty() && name.trim().length <= MAX_PLAN_NAME

    fun isValidExerciseName(name: String): Boolean =
        name.trim().isNotEmpty() && name.trim().length <= MAX_EXERCISE_NAME

    fun isValidSets(sets: Int): Boolean = sets in 1..MAX_SETS

    fun isValidRestSeconds(seconds: Int): Boolean = seconds in 0..MAX_REST_SECONDS

    fun isValidTargetReps(reps: Int?): Boolean =
        reps == null || reps in 1..MAX_TARGET_REPS

    fun isValidTargetWeight(weightKg: Double?): Boolean =
        weightKg == null || (weightKg >= 0.0 && weightKg <= MAX_TARGET_WEIGHT_KG)

    fun isValidNote(note: String?): Boolean =
        note == null || note.length <= MAX_NOTE

    /** 分钟 + 秒数，秒数可超过 59，自动换算。 */
    fun restSeconds(minutes: Int, seconds: Int): Int =
        minutes.coerceAtLeast(0) * 60 + seconds.coerceAtLeast(0)
}
