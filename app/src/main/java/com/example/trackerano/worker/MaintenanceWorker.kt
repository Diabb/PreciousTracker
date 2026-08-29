package com.example.trackerano.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.trackerano.data.GoalPreferences
import com.example.trackerano.data.SessionStatus
import com.example.trackerano.data.TrackingRepository
import com.example.trackerano.domain.GetTodayProgressUseCase
import com.example.trackerano.notifications.GoalHelper
import com.example.trackerano.notifications.GoalScheduler
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration
import java.time.Instant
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
    private val goalPreferences: GoalPreferences
) : CoroutineWorker(context, params) {

    /**
     * Exécute les tâches de vérification.
     * 1. Calcule la progression actuelle pour envoyer une notification si l'objectif est atteint.
     * 2. Vérifie si une session est en pause depuis plus de 2 heures pour envoyer un rappel.
     */
    override suspend fun doWork(): Result {
        val now = Instant.now()
        val goalHelper = GoalHelper(applicationContext)

        // 1. Vérification de l'objectif (Goal)
        if (goalPreferences.isGoalNotificationEnabled()) {
            val todayProgress = getTodayProgressUseCase.invokeOnce(now)
            if (todayProgress.isGoalReached) {
                checkAndShowGoalNotification(goalHelper)
            }
        }

        // 2. Vérification du rappel de pause (Reminder)
        if (goalPreferences.isReminderNotificationEnabled()) {
            val activeSession = repository.getActiveSession()
            if (activeSession?.status == SessionStatus.PAUSED) {
                val pausedDuration = Duration.between(activeSession.updatedAt, now)
                if (pausedDuration.toHours() >= 2) {
                    goalHelper.showPauseReminderNotification()
                }
            }
        }

        return Result.success()
    }

    /**
     * Affiche la notification d'objectif atteint si cela n'a pas déjà été fait aujourd'hui.
     * Utilise les SharedPreferences pour stocker la date de la dernière notification.
     */
    private fun checkAndShowGoalNotification(goalHelper: GoalHelper) {
        val prefs = applicationContext.getSharedPreferences("tracker_prefs", Context.MODE_PRIVATE)
        val lastNotifiedDate = prefs.getString("last_goal_notified_date", "")
        val todayStr = LocalDate.now().toString()

        if (lastNotifiedDate != todayStr) {
            goalHelper.createNotificationChannel()
            goalHelper.showGoalReachedNotification()
            
            prefs.edit().putString("last_goal_notified_date", todayStr).apply()
        }
    }
}
