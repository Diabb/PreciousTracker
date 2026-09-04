package com.example.precioustracker.domain

import com.example.precioustracker.data.SessionWithSegments
import com.example.precioustracker.data.TrackingSegment
import com.example.precioustracker.data.TrackingSession
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class TrackingCalculatorTest {

    private val calculator = TrackingCalculator()

    @Test
    fun `calculateDurationInWindow handles segment crossing midnight`() {
        val windowStart = Instant.parse("2026-08-26T00:00:00Z")
        val windowEnd = Instant.parse("2026-08-27T00:00:00Z")
        val sessionStart = Instant.parse("2026-08-25T20:00:00Z")
        
        val segmentBefore = TrackingSegment(
            sessionId = 1,
            startedAt = Instant.parse("2026-08-25T22:00:00Z"),
            endedAt = Instant.parse("2026-08-26T02:00:00Z")
        )
        
        val segmentAfter = TrackingSegment(
            sessionId = 1,
            startedAt = Instant.parse("2026-08-26T23:00:00Z"),
            endedAt = Instant.parse("2026-08-27T01:00:00Z")
        )
        
        val sessions = listOf(
            SessionWithSegments(
                session = TrackingSession(id = 1, startedAt = sessionStart),
                segments = listOf(segmentBefore, segmentAfter)
            )
        )
        
        val duration = calculator.calculateDurationInWindow(sessions, windowStart, windowEnd, Instant.parse("2026-08-27T00:00:00Z"))
        
        // 2h from first segment (00:00 to 02:00) + 1h from second segment (23:00 to 00:00)
        val expected = (3 * 60 * 60 * 1000).toLong()
        assertEquals(expected, duration)
    }

    @Test
    fun `calculateDurationInWindow handles DST transition (Europe Paris)`() {
        // Paris DST starts 2026-03-29 02:00 -> 03:00
        val zoneId = java.time.ZoneId.of("Europe/Paris")
        val windowStart = java.time.ZonedDateTime.of(2026, 3, 29, 0, 0, 0, 0, zoneId).toInstant()
        val windowEnd = java.time.ZonedDateTime.of(2026, 3, 30, 0, 0, 0, 0, zoneId).toInstant()
        
        // Segment from 01:00 to 04:00. In wall time it's 3h, but due to DST (+1h) it's only 2h real time.
        val segment = TrackingSegment(
            sessionId = 1,
            startedAt = java.time.ZonedDateTime.of(2026, 3, 29, 1, 0, 0, 0, zoneId).toInstant(),
            endedAt = java.time.ZonedDateTime.of(2026, 3, 29, 4, 0, 0, 0, zoneId).toInstant()
        )
        
        val sessions = listOf(SessionWithSegments(TrackingSession(id=1, startedAt=windowStart), listOf(segment)))
        val duration = calculator.calculateDurationInWindow(sessions, windowStart, windowEnd, Instant.parse("2026-08-27T00:00:00Z"))
        
        assertEquals(2 * 60 * 60 * 1000L, duration)
    }

    @Test
    fun `calculateDailySummaries handles precise goal reached`() {
        val zoneId = java.time.ZoneId.of("UTC")
        val goalHours = 5
        val gc = GoalCalculator(goalHours)
        val targetMillis = goalHours * 60 * 60 * 1000L
        val now = Instant.parse("2026-08-26T10:00:00Z")
        
        val segment = TrackingSegment(
            sessionId = 1,
            startedAt = Instant.parse("2026-08-26T00:00:00Z"),
            endedAt = Instant.parse("2026-08-26T05:00:00Z")
        )
        val sessions = listOf(SessionWithSegments(TrackingSession(id=1, startedAt=segment.startedAt), listOf(segment)))
        val summaries = calculator.calculateDailySummaries(
            sessions = sessions, 
            goalCalculator = gc, 
            zoneId = zoneId, 
            now = now,
            requestedStartDate = java.time.LocalDate.parse("2026-08-25")
        )
        
        val today = summaries.first()
        assertEquals(targetMillis, today.totalMillis)
        assertEquals(1.0f, today.progress, 0.001f)
        assertEquals(true, today.isGoalReached)
    }

    @Test
    fun `calculateDailySummaries handles exceeded goal`() {
        val zoneId = java.time.ZoneId.of("UTC")
        val gc = GoalCalculator(5)
        val now = Instant.parse("2026-08-26T10:00:00Z")
        
        val segment = TrackingSegment(
            sessionId = 1,
            startedAt = Instant.parse("2026-08-26T00:00:00Z"),
            endedAt = Instant.parse("2026-08-26T08:00:00Z")
        )
        val sessions = listOf(SessionWithSegments(TrackingSession(id=1, startedAt=segment.startedAt), listOf(segment)))
        val summaries = calculator.calculateDailySummaries(
            sessions = sessions, 
            goalCalculator = gc, 
            zoneId = zoneId, 
            now = now,
            requestedStartDate = java.time.LocalDate.parse("2026-08-25")
        )
        
        val today = summaries.first()
        // 100% must stay 100% visually for the progress ring
        assertEquals(1.0f, today.progress, 0.001f)
        assertEquals(true, today.isGoalReached)
    }

    @Test
    fun `calculateDailySummaries handles 24h session`() {
        val zoneId = java.time.ZoneId.of("UTC")
        val gc = GoalCalculator(15)
        val segmentStart = Instant.parse("2026-08-26T00:00:00Z")
        val segmentEnd = Instant.parse("2026-08-27T00:00:00Z")
        
        val segment = TrackingSegment(
            sessionId = 1,
            startedAt = segmentStart,
            endedAt = segmentEnd
        )
        val sessions = listOf(SessionWithSegments(TrackingSession(id=1, startedAt=segmentStart), listOf(segment)))
        val summaries = calculator.calculateDailySummaries(
            sessions = sessions, 
            goalCalculator = gc, 
            zoneId = zoneId, 
            now = segmentEnd,
            requestedStartDate = java.time.LocalDate.parse("2026-08-26")
        )
        
        val day = summaries.find { it.date == java.time.LocalDate.parse("2026-08-26") }
        assertEquals(24 * 60 * 60 * 1000L, day?.totalMillis)
    }

    @Test
    fun `calculateDurationInWindow with active segment uses now`() {
        val windowStart = Instant.parse("2026-08-26T00:00:00Z")
        val windowEnd = Instant.parse("2026-08-27T00:00:00Z")
        val now = Instant.parse("2026-08-26T10:00:00Z")
        val segmentStart = Instant.parse("2026-08-26T08:00:00Z")
        
        val activeSegment = TrackingSegment(
            sessionId = 1,
            startedAt = segmentStart,
            endedAt = null
        )
        
        val sessions = listOf(
            SessionWithSegments(
                session = TrackingSession(id = 1, startedAt = segmentStart),
                segments = listOf(activeSegment)
            )
        )
        
        val duration = calculator.calculateDurationInWindow(sessions, windowStart, windowEnd, now)
        
        assertEquals(2 * 60 * 60 * 1000L, duration)
    }

    @Test
    fun `calculateDailySummaries splits one session into multiple days`() {
        val zoneId = java.time.ZoneId.of("UTC")
        val gc = GoalCalculator(10)
        
        // Session starting at 22:00 Day 1 and ending at 02:00 Day 2 (4h total)
        val session = TrackingSession(id = 1, startedAt = Instant.parse("2026-08-25T22:00:00Z"))
        val segment = TrackingSegment(
            sessionId = 1,
            startedAt = Instant.parse("2026-08-25T22:00:00Z"),
            endedAt = Instant.parse("2026-08-26T02:00:00Z")
        )
        
        val sessions = listOf(SessionWithSegments(session, listOf(segment)))
        val now = Instant.parse("2026-08-26T10:00:00Z")
        
        val summaries = calculator.calculateDailySummaries(
            sessions = sessions, 
            goalCalculator = gc, 
            zoneId = zoneId, 
            now = now,
            requestedStartDate = java.time.LocalDate.parse("2026-08-25")
        )
        
        assertEquals(2, summaries.size)
        
        // Day 2 (today)
        val today = summaries.find { it.date == java.time.LocalDate.parse("2026-08-26") }
        assertEquals(2 * 60 * 60 * 1000L, today?.totalMillis)
        assertEquals(1, today?.sessions?.size)
        assertEquals(2 * 60 * 60 * 1000L, today?.sessions?.first()?.totalMillis)
        
        // Day 1 (yesterday)
        val yesterday = summaries.find { it.date == java.time.LocalDate.parse("2026-08-25") }
        assertEquals(2 * 60 * 60 * 1000L, yesterday?.totalMillis)
        assertEquals(1, yesterday?.sessions?.size)
        assertEquals(2 * 60 * 60 * 1000L, yesterday?.sessions?.first()?.totalMillis)
    }

    @Test
    fun `test mandatory scenarios 12h to 03h goal 15h`() {
        val goalHours = 15
        val gc = GoalCalculator(goalHours)
        
        // Session: 12:00 Day 1 -> 03:00 Day 2 (15h total)
        val sessionStart = Instant.parse("2026-08-25T12:00:00Z")
        val sessionEnd = Instant.parse("2026-08-26T03:00:00Z")
        val segment = TrackingSegment(
            sessionId = 1,
            startedAt = sessionStart,
            endedAt = sessionEnd
        )
        val sessions = listOf(SessionWithSegments(TrackingSession(id = 1, startedAt = sessionStart), listOf(segment)))

        // Test B: At midnight (23:59 Day 1 / 00:00 Day 2) -> 12h = 80%
        val atMidnight = Instant.parse("2026-08-26T00:00:00Z")
        val durMidnight = calculator.calculateDurationInWindow(sessions, Instant.parse("2026-08-25T00:00:00Z"), atMidnight, atMidnight)
        assertEquals(12 * 60 * 60 * 1000L, durMidnight)
        assertEquals(0.8f, gc.calculateProgress(durMidnight), 0.001f)

        // Test C: At 01:00 Day 2 -> 13h = 86.67%
        val at01 = Instant.parse("2026-08-26T01:00:00Z")
        val dur01 = calculator.calculateDurationInWindow(sessions, Instant.parse("2026-08-25T00:00:00Z"), at01, at01)
        assertEquals(13 * 60 * 60 * 1000L, dur01)
        assertEquals(13f / 15f, gc.calculateProgress(dur01), 0.001f)

        // Test E / Test 4: At 03:00 Day 2 -> 15h = 100% goal reached
        val at03 = Instant.parse("2026-08-26T03:00:00Z")
        val dur03 = calculator.calculateDurationInWindow(sessions, Instant.parse("2026-08-25T00:00:00Z"), at03, at03)
        assertEquals(15 * 60 * 60 * 1000L, dur03)
        assertEquals(1.0f, gc.calculateProgress(dur03), 0.001f)
        assertEquals(true, gc.isGoalReached(dur03))

        // Test F: Exceeding goal at 04:00 Day 2 -> 16h = capped at 100%
        val dur04 = (16 * 60 * 60 * 1000L)
        assertEquals(1.0f, gc.calculateProgress(dur04), 0.001f)
        assertEquals(true, gc.isGoalReached(dur04))
    }

    @Test
    fun `test pause crossing midnight does not count paused time`() {
        val sessionStart = Instant.parse("2026-08-25T22:00:00Z")
        // Segment 1: 22:00 -> 23:30 (1h30)
        val seg1 = TrackingSegment(sessionId = 1, startedAt = Instant.parse("2026-08-25T22:00:00Z"), endedAt = Instant.parse("2026-08-25T23:30:00Z"))
        // Pause: 23:30 -> 00:30 (Not in segments)
        // Segment 2: 00:30 -> 02:00 (1h30)
        val seg2 = TrackingSegment(sessionId = 1, startedAt = Instant.parse("2026-08-26T00:30:00Z"), endedAt = Instant.parse("2026-08-26T02:00:00Z"))

        val sessions = listOf(SessionWithSegments(TrackingSession(id = 1, startedAt = sessionStart), listOf(seg1, seg2)))
        val windowStart = Instant.parse("2026-08-25T00:00:00Z")
        val windowEnd = Instant.parse("2026-08-27T00:00:00Z")
        val now = Instant.parse("2026-08-26T10:00:00Z")

        val totalDuration = calculator.calculateDurationInWindow(sessions, windowStart, windowEnd, now)
        // 1h30 + 1h30 = 3h effective (the 1h pause is excluded)
        assertEquals(3 * 60 * 60 * 1000L, totalDuration)
    }
}
