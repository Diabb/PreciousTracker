package com.diabb.precioustracker.surfaces.notifications

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.ReminderCoordinator
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.WearStatus
import com.diabb.precioustracker.surfaces.worker.EveningNoWearReminderWorker
import com.diabb.precioustracker.surfaces.worker.GoalReachedWorker
import com.diabb.precioustracker.surfaces.worker.MorningReminderWorker
import com.diabb.precioustracker.surfaces.worker.PauseReminderWorker
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private sealed interface ScheduledKey {
    data object Disabled : ScheduledKey
    data class Active(val triggerAt: Instant, val zoneId: ZoneId? = null) : ScheduledKey
}

@Singleton
class WorkReminderCoordinator @Inject constructor(
    private val workManager: WorkManager,
    private val timeSource: TimeSource,
    private val notificationDispatcher: NotificationDispatcher,
) : ReminderCoordinator {
    private val cacheLock = Any()
    private var lastGoalKey: ScheduledKey? = null
    private var lastPauseKey: ScheduledKey? = null
    private var lastMorningKey: ScheduledKey? = null
    private var lastEveningKey: ScheduledKey? = null

    override suspend fun syncSchedules(progress: ActiveWearProgress, settings: AppSettings, minDailyLeadSeconds: Long) {
        synchronized(cacheLock) {
            syncGoalWork(progress)
            syncPauseWork(progress, settings)
            syncMorningWork(settings, minDailyLeadSeconds)
            syncEveningWork(settings, minDailyLeadSeconds)
        }
    }

    override fun invalidateSchedules() {
        synchronized(cacheLock) {
            lastGoalKey = null
            lastPauseKey = null
            lastMorningKey = null
            lastEveningKey = null
        }
    }

    override fun cancelAll() {
        synchronized(cacheLock) {
            lastGoalKey = null
            lastPauseKey = null
            lastMorningKey = null
            lastEveningKey = null
            workManager.cancelUniqueWork(WORK_GOAL)
            workManager.cancelUniqueWork(WORK_PAUSE)
            workManager.cancelUniqueWork(WORK_MORNING)
            workManager.cancelUniqueWork(WORK_EVENING)
            notificationDispatcher.dismissAll()
        }
    }

    override fun dismissActiveAlerts() {
        notificationDispatcher.dismissAll()
    }

    private fun syncGoalWork(progress: ActiveWearProgress) {
        // Schedule even when goal notifications are disabled so GoalReachedWorker flips Tile/Complication to gold.
        val targetEnd = progress.estimatedGoalEnd
        val desired = if (progress.status == WearStatus.WEARING && !progress.isGoalReached && targetEnd != null) {
            ScheduledKey.Active(targetEnd.truncatedTo(ChronoUnit.SECONDS))
        } else {
            ScheduledKey.Disabled
        }
        if (desired == lastGoalKey) return

        when (desired) {
            is ScheduledKey.Active -> {
                val rawDelayMs = (desired.triggerAt.toEpochMilli() - timeSource.now().toEpochMilli()).coerceAtLeast(0L)
                // Add safety buffer so WorkManager does not wake before wornMillis reaches goalMillis.
                val delayMs = rawDelayMs + GOAL_SAFETY_BUFFER_MS
                val request = OneTimeWorkRequestBuilder<GoalReachedWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .build()
                workManager.enqueueUniqueWork(WORK_GOAL, ExistingWorkPolicy.REPLACE, request)
            }
            ScheduledKey.Disabled -> workManager.cancelUniqueWork(WORK_GOAL)
        }
        lastGoalKey = desired
    }

    private fun syncPauseWork(progress: ActiveWearProgress, settings: AppSettings) {
        val pausedSince = progress.pausedSince
        val triggerAt = pausedSince?.let { (it + Duration.ofHours(PAUSE_REMINDER_HOURS)).truncatedTo(ChronoUnit.SECONDS) }
        val isPauseActive = settings.pauseNotifEnabled && progress.status == WearStatus.PAUSED
        val desired = if (isPauseActive && triggerAt != null && triggerAt.isAfter(timeSource.now())) {
            ScheduledKey.Active(triggerAt)
        } else {
            ScheduledKey.Disabled
        }
        if (desired == lastPauseKey) return

        when (desired) {
            is ScheduledKey.Active -> {
                val delayMs = (desired.triggerAt.toEpochMilli() - timeSource.now().toEpochMilli()).coerceAtLeast(0L)
                val request = OneTimeWorkRequestBuilder<PauseReminderWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .build()
                workManager.enqueueUniqueWork(WORK_PAUSE, ExistingWorkPolicy.REPLACE, request)
            }
            ScheduledKey.Disabled -> workManager.cancelUniqueWork(WORK_PAUSE)
        }
        lastPauseKey = desired
    }

    private fun syncMorningWork(settings: AppSettings, minDailyLeadSeconds: Long) {
        val zone = timeSource.zoneId()
        val desired = if (!settings.morningNotifEnabled) {
            ScheduledKey.Disabled
        } else {
            ScheduledKey.Active(nextDailyTrigger(settings.morningHour, settings.morningMinute, zone, minDailyLeadSeconds), zone)
        }
        if (desired == lastMorningKey) return

        when (desired) {
            is ScheduledKey.Active -> {
                val delayMs = Duration.between(timeSource.now(), desired.triggerAt).toMillis()
                    .coerceAtLeast(MIN_DAILY_DELAY_MS) + DAILY_SAFETY_BUFFER_MS
                val request = OneTimeWorkRequestBuilder<MorningReminderWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .build()
                workManager.enqueueUniqueWork(WORK_MORNING, ExistingWorkPolicy.REPLACE, request)
            }
            ScheduledKey.Disabled -> workManager.cancelUniqueWork(WORK_MORNING)
        }
        lastMorningKey = desired
    }

    private fun syncEveningWork(settings: AppSettings, minDailyLeadSeconds: Long) {
        val zone = timeSource.zoneId()
        val desired = if (!settings.eveningNotifEnabled) {
            ScheduledKey.Disabled
        } else {
            ScheduledKey.Active(nextDailyTrigger(settings.eveningHour, settings.eveningMinute, zone, minDailyLeadSeconds), zone)
        }
        if (desired == lastEveningKey) return

        when (desired) {
            is ScheduledKey.Active -> {
                val delayMs = Duration.between(timeSource.now(), desired.triggerAt).toMillis()
                    .coerceAtLeast(MIN_DAILY_DELAY_MS) + DAILY_SAFETY_BUFFER_MS
                val request = OneTimeWorkRequestBuilder<EveningNoWearReminderWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .build()
                workManager.enqueueUniqueWork(WORK_EVENING, ExistingWorkPolicy.REPLACE, request)
            }
            ScheduledKey.Disabled -> workManager.cancelUniqueWork(WORK_EVENING)
        }
        lastEveningKey = desired
    }

    private fun nextDailyTrigger(hour: Int, minute: Int, zone: ZoneId, minLeadSeconds: Long): Instant {
        val nowZoned = ZonedDateTime.ofInstant(timeSource.now(), zone)
        val threshold = nowZoned.plusSeconds(minLeadSeconds.coerceAtLeast(0L))
        var next = nowZoned.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (!next.isAfter(threshold)) {
            next = next.plusDays(1)
        }
        return next.toInstant()
    }

    companion object {
        const val WORK_GOAL = "precious_goal_reached"
        const val WORK_PAUSE = "precious_pause_reminder"
        const val WORK_MORNING = "precious_morning_reminder"
        const val WORK_EVENING = "precious_evening_no_wear_reminder"
        private const val PAUSE_REMINDER_HOURS = 2L
        private const val MIN_DAILY_DELAY_MS = 60_000L
        private const val GOAL_SAFETY_BUFFER_MS = 2_000L
        private const val DAILY_SAFETY_BUFFER_MS = 2_000L
    }
}
