package com.example.precioustracker.domain.usecase

import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.TrackingRepository
import javax.inject.Inject

/**
 * Use Case gérant la bascule d'état du suivi (Start/Pause/Resume).
 * Centralise la logique décisionnelle pour éviter les doublons dans l'UI et les Tiles.
 */
class ToggleTrackingUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val startTracking: StartTrackingUseCase,
    private val pauseTracking: PauseTrackingUseCase,
    private val resumeTracking: ResumeTrackingUseCase
) {
    suspend operator fun invoke() {
        val activeSession = repository.getActiveSession()
        if (activeSession == null) {
            startTracking()
        } else {
            when (activeSession.status) {
                SessionStatus.TRACKING -> pauseTracking(activeSession.id)
                SessionStatus.PAUSED -> resumeTracking(activeSession.id)
                else -> { /* Ne rien faire pour les sessions complétées */ }
            }
        }
    }
}
