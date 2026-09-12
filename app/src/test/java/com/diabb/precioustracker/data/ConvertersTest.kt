package com.diabb.precioustracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ConvertersTest {

    private val converters = Converters()

    @Test
    fun fromTimestamp_null_returnsNull() {
        assertNull(converters.fromTimestamp(null))
    }

    @Test
    fun fromTimestamp_validValue_returnsInstant() {
        val instant = Instant.ofEpochMilli(1_700_000_000_000L)
        assertEquals(instant, converters.fromTimestamp(1_700_000_000_000L))
    }

    @Test
    fun dateToTimestamp_null_returnsNull() {
        assertNull(converters.dateToTimestamp(null))
    }

    @Test
    fun dateToTimestamp_validInstant_returnsMillis() {
        val instant = Instant.ofEpochMilli(1_700_000_000_000L)
        assertEquals(1_700_000_000_000L, converters.dateToTimestamp(instant))
    }

    @Test
    fun roundTrip_instant_preservesValue() {
        val original = Instant.parse("2026-08-25T08:00:00Z")
        val stored = converters.dateToTimestamp(original)
        val restored = converters.fromTimestamp(stored)
        assertEquals(original, restored)
    }

    @Test
    fun fromStatus_trackingString_returnsTracking() {
        assertEquals(SessionStatus.TRACKING, converters.fromStatus("TRACKING"))
    }

    @Test
    fun fromStatus_pausedString_returnsPaused() {
        assertEquals(SessionStatus.PAUSED, converters.fromStatus("PAUSED"))
    }

    @Test
    fun fromStatus_completedString_returnsCompleted() {
        assertEquals(SessionStatus.COMPLETED, converters.fromStatus("COMPLETED"))
    }

    @Test
    fun statusToString_tracking_returnsTrackingName() {
        assertEquals("TRACKING", converters.statusToString(SessionStatus.TRACKING))
    }

    @Test
    fun statusToString_paused_returnsPausedName() {
        assertEquals("PAUSED", converters.statusToString(SessionStatus.PAUSED))
    }

    @Test
    fun roundTrip_status_preservesValue() {
        for (status in SessionStatus.entries) {
            val stored = converters.statusToString(status)
            val restored = converters.fromStatus(stored)
            assertEquals(status, restored)
        }
    }
}
