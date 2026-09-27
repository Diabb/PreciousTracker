package com.diabb.precioustracker.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.diabb.precioustracker.R
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.presentation.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GoalHelper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val goalPreferences: GoalPreferences,
) {

    companion object {
        const val CHANNEL_ID = "tracker_goal_channel_v3"
        const val REMINDER_CHANNEL_ID = "tracker_reminder_channel_v3"
        const val START_REMINDER_CHANNEL_ID = "tracker_start_reminder_channel_v2"
        const val GOAL_NOTIFICATION_ID = 1001
        const val REMINDER_NOTIFICATION_ID = 1002
        const val START_REMINDER_NOTIFICATION_ID = 1003

        val VIBRATE_GOAL_PATTERN = longArrayOf(0, 500)
        val VIBRATE_PAUSE_PATTERN = longArrayOf(0, 200, 100, 200)
        val VIBRATE_START_PATTERN = longArrayOf(0, 100, 50, 300)
    }

    fun createNotificationChannel() {
        val notificationManager: NotificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        notificationManager.deleteNotificationChannel("tracker_goal_channel")
        notificationManager.deleteNotificationChannel("tracker_goal_channel_v2")
        notificationManager.deleteNotificationChannel("tracker_reminder_channel")
        notificationManager.deleteNotificationChannel("tracker_reminder_channel_v2")
        notificationManager.deleteNotificationChannel("tracker_start_reminder_channel")

        val name = context.getString(R.string.notif_channel_goal_name)
        val descriptionText = context.getString(R.string.notif_channel_goal_desc)
        val channel = NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = descriptionText
            enableVibration(true)
            vibrationPattern = VIBRATE_GOAL_PATTERN
        }
        notificationManager.createNotificationChannel(channel)

        val reminderName = context.getString(R.string.notif_channel_reminder_name)
        val reminderDesc = context.getString(R.string.notif_channel_reminder_desc)
        val reminderChannel = NotificationChannel(REMINDER_CHANNEL_ID, reminderName, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = reminderDesc
            enableVibration(true)
            vibrationPattern = VIBRATE_PAUSE_PATTERN
        }
        notificationManager.createNotificationChannel(reminderChannel)

        val startReminderName = context.getString(R.string.notif_channel_start_name)
        val startReminderDesc = context.getString(R.string.notif_channel_start_desc)
        val startReminderChannel = NotificationChannel(START_REMINDER_CHANNEL_ID, startReminderName, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = startReminderDesc
            enableVibration(true)
            vibrationPattern = VIBRATE_START_PATTERN
        }
        notificationManager.createNotificationChannel(startReminderChannel)
    }

    private fun buildOpenAppPendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun buildActionPendingIntent(actionExtra: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("notification_action", actionExtra)
        }
        return PendingIntent.getActivity(
            context,
            actionExtra.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    suspend fun showGoalReachedNotification(): Boolean {
        val goalHours = goalPreferences.getGoalHours()
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentTitle(context.getString(R.string.notif_goal_reached_title))
            .setContentText(context.getString(R.string.notif_goal_reached_text, goalHours))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVibrate(VIBRATE_GOAL_PATTERN)
            .setAutoCancel(true)
            .setContentIntent(buildOpenAppPendingIntent())
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_precious,
                    context.getString(R.string.notif_action_view_history),
                    buildActionPendingIntent("view_history"),
                ).build(),
            )

        return try {
            NotificationManagerCompat.from(context).notify(GOAL_NOTIFICATION_ID, builder.build())
            true
        } catch (e: SecurityException) {
            Timber.w(e, "Notification permission denied")
            false
        }
    }

    fun showPauseReminderNotification(): Boolean {
        val builder = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentTitle(context.getString(R.string.notif_reminder_title))
            .setContentText(context.getString(R.string.notif_reminder_text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVibrate(VIBRATE_PAUSE_PATTERN)
            .setAutoCancel(true)
            .setContentIntent(buildOpenAppPendingIntent())
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_play,
                    context.getString(R.string.notif_action_resume),
                    buildActionPendingIntent("resume_tracking"),
                ).build(),
            )

        return try {
            NotificationManagerCompat.from(context).notify(REMINDER_NOTIFICATION_ID, builder.build())
            true
        } catch (e: SecurityException) {
            Timber.w(e, "Notification permission denied")
            false
        }
    }

    fun showStartReminderNotification(): Boolean {
        val builder = NotificationCompat.Builder(context, START_REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentTitle(context.getString(R.string.notif_start_reminder_title))
            .setContentText(context.getString(R.string.notif_start_reminder_text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVibrate(VIBRATE_START_PATTERN)
            .setAutoCancel(true)
            .setContentIntent(buildOpenAppPendingIntent())
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_play,
                    context.getString(R.string.notif_action_start),
                    buildActionPendingIntent("start_tracking"),
                ).build(),
            )

        return try {
            NotificationManagerCompat.from(context).notify(START_REMINDER_NOTIFICATION_ID, builder.build())
            true
        } catch (e: SecurityException) {
            Timber.w(e, "Notification permission denied")
            false
        }
    }
}
