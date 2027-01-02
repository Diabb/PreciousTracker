package com.diabb.precioustracker.mobile

import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.domain.LocalTrackingController
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchCommand
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class LocalTrackingControllerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `lifecycle enforces single active session and clamps resume against backward clock jump`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val file = tempFolder.newFile("state.json")
        val store = LocalSnapshotStore.forTesting(file, dispatcher)
        var now = Instant.parse("2026-12-20T08:00:00Z")
        val clock = object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId?) = this
            override fun instant(): Instant = now
        }
        val controller = LocalTrackingController(store, clock)

        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.Start).status)
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.Start).status)
        assertEquals(1, store.snapshotFlow.value?.sessions?.size)

        val pausedAt = now.plusSeconds(3_600L)
        now = pausedAt
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.Pause).status)
        assertEquals(SnapshotSessionState.PAUSED, store.snapshotFlow.value?.sessions?.single()?.state)

        // Simulate backward NTP jump on resume.
        now = pausedAt.minusSeconds(1_800L)
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.Resume).status)
        val session = store.snapshotFlow.value?.sessions?.single()
        assertEquals(SnapshotSessionState.ACTIVE, session?.state)
        assertEquals(2, session?.segments?.size)
        assertEquals(pausedAt.toEpochMilli(), session?.segments?.last()?.startedAtEpochMs)

        now = pausedAt.plusSeconds(3_600L)
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.Finish).status)
        assertEquals(SnapshotSessionState.COMPLETED, store.snapshotFlow.value?.sessions?.single()?.state)
    }

    @Test
    fun `resumeAt extends paused session, clamps bounds, and rejects when not paused`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val file = tempFolder.newFile("resume_at.json")
        val store = LocalSnapshotStore.forTesting(file, dispatcher)
        var now = Instant.parse("2026-12-20T12:00:00Z")
        val clock = object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId) = this
            override fun instant() = now
        }
        val controller = LocalTrackingController(store, clock)

        // Rejected when no paused session exists.
        assertEquals(CommandStatus.INVALID_RANGE, controller.execute(WatchCommand.ResumeAt(now.toEpochMilli() - 60_000L)).status)

        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.Start).status)
        val pausedAt = now.plusSeconds(3_600L)
        now = pausedAt
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.Pause).status)

        // Requested start before pausedAt (1h ago when pause is only 15m) clamps to pausedAt without overlap.
        now = pausedAt.plusSeconds(900L)
        val oneHourAgoMs = now.minusSeconds(3_600L).toEpochMilli()
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.ResumeAt(oneHourAgoMs)).status)
        val session = store.snapshotFlow.value?.sessions?.single()
        assertEquals(1, store.snapshotFlow.value?.sessions?.size)
        assertEquals(SnapshotSessionState.ACTIVE, session?.state)
        assertEquals(false, session?.isManual)
        assertEquals(2, session?.segments?.size)
        assertEquals(pausedAt.toEpochMilli(), session?.segments?.last()?.startedAtEpochMs)
    }

    @Test
    fun `manual session, target-day removal, sperm test, settings validation and clear all work locally`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val file = tempFolder.newFile("state2.json")
        val store = LocalSnapshotStore.forTesting(file, dispatcher)
        val base = Instant.parse("2026-12-20T18:00:00Z")
        val clock = Clock.fixed(base, ZoneOffset.UTC)
        val controller = LocalTrackingController(store, clock)
        val h = DomainConstants.MILLIS_PER_HOUR
        val prevDayStart = Instant.parse("2026-12-19T22:00:00Z").toEpochMilli()
        val prevDayEnd = Instant.parse("2026-12-20T02:00:00Z").toEpochMilli()
        val start = Instant.parse("2026-12-20T08:00:00Z").toEpochMilli()

        assertEquals(CommandStatus.FUTURE_END, controller.execute(WatchCommand.AddManualSession(start, base.toEpochMilli() + h)).status)
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.AddManualSession(prevDayStart, prevDayEnd)).status)
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.AddManualSession(start, start + 4 * h)).status)
        assertEquals(CommandStatus.OVERLAP, controller.execute(WatchCommand.AddManualSession(start + h, start + 2 * h)).status)

        val todayEpochDay = LocalDate.of(2026, 12, 20).toEpochDay()
        assertEquals(
            CommandStatus.NO_OVERLAP,
            controller.execute(WatchCommand.RemoveWearTime(prevDayEnd - h, prevDayEnd, targetDateEpochDay = todayEpochDay)).status,
        )
        assertEquals(
            CommandStatus.OK,
            controller.execute(WatchCommand.RemoveWearTime(prevDayEnd - h, prevDayEnd, targetDateEpochDay = null)).status,
        )
        assertEquals(prevDayEnd - h, store.snapshotFlow.value?.sessions?.first { it.startedAtEpochMs == prevDayStart }?.endedAtEpochMs)
        assertEquals(CommandStatus.NO_OVERLAP, controller.execute(WatchCommand.RemoveWearTime(start + 5 * h, start + 6 * h)).status)
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.RemoveWearTime(start + h, start + 2 * h)).status)
        assertEquals(2, store.snapshotFlow.value?.sessions?.first { it.startedAtEpochMs == start }?.segments?.size)

        assertEquals(CommandStatus.INVALID_RANGE, controller.execute(WatchCommand.SetNextTestOverride(0L)).status)
        assertEquals(CommandStatus.INVALID_RANGE, controller.execute(WatchCommand.SetNextTestOverride(-1_000L)).status)
        assertNull(store.snapshotFlow.value?.settings?.nextTestOverrideEpochMs)
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.SetNextTestOverride(base.toEpochMilli() + 86_400_000L)).status)
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.SetNextTestOverride(null)).status)
        assertNull(store.snapshotFlow.value?.settings?.nextTestOverrideEpochMs)
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.SetNextTestOverride(base.toEpochMilli() + 86_400_000L)).status)
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.AddSpermTest(start, 0.4, 20, 3, "Note")).status)
        assertNull(store.snapshotFlow.value?.settings?.nextTestOverrideEpochMs)
        val createdTestId = store.snapshotFlow.value?.spermTests?.single()?.id ?: 0L
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.UpdateSpermTest(createdTestId, start, 0.2, 15, 4, "Edited")).status)
        assertEquals(0.2, store.snapshotFlow.value?.spermTests?.single()?.concentrationMillionPerMl ?: 0.0, 0.001)
        assertEquals(CommandStatus.INVALID_PAYLOAD, controller.execute(WatchCommand.UpdateSpermTest(999L, start, 0.2, 15, 4, "Missing")).status)

        assertEquals(CommandStatus.INVALID_RANGE, controller.execute(WatchCommand.UpdateSettings(SnapshotSettings(morningHour = 24))).status)
        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.UpdateSettings(SnapshotSettings(goalHours = 16, morningNotifEnabled = true))).status)
        assertEquals(16, store.snapshotFlow.value?.settings?.goalHours)

        assertEquals(CommandStatus.OK, controller.execute(WatchCommand.ClearAll).status)
        assertTrue(store.snapshotFlow.value?.sessions.orEmpty().isEmpty())
        assertTrue(store.snapshotFlow.value?.spermTests.orEmpty().isEmpty())
        assertEquals(16, store.snapshotFlow.value?.settings?.goalHours)
        assertEquals(true, store.snapshotFlow.value?.settings?.morningNotifEnabled)
        assertNull(store.snapshotFlow.value?.settings?.nextTestOverrideEpochMs)
    }
}
