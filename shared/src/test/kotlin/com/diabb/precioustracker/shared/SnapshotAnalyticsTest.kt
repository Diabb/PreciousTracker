package com.diabb.precioustracker.shared

import com.diabb.precioustracker.shared.backup.toBackupPayload
import com.diabb.precioustracker.shared.domain.ContraceptionPhase
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotAnalytics
import com.diabb.precioustracker.shared.domain.SnapshotConcentrationLevel
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.domain.WearTimeRemoval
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

        val overtimeSummaries = listOf(SnapshotDaySummary(today, 18L * DomainConstants.MILLIS_PER_HOUR, goalReached = true))
        val overtimeBar = SnapshotAnalytics.computeDayBars(overtimeSummaries, goalHours = 15, today = today, days = 1).single()
        assertEquals(1f, overtimeBar.progress, 0.0001f)
        assertEquals(1.2f, overtimeBar.rawRatio, 0.0001f)

        val stats30 = SnapshotAnalytics.computeWindowStats(summaries, today, days = 30)
        assertEquals(3, stats30.streakDays)
        assertEquals(3, stats30.bestStreakDays)
        assertEquals(4, stats30.activeDays)
        assertEquals(4, stats30.goalMetDays)
        assertEquals(30, stats30.totalDays)
        assertEquals(4L * 15L * DomainConstants.MILLIS_PER_HOUR, stats30.totalWornMillis)
        assertEquals((4L * 15L * DomainConstants.MILLIS_PER_HOUR) / 30L, stats30.averageDailyMillis)
        assertEquals(15L * DomainConstants.MILLIS_PER_HOUR, stats30.averageActiveDayMillis)
        assertEquals(100, stats30.successRatePercent)
        assertEquals(4, stats30.evaluatedDays)
    }

    @Test
    fun `window stats excludes incomplete today and rounds success rate`() {
        val today = LocalDate.of(2026, 12, 20)
        val h = DomainConstants.MILLIS_PER_HOUR
        val summariesWithIncompleteToday = listOf(
            SnapshotDaySummary(today, 8L * h, goalReached = false),
            SnapshotDaySummary(today.minusDays(1), 15L * h, goalReached = true),
            SnapshotDaySummary(today.minusDays(2), 15L * h, goalReached = true),
            SnapshotDaySummary(today.minusDays(3), 15L * h, goalReached = true),
            SnapshotDaySummary(today.minusDays(4), 15L * h, goalReached = true),
            SnapshotDaySummary(today.minusDays(5), 15L * h, goalReached = true),
            SnapshotDaySummary(today.minusDays(6), 15L * h, goalReached = true),
        )
        val statsIncomplete = SnapshotAnalytics.computeWindowStats(summariesWithIncompleteToday, today, days = 7)
        assertEquals(6, statsIncomplete.goalMetDays)
        assertEquals(6, statsIncomplete.evaluatedDays)
        assertEquals(100, statsIncomplete.successRatePercent)
        assertEquals(15L * h, statsIncomplete.averageDailyMillis)
        assertEquals(15L * h, statsIncomplete.averageActiveDayMillis)
        assertEquals(98L * h, statsIncomplete.totalWornMillis)

        val statsOnlyIncompleteToday = SnapshotAnalytics.computeWindowStats(
            listOf(SnapshotDaySummary(today, 3L * h, goalReached = false)),
            today,
            days = 1,
        )
        assertEquals(0L, statsOnlyIncompleteToday.averageDailyMillis)
        assertEquals(0L, statsOnlyIncompleteToday.averageActiveDayMillis)

        val summariesWithPastMiss = listOf(
            SnapshotDaySummary(today, 15L * h, goalReached = true),
            SnapshotDaySummary(today.minusDays(1), 10L * h, goalReached = false),
            SnapshotDaySummary(today.minusDays(2), 15L * h, goalReached = true),
            SnapshotDaySummary(today.minusDays(3), 15L * h, goalReached = true),
            SnapshotDaySummary(today.minusDays(4), 15L * h, goalReached = true),
            SnapshotDaySummary(today.minusDays(5), 15L * h, goalReached = true),
            SnapshotDaySummary(today.minusDays(6), 15L * h, goalReached = true),
        )
        val statsRounded = SnapshotAnalytics.computeWindowStats(summariesWithPastMiss, today, days = 7)
        assertEquals(6, statsRounded.goalMetDays)
        assertEquals(7, statsRounded.evaluatedDays)
        assertEquals(86, statsRounded.successRatePercent)
        assertEquals(15L * h, statsRounded.bestDayMillis)
        assertEquals(100L * h, statsRounded.allTimeTotalMillis)
        assertEquals(7, statsRounded.allTimeDaysCount)
        assertTrue(statsRounded.averageDeltaMillis < 0L)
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

    @Test
    fun `contraception phase requires two consecutive contraceptive spermograms`() {
        val d1 = Instant.parse("2026-08-01T10:00:00Z").toEpochMilli()
        val d2 = Instant.parse("2026-10-01T10:00:00Z").toEpochMilli()
        val d3 = Instant.parse("2026-12-01T10:00:00Z").toEpochMilli()

        assertEquals(ContraceptionPhase.INITIATION, SnapshotAnalytics.computeContraceptionPhase(emptyList()))
        assertEquals(
            ContraceptionPhase.PENDING_CONFIRMATION,
            SnapshotAnalytics.computeContraceptionPhase(listOf(SnapshotSpermTest(1L, d1, 0.5, null, null, ""))),
        )
        assertEquals(
            ContraceptionPhase.CONFIRMED,
            SnapshotAnalytics.computeContraceptionPhase(
                listOf(
                    SnapshotSpermTest(1L, d1, 0.5, null, null, ""),
                    SnapshotSpermTest(2L, d2, 0.2, null, null, ""),
                ),
            ),
        )
        assertEquals(
            ContraceptionPhase.INITIATION,
            SnapshotAnalytics.computeContraceptionPhase(
                listOf(
                    SnapshotSpermTest(1L, d1, 0.5, null, null, ""),
                    SnapshotSpermTest(2L, d2, 0.2, null, null, ""),
                    SnapshotSpermTest(3L, d3, 2.0, null, null, ""),
                ),
            ),
        )
    }

    @Test
    fun `remaining pause margin reflects off-time since midnight including idle late start and overnight wear`() {
        val h = DomainConstants.MILLIS_PER_HOUR
        val day = LocalDate.of(2026, 12, 20)
        val at0730 = day.atTime(7, 30).atZone(zone).toInstant()
        val at1400 = day.atTime(14, 0).atZone(zone).toInstant()
        val idleSnapshot = CompanionSnapshot(
            revisionEpochMs = at0730.toEpochMilli(),
            settings = SnapshotSettings(goalHours = 15),
            sessions = emptyList(),
            spermTests = emptyList(),
        )
        // Goal 15h => 9h off-time budget: at 07:30 idle -> 1h30 left; at 14:00 idle -> 0m left.
        assertEquals(90L * 60_000L, SnapshotAnalytics.computeActiveProgress(idleSnapshot, at0730, zone).remainingPauseMillis)
        assertEquals(0L, SnapshotAnalytics.computeActiveProgress(idleSnapshot, at1400, zone).remainingPauseMillis)

        // Started at 02:00, wore 02:00-04:00 and 06:00-08:00, paused until 11:00 => 7h off since 00:00 => 2h left.
        val start0200 = day.atTime(2, 0).atZone(zone).toInstant()
        val pausedSnapshot = idleSnapshot.copy(
            sessions = listOf(
                SnapshotSession(
                    id = 1L,
                    startedAtEpochMs = start0200.toEpochMilli(),
                    endedAtEpochMs = null,
                    state = SnapshotSessionState.PAUSED,
                    isManual = false,
                    segments = listOf(
                        SnapshotSegment(start0200.toEpochMilli(), start0200.plusSeconds(2 * 3600L).toEpochMilli()),
                        SnapshotSegment(start0200.plusSeconds(4 * 3600L).toEpochMilli(), start0200.plusSeconds(6 * 3600L).toEpochMilli()),
                    ),
                ),
            ),
        )
        val pausedNow = day.atTime(11, 0).atZone(zone).toInstant()
        assertEquals(2L * h, SnapshotAnalytics.computeActiveProgress(pausedSnapshot, pausedNow, zone).remainingPauseMillis)

        // Overnight wear from yesterday 18:00 to today 09:00 => at 14:00 idle, only 5h off today => 4h left.
        val overnightStart = day.minusDays(1).atTime(18, 0).atZone(zone).toInstant()
        val overnightEnd = day.atTime(9, 0).atZone(zone).toInstant()
        val overnightSnapshot = idleSnapshot.copy(
            sessions = listOf(
                SnapshotSession(
                    id = 2L,
                    startedAtEpochMs = overnightStart.toEpochMilli(),
                    endedAtEpochMs = overnightEnd.toEpochMilli(),
                    state = SnapshotSessionState.COMPLETED,
                    isManual = false,
                    segments = listOf(SnapshotSegment(overnightStart.toEpochMilli(), overnightEnd.toEpochMilli())),
                ),
            ),
        )
        assertEquals(4L * h, SnapshotAnalytics.computeActiveProgress(overnightSnapshot, at1400, zone).remainingPauseMillis)
    }

    @Test
    fun `catch up 48h activates only when prior history misses yesterday goal and clears once caught up`() {
        val h = DomainConstants.MILLIS_PER_HOUR
        val today = LocalDate.of(2026, 12, 20)
        val yesterday = today.minusDays(1)

        assertNull(SnapshotAnalytics.computeCatchUp48h(emptyList(), goalHours = 15, today = today))
        assertNull(
            SnapshotAnalytics.computeCatchUp48h(
                listOf(SnapshotDaySummary(yesterday, 15L * h, goalReached = true)),
                goalHours = 15,
                today = today,
            ),
        )

        val info = SnapshotAnalytics.computeCatchUp48h(
            listOf(
                SnapshotDaySummary(yesterday, 10L * h, goalReached = false),
                SnapshotDaySummary(today, 12L * h, goalReached = false),
            ),
            goalHours = 15,
            today = today,
        )
        assertEquals(10L * h, info?.yesterdayWornMillis)
        assertEquals(22L * h, info?.combined48hMillis)
        assertEquals(30L * h, info?.target48hMillis)
        assertEquals(8L * h, info?.remainingTodayMillis)

        assertNull(
            SnapshotAnalytics.computeCatchUp48h(
                listOf(
                    SnapshotDaySummary(yesterday, 10L * h, goalReached = false),
                    SnapshotDaySummary(today, 20L * h, goalReached = true),
                ),
                goalHours = 15,
                today = today,
            ),
        )
    }

    @Test
    fun `wear time removal splits, deletes active session, and pauses trimmed open session`() {
        val h = DomainConstants.MILLIS_PER_HOUR
        val t0 = Instant.parse("2026-12-20T08:00:00Z").toEpochMilli()
        val sessions = listOf(
            SnapshotSession(1L, t0, t0 + 4 * h, SnapshotSessionState.COMPLETED, false, listOf(SnapshotSegment(t0, t0 + 4 * h))),
            SnapshotSession(2L, t0 + 5 * h, null, SnapshotSessionState.ACTIVE, false, listOf(SnapshotSegment(t0 + 5 * h, null))),
        )
        val nowMs = t0 + 8 * h

        val invalid = WearTimeRemoval.planWearTimeRemoval(sessions, t0 + 2 * h, t0 + h, nowMs)
        assertFalse(invalid.hasChanges)

        val split = WearTimeRemoval.planWearTimeRemoval(sessions, t0 + h, t0 + 2 * h, nowMs)
        assertTrue(split.sessionIdsToDelete.isEmpty())
        assertEquals(1, split.sessionsToUpdate.size)
        assertEquals(2, split.sessionsToUpdate.single().replacementSegments.size)
        assertFalse(split.activeSessionDeleted)

        val trimOpen = WearTimeRemoval.planWearTimeRemoval(sessions, t0 + 7 * h, nowMs, nowMs)
        assertEquals(SnapshotSessionState.PAUSED, trimOpen.sessionsToUpdate.single().updatedSession.state)
        assertNull(trimOpen.sessionsToUpdate.single().updatedSession.endedAtEpochMs)

        val deleteActive = WearTimeRemoval.planWearTimeRemoval(sessions, t0 + 5 * h, nowMs, nowMs)
        assertEquals(listOf(2L), deleteActive.sessionIdsToDelete)
        assertTrue(deleteActive.activeSessionDeleted)

        assertEquals(h, WearTimeRemoval.computeOverlapMillis(sessions.first().segments, t0 + h, t0 + 2 * h, nowMs))
    }

    @Test
    fun `findMigrationConflicts ignores exact duplicates and flags overlaps and changed end times`() {
        val h = DomainConstants.MILLIS_PER_HOUR
        val t0 = LocalDate.of(2026, 12, 20).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        val watchSessions = listOf(
            SnapshotSession(
                id = 1L,
                startedAtEpochMs = t0,
                endedAtEpochMs = t0 + 2 * h,
                state = SnapshotSessionState.COMPLETED,
                isManual = false,
                segments = listOf(SnapshotSegment(t0, t0 + 2 * h)),
            ),
            SnapshotSession(
                id = 2L,
                startedAtEpochMs = t0 + 10 * h,
                endedAtEpochMs = t0 + 16 * h,
                state = SnapshotSessionState.COMPLETED,
                isManual = false,
                segments = listOf(SnapshotSegment(t0 + 10 * h, t0 + 16 * h)),
            ),
        )
        val phoneRanges = listOf(
            com.diabb.precioustracker.shared.protocol.SessionRange(t0, t0 + 2 * h),
            com.diabb.precioustracker.shared.protocol.SessionRange(t0 + 10 * h, t0 + 14 * h),
            com.diabb.precioustracker.shared.protocol.SessionRange(t0 + 15 * h, t0 + 18 * h),
            com.diabb.precioustracker.shared.protocol.SessionRange(t0 + 20 * h, t0 + 22 * h),
        )
        val conflicts = SnapshotAnalytics.findMigrationConflicts(phoneRanges, watchSessions, nowEpochMs = t0 + 24 * h)
        assertEquals(2, conflicts.size)
        assertEquals(2L, conflicts[0].watchSessionId)
        assertEquals(t0 + 14 * h, conflicts[0].phoneEndEpochMs)
        assertEquals(2L, conflicts[1].watchSessionId)
        assertEquals(t0 + 15 * h, conflicts[1].phoneStartEpochMs)

        // Same start/end but edited interior segments must be flagged as a conflict rather than skipped.
        val editedInner = listOf(
            com.diabb.precioustracker.shared.protocol.SessionRange(
                startEpochMs = t0,
                endEpochMs = t0 + 2 * h,
                segments = listOf(
                    SnapshotSegment(t0, t0 + h / 2),
                    SnapshotSegment(t0 + h, t0 + 2 * h),
                ),
            ),
        )
        val innerConflicts = SnapshotAnalytics.findMigrationConflicts(editedInner, watchSessions, nowEpochMs = t0 + 24 * h)
        assertEquals(1, innerConflicts.size)
        assertEquals(1L, innerConflicts.single().watchSessionId)
    }
}
