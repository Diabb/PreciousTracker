package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.UpdateManager
import javax.inject.Inject

/**
 * Use Case gérant la suppression d'une session spécifique.
 * Coordonne la mise à jour de la base de données, la replanification et les widgets.
 */
class DeleteSessionUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val refreshScheduling: RefreshSchedulingUseCase,
    private val updateManager: UpdateManager
) {
    suspend operator fun invoke(sessionId: Long) {
        repository.deleteSession(sessionId)
        refreshScheduling()
        updateManager.requestAllUpdates()
    }
}
