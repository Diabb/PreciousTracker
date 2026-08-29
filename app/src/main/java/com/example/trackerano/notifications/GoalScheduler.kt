package com.example.trackerano.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.trackerano.worker.MaintenanceWorker
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Planificateur optimisé pour Wear OS.
 * Regroupe les tâches de fond dans [MaintenanceWorker] et utilise des déclencheurs
 * événementiels (OneTimeWork) basés sur des calculs de temps restant plutôt que du polling intensif.
 * 
 * Cette approche préserve drastiquement l'autonomie de la montre en limitant les réveils du CPU.
 */
class GoalScheduler(private val context: Context) {

    private val workManager = WorkManager.getInstance(context)

    // Contraintes strictes pour préserver la batterie sur Wear OS
    private val constraints = Constraints.Builder()
        .setRequiresBatteryNotLow(true) // Évite de vider les derniers pourcentages de batterie
        .setRequiresDeviceIdle(false)   // On veut quand même l'alerte si porté mais actif
        .build()

    /**
     * Planifie une maintenance périodique de filet de sécurité (toutes les heures).
     * Garantit que même si un OneTimeWork est manqué, l'état sera vérifié au moins une fois par heure.
     */
    fun scheduleMaintenance() {
        val workRequest = PeriodicWorkRequestBuilder<MaintenanceWorker>(1, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        
        workManager.enqueueUniquePeriodicWork(
            WORK_MAINTENANCE_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    /**
     * Planifie une vérification précise de l'objectif.
     * Le travail est enfilé avec un délai correspondant exactement au temps restant pour atteindre l'objectif.
     * 
     * @param remainingMillis Temps en millisecondes avant d'atteindre le but quotidien.
     */
    fun scheduleGoalReachedCheck(remainingMillis: Long) {
        if (remainingMillis <= 0) {
            triggerImmediateCheck()
            return
        }

        // On ajoute une petite marge de 30s pour garantir que le temps est révolu lors du check
        val delay = remainingMillis + 30_000L

        val workRequest = OneTimeWorkRequestBuilder<MaintenanceWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniqueWork(
            WORK_GOAL_PRECISE,
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }

    /**
     * Planifie un rappel dans 2 heures pour inciter l'utilisateur à remettre son dispositif 
     * si celui-ci est resté en pause trop longtemps.
     */
    fun schedulePauseReminder() {
        val workRequest = OneTimeWorkRequestBuilder<MaintenanceWorker>()
            .setInitialDelay(2, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniqueWork(
            WORK_PAUSE_REMINDER,
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }

    /**
     * Annule toutes les tâches de fond liées au suivi (Objectif et Rappels).
     */
    fun cancelAll() {
        workManager.cancelUniqueWork(WORK_MAINTENANCE_PERIODIC)
        workManager.cancelUniqueWork(WORK_GOAL_PRECISE)
        workManager.cancelUniqueWork(WORK_PAUSE_REMINDER)
    }

    /**
     * Annule spécifiquement le rappel de pause.
     */
    fun cancelPauseReminder() {
        workManager.cancelUniqueWork(WORK_PAUSE_REMINDER)
    }

    /**
     * Annule spécifiquement la vérification d'objectif.
     */
    fun cancelGoalCheck() {
        workManager.cancelUniqueWork(WORK_GOAL_PRECISE)
    }

    /**
     * Déclenche une vérification immédiate des conditions (Objectif/Pause).
     */
    fun triggerImmediateCheck() {
        val workRequest = OneTimeWorkRequestBuilder<MaintenanceWorker>()
            .setConstraints(constraints)
            .build()
        
        workManager.enqueueUniqueWork(
            "immediate_check",
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }

    companion object {
        private const val WORK_MAINTENANCE_PERIODIC = "maintenance_periodic"
        private const val WORK_GOAL_PRECISE = "goal_precise"
        private const val WORK_PAUSE_REMINDER = "pause_reminder"
    }
}
