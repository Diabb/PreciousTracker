package com.example.trackerano.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.wear.tiles.TileService
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.trackerano.worker.GoalWorker
import com.example.trackerano.worker.ReminderWorker
import java.util.concurrent.TimeUnit

class GoalScheduler(private val context: Context) {
    private val constraints = Constraints.Builder()
        .setRequiresBatteryNotLow(true)
        .build()

    fun scheduleGoalCheck() {
        val workRequest = PeriodicWorkRequestBuilder<GoalWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "goal_check",
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    fun cancelGoalCheck() {
        WorkManager.getInstance(context).cancelUniqueWork("goal_check")
    }

    fun schedulePauseReminder() {
        val workRequest = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "pause_reminder",
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    fun cancelPauseReminder() {
        WorkManager.getInstance(context).cancelUniqueWork("pause_reminder")
    }

    fun triggerOneOffCheck() {
        val workRequest = OneTimeWorkRequestBuilder<GoalWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "goal_check_one_off",
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }
}
