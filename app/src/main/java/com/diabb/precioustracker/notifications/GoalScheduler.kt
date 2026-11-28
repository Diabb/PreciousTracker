package com.diabb.precioustracker.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.diabb.precioustracker.worker.MaintenanceWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Planificateur pour les tâches de fond Wear OS (WorkManager).
 * Gère les notifications d'objectif et les rappels de pause comme un filet de sécurité non-temps-réel.
 */
@Singleton
class GoalScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val workManager = WorkManager.getInstance(context)

    private val criticalConstraints = Constraints.Builder()
        .setRequiresBatteryNotLow(false)
        .setRequiresDeviceIdle(false)
        .build()

    private val maintenanceConstraints = Constraints.Builder()
        .setRequiresBatteryNotLow(true)
        .setRequiresDeviceIdle(false)
        .build()

    fun scheduleMaintenance() {
        val workRequest = PeriodicWorkRequestBuilder<MaintenanceWorker>(1, TimeUnit.HOURS)
            .setConstraints(maintenanceConstraints)
            .build()
        
        workManager.enqueueUniquePeriodicWork(
            WORK_MAINTENANCE_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest,
        )
    }

    fun scheduleGoalReachedCheck(remainingMillis: Long) {
        if (remainingMillis <= 0) {
            triggerImmediateCheck()
            return
        }

        val delay = remainingMillis + CHECK_SAFETY_MARGIN_MS

        val workRequest = OneTimeWorkRequestBuilder<MaintenanceWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setConstraints(criticalConstraints)
            .build()

        workManager.enqueueUniqueWork(WORK_GOAL_CHECK, ExistingWorkPolicy.REPLACE, workRequest)
    }

    fun schedulePauseReminder(delayMillis: Long) {
        if (delayMillis <= 0) {
            triggerImmediateCheck()
            return
        }

        val delay = delayMillis + CHECK_SAFETY_MARGIN_MS

        val workRequest = OneTimeWorkRequestBuilder<MaintenanceWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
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
        workManager.enqueueUniqueWork(WORK_IMMEDIATE_CHECK, ExistingWorkPolicy.REPLACE, workRequest)
    }

    companion object {
        private const val CHECK_SAFETY_MARGIN_MS = 30_000L
        private const val WORK_MAINTENANCE_PERIODIC = "maintenance_periodic"
        private const val WORK_GOAL_CHECK = "goal_check"
        private const val WORK_PAUSE_REMINDER = "pause_reminder"
        private const val WORK_IMMEDIATE_CHECK = "immediate_check"
    }
}
