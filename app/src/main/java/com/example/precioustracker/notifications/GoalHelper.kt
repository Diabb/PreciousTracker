package com.example.precioustracker.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.VibrationAttributes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.precioustracker.R
import com.example.precioustracker.data.GoalPreferences

class GoalHelper(private val context: Context) {

    private val goalPreferences = GoalPreferences(context)

    companion object {
        const val CHANNEL_ID = "tracker_goal_channel"
        const val REMINDER_CHANNEL_ID = "tracker_reminder_channel"
        const val GOAL_NOTIFICATION_ID = 1001
        const val REMINDER_NOTIFICATION_ID = 1002
    }

    fun createNotificationChannel() {
        val notificationManager: NotificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val name = context.getString(R.string.notif_channel_goal_name)
        val descriptionText = context.getString(R.string.notif_channel_goal_desc)
        val channel = NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = descriptionText
        }
        notificationManager.createNotificationChannel(channel)

        val reminderName = context.getString(R.string.notif_channel_reminder_name)
        val reminderDesc = context.getString(R.string.notif_channel_reminder_desc)
        val reminderChannel = NotificationChannel(REMINDER_CHANNEL_ID, reminderName, NotificationManager.IMPORTANCE_LOW).apply {
            description = reminderDesc
        }
        notificationManager.createNotificationChannel(reminderChannel)
    }

    fun showGoalReachedNotification() {
        val goalHours = goalPreferences.getGoalHours()
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ano_rose)
            .setContentTitle(context.getString(R.string.notif_goal_reached_title))
            .setContentText(context.getString(R.string.notif_goal_reached_text, goalHours))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)

        with(NotificationManagerCompat.from(context)) {
            try {
                notify(GOAL_NOTIFICATION_ID, builder.build())
                vibrateForGoalReached()
            } catch (e: SecurityException) {
                // Log or handle
            }
        }
    }

    fun showPauseReminderNotification() {
        val builder = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ano_rose)
            .setContentTitle(context.getString(R.string.notif_reminder_title))
            .setContentText(context.getString(R.string.notif_reminder_text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)

        with(NotificationManagerCompat.from(context)) {
            try {
                notify(REMINDER_NOTIFICATION_ID, builder.build())
            } catch (e: SecurityException) {
                // Log or handle
            }
        }
    }

    private fun vibrateForGoalReached() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        if (vibrator.hasVibrator()) {
            val effect = VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attributes = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_NOTIFICATION)
                    .build()
                vibrator.vibrate(effect, attributes)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect)
            }
        }
    }
}
