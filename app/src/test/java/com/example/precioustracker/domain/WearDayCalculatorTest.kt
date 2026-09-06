package com.example.precioustracker.domain

import com.example.precioustracker.data.TrackingSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        val seg1End = Instant.parse("2026-08-25T23:00:00Z") // Ended at 23:00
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
    fun `pause boundary test at exact threshold and threshold plus 1 second`() {
        val seg1Start = Instant.parse("2026-08-25T00:00:00Z")
        val seg1End = Instant.parse("2026-08-25T08:00:00Z")
        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L // 9h exact

        // Exact 9h pause (started at 17:00:00) -> pause = 9h <= threshold (9h) -> included
        val seg2Exact = TrackingSegment(id = 2L, sessionId = 11L, startedAt = Instant.parse("2026-08-25T17:00:00Z"), endedAt = null)
        val seg1 = TrackingSegment(id = 1L, sessionId = 10L, startedAt = seg1Start, endedAt = seg1End)

        val wearDayExact = calculator.calculateCurrentWearDay(
            listOf(seg1, seg2Exact), goalMillis, thresholdMillis, Instant.parse("2026-08-25T18:00:00Z")
        )
        assertNotNull(wearDayExact)
        assertEquals(seg1Start, wearDayExact!!.startedAt) // seg1 included

        // 9h + 1s pause (started at 17:00:01) -> pause = 9h01s > threshold (9h) -> excluded
        val seg2Exceeded = TrackingSegment(id = 3L, sessionId = 12L, startedAt = Instant.parse("2026-08-25T17:00:01Z"), endedAt = null)
        val wearDayExceeded = calculator.calculateCurrentWearDay(
            listOf(seg1, seg2Exceeded), goalMillis, thresholdMillis, Instant.parse("2026-08-25T18:00:00Z")
        )
        assertNotNull(wearDayExceeded)
        assertEquals(seg2Exceeded.startedAt, wearDayExceeded!!.startedAt) // seg1 excluded!
    }

    @Test
    fun `goal increased mid WearDay recalculates progress immediately`() {
        val start = Instant.parse("2026-08-25T12:00:00Z")
        val t18 = Instant.parse("2026-08-25T18:00:00Z")
        val midnight = Instant.parse("2026-08-26T00:00:00Z")

        val seg = TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = null)

        // Initial goal 15h
        val goal15 = 15 * 3600 * 1000L
        val threshold9 = 9 * 3600 * 1000L
        val wearDay15 = calculator.calculateCurrentWearDay(listOf(seg), goal15, threshold9, t18)
        assertEquals(0.4f, wearDay15!!.progress, 0.001f) // 6h / 15h = 40%

        // Goal changed to 12h
        val goal12 = 12 * 3600 * 1000L
        val threshold12 = 12 * 3600 * 1000L
        val wearDay12 = calculator.calculateCurrentWearDay(listOf(seg), goal12, threshold12, t18)
        assertEquals(0.5f, wearDay12!!.progress, 0.001f) // 6h / 12h = 50%

        // At midnight (12h worn) -> 100%
        val wearDayMidnight = calculator.calculateCurrentWearDay(listOf(seg), goal12, threshold12, midnight)
        assertEquals(1.0f, wearDayMidnight!!.progress, 0.001f)
    }

    @Test
    fun `ongoing pause longer than threshold makes calculateCurrentWearDay return null until goal threshold changes`() {
        val segEnd = Instant.parse("2026-08-25T08:00:00Z")
        val now = Instant.parse("2026-08-25T18:00:00Z") // 10h ongoing pause

        val seg = TrackingSegment(id = 1L, sessionId = 10L, startedAt = Instant.parse("2026-08-25T00:00:00Z"), endedAt = segEnd)

        // Goal 15h -> Threshold = 24 - 15 = 9h. Pause 10h > 9h -> null
        val wearDay15 = calculator.calculateCurrentWearDay(listOf(seg), 15 * 3600 * 1000L, 9 * 3600 * 1000L, now)
        assertNull(wearDay15)

        // Goal changed to 10h -> Threshold = 24 - 10 = 14h. Pause 10h < 14h -> active again!
        val wearDay10 = calculator.calculateCurrentWearDay(listOf(seg), 10 * 3600 * 1000L, 14 * 3600 * 1000L, now)
        assertNotNull(wearDay10)
        assertEquals(seg.startedAt, wearDay10!!.startedAt)
    }

    @Test
    fun `estimatedEndAt is non null when ongoing and null when segment is paused`() {
        val start = Instant.parse("2026-08-25T12:00:00Z")
        val now = Instant.parse("2026-08-25T18:00:00Z") // 6h wear
        val goalMillis = 15 * 3600 * 1000L
        val thresholdMillis = 9 * 3600 * 1000L

        // Ongoing segment (TRACKING)
        val segOngoing = TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = null)
        val wearDayOngoing = calculator.calculateCurrentWearDay(listOf(segOngoing), goalMillis, thresholdMillis, now)
        assertNotNull(wearDayOngoing?.estimatedEndAt)
        // 18:00 + 9h remaining = 03:00 next day
        assertEquals(Instant.parse("2026-08-26T03:00:00Z"), wearDayOngoing!!.estimatedEndAt)

        // Paused segment (PAUSED)
        val segEnded = TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = now)
        val wearDayPaused = calculator.calculateCurrentWearDay(listOf(segEnded), goalMillis, thresholdMillis, now)
        assertNotNull(wearDayPaused)
        assertNull(wearDayPaused!!.estimatedEndAt) // null during pause
    }

    @Test
    fun `wearDay startedAt remains same across midnight ensuring single notification per wearDay`() {
        val start = Instant.parse("2026-08-25T20:00:00Z")
        val midnight = Instant.parse("2026-08-26T00:00:00Z")
        val afterMidnight = Instant.parse("2026-08-26T03:00:00Z")
        val goalMillis = 5 * 3600 * 1000L // 5h goal
        val thresholdMillis = 19 * 3600 * 1000L

        val seg = TrackingSegment(id = 1L, sessionId = 10L, startedAt = start, endedAt = null)

        val wearDayAtMidnight = calculator.calculateCurrentWearDay(listOf(seg), goalMillis, thresholdMillis, midnight)
        val wearDayAfterMidnight = calculator.calculateCurrentWearDay(listOf(seg), goalMillis, thresholdMillis, afterMidnight)

        assertNotNull(wearDayAtMidnight)
        assertNotNull(wearDayAfterMidnight)

        // The startedAt identity is identical (2026-08-25T20:00:00Z) before and after midnight
        assertEquals(wearDayAtMidnight!!.startedAt, wearDayAfterMidnight!!.startedAt)
        assertEquals(start.toEpochMilli(), wearDayAfterMidnight.startedAt.toEpochMilli())
    }
}
