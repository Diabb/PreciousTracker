package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.PAUSE_WINDOW_HOURS
import com.diabb.precioustracker.domain.time.TimeProvider
import com.diabb.precioustracker.notifications.GoalScheduler
import java.time.Duration
import javax.inject.Inject

/**
 * Use Case recalculant l'ensemble des planifications de fond en fonction de l'état courant du suivi.
 *
 * Coordonne trois mécanismes système :
 * - **Maintenance** : replanifie systématiquement la tâche de fond (MaintenanceWorker).
 * - **Objectif** : si une session est active (TRACKING) et l'objectif non atteint, planifie une
 *   vérification différée à l'instant estimé d'atteinte de l'objectif ; sinon annule la vérification.
 * - **Rappel de pause** : si une session est en pause (PAUSED), planifie un rappel pour la fin de
 *   la fenêtre de tolérance de 2 heures ; sinon annule le rappel.
 *
 * Appelé après chaque transition d'état (Start/Pause/Resume/Stop) et par les Workers de fond.
 */
class RefreshSchedulingUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val scheduler: GoalScheduler,
    private val getActiveWearDayProgressUseCase: GetActiveWearDayProgressUseCase,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke() {
        val now = timeProvider.now()
        val activeSession = repository.getActiveSession()

        scheduler.scheduleMaintenance()

        if (activeSession != null && activeSession.status == SessionStatus.TRACKING) {
            val wearDay = getActiveWearDayProgressUseCase.invokeOnce()
            if (wearDay != null && !wearDay.isGoalReached) {
                val remainingMillis = (wearDay.goalDurationMillis - wearDay.effectiveWearMillis).coerceAtLeast(0L)
                if (remainingMillis > 0) {
                    scheduler.scheduleGoalReachedCheck(remainingMillis)
                } else {
                    scheduler.cancelGoalCheck()
                    scheduler.triggerImmediateCheck()
                }
            } else {
                scheduler.cancelGoalCheck()
                if (wearDay?.isGoalReached == true) {
                    scheduler.triggerImmediateCheck()
                }
            }
            scheduler.cancelPauseReminder()
        } else {
            scheduler.cancelGoalCheck()
        }

        val pauseWindowMillis = PAUSE_WINDOW_HOURS * 60 * 60 * 1000L
        if (activeSession != null && activeSession.status == SessionStatus.PAUSED) {
            val elapsedMillis = Duration.between(activeSession.updatedAt, now).toMillis()
            val remainingMillis = (pauseWindowMillis - elapsedMillis).coerceAtLeast(0L)
            scheduler.schedulePauseReminder(remainingMillis)
        } else {
            scheduler.cancelPauseReminder()
        }
    }
}
