package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.SpermTestDao
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.notifications.GoalScheduler
import javax.inject.Inject

/**
 * Use Case gérant la suppression intégrale des données de l'application.
 * Coordonne la purge du repository, des résultats médicaux, de l'état de suivi et l'annulation des tâches système.
 */
class ClearAllDataUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val spermTestDao: SpermTestDao,
    private val goalPreferences: GoalPreferences,
    private val scheduler: GoalScheduler,
    private val updateManager: UpdateManager,
) {
    suspend operator fun invoke() {
        scheduler.cancelAll()
        repository.clearAllData()
        spermTestDao.deleteAll()
        goalPreferences.clearTrackingState()
        updateManager.requestAllUpdates()
    }
}
