package com.example.trackerano.domain

import com.example.trackerano.data.TrackingRepository
import com.example.trackerano.notifications.GoalScheduler
import java.time.Instant

/**
 * Orchestrateur central du suivi.
 * Gère les transitions d'état (Démarrer, Pause, Reprendre, Arrêter) en coordonnant
 * le repository de données, la planification des tâches de fond et la mise à jour des interfaces.
 */
class TrackingEngine(
    private val repository: TrackingRepository,
    val scheduler: GoalScheduler? = null,
    private val updateManager: UpdateManager? = null,
    private val getTodayProgressUseCase: GetTodayProgressUseCase? = null
) {
    /**
     * Démarre une nouvelle session de suivi.
     * Enregistre le timestamp actuel, planifie les vérifications d'objectif et notifie les interfaces.
     */
    suspend fun start() {
        repository.startNewSession(Instant.now())
        scheduleGoalCheck()
        scheduler?.cancelPauseReminder()
        updateManager?.requestAllUpdates()
    }

    /**
     * Met en pause la session active identifiée par [sessionId].
     * Arrête le suivi du temps, planifie un rappel de pause et notifie les interfaces.
     */
    suspend fun pause(sessionId: Long) {
        repository.pauseSession(sessionId, Instant.now())
        scheduler?.cancelGoalCheck()
        scheduler?.schedulePauseReminder()
        updateManager?.requestAllUpdates()
    }

    /**
     * Reprend une session en pause identifiée par [sessionId].
     * Relance le suivi du temps et réinitialise les planifications de fond.
     */
    suspend fun resume(sessionId: Long) {
        repository.resumeSession(sessionId, Instant.now())
        scheduleGoalCheck()
        scheduler?.cancelPauseReminder()
        updateManager?.requestAllUpdates()
    }

    /**
     * Arrête définitivement la session active identifiée par [sessionId].
     * Clôture le dernier segment et annule toutes les tâches de fond.
     */
    suspend fun stop(sessionId: Long) {
        repository.stopSession(sessionId, Instant.now())
        scheduler?.triggerImmediateCheck()
        scheduler?.cancelGoalCheck()
        scheduler?.cancelPauseReminder()
        updateManager?.requestAllUpdates()
    }

    /**
     * Supprime toutes les données de suivi de la base de données et réinitialise le cache.
     */
    suspend fun clearAll() {
        ProgressCache.invalidate()
        scheduler?.cancelAll()
        repository.clearAllData()
        updateManager?.requestAllUpdates()
    }

    /**
     * Calcule le temps restant avant l'objectif et planifie une tâche de fond précise.
     */
    private suspend fun scheduleGoalCheck() {
        val s = scheduler ?: return
        s.scheduleMaintenance()
        
        getTodayProgressUseCase?.let { useCase ->
            val progress = useCase.invokeOnce()
            if (!progress.isGoalReached) {
                val dailyGoalMillis = useCase.getGoalCalculator().dailyGoalMillis
                val remainingMillis = dailyGoalMillis - progress.totalMillis
                if (remainingMillis > 0) {
                    s.scheduleGoalReachedCheck(remainingMillis)
                }
            }
        }
    }
}
