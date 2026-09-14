package com.diabb.precioustracker.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.PAUSE_WINDOW_HOURS
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.domain.time.TimeProvider
import com.diabb.precioustracker.domain.usecase.GetActiveWearDayProgressUseCase
import com.diabb.precioustracker.notifications.GoalHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber
import java.time.Duration
import java.time.ZoneId

/**
 * Worker unique regroupant les vérifications de fond pour économiser la batterie sur Wear OS.
 * Gère à la fois l'atteinte de l'objectif quotidien et les rappels de pause prolongée.
 */
@HiltWorker
class MaintenanceWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val getActiveWearDayProgressUseCase: GetActiveWearDayProgressUseCase,
    private val repository: TrackingRepository,
    private val goalPreferences: GoalPreferences,
    private val goalHelper: GoalHelper,
    private val updateManager: UpdateManager,
    private val timeProvider: TimeProvider,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val now = timeProvider.now()

            val lastMaintenanceDate = goalPreferences.getLastMaintenanceDate()
            val todayStr = now.atZone(ZoneId.systemDefault()).toLocalDate().toString()

            if (lastMaintenanceDate.isNotEmpty() && lastMaintenanceDate != todayStr) {
                updateManager.requestAllUpdates()
            }
            goalPreferences.setLastMaintenanceDate(todayStr)

            if (goalPreferences.isGoalNotificationEnabled()) {
                val wearDay = getActiveWearDayProgressUseCase.invokeOnce()
                if (wearDay != null && wearDay.isGoalReached) {
                    val wearDayStart = wearDay.startedAt.toEpochMilli()
                    val lastNotifiedStart = goalPreferences.getLastNotifiedWearDayStart()

                    if (wearDayStart != lastNotifiedStart) {
                        if (goalHelper.showGoalReachedNotification()) {
                            goalPreferences.setLastNotifiedWearDayStart(wearDayStart)
                            updateManager.requestAllUpdates()
                        }
                    }
                }
            }

            if (goalPreferences.isReminderNotificationEnabled()) {
                val activeSession = repository.getActiveSession()
                if (activeSession?.status == SessionStatus.PAUSED) {
                    val pausedDuration = Duration.between(activeSession.updatedAt, now)

                    if (pausedDuration.toHours() >= PAUSE_WINDOW_HOURS) {
                        val lastNotifiedSessionId = goalPreferences.getLastPauseNotifiedSessionId()
                        val lastNotifiedTime = goalPreferences.getLastPauseNotifiedTime()
                        val pauseStartedAt = activeSession.updatedAt.toEpochMilli()

                        if (lastNotifiedSessionId != activeSession.id || lastNotifiedTime < pauseStartedAt) {
                            if (goalHelper.showPauseReminderNotification()) {
                                goalPreferences.setLastPauseNotifiedSessionId(activeSession.id)
                                goalPreferences.setLastPauseNotifiedTime(now.toEpochMilli())
                            }
                        }
                    }
                }
            }

            Result.success()
        }.getOrElse { exception ->
            Timber.e(exception, "Error executing MaintenanceWorker")
            Result.retry()
        }
    }
}
