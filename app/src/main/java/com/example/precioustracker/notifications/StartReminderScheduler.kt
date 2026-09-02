package com.example.precioustracker.notifications

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.worker.StartReminderWorker
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Gère la planification du rappel quotidien via WorkManager.
 * Remplace l'AlarmManager pour une meilleure fiabilité et une persistance automatique après boot.
 */
class StartReminderScheduler(private val context: Context) {

    private val goalPreferences = GoalPreferences(context)

    fun schedule() {
        if (!goalPreferences.isStartReminderEnabled()) {
            cancel()
            return
        }

        val delay = computeDelayUntilNextOccurrence(
            goalPreferences.getStartReminderHour(),
            goalPreferences.getStartReminderMinute()
        )

        val request = OneTimeWorkRequestBuilder<StartReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private fun computeDelayUntilNextOccurrence(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(now)) {
                add(Calendar.DATE, 1)
            }
        }
        return target.timeInMillis - now.timeInMillis
    }

    companion object {
        private const val WORK_NAME = "start_reminder_work"
    }
}
