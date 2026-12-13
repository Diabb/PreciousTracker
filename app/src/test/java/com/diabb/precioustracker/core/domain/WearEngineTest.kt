package com.diabb.precioustracker.core.domain

import com.diabb.precioustracker.core.data.SessionState
import com.diabb.precioustracker.core.data.SessionWithSegments
import com.diabb.precioustracker.core.data.WearSegmentEntity
import com.diabb.precioustracker.core.data.WearSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class WearEngineTest {
    private val utc = ZoneId.of("UTC")

    @Test
    fun `active session computes multi-segment worn time and estimated end`() {
        val start = Instant.parse("2026-11-28T07:00:00Z")
        val pauseAt = Instant.parse("2026-11-28T11:00:00Z") // 4h
        val resumeAt = Instant.parse("2026-11-28T12:00:00Z") // 1h pause
        val now = Instant.parse("2026-11-28T16:30:00Z") // +4h30 => 8h30 total

        val session = SessionWithSegments(
            session = WearSessionEntity(id = 1L, state = SessionState.ACTIVE, startedAt = start),
            segments = listOf(
                WearSegmentEntity(id = 1L, sessionId = 1L, startedAt = start, endedAt = pauseAt),
                WearSegmentEntity(id = 2L, sessionId = 1L, startedAt = resumeAt, endedAt = null),
            ),
        )

        val result = WearEngine.computeActiveProgress(
            activeSession = session,
            allSessions = listOf(session),
            goalHours = 15,
            now = now,
            zone = utc,
        )

        assertEquals(WearStatus.WEARING, result.status)
        assertEquals((8 * 60 + 30) * 60_000L, result.wornMillis)
        assertFalse(result.isGoalReached)
        assertFalse(result.isOvertime24h)
        assertEquals(Instant.parse("2026-11-28T23:00:00Z"), result.estimatedGoalEnd)
    }

    @Test
    fun `active session continues across midnight as a single session and flags overtime after 24 hours`() {
        val start = Instant.parse("2026-11-27T11:00:00Z")
        val afterMidnight = Instant.parse("2026-11-28T01:00:00Z") // 14h continuous across midnight

        val session = SessionWithSegments(
            session = WearSessionEntity(id = 1L, state = SessionState.ACTIVE, startedAt = start),
            segments = listOf(WearSegmentEntity(id = 1L, sessionId = 1L, startedAt = start, endedAt = null)),
        )

        val progress = WearEngine.computeActiveProgress(session, listOf(session), 15, afterMidnight, utc)
        assertEquals(14 * 3_600_000L, progress.wornMillis)
        assertFalse(progress.isGoalReached)
        assertFalse(progress.isOvertime24h)
        assertEquals(Instant.parse("2026-11-28T02:00:00Z"), progress.estimatedGoalEnd)

        val overtimeNow = Instant.parse("2026-11-28T12:00:00Z") // 25h continuous
        val overtime = WearEngine.computeActiveProgress(session, listOf(session), 15, overtimeNow, utc)
        assertEquals(25 * 3_600_000L, overtime.wornMillis)
        assertTrue(overtime.isGoalReached)
        assertTrue(overtime.isOvertime24h)
        assertEquals(null, overtime.estimatedGoalEnd)
    }

    @Test
    fun `completed overnight session counts on start day and leaves next day at zero when idle`() {
        val start = Instant.parse("2026-11-27T11:00:00Z")
        val end = Instant.parse("2026-11-28T02:00:00Z") // 15h finished after midnight

        val completed = SessionWithSegments(
            session = WearSessionEntity(id = 1L, state = SessionState.COMPLETED, startedAt = start, endedAt = end),
            segments = listOf(WearSegmentEntity(id = 1L, sessionId = 1L, startedAt = start, endedAt = end)),
        )

        val idleNextDay = WearEngine.computeActiveProgress(
            activeSession = null,
            allSessions = listOf(completed),
            goalHours = 15,
            now = Instant.parse("2026-11-28T02:05:00Z"),
            zone = utc,
        )
        assertEquals(WearStatus.IDLE, idleNextDay.status)
        assertEquals(0L, idleNextDay.wornMillis)
        assertFalse(idleNextDay.isGoalReached)
    }

    @Test
    fun `overtime follows the current uninterrupted segment and not the session age`() {
        val start = Instant.parse("2026-11-27T00:00:00Z")
        val pauseAt = Instant.parse("2026-11-27T20:00:00Z")
        val resumeAt = Instant.parse("2026-11-28T07:00:00Z")
        val now = Instant.parse("2026-11-28T08:00:00Z") // 32h since session start, 1h continuous

        fun sessionWithOpenSegment(openStartedAt: Instant) = SessionWithSegments(
            session = WearSessionEntity(id = 1L, state = SessionState.ACTIVE, startedAt = start),
            segments = listOf(
                WearSegmentEntity(id = 1L, sessionId = 1L, startedAt = start, endedAt = pauseAt),
                WearSegmentEntity(id = 2L, sessionId = 1L, startedAt = openStartedAt, endedAt = null),
            ),
        )

        val afterShortResume = sessionWithOpenSegment(resumeAt)
        assertFalse(WearEngine.computeActiveProgress(afterShortResume, listOf(afterShortResume), 15, now, utc).isOvertime24h)

        val afterLongResume = sessionWithOpenSegment(Instant.parse("2026-11-27T07:30:00Z")) // 24h30 continuous
        assertTrue(WearEngine.computeActiveProgress(afterLongResume, listOf(afterLongResume), 15, now, utc).isOvertime24h)
    }

    @Test
    fun `daily summaries keep overnight session whole on its start date`() {
        val start = Instant.parse("2026-11-27T21:00:00Z")
        val end = Instant.parse("2026-11-28T13:00:00Z") // 16h single session starting on 27th

        val session = SessionWithSegments(
            session = WearSessionEntity(id = 1L, state = SessionState.COMPLETED, startedAt = start, endedAt = end),
            segments = listOf(WearSegmentEntity(id = 1L, sessionId = 1L, startedAt = start, endedAt = end)),
        )

        val days = WearEngine.computeDailySummaries(listOf(session), goalHours = 15, now = end, zone = utc)

        assertEquals(1, days.size)
        assertEquals(LocalDate.of(2026, 11, 27), days[0].date)
        assertEquals(16 * 3_600_000L, days[0].totalMillis)
        assertTrue(days[0].goalReached)
        assertEquals(1, days[0].sessions.single().segments.size)
        assertEquals(start, days[0].sessions.single().segments.single().startedAt)
        assertEquals(end, days[0].sessions.single().segments.single().endedAt)
    }

    @Test
    fun `streak counts consecutive days ending today or yesterday`() {
        val today = LocalDate.of(2026, 11, 28)
        val summaries = listOf(
            DaySummary(today, 4 * 3_600_000L, goalReached = false),
            DaySummary(today.minusDays(1), 15 * 3_600_000L, goalReached = true),
            DaySummary(today.minusDays(2), 16 * 3_600_000L, goalReached = true),
            DaySummary(today.minusDays(3), 10 * 3_600_000L, goalReached = false),
            DaySummary(today.minusDays(4), 15 * 3_600_000L, goalReached = true),
        )

        assertEquals(2, WearEngine.computeStreak(summaries, today))
    }

    @Test
    fun `last7Days returns 7 chronological bars with today marked`() {
        val today = LocalDate.of(2026, 11, 28)
        val summaries = listOf(DaySummary(today, 7_500_000L * 2, goalReached = false))

        val bars = WearEngine.computeLast7Days(summaries, goalHours = 15, today = today)

        assertEquals(7, bars.size)
        assertEquals(today.minusDays(6), bars.first().date)
        assertEquals(today, bars.last().date)
        assertTrue(bars.last().isToday)
        assertFalse(bars.first().isToday)
    }

    @Test
    fun `overlap detection catches intersecting ranges and allows adjacent ranges`() {
        val existing = SessionWithSegments(
            session = WearSessionEntity(
                id = 1L,
                state = SessionState.COMPLETED,
                startedAt = Instant.parse("2026-11-28T08:00:00Z"),
                endedAt = Instant.parse("2026-11-28T12:00:00Z"),
            ),
            segments = listOf(
                WearSegmentEntity(
                    id = 1L,
                    sessionId = 1L,
                    startedAt = Instant.parse("2026-11-28T08:00:00Z"),
                    endedAt = Instant.parse("2026-11-28T12:00:00Z"),
                ),
            ),
        )
        val now = Instant.parse("2026-11-28T20:00:00Z")

        assertTrue(
            WearEngine.hasOverlap(
                Instant.parse("2026-11-28T11:00:00Z"),
                Instant.parse("2026-11-28T14:00:00Z"),
                listOf(existing),
                now,
            ),
        )
        assertFalse(
            WearEngine.hasOverlap(
                Instant.parse("2026-11-28T12:00:00Z"),
                Instant.parse("2026-11-28T15:00:00Z"),
                listOf(existing),
                now,
            ),
        )
    }

    @Test
    fun `next sperm test defaults to 90 days after latest and respects manual override`() {
        val t1 = SpermTest(1L, Instant.parse("2026-06-01T12:00:00Z"), 2.0, 20)
        val t2 = SpermTest(2L, Instant.parse("2026-09-01T12:00:00Z"), 0.4, 8)
        val autoNext = WearEngine.computeNextTestDate(listOf(t1, t2), override = null)

        assertNotNull(autoNext)
        assertEquals(LocalDate.of(2026, 11, 30), autoNext!!.atZone(utc).toLocalDate())

        val override = Instant.parse("2026-12-15T12:00:00Z")
        assertEquals(override, WearEngine.computeNextTestDate(listOf(t1, t2), override = override))
    }

    @Test
    fun `classifyConcentration maps thresholds accurately`() {
        assertEquals(null, WearEngine.classifyConcentration(null))
        assertEquals(SpermConcentrationLevel.CONTRACEPTIVE, WearEngine.classifyConcentration(0.0))
        assertEquals(SpermConcentrationLevel.CONTRACEPTIVE, WearEngine.classifyConcentration(0.99))
        assertEquals(SpermConcentrationLevel.INTERMEDIATE, WearEngine.classifyConcentration(1.0))
        assertEquals(SpermConcentrationLevel.INTERMEDIATE, WearEngine.classifyConcentration(15.0))
        assertEquals(SpermConcentrationLevel.NORMAL, WearEngine.classifyConcentration(15.1))
        assertEquals(SpermConcentrationLevel.NORMAL, WearEngine.classifyConcentration(113.7))
    }

    @Test
    fun `europe paris spring forward 23h day counts 8 physical hours across overnight session`() {
        val paris = ZoneId.of("Europe/Paris")
        val start = Instant.parse("2026-03-28T21:00:00Z") // 2026-03-28 22:00 CET (+01:00)
        val morning = Instant.parse("2026-03-29T05:00:00Z") // 2026-03-29 07:00 CEST (+02:00)

        val active = SessionWithSegments(
            session = WearSessionEntity(id = 1L, state = SessionState.ACTIVE, startedAt = start),
            segments = listOf(WearSegmentEntity(id = 1L, sessionId = 1L, startedAt = start, endedAt = null)),
        )

        val progress = WearEngine.computeActiveProgress(active, listOf(active), goalHours = 15, now = morning, zone = paris)
        assertEquals(8 * WearEngine.MILLIS_PER_HOUR, progress.wornMillis)
        assertEquals(Instant.parse("2026-03-29T12:00:00Z"), progress.estimatedGoalEnd) // 14:00 CEST

        val summaries = WearEngine.computeDailySummaries(listOf(active), goalHours = 15, now = morning, zone = paris)
        assertEquals(1, summaries.size)
        assertEquals(LocalDate.of(2026, 3, 28), summaries.single().date)
        assertEquals(8 * WearEngine.MILLIS_PER_HOUR, summaries.single().totalMillis)
    }

    @Test
    fun `europe paris fall back 25h day counts 10 physical hours across overnight session`() {
        val paris = ZoneId.of("Europe/Paris")
        val start = Instant.parse("2026-10-24T20:00:00Z") // 2026-10-24 22:00 CEST (+02:00)
        val morning = Instant.parse("2026-10-25T06:00:00Z") // 2026-10-25 07:00 CET (+01:00)

        val active = SessionWithSegments(
            session = WearSessionEntity(id = 1L, state = SessionState.ACTIVE, startedAt = start),
            segments = listOf(WearSegmentEntity(id = 1L, sessionId = 1L, startedAt = start, endedAt = null)),
        )

        val progress = WearEngine.computeActiveProgress(active, listOf(active), goalHours = 15, now = morning, zone = paris)
        assertEquals(10 * WearEngine.MILLIS_PER_HOUR, progress.wornMillis)
        assertEquals(Instant.parse("2026-10-25T11:00:00Z"), progress.estimatedGoalEnd) // 12:00 CET

        val summaries = WearEngine.computeDailySummaries(listOf(active), goalHours = 15, now = morning, zone = paris)
        assertEquals(1, summaries.size)
        assertEquals(LocalDate.of(2026, 10, 24), summaries.single().date)
        assertEquals(10 * WearEngine.MILLIS_PER_HOUR, summaries.single().totalMillis)
    }

    @Test
    fun `timezone change mid-session preserves physical duration and keeps active progress consistent with summaries`() {
        val paris = ZoneId.of("Europe/Paris")
        val tokyo = ZoneId.of("Asia/Tokyo")
        val newYork = ZoneId.of("America/New_York")
        val start = Instant.parse("2026-06-10T21:30:00Z") // 23:30 Paris (10th), 06:30 Tokyo (11th), 17:30 NY (10th)
        val now = Instant.parse("2026-06-11T01:30:00Z") // +4h physical wear

        val active = SessionWithSegments(
            session = WearSessionEntity(id = 1L, state = SessionState.ACTIVE, startedAt = start),
            segments = listOf(WearSegmentEntity(id = 1L, sessionId = 1L, startedAt = start, endedAt = null)),
        )

        val parisProgress = WearEngine.computeActiveProgress(active, listOf(active), goalHours = 15, now = now, zone = paris)
        val tokyoProgress = WearEngine.computeActiveProgress(active, listOf(active), goalHours = 15, now = now, zone = tokyo)
        val nyProgress = WearEngine.computeActiveProgress(active, listOf(active), goalHours = 15, now = now, zone = newYork)

        assertEquals(4 * WearEngine.MILLIS_PER_HOUR, parisProgress.wornMillis)
        assertEquals(parisProgress.wornMillis, tokyoProgress.wornMillis)
        assertEquals(parisProgress.wornMillis, nyProgress.wornMillis)
        assertEquals(parisProgress.estimatedGoalEnd, tokyoProgress.estimatedGoalEnd)
        assertEquals(parisProgress.estimatedGoalEnd, nyProgress.estimatedGoalEnd)

        assertEquals(LocalDate.of(2026, 6, 10), WearEngine.computeDailySummaries(listOf(active), 15, now, paris).single().date)
        assertEquals(LocalDate.of(2026, 6, 11), WearEngine.computeDailySummaries(listOf(active), 15, now, tokyo).single().date)
        assertEquals(LocalDate.of(2026, 6, 10), WearEngine.computeDailySummaries(listOf(active), 15, now, newYork).single().date)
    }

    @Test
    fun `clock moving backwards during active session never yields negative durations or inverted overlaps`() {
        val seg1Start = Instant.parse("2026-11-28T08:00:00Z")
        val seg1End = Instant.parse("2026-11-28T10:00:00Z")
        val seg2Start = Instant.parse("2026-11-28T10:30:00Z")
        val rolledBackNow = Instant.parse("2026-11-28T09:00:00Z")

        val singleSegment = SessionWithSegments(
            session = WearSessionEntity(id = 1L, state = SessionState.ACTIVE, startedAt = seg2Start),
            segments = listOf(WearSegmentEntity(id = 1L, sessionId = 1L, startedAt = seg2Start, endedAt = null)),
        )
        val singleProgress = WearEngine.computeActiveProgress(singleSegment, listOf(singleSegment), 15, rolledBackNow, utc)
        assertEquals(0L, singleProgress.wornMillis)
        assertEquals(0f, singleProgress.progress, 0.0001f)
        assertFalse(singleProgress.isOvertime24h)
        assertEquals(0L, WearEngine.computeDailySummaries(listOf(singleSegment), 15, rolledBackNow, utc).single().totalMillis)

        val multiSegment = SessionWithSegments(
            session = WearSessionEntity(id = 2L, state = SessionState.ACTIVE, startedAt = seg1Start),
            segments = listOf(
                WearSegmentEntity(id = 1L, sessionId = 2L, startedAt = seg1Start, endedAt = seg1End),
                WearSegmentEntity(id = 2L, sessionId = 2L, startedAt = seg2Start, endedAt = null),
            ),
        )
        val multiProgress = WearEngine.computeActiveProgress(multiSegment, listOf(multiSegment), 15, rolledBackNow, utc)
        assertEquals(2 * WearEngine.MILLIS_PER_HOUR, multiProgress.wornMillis)
        assertFalse(multiProgress.isOvertime24h)
        assertFalse(
            WearEngine.hasOverlap(
                start = Instant.parse("2026-11-28T11:00:00Z"),
                end = Instant.parse("2026-11-28T12:00:00Z"),
                existingSessions = listOf(singleSegment),
                now = rolledBackNow,
            ),
        )
    }

    @Test
    fun `uninterrupted session longer than 48h counts only on its start date in computeStreak`() {
        val day0Start = Instant.parse("2026-11-25T08:00:00Z")
        val day0End = Instant.parse("2026-11-25T23:00:00Z") // 15h on Nov 25
        val longStart = Instant.parse("2026-11-26T08:00:00Z")
        val longEnd = Instant.parse("2026-11-28T10:00:00Z") // 50h continuous starting Nov 26

        val sessions = listOf(
            SessionWithSegments(
                session = WearSessionEntity(id = 1L, state = SessionState.COMPLETED, startedAt = day0Start, endedAt = day0End),
                segments = listOf(WearSegmentEntity(id = 1L, sessionId = 1L, startedAt = day0Start, endedAt = day0End)),
            ),
            SessionWithSegments(
                session = WearSessionEntity(id = 2L, state = SessionState.COMPLETED, startedAt = longStart, endedAt = longEnd),
                segments = listOf(WearSegmentEntity(id = 2L, sessionId = 2L, startedAt = longStart, endedAt = longEnd)),
            ),
        )

        val summaries = WearEngine.computeDailySummaries(sessions, goalHours = 15, now = longEnd, zone = utc)
        assertEquals(listOf(LocalDate.of(2026, 11, 26), LocalDate.of(2026, 11, 25)), summaries.map { it.date })
        assertEquals(50 * WearEngine.MILLIS_PER_HOUR, summaries.first().totalMillis)
        assertTrue(summaries.first().goalReached)

        // On Nov 27, Nov 26 + Nov 25 form a 2-day streak; on Nov 28, neither Nov 28 nor Nov 27 has a start-date summary
        assertEquals(2, WearEngine.computeStreak(summaries, today = LocalDate.of(2026, 11, 27)))
        assertEquals(0, WearEngine.computeStreak(summaries, today = LocalDate.of(2026, 11, 28)))
    }

    @Test
    fun `planWearTimeRemoval splits a completed segment in the middle`() {
        val start = Instant.parse("2026-11-28T08:00:00Z")
        val end = Instant.parse("2026-11-28T18:00:00Z")
        val session = SessionWithSegments(
            session = WearSessionEntity(id = 1L, state = SessionState.COMPLETED, startedAt = start, endedAt = end),
            segments = listOf(WearSegmentEntity(id = 10L, sessionId = 1L, startedAt = start, endedAt = end)),
        )

        val plan = WearEngine.planWearTimeRemoval(
            sessions = listOf(session),
            removeStart = Instant.parse("2026-11-28T14:00:00Z"),
            removeEnd = Instant.parse("2026-11-28T15:00:00Z"),
            now = Instant.parse("2026-11-28T20:00:00Z"),
        )

        assertTrue(plan.hasChanges)
        assertTrue(plan.sessionIdsToDelete.isEmpty())
        assertFalse(plan.activeSessionDeleted)
        val mutation = plan.sessionsToUpdate.single()
        assertEquals(SessionState.COMPLETED, mutation.updatedSession.state)
        assertEquals(start, mutation.updatedSession.startedAt)
        assertEquals(end, mutation.updatedSession.endedAt)
        assertEquals(2, mutation.replacementSegments.size)
        assertEquals(start to Instant.parse("2026-11-28T14:00:00Z"), mutation.replacementSegments[0].startedAt to mutation.replacementSegments[0].endedAt)
        assertEquals(Instant.parse("2026-11-28T15:00:00Z") to end, mutation.replacementSegments[1].startedAt to mutation.replacementSegments[1].endedAt)
    }

    @Test
    fun `planWearTimeRemoval trims start and end and updates session bounds`() {
        val start = Instant.parse("2026-11-28T08:00:00Z")
        val end = Instant.parse("2026-11-28T18:00:00Z")
        val session = SessionWithSegments(
            session = WearSessionEntity(id = 1L, state = SessionState.COMPLETED, startedAt = start, endedAt = end),
            segments = listOf(WearSegmentEntity(id = 10L, sessionId = 1L, startedAt = start, endedAt = end)),
        )

        val trimStart = WearEngine.planWearTimeRemoval(
            sessions = listOf(session),
            removeStart = Instant.parse("2026-11-28T07:00:00Z"),
            removeEnd = Instant.parse("2026-11-28T10:00:00Z"),
            now = Instant.parse("2026-11-28T20:00:00Z"),
        )
        val startMutation = trimStart.sessionsToUpdate.single()
        assertEquals(Instant.parse("2026-11-28T10:00:00Z"), startMutation.updatedSession.startedAt)
        assertEquals(end, startMutation.updatedSession.endedAt)
        assertEquals(1, startMutation.replacementSegments.size)

        val trimEnd = WearEngine.planWearTimeRemoval(
            sessions = listOf(session),
            removeStart = Instant.parse("2026-11-28T16:00:00Z"),
            removeEnd = Instant.parse("2026-11-28T19:00:00Z"),
            now = Instant.parse("2026-11-28T20:00:00Z"),
        )
        val endMutation = trimEnd.sessionsToUpdate.single()
        assertEquals(start, endMutation.updatedSession.startedAt)
        assertEquals(Instant.parse("2026-11-28T16:00:00Z"), endMutation.updatedSession.endedAt)
        assertEquals(1, endMutation.replacementSegments.size)
    }

    @Test
    fun `planWearTimeRemoval splits active open segment and transitions to PAUSED when trimmed to now`() {
        val start = Instant.parse("2026-11-28T08:00:00Z")
        val now = Instant.parse("2026-11-28T16:00:00Z")
        val activeSession = SessionWithSegments(
            session = WearSessionEntity(id = 2L, state = SessionState.ACTIVE, startedAt = start),
            segments = listOf(WearSegmentEntity(id = 20L, sessionId = 2L, startedAt = start, endedAt = null)),
        )

        val midSplit = WearEngine.planWearTimeRemoval(
            sessions = listOf(activeSession),
            removeStart = Instant.parse("2026-11-28T12:00:00Z"),
            removeEnd = Instant.parse("2026-11-28T13:00:00Z"),
            now = now,
        )
        val splitMutation = midSplit.sessionsToUpdate.single()
        assertEquals(SessionState.ACTIVE, splitMutation.updatedSession.state)
        assertEquals(null, splitMutation.updatedSession.endedAt)
        assertEquals(2, splitMutation.replacementSegments.size)
        assertEquals(Instant.parse("2026-11-28T12:00:00Z"), splitMutation.replacementSegments[0].endedAt)
        assertEquals(Instant.parse("2026-11-28T13:00:00Z"), splitMutation.replacementSegments[1].startedAt)
        assertEquals(null, splitMutation.replacementSegments[1].endedAt)

        val cutToNow = WearEngine.planWearTimeRemoval(
            sessions = listOf(activeSession),
            removeStart = Instant.parse("2026-11-28T14:00:00Z"),
            removeEnd = now,
            now = now,
        )
        val pausedMutation = cutToNow.sessionsToUpdate.single()
        assertEquals(SessionState.PAUSED, pausedMutation.updatedSession.state)
        assertEquals(null, pausedMutation.updatedSession.endedAt)
        assertEquals(1, pausedMutation.replacementSegments.size)
        assertEquals(Instant.parse("2026-11-28T14:00:00Z"), pausedMutation.replacementSegments.single().endedAt)
    }

    @Test
    fun `planWearTimeRemoval deletes fully covered active session and ignores disjoint ranges`() {
        val start = Instant.parse("2026-11-28T10:00:00Z")
        val now = Instant.parse("2026-11-28T12:00:00Z")
        val activeSession = SessionWithSegments(
            session = WearSessionEntity(id = 3L, state = SessionState.ACTIVE, startedAt = start),
            segments = listOf(WearSegmentEntity(id = 30L, sessionId = 3L, startedAt = start, endedAt = null)),
        )

        val disjoint = WearEngine.planWearTimeRemoval(
            sessions = listOf(activeSession),
            removeStart = Instant.parse("2026-11-28T08:00:00Z"),
            removeEnd = Instant.parse("2026-11-28T09:00:00Z"),
            now = now,
        )
        assertFalse(disjoint.hasChanges)

        val fullRemoval = WearEngine.planWearTimeRemoval(
            sessions = listOf(activeSession),
            removeStart = Instant.parse("2026-11-28T09:00:00Z"),
            removeEnd = now,
            now = now,
        )
        assertTrue(fullRemoval.hasChanges)
        assertEquals(listOf(3L), fullRemoval.sessionIdsToDelete)
        assertTrue(fullRemoval.sessionsToUpdate.isEmpty())
        assertTrue(fullRemoval.activeSessionDeleted)
    }
}
