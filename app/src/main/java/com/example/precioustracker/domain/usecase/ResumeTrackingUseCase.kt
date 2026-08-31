package com.example.precioustracker.domain.usecase

import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.UpdateManager
import com.example.precioustracker.domain.time.TimeProvider
import javax.inject.Inject

/**
 * Use Case gérant la reprise d'une session de suivi actuellement en pause.
 * Ajoute un nouveau segment temporel à la session existante.
 */
class ResumeTrackingUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val updateManager: UpdateManager,
    private val refreshScheduling: RefreshSchedulingUseCase,
    private val timeProvider: TimeProvider
) {
    suspend operator fun invoke(sessionId: Long) {
        repository.resumeSession(sessionId, timeProvider.now())
        refreshScheduling()
        updateManager.requestAllUpdates()
    }
}
