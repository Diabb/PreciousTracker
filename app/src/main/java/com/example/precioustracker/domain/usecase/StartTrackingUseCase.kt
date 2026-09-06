package com.example.precioustracker.domain.usecase

import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.UpdateManager
import com.example.precioustracker.domain.time.TimeProvider
import javax.inject.Inject

/**
 * Use Case déclenchant le début d'une nouvelle session de suivi.
 */
class StartTrackingUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val goalPreferences: GoalPreferences,
    private val updateManager: UpdateManager,
    private val refreshScheduling: RefreshSchedulingUseCase,
    private val timeProvider: TimeProvider
) {
    suspend operator fun invoke() {
        val goalDurationMillis = goalPreferences.getGoalHours() * 3600 * 1000L
        repository.startNewSession(timeProvider.now(), goalDurationMillis)
        refreshScheduling()
        updateManager.requestAllUpdates()
    }
}
