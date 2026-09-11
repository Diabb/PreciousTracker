package com.example.precioustracker.domain.time

import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Interface d'abstraction temporelle et de fuseau horaire permettant de simuler le passage du temps dans les tests.
 */
interface TimeProvider {
    fun now(): Instant
    fun zoneId(): ZoneId = ZoneId.systemDefault()
}

@Singleton
class SystemTimeProvider @Inject constructor() : TimeProvider {
    override fun now(): Instant = Instant.now()
    override fun zoneId(): ZoneId = ZoneId.systemDefault()
}
