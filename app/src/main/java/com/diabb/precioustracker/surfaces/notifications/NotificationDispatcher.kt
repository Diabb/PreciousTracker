package com.diabb.precioustracker.surfaces.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.diabb.precioustracker.MainActivity
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.DurationFormat
import com.diabb.precioustracker.core.domain.WearStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationDispatcher @Inject constructor(@param:ApplicationContext private val context: Context) {
    fun ensureChannels() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(
                CHANNEL_ACTIVE,
                context.getString(R.string.notif_channel_active_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notif_channel_active_desc)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
                setShowBadge(false)
            },
            NotificationChannel(
                CHANNEL_GOAL,
                context.getString(R.string.notif_channel_goal_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_goal_desc)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            },
            NotificationChannel(
                CHANNEL_PAUSE,
                context.getString(R.string.notif_channel_pause_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_pause_desc)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            },
            NotificationChannel(
                CHANNEL_MORNING,
                context.getString(R.string.notif_channel_morning_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_morning_desc)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            },
            NotificationChannel(
                CHANNEL_EVENING,
                context.getString(R.string.notif_channel_evening_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_evening_desc)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            },
        )
        channels.forEach(manager::createNotificationChannel)
    }

    fun showActiveWear(progress: ActiveWearProgress, now: Instant, zoneId: ZoneId): Boolean {
        if (progress.status == WearStatus.IDLE) {
            dismissActiveWear()
            return false
        }
        if (!canPostNotifications()) return false
        ensureChannels()

        val finishAction = actionPendingIntent(NotificationActionReceiver.ACTION_FINISH, REQ_FINISH)
        val builder = NotificationCompat.Builder(context, CHANNEL_ACTIVE)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentIntent(openAppIntent())
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)

        if (progress.status == WearStatus.WEARING) {
            val pauseAction = actionPendingIntent(NotificationActionReceiver.ACTION_PAUSE, REQ_PAUSE)
            builder
                .setContentTitle(context.getString(R.string.notif_active_wearing_title))
                .setContentText(formatWearingBody(progress, now, zoneId))
                .setUsesChronometer(true)
                .setShowWhen(true)
                .setWhen((now.toEpochMilli() - progress.wornMillis).coerceAtLeast(0L))
                .addAction(R.drawable.ic_stop, context.getString(R.string.tracker_action_finish), finishAction)
                .addAction(R.drawable.ic_pause, context.getString(R.string.tracker_action_pause), pauseAction)
        } else {
            val resumeAction = actionPendingIntent(NotificationActionReceiver.ACTION_RESUME, REQ_RESUME)
            builder
                .setContentTitle(context.getString(R.string.notif_active_paused_title))
                .setContentText(
                    context.getString(
                        R.string.notif_active_paused_body,
                        DurationFormat.formatClock(progress.wornMillis),
                    ),
                )
                .setUsesChronometer(false)
                .setShowWhen(false)
                .addAction(R.drawable.ic_stop, context.getString(R.string.tracker_action_finish), finishAction)
                .addAction(R.drawable.ic_play, context.getString(R.string.tracker_action_resume), resumeAction)
        }

        return notifySafely(NOTIF_ID_ACTIVE, builder.build())
    }

    fun dismissActiveWear() {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_ACTIVE)
    }

    fun showGoalReached(goalHours: Int) {
        if (!canPostNotifications()) return
        ensureChannels()
        val finishAction = actionPendingIntent(NotificationActionReceiver.ACTION_FINISH, REQ_FINISH)
        val notification = NotificationCompat.Builder(context, CHANNEL_GOAL)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentTitle(context.getString(R.string.notif_goal_title))
            .setContentText(context.getString(R.string.notif_goal_body, goalHours))
            .setContentIntent(openAppIntent())
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(R.drawable.ic_stop, context.getString(R.string.tracker_action_finish), finishAction)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        notifySafely(NOTIF_ID_GOAL, notification)
    }

    fun showPauseReminder() {
        if (!canPostNotifications()) return
        ensureChannels()
        val resumeAction = actionPendingIntent(NotificationActionReceiver.ACTION_RESUME, REQ_RESUME)
        val finishAction = actionPendingIntent(NotificationActionReceiver.ACTION_FINISH, REQ_FINISH)
        val notification = NotificationCompat.Builder(context, CHANNEL_PAUSE)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentTitle(context.getString(R.string.notif_pause_title))
            .setContentText(context.getString(R.string.notif_pause_body))
            .setContentIntent(openAppIntent())
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(R.drawable.ic_play, context.getString(R.string.tracker_action_resume), resumeAction)
            .addAction(R.drawable.ic_stop, context.getString(R.string.tracker_action_finish), finishAction)
            .setAutoCancel(true)
            .build()
        notifySafely(NOTIF_ID_PAUSE, notification)
    }

    fun showMorningReminder() {
        if (!canPostNotifications()) return
        ensureChannels()
        val startAction = actionPendingIntent(NotificationActionReceiver.ACTION_START, REQ_START)
        val notification = NotificationCompat.Builder(context, CHANNEL_MORNING)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentTitle(context.getString(R.string.notif_morning_title))
            .setContentText(context.getString(R.string.notif_morning_body))
            .setContentIntent(openAppIntent())
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(R.drawable.ic_play, context.getString(R.string.tracker_action_start), startAction)
            .setAutoCancel(true)
            .build()
        notifySafely(NOTIF_ID_MORNING, notification)
    }

    fun showEveningNoWearReminder() {
        if (!canPostNotifications()) return
        ensureChannels()
        val startAction = actionPendingIntent(NotificationActionReceiver.ACTION_START, REQ_START)
        val notification = NotificationCompat.Builder(context, CHANNEL_EVENING)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentTitle(context.getString(R.string.notif_evening_title))
            .setContentText(context.getString(R.string.notif_evening_body))
            .setContentIntent(openAppIntent())
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(R.drawable.ic_play, context.getString(R.string.tracker_action_start), startAction)
            .setAutoCancel(true)
            .build()
        notifySafely(NOTIF_ID_EVENING, notification)
    }

    private fun formatWearingBody(progress: ActiveWearProgress, now: Instant, zoneId: ZoneId): String = when {
        progress.isOvertime24h -> context.getString(R.string.tracker_overtime_alert)
        progress.isGoalReached -> context.getString(R.string.notif_active_goal_reached_body, progress.goalHours)
        progress.estimatedGoalEnd != null -> {
            val locale = context.resources.configuration.locales[0]
            val estimatedEnd = DurationFormat.formatEstimatedEnd(
                estimatedGoalEnd = progress.estimatedGoalEnd,
                now = now,
                zoneId = zoneId,
                is24Hour = DateFormat.is24HourFormat(context),
                locale = locale,
            )
            if (estimatedEnd.isNextDay) {
                context.getString(R.string.tracker_estimated_end_tomorrow, estimatedEnd.formattedTime)
            } else {
                context.getString(R.string.tracker_estimated_end, estimatedEnd.formattedTime)
            }
        }
        else -> context.getString(R.string.tracker_ready_subtitle, progress.goalHours)
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun notifySafely(id: Int, notification: android.app.Notification): Boolean {
        if (!canPostNotifications()) return false
        return try {
            NotificationManagerCompat.from(context).notify(id, notification)
            true
        } catch (se: SecurityException) {
            Timber.w(se, "Notification post rejected by system permission check")
            false
        }
    }

    fun dismissAlerts() {
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(NOTIF_ID_GOAL)
        manager.cancel(NOTIF_ID_PAUSE)
        manager.cancel(NOTIF_ID_MORNING)
        manager.cancel(NOTIF_ID_EVENING)
    }

    fun dismissAll() {
        dismissAlerts()
        dismissActiveWear()
    }

    private fun canPostNotifications(): Boolean = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_ACTIVE = "precious_active"
        const val CHANNEL_GOAL = "precious_goal"
        const val CHANNEL_PAUSE = "precious_pause"
        const val CHANNEL_MORNING = "precious_morning"
        const val CHANNEL_EVENING = "precious_evening"
        private const val NOTIF_ID_GOAL = 2001
        private const val NOTIF_ID_PAUSE = 2002
        private const val NOTIF_ID_MORNING = 2003
        private const val NOTIF_ID_EVENING = 2004
        private const val NOTIF_ID_ACTIVE = 2005
        private const val REQ_OPEN_APP = 100
        private const val REQ_START = 101
        private const val REQ_RESUME = 102
        private const val REQ_PAUSE = 103
        private const val REQ_FINISH = 104
    }
}
