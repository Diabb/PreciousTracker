package com.example.precioustracker.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.notifications.GoalHelper
import com.example.precioustracker.notifications.StartReminderScheduler
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber

/**
 * Worker gérant le rappel quotidien de début de journée.
 * Se replanifie automatiquement pour le lendemain à la fin de son exécution.
 */
@HiltWorker
class StartReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: TrackingRepository,
    private val goalPreferences: GoalPreferences,
    private val goalHelper: GoalHelper,
    private val startReminderScheduler: StartReminderScheduler,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            if (goalPreferences.isStartReminderEnabled()) {
                val activeSession = repository.getActiveSession()
                if (activeSession == null) {
                    goalHelper.showStartReminderNotification()
                }
                startReminderScheduler.schedule()
            }
            Result.success()
        }.getOrElse { exception ->
            Timber.e(exception, "Error executing StartReminderWorker")
            Result.retry()
        }
    }
}
