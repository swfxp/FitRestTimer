package com.fitrest.timer.ui.history

import com.fitrest.timer.domain.model.WorkoutEndStatus
import java.util.Locale

internal fun setsProgressText(completedSets: Int, totalSets: Int): String =
    if (totalSets > 0) {
        "完成 $completedSets/$totalSets 组"
    } else {
        "完成 $completedSets 组"
    }

internal fun endStatusText(status: WorkoutEndStatus): String = when (status) {
    WorkoutEndStatus.COMPLETED -> "已完成"
    WorkoutEndStatus.ENDED_EARLY -> "提前结束"
    WorkoutEndStatus.UNKNOWN -> "已结束"
}

internal fun formatWeightKg(value: Double): String =
    if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
