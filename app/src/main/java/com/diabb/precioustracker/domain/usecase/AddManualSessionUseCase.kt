package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.domain.time.TimeProvider
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/**
 * Use Case permettant d'ajouter manuellement une session de suivi passée.
 * Vérifie l'absence de chevauchement avec des sessions existantes.
 */
class AddManualSessionUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val refreshScheduling: RefreshSchedulingUseCase,
    private val updateManager: UpdateManager,
    private val timeProvider: TimeProvider,
) {
    sealed class Result {
        object Success : Result()
        object Overlap : Result()
        object InvalidRange : Result()
        object FutureEnd : Result()
    }

    suspend operator fun invoke(start: Instant, end: Instant): Result {
        val now = timeProvider.now()

        val effectiveEnd = if (end.isBefore(start)) {
            end.plus(Duration.ofDays(1))
        } else {
            end
        }

        // Une session manuelle est un rattrapage du passé : la fin doit être
        // comprise entre le début et maintenant.
        val validation = when {
            !effectiveEnd.isAfter(start) -> Result.InvalidRange
            effectiveEnd.isAfter(now) -> Result.FutureEnd
            else -> null
        }
        if (validation != null) return validation

        val overlapping = repository.getSessionsOverlapping(start, effectiveEnd).first()
        if (overlapping.isNotEmpty()) return Result.Overlap

        repository.insertManualSession(start, effectiveEnd, now)
        refreshScheduling()
        updateManager.requestAllUpdates()

        return Result.Success
    }
}
