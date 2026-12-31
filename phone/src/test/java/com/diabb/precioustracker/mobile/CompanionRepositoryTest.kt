package com.diabb.precioustracker.mobile

import android.content.ContentResolver
import android.net.Uri
import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.ImportBackupResult
import com.diabb.precioustracker.mobile.core.datalayer.MigrationConflictResolution
import com.diabb.precioustracker.mobile.core.datalayer.MigrationResult
import com.diabb.precioustracker.mobile.core.datalayer.WatchBridge
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.domain.LocalTrackingController
import com.diabb.precioustracker.mobile.core.reminders.ReminderScheduler
import com.diabb.precioustracker.shared.backup.BackupPayloadV1
import com.diabb.precioustracker.shared.backup.BackupSegment
import com.diabb.precioustracker.shared.backup.BackupSession
import com.diabb.precioustracker.shared.backup.BackupSettings
import com.diabb.precioustracker.shared.backup.BackupSpermTest
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SessionConflict
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import com.diabb.precioustracker.shared.protocol.WearProtocol
import io.mockk.every
import io.mockk.mockk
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
import java.io.ByteArrayInputStream
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

internal class FakeReminderScheduler : ReminderScheduler {
    var syncCalls = 0
    var cancelAllCalls = 0

    override fun sync(snapshot: CompanionSnapshot?, minDailyLeadSeconds: Long) {
        syncCalls++
    }

    override fun cancelAll() {
        cancelAllCalls++
    }
}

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
        val repository = CompanionRepository(bridge, store, controller, MobileModeStore.forTesting(true), FakeReminderScheduler(), dispatcher)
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
        val scheduler = FakeReminderScheduler()
        val repository = CompanionRepository(bridge, store, controller, MobileModeStore.forTesting(true), scheduler, dispatcher)
        assertTrue(repository.requestSync())
        assertEquals(WatchCommand.RequestSnapshot, bridge.sentCommands.last())

        assertEquals(CommandStatus.OK, repository.sendCommand(WatchCommand.Start).status)
        assertEquals(WatchCommand.Start, bridge.sentCommands.last())

        assertTrue(repository.sendBackupImport("{}".encodeToByteArray()))
        assertEquals(1, bridge.importCalls)

        assertEquals(CommandStatus.OK, repository.sendCommand(WatchCommand.ClearAll).status)
        assertNull(repository.snapshotFlow.value)
        assertEquals(1, scheduler.cancelAllCalls)
    }

    @Test
    fun `autonomous mode routes commands locally without touching watch bridge`() = runTest {
        val bridge = FakeWatchBridge(WatchConnectionState.WatchAppNotInstalled)
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, "local.json"), dispatcher)
        val controller = LocalTrackingController(store, Clock.fixed(Instant.parse("2026-12-20T08:00:00Z"), ZoneOffset.UTC))
        val repository = CompanionRepository(bridge, store, controller, MobileModeStore.forTesting(false), FakeReminderScheduler(), dispatcher)

        assertEquals(WatchConnectionState.AutonomousLocal, repository.connectionStateFlow.value)
        assertTrue(repository.requestSync())
        assertEquals(CommandStatus.OK, repository.sendCommand(WatchCommand.Start).status)
        assertEquals(1, repository.snapshotFlow.value?.sessions?.size)
        assertTrue(bridge.sentCommands.isEmpty())
    }

    @Test
    fun `autonomous backup import sanitizes settings, sessions and sperm tests`() = runTest {
        val bridge = FakeWatchBridge(WatchConnectionState.WatchAppNotInstalled)
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, "import.json"), dispatcher)
        val scheduler = FakeReminderScheduler()
        val controller = LocalTrackingController(store, Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.UTC))
        val repository = CompanionRepository(bridge, store, controller, MobileModeStore.forTesting(false), scheduler, dispatcher)

        val payload = BackupPayloadV1(
            exportedAtEpochMs = 20_000L,
            settings = BackupSettings(
                goalHours = 99,
                goalNotifEnabled = true,
                pauseNotifEnabled = true,
                morningNotifEnabled = false,
                morningHour = 30,
                morningMinute = 5,
            ),
            sessions = listOf(
                BackupSession(1_000L, 10_000L, true, listOf(BackupSegment(1_000L, 10_000L))),
                BackupSession(5_000L, 12_000L, true, listOf(BackupSegment(5_000L, 12_000L))),
            ),
            spermTests = listOf(
                BackupSpermTest(1_000L, -1.0, 10, 3, "bad"),
                BackupSpermTest(2_000L, 0.5, 20, 4, "valid"),
            ),
        )
        val encoded = WearProtocol.JsonFormat.encodeToString(BackupPayloadV1.serializer(), payload).encodeToByteArray()
        val uri = mockk<Uri>()
        val resolver = mockk<ContentResolver>()
        every { resolver.openInputStream(uri) } returns ByteArrayInputStream(encoded)

        assertEquals(ImportBackupResult.SENT, repository.importBackupFromUri(resolver, uri))
        val saved = requireNotNull(repository.snapshotFlow.value)
        assertEquals(DomainConstants.MAX_GOAL_HOURS, saved.settings.goalHours)
        assertEquals(23, saved.settings.morningHour)
        assertEquals(1, saved.sessions.size)
        assertEquals(1, saved.spermTests.size)
        assertEquals(1, scheduler.syncCalls)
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
        val scheduler = FakeReminderScheduler()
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
        assertEquals(0, scheduler.cancelAllCalls)

        repository.switchToAutonomousLocal()
        assertFalse(repository.isCompanionModeFlow.value)
        assertEquals(WatchConnectionState.AutonomousLocal, repository.connectionStateFlow.value)
        assertEquals(1, repository.snapshotFlow.value?.sessions?.size)
    }

    @Test
    fun `migration rejects when watch still has an open session`() = runTest {
        val bridge = FakeWatchBridge(WatchConnectionState.Connected("w-1", "Watch"))
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, "migrate_watch_open.json"), dispatcher)
        var now = Instant.parse("2026-12-20T08:00:00Z")
        val clock = object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId?) = this
            override fun instant(): Instant = now
        }
        val controller = LocalTrackingController(store, clock)
        val scheduler = FakeReminderScheduler()
        val repository = CompanionRepository(bridge, store, controller, MobileModeStore.forTesting(false), scheduler, dispatcher)

        repository.sendCommand(WatchCommand.Start)
        now = now.plusSeconds(3_600L)
        repository.sendCommand(WatchCommand.Finish)

        bridge.nextResponse = WatchResponse(
            status = CommandStatus.OK,
            watchInfo = WatchAppInfo(
                packageName = "com.diabb.precioustracker",
                versionName = "1.0.0",
                versionCode = 1L,
                signingCertSha256 = "abc",
                canRequestPackageInstalls = true,
                hasOpenSession = true,
            ),
        )

        assertEquals(MigrationResult.WATCH_ACTIVE_SESSION, repository.migrateToWatch(now.toEpochMilli()))
        assertFalse(repository.isCompanionModeFlow.value)
        assertEquals(0, bridge.importCalls)
        assertEquals(WatchCommand.GetWatchInfo, bridge.sentCommands.last())
    }

    @Test
    fun `migration exposes overlap conflicts and replaces conflicting watch sessions on request`() = runTest {
        val bridge = FakeWatchBridge(WatchConnectionState.Connected("w-1", "Watch"))
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, "migrate_conflicts.json"), dispatcher)
        var now = Instant.parse("2026-12-20T08:00:00Z")
        val clock = object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId?) = this
            override fun instant(): Instant = now
        }
        val controller = LocalTrackingController(store, clock)
        val scheduler = FakeReminderScheduler()
        val repository = CompanionRepository(bridge, store, controller, MobileModeStore.forTesting(false), scheduler, dispatcher)

        repository.sendCommand(WatchCommand.Start)
        now = now.plusSeconds(3_600L)
        repository.sendCommand(WatchCommand.Finish)

        val conflict = SessionConflict(
            phoneStartEpochMs = Instant.parse("2026-12-20T08:00:00Z").toEpochMilli(),
            phoneEndEpochMs = Instant.parse("2026-12-20T09:00:00Z").toEpochMilli(),
            watchStartEpochMs = Instant.parse("2026-12-20T08:00:00Z").toEpochMilli(),
            watchEndEpochMs = Instant.parse("2026-12-20T12:00:00Z").toEpochMilli(),
            watchSessionId = 42L,
        )
        bridge.nextResponse = WatchResponse(status = CommandStatus.OK, conflicts = listOf(conflict))

        assertEquals(MigrationResult.WATCH_OVERLAP_CONFLICTS, repository.migrateToWatch(now.toEpochMilli()))
        assertEquals(listOf(conflict), repository.pendingMigrationConflictsFlow.value)
        assertFalse(repository.isCompanionModeFlow.value)
        assertEquals(0, bridge.importCalls)

        bridge.nextResponse = WatchResponse(status = CommandStatus.OK)
        assertEquals(
            MigrationResult.SUCCESS,
            repository.migrateToWatch(now.toEpochMilli(), MigrationConflictResolution.REPLACE_WITH_PHONE),
        )
        assertTrue(repository.pendingMigrationConflictsFlow.value.isEmpty())
        assertTrue(repository.isCompanionModeFlow.value)
        assertFalse(bridge.sentCommands.any { it is WatchCommand.DeleteSession })
        assertEquals(1, bridge.importCalls)
        val importedPayload = WearProtocol.JsonFormat.decodeFromString(
            BackupPayloadV1.serializer(),
            bridge.lastImportBytes!!.decodeToString(),
        )
        assertEquals(listOf(42L), importedPayload.replaceSessionIds)
    }

    private class FakeWatchBridge(initialState: WatchConnectionState) : WatchBridge {
        val stateFlow = MutableStateFlow(initialState)
        val sentCommands = mutableListOf<WatchCommand>()
        var importCalls = 0
        var lastImportBytes: ByteArray? = null
        var nextResponse = WatchResponse(status = CommandStatus.OK)

        override val connectionState: Flow<WatchConnectionState> = stateFlow

        override suspend fun refreshConnectionState(): WatchConnectionState = stateFlow.value

        override suspend fun sendCommand(nodeId: String, command: WatchCommand): WatchResponse {
            sentCommands.add(command)
            return nextResponse
        }

        override suspend fun sendBackupImport(nodeId: String, rawJsonBytes: ByteArray): Boolean {
            importCalls++
            lastImportBytes = rawJsonBytes
            return true
        }
    }
}
