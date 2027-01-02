package com.diabb.precioustracker.shared

import com.diabb.precioustracker.shared.domain.AdvancedAnalytics
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotSegmentSummary
import com.diabb.precioustracker.shared.domain.SnapshotSessionSummary
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class AdvancedAnalyticsTest {
    private val utc = ZoneOffset.UTC
    private val hourMs = 3_600_000L

    @Test
    fun `computeSpermTestCompliance uses strictly preceding 90-day window and skips zero-day tests`() {
        val testDate = LocalDate.of(2026, 12, 20)
        val test1 = SnapshotSpermTest(
            id = 1L,
            dateEpochMs = testDate.atTime(10, 0).atZone(utc).toInstant().toEpochMilli(),
            concentrationMillionPerMl = 0.4,
            mobilityPercent = 15,
            abstinenceDays = 3,
            note = "",
        )
        val test2WithoutHistory = SnapshotSpermTest(
            id = 2L,
            dateEpochMs = LocalDate.of(2025, 1, 10).atTime(10, 0).atZone(utc).toInstant().toEpochMilli(),
            concentrationMillionPerMl = 12.0,
            mobilityPercent = 40,
            abstinenceDays = 3,
            note = "",
        )
        val summaries = listOf(
            // Exactly 91 days before -> excluded
            SnapshotDaySummary(testDate.minusDays(91), 16 * hourMs, true),
            // Exactly 90 days before -> included (goal met)
            SnapshotDaySummary(testDate.minusDays(90), 15 * hourMs, true),
            // Mid-window -> included (goal not met)
            SnapshotDaySummary(testDate.minusDays(30), 9 * hourMs, false),
            // 1 day before -> included (goal met)
            SnapshotDaySummary(testDate.minusDays(1), 15 * hourMs, true),
            // On test day -> excluded
            SnapshotDaySummary(testDate, 1 * hourMs, false),
        )

        val result = AdvancedAnalytics.computeSpermTestCompliance(summaries, listOf(test1, test2WithoutHistory), utc)
        assertEquals(1, result.size)
        val c1 = result.getValue(1L)
        assertEquals(90, c1.windowDays)
        assertEquals(3, c1.trackedDays)
        assertEquals(2, c1.goalMetDays)
        assertEquals(67, c1.successRatePercent)
        assertEquals(13 * hourMs, c1.averageDailyMillis)
        assertNull(result[2L])
    }

    @Test
    fun `computeMonthlyComparison orders newest first, excludes incomplete today, and computes delta`() {
        val today = LocalDate.of(2026, 12, 15)
        val summaries = listOf(
            // October: 2 days, 1 met -> 50%
            SnapshotDaySummary(LocalDate.of(2026, 10, 1), 15 * hourMs, true),
            SnapshotDaySummary(LocalDate.of(2026, 10, 2), 10 * hourMs, false),
            // November: 2 days, 2 met -> 100%, delta +50
            SnapshotDaySummary(LocalDate.of(2026, 11, 5), 16 * hourMs, true),
            SnapshotDaySummary(LocalDate.of(2026, 11, 6), 15 * hourMs, true),
            // December: 1 completed met day + incomplete today (must NOT lower rate)
            SnapshotDaySummary(LocalDate.of(2026, 12, 14), 15 * hourMs, true),
            SnapshotDaySummary(today, 4 * hourMs, false),
        )

        val months = AdvancedAnalytics.computeMonthlyComparison(summaries, today, maxMonths = 2)
        assertEquals(2, months.size)
        assertEquals(YearMonth.of(2026, 12), months[0].yearMonth)
        assertEquals(2, months[0].trackedDays)
        assertEquals(1, months[0].evaluatedDays)
        assertEquals(100, months[0].successRatePercent)
        assertEquals(15 * hourMs, months[0].averageActiveDayMillis)
        assertEquals(0, months[0].deltaSuccessRateVsPrevious)

        assertEquals(YearMonth.of(2026, 11), months[1].yearMonth)
        assertEquals(100, months[1].successRatePercent)
        assertNull(months[1].deltaSuccessRateVsPrevious)

        val allThree = AdvancedAnalytics.computeMonthlyComparison(summaries, today, maxMonths = 12)
        assertEquals(3, allThree.size)
        assertEquals(50, allThree[1].deltaSuccessRateVsPrevious)
        assertEquals(50, allThree[2].successRatePercent)
        assertNull(allThree[2].deltaSuccessRateVsPrevious)
    }

    @Test
    fun `computeWearProfile handles circular midnight mean, opposite times, pauses, and empty input`() {
        val today = LocalDate.of(2026, 12, 20)
        val empty = AdvancedAnalytics.computeWearProfile(emptyList(), today, utc)
        assertEquals(0, empty.analyzedDays)
        assertNull(empty.averageStartMinuteOfDay)
        assertNull(empty.averageEndMinuteOfDay)
        assertEquals(7, empty.weekdayStats.size)

        val day1 = SnapshotDaySummary(
            date = LocalDate.of(2026, 12, 18), // Friday
            totalMillis = 15 * hourMs,
            goalReached = true,
            sessions = listOf(
                SnapshotSessionSummary(
                    sessionId = 1L,
                    totalMillis = 15 * hourMs,
                    isManual = false,
                    segments = listOf(
                        SnapshotSegmentSummary(Instant.parse("2026-12-18T23:30:00Z"), Instant.parse("2026-12-19T05:00:00Z")),
                        SnapshotSegmentSummary(Instant.parse("2026-12-19T06:00:00Z"), Instant.parse("2026-12-19T15:30:00Z")),
                    ),
                ),
            ),
        )
        val day2 = SnapshotDaySummary(
            date = LocalDate.of(2026, 12, 19), // Saturday
            totalMillis = 12 * hourMs,
            goalReached = false,
            sessions = listOf(
                SnapshotSessionSummary(
                    sessionId = 2L,
                    totalMillis = 12 * hourMs,
                    isManual = false,
                    segments = listOf(
                        SnapshotSegmentSummary(Instant.parse("2026-12-19T00:30:00Z"), Instant.parse("2026-12-19T03:30:00Z")),
                    ),
                ),
            ),
        )

        val profile = AdvancedAnalytics.computeWearProfile(listOf(day1, day2), today, utc, windowDays = 90)
        assertEquals(2, profile.analyzedDays)
        // Circular mean of 23:30 (1410) and 00:30 (30) is 00:00 (0), NOT 12:00 (720)
        assertEquals(0, profile.averageStartMinuteOfDay)
        // Opposite end times 15:30 and 03:30 are exactly 12h apart -> null
        assertNull(profile.averageEndMinuteOfDay)
        // 1 pause of 1 hour across 2 analyzed days -> 0.5 pauses/day, 30 min/day
        assertEquals(0.5, profile.averagePausesPerDay, 0.001)
        assertEquals(hourMs / 2, profile.averageDailyPauseMillis)
        assertEquals(100, profile.weekdayStats.first { it.dayOfWeek == DayOfWeek.FRIDAY }.successRatePercent)
        assertEquals(0, profile.weekdayStats.first { it.dayOfWeek == DayOfWeek.SATURDAY }.successRatePercent)
        assertTrue(profile.weekdayStats.first { it.dayOfWeek == DayOfWeek.MONDAY }.evaluatedDays == 0)
    }
}
