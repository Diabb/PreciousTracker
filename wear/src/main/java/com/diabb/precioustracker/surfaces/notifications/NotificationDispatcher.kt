package com.diabb.precioustracker.surfaces.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.diabb.precioustracker.MainActivity
import com.diabb.precioustracker.R
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationDispatcher @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val channelLock = Any()

    @Volatile
    private var channelsEnsuredLocale: Locale? = null

    fun ensureChannels() {
        val currentLocale = context.resources.configuration.locales[0] ?: Locale.getDefault()
        if (channelsEnsuredLocale == currentLocale) return
        synchronized(channelLock) {
            if (channelsEnsuredLocale == currentLocale) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.deleteNotificationChannel(LEGACY_CHANNEL_ACTIVE)
            val channels = listOf(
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
            channelsEnsuredLocale = currentLocale
        }
    }

    fun showGoalReached(goalHours: Int) {
        if (!canPostNotifications()) return
        ensureChannels()
        val finishAction = actionPendingIntent(NotificationActionReceiver.ACTION_FINISH, REQ_FINISH)
        val notification = NotificationCompat.Builder(context, CHANNEL_GOAL)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentTitle(context.getString(R.string.notif_goal_title))
            .setContentText(context.resources.getQuantityString(R.plurals.notif_goal_body, goalHours, goalHours))
            .setContentIntent(openAppIntent())
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(R.drawable.ic_stop, context.getString(R.string.tracker_action_finish), finishAction)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .extend(NotificationCompat.WearableExtender().setHintContentIntentLaunchesActivity(true))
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
            .extend(NotificationCompat.WearableExtender().setHintContentIntentLaunchesActivity(true))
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
            .extend(NotificationCompat.WearableExtender().setHintContentIntentLaunchesActivity(true))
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
            .extend(NotificationCompat.WearableExtender().setHintContentIntentLaunchesActivity(true))
            .build()
        notifySafely(NOTIF_ID_EVENING, notification)
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun notifySafely(id: Int, notification: android.app.Notification) {
        if (!canPostNotifications()) return
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (se: SecurityException) {
            Timber.w(se, "Notification post rejected by system permission check")
        }
    }

    fun dismissAll() {
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(NOTIF_ID_GOAL)
        manager.cancel(NOTIF_ID_PAUSE)
        manager.cancel(NOTIF_ID_MORNING)
        manager.cancel(NOTIF_ID_EVENING)
        manager.cancel(LEGACY_NOTIF_ID_ACTIVE)
    }

    private fun canPostNotifications(): Boolean = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        REQ_OPEN_APP,
        MainActivity.createLaunchIntent(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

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
        const val CHANNEL_GOAL = "precious_goal"
        const val CHANNEL_PAUSE = "precious_pause"
        const val CHANNEL_MORNING = "precious_morning"
        const val CHANNEL_EVENING = "precious_evening"
        private const val LEGACY_CHANNEL_ACTIVE = "precious_active"
        private const val NOTIF_ID_GOAL = 2001
        private const val NOTIF_ID_PAUSE = 2002
        private const val NOTIF_ID_MORNING = 2003
        private const val NOTIF_ID_EVENING = 2004
        private const val LEGACY_NOTIF_ID_ACTIVE = 2005
        private const val REQ_OPEN_APP = 100
        private const val REQ_START = 101
        private const val REQ_RESUME = 102
        private const val REQ_FINISH = 104
    }
}
