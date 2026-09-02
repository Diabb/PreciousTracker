package com.example.precioustracker.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.GetTodayProgressUseCase
import com.example.precioustracker.domain.UpdateManager
import com.example.precioustracker.domain.time.TimeProvider
import com.example.precioustracker.notifications.GoalHelper
import com.example.precioustracker.notifications.GoalScheduler
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration
import java.time.LocalDate

/**
 * Worker unique regroupant les vérifications de fond pour économiser la batterie sur Wear OS.
 * Gère à la fois l'atteinte de l'objectif quotidien et les rappels de pause prolongée.
 * 
 * Ce worker est déclenché par [GoalScheduler] soit de manière périodique (sécurité),
 * soit via un délai calculé précisément pour correspondre à l'atteinte de l'objectif.
 */
@HiltWorker
class MaintenanceWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val getTodayProgressUseCase: GetTodayProgressUseCase,
    private val repository: TrackingRepository,
    private val goalPreferences: GoalPreferences,
    private val updateManager: UpdateManager,
    private val timeProvider: TimeProvider
) : CoroutineWorker(context, params) {

    /**
     * Exécute les tâches de vérification.
     * 1. Calcule la progression actuelle pour envoyer une notification si l'objectif est atteint.
     * 2. Vérifie si une session est en pause depuis plus de 2 heures pour envoyer un rappel.
     */
    override suspend fun doWork(): Result {
        val now = timeProvider.now()
        val goalHelper = GoalHelper(applicationContext)

        val lastMaintenanceDate = goalPreferences.getLastMaintenanceDate()
        val todayStr = now.atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()

        // 0. Détection du passage à minuit (Biais Point 4)
        // Si le worker tourne et que la date a changé depuis la dernière exécution, on force un rafraîchissement
        if (lastMaintenanceDate.isNotEmpty() && lastMaintenanceDate != todayStr) {
            updateManager.requestAllUpdates()
        }
        goalPreferences.setLastMaintenanceDate(todayStr)

        if (goalPreferences.isGoalNotificationEnabled()) {
            val todayProgress = getTodayProgressUseCase.invokeOnce(now)
            if (todayProgress.isGoalReached) {
                val lastNotifiedDate = goalPreferences.getLastGoalNotifiedDate()
                if (lastNotifiedDate != todayStr) {
                    if (goalHelper.showGoalReachedNotification()) {
                        goalPreferences.setLastGoalNotifiedDate(todayStr)
                        // On force la mise à jour des widgets pour afficher l'état "Objectif atteint"
                        updateManager.requestAllUpdates()
                    }
                }
            }
        }

        if (goalPreferences.isReminderNotificationEnabled()) {
            val activeSession = repository.getActiveSession()
            if (activeSession?.status == SessionStatus.PAUSED) {
                val pausedDuration = java.time.Duration.between(activeSession.updatedAt, now)
                
                if (pausedDuration.toHours() >= 2) {
                    val lastNotifiedSessionId = goalPreferences.getLastPauseNotifiedSessionId()
                    val lastNotifiedTime = goalPreferences.getLastPauseNotifiedTime()
                    val pauseStartedAt = activeSession.updatedAt.toEpochMilli()
                    
                    if (lastNotifiedSessionId != activeSession.id || lastNotifiedTime < pauseStartedAt) {
                        if (goalHelper.showPauseReminderNotification()) {
                            goalPreferences.setLastPauseNotifiedSessionId(activeSession.id)
                            goalPreferences.setLastPauseNotifiedTime(now.toEpochMilli())
                        }
                    }
                }
            }
        }

        return Result.success()
    }
}
