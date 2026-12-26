package com.diabb.precioustracker.mobile

import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.datalayer.MobileWearableListenerService
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WearProtocol
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class MobileWearableListenerServiceTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `ingestSnapshotPayload ignores watch payload in autonomous mode`() = runTest {
        val store = LocalSnapshotStore.forTesting(
            File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME),
            UnconfinedTestDispatcher(testScheduler),
        )
        val localSnapshot = CompanionSnapshot(
            protocolVersion = WearProtocol.PROTOCOL_VERSION,
            revisionEpochMs = 100L,
            settings = SnapshotSettings(goalHours = 15),
            sessions = emptyList(),
            spermTests = emptyList(),
        )
        assertTrue(store.save(localSnapshot))
        val incoming = localSnapshot.copy(revisionEpochMs = 999L, settings = SnapshotSettings(goalHours = 18))
        val scheduler = FakeReminderScheduler()

        val ingested = MobileWearableListenerService.ingestSnapshotPayload(
            rawBytes = encodeSnapshot(incoming),
            isCompanionMode = false,
            snapshotStore = store,
            reminderScheduler = scheduler,
        )

        assertFalse(ingested)
        assertEquals(localSnapshot, store.snapshotFlow.value)
        assertEquals(0, scheduler.syncCalls)
    }

    @Test
    fun `ingestSnapshotPayload saves valid v1 snapshot and syncs reminders in companion mode`() = runTest {
        val store = LocalSnapshotStore.forTesting(
            File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME),
            UnconfinedTestDispatcher(testScheduler),
        )
        val incoming = CompanionSnapshot(
            protocolVersion = WearProtocol.PROTOCOL_VERSION,
            revisionEpochMs = 500L,
            settings = SnapshotSettings(goalHours = 16),
            sessions = emptyList(),
            spermTests = emptyList(),
        )
        val scheduler = FakeReminderScheduler()

        val ingested = MobileWearableListenerService.ingestSnapshotPayload(
            rawBytes = encodeSnapshot(incoming),
            isCompanionMode = true,
            snapshotStore = store,
            reminderScheduler = scheduler,
        )

        assertTrue(ingested)
        assertEquals(incoming, store.snapshotFlow.value)
        assertEquals(1, scheduler.syncCalls)
    }

    @Test
    fun `ingestSnapshotPayload rejects unsupported protocol version and preserves cache`() = runTest {
        val store = LocalSnapshotStore.forTesting(
            File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME),
            UnconfinedTestDispatcher(testScheduler),
        )
        val cached = CompanionSnapshot(
            protocolVersion = WearProtocol.PROTOCOL_VERSION,
            revisionEpochMs = 100L,
            settings = SnapshotSettings(goalHours = 15),
            sessions = emptyList(),
            spermTests = emptyList(),
        )
        assertTrue(store.save(cached))
        val unsupported = cached.copy(protocolVersion = 99, revisionEpochMs = 999L)
        val scheduler = FakeReminderScheduler()

        val ingested = MobileWearableListenerService.ingestSnapshotPayload(
            rawBytes = encodeSnapshot(unsupported),
            isCompanionMode = true,
            snapshotStore = store,
            reminderScheduler = scheduler,
        )

        assertFalse(ingested)
        assertEquals(cached, store.snapshotFlow.value)
        assertEquals(0, scheduler.syncCalls)
    }

    private fun encodeSnapshot(snapshot: CompanionSnapshot): ByteArray = WearProtocol.JsonFormat
        .encodeToString(CompanionSnapshot.serializer(), snapshot)
        .encodeToByteArray()
}
