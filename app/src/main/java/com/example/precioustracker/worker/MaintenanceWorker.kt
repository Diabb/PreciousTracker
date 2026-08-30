package com.example.precioustracker.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.GetTodayProgressUseCase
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

        // 1. Vérification de l'objectif (Goal)
        if (goalPreferences.isGoalNotificationEnabled()) {
            val todayProgress = getTodayProgressUseCase.invokeOnce(now)
            if (todayProgress.isGoalReached) {
                val lastNotifiedDate = goalPreferences.getLastGoalNotifiedDate()
                val todayStr = LocalDate.now().toString()
                if (lastNotifiedDate != todayStr) {
                    goalHelper.showGoalReachedNotification()
                    goalPreferences.setLastGoalNotifiedDate(todayStr)
                }
            }
        }

        // 2. Vérification du rappel de pause (Reminder)
        if (goalPreferences.isReminderNotificationEnabled()) {
            val activeSession = repository.getActiveSession()
            if (activeSession?.status == SessionStatus.PAUSED) {
                val pausedDuration = Duration.between(activeSession.updatedAt, now)
                
                // On notifie si la pause dépasse 2h ET qu'on n'a pas déjà notifié pour CETTE pause
                // (On compare le timestamp de la notification avec le timestamp du début de pause)
                if (pausedDuration.toHours() >= 2) {
                    val lastNotifiedTime = goalPreferences.getLastPauseNotifiedTime()
                    val pauseStartedAt = activeSession.updatedAt.toEpochMilli()
                    
                    if (lastNotifiedTime < pauseStartedAt) {
                        goalHelper.showPauseReminderNotification()
                        goalPreferences.setLastPauseNotifiedTime(now.toEpochMilli())
                    }
                }
            }
        }

        return Result.success()
    }
}
