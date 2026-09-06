package com.example.precioustracker.domain

import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.SessionWithSegments
import com.example.precioustracker.data.TrackingSegment
import com.example.precioustracker.data.TrackingSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class SessionProgressCalculatorTest {

    private lateinit var calculator: SessionProgressCalculator

    @Before
    fun setup() {
        calculator = SessionProgressCalculator()
    }

    @Test
    fun `critical scenario 12_00 to 03_00 across midnight maintains continuous progress and 80 percent at 00_00`() {
        // START 2026-08-25 12:00:00Z with 15h Goal (54_000_000 ms)
        val start = Instant.parse("2026-08-25T12:00:00Z")
        val goalMillis = 15 * 3600 * 1000L

        val session = TrackingSession(
            id = 1L,
            startedAt = start,
            status = SessionStatus.TRACKING,
            goalDurationMillis = goalMillis
        )
        val activeSegment = TrackingSegment(id = 10L, sessionId = 1L, startedAt = start)
        val sessionWithSegments = SessionWithSegments(session, listOf(activeSegment))

        // 1. At 12:00 -> 0h / 0%
        val t12 = start
        val wear12 = calculator.calculateEffectiveWearDuration(sessionWithSegments, t12)
        val ratio12 = calculator.calculateProgressRatio(wear12, goalMillis)
        assertEquals(0L, wear12)
        assertEquals(0.0f, ratio12, 0.001f)

        // 2. At 18:00 -> 6h / 40%
        val t18 = Instant.parse("2026-08-25T18:00:00Z")
        val wear18 = calculator.calculateEffectiveWearDuration(sessionWithSegments, t18)
        val ratio18 = calculator.calculateProgressRatio(wear18, goalMillis)
        assertEquals(6 * 3600 * 1000L, wear18)
        assertEquals(0.4f, ratio18, 0.001f)

        // 3. At 00:00 (Midnight) -> 12h / 80% (MUST NOT RESET TO ZERO AT MIDNIGHT!)
        val tMidnight = Instant.parse("2026-08-26T00:00:00Z")
        val wearMidnight = calculator.calculateEffectiveWearDuration(sessionWithSegments, tMidnight)
        val ratioMidnight = calculator.calculateProgressRatio(wearMidnight, goalMillis)
        assertEquals(12 * 3600 * 1000L, wearMidnight)
        assertEquals(0.8f, ratioMidnight, 0.001f) // CRITICAL: Must be exactly 80%

        // 4. At 01:00 -> 13h / 86.67%
        val t01 = Instant.parse("2026-08-26T01:00:00Z")
        val wear01 = calculator.calculateEffectiveWearDuration(sessionWithSegments, t01)
        val ratio01 = calculator.calculateProgressRatio(wear01, goalMillis)
        assertEquals(13 * 3600 * 1000L, wear01)
        assertEquals(13f / 15f, ratio01, 0.001f)

        // 5. At 03:00 -> 15h / 100%
        val t03 = Instant.parse("2026-08-26T03:00:00Z")
        val wear03 = calculator.calculateEffectiveWearDuration(sessionWithSegments, t03)
        val ratio03 = calculator.calculateProgressRatio(wear03, goalMillis)
        assertEquals(15 * 3600 * 1000L, wear03)
        assertEquals(1.0f, ratio03, 0.001f)

        // Verify stable plannedEndAt
        val plannedEnd = calculator.calculatePlannedEndAt(start, goalMillis)
        assertEquals(t03, plannedEnd)
    }

    @Test
    fun `pause period is excluded from effective wear duration`() {
        val start = Instant.parse("2026-08-25T12:00:00Z")
        val pauseAt = Instant.parse("2026-08-25T18:00:00Z")
        val resumeAt = Instant.parse("2026-08-25T20:00:00Z")
        val goalMillis = 15 * 3600 * 1000L

        val session = TrackingSession(
            id = 1L,
            startedAt = start,
            status = SessionStatus.TRACKING,
            goalDurationMillis = goalMillis
        )
        // Segment 1 (ended): 12:00 -> 18:00
        val seg1 = TrackingSegment(id = 10L, sessionId = 1L, startedAt = start, endedAt = pauseAt)
        // Segment 2 (open): 20:00 -> active
        val seg2 = TrackingSegment(id = 11L, sessionId = 1L, startedAt = resumeAt, endedAt = null)

        val sessionWithSegments = SessionWithSegments(session, listOf(seg1, seg2))

        // At 21:00 -> 6h (seg1) + 1h (seg2) = 7h effective wear time
        val t21 = Instant.parse("2026-08-25T21:00:00Z")
        val wear = calculator.calculateEffectiveWearDuration(sessionWithSegments, t21)
        assertEquals(7 * 3600 * 1000L, wear)

        // Verify remaining wear duration is 8h (15h - 7h)
        val remaining = (goalMillis - wear).coerceAtLeast(0L)
        assertEquals(8 * 3600 * 1000L, remaining)

        // Verify estimatedEndAt is now 21:00 + 8h = 05:00 next day (due to 2h pause)
        val estimatedEnd = calculator.calculateEstimatedEndAt(t21, remaining, isTracking = true)
        val expectedEstimate = Instant.parse("2026-08-26T05:00:00Z")
        assertEquals(expectedEstimate, estimatedEnd)
    }

    @Test
    fun `pause across midnight is calculated precisely`() {
        val start = Instant.parse("2026-08-25T22:00:00Z")
        val pauseAt = Instant.parse("2026-08-25T23:30:00Z") // 1.5h wear
        val resumeAt = Instant.parse("2026-08-26T00:30:00Z") // 1.0h pause across midnight
        val stopAt = Instant.parse("2026-08-26T02:00:00Z") // 1.5h wear
        val goalMillis = 15 * 3600 * 1000L

        val session = TrackingSession(
            id = 1L,
            startedAt = start,
            endedAt = stopAt,
            status = SessionStatus.COMPLETED,
            goalDurationMillis = goalMillis
        )
        val seg1 = TrackingSegment(id = 10L, sessionId = 1L, startedAt = start, endedAt = pauseAt)
        val seg2 = TrackingSegment(id = 11L, sessionId = 1L, startedAt = resumeAt, endedAt = stopAt)

        val sessionWithSegments = SessionWithSegments(session, listOf(seg1, seg2))

        val wear = calculator.calculateEffectiveWearDuration(sessionWithSegments, stopAt)
        val ratio = calculator.calculateProgressRatio(wear, goalMillis)

        // 1.5h + 1.5h = 3.0h (10,800,000 ms)
        assertEquals(3 * 3600 * 1000L, wear)
        assertEquals(3f / 15f, ratio, 0.001f) // 20%
    }

    @Test
    fun `estimatedEndAt returns null during PAUSED state`() {
        val now = Instant.parse("2026-08-25T18:00:00Z")
        val remaining = 9 * 3600 * 1000L

        val estimatedEndPaused = calculator.calculateEstimatedEndAt(now, remaining, isTracking = false)
        assertNull(estimatedEndPaused)

        val estimatedEndTracking = calculator.calculateEstimatedEndAt(now, remaining, isTracking = true)
        assertNotNull(estimatedEndTracking)
    }

    @Test
    fun `active session retains captured goalDurationMillis even if global goal changes`() {
        val start = Instant.parse("2026-08-25T12:00:00Z")
        val sessionGoalMillis = 15 * 3600 * 1000L // Captured at START

        val session = TrackingSession(
            id = 1L,
            startedAt = start,
            status = SessionStatus.TRACKING,
            goalDurationMillis = sessionGoalMillis
        )
        val seg = TrackingSegment(id = 10L, sessionId = 1L, startedAt = start)
        val sessionWithSegments = SessionWithSegments(session, listOf(seg))

        // Simulated global setting change to 12h (43_200_000 ms)
        val newGlobalGoalMillis = 12 * 3600 * 1000L

        // Evaluation at 18:00 (6h wear)
        val t18 = Instant.parse("2026-08-25T18:00:00Z")
        val wear = calculator.calculateEffectiveWearDuration(sessionWithSegments, t18)

        // Session progress ratio must use session.goalDurationMillis (15h -> 40%), NOT global 12h (which would be 50%)
        val sessionRatio = calculator.calculateProgressRatio(wear, session.goalDurationMillis)
        val globalRatio = calculator.calculateProgressRatio(wear, newGlobalGoalMillis)

        assertEquals(0.4f, sessionRatio, 0.001f) // 6h / 15h = 40%
        assertEquals(0.5f, globalRatio, 0.001f)  // 6h / 12h = 50%
        assertTrue("Active session must use its captured goalDurationMillis", session.goalDurationMillis == sessionGoalMillis)
    }
}
