package com.diabb.precioustracker.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatterTest {

    @Test
    fun formatHoursMinutes_zero_returns_zeros() {
        assertEquals("00:00", DurationFormatter.formatHoursMinutes(0L))
    }

    @Test
    fun formatHoursMinutes_exactlyOneHour() {
        assertEquals("01:00", DurationFormatter.formatHoursMinutes(3_600_000L))
    }

    @Test
    fun formatHoursMinutes_hoursAndMinutes() {
        assertEquals("08:32", DurationFormatter.formatHoursMinutes((8 * 3600 + 32 * 60) * 1000L))
    }

    @Test
    fun formatHoursMinutes_moreThan24Hours() {
        assertEquals("25:30", DurationFormatter.formatHoursMinutes((25 * 3600 + 30 * 60) * 1000L))
    }

    @Test
    fun formatVerbose_zero_returns_zeros() {
        assertEquals("0h 0m", DurationFormatter.formatVerbose(0L))
    }

    @Test
    fun formatVerbose_hoursAndMinutes() {
        assertEquals("8h 32m", DurationFormatter.formatVerbose((8 * 3600 + 32 * 60) * 1000L))
    }

    @Test
    fun formatVerbose_onlyMinutes() {
        assertEquals("0h 45m", DurationFormatter.formatVerbose(45 * 60 * 1000L))
    }

    @Test
    fun formatMinutesOnly_zero() {
        assertEquals("0 minutes", DurationFormatter.formatMinutesOnly(0L))
    }

    @Test
    fun formatMinutesOnly_nonZero() {
        assertEquals("90 minutes", DurationFormatter.formatMinutesOnly(90 * 60 * 1000L))
    }
}
