package com.diabb.precioustracker.mobile

import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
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

        assertTrue(store.save(snapshot))
        assertEquals(snapshot, store.snapshotFlow.value)

        val reloaded = LocalSnapshotStore.forTesting(file, UnconfinedTestDispatcher(testScheduler))
        assertEquals(snapshot, reloaded.load())

        reloaded.clear()
        assertFalse(file.exists())
        assertNull(reloaded.snapshotFlow.value)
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
}
