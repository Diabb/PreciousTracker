package com.diabb.precioustracker.mobile

import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.WatchBridge
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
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

        val repository = CompanionRepository(bridge, store, UnconfinedTestDispatcher(testScheduler))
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

        val repository = CompanionRepository(bridge, store, UnconfinedTestDispatcher(testScheduler))
        assertTrue(repository.requestSync())
        assertEquals(WatchCommand.RequestSnapshot, bridge.sentCommands.last())

        assertEquals(CommandStatus.OK, repository.sendCommand(WatchCommand.Start).status)
        assertEquals(WatchCommand.Start, bridge.sentCommands.last())

        assertTrue(repository.sendBackupImport("{}".encodeToByteArray()))
        assertEquals(1, bridge.importCalls)

        assertEquals(CommandStatus.OK, repository.sendCommand(WatchCommand.ClearAll).status)
        assertNull(repository.snapshotFlow.value)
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
