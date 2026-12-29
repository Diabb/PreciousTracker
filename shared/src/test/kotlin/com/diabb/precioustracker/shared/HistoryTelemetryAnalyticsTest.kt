package com.diabb.precioustracker.shared

import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.HistoryTelemetryAnalytics
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotSegmentSummary
import com.diabb.precioustracker.shared.domain.SnapshotSessionSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HistoryTelemetryAnalyticsTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val today = LocalDate.of(2026, 12, 28)

    private fun day(offsetDays: Long, hours: Double, goalHours: Int = 15, pauseMinutes: Long = 0L): SnapshotDaySummary {
        val date = today.minusDays(offsetDays)
        val totalMs = (hours * DomainConstants.MILLIS_PER_HOUR).toLong()
        val start = date.atTime(8, 0).atZone(zone).toInstant()
        val segments = if (pauseMinutes > 0L) {
            val midEnd = start.plusSeconds(4 * 3600L)
            val resume = midEnd.plusSeconds(pauseMinutes * 60L)
            val restMs = (totalMs - 4 * 3600_000L).coerceAtLeast(0L)
            listOf(
                SnapshotSegmentSummary(1L, start, midEnd),
                SnapshotSegmentSummary(2L, resume, resume.plusMillis(restMs)),
            )
        } else {
            listOf(SnapshotSegmentSummary(1L, start, start.plusMillis(totalMs)))
        }
        return SnapshotDaySummary(
            date = date,
            totalMillis = totalMs,
            goalReached = hours >= goalHours,
            sessions = listOf(
                SnapshotSessionSummary(
                    id = offsetDays + 1L,
                    startedAt = start,
                    endedAt = segments.last().endedAt,
                    totalMillis = totalMs,
                    segments = segments,
                ),
            ),
        )
    }

    @Test
    fun `returns null when no summaries exist`() {
        assertNull(HistoryTelemetryAnalytics.compute(emptyList(), today, zone, 15))
    }

    @Test
    fun `computes dispersion, heatmap, histogram and pauses for 10 days`() {
        val summaries = listOf(
            day(9, 14.0),
            day(8, 15.0),
            day(7, 15.5, pauseMinutes = 40),
            day(6, 16.2),
            day(5, 13.5),
            day(4, 15.2, pauseMinutes = 25),
            day(3, 15.8),
            day(2, 16.5),
            day(1, 15.1),
            day(0, 9.2),
        )
        val stats = HistoryTelemetryAnalytics.compute(summaries, today, zone, goalHours = 15)
        assertNotNull(stats)
        requireNotNull(stats)

        assertEquals(90, stats.heatmap90d.size)
        assertEquals(4, stats.heatmap90d.last())
        assertEquals(24, stats.hourlyWearProbability.size)
        assertEquals(6, stats.durationBuckets.size)
        assertEquals(9, stats.durationBuckets.sumOf { it.count })
        assertTrue(stats.stdDevMillis > 0L)
        assertTrue(stats.p90Millis >= stats.medianMillis)
        assertTrue(stats.iqrHighMillis >= stats.iqrLowMillis)
        assertTrue(stats.adherence14hPercent > 0.0)
        assertEquals(40L * 60_000L, stats.maxPauseMillis)
        assertEquals(5, stats.recentLog.size)
        assertTrue(stats.scheduleEntropy in 0.0..1.0)
    }

    @Test
    fun `formats signed minutes accurately`() {
        assertEquals("+18m", HistoryTelemetryAnalytics.formatSignedMinutes(18 * 60_000L))
        assertEquals("-42m", HistoryTelemetryAnalytics.formatSignedMinutes(-42 * 60_000L))
        assertEquals("+0m", HistoryTelemetryAnalytics.formatSignedMinutes(0L))
    }

    @Test
    fun `handles single day gracefully`() {
        val stats = HistoryTelemetryAnalytics.compute(listOf(day(1, 15.0)), today, zone, 15)
        assertNotNull(stats)
        requireNotNull(stats)
        assertEquals(0L, stats.stdDevMillis)
        assertEquals(0.0, stats.linearSlopeMinutesPerWeek, 0.001)
        assertNull(stats.startStdDevMinutes)
    }
}
