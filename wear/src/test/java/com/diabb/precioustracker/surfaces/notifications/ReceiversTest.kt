package com.diabb.precioustracker.surfaces.notifications

import android.content.Intent
import com.diabb.precioustracker.PreciousTestRule
import com.diabb.precioustracker.core.domain.WearStatus
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReceiversTest {
    @get:Rule
    val harness = PreciousTestRule(prefsFileName = "receivers_prefs.preferences_pb")

    @Test
    fun `notification actions start, resume, finish and dismiss alerts while ignoring unknown actions`() = runTest {
        val notifications = mockk<NotificationDispatcher>(relaxed = true)
        val receiver = NotificationActionReceiver().apply {
            controller = harness.controller
            this.notifications = notifications
            ioDispatcher = harness.dispatcher
        }

        receiver.handleAction("com.diabb.precioustracker.action.UNKNOWN")
        assertEquals(WearStatus.IDLE, harness.controller.currentProgressSnapshot().status)
        verify(exactly = 0) { notifications.dismissAll() }

        receiver.handleAction(NotificationActionReceiver.ACTION_START)
        assertEquals(WearStatus.WEARING, harness.controller.currentProgressSnapshot().status)
        verify(exactly = 1) { notifications.dismissAll() }

        harness.timeSource.advanceHours(1)
        harness.controller.pause()
        assertEquals(WearStatus.PAUSED, harness.controller.currentProgressSnapshot().status)

        receiver.handleAction(NotificationActionReceiver.ACTION_RESUME)
        assertEquals(WearStatus.WEARING, harness.controller.currentProgressSnapshot().status)
        verify(exactly = 2) { notifications.dismissAll() }

        receiver.handleAction(NotificationActionReceiver.ACTION_FINISH)
        assertEquals(WearStatus.IDLE, harness.controller.currentProgressSnapshot().status)
        verify(exactly = 3) { notifications.dismissAll() }
    }

    @Test
    fun `system time change receiver resyncs only on allowed system broadcasts`() = runTest {
        val receiver = SystemTimeChangeReceiver().apply {
            controller = harness.controller
            ioDispatcher = harness.dispatcher
        }

        receiver.handleAction(null)
        receiver.handleAction("android.intent.action.BATTERY_LOW")
        assertEquals(0, harness.syncCalls)
        assertEquals(0, harness.reminderSyncCalls)

        val expectedActions = listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
        expectedActions.forEachIndexed { index, action ->
            receiver.handleAction(action)
            assertEquals(index + 1, harness.syncCalls)
            assertEquals(index + 1, harness.reminderSyncCalls)
        }
    }
}
