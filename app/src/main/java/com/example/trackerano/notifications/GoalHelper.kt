package com.example.trackerano.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.trackerano.R
import com.example.trackerano.data.GoalPreferences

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

        val name = "Objectifs de suivi"
        val descriptionText = "Notifications quand l'objectif de port est atteint"
        val channel = NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = descriptionText
        }
        notificationManager.createNotificationChannel(channel)

        val reminderName = "Rappels de port"
        val reminderDesc = "Rappels si le dispositif est retiré trop longtemps"
        val reminderChannel = NotificationChannel(REMINDER_CHANNEL_ID, reminderName, NotificationManager.IMPORTANCE_LOW).apply {
            description = reminderDesc
        }
        notificationManager.createNotificationChannel(reminderChannel)
    }

    fun showGoalReachedNotification() {
        val goalHours = goalPreferences.getGoalHours()
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ano_rose)
            .setContentTitle("Objectif atteint ! ✓")
            .setContentText("Félicitations, vous avez porté votre Précieux pendant $goalHours heures aujourd'hui.")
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
            .setContentTitle("Rappel de port")
            .setContentText("Votre Précieux est en pause depuis plus de 2 heures. Pensez à le remettre !")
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
            vibrator.vibrate(effect)
        }
    }
}
