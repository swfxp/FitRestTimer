package com.fitrest.timer.domain

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** 训练记录中的日期与时长显示。 */
object HistoryFormat {

    /** 列表/首页提示用：同年显示“11月5日”，跨年显示“2025年11月5日”。 */
    fun formatMonthDay(
        timestamp: Long,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val date = Instant.ofEpochMilli(timestamp).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone)
        return if (date.year == today.year) {
            "${date.monthValue}月${date.dayOfMonth}日"
        } else {
            "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
        }
    }

    /** 列表用：日期 + 开始时间。 */
    fun formatDateTime(
        timestamp: Long,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val date = Instant.ofEpochMilli(timestamp).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone)
        val year = if (date.year == today.year) "" else "${date.year}年"
        return "$year${date.monthValue}月${date.dayOfMonth}日 ${clock(date)}"
    }

    /** 详情用：始终带年份的完整时间。 */
    fun formatFullDateTime(
        timestamp: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val date = Instant.ofEpochMilli(timestamp).atZone(zone)
        return "${date.year}年${date.monthValue}月${date.dayOfMonth}日 ${clock(date)}"
    }

    fun formatDuration(millis: Long): String =
        TimerMath.formatSeconds(millis.coerceAtLeast(0L) / 1000L)

    private fun clock(date: ZonedDateTime): String =
        String.format(Locale.CHINA, "%02d:%02d", date.hour, date.minute)
}
