package com.example.precioustracker.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.domain.GetTodayProgressUseCase
import com.example.precioustracker.domain.time.TimeProvider
import com.example.precioustracker.notifications.EndOfDayReminderScheduler
import com.example.precioustracker.notifications.GoalHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Worker gérant le rappel de fin de journée (22h) si aucun suivi n'a été enregistré.
 * Se replanifie automatiquement pour le lendemain à la fin de son exécution.
 */
@HiltWorker
class EndOfDayReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val getTodayProgressUseCase: GetTodayProgressUseCase,
    private val goalPreferences: GoalPreferences,
    private val goalHelper: GoalHelper,
    private val endOfDayReminderScheduler: EndOfDayReminderScheduler,
    private val timeProvider: TimeProvider
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (goalPreferences.isEndOfDayReminderEnabled() && goalPreferences.isGoalTrackingActive()) {
            val progress = getTodayProgressUseCase.invokeOnce(timeProvider.now())
            if (progress.totalMillis == 0L) {
                goalHelper.showEndOfDayReminderNotification()
            }
        }
        endOfDayReminderScheduler.schedule()
        return Result.success()
    }
}
