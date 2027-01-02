package com.diabb.precioustracker.mobile.core.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.diabb.precioustracker.mobile.MainActivity
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.data.PersistentNotifConfig
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotActiveProgress
import com.diabb.precioustracker.shared.domain.SnapshotAnalytics
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class ReminderType(val requestCode: Int, val titleRes: Int, val bodyRes: Int) {
    GOAL_REACHED(1001, R.string.reminder_goal_title, R.string.reminder_goal_body),
    PROLONGED_PAUSE(1002, R.string.reminder_pause_title, R.string.reminder_pause_body),
    MORNING(1003, R.string.reminder_morning_title, R.string.reminder_morning_body),
    EVENING(1004, R.string.reminder_evening_title, R.string.reminder_evening_body),
}

interface ReminderScheduler {
    fun sync(snapshot: CompanionSnapshot?, minDailyLeadSeconds: Long = 0L)
    fun cancelAll()
}

@Singleton
class MobileReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
    private val modeStore: MobileModeStore,
) : ReminderScheduler {
    @Volatile
    private var channelEnsuredLocale: Locale? = null
    private val channelLock = Any()

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(AlarmManager::class.java)

    private val notificationManager: NotificationManager?
        get() = context.getSystemService(NotificationManager::class.java)

    override fun sync(snapshot: CompanionSnapshot?, minDailyLeadSeconds: Long) {
        if (snapshot == null) {
            cancelAll()
            return
        }
        // Keep phone reminders active in companion mode too so alerts still fire when the watch is off-wrist or muted.
        val now = Instant.now(clock)
        val zone = clock.zone
        val progress = SnapshotAnalytics.computeActiveProgress(snapshot, now, zone)
        val schedules = computeReminderSchedules(progress, snapshot.settings, now, zone, minDailyLeadSeconds)
        ReminderType.entries.forEach { type ->
            val triggerAtMs = schedules[type]
            if (triggerAtMs != null) {
                schedule(type, triggerAtMs)
            } else {
                cancel(type)
            }
            if (!shouldNotify(type, snapshot, now, zone)) {
                notificationManager?.cancel(type.requestCode)
            }
        }
        updateOngoingNotification(progress, now, zone)
    }

    override fun cancelAll() {
        ReminderType.entries.forEach { type ->
            cancel(type)
            notificationManager?.cancel(type.requestCode)
        }
        notificationManager?.cancel(ONGOING_NOTIF_ID)
    }

    fun shouldNotify(type: ReminderType, snapshot: CompanionSnapshot): Boolean = shouldNotify(type, snapshot, Instant.now(clock), clock.zone)

    fun showNotification(type: ReminderType) {
        if (!hasPostNotificationsPermission()) return
        ensureChannel()
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentTitle(context.getString(type.titleRes))
            .setContentText(context.getString(type.bodyRes))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(launchPendingIntent(type.requestCode))
        addActions(builder, type)
        notificationManager?.notify(type.requestCode, builder.build())
    }

    private fun updateOngoingNotification(progress: SnapshotActiveProgress, now: Instant, zone: ZoneId) {
        val manager = notificationManager ?: return
        val config = modeStore.persistentNotifConfig.value
        val shouldShow = config.enabled && (progress.status != SnapshotWearStatus.IDLE || config.showWhenIdle)
        if (!shouldShow || !hasPostNotificationsPermission()) {
            manager.cancel(ONGOING_NOTIF_ID)
            return
        }
        ensureChannel()
        val visibility = if (config.showOnLockscreen) {
            NotificationCompat.VISIBILITY_PUBLIC
        } else {
            NotificationCompat.VISIBILITY_PRIVATE
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING_ID)
            .setSmallIcon(R.drawable.ic_precious)
            .setVisibility(visibility)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(launchPendingIntent(ONGOING_NOTIF_ID))
        val titleRes = when (progress.status) {
            SnapshotWearStatus.WEARING -> R.string.tracker_status_wearing
            SnapshotWearStatus.PAUSED -> R.string.tracker_status_paused
            SnapshotWearStatus.IDLE -> R.string.tracker_status_idle
        }
        builder.setContentTitle(context.getString(titleRes))
        val body = buildOngoingBody(progress, config, now, zone)
        if (body != null) {
            builder.setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
        }
        if (progress.status == SnapshotWearStatus.WEARING) {
            builder
                .setWhen(now.toEpochMilli() - progress.wornMillis)
                .setShowWhen(true)
                .setUsesChronometer(true)
        } else {
            builder
                .setShowWhen(false)
                .setUsesChronometer(false)
        }
        addOngoingActions(builder, progress.status, config)
        manager.notify(ONGOING_NOTIF_ID, builder.build())
    }

    private fun buildOngoingBody(progress: SnapshotActiveProgress, config: PersistentNotifConfig, now: Instant, zone: ZoneId): String? {
        val parts = mutableListOf<String>()
        if (progress.status == SnapshotWearStatus.PAUSED) {
            parts.add(DurationFormat.formatClock(progress.wornMillis))
        }
        if (progress.status != SnapshotWearStatus.IDLE && config.showProgressPercent) {
            val pct = (progress.progress * PERCENT_SCALE).toInt().coerceAtLeast(0)
            val progressText = if (progress.isGoalReached) {
                context.getString(R.string.tracker_progress_done, pct)
            } else {
                val goalMillis = progress.goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
                val remainingMs = (goalMillis - progress.wornMillis).coerceAtLeast(0L)
                context.getString(R.string.tracker_progress_remaining, pct, DurationFormat.formatCompact(remainingMs))
            }
            parts.add(progressText)
        }
        if (config.showGoalInfo) {
            val goalText = if (progress.status == SnapshotWearStatus.WEARING && progress.isGoalReached && !config.showProgressPercent) {
                context.getString(R.string.tracker_goal_reached)
            } else {
                context.getString(R.string.ongoing_goal_summary, progress.goalHours)
            }
            parts.add(goalText)
        }
        val estimatedEnd = progress.estimatedGoalEnd
        val showEstimatedEnd = config.showEstimatedEnd && !progress.isGoalReached
        if (progress.status == SnapshotWearStatus.WEARING && showEstimatedEnd && estimatedEnd != null) {
            val currentLocale = context.resources.configuration.locales[0] ?: Locale.getDefault()
            val endDisplay = DurationFormat.formatEstimatedEnd(
                estimatedGoalEnd = estimatedEnd,
                now = now,
                zoneId = zone,
                is24Hour = DateFormat.is24HourFormat(context),
                locale = currentLocale,
            )
            val endRes = if (endDisplay.isNextDay) R.string.tracker_estimated_end_tomorrow else R.string.tracker_estimated_end
            parts.add(context.getString(endRes, endDisplay.formattedTime))
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    private fun addOngoingActions(builder: NotificationCompat.Builder, status: SnapshotWearStatus, config: PersistentNotifConfig) {
        when (status) {
            SnapshotWearStatus.WEARING -> {
                if (config.showPauseResumeAction) {
                    builder.addAction(R.drawable.ic_pause, context.getString(R.string.action_pause), actionPendingIntent(ACTION_PAUSE, REQ_PAUSE))
                }
                if (config.showFinishAction) {
                    builder.addAction(R.drawable.ic_stop, context.getString(R.string.action_finish), actionPendingIntent(ACTION_FINISH, REQ_FINISH))
                }
            }
            SnapshotWearStatus.PAUSED -> {
                if (config.showPauseResumeAction) {
                    builder.addAction(R.drawable.ic_play, context.getString(R.string.action_resume), actionPendingIntent(ACTION_RESUME, REQ_RESUME))
                }
                if (config.showFinishAction) {
                    builder.addAction(R.drawable.ic_stop, context.getString(R.string.action_finish), actionPendingIntent(ACTION_FINISH, REQ_FINISH))
                }
            }
            SnapshotWearStatus.IDLE -> {
                if (config.showStartActionWhenIdle) {
                    builder.addAction(R.drawable.ic_play, context.getString(R.string.action_start), actionPendingIntent(ACTION_START, REQ_START))
                }
            }
        }
    }

    private fun hasPostNotificationsPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun launchPendingIntent(requestCode: Int): PendingIntent {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun addActions(builder: NotificationCompat.Builder, type: ReminderType) {
        when (type) {
            ReminderType.GOAL_REACHED -> {
                builder.addAction(R.drawable.ic_stop, context.getString(R.string.action_finish), actionPendingIntent(ACTION_FINISH, REQ_FINISH))
            }
            ReminderType.PROLONGED_PAUSE -> {
                builder.addAction(R.drawable.ic_play, context.getString(R.string.action_resume), actionPendingIntent(ACTION_RESUME, REQ_RESUME))
                builder.addAction(R.drawable.ic_stop, context.getString(R.string.action_finish), actionPendingIntent(ACTION_FINISH, REQ_FINISH))
            }
            ReminderType.MORNING, ReminderType.EVENING -> {
                builder.addAction(R.drawable.ic_play, context.getString(R.string.action_start), actionPendingIntent(ACTION_START, REQ_START))
            }
        }
    }

    private fun actionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MobileReminderReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun schedule(type: ReminderType, triggerAtMs: Long) {
        val manager = alarmManager ?: return
        val pending = alarmPendingIntent(type)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        if (canExact) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
                return
            } catch (error: SecurityException) {
                Timber.w(error, "Exact alarm permission denied, falling back to inexact alarm for %s", type)
            }
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
    }

    private fun cancel(type: ReminderType) {
        val pending = alarmPendingIntent(type)
        alarmManager?.cancel(pending)
        pending.cancel()
    }

    private fun alarmPendingIntent(type: ReminderType): PendingIntent {
        val intent = Intent(context, MobileReminderReceiver::class.java).apply {
            action = ACTION_TRIGGER_REMINDER
            putExtra(EXTRA_REMINDER_TYPE, type.name)
        }
        return PendingIntent.getBroadcast(
            context,
            type.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannel() {
        val manager = notificationManager ?: return
        val currentLocale = context.resources.configuration.locales[0] ?: Locale.getDefault()
        if (channelEnsuredLocale == currentLocale) return
        synchronized(channelLock) {
            if (channelEnsuredLocale == currentLocale) return
            val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.reminder_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            }
            val ongoingChannel = NotificationChannel(
                CHANNEL_ONGOING_ID,
                context.getString(R.string.ongoing_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
            manager.createNotificationChannel(ongoingChannel)
            channelEnsuredLocale = currentLocale
        }
    }

    companion object {
        private const val PERCENT_SCALE = 100f
        const val CHANNEL_ID = "precious_mobile_reminders"
        const val CHANNEL_ONGOING_ID = "precious_mobile_ongoing"
        const val ONGOING_NOTIF_ID = 1099
        const val ACTION_TRIGGER_REMINDER = "com.diabb.precioustracker.mobile.ACTION_TRIGGER_REMINDER"
        const val ACTION_START = "com.diabb.precioustracker.mobile.ACTION_START"
        const val ACTION_PAUSE = "com.diabb.precioustracker.mobile.ACTION_PAUSE"
        const val ACTION_RESUME = "com.diabb.precioustracker.mobile.ACTION_RESUME"
        const val ACTION_FINISH = "com.diabb.precioustracker.mobile.ACTION_FINISH"
        const val EXTRA_REMINDER_TYPE = "reminder_type"
        private const val REQ_START = 101
        private const val REQ_RESUME = 102
        private const val REQ_PAUSE = 103
        private const val REQ_FINISH = 104
        internal const val DAILY_RESCHEDULE_LEAD_SECONDS = 120L
        private const val PAUSE_REMINDER_DELAY_MS = 2L * 3_600_000L
        private const val GOAL_ALARM_BUFFER_MS = 2_000L
        private const val MAX_HOUR = 23
        private const val MAX_MINUTE = 59

        fun shouldNotify(type: ReminderType, snapshot: CompanionSnapshot, now: Instant, zone: ZoneId): Boolean {
            val progress = SnapshotAnalytics.computeActiveProgress(snapshot, now, zone)
            val settings = snapshot.settings
            return when (type) {
                ReminderType.GOAL_REACHED -> settings.goalNotifEnabled && progress.status == SnapshotWearStatus.WEARING && progress.isGoalReached
                ReminderType.PROLONGED_PAUSE -> settings.pauseNotifEnabled && progress.status == SnapshotWearStatus.PAUSED && !progress.isGoalReached
                ReminderType.MORNING -> settings.morningNotifEnabled && progress.status == SnapshotWearStatus.IDLE && !progress.isGoalReached
                ReminderType.EVENING -> settings.eveningNotifEnabled && progress.status == SnapshotWearStatus.IDLE && progress.wornMillis == 0L
            }
        }

        fun computeReminderSchedules(
            progress: SnapshotActiveProgress,
            settings: SnapshotSettings,
            now: Instant,
            zone: ZoneId,
            minDailyLeadSeconds: Long = 0L,
        ): Map<ReminderType, Long> {
            val result = mutableMapOf<ReminderType, Long>()
            val nowMs = now.toEpochMilli()

            val goalEndMs = progress.estimatedGoalEnd?.toEpochMilli()
            val shouldScheduleGoal = settings.goalNotifEnabled && progress.status == SnapshotWearStatus.WEARING
            if (shouldScheduleGoal && goalEndMs != null && goalEndMs > nowMs) {
                result[ReminderType.GOAL_REACHED] = goalEndMs + GOAL_ALARM_BUFFER_MS
            }

            val pausedSince = progress.pausedSince
            if (settings.pauseNotifEnabled && progress.status == SnapshotWearStatus.PAUSED && pausedSince != null) {
                val triggerMs = pausedSince.toEpochMilli() + PAUSE_REMINDER_DELAY_MS
                if (triggerMs > nowMs) {
                    result[ReminderType.PROLONGED_PAUSE] = triggerMs
                }
            }

            if (settings.morningNotifEnabled) {
                val skipToday = progress.status != SnapshotWearStatus.IDLE || progress.isGoalReached
                result[ReminderType.MORNING] = nextDailyTriggerMs(now, zone, settings.morningHour, settings.morningMinute, skipToday, minDailyLeadSeconds)
            }

            if (settings.eveningNotifEnabled) {
                val skipToday = progress.status != SnapshotWearStatus.IDLE || progress.wornMillis > 0L
                result[ReminderType.EVENING] = nextDailyTriggerMs(now, zone, settings.eveningHour, settings.eveningMinute, skipToday, minDailyLeadSeconds)
            }

            return result
        }

        private fun nextDailyTriggerMs(now: Instant, zone: ZoneId, hour: Int, minute: Int, skipToday: Boolean, minDailyLeadSeconds: Long): Long {
            val localNow = now.atZone(zone)
            // Advance past the lead window after firing so Doze jitter never double-triggers the same day.
            val threshold = now.plusSeconds(minDailyLeadSeconds.coerceAtLeast(0L))
            val todayTarget = localNow.toLocalDate().atTime(LocalTime.of(hour.coerceIn(0, MAX_HOUR), minute.coerceIn(0, MAX_MINUTE))).atZone(zone)
            val target = if (skipToday || !todayTarget.toInstant().isAfter(threshold)) {
                todayTarget.plusDays(1)
            } else {
                todayTarget
            }
            return target.toInstant().toEpochMilli()
        }
    }
}
