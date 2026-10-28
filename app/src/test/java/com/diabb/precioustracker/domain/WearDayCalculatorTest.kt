package com.diabb.precioustracker.domain

import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.SessionWithSegments
import com.diabb.precioustracker.data.TrackingSegment
import com.diabb.precioustracker.data.TrackingSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class WearDayCalculatorTest {

    private lateinit var calculator: WearDayCalculator

    @Before
    fun setup() {
        calculator = WearDayCalculator()
    }

    @Test
    fun `test 1 - goal reached then stop then new START creates new WearDay`() {
        val start1 = Instant.parse("2026-08-25T11:00:00Z")
        val stop1 = Instant.parse("2026-08-26T02:00:00Z") // 15h -> Goal Reached
        val start2 = Instant.parse("2026-08-26T06:00:00Z") // New START
        val now = Instant.parse("2026-08-26T07:00:00Z") // 1h in new session

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session1 = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start1, endedAt = stop1, status = SessionStatus.COMPLETED),
            segments = listOf(TrackingSegment(id = 1L, sessionId = 10L, startedAt = start1, endedAt = stop1)),
        )

        val session2 = SessionWithSegments(
            session = TrackingSession(id = 11L, startedAt = start2, endedAt = null, status = SessionStatus.TRACKING),
            segments = listOf(TrackingSegment(id = 2L, sessionId = 11L, startedAt = start2, endedAt = null)),
        )

        val wearDay = calculator.calculateCurrentWearDayFromSessions(listOf(session1, session2), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        assertEquals(start2, wearDay!!.startedAt)
        assertEquals(1 * 3600 * 1000L, wearDay.effectiveWearMillis)
        assertEquals(1f / 15f, wearDay.progress, 0.001f)
    }

    @Test
    fun `test 2 - goal reached then stop then new START after only 30 minutes creates new WearDay`() {
        val start1 = Instant.parse("2026-08-25T08:00:00Z")
        val stop1 = Instant.parse("2026-08-25T23:00:00Z") // 15h -> Goal Reached
        val start2 = Instant.parse("2026-08-25T23:30:00Z") // 30 min pause
        val now = Instant.parse("2026-08-26T00:30:00Z") // 1h in new session

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session1 = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start1, endedAt = stop1, status = SessionStatus.COMPLETED),
            segments = listOf(TrackingSegment(id = 1L, sessionId = 10L, startedAt = start1, endedAt = stop1)),
        )

        val session2 = SessionWithSegments(
            session = TrackingSession(id = 11L, startedAt = start2, endedAt = null, status = SessionStatus.TRACKING),
            segments = listOf(TrackingSegment(id = 2L, sessionId = 11L, startedAt = start2, endedAt = null)),
        )

        val wearDay = calculator.calculateCurrentWearDayFromSessions(listOf(session1, session2), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        assertEquals(start2, wearDay!!.startedAt)
        assertEquals(1 * 3600 * 1000L, wearDay.effectiveWearMillis)
    }

    @Test
    fun `test 3 - goal not reached plus short pause resumes same WearDay`() {
        val start1 = Instant.parse("2026-08-25T08:00:00Z")
        val pause1 = Instant.parse("2026-08-25T18:00:00Z") // 10h wear
        val resume1 = Instant.parse("2026-08-25T22:00:00Z") // 4h pause <= 9h threshold
        val now = Instant.parse("2026-08-25T23:00:00Z") // 1h in segment 2

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start1, endedAt = null, status = SessionStatus.TRACKING),
            segments = listOf(
                TrackingSegment(id = 1L, sessionId = 10L, startedAt = start1, endedAt = pause1),
                TrackingSegment(id = 2L, sessionId = 10L, startedAt = resume1, endedAt = null),
            ),
        )

        val wearDay = calculator.calculateCurrentWearDayFromSessions(listOf(session), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        assertEquals(start1, wearDay!!.startedAt)
        assertEquals(11 * 3600 * 1000L, wearDay.effectiveWearMillis)
    }

    @Test
    fun `test 4 - goal not reached plus pause greater than threshold starts new WearDay`() {
        val start1 = Instant.parse("2026-08-25T08:00:00Z")
        val pause1 = Instant.parse("2026-08-25T18:00:00Z") // 10h wear
        val start2 = Instant.parse("2026-08-26T04:01:00Z") // 10h01m pause > 9h threshold
        val now = Instant.parse("2026-08-26T05:01:00Z")

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session1 = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start1, endedAt = pause1, status = SessionStatus.PAUSED),
            segments = listOf(TrackingSegment(id = 1L, sessionId = 10L, startedAt = start1, endedAt = pause1)),
        )

        val session2 = SessionWithSegments(
            session = TrackingSession(id = 11L, startedAt = start2, endedAt = null, status = SessionStatus.TRACKING),
            segments = listOf(TrackingSegment(id = 2L, sessionId = 11L, startedAt = start2, endedAt = null)),
        )

        val wearDay = calculator.calculateCurrentWearDayFromSessions(listOf(session1, session2), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        assertEquals(start2, wearDay!!.startedAt)
        assertEquals(1 * 3600 * 1000L, wearDay.effectiveWearMillis)
    }

    @Test
    fun `test 5 - goal not reached plus manual STOP closes WearDay and next START opens new WearDay`() {
        val start1 = Instant.parse("2026-08-25T08:00:00Z")
        val stop1 = Instant.parse("2026-08-25T18:00:00Z") // 10h / 15h -> Manually COMPLETED
        val start2 = Instant.parse("2026-08-26T06:00:00Z") // New START
        val now = Instant.parse("2026-08-26T07:00:00Z")

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session1 = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start1, endedAt = stop1, status = SessionStatus.COMPLETED),
            segments = listOf(TrackingSegment(id = 1L, sessionId = 10L, startedAt = start1, endedAt = stop1)),
        )

        val session2 = SessionWithSegments(
            session = TrackingSession(id = 11L, startedAt = start2, endedAt = null, status = SessionStatus.TRACKING),
            segments = listOf(TrackingSegment(id = 2L, sessionId = 11L, startedAt = start2, endedAt = null)),
        )

        val wearDay = calculator.calculateCurrentWearDayFromSessions(listOf(session1, session2), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        assertEquals(start2, wearDay!!.startedAt)
        assertEquals(1 * 3600 * 1000L, wearDay.effectiveWearMillis)
    }

    @Test
    fun `test 6 - goal reached then STOP sets 100 percent reached and estimatedEndAt null`() {
        val start = Instant.parse("2026-08-25T08:00:00Z")
        val stop = Instant.parse("2026-08-25T23:00:00Z") // 15h -> Goal reached
        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start, endedAt = stop, status = SessionStatus.COMPLETED),
            segments = listOf(TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = stop)),
        )

        val wearDay = calculator.calculateCurrentWearDayFromSessions(listOf(session), goalMillis, thresholdMillis, stop)
        assertNotNull(wearDay)
        assertEquals(1.0f, wearDay!!.progress, 0.001f)
        assertTrue(wearDay.isGoalReached)
        assertNull(wearDay.estimatedEndAt)
    }

    @Test
    fun `test 7 - completed WearDay remains returned as 100 percent reached indefinitely until next START`() {
        val start = Instant.parse("2026-08-25T08:00:00Z")
        val stop = Instant.parse("2026-08-25T23:00:00Z") // 15h reached, completed
        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start, endedAt = stop, status = SessionStatus.COMPLETED),
            segments = listOf(TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = stop)),
        )

        // 3 days later, no new START yet
        val threeDaysLater = Instant.parse("2026-08-28T12:00:00Z")

        val wearDay = calculator.calculateCurrentWearDayFromSessions(listOf(session), goalMillis, thresholdMillis, threeDaysLater)
        assertNotNull(wearDay)
        assertTrue(wearDay!!.isGoalReached)
        assertEquals(1.0f, wearDay.progress, 0.001f)
        assertEquals(15 * 3600 * 1000L, wearDay.effectiveWearMillis)
    }

    @Test
    fun `test 8 - midnight crossing 20_00 to 02_00 maintains single WearDay`() {
        val start = Instant.parse("2026-08-25T20:00:00Z")
        val midnight = Instant.parse("2026-08-26T00:00:00Z")
        val end = Instant.parse("2026-08-26T02:00:00Z")

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start, endedAt = null, status = SessionStatus.TRACKING),
            segments = listOf(TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = null)),
        )

        val wearDayMidnight = calculator.calculateCurrentWearDayFromSessions(listOf(session), goalMillis, thresholdMillis, midnight)
        assertNotNull(wearDayMidnight)
        assertEquals(4 * 3600 * 1000L, wearDayMidnight!!.effectiveWearMillis)

        val wearDayEnd = calculator.calculateCurrentWearDayFromSessions(listOf(session), goalMillis, thresholdMillis, end)
        assertNotNull(wearDayEnd)
        assertEquals(6 * 3600 * 1000L, wearDayEnd!!.effectiveWearMillis)
    }

    @Test
    fun `test 9 - wear over goal keeps real effectiveWearMillis and caps progress at 100 percent`() {
        val start = Instant.parse("2026-08-25T08:00:00Z")
        val now = Instant.parse("2026-08-26T00:00:00Z") // 16h wear (> 15h goal)
        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start, endedAt = null, status = SessionStatus.TRACKING),
            segments = listOf(TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = null)),
        )

        val wearDay = calculator.calculateCurrentWearDayFromSessions(listOf(session), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        assertEquals(1.0f, wearDay!!.progress, 0.001f)
        assertTrue(wearDay.isGoalReached)
        assertNull(wearDay.estimatedEndAt)
        assertEquals(16 * 3600 * 1000L, wearDay.effectiveWearMillis) // Uncapped real wear duration
    }

    @Test
    fun `test 10 - COMPLETED session with multiple segments keeps single WearDay`() {
        val start = Instant.parse("2026-08-25T07:00:00Z")
        val pause = Instant.parse("2026-08-25T10:00:00Z") // 3h
        val resume = Instant.parse("2026-08-25T11:00:00Z")
        val stop = Instant.parse("2026-08-25T15:00:00Z") // 4h -> total 7h

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start, endedAt = stop, status = SessionStatus.COMPLETED),
            segments = listOf(
                TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = pause),
                TrackingSegment(id = 2L, sessionId = 10L, startedAt = resume, endedAt = stop),
            ),
        )

        val wearDay = calculator.calculateCurrentWearDayFromSessions(listOf(session), goalMillis, thresholdMillis, stop)
        assertNotNull(wearDay)
        assertEquals(start, wearDay!!.startedAt)
        assertEquals(7 * 3600 * 1000L, wearDay.effectiveWearMillis)
    }

    @Test
    fun `test 11 - COMPLETED multi-segment session reaching goal stays single WearDay at 100 percent`() {
        val start = Instant.parse("2026-08-25T08:00:00Z")
        val pause = Instant.parse("2026-08-25T15:00:00Z") // 7h
        val resume = Instant.parse("2026-08-25T16:00:00Z")
        val stop = Instant.parse("2026-08-26T00:00:00Z") // 8h -> total 15h (goal)

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start, endedAt = stop, status = SessionStatus.COMPLETED),
            segments = listOf(
                TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = pause),
                TrackingSegment(id = 2L, sessionId = 10L, startedAt = resume, endedAt = stop),
            ),
        )

        val wearDay = calculator.calculateCurrentWearDayFromSessions(listOf(session), goalMillis, thresholdMillis, stop)
        assertNotNull(wearDay)
        assertEquals(start, wearDay!!.startedAt)
        assertEquals(15 * 3600 * 1000L, wearDay.effectiveWearMillis)
        assertEquals(1.0f, wearDay.progress, 0.001f)
        assertTrue(wearDay.isGoalReached)
    }

    @Test
    fun `test 12 - backfill manuel puis chrono actif s accumulent dans le meme WearDay`() {
        val manualStart = Instant.parse("2026-08-25T07:00:00Z")
        val manualEnd = Instant.parse("2026-08-25T20:47:00Z") // 13h47m backfill
        val chronoStart = Instant.parse("2026-08-25T21:00:00Z") // chrono actif apres
        val now = Instant.parse("2026-08-25T21:30:00Z") // 30m de chrono en cours

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val manualSession = SessionWithSegments(
            session = TrackingSession(
                id = 10L,
                startedAt = manualStart,
                endedAt = manualEnd,
                status = SessionStatus.COMPLETED,
                isManual = true,
            ),
            segments = listOf(TrackingSegment(id = 1L, sessionId = 10L, startedAt = manualStart, endedAt = manualEnd)),
        )

        val chronoSession = SessionWithSegments(
            session = TrackingSession(id = 11L, startedAt = chronoStart, endedAt = null, status = SessionStatus.TRACKING),
            segments = listOf(TrackingSegment(id = 2L, sessionId = 11L, startedAt = chronoStart, endedAt = null)),
        )

        val wearDay = calculator.calculateCurrentWearDayFromSessions(
            listOf(manualSession, chronoSession), goalMillis, thresholdMillis, now,
        )
        assertNotNull(wearDay)
        assertEquals(manualStart, wearDay!!.startedAt) // meme WearDay : demarrage du backfill
        val expectedEffective = (13 * 3600 + 47 * 60) * 1000L + 30 * 60 * 1000L
        assertEquals(expectedEffective, wearDay.effectiveWearMillis)
        assertTrue(wearDay.isOngoing)
    }

    @Test
    fun `test 13 - sessions in random order produce same result as sorted`() {
        val start1 = Instant.parse("2026-08-25T08:00:00Z")
        val end1 = Instant.parse("2026-08-25T12:00:00Z")
        val start2 = Instant.parse("2026-08-25T14:00:00Z")
        val now = Instant.parse("2026-08-25T16:00:00Z")

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session1 = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start1, endedAt = end1, status = SessionStatus.COMPLETED),
            segments = listOf(TrackingSegment(id = 1L, sessionId = 10L, startedAt = start1, endedAt = end1)),
        )

        val session2 = SessionWithSegments(
            session = TrackingSession(id = 11L, startedAt = start2, endedAt = null, status = SessionStatus.TRACKING),
            segments = listOf(TrackingSegment(id = 2L, sessionId = 11L, startedAt = start2, endedAt = null)),
        )

        val wearDaySorted = calculator.calculateCurrentWearDayFromSessions(listOf(session1, session2), goalMillis, thresholdMillis, now)
        val wearDayRandom = calculator.calculateCurrentWearDayFromSessions(listOf(session2, session1), goalMillis, thresholdMillis, now)

        assertNotNull(wearDaySorted)
        assertNotNull(wearDayRandom)
        assertEquals(wearDaySorted!!.startedAt, wearDayRandom!!.startedAt)
        assertEquals(wearDaySorted.effectiveWearMillis, wearDayRandom.effectiveWearMillis)
    }

    @Test
    fun `test 14 - goal reached but session stays tracking and duration exceeds goal`() {
        val start = Instant.parse("2026-08-25T08:00:00Z")
        val now = Instant.parse("2026-08-26T01:00:00Z") // 17 hours wear
        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start, endedAt = null, status = SessionStatus.TRACKING),
            segments = listOf(TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = null)),
        )

        val wearDay = calculator.calculateCurrentWearDayFromSessions(listOf(session), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        assertTrue(wearDay!!.isGoalReached)
        assertTrue(wearDay.isOngoing)
        assertEquals(17 * 3600 * 1000L, wearDay.effectiveWearMillis)
    }

    @Test
    fun `test 15 - completed WearDay under goal expires after pause threshold`() {
        val start = Instant.parse("2026-08-25T08:00:00Z")
        val stop = Instant.parse("2026-08-25T14:00:00Z") // 6h / 15h -> stopped under goal
        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val session = SessionWithSegments(
            session = TrackingSession(id = 10L, startedAt = start, endedAt = stop, status = SessionStatus.COMPLETED),
            segments = listOf(TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = stop)),
        )

        // Juste apres le STOP : le WearDay incomplet reste affiche
        val shortlyAfter = Instant.parse("2026-08-25T15:00:00Z")
        val wearDaySoon = calculator.calculateCurrentWearDayFromSessions(listOf(session), goalMillis, thresholdMillis, shortlyAfter)
        assertNotNull(wearDaySoon)
        assertFalse(wearDaySoon!!.isGoalReached)

        // Au-dela du seuil de pause : le WearDay incomplet expire (plus d'affichage residuel)
        val longAfter = Instant.parse("2026-08-26T12:00:00Z")
        val wearDayLate = calculator.calculateCurrentWearDayFromSessions(listOf(session), goalMillis, thresholdMillis, longAfter)
        assertNull(wearDayLate)
    }
}
