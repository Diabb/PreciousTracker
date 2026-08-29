package com.example.trackerano.domain

import com.example.trackerano.data.SessionWithSegments
import com.example.trackerano.data.TrackingSegment
import com.example.trackerano.data.TrackingSession
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class TrackingCalculatorTest {

    private val calculator = TrackingCalculator()

    @Test
    fun `calculateDurationInWindow handles segment crossing midnight`() {
        val windowStart = Instant.parse("2026-08-26T00:00:00Z")
        val windowEnd = Instant.parse("2026-08-27T00:00:00Z")
        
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
                session = TrackingSession(id = 1, startedAt = Instant.MIN),
                segments = listOf(segmentBefore, segmentAfter)
            )
        )
        
        val duration = calculator.calculateDurationInWindow(sessions, windowStart, windowEnd)
        
        val expected = (3 * 60 * 60 * 1000).toLong()
        assertEquals(expected, duration)
    }

    @Test
    fun `calculateDurationInWindow with active segment uses now`() {
        val windowStart = Instant.parse("2026-08-26T00:00:00Z")
        val windowEnd = Instant.parse("2026-08-27T00:00:00Z")
        val now = Instant.parse("2026-08-26T10:00:00Z")
        
        val activeSegment = TrackingSegment(
            sessionId = 1,
            startedAt = Instant.parse("2026-08-26T08:00:00Z"),
            endedAt = null
        )
        
        val sessions = listOf(
            SessionWithSegments(
                session = TrackingSession(id = 1, startedAt = Instant.MIN),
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
        
        val summaries = calculator.calculateDailySummaries(sessions, gc, zoneId, now)
        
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
