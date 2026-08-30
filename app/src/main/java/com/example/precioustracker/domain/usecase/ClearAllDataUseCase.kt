package com.example.precioustracker.domain.usecase

import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.UpdateManager
import com.example.precioustracker.notifications.GoalScheduler
import javax.inject.Inject

/**
 * Use Case gérant la suppression intégrale des données de l'application.
 * Coordonne la purge du repository et l'annulation des tâches système.
 */
class ClearAllDataUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val scheduler: GoalScheduler,
    private val updateManager: UpdateManager
) {
    suspend operator fun invoke() {
        scheduler.cancelAll()
        repository.clearAllData()
        updateManager.requestAllUpdates()
    }
}
