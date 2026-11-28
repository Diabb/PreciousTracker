package com.diabb.precioustracker

import com.diabb.precioustracker.core.domain.TimeSource
import java.time.Instant
import java.time.ZoneId

class FakeTimeSource(
    var current: Instant = Instant.parse("2026-11-28T08:00:00Z"),
    var zone: ZoneId = ZoneId.of("UTC"),
) : TimeSource {
    override fun now(): Instant = current
    override fun zoneId(): ZoneId = zone

    fun advanceHours(hours: Long) {
        current = current.plusSeconds(hours * 3600L)
    }

    fun advanceMinutes(minutes: Long) {
        current = current.plusSeconds(minutes * 60L)
    }
}
