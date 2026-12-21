package com.diabb.precioustracker.shared

import com.diabb.precioustracker.shared.backup.toBackupPayload
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotAnalytics
import com.diabb.precioustracker.shared.domain.SnapshotConcentrationLevel
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SnapshotAnalyticsTest {
    private val zone = ZoneId.of("Europe/Paris")

    @Test
    fun `midnight crossing session stays attached to local start date and detects overtime`() {
        val start = LocalDate.of(2026, 12, 10).atTime(22, 0).atZone(zone).toInstant()
        val nowOvertime = start.plusSeconds(25 * 3600L)
        val snapshot = CompanionSnapshot(
            revisionEpochMs = nowOvertime.toEpochMilli(),
            settings = SnapshotSettings(goalHours = 15),
            sessions = listOf(
                SnapshotSession(
                    id = 1L,
                    startedAtEpochMs = start.toEpochMilli(),
                    endedAtEpochMs = null,
                    state = SnapshotSessionState.ACTIVE,
                    isManual = false,
                    segments = listOf(SnapshotSegment(start.toEpochMilli(), null)),
                ),
            ),
            spermTests = emptyList(),
        )

        val progress = SnapshotAnalytics.computeActiveProgress(snapshot, nowOvertime, zone)
        assertEquals(SnapshotWearStatus.WEARING, progress.status)
        assertEquals(25L * DomainConstants.MILLIS_PER_HOUR, progress.wornMillis)
        assertTrue(progress.isGoalReached)
        assertTrue(progress.isOvertime24h)
        assertNull(progress.estimatedGoalEnd)

        val summaries = SnapshotAnalytics.computeDailySummaries(snapshot, nowOvertime, zone)
        assertEquals(1, summaries.size)
        assertEquals(LocalDate.of(2026, 12, 10), summaries.single().date)
    }

    @Test
    fun `streak, 7d and 30d bars and window stats match expected values`() {
        val today = LocalDate.of(2026, 12, 20)
        val sessions = listOf(0L, 1L, 2L, 4L).mapIndexed { index, daysAgo ->
            val start = today.minusDays(daysAgo).atTime(8, 0).atZone(zone).toInstant()
            val end = start.plusSeconds(15 * 3600L)
            SnapshotSession(
                id = (index + 1).toLong(),
                startedAtEpochMs = start.toEpochMilli(),
                endedAtEpochMs = end.toEpochMilli(),
                state = SnapshotSessionState.COMPLETED,
                isManual = false,
                segments = listOf(SnapshotSegment(start.toEpochMilli(), end.toEpochMilli())),
            )
        }
        val snapshot = CompanionSnapshot(
            revisionEpochMs = today.atTime(23, 0).atZone(zone).toInstant().toEpochMilli(),
            settings = SnapshotSettings(goalHours = 15),
            sessions = sessions,
            spermTests = emptyList(),
        )

        val now = today.atTime(23, 30).atZone(zone).toInstant()
        val summaries = SnapshotAnalytics.computeDailySummaries(snapshot, now, zone)
        assertEquals(3, SnapshotAnalytics.computeStreak(summaries, today))

        val bars7 = SnapshotAnalytics.computeDayBars(summaries, goalHours = 15, today = today, days = 7)
        val bars30 = SnapshotAnalytics.computeDayBars(summaries, goalHours = 15, today = today, days = 30)
        assertEquals(7, bars7.size)
        assertEquals(30, bars30.size)
        assertTrue(bars7.last().isToday)
        assertTrue(bars7.last().goalReached)

        val stats30 = SnapshotAnalytics.computeWindowStats(summaries, today, days = 30)
        assertEquals(3, stats30.streakDays)
        assertEquals(4, stats30.goalMetDays)
        assertEquals(30, stats30.totalDays)
        assertEquals((4L * 15L * DomainConstants.MILLIS_PER_HOUR) / 30L, stats30.averageDailyMillis)
    }

    @Test
    fun `overlap detection, who thresholds, next test date and backup conversion work`() {
        val segStart = Instant.parse("2026-12-20T08:00:00Z").toEpochMilli()
        val segEnd = Instant.parse("2026-12-20T12:00:00Z").toEpochMilli()
        val sessions = listOf(
            SnapshotSession(
                id = 1L,
                startedAtEpochMs = segStart,
                endedAtEpochMs = segEnd,
                state = SnapshotSessionState.COMPLETED,
                isManual = true,
                segments = listOf(SnapshotSegment(segStart, segEnd)),
            ),
        )

        assertTrue(SnapshotAnalytics.hasOverlap(segStart + 1_000L, segEnd + 1_000L, sessions, segEnd))
        assertFalse(SnapshotAnalytics.hasOverlap(segEnd, segEnd + 3_600_000L, sessions, segEnd))

        assertNull(SnapshotAnalytics.classifyConcentration(null))
        assertEquals(SnapshotConcentrationLevel.CONTRACEPTIVE, SnapshotAnalytics.classifyConcentration(0.5))
        assertEquals(SnapshotConcentrationLevel.INTERMEDIATE, SnapshotAnalytics.classifyConcentration(1.0))
        assertEquals(SnapshotConcentrationLevel.INTERMEDIATE, SnapshotAnalytics.classifyConcentration(15.0))
        assertEquals(SnapshotConcentrationLevel.NORMAL, SnapshotAnalytics.classifyConcentration(15.1))

        val testDate = Instant.parse("2026-10-01T10:00:00Z")
        val tests = listOf(
            SnapshotSpermTest(1L, testDate.toEpochMilli(), 0.3, 10, 3, "OK"),
        )
        val autoNext = SnapshotAnalytics.computeNextTestDate(tests, overrideEpochMs = null)
        assertEquals(testDate.plusSeconds(90L * 86_400L), autoNext)
        val overrideNext = Instant.parse("2027-02-01T10:00:00Z")
        assertEquals(overrideNext, SnapshotAnalytics.computeNextTestDate(tests, overrideNext.toEpochMilli()))

        val snapshot = CompanionSnapshot(
            revisionEpochMs = segEnd,
            settings = SnapshotSettings(goalHours = 15),
            sessions = sessions,
            spermTests = tests,
        )
        val backup = snapshot.toBackupPayload(exportedAtEpochMs = segEnd + 1_000L)
        assertEquals(1, backup.schemaVersion)
        assertEquals(1, backup.sessions.size)
        assertEquals(1, backup.spermTests.size)
        assertEquals("OK", backup.spermTests.single().note)
        assertEquals("01:30", DurationFormat.formatClock(90L * 60_000L))
    }
}
