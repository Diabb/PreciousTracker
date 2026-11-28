package com.diabb.precioustracker.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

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
}
