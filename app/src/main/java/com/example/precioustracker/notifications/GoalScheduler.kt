package com.example.precioustracker.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.precioustracker.worker.MaintenanceWorker
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Planificateur pour les tâches de fond Wear OS (WorkManager).
 * Gère les notifications d'objectif et les rappels de pause comme un filet de sécurité non-temps-réel.
 */
class GoalScheduler(private val context: Context) {

    private val workManager = WorkManager.getInstance(context)

    // Contraintes pour les notifications critiques (prioritaires, pas de limite batterie)
    private val criticalConstraints = Constraints.Builder()
        .setRequiresBatteryNotLow(false) 
        .setRequiresDeviceIdle(false)
        .build()

    // Contraintes pour la maintenance invisible (économise la batterie)
    private val maintenanceConstraints = Constraints.Builder()
        .setRequiresBatteryNotLow(true)
        .setRequiresDeviceIdle(false)
        .build()

    /**
     * Planifie une maintenance périodique horaire pour vérifier l'état général.
     */
    fun scheduleMaintenance() {
        val workRequest = PeriodicWorkRequestBuilder<MaintenanceWorker>(1, TimeUnit.HOURS)
            .setConstraints(maintenanceConstraints)
            .build()
        
        workManager.enqueueUniquePeriodicWork(
            WORK_MAINTENANCE_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    /**
     * Planifie une alerte précise lors de l'atteinte de l'objectif.
     */
    fun scheduleGoalReachedCheck(remainingMillis: Long) {
        if (remainingMillis <= 0) {
            triggerImmediateCheck()
            return
        }

        // Ajout d'une marge de 30s pour garantir que le temps est révolu
        val delay = remainingMillis + 30_000L

        val workRequest = OneTimeWorkRequestBuilder<MaintenanceWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setConstraints(criticalConstraints)
            .build()

        workManager.enqueueUniqueWork(WORK_GOAL_CHECK, ExistingWorkPolicy.REPLACE, workRequest)
    }

    /**
     * Planifie un rappel dans [delayMillis] si l'appareil est resté en pause.
     */
    fun schedulePauseReminder(delayMillis: Long) {
        if (delayMillis <= 0) {
            triggerImmediateCheck()
            return
        }

        val workRequest = OneTimeWorkRequestBuilder<MaintenanceWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setConstraints(criticalConstraints)
            .build()

        workManager.enqueueUniqueWork(WORK_PAUSE_REMINDER, ExistingWorkPolicy.REPLACE, workRequest)
    }

    fun cancelAll() {
        workManager.cancelUniqueWork(WORK_MAINTENANCE_PERIODIC)
        workManager.cancelUniqueWork(WORK_GOAL_CHECK)
        workManager.cancelUniqueWork(WORK_PAUSE_REMINDER)
    }

    fun cancelPauseReminder() = workManager.cancelUniqueWork(WORK_PAUSE_REMINDER)
    fun cancelGoalCheck() = workManager.cancelUniqueWork(WORK_GOAL_CHECK)

    fun triggerImmediateCheck() {
        val workRequest = OneTimeWorkRequestBuilder<MaintenanceWorker>()
            .setConstraints(criticalConstraints)
            .build()
        workManager.enqueueUniqueWork("immediate_check", ExistingWorkPolicy.REPLACE, workRequest)
    }

    companion object {
        private const val WORK_MAINTENANCE_PERIODIC = "maintenance_periodic"
        private const val WORK_GOAL_CHECK = "goal_check"
        private const val WORK_PAUSE_REMINDER = "pause_reminder"
    }
}
