package com.diabb.precioustracker.surfaces.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearStatus
import com.diabb.precioustracker.surfaces.notifications.NotificationDispatcher
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class GoalReachedWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val controller: TrackingController,
    private val preferences: PreferencesStore,
    private val notifications: NotificationDispatcher,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val settings = preferences.getSettings()
        if (!settings.goalNotifEnabled) return Result.success()
        val progress = controller.currentProgressSnapshot()
        if (progress.status == WearStatus.WEARING && progress.isGoalReached) {
            notifications.showGoalReached(settings.goalHours)
            controller.resyncAfterSystemChange()
        }
        return Result.success()
    }
}

@HiltWorker
class PauseReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val controller: TrackingController,
    private val preferences: PreferencesStore,
    private val notifications: NotificationDispatcher,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val settings = preferences.getSettings()
        if (!settings.pauseNotifEnabled) return Result.success()
        val progress = controller.currentProgressSnapshot()
        if (progress.status == WearStatus.PAUSED && !progress.isGoalReached) {
            notifications.showPauseReminder()
        }
        return Result.success()
    }
}

@HiltWorker
class MorningReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val controller: TrackingController,
    private val preferences: PreferencesStore,
    private val notifications: NotificationDispatcher,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val settings = preferences.getSettings()
        if (!settings.morningNotifEnabled) return Result.success()
        val progress = controller.currentProgressSnapshot()
        if (progress.status == WearStatus.IDLE && !progress.isGoalReached) {
            notifications.showMorningReminder()
        }
        controller.resyncAfterSystemChange()
        return Result.success()
    }
}

@HiltWorker
class EveningNoWearReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val controller: TrackingController,
    private val preferences: PreferencesStore,
    private val notifications: NotificationDispatcher,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val settings = preferences.getSettings()
        if (!settings.eveningNotifEnabled) return Result.success()
        val progress = controller.currentProgressSnapshot()
        if (progress.status == WearStatus.IDLE && progress.wornMillis == 0L) {
            notifications.showEveningNoWearReminder()
        }
        controller.resyncAfterSystemChange()
        return Result.success()
    }
}
