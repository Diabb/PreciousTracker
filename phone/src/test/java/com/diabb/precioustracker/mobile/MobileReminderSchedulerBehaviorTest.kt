package com.diabb.precioustracker.mobile

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.data.PersistentNotifConfig
import com.diabb.precioustracker.mobile.core.reminders.MobileReminderScheduler
import com.diabb.precioustracker.mobile.core.reminders.ReminderType
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class MobileReminderSchedulerBehaviorTest {
    @Test
    fun `cancelAll dismisses posted notifications`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val shadowManager = shadowOf(notificationManager)
        val clock = Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.UTC)
        val scheduler = MobileReminderScheduler(context, clock, MobileModeStore.forTesting(initialCompanionMode = false))

        scheduler.showNotification(ReminderType.GOAL_REACHED)
        scheduler.showNotification(ReminderType.PROLONGED_PAUSE)
        scheduler.showNotification(ReminderType.MORNING)
        val goalActions = shadowManager.getNotification(ReminderType.GOAL_REACHED.requestCode).actions.map { it.title.toString() }
        val pauseActions = shadowManager.getNotification(ReminderType.PROLONGED_PAUSE.requestCode).actions.map { it.title.toString() }
        val morningActions = shadowManager.getNotification(ReminderType.MORNING.requestCode).actions.map { it.title.toString() }
        assertTrue(goalActions == listOf("Finish"))
        assertTrue(pauseActions == listOf("Resume", "Finish"))
        assertTrue(morningActions == listOf("Start"))

        scheduler.cancelAll()
        assertTrue(shadowManager.allNotifications.isEmpty())
    }

    @Test
    fun `sync keeps active goal notification when still wearing at goal and dismisses stale ones after finish`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val shadowManager = shadowOf(notificationManager)
        val start = Instant.parse("2026-12-20T00:00:00Z")
        val nowAtGoal = start.plusSeconds(16 * 3_600L)
        val clock = Clock.fixed(nowAtGoal, ZoneOffset.UTC)
        val scheduler = MobileReminderScheduler(context, clock, MobileModeStore.forTesting(initialCompanionMode = false))
        val settings = SnapshotSettings(goalHours = 15, goalNotifEnabled = true, morningNotifEnabled = true)

        val wearingAtGoal = CompanionSnapshot(
            revisionEpochMs = nowAtGoal.toEpochMilli(),
            settings = settings,
            sessions = listOf(
                SnapshotSession(
                    id = 1L,
                    startedAtEpochMs = start.toEpochMilli(),
                    endedAtEpochMs = null,
                    state = SnapshotSessionState.ACTIVE,
                    isManual = false,
                    segments = listOf(SnapshotSegment(start.toEpochMilli(), null)),
                ),
            ),
            spermTests = emptyList(),
        )

        scheduler.showNotification(ReminderType.GOAL_REACHED)
        scheduler.showNotification(ReminderType.MORNING)
        scheduler.sync(wearingAtGoal)
        val activeAfterSync = shadowManager.allNotifications.map { it.flags }
        assertTrue("GOAL_REACHED must stay posted while wearing past goal", shadowManager.getNotification(ReminderType.GOAL_REACHED.requestCode) != null)
        assertFalse("Stale MORNING must be dismissed while wearing", shadowManager.getNotification(ReminderType.MORNING.requestCode) != null)
        assertTrue(activeAfterSync.size == 1)

        val finished = wearingAtGoal.copy(
            sessions = listOf(
                wearingAtGoal.sessions.single().copy(
                    endedAtEpochMs = nowAtGoal.toEpochMilli(),
                    state = SnapshotSessionState.COMPLETED,
                    segments = listOf(SnapshotSegment(start.toEpochMilli(), nowAtGoal.toEpochMilli())),
                ),
            ),
        )
        scheduler.sync(finished)
        assertTrue("All notifications must be dismissed after session finishes", shadowManager.allNotifications.isEmpty())
    }

    @Test
    fun `sync uses exact alarm when permitted and falls back to inexact on denial or SecurityException`() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val alarmManager = mockk<AlarmManager>(relaxed = true)
        val wrappedContext = object : ContextWrapper(baseContext) {
            override fun getSystemService(name: String): Any? = if (name == ALARM_SERVICE) alarmManager else super.getSystemService(name)
        }
        val now = Instant.parse("2026-12-20T07:00:00Z")
        val scheduler = MobileReminderScheduler(wrappedContext, Clock.fixed(now, ZoneOffset.UTC), MobileModeStore.forTesting(initialCompanionMode = false))
        val snapshot = CompanionSnapshot(
            revisionEpochMs = now.toEpochMilli(),
            settings = SnapshotSettings(morningNotifEnabled = true, morningHour = 8, morningMinute = 0),
            sessions = emptyList(),
            spermTests = emptyList(),
        )

        every { alarmManager.canScheduleExactAlarms() } returns true
        scheduler.sync(snapshot)
        verify(exactly = 1) { alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, any(), any()) }
        verify(exactly = 0) { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, any(), any()) }

        every { alarmManager.canScheduleExactAlarms() } returns false
        scheduler.sync(snapshot)
        verify(exactly = 1) { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, any(), any()) }

        every { alarmManager.canScheduleExactAlarms() } returns true
        every { alarmManager.setExactAndAllowWhileIdle(any(), any(), any()) } throws SecurityException("revoked")
        scheduler.sync(snapshot)
        verify(exactly = 2) { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, any(), any()) }
    }

    @Test
    fun `ongoing notification respects PersistentNotifConfig for content, actions, idle, and lockscreen visibility`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val shadowManager = shadowOf(context.getSystemService(NotificationManager::class.java))
        val modeStore = MobileModeStore.forTesting(initialCompanionMode = false)
        val start = Instant.parse("2026-12-20T10:00:00Z")
        val now = start.plusSeconds(2 * 3_600L)
        val scheduler = MobileReminderScheduler(context, Clock.fixed(now, ZoneOffset.UTC), modeStore)

        val wearing = CompanionSnapshot(
            revisionEpochMs = now.toEpochMilli(),
            settings = SnapshotSettings(goalHours = 15),
            sessions = listOf(
                SnapshotSession(
                    id = 1L,
                    startedAtEpochMs = start.toEpochMilli(),
                    endedAtEpochMs = null,
                    state = SnapshotSessionState.ACTIVE,
                    isManual = false,
                    segments = listOf(SnapshotSegment(start.toEpochMilli(), null)),
                ),
            ),
            spermTests = emptyList(),
        )

        scheduler.sync(wearing)
        assertNull(shadowManager.getNotification(MobileReminderScheduler.ONGOING_NOTIF_ID))

        modeStore.setPersistentNotifConfig(PersistentNotifConfig(enabled = true))
        scheduler.sync(wearing)
        val wearingNotif = shadowManager.getNotification(MobileReminderScheduler.ONGOING_NOTIF_ID)
        assertNotNull(wearingNotif)
        assertTrue((wearingNotif.flags and Notification.FLAG_ONGOING_EVENT) != 0)
        assertTrue(wearingNotif.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals(Notification.VISIBILITY_PRIVATE, wearingNotif.visibility)
        val defaultBody = wearingNotif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        assertTrue(defaultBody.contains("13%"))
        assertTrue(defaultBody.contains("13h left"))
        assertTrue(defaultBody.contains("Goal 15h"))
        assertTrue(defaultBody.contains("Estimated end:"))
        assertEquals(listOf("Pause", "Finish"), wearingNotif.actions.map { it.title.toString() })

        modeStore.setPersistentNotifConfig(
            PersistentNotifConfig(
                enabled = true,
                showGoalInfo = false,
                showEstimatedEnd = false,
                showPauseResumeAction = false,
                showFinishAction = false,
                showOnLockscreen = true,
            ),
        )
        scheduler.sync(wearing)
        val minimalNotif = shadowManager.getNotification(MobileReminderScheduler.ONGOING_NOTIF_ID)
        assertEquals(Notification.VISIBILITY_PUBLIC, minimalNotif.visibility)
        assertEquals("13% · 13h left", minimalNotif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertTrue(minimalNotif.actions.isNullOrEmpty())

        modeStore.setPersistentNotifConfig(
            PersistentNotifConfig(
                enabled = true,
                showProgressPercent = false,
                showGoalInfo = true,
            ),
        )
        val paused = wearing.copy(
            sessions = listOf(
                wearing.sessions.single().copy(
                    state = SnapshotSessionState.PAUSED,
                    segments = listOf(SnapshotSegment(start.toEpochMilli(), now.toEpochMilli())),
                ),
            ),
        )
        scheduler.sync(paused)
        val pausedNotif = shadowManager.getNotification(MobileReminderScheduler.ONGOING_NOTIF_ID)
        assertNotNull(pausedNotif)
        assertFalse(pausedNotif.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals("02:00 · Goal 15h", pausedNotif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertEquals(listOf("Resume", "Finish"), pausedNotif.actions.map { it.title.toString() })

        val idle = paused.copy(
            sessions = listOf(
                paused.sessions.single().copy(
                    endedAtEpochMs = now.toEpochMilli(),
                    state = SnapshotSessionState.COMPLETED,
                ),
            ),
        )
        scheduler.sync(idle)
        assertNull(shadowManager.getNotification(MobileReminderScheduler.ONGOING_NOTIF_ID))

        modeStore.setPersistentNotifConfig(PersistentNotifConfig(enabled = true, showWhenIdle = true, showStartActionWhenIdle = true))
        scheduler.sync(idle)
        val idleNotif = shadowManager.getNotification(MobileReminderScheduler.ONGOING_NOTIF_ID)
        assertNotNull(idleNotif)
        assertEquals(listOf("Start"), idleNotif.actions.map { it.title.toString() })

        modeStore.setPersistentNotifConfig(PersistentNotifConfig(enabled = false))
        scheduler.sync(idle)
        assertNull(shadowManager.getNotification(MobileReminderScheduler.ONGOING_NOTIF_ID))
    }
}
