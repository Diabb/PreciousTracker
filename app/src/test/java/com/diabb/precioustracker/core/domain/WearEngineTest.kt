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
}
