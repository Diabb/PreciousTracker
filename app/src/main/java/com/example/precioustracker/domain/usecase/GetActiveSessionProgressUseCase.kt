package com.example.precioustracker.domain.usecase

import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.SessionProgressCalculator
import com.example.precioustracker.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.Instant
import javax.inject.Inject

/**
 * UseCase retournant la progression réactive de la session active.
 */
class GetActiveSessionProgressUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val calculator: SessionProgressCalculator,
    private val timeProvider: TimeProvider,
) {
    fun observe(tick: Flow<Instant>): Flow<SessionProgressCalculator.SessionProgress?> =
        repository.getActiveSessionWithSegments().combine(tick) { session, now ->
            session?.let { calculator.calculate(it, now) }
        }

    suspend fun invokeOnce(): SessionProgressCalculator.SessionProgress? {
        val session = repository.getActiveSessionWithSegments().first() ?: return null
        return calculator.calculate(session, timeProvider.now())
    }
}
