package com.diabb.precioustracker.mobile

import com.diabb.precioustracker.mobile.core.reminders.MobileReminderScheduler
import com.diabb.precioustracker.mobile.core.reminders.ReminderType
import com.diabb.precioustracker.shared.domain.SnapshotActiveProgress
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MobileReminderScheduleTest {
    private val zone = ZoneId.of("Europe/Paris")

    @Test
    fun `schedules goal and skips today morning when wearing`() {
        val now = LocalDate.of(2026, 12, 20).atTime(7, 0).atZone(zone).toInstant()
        val goalEnd = now.plusSeconds(8 * 3_600L)
        val progress = SnapshotActiveProgress(
            status = SnapshotWearStatus.WEARING,
            isGoalReached = false,
            estimatedGoalEnd = goalEnd,
        )
        val settings = SnapshotSettings(goalNotifEnabled = true, morningNotifEnabled = true, morningHour = 8, morningMinute = 0, eveningNotifEnabled = true)

        val result = MobileReminderScheduler.computeReminderSchedules(progress, settings, now, zone)
        assertEquals(goalEnd.toEpochMilli(), result[ReminderType.GOAL_REACHED])
        assertEquals(LocalDate.of(2026, 12, 21).atTime(8, 0).atZone(zone).toInstant().toEpochMilli(), result[ReminderType.MORNING])
        assertFalse(ReminderType.EVENING in result)
        assertFalse(ReminderType.PROLONGED_PAUSE in result)
    }

    @Test
    fun `schedules prolonged pause and evening when appropriate`() {
        val now = LocalDate.of(2026, 12, 20).atTime(10, 0).atZone(zone).toInstant()
        val pausedProgress = SnapshotActiveProgress(status = SnapshotWearStatus.PAUSED, pausedSince = now.minusSeconds(1_800L))
        val settings = SnapshotSettings(pauseNotifEnabled = true, eveningNotifEnabled = true, eveningHour = 21, eveningMinute = 0)

        val pausedResult = MobileReminderScheduler.computeReminderSchedules(pausedProgress, settings, now, zone)
        assertEquals(now.plusSeconds(5_400L).toEpochMilli(), pausedResult[ReminderType.PROLONGED_PAUSE])
        assertFalse(ReminderType.EVENING in pausedResult)

        val idleResult = MobileReminderScheduler.computeReminderSchedules(SnapshotActiveProgress(status = SnapshotWearStatus.IDLE), settings, now, zone)
        assertTrue(ReminderType.EVENING in idleResult)
        assertEquals(LocalDate.of(2026, 12, 20).atTime(21, 0).atZone(zone).toInstant().toEpochMilli(), idleResult[ReminderType.EVENING])
    }
}
