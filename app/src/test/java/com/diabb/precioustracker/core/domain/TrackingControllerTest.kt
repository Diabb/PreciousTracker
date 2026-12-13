package com.diabb.precioustracker.core.domain

import com.diabb.precioustracker.PreciousTestRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class TrackingControllerTest {
    @get:Rule
    val harness = PreciousTestRule(prefsFileName = "prefs.preferences_pb")

    @Test
    fun `togglePrimaryAction cycles idle to wearing to paused to wearing`() = runTest {
        assertEquals(WearStatus.IDLE, harness.controller.currentProgressSnapshot().status)

        harness.controller.togglePrimaryAction()
        assertEquals(WearStatus.WEARING, harness.controller.currentProgressSnapshot().status)

        harness.timeSource.advanceHours(2)
        harness.controller.togglePrimaryAction()
        assertEquals(WearStatus.PAUSED, harness.controller.currentProgressSnapshot().status)

        harness.timeSource.advanceHours(1)
        harness.controller.togglePrimaryAction()
        assertEquals(WearStatus.WEARING, harness.controller.currentProgressSnapshot().status)

        harness.controller.finish()
        assertEquals(WearStatus.IDLE, harness.controller.currentProgressSnapshot().status)
        assertEquals(2 * 3_600_000L, harness.controller.currentProgressSnapshot().wornMillis)
        assertEquals(4, harness.syncCalls)
    }

    @Test
    fun `addManualSession validates range future and overlap`() = runTest {
        val now = harness.timeSource.now()
        assertEquals(
            ManualSessionResult.InvalidRange,
            harness.controller.addManualSession(now.minusSeconds(100), now.minusSeconds(200)),
        )
        assertEquals(
            ManualSessionResult.FutureEnd,
            harness.controller.addManualSession(now.minusSeconds(100), now.plusSeconds(100)),
        )

        val start = now.minusSeconds(4 * 3600)
        val end = now.minusSeconds(2 * 3600)
        assertEquals(ManualSessionResult.Success, harness.controller.addManualSession(start, end))
        assertEquals(
            ManualSessionResult.Overlap,
            harness.controller.addManualSession(start.plusSeconds(1800), end.plusSeconds(1800)),
        )
    }

    @Test
    fun `currentProgressSnapshot accumulates overnight session continuously and resets after finish on next day`() = runTest {
        harness.timeSource.advanceHours(5) // 14:00
        harness.controller.start()
        harness.timeSource.advanceHours(14) // 04:00 next day => 14h worn
        val overnight = harness.controller.currentProgressSnapshot()
        assertEquals(WearStatus.WEARING, overnight.status)
        assertEquals(14 * 3_600_000L, overnight.wornMillis)
        assertEquals(false, overnight.isGoalReached)
        assertEquals(false, overnight.isOvertime24h)

        harness.timeSource.advanceHours(11) // 25h total continuous
        val overtime = harness.controller.currentProgressSnapshot()
        assertEquals(25 * 3_600_000L, overtime.wornMillis)
        assertEquals(true, overtime.isGoalReached)
        assertEquals(true, overtime.isOvertime24h)

        harness.controller.finish()
        val afterFinish = harness.controller.currentProgressSnapshot()
        assertEquals(WearStatus.IDLE, afterFinish.status)
        assertEquals(0L, afterFinish.wornMillis)
    }

    @Test
    fun `timezone change mid-session keeps active progress accurate across local date shift`() = runTest {
        harness.timeSource.zone = ZoneId.of("Europe/Paris")
        harness.timeSource.current = Instant.parse("2026-06-10T21:30:00Z") // 23:30 Paris
        harness.controller.start()

        harness.timeSource.zone = ZoneId.of("Asia/Tokyo") // shifts session start to 2026-06-11 06:30 JST
        harness.timeSource.advanceHours(4)
        val snapshot = harness.controller.currentProgressSnapshot()

        assertEquals(WearStatus.WEARING, snapshot.status)
        assertEquals(4 * WearEngine.MILLIS_PER_HOUR, snapshot.wornMillis)
        assertEquals(Instant.parse("2026-06-11T12:30:00Z"), snapshot.estimatedGoalEnd)
    }

    @Test
    fun `deleteSession dismisses active alerts only when deleting the active session`() = runTest {
        harness.controller.start()
        harness.timeSource.advanceHours(2)
        harness.controller.finish()
        val completedId = harness.db.sessionDao().getAllSessions().single().session.id
        val dismissBefore = harness.dismissAlertsCalls

        harness.timeSource.advanceHours(1)
        harness.controller.start()
        val activeId = harness.db.sessionDao().getActiveSession()!!.session.id

        harness.controller.deleteSession(completedId)
        assertEquals(dismissBefore, harness.dismissAlertsCalls)

        harness.controller.deleteSession(activeId)
        assertEquals(dismissBefore + 1, harness.dismissAlertsCalls)
    }

    @Test
    fun `clearAll cancels work then reschedules still-enabled daily reminders`() = runTest {
        harness.controller.start()
        harness.timeSource.advanceHours(1)

        harness.controller.clearAll()

        assertEquals(1, harness.cancelAllCalls)
        assertEquals(1, harness.reminderSyncCalls)
        assertEquals(0, harness.db.sessionDao().getAllSessions().size)
    }

    @Test
    fun `notification preference changes sync reminders without refreshing surfaces`() = runTest {
        val syncBefore = harness.syncCalls
        val remindersBefore = harness.reminderSyncCalls

        harness.controller.setGoalNotifEnabled(false)
        harness.controller.setPauseNotifEnabled(false)
        harness.controller.setMorningNotifEnabled(true)
        harness.controller.setMorningReminderTime(7, 30)
        harness.controller.setEveningNotifEnabled(true)
        harness.controller.setEveningReminderTime(21, 15)

        assertEquals(syncBefore, harness.syncCalls)
        assertEquals(remindersBefore + 6, harness.reminderSyncCalls)
    }

    @Test
    fun `removeWearTime validates range future and no overlap`() = runTest {
        val now = harness.timeSource.now()
        assertEquals(
            RemoveWearTimeResult.InvalidRange,
            harness.controller.removeWearTime(now.minusSeconds(100), now.minusSeconds(200)),
        )
        assertEquals(
            RemoveWearTimeResult.FutureEnd,
            harness.controller.removeWearTime(now.minusSeconds(100), now.plusSeconds(100)),
        )
        assertEquals(
            RemoveWearTimeResult.NoOverlap,
            harness.controller.removeWearTime(now.minusSeconds(7200), now.minusSeconds(3600)),
        )
    }

    @Test
    fun `removeWearTime splits completed session persists segments and syncs surfaces`() = runTest {
        val start = Instant.parse("2026-11-28T02:00:00Z")
        val end = Instant.parse("2026-11-28T08:00:00Z")
        assertEquals(ManualSessionResult.Success, harness.controller.addManualSession(start, end))
        val syncBefore = harness.syncCalls

        val result = harness.controller.removeWearTime(
            start = Instant.parse("2026-11-28T04:00:00Z"),
            end = Instant.parse("2026-11-28T05:30:00Z"),
        )

        assertEquals(RemoveWearTimeResult.Success, result)
        assertEquals(syncBefore + 1, harness.syncCalls)
        val stored = harness.db.sessionDao().getAllSessions().single()
        assertEquals(2, stored.segments.size)
        assertEquals(
            (4 * 60 + 30) * 60_000L,
            harness.controller.currentProgressSnapshot().wornMillis,
        )
    }

    @Test
    fun `removeWearTime splits active session then pauses and deletes with alert dismissal`() = runTest {
        harness.controller.start() // 09:00
        harness.timeSource.advanceHours(5) // 14:00
        val dismissBefore = harness.dismissAlertsCalls

        val split = harness.controller.removeWearTime(
            start = Instant.parse("2026-11-28T11:00:00Z"),
            end = Instant.parse("2026-11-28T12:00:00Z"),
        )
        assertEquals(RemoveWearTimeResult.Success, split)
        val afterSplit = harness.controller.currentProgressSnapshot()
        assertEquals(WearStatus.WEARING, afterSplit.status)
        assertEquals(4 * WearEngine.MILLIS_PER_HOUR, afterSplit.wornMillis)
        assertEquals(dismissBefore, harness.dismissAlertsCalls)

        val cutToNow = harness.controller.removeWearTime(
            start = Instant.parse("2026-11-28T13:00:00Z"),
            end = Instant.parse("2026-11-28T14:00:00Z"),
        )
        assertEquals(RemoveWearTimeResult.Success, cutToNow)
        val afterCut = harness.controller.currentProgressSnapshot()
        assertEquals(WearStatus.PAUSED, afterCut.status)
        assertEquals(3 * WearEngine.MILLIS_PER_HOUR, afterCut.wornMillis)

        val removeAll = harness.controller.removeWearTime(
            start = Instant.parse("2026-11-28T09:00:00Z"),
            end = Instant.parse("2026-11-28T14:00:00Z"),
        )
        assertEquals(RemoveWearTimeResult.Success, removeAll)
        assertEquals(WearStatus.IDLE, harness.controller.currentProgressSnapshot().status)
        assertEquals(0L, harness.controller.currentProgressSnapshot().wornMillis)
        assertEquals(dismissBefore + 1, harness.dismissAlertsCalls)
    }
}
