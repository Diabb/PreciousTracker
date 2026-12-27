package com.diabb.precioustracker.mobile

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.diabb.precioustracker.mobile.core.reminders.MobileReminderScheduler
import com.diabb.precioustracker.mobile.core.reminders.ReminderType
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import org.junit.Assert.assertFalse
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
        val scheduler = MobileReminderScheduler(context, clock)

        scheduler.showNotification(ReminderType.GOAL_REACHED)
        scheduler.showNotification(ReminderType.MORNING)
        assertTrue(shadowManager.allNotifications.isNotEmpty())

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
        val scheduler = MobileReminderScheduler(context, clock)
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
}
