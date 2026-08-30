package com.example.precioustracker.domain.usecase

import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.UpdateManager
import kotlinx.coroutines.flow.first
import java.time.Instant
import javax.inject.Inject

/**
 * Use Case permettant d'ajouter manuellement une session de suivi passée.
 * Vérifie l'absence de chevauchement avec des sessions existantes.
 */
class AddManualSessionUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val refreshScheduling: RefreshSchedulingUseCase,
    private val updateManager: UpdateManager
) {
    sealed class Result {
        object Success : Result()
        object InvalidRange : Result()
        object Overlap : Result()
    }

    suspend operator fun invoke(start: Instant, end: Instant): Result {
        // 1. Validation de la plage temporelle
        if (end <= start) return Result.InvalidRange

        // 2. Vérification des chevauchements
        // On récupère toutes les sessions qui intersectent cette plage [start, end]
        val overlapping = repository.getSessionsOverlapping(start, end).first()
        if (overlapping.isNotEmpty()) return Result.Overlap

        // 3. Insertion et mise à jour
        repository.insertManualSession(start, end)
        refreshScheduling()
        updateManager.requestAllUpdates()
        
        return Result.Success
    }
}
