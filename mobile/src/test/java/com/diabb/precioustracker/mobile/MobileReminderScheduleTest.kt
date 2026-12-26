package com.diabb.precioustracker.mobile

import com.diabb.precioustracker.mobile.core.reminders.MobileReminderScheduler
import com.diabb.precioustracker.mobile.core.reminders.ReminderType
import com.diabb.precioustracker.shared.domain.SnapshotActiveProgress
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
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
        assertEquals(goalEnd.toEpochMilli() + 2_000L, result[ReminderType.GOAL_REACHED])
        assertEquals(LocalDate.of(2026, 12, 21).atTime(8, 0).atZone(zone).toInstant().toEpochMilli(), result[ReminderType.MORNING])
        assertEquals(LocalDate.of(2026, 12, 21).atTime(21, 0).atZone(zone).toInstant().toEpochMilli(), result[ReminderType.EVENING])
        assertFalse(ReminderType.PROLONGED_PAUSE in result)
    }

    @Test
    fun `schedules prolonged pause and skips today evening when already worn or active`() {
        val now = LocalDate.of(2026, 12, 20).atTime(10, 0).atZone(zone).toInstant()
        val tomorrowEvening = LocalDate.of(2026, 12, 21).atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
        val tomorrowMorning = LocalDate.of(2026, 12, 21).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        val pausedProgress = SnapshotActiveProgress(status = SnapshotWearStatus.PAUSED, pausedSince = now.minusSeconds(1_800L))
        val settings = SnapshotSettings(
            pauseNotifEnabled = true,
            morningNotifEnabled = true,
            morningHour = 8,
            morningMinute = 0,
            eveningNotifEnabled = true,
            eveningHour = 21,
            eveningMinute = 0,
        )

        val pausedResult = MobileReminderScheduler.computeReminderSchedules(pausedProgress, settings, now, zone)
        assertEquals(now.plusSeconds(5_400L).toEpochMilli(), pausedResult[ReminderType.PROLONGED_PAUSE])
        assertEquals(tomorrowMorning, pausedResult[ReminderType.MORNING])
        assertEquals(tomorrowEvening, pausedResult[ReminderType.EVENING])

        val idleWithWear = SnapshotActiveProgress(status = SnapshotWearStatus.IDLE, wornMillis = 3_600_000L)
        assertEquals(tomorrowEvening, MobileReminderScheduler.computeReminderSchedules(idleWithWear, settings, now, zone)[ReminderType.EVENING])

        val idleGoalReached = SnapshotActiveProgress(status = SnapshotWearStatus.IDLE, wornMillis = 54_000_000L, isGoalReached = true)
        assertEquals(tomorrowMorning, MobileReminderScheduler.computeReminderSchedules(idleGoalReached, settings, now, zone)[ReminderType.MORNING])

        val idleResult = MobileReminderScheduler.computeReminderSchedules(SnapshotActiveProgress(status = SnapshotWearStatus.IDLE), settings, now, zone)
        assertTrue(ReminderType.EVENING in idleResult)
        assertEquals(LocalDate.of(2026, 12, 20).atTime(21, 0).atZone(zone).toInstant().toEpochMilli(), idleResult[ReminderType.EVENING])

        val eveningDisabled = settings.copy(eveningNotifEnabled = false)
        val eveningDisabledResult = MobileReminderScheduler.computeReminderSchedules(
            SnapshotActiveProgress(status = SnapshotWearStatus.IDLE),
            eveningDisabled,
            now,
            zone,
        )
        assertFalse(ReminderType.EVENING in eveningDisabledResult)
    }

    @Test
    fun `daily lead advances early Doze wakeup and shouldNotify blocks stale alarms`() {
        val earlyWake = LocalDate.of(2026, 12, 20).atTime(7, 59).atZone(zone).toInstant()
        val settings = SnapshotSettings(morningNotifEnabled = true, morningHour = 8, morningMinute = 0, eveningNotifEnabled = true, eveningHour = 21)
        val result = MobileReminderScheduler.computeReminderSchedules(
            progress = SnapshotActiveProgress(status = SnapshotWearStatus.IDLE),
            settings = settings,
            now = earlyWake,
            zone = zone,
            minDailyLeadSeconds = 120L,
        )
        assertEquals(LocalDate.of(2026, 12, 21).atTime(8, 0).atZone(zone).toInstant().toEpochMilli(), result[ReminderType.MORNING])

        val completedStart = LocalDate.of(2026, 12, 20).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        val snapshotWithWear = CompanionSnapshot(
            revisionEpochMs = completedStart,
            settings = settings,
            sessions = listOf(
                SnapshotSession(
                    id = 1L,
                    startedAtEpochMs = completedStart,
                    endedAtEpochMs = completedStart + 3_600_000L,
                    state = SnapshotSessionState.COMPLETED,
                    isManual = false,
                    segments = listOf(SnapshotSegment(completedStart, completedStart + 3_600_000L)),
                ),
            ),
            spermTests = emptyList(),
        )
        assertFalse(MobileReminderScheduler.shouldNotify(ReminderType.EVENING, snapshotWithWear, earlyWake.plusSeconds(13 * 3_600L), zone))
        assertFalse(MobileReminderScheduler.shouldNotify(ReminderType.GOAL_REACHED, snapshotWithWear, earlyWake, zone))
    }
}
