package com.diabb.precioustracker.mobile

import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WearProtocol
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class LocalSnapshotStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `save and load round trip updates state flow and clear removes file`() = runTest {
        val file = File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME)
        val store = LocalSnapshotStore.forTesting(file, UnconfinedTestDispatcher(testScheduler))
        val snapshot = CompanionSnapshot(
            protocolVersion = WearProtocol.PROTOCOL_VERSION,
            revisionEpochMs = 1_766_220_000_000L,
            settings = SnapshotSettings(goalHours = 16),
            sessions = emptyList(),
            spermTests = emptyList(),
        )

        assertFalse(store.isLoadedFlow.value)
        assertTrue(store.save(snapshot))
        assertTrue(store.isLoadedFlow.value)
        assertEquals(snapshot, store.snapshotFlow.value)

        val reloaded = LocalSnapshotStore.forTesting(file, UnconfinedTestDispatcher(testScheduler))
        assertFalse(reloaded.isLoadedFlow.value)
        assertEquals(snapshot, reloaded.load())
        assertTrue(reloaded.isLoadedFlow.value)

        reloaded.clear()
        assertFalse(file.exists())
        assertNull(reloaded.snapshotFlow.value)
        assertTrue(reloaded.isLoadedFlow.value)
    }

    @Test
    fun `corrupt json or unsupported protocol version returns null`() = runTest {
        val file = File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME)
        val store = LocalSnapshotStore.forTesting(file, UnconfinedTestDispatcher(testScheduler))

        file.writeText("{invalid-json")
        assertNull(store.load())

        val futureSnapshot = CompanionSnapshot(
            protocolVersion = 99,
            revisionEpochMs = 100L,
            settings = SnapshotSettings(),
            sessions = emptyList(),
            spermTests = emptyList(),
        )
        file.writeText(WearProtocol.JsonFormat.encodeToString(CompanionSnapshot.serializer(), futureSnapshot))
        assertNull(store.load())
    }

    @Test
    fun `mutate lazily loads persisted snapshot before applying command`() = runTest {
        val file = File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME)
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val existingSession = SnapshotSession(
            id = 42L,
            startedAtEpochMs = 1_000L,
            endedAtEpochMs = 5_000L,
            state = SnapshotSessionState.COMPLETED,
            isManual = true,
            segments = listOf(SnapshotSegment(1_000L, 5_000L)),
        )
        val initial = CompanionSnapshot(
            protocolVersion = WearProtocol.PROTOCOL_VERSION,
            revisionEpochMs = 1_000L,
            settings = SnapshotSettings(goalHours = 16),
            sessions = listOf(existingSession),
            spermTests = emptyList(),
        )
        assertTrue(LocalSnapshotStore.forTesting(file, dispatcher).save(initial))

        val coldStore = LocalSnapshotStore.forTesting(file, dispatcher)
        val fallback = CompanionSnapshot(
            protocolVersion = WearProtocol.PROTOCOL_VERSION,
            revisionEpochMs = 0L,
            settings = SnapshotSettings(),
            sessions = emptyList(),
            spermTests = emptyList(),
        )
        coldStore.mutate({ fallback }) { current ->
            current.copy(
                revisionEpochMs = 2_000L,
                settings = current.settings.copy(goalHours = 17),
            ) to Unit
        }

        val expected = initial.copy(revisionEpochMs = 2_000L, settings = SnapshotSettings(goalHours = 17))
        assertEquals(expected, coldStore.snapshotFlow.value)
        assertEquals(expected, LocalSnapshotStore.forTesting(file, dispatcher).load())
    }
}
