package com.diabb.precioustracker.notifications

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.diabb.precioustracker.R
import com.diabb.precioustracker.data.GoalPreferences
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoalHelperTest {

    private val goalPreferences = mockk<GoalPreferences>(relaxed = true)
    private lateinit var context: Context
    private lateinit var goalHelper: GoalHelper

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        goalHelper = GoalHelper(context, goalPreferences)
    }

    @Test
    fun createNotificationChannel_registersThreeChannelsWithExpectedIdsAndVibration() {
        goalHelper.createNotificationChannel()

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowManager = shadowOf(notificationManager)

        val channels = shadowManager.notificationChannels
        assertEquals(3, channels.size)

        val goalChannel = channels.first { it.id == GoalHelper.CHANNEL_ID }
        assertEquals(context.getString(R.string.notif_channel_goal_name), goalChannel.name.toString())
        assertEquals(context.getString(R.string.notif_channel_goal_desc), goalChannel.description)
        assertTrue(goalChannel.shouldVibrate())

        val reminderChannel = channels.first { it.id == GoalHelper.REMINDER_CHANNEL_ID }
        assertEquals(context.getString(R.string.notif_channel_reminder_name), reminderChannel.name.toString())
        assertEquals(context.getString(R.string.notif_channel_reminder_desc), reminderChannel.description)
        assertTrue(reminderChannel.shouldVibrate())

        val startChannel = channels.first { it.id == GoalHelper.START_REMINDER_CHANNEL_ID }
        assertEquals(context.getString(R.string.notif_channel_start_name), startChannel.name.toString())
        assertEquals(context.getString(R.string.notif_channel_start_desc), startChannel.description)
        assertTrue(startChannel.shouldVibrate())
    }

    @Test
    fun showGoalReachedNotification_returnsTrueAndPostsNotificationWithGoalId() = runTest {
        coEvery { goalPreferences.getGoalHours() } returns 15

        val result = goalHelper.showGoalReachedNotification()

        assertTrue(result)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowManager = shadowOf(notificationManager)
        val notification = shadowManager.getNotification(GoalHelper.GOAL_NOTIFICATION_ID)
        assertNotNull(notification)
        assertEquals(GoalHelper.CHANNEL_ID, notification.channelId)
    }

    @Test
    fun showPauseReminderNotification_returnsTrueAndPostsNotificationWithReminderId() {
        val result = goalHelper.showPauseReminderNotification()

        assertTrue(result)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowManager = shadowOf(notificationManager)
        val notification = shadowManager.getNotification(GoalHelper.REMINDER_NOTIFICATION_ID)
        assertNotNull(notification)
        assertEquals(GoalHelper.REMINDER_CHANNEL_ID, notification.channelId)
    }

    @Test
    fun showStartReminderNotification_returnsTrueAndPostsNotificationWithStartReminderId() {
        val result = goalHelper.showStartReminderNotification()

        assertTrue(result)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowManager = shadowOf(notificationManager)
        val notification = shadowManager.getNotification(GoalHelper.START_REMINDER_NOTIFICATION_ID)
        assertNotNull(notification)
        assertEquals(GoalHelper.START_REMINDER_CHANNEL_ID, notification.channelId)
    }

    @Test
    fun showGoalReachedNotification_eachTypeUsesDistinctNotificationId() = runTest {
        coEvery { goalPreferences.getGoalHours() } returns 15

        goalHelper.showGoalReachedNotification()
        goalHelper.showPauseReminderNotification()
        goalHelper.showStartReminderNotification()

        val shadowManager = shadowOf(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
        assertNotNull(shadowManager.getNotification(GoalHelper.GOAL_NOTIFICATION_ID))
        assertNotNull(shadowManager.getNotification(GoalHelper.REMINDER_NOTIFICATION_ID))
        assertNotNull(shadowManager.getNotification(GoalHelper.START_REMINDER_NOTIFICATION_ID))
        assertFalse(
            "Goal ID must differ from Reminder ID",
            GoalHelper.GOAL_NOTIFICATION_ID == GoalHelper.REMINDER_NOTIFICATION_ID,
        )
        assertFalse(
            "Reminder ID must differ from Start Reminder ID",
            GoalHelper.REMINDER_NOTIFICATION_ID == GoalHelper.START_REMINDER_NOTIFICATION_ID,
        )
    }
}
