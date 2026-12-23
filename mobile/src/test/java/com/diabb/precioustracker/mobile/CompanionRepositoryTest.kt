package com.diabb.precioustracker.mobile

import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.MigrationResult
import com.diabb.precioustracker.mobile.core.datalayer.WatchBridge
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.domain.LocalTrackingController
import com.diabb.precioustracker.mobile.core.reminders.MobileReminderScheduler
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class CompanionRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `offline mode blocks commands, refresh and import while preserving cache`() = runTest {
        val bridge = FakeWatchBridge(WatchConnectionState.Disconnected)
        val store = LocalSnapshotStore.forTesting(
            File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME),
            UnconfinedTestDispatcher(testScheduler),
        )
        val cached = CompanionSnapshot(
            revisionEpochMs = 100L,
            settings = SnapshotSettings(goalHours = 15),
            sessions = emptyList(),
            spermTests = emptyList(),
        )
        store.save(cached)

        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val controller = LocalTrackingController(store, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC))
        val repository = CompanionRepository(bridge, store, controller, MobileModeStore.forTesting(true), mockk(relaxed = true), dispatcher)
        assertEquals(CommandStatus.ERROR, repository.sendCommand(WatchCommand.Start).status)
        assertFalse(repository.requestSync())
        assertFalse(repository.sendBackupImport("{}".encodeToByteArray()))
        assertEquals(cached, repository.snapshotFlow.value)
        assertTrue(bridge.sentCommands.isEmpty())
    }

    @Test
    fun `connected mode syncs, forwards commands and clears cache on clear all`() = runTest {
        val bridge = FakeWatchBridge(WatchConnectionState.Connected("w-1", "Pixel Watch"))
        val store = LocalSnapshotStore.forTesting(
            File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME),
            UnconfinedTestDispatcher(testScheduler),
        )
        store.save(
            CompanionSnapshot(
                revisionEpochMs = 200L,
                settings = SnapshotSettings(goalHours = 15),
                sessions = emptyList(),
                spermTests = emptyList(),
            ),
        )

        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val controller = LocalTrackingController(store, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC))
        val scheduler = mockk<MobileReminderScheduler>(relaxed = true)
        val repository = CompanionRepository(bridge, store, controller, MobileModeStore.forTesting(true), scheduler, dispatcher)
        assertTrue(repository.requestSync())
        assertEquals(WatchCommand.RequestSnapshot, bridge.sentCommands.last())

        assertEquals(CommandStatus.OK, repository.sendCommand(WatchCommand.Start).status)
        assertEquals(WatchCommand.Start, bridge.sentCommands.last())

        assertTrue(repository.sendBackupImport("{}".encodeToByteArray()))
        assertEquals(1, bridge.importCalls)

        assertEquals(CommandStatus.OK, repository.sendCommand(WatchCommand.ClearAll).status)
        assertNull(repository.snapshotFlow.value)
        verify { scheduler.cancelAll() }
    }

    @Test
    fun `autonomous mode routes commands locally without touching watch bridge`() = runTest {
        val bridge = FakeWatchBridge(WatchConnectionState.WatchAppNotInstalled)
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, "local.json"), dispatcher)
        val controller = LocalTrackingController(store, Clock.fixed(Instant.parse("2026-12-20T08:00:00Z"), ZoneOffset.UTC))
        val repository = CompanionRepository(bridge, store, controller, MobileModeStore.forTesting(false), mockk(relaxed = true), dispatcher)

        assertEquals(WatchConnectionState.AutonomousLocal, repository.connectionStateFlow.value)
        assertTrue(repository.requestSync())
        assertEquals(CommandStatus.OK, repository.sendCommand(WatchCommand.Start).status)
        assertEquals(1, repository.snapshotFlow.value?.sessions?.size)
        assertTrue(bridge.sentCommands.isEmpty())
    }

    @Test
    fun `migration rejects active session, succeeds when completed, and switch back keeps cache`() = runTest {
        val bridge = FakeWatchBridge(WatchConnectionState.Connected("w-1", "Watch"))
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, "migrate.json"), dispatcher)
        var now = Instant.parse("2026-12-20T08:00:00Z")
        val clock = object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId?) = this
            override fun instant(): Instant = now
        }
        val controller = LocalTrackingController(store, clock)
        val scheduler = mockk<MobileReminderScheduler>(relaxed = true)
        val repository = CompanionRepository(bridge, store, controller, MobileModeStore.forTesting(false), scheduler, dispatcher)

        repository.sendCommand(WatchCommand.Start)
        assertEquals(MigrationResult.ACTIVE_SESSION_RUNNING, repository.migrateToWatch(now.toEpochMilli()))
        assertFalse(repository.isCompanionModeFlow.value)

        now = now.plusSeconds(3_600L)
        repository.sendCommand(WatchCommand.Finish)
        assertEquals(MigrationResult.SUCCESS, repository.migrateToWatch(now.toEpochMilli()))
        assertTrue(repository.isCompanionModeFlow.value)
        assertEquals(1, bridge.importCalls)
        assertEquals(WatchCommand.RequestSnapshot, bridge.sentCommands.last())
        verify(exactly = 0) { scheduler.cancelAll() }

        repository.switchToAutonomousLocal()
        assertFalse(repository.isCompanionModeFlow.value)
        assertEquals(WatchConnectionState.AutonomousLocal, repository.connectionStateFlow.value)
        assertEquals(1, repository.snapshotFlow.value?.sessions?.size)
    }

    private class FakeWatchBridge(initialState: WatchConnectionState) : WatchBridge {
        val stateFlow = MutableStateFlow(initialState)
        val sentCommands = mutableListOf<WatchCommand>()
        var importCalls = 0
        var nextResponse = WatchResponse(status = CommandStatus.OK)

        override val connectionState: Flow<WatchConnectionState> = stateFlow

        override suspend fun refreshConnectionState(): WatchConnectionState = stateFlow.value

        override suspend fun sendCommand(nodeId: String, command: WatchCommand): WatchResponse {
            sentCommands.add(command)
            return nextResponse
        }

        override suspend fun sendBackupImport(nodeId: String, rawJsonBytes: ByteArray): Boolean {
            importCalls++
            return true
        }
    }
}
