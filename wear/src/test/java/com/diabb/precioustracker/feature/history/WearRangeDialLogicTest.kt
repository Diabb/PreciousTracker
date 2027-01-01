package com.diabb.precioustracker.feature.history

import com.diabb.precioustracker.core.domain.SegmentSummary
import com.diabb.precioustracker.core.domain.WearEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class WearRangeDialLogicTest {
    private val utc = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 11, 28)
    private val yesterday = today.minusDays(1)

    @Test
    fun `precision cycles 5m to 1m to 15m and back`() {
        assertEquals(DialStepPrecision.ONE_MIN, DialStepPrecision.FIVE_MIN.next())
        assertEquals(DialStepPrecision.FIFTEEN_MIN, DialStepPrecision.ONE_MIN.next())
        assertEquals(DialStepPrecision.FIVE_MIN, DialStepPrecision.FIFTEEN_MIN.next())
    }

    @Test
    fun `stepDialTime steps in 1m 5m and 15m increments and clamps today at now`() {
        assertEquals(LocalTime.of(14, 1), stepDialTime(LocalTime.of(14, 0), 1, stepMinutes = 1))
        assertEquals(LocalTime.of(13, 59), stepDialTime(LocalTime.of(14, 0), -1, stepMinutes = 1))
        assertEquals(LocalTime.of(14, 5), stepDialTime(LocalTime.of(14, 0), 1, stepMinutes = 5))
        assertEquals(LocalTime.of(23, 55), stepDialTime(LocalTime.of(0, 0), -1, stepMinutes = 5))
        assertEquals(LocalTime.of(14, 15), stepDialTime(LocalTime.of(14, 0), 1, stepMinutes = 15))
        assertEquals(LocalTime.of(0, 15), stepDialTime(LocalTime.of(23, 45), 2, stepMinutes = 15))

        // Today at 16:37 (997 min): stepping +1 (5m) from 16:35 lands on 16:37, stepping -1 returns to 16:35
        val maxNow = 16 * 60 + 37
        assertEquals(LocalTime.of(16, 37), stepDialTime(LocalTime.of(16, 35), 1, stepMinutes = 5, maxMinuteToday = maxNow))
        assertEquals(LocalTime.of(16, 35), stepDialTime(LocalTime.of(16, 37), -1, stepMinutes = 5, maxMinuteToday = maxNow))
        assertEquals(LocalTime.of(16, 36), stepDialTime(LocalTime.of(16, 37), -1, stepMinutes = 1, maxMinuteToday = maxNow))
        assertEquals(LocalTime.MIDNIGHT, stepDialTime(LocalTime.MIDNIGHT, -1, stepMinutes = 5, maxMinuteToday = maxNow))
    }

    @Test
    fun `angleToDialTime snaps clockwise degrees from top to requested precision`() {
        assertEquals(LocalTime.of(0, 0), angleToDialTime(0f, stepMinutes = 15))
        assertEquals(LocalTime.of(6, 0), angleToDialTime(90f, stepMinutes = 15))
        assertEquals(LocalTime.of(12, 0), angleToDialTime(180f, stepMinutes = 5))
        assertEquals(LocalTime.of(18, 0), angleToDialTime(270f, stepMinutes = 1))
        assertEquals(LocalTime.of(14, 15), angleToDialTime(213.75f, stepMinutes = 15))
        assertEquals(LocalTime.of(14, 20), angleToDialTime(215f, stepMinutes = 5))
        assertEquals(LocalTime.of(16, 37), angleToDialTime(270f, stepMinutes = 5, maxMinuteToday = 16 * 60 + 37))
    }

    @Test
    fun `selectionToDialArc computes clockwise sweep including overnight wrap`() {
        assertNull(selectionToDialArc(LocalTime.of(10, 0), LocalTime.of(10, 0)))

        val sameDay = selectionToDialArc(LocalTime.of(6, 0), LocalTime.of(12, 0))!!
        assertEquals(0f, sameDay.startDegrees, 0.01f)
        assertEquals(90f, sameDay.sweepDegrees, 0.01f)

        val overnight = selectionToDialArc(LocalTime.of(22, 0), LocalTime.of(4, 0))!!
        assertEquals(240f, overnight.startDegrees, 0.01f)
        assertEquals(90f, overnight.sweepDegrees, 0.01f)
    }

    @Test
    fun `computeDialPreview in REMOVE mode calculates exact real overlap across pause gaps`() {
        val now = Instant.parse("2026-11-28T17:00:00Z")
        val segments = listOf(
            SegmentSummary(Instant.parse("2026-11-28T08:00:00Z"), Instant.parse("2026-11-28T13:30:00Z")),
            SegmentSummary(Instant.parse("2026-11-28T14:00:00Z"), Instant.parse("2026-11-28T17:00:00Z")),
        )

        // Range 13:00-15:00 spans a 30m pause (13:30-14:00) -> actual removed wear is 1h30, not 2h
        val preview = computeDialPreview(
            mode = DialMode.REMOVE,
            selectedDate = today,
            startTime = LocalTime.of(13, 0),
            endTime = LocalTime.of(15, 0),
            now = now,
            zone = utc,
            segments = segments,
        )
        assertTrue(preview.isValid)
        assertEquals(90 * 60_000L, preview.deltaMillis)

        // Empty gap 06:00-07:00 -> NO_WEAR
        val noWear = computeDialPreview(
            mode = DialMode.REMOVE,
            selectedDate = today,
            startTime = LocalTime.of(6, 0),
            endTime = LocalTime.of(7, 0),
            now = now,
            zone = utc,
            segments = segments,
        )
        assertFalse(noWear.isValid)
        assertEquals(DialValidation.NO_WEAR, noWear.validation)
        assertEquals(0L, noWear.deltaMillis)
    }

    @Test
    fun `computeDialPreview in ADD mode flags overlap future and valid duration`() {
        val now = Instant.parse("2026-11-28T17:00:00Z")
        val segments = listOf(
            SegmentSummary(Instant.parse("2026-11-28T08:00:00Z"), Instant.parse("2026-11-28T12:00:00Z")),
        )

        val valid = computeDialPreview(
            mode = DialMode.ADD,
            selectedDate = today,
            startTime = LocalTime.of(13, 0),
            endTime = LocalTime.of(16, 30),
            now = now,
            zone = utc,
            segments = segments,
        )
        assertTrue(valid.isValid)
        assertEquals((3 * 60 + 30) * 60_000L, valid.deltaMillis)

        val overlap = computeDialPreview(
            mode = DialMode.ADD,
            selectedDate = today,
            startTime = LocalTime.of(11, 0),
            endTime = LocalTime.of(15, 0),
            now = now,
            zone = utc,
            segments = segments,
        )
        assertFalse(overlap.isValid)
        assertEquals(DialValidation.OVERLAP, overlap.validation)
        assertEquals(1, overlap.overlapArcs.size)
        assertEquals(15f, overlap.overlapArcs[0].sweepDegrees, 0.05f)
        assertTrue(overlap.startInConflict)
        assertFalse(overlap.endInConflict)

        val endOverlap = computeDialPreview(
            mode = DialMode.ADD,
            selectedDate = today,
            startTime = LocalTime.of(6, 0),
            endTime = LocalTime.of(9, 0),
            now = now,
            zone = utc,
            segments = segments,
        )
        assertEquals(DialValidation.OVERLAP, endOverlap.validation)
        assertFalse(endOverlap.startInConflict)
        assertTrue(endOverlap.endInConflict)

        val future = computeDialPreview(
            mode = DialMode.ADD,
            selectedDate = today,
            startTime = LocalTime.of(14, 0),
            endTime = LocalTime.of(19, 0),
            now = now,
            zone = utc,
            segments = segments,
        )
        assertFalse(future.isValid)
        assertEquals(DialValidation.FUTURE_END, future.validation)
        assertFalse(future.startInConflict)
        assertTrue(future.endInConflict)
    }

    @Test
    fun `defaultDialRange in REMOVE mode targets last hour of latest segment snapped to 5m`() {
        val now = Instant.parse("2026-11-28T16:37:00Z")
        val segments = listOf(
            SegmentSummary(Instant.parse("2026-11-28T07:00:00Z"), null),
        )

        val (start, end) = defaultDialRange(
            mode = DialMode.REMOVE,
            selectedDate = today,
            today = today,
            now = now,
            zone = utc,
            segments = segments,
            goalHours = 15,
        )
        assertEquals(LocalTime.of(15, 35), start)
        assertEquals(LocalTime.of(16, 35), end)

        // Post-midnight fallback on yesterday's overnight session
        val overnightSegs = listOf(
            SegmentSummary(Instant.parse("2026-11-27T22:00:00Z"), Instant.parse("2026-11-28T08:00:00Z")),
        )
        val overnightPreview = computeDialPreview(
            mode = DialMode.REMOVE,
            selectedDate = yesterday,
            startTime = LocalTime.of(2, 0),
            endTime = LocalTime.of(4, 0),
            now = now,
            zone = utc,
            segments = overnightSegs,
        )
        assertTrue(overnightPreview.isValid)
        assertEquals(2 * WearEngine.MILLIS_PER_HOUR, overnightPreview.deltaMillis)
    }

    @Test
    fun `computeDialPreview in REMOVE mode reports FUTURE_END for active overnight session exceeding now`() {
        val now = Instant.parse("2026-11-28T02:30:00Z")
        val overnightActive = listOf(
            SegmentSummary(Instant.parse("2026-11-27T22:00:00Z"), null),
        )

        val futureOvernight = computeDialPreview(
            mode = DialMode.REMOVE,
            selectedDate = yesterday,
            startTime = LocalTime.of(1, 0),
            endTime = LocalTime.of(3, 0),
            now = now,
            zone = utc,
            segments = overnightActive,
        )
        assertFalse(futureOvernight.isValid)
        assertEquals(DialValidation.FUTURE_END, futureOvernight.validation)
        assertTrue(futureOvernight.endInConflict)

        // Daytime-only session on yesterday does NOT falsely trigger FUTURE_END
        val daytimeOnly = listOf(
            SegmentSummary(Instant.parse("2026-11-27T08:00:00Z"), Instant.parse("2026-11-27T20:00:00Z")),
        )
        val noWear = computeDialPreview(
            mode = DialMode.REMOVE,
            selectedDate = yesterday,
            startTime = LocalTime.of(1, 0),
            endTime = LocalTime.of(3, 0),
            now = now,
            zone = utc,
            segments = daytimeOnly,
        )
        assertEquals(DialValidation.NO_WEAR, noWear.validation)
    }

    @Test
    fun `ADD overnight wrap to previous day projects yesterday wear arcs and detects overlap`() {
        val now = Instant.parse("2026-11-28T10:00:00Z")
        val yesterdayEvening = listOf(
            SegmentSummary(Instant.parse("2026-11-27T19:00:00Z"), Instant.parse("2026-11-27T23:30:00Z")),
        )

        val resolved = resolveAddTimeRange(
            selectedDate = today,
            startTime = LocalTime.of(22, 0),
            endTime = LocalTime.of(6, 0),
            now = now,
            zone = utc,
        )!!
        assertTrue(resolved.wrapsToPreviousDay)
        assertEquals(Instant.parse("2026-11-27T22:00:00Z"), resolved.startInstant)
        assertEquals(Instant.parse("2026-11-28T06:00:00Z"), resolved.endInstant)

        val arcs = segmentsToDialArcs(
            segments = yesterdayEvening,
            mode = DialMode.ADD,
            selectedDate = today,
            now = now,
            zone = utc,
            wrappedAddWindowStart = resolved.startInstant,
        )
        assertEquals(1, arcs.size)
        assertEquals(240f, arcs[0].startDegrees, 0.05f) // 22:00
        assertEquals(22.5f, arcs[0].sweepDegrees, 0.05f) // 1h30

        val preview = computeDialPreview(
            mode = DialMode.ADD,
            selectedDate = today,
            startTime = LocalTime.of(22, 0),
            endTime = LocalTime.of(6, 0),
            now = now,
            zone = utc,
            segments = yesterdayEvening,
        )
        assertEquals(DialValidation.OVERLAP, preview.validation)
        assertEquals(1, preview.overlapArcs.size)
        assertEquals(240f, preview.overlapArcs[0].startDegrees, 0.05f)
        assertEquals(22.5f, preview.overlapArcs[0].sweepDegrees, 0.05f)
    }

    @Test
    fun `DST spring-forward and fall-back keep wall-clock arcs aligned and elapsed deltas accurate`() {
        val paris = ZoneId.of("Europe/Paris")

        // Spring forward (23h day): 2026-03-29 clocks jump 02:00 -> 03:00
        val springDay = LocalDate.of(2026, 3, 29)
        val springNow = springDay.atTime(18, 0).atZone(paris).toInstant()
        val springMorning = listOf(
            SegmentSummary(
                springDay.atTime(8, 0).atZone(paris).toInstant(),
                springDay.atTime(12, 0).atZone(paris).toInstant(),
            ),
        )
        val springArcs = segmentsToDialArcs(springMorning, DialMode.ADD, springDay, springNow, paris)
        assertEquals(1, springArcs.size)
        assertEquals(30f, springArcs[0].startDegrees, 0.05f) // 08:00 wall-clock (not shifted to 07:00)
        assertEquals(60f, springArcs[0].sweepDegrees, 0.05f) // 4h

        val springAcrossJump = computeDialPreview(
            mode = DialMode.ADD,
            selectedDate = springDay,
            startTime = LocalTime.of(1, 0),
            endTime = LocalTime.of(4, 0),
            now = springNow,
            zone = paris,
            segments = springMorning,
        )
        assertTrue(springAcrossJump.isValid)
        assertEquals(2 * WearEngine.MILLIS_PER_HOUR, springAcrossJump.deltaMillis)

        // Fall back (25h day): 2026-10-25 clocks repeat 02:00-03:00
        val fallDay = LocalDate.of(2026, 10, 25)
        val fallNow = fallDay.atTime(18, 0).atZone(paris).toInstant()
        val fallMorning = listOf(
            SegmentSummary(
                fallDay.atTime(8, 0).atZone(paris).toInstant(),
                fallDay.atTime(12, 0).atZone(paris).toInstant(),
            ),
        )
        val fallArcs = segmentsToDialArcs(fallMorning, DialMode.ADD, fallDay, fallNow, paris)
        assertEquals(1, fallArcs.size)
        assertEquals(30f, fallArcs[0].startDegrees, 0.05f) // 08:00 wall-clock (not shifted to 09:00)
        assertEquals(60f, fallArcs[0].sweepDegrees, 0.05f) // 4h

        val fallAcrossRepeat = computeDialPreview(
            mode = DialMode.ADD,
            selectedDate = fallDay,
            startTime = LocalTime.of(1, 0),
            endTime = LocalTime.of(4, 0),
            now = fallNow,
            zone = paris,
            segments = fallMorning,
        )
        assertTrue(fallAcrossRepeat.isValid)
        assertEquals(4 * WearEngine.MILLIS_PER_HOUR, fallAcrossRepeat.deltaMillis)
    }

    @Test
    fun `dialSizingFor adapts continuously and action bar fits across all watch diameters`() {
        val diameters = listOf(180f, 192f, 213f, 216f, 227f, 240f, 260f)
        var previousConfirm = 0f
        diameters.forEach { d ->
            val sizing = dialSizingFor(d)
            val availableWidth = d - 2f * sizing.centerPadH.value
            val actionBarWidth = 2f * sizing.stepButtonSize.value +
                sizing.confirmButtonSize.value +
                2f * sizing.actionSpacing.value
            assertTrue(
                "Action bar ($actionBarWidth dp) overflows inner width ($availableWidth dp) at ${d}dp",
                actionBarWidth <= availableWidth,
            )
            assertTrue(sizing.confirmButtonSize.value >= previousConfirm)
            previousConfirm = sizing.confirmButtonSize.value
        }
    }

    @Test
    fun `remove preview flags previous day target and clips overnight arc to midnight`() {
        val zone = ZoneId.of("UTC")
        val yesterday = LocalDate.of(2026, 12, 31)
        val today = LocalDate.of(2027, 1, 1)
        val now = today.atTime(9, 54).atZone(zone).toInstant()
        val overnightSeg = SegmentSummary(
            startedAt = yesterday.atTime(9, 19).atZone(zone).toInstant(),
            endedAt = today.atTime(9, 50).atZone(zone).toInstant(),
        )

        val preview = computeDialPreview(
            mode = DialMode.REMOVE,
            selectedDate = today,
            startTime = LocalTime.of(2, 30),
            endTime = LocalTime.of(9, 45),
            now = now,
            zone = zone,
            segments = listOf(overnightSeg),
        )
        assertEquals(DialValidation.VALID, preview.validation)
        assertEquals(yesterday, preview.previousDayTargetDate)
        assertEquals((7 * 60 + 15) * 60_000L, preview.deltaMillis)

        val arcs = segmentsToDialArcs(
            segments = listOf(overnightSeg),
            mode = DialMode.REMOVE,
            selectedDate = today,
            now = now,
            zone = zone,
        )
        assertEquals(1, arcs.size)
        assertEquals(TOP_ANGLE_OFFSET_DEGREES, arcs.first().startDegrees, 0.01f)
    }
}
