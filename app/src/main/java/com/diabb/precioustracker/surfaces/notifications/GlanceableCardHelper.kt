package com.diabb.precioustracker.surfaces.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.diabb.precioustracker.MainActivity
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.DurationFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GlanceableCardHelper @Inject constructor(@param:ApplicationContext private val context: Context) {

    private val notificationManager: NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun showGlanceableCard(progress: ActiveWearProgress) {
        val channel = NotificationChannel(
            CHANNEL_GLANCEABLE,
            context.getString(R.string.notif_channel_glanceable_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notif_channel_glanceable_desc)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQ_GLANCEABLE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = DurationFormat.formatClock(progress.wornMillis)
        val subtitle = if (progress.isGoalReached) {
            context.getString(R.string.tracker_goal_reached_subtitle)
        } else {
            context.getString(R.string.tracker_ready_subtitle, progress.goalHours)
        }
        val contentText = context.getString(R.string.glanceable_template, "$title / ${progress.goalHours}h — $subtitle")

        val notification = NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)
            .setOngoing(false)
            .build()

        notificationManager.notify(NOTIF_ID_GLANCEABLE, notification)
    }

    fun dismissGlanceableCard() {
        notificationManager.cancel(NOTIF_ID_GLANCEABLE)
    }

    companion object {
        const val CHANNEL_GLANCEABLE = "precious_glanceable"
        private const val NOTIF_ID_GLANCEABLE = 2006
        private const val REQ_GLANCEABLE = 105
    }
}
