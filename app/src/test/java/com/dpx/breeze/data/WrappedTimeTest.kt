package com.dpx.breeze.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WrappedTimeTest {
    private val song = MediaItem("a1234567890", "First", "Artist", null)
    private val now = LocalDate.of(2026, 1, 2).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun stats(scope: WrappedScope, careerMs: Long, weekMs: Long, yearMs: Long) =
        WrappedEngine.buildPeriodStats(
            scope, listOf(PlayCountEntry(song, 1, now), PlayCountEntry(song.copy(id = "b1234567890"), 1, now)),
            emptyList(), 2, careerMs,
            mapOf(
                "weeks" to mapOf("week_2025-12-29" to mapOf("ms" to weekMs, "dailyMs" to listOf(0L, 0L, 0L, 0L, weekMs))),
                "years" to mapOf("year_2026" to mapOf("ms" to yearMs))
            ), now
        )

    @Test fun twoBriefStartsNeverBecomeSevenMinutes() {
        for (scope in WrappedScope.entries) {
            val result = stats(scope, 19_000, 19_000, 19_000)
            assertEquals(0, result.minutesListened)
            assertEquals(0, result.careerMinutes)
            assertEquals(1, result.activeDaysCount)
            assertEquals(19_000L, result.weeklyDayMs[4])
        }
    }

    @Test fun weekCrossingNewYearUsesSeparateClocks() {
        fun minutes(scope: WrappedScope) = stats(scope, 960_000, 185_000, 70_000).minutesListened
        assertEquals(3, minutes(WrappedScope.WEEKLY))
        assertEquals(1, minutes(WrappedScope.YEARLY))
        assertEquals(16, minutes(WrappedScope.ALL_TIME))
    }

    @Test fun missingRecapDoesNotInventTimeFromLongSongsOrOldLifetimeTotals() {
        val plays = listOf(PlayCountEntry(song.copy(duration = 360_000), 25, now))
        val result = WrappedEngine.buildPeriodStats(WrappedScope.YEARLY, plays, emptyList(), 25,
            3_600_000, emptyMap(), now)
        assertEquals(0, result.minutesListened)
        assertEquals(60, result.careerMinutes)
        assertEquals(0, result.activeDaysCount)
    }
}
