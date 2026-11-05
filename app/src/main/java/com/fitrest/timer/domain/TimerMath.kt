package com.fitrest.timer.domain

import java.util.Locale

/**
 * 纯时间计算，便于单元测试。界面不自行“每秒减一”，
 * 而是每次用当前时间与结束时间戳重新计算。
 */
object TimerMath {

    const val MIN_DURATION_SECONDS = 5
    const val MAX_DURATION_SECONDS = 99 * 60 + 59

    /** 倒计时剩余毫秒，永不为负。 */
    fun remainingMillis(endAtElapsed: Long, nowElapsed: Long): Long =
        (endAtElapsed - nowElapsed).coerceAtLeast(0L)

    /** 到点后的超时毫秒，永不为负。 */
    fun overtimeMillis(endAtWall: Long, nowWall: Long): Long =
        (nowWall - endAtWall).coerceAtLeast(0L)

    /**
     * 倒计时显示：向上取整到秒。开始瞬间显示 3:00，
     * 最后一秒显示 0:01，到点显示 0:00。
     */
    fun formatCountdown(millis: Long): String {
        val totalSeconds = (millis.coerceAtLeast(0L) + 999L) / 1000L
        return formatSeconds(totalSeconds)
    }

    /** 超时显示：向下取整到秒，从 0:00 开始递增。 */
    fun formatOvertime(millis: Long): String {
        val totalSeconds = millis.coerceAtLeast(0L) / 1000L
        return formatSeconds(totalSeconds)
    }

    fun formatSeconds(totalSeconds: Long): String {
        val seconds = totalSeconds.coerceAtLeast(0L)
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    fun formatPresetDuration(durationSeconds: Int): String =
        formatSeconds(durationSeconds.toLong())

    /** 0f..1f，用于进度条。 */
    fun progressFraction(startedAtElapsed: Long, endAtElapsed: Long, nowElapsed: Long): Float {
        val total = endAtElapsed - startedAtElapsed
        if (total <= 0L) return 1f
        val elapsed = (nowElapsed - startedAtElapsed).coerceIn(0L, total)
        return elapsed.toFloat() / total.toFloat()
    }

    fun isValidDurationSeconds(totalSeconds: Int): Boolean =
        totalSeconds in MIN_DURATION_SECONDS..MAX_DURATION_SECONDS

    fun isValidName(name: String): Boolean =
        name.trim().isNotEmpty() && name.trim().length <= 20
}
