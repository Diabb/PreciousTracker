package com.example.trackerano.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.trackerano.data.AppDatabase
import com.example.trackerano.data.GoalPreferences
import com.example.trackerano.data.SessionStatus
import com.example.trackerano.data.TrackingRepository
import com.example.trackerano.notifications.GoalHelper
import java.time.Duration
import java.time.Instant

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val goalPreferences = GoalPreferences(applicationContext)
        if (!goalPreferences.isReminderNotificationEnabled()) return Result.success()

        val repository = TrackingRepository(AppDatabase.getDatabase(applicationContext).trackingDao())
        val activeSession = repository.getActiveSession()
        
        if (activeSession?.status == SessionStatus.PAUSED) {
            val pausedDuration = Duration.between(activeSession.updatedAt, Instant.now())
            if (pausedDuration.toHours() >= 2) {
                // Notifier l'utilisateur
                val goalHelper = GoalHelper(applicationContext)
                goalHelper.showPauseReminderNotification()
            }
        }
        
        return Result.success()
    }
}
