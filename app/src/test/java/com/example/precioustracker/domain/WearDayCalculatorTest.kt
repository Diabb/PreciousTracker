package com.example.precioustracker.domain

import com.example.precioustracker.data.TrackingSegment
import org.junit.Assert.assertEquals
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
    fun `continuous wear 20_00 to 02_00 across midnight maintains progress without reset at 00_00`() {
        val start = Instant.parse("2026-08-25T20:00:00Z")
        val midnight = Instant.parse("2026-08-26T00:00:00Z")
        val end = Instant.parse("2026-08-26T02:00:00Z")

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val segment = TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = null)

        // At Midnight (00:00) -> 4h worn, progress = 4/15 = 26.67% (MUST NOT RESET TO 0)
        val wearDayMidnight = calculator.calculateCurrentWearDay(listOf(segment), goalMillis, thresholdMillis, midnight)
        assertNotNull(wearDayMidnight)
        assertEquals(4 * 3600 * 1000L, wearDayMidnight!!.effectiveWearMillis)
        assertEquals(4f / 15f, wearDayMidnight.progress, 0.001f)

        // At 02:00 -> 6h worn, progress = 6/15 = 40.0%
        val wearDayEnd = calculator.calculateCurrentWearDay(listOf(segment), goalMillis, thresholdMillis, end)
        assertNotNull(wearDayEnd)
        assertEquals(6 * 3600 * 1000L, wearDayEnd!!.effectiveWearMillis)
        assertEquals(0.4f, wearDayEnd.progress, 0.001f)
    }

    @Test
    fun `two sessions same day with short pause less than threshold accumulate into same WearDay`() {
        val seg1Start = Instant.parse("2026-08-25T08:00:00Z")
        val seg1End = Instant.parse("2026-08-25T12:00:00Z") // 4h
        val seg2Start = Instant.parse("2026-08-25T14:00:00Z") // 2h pause < 9h threshold
        val now = Instant.parse("2026-08-25T20:00:00Z") // 6h in seg2

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val seg1 = TrackingSegment(id = 1L, sessionId = 10L, startedAt = seg1Start, endedAt = seg1End)
        val seg2 = TrackingSegment(id = 2L, sessionId = 11L, startedAt = seg2Start, endedAt = null)

        val wearDay = calculator.calculateCurrentWearDay(listOf(seg1, seg2), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        assertEquals(10 * 3600 * 1000L, wearDay!!.effectiveWearMillis)
        assertEquals(10f / 15f, wearDay.progress, 0.001f)
    }

    @Test
    fun `long pause greater than threshold starts new WearDay`() {
        val seg1Start = Instant.parse("2026-08-25T12:00:00Z")
        val seg1End = Instant.parse("2026-08-25T23:00:00Z") // Ended at 23:00 (11h < 15h)
        val seg2Start = Instant.parse("2026-08-26T10:00:00Z") // 11h pause > 9h threshold
        val now = Instant.parse("2026-08-26T12:00:00Z")

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val seg1 = TrackingSegment(id = 1L, sessionId = 10L, startedAt = seg1Start, endedAt = seg1End)
        val seg2 = TrackingSegment(id = 2L, sessionId = 11L, startedAt = seg2Start, endedAt = null)

        val wearDay = calculator.calculateCurrentWearDay(listOf(seg1, seg2), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        // seg1 is excluded because pause (11h) > threshold (9h)
        assertEquals(seg2Start, wearDay!!.startedAt)
        assertEquals(2 * 3600 * 1000L, wearDay.effectiveWearMillis)
    }

    @Test
    fun `exact goal reached 07_00 to 22_00 sets isGoalReached true and estimatedEndAt null`() {
        val start = Instant.parse("2026-08-25T07:00:00Z")
        val end = Instant.parse("2026-08-25T22:00:00Z") // 15h exact
        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val seg = TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = end)

        val wearDay = calculator.calculateCurrentWearDay(listOf(seg), goalMillis, thresholdMillis, end)
        assertNotNull(wearDay)
        assertTrue(wearDay!!.isGoalReached)
        assertEquals(1.0f, wearDay.progress, 0.001f)
        assertNull(wearDay.estimatedEndAt)
    }

    @Test
    fun `user real scenario 10_00 to 01_00 goal reached then resume at 05_00 starts new WearDay`() {
        val seg1Start = Instant.parse("2026-08-25T10:00:00Z")
        val seg1End = Instant.parse("2026-08-26T01:00:00Z") // 15h -> Goal reached!
        val seg2Start = Instant.parse("2026-08-26T05:00:00Z") // Resume after 4h pause (< 9h threshold)
        val now = Instant.parse("2026-08-26T07:00:00Z") // 2h in seg2

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val seg1 = TrackingSegment(id = 1L, sessionId = 10L, startedAt = seg1Start, endedAt = seg1End)
        val seg2 = TrackingSegment(id = 2L, sessionId = 11L, startedAt = seg2Start, endedAt = null)

        val wearDay = calculator.calculateCurrentWearDay(listOf(seg1, seg2), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        // Seg1 reached goal, so seg2 MUST open a brand new WearDay starting at seg2Start!
        assertEquals(seg2Start, wearDay!!.startedAt)
        assertEquals(2 * 3600 * 1000L, wearDay.effectiveWearMillis)
        assertEquals(2f / 15f, wearDay.progress, 0.001f)
    }

    @Test
    fun `resume 30 minutes after goal reached starts new WearDay without fusion`() {
        val seg1Start = Instant.parse("2026-08-25T07:00:00Z")
        val seg1End = Instant.parse("2026-08-25T22:00:00Z") // 15h -> Goal reached
        val seg2Start = Instant.parse("2026-08-25T22:30:00Z") // 30 min pause
        val now = Instant.parse("2026-08-25T23:30:00Z") // 1h in seg2

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val seg1 = TrackingSegment(id = 1L, sessionId = 10L, startedAt = seg1Start, endedAt = seg1End)
        val seg2 = TrackingSegment(id = 2L, sessionId = 11L, startedAt = seg2Start, endedAt = null)

        val wearDay = calculator.calculateCurrentWearDay(listOf(seg1, seg2), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        assertEquals(seg2Start, wearDay!!.startedAt)
        assertEquals(1 * 3600 * 1000L, wearDay.effectiveWearMillis)
    }

    @Test
    fun `over wear duration caps progress at 100 percent and sets estimatedEndAt null`() {
        val start = Instant.parse("2026-08-25T06:00:00Z")
        val now = Instant.parse("2026-08-25T22:00:00Z") // 16h wear (> 15h goal)
        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val seg = TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = null)

        val wearDay = calculator.calculateCurrentWearDay(listOf(seg), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        assertEquals(1.0f, wearDay!!.progress, 0.001f)
        assertTrue(wearDay.isGoalReached)
        assertNull(wearDay.estimatedEndAt)
    }

    @Test
    fun `multiple consecutive completed cycles return the latest active cycle`() {
        val c1Start = Instant.parse("2026-08-24T08:00:00Z")
        val c1End = Instant.parse("2026-08-24T23:00:00Z") // 15h reached
        val c2Start = Instant.parse("2026-08-25T08:00:00Z")
        val c2End = Instant.parse("2026-08-25T23:00:00Z") // 15h reached
        val c3Start = Instant.parse("2026-08-26T08:00:00Z")
        val now = Instant.parse("2026-08-26T12:00:00Z") // 4h ongoing

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        val seg1 = TrackingSegment(id = 1L, sessionId = 10L, startedAt = c1Start, endedAt = c1End)
        val seg2 = TrackingSegment(id = 2L, sessionId = 11L, startedAt = c2Start, endedAt = c2End)
        val seg3 = TrackingSegment(id = 3L, sessionId = 12L, startedAt = c3Start, endedAt = null)

        val wearDay = calculator.calculateCurrentWearDay(listOf(seg1, seg2, seg3), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        assertEquals(c3Start, wearDay!!.startedAt)
        assertEquals(4 * 3600 * 1000L, wearDay.effectiveWearMillis)
    }

    @Test
    fun `completed WearDay from yesterday expires after pause threshold and returns null next day`() {
        val start = Instant.parse("2026-08-25T07:00:00Z")
        val end = Instant.parse("2026-08-25T22:00:00Z") // 15h reached yesterday at 22:00
        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L // 9h threshold

        val seg = TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = end)

        // 1. Immediately after end (22:30, pause = 30min < 9h threshold) -> Still returns yesterday's completed WearDay
        val sameEvening = Instant.parse("2026-08-25T22:30:00Z")
        val wearDayEvening = calculator.calculateCurrentWearDay(listOf(seg), goalMillis, thresholdMillis, sameEvening)
        assertNotNull(wearDayEvening)
        assertTrue(wearDayEvening!!.isGoalReached)

        // 2. Next morning at 10:00 (pause = 12h > 9h threshold) -> Returns null (ready for today's new wear session at 0%)
        val nextMorning = Instant.parse("2026-08-26T10:00:00Z")
        val wearDayNextDay = calculator.calculateCurrentWearDay(listOf(seg), goalMillis, thresholdMillis, nextMorning)
        assertNull("After pause threshold expires, previous WearDay must return null so UI shows 0% ready", wearDayNextDay)
    }

    @Test
    fun `anomalous intermediate open segment with null endedAt does not cause negative pause or crash`() {
        val seg1Start = Instant.parse("2026-08-25T08:00:00Z")
        val seg2Start = Instant.parse("2026-08-25T14:00:00Z")
        val now = Instant.parse("2026-08-25T20:00:00Z")

        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        // seg1 has endedAt = null (data anomaly: intermediate open segment)
        val seg1Anomalous = TrackingSegment(id = 1L, sessionId = 10L, startedAt = seg1Start, endedAt = null)
        val seg2Latest = TrackingSegment(id = 2L, sessionId = 11L, startedAt = seg2Start, endedAt = null)

        val wearDay = calculator.calculateCurrentWearDay(listOf(seg1Anomalous, seg2Latest), goalMillis, thresholdMillis, now)
        assertNotNull(wearDay)
        // Verify no crash and calculation completes safely
        assertTrue(wearDay!!.effectiveWearMillis >= 0L)
    }
}
