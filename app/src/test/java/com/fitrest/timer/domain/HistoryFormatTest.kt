package com.fitrest.timer.domain

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryFormatTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone)
            .toInstant()
            .toEpochMilli()

    @Test
    fun monthDayOmitsYearInSameYear() {
        assertEquals(
            "11月5日",
            HistoryFormat.formatMonthDay(
                timestamp = at(2026, 11, 5, 19, 30),
                now = at(2026, 11, 6, 8, 0),
                zone = zone,
            ),
        )
    }

    @Test
    fun monthDayIncludesYearAcrossYears() {
        assertEquals(
            "2025年11月5日",
            HistoryFormat.formatMonthDay(
                timestamp = at(2025, 11, 5, 19, 30),
                now = at(2026, 11, 6, 8, 0),
                zone = zone,
            ),
        )
    }

    @Test
    fun listDateTimeIncludesStartClock() {
        assertEquals(
            "11月5日 19:30",
            HistoryFormat.formatDateTime(
                timestamp = at(2026, 11, 5, 19, 30),
                now = at(2026, 11, 6, 8, 0),
                zone = zone,
            ),
        )
        assertEquals(
            "2025年11月5日 09:05",
            HistoryFormat.formatDateTime(
                timestamp = at(2025, 11, 5, 9, 5),
                now = at(2026, 11, 6, 8, 0),
                zone = zone,
            ),
        )
    }

    @Test
    fun detailDateTimeAlwaysIncludesYear() {
        assertEquals(
            "2026年11月5日 19:30",
            HistoryFormat.formatFullDateTime(at(2026, 11, 5, 19, 30), zone),
        )
    }

    @Test
    fun durationUsesExistingTimerFormat() {
        assertEquals("38:12", HistoryFormat.formatDuration(38 * 60_000L + 12_000L))
        assertEquals("1:05:03", HistoryFormat.formatDuration(3_903_000L))
        assertEquals("0:00", HistoryFormat.formatDuration(-5_000L))
    }
}
