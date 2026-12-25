package com.diabb.precioustracker.shared

import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.EstimatedEndDisplay
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class DurationFormatTest {
    @Test
    fun `formatClock pads hours and minutes`() {
        assertEquals("00:00", DurationFormat.formatClock(0L))
        assertEquals("00:05", DurationFormat.formatClock(5 * 60_000L))
        assertEquals("08:42", DurationFormat.formatClock((8 * 60 + 42) * 60_000L))
        assertEquals("15:00", DurationFormat.formatClock(15 * 3_600_000L))
    }

    @Test
    fun `formatClock clamps negative values to zero`() {
        assertEquals("00:00", DurationFormat.formatClock(-10_000L))
        assertEquals(0, DurationFormat.hoursOf(-5_000L))
        assertEquals(0, DurationFormat.minutesOf(-5_000L))
    }

    @Test
    fun `formatCompact renders concise wear complication text`() {
        assertEquals("0m", DurationFormat.formatCompact(0L))
        assertEquals("45m", DurationFormat.formatCompact(45 * 60_000L))
        assertEquals("15h", DurationFormat.formatCompact(15 * 3_600_000L))
        assertEquals("8h42", DurationFormat.formatCompact((8 * 60 + 42) * 60_000L))
    }

    @Test
    fun `formatTimeOfDay respects 24h and 12h clock formats`() {
        val instant = Instant.parse("2026-11-28T22:05:00Z")
        val utc = ZoneId.of("UTC")
        assertEquals("22:05", DurationFormat.formatTimeOfDay(instant, utc, is24Hour = true, locale = Locale.US))
        assertEquals("10:05 PM", DurationFormat.formatTimeOfDay(instant, utc, is24Hour = false, locale = Locale.US))
    }

    @Test
    fun `formatLocalTime respects 24h and 12h clock formats`() {
        assertEquals("08:05", DurationFormat.formatLocalTime(8, 5, is24Hour = true, locale = Locale.US))
        assertEquals("8:05 AM", DurationFormat.formatLocalTime(8, 5, is24Hour = false, locale = Locale.US))
        assertEquals("21:30", DurationFormat.formatLocalTime(21, 30, is24Hour = true, locale = Locale.US))
        assertEquals("9:30 PM", DurationFormat.formatLocalTime(21, 30, is24Hour = false, locale = Locale.US))
    }

    @Test
    fun `formatEstimatedEnd detects same day and next day`() {
        val utc = ZoneId.of("UTC")
        val now = Instant.parse("2026-11-28T10:00:00Z")
        val sameDayEnd = Instant.parse("2026-11-28T23:30:00Z")
        val nextDayEnd = Instant.parse("2026-11-29T01:15:00Z")

        assertEquals(
            EstimatedEndDisplay(formattedTime = "23:30", isNextDay = false),
            DurationFormat.formatEstimatedEnd(sameDayEnd, now, utc, is24Hour = true, locale = Locale.US),
        )
        assertEquals(
            EstimatedEndDisplay(formattedTime = "1:15 AM", isNextDay = true),
            DurationFormat.formatEstimatedEnd(nextDayEnd, now, utc, is24Hour = false, locale = Locale.US),
        )
    }
}
