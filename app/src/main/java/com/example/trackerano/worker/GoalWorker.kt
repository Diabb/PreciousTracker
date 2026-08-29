package com.example.trackerano.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.trackerano.data.GoalPreferences
import com.example.trackerano.data.trackingRepository
import com.example.trackerano.domain.GetTodayProgressUseCase
import com.example.trackerano.notifications.GoalHelper
import java.time.Instant
import java.time.LocalDate

class GoalWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repository = applicationContext.trackingRepository()
        val goalPreferences = GoalPreferences(applicationContext)
        val getTodayProgressUseCase = GetTodayProgressUseCase(repository, goalPreferences)
        
        val now = Instant.now()
        val todayProgress = getTodayProgressUseCase.invokeOnce(now)
        
        if (todayProgress.isGoalReached && goalPreferences.isGoalNotificationEnabled()) {
            val prefs = applicationContext.getSharedPreferences("tracker_prefs", Context.MODE_PRIVATE)
            val lastNotifiedDate = prefs.getString("last_goal_notified_date", "")
            val todayStr = LocalDate.now().toString()
            
            if (lastNotifiedDate != todayStr) {
                val goalHelper = GoalHelper(applicationContext)
                goalHelper.createNotificationChannel()
                goalHelper.showGoalReachedNotification()
                
                prefs.edit().putString("last_goal_notified_date", todayStr).apply()
            }
        }
        
        return Result.success()
    }
}
