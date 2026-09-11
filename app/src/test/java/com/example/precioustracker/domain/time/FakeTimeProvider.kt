package com.example.precioustracker.domain.time

import java.time.Instant
import java.time.ZoneId

class FakeTimeProvider(
    private var currentInstant: Instant = Instant.now(),
    private var currentZoneId: ZoneId = ZoneId.systemDefault(),
) : TimeProvider {
    override fun now(): Instant = currentInstant
    override fun zoneId(): ZoneId = currentZoneId

    fun advanceByMillis(millis: Long) {
        currentInstant = currentInstant.plusMillis(millis)
    }

    fun setNow(instant: Instant) {
        currentInstant = instant
    }

    fun setZoneId(zoneId: ZoneId) {
        currentZoneId = zoneId
    }
}
