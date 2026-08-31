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
}
