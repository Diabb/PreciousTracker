package com.example.precioustracker.domain.usecase

import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.time.TimeProvider
import com.example.precioustracker.notifications.GoalScheduler
import java.time.Duration
import javax.inject.Inject

class RefreshSchedulingUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val scheduler: GoalScheduler,
    private val getActiveWearDayProgressUseCase: GetActiveWearDayProgressUseCase,
    private val timeProvider: TimeProvider
) {
    suspend operator fun invoke() {
        val now = timeProvider.now()
        val activeSession = repository.getActiveSession()
        
        // Gestion Maintenance & Objectif
        scheduler.scheduleMaintenance()
        
        if (activeSession != null && activeSession.status == SessionStatus.TRACKING) {
            val wearDay = getActiveWearDayProgressUseCase.invokeOnce()
            if (wearDay != null && !wearDay.isGoalReached) {
                val remainingMillis = (wearDay.goalDurationMillis - wearDay.effectiveWearMillis).coerceAtLeast(0L)
                if (remainingMillis > 0) {
                    scheduler.scheduleGoalReachedCheck(remainingMillis)
                }
            }
            scheduler.cancelPauseReminder()
        } else {
            scheduler.cancelGoalCheck()
        }

        // Gestion Rappel Pause
        if (activeSession != null && activeSession.status == SessionStatus.PAUSED) {
            val pauseStartedAt = activeSession.updatedAt
            val elapsedMillis = Duration.between(pauseStartedAt, now).toMillis()
            val twoHoursMillis = 2 * 60 * 60 * 1000L
            val remainingMillis = (twoHoursMillis - elapsedMillis).coerceAtLeast(0L)
            
            scheduler.schedulePauseReminder(remainingMillis)
        } else {
            scheduler.cancelPauseReminder()
        }
    }
}
