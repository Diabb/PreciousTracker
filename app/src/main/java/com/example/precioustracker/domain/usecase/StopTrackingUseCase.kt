package com.example.precioustracker.domain.usecase

import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.UpdateManager
import com.example.precioustracker.domain.time.TimeProvider
import com.example.precioustracker.notifications.GoalScheduler
import javax.inject.Inject

class StopTrackingUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val scheduler: GoalScheduler,
    private val updateManager: UpdateManager,
    private val timeProvider: TimeProvider
) {
    suspend operator fun invoke(sessionId: Long) {
        repository.stopSession(sessionId, timeProvider.now())
        scheduler.triggerImmediateCheck()
        scheduler.cancelGoalCheck()
        scheduler.cancelPauseReminder()
        updateManager.requestAllUpdates()
    }
}
