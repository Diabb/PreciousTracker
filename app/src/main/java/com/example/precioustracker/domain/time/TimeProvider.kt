package com.example.precioustracker.domain.time

import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Interface d'abstraction temporelle permettant de simuler le passage du temps dans les tests.
 */
interface TimeProvider {
    fun now(): Instant
}

@Singleton
class SystemTimeProvider @Inject constructor() : TimeProvider {
    override fun now(): Instant = Instant.now()
}
