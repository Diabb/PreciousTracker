package com.example.precioustracker.domain.usecase

import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.UpdateManager
import com.example.precioustracker.domain.time.TimeProvider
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
    }

    suspend operator fun invoke(start: Instant, end: Instant): Result {
        val now = timeProvider.now()
        
        // 1. Détection automatique du passage à minuit (Point 19 Audit)
        val effectiveEnd = if (end.isBefore(start)) {
            // Si la fin est avant le début, on considère que c'est le lendemain
            end.plus(Duration.ofDays(1))
        } else {
            end
        }

        if (!effectiveEnd.isAfter(start)) return Result.InvalidRange

        // 2. Vérification des chevauchements
        val overlapping = repository.getSessionsOverlapping(start, effectiveEnd).first()
        if (overlapping.isNotEmpty()) return Result.Overlap

        // 3. Insertion et mise à jour
        repository.insertManualSession(start, effectiveEnd, now)
        refreshScheduling()
        updateManager.requestAllUpdates()
        
        return Result.Success
    }
}
