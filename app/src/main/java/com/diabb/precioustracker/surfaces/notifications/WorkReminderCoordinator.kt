package com.diabb.precioustracker.surfaces.notifications

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.ReminderCoordinator
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.WearStatus
import com.diabb.precioustracker.surfaces.worker.GoalReachedWorker
import com.diabb.precioustracker.surfaces.worker.MorningReminderWorker
import com.diabb.precioustracker.surfaces.worker.PauseReminderWorker
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkReminderCoordinator @Inject constructor(
    private val workManager: WorkManager,
    private val timeSource: TimeSource,
    private val notificationDispatcher: NotificationDispatcher,
) : ReminderCoordinator {

    override suspend fun syncSchedules(
        progress: ActiveWearProgress,
        settings: AppSettings,
    ) {
        syncGoalWork(progress, settings)
        syncPauseWork(progress, settings)
        syncMorningWork(settings)
    }

    override fun cancelAll() {
        workManager.cancelUniqueWork(WORK_GOAL)
        workManager.cancelUniqueWork(WORK_PAUSE)
        workManager.cancelUniqueWork(WORK_MORNING)
    }

    override fun dismissActiveAlerts() {
        notificationDispatcher.dismissAll()
    }

    private fun syncGoalWork(progress: ActiveWearProgress, settings: AppSettings) {
        val targetEnd = progress.estimatedGoalEnd
        if (settings.goalNotifEnabled && progress.status == WearStatus.WEARING && targetEnd != null) {
            val delayMs = (targetEnd.toEpochMilli() - timeSource.now().toEpochMilli()).coerceAtLeast(0L)
            val request = OneTimeWorkRequestBuilder<GoalReachedWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()
            workManager.enqueueUniqueWork(WORK_GOAL, ExistingWorkPolicy.REPLACE, request)
        } else {
            workManager.cancelUniqueWork(WORK_GOAL)
        }
    }

    private fun syncPauseWork(progress: ActiveWearProgress, settings: AppSettings) {
        val pausedSince = progress.pausedSince
        if (settings.pauseNotifEnabled && progress.status == WearStatus.PAUSED && pausedSince != null) {
            val triggerAt = pausedSince.plus(Duration.ofHours(PAUSE_REMINDER_HOURS))
            val delayMs = (triggerAt.toEpochMilli() - timeSource.now().toEpochMilli()).coerceAtLeast(0L)
            val request = OneTimeWorkRequestBuilder<PauseReminderWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()
            workManager.enqueueUniqueWork(WORK_PAUSE, ExistingWorkPolicy.REPLACE, request)
        } else {
            workManager.cancelUniqueWork(WORK_PAUSE)
        }
    }

    private fun syncMorningWork(settings: AppSettings) {
        if (!settings.morningNotifEnabled) {
            workManager.cancelUniqueWork(WORK_MORNING)
            return
        }
        val nowZoned = ZonedDateTime.ofInstant(timeSource.now(), timeSource.zoneId())
        var next = nowZoned.withHour(settings.morningHour).withMinute(settings.morningMinute).withSecond(0).withNano(0)
        if (!next.isAfter(nowZoned)) {
            next = next.plusDays(1)
        }
        val delayMs = Duration.between(nowZoned, next).toMillis().coerceAtLeast(MIN_MORNING_DELAY_MS)
        val request = OneTimeWorkRequestBuilder<MorningReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork(WORK_MORNING, ExistingWorkPolicy.REPLACE, request)
    }

    companion object {
        const val WORK_GOAL = "precious_goal_reached"
        const val WORK_PAUSE = "precious_pause_reminder"
        const val WORK_MORNING = "precious_morning_reminder"
        private const val PAUSE_REMINDER_HOURS = 2L
        private const val MIN_MORNING_DELAY_MS = 60_000L
    }
}
