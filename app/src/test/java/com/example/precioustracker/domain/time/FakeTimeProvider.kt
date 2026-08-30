package com.example.precioustracker.domain.time

import java.time.Instant

class FakeTimeProvider(private var currentInstant: Instant = Instant.now()) : TimeProvider {
    override fun now(): Instant = currentInstant

    fun advanceByMillis(millis: Long) {
        currentInstant = currentInstant.plusMillis(millis)
    }

    fun setNow(instant: Instant) {
        currentInstant = instant
    }
}
