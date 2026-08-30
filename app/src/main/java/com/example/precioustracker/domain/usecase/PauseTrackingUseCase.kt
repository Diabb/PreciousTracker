package com.example.precioustracker.domain.usecase

import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.UpdateManager
import com.example.precioustracker.domain.time.TimeProvider
import javax.inject.Inject

/**
 * Use Case mettant en pause une session de suivi active.
 */
class PauseTrackingUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val updateManager: UpdateManager,
    private val refreshScheduling: RefreshSchedulingUseCase,
    private val timeProvider: TimeProvider
) {
    suspend operator fun invoke(sessionId: Long) {
        repository.pauseSession(sessionId, timeProvider.now())
        refreshScheduling()
        updateManager.requestAllUpdates()
    }
}
