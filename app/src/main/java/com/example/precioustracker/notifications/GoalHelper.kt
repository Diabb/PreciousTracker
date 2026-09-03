package com.example.precioustracker.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.precioustracker.R
import com.example.precioustracker.data.GoalPreferences

class GoalHelper(private val context: Context) {

    private val goalPreferences = GoalPreferences(context)

    companion object {
        const val CHANNEL_ID = "tracker_goal_channel"
        const val REMINDER_CHANNEL_ID = "tracker_reminder_channel_v2"
        const val START_REMINDER_CHANNEL_ID = "tracker_start_reminder_channel"
        const val END_OF_DAY_REMINDER_CHANNEL_ID = "tracker_end_of_day_reminder_channel"
        const val GOAL_NOTIFICATION_ID = 1001
        const val REMINDER_NOTIFICATION_ID = 1002
        const val START_REMINDER_NOTIFICATION_ID = 1003
        const val END_OF_DAY_REMINDER_NOTIFICATION_ID = 1004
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
        // Importance DEFAULT + Vibration pour ne pas manquer le rappel de pause (Biais Point 2)
        val reminderChannel = NotificationChannel(REMINDER_CHANNEL_ID, reminderName, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = reminderDesc
        }
        notificationManager.createNotificationChannel(reminderChannel)

        val startReminderName = context.getString(R.string.notif_channel_start_name)
        val startReminderDesc = context.getString(R.string.notif_channel_start_desc)
        val startReminderChannel = NotificationChannel(START_REMINDER_CHANNEL_ID, startReminderName, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = startReminderDesc
        }
        notificationManager.createNotificationChannel(startReminderChannel)

        val endOfDayName = context.getString(R.string.notif_channel_end_of_day_name)
        val endOfDayDesc = context.getString(R.string.notif_channel_end_of_day_desc)
        val endOfDayChannel = NotificationChannel(END_OF_DAY_REMINDER_CHANNEL_ID, endOfDayName, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = endOfDayDesc
        }
        notificationManager.createNotificationChannel(endOfDayChannel)
    }

    fun showGoalReachedNotification(): Boolean {
        val goalHours = goalPreferences.getGoalHours()
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ano_rose)
            .setContentTitle(context.getString(R.string.notif_goal_reached_title))
            .setContentText(context.getString(R.string.notif_goal_reached_text, goalHours))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVibrate(longArrayOf(0, 500)) // Géré nativement par l'OS (respecte DND / Silent)
            .setAutoCancel(true)

        return try {
            NotificationManagerCompat.from(context).notify(GOAL_NOTIFICATION_ID, builder.build())
            true
        } catch (e: SecurityException) {
            false
        }
    }

    fun showPauseReminderNotification(): Boolean {
        val builder = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ano_rose)
            .setContentTitle(context.getString(R.string.notif_reminder_title))
            .setContentText(context.getString(R.string.notif_reminder_text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVibrate(longArrayOf(0, 200, 100, 200)) // Double vibration native
            .setAutoCancel(true)

        return try {
            NotificationManagerCompat.from(context).notify(REMINDER_NOTIFICATION_ID, builder.build())
            true
        } catch (e: SecurityException) {
            false
        }
    }

    fun showStartReminderNotification(): Boolean {
        val builder = NotificationCompat.Builder(context, START_REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ano_rose)
            .setContentTitle(context.getString(R.string.notif_start_reminder_title))
            .setContentText(context.getString(R.string.notif_start_reminder_text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVibrate(longArrayOf(0, 100, 50, 300)) // Vibration montante native
            .setAutoCancel(true)

        return try {
            NotificationManagerCompat.from(context).notify(START_REMINDER_NOTIFICATION_ID, builder.build())
            true
        } catch (e: SecurityException) {
            false
        }
    }

    fun showEndOfDayReminderNotification(): Boolean {
        val builder = NotificationCompat.Builder(context, END_OF_DAY_REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ano_rose)
            .setContentTitle(context.getString(R.string.notif_end_of_day_title))
            .setContentText(context.getString(R.string.notif_end_of_day_text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVibrate(longArrayOf(0, 200, 100, 200))
            .setAutoCancel(true)

        return try {
            NotificationManagerCompat.from(context).notify(END_OF_DAY_REMINDER_NOTIFICATION_ID, builder.build())
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
