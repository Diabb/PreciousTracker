package com.diabb.precioustracker.mobile

import android.content.ContentResolver
import android.net.Uri
import app.cash.turbine.test
import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.data.MobileThemeMode
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.WatchBridge
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.domain.LocalTrackingController
import com.diabb.precioustracker.mobile.feature.settings.SettingsFeedback
import com.diabb.precioustracker.mobile.feature.settings.SettingsViewModel
import com.diabb.precioustracker.shared.backup.toBackupPayload
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import com.diabb.precioustracker.shared.protocol.WearProtocol
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = UnconfinedTestDispatcher()
    private val fixedNow = Instant.parse("2026-12-20T12:00:00Z")

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `settings validation, offline saf export, import rejection, and clear all work`() = runTest {
        val bridge = FakeBridge(WatchConnectionState.Connected("w1", "Pixel Watch"))
        val store = LocalSnapshotStore.forTesting(
            File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME),
            testDispatcher,
        )
        val snapshot = CompanionSnapshot(
            revisionEpochMs = fixedNow.toEpochMilli(),
            settings = SnapshotSettings(goalHours = 15),
            sessions = emptyList(),
            spermTests = emptyList(),
        )
        store.save(snapshot)

        val fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC)
        val repo = CompanionRepository(
            bridge,
            store,
            LocalTrackingController(store, fixedClock),
            MobileModeStore.forTesting(true),
            FakeReminderScheduler(),
            testDispatcher,
        )
        val noopInspector = object : com.diabb.precioustracker.mobile.core.update.WatchApkInspector {
            override suspend fun stageAndInspect(contentResolver: ContentResolver, uri: Uri) =
                com.diabb.precioustracker.mobile.core.update.ApkInspectionResult.Invalid
            override fun clearStaged() = Unit
        }
        val viewModel = SettingsViewModel(repo, com.diabb.precioustracker.mobile.core.data.MobileModeStore.forTesting(false), fixedClock, noopInspector)

        val outStream = ByteArrayOutputStream()
        val uri = mockk<Uri>()
        val resolver = mockk<ContentResolver>()
        every { resolver.openOutputStream(uri) } returns outStream
        val validBackup = WearProtocol.JsonFormat
            .encodeToString(com.diabb.precioustracker.shared.backup.BackupPayloadV1.serializer(), snapshot.toBackupPayload(fixedNow.toEpochMilli()))
            .encodeToByteArray()

        viewModel.feedbackEvents.test {
            viewModel.updateSettings(SnapshotSettings(goalHours = 30))
            assertEquals(SettingsFeedback.COMMAND_INVALID, awaitItem())

            viewModel.updateSettings(SnapshotSettings(goalHours = 16))
            assertEquals(SettingsFeedback.COMMAND_OK, awaitItem())

            bridge.stateFlow.value = WatchConnectionState.Disconnected
            viewModel.exportBackup(resolver, uri)
            assertEquals(SettingsFeedback.EXPORT_SUCCESS, awaitItem())
            assertTrue(outStream.toByteArray().isNotEmpty())

            bridge.stateFlow.value = WatchConnectionState.Connected("w1", "Pixel Watch")
            every { resolver.openInputStream(uri) } returns ByteArrayInputStream("{bad".encodeToByteArray())
            viewModel.importBackup(resolver, uri)
            assertEquals(SettingsFeedback.IMPORT_INVALID, awaitItem())

            val oversized = ByteArray(WearProtocol.MAX_TRANSFER_BYTES + 10) { 'a'.code.toByte() }
            every { resolver.openInputStream(uri) } returns ByteArrayInputStream(oversized)
            viewModel.importBackup(resolver, uri)
            assertEquals(SettingsFeedback.IMPORT_INVALID, awaitItem())

            every { resolver.openInputStream(uri) } returns ByteArrayInputStream(validBackup)
            viewModel.importBackup(resolver, uri)
            assertEquals(SettingsFeedback.IMPORT_SENT, awaitItem())

            viewModel.clearAll()
            assertEquals(SettingsFeedback.CLEARED, awaitItem())
            assertNull(repo.snapshotFlow.value)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `watch apk update validates signature and version then streams and clears staged apk`() = runTest {
        val watchInfo = com.diabb.precioustracker.shared.protocol.WatchAppInfo(
            packageName = "com.diabb.precioustracker.debug",
            versionName = "2.5.0",
            versionCode = 250L,
            signingCertSha256 = "abc123",
            canRequestPackageInstalls = true,
        )
        val bridge = FakeBridge(WatchConnectionState.Connected("w1", "Pixel Watch"), watchInfo = watchInfo)
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, "upd_snapshot.json"), testDispatcher)
        val fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC)
        val repo = CompanionRepository(
            bridge,
            store,
            LocalTrackingController(store, fixedClock),
            MobileModeStore.forTesting(true),
            FakeReminderScheduler(),
            testDispatcher,
        )
        val apkFile = tempFolder.newFile("update.apk").apply { writeBytes(ByteArray(128)) }
        var clearCalls = 0
        var nextInspection: com.diabb.precioustracker.mobile.core.update.ApkInspectionResult =
            com.diabb.precioustracker.mobile.core.update.ApkInspectionResult.Valid(
                com.diabb.precioustracker.mobile.core.update.StagedWatchApk(
                    file = apkFile,
                    info = com.diabb.precioustracker.shared.domain.StagedApkInfo(
                        packageName = watchInfo.packageName,
                        versionName = "2.6.0",
                        versionCode = 260L,
                        signingCertSha256 = "bad",
                        sizeBytes = 128L,
                    ),
                ),
            )
        val inspector = object : com.diabb.precioustracker.mobile.core.update.WatchApkInspector {
            override suspend fun stageAndInspect(contentResolver: ContentResolver, uri: Uri) = nextInspection
            override fun clearStaged() {
                clearCalls++
            }
        }
        val viewModel = SettingsViewModel(repo, com.diabb.precioustracker.mobile.core.data.MobileModeStore.forTesting(false), fixedClock, inspector)
        val resolver = mockk<ContentResolver>()
        val uri = mockk<Uri>()

        viewModel.uiState.test {
            awaitItem()
            viewModel.inspectWatchApk(resolver, uri)
            val rejected = awaitItem()
            assertEquals(
                com.diabb.precioustracker.shared.domain.WatchUpdateCheckResult.SignatureMismatch,
                rejected.watchUpdate.validationError,
            )
            assertTrue(clearCalls > 0)

            nextInspection = com.diabb.precioustracker.mobile.core.update.ApkInspectionResult.Valid(
                com.diabb.precioustracker.mobile.core.update.StagedWatchApk(
                    file = apkFile,
                    info = com.diabb.precioustracker.shared.domain.StagedApkInfo(
                        packageName = watchInfo.packageName,
                        versionName = "2.6.0",
                        versionCode = 260L,
                        signingCertSha256 = "ABC123",
                        sizeBytes = 128L,
                    ),
                ),
            )
            viewModel.inspectWatchApk(resolver, uri)
            val ready = awaitItem()
            assertEquals("2.6.0", ready.watchUpdate.pendingApk?.versionName)

            viewModel.confirmSendWatchApk()
            assertTrue(bridge.apkTransfers == 1)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `display preferences update theme mode and geek stats toggle`() = runTest {
        val bridge = FakeBridge(WatchConnectionState.AutonomousLocal)
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, "display_snapshot.json"), testDispatcher)
        val fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC)
        val modeStore = MobileModeStore.forTesting(false)
        val repo = CompanionRepository(
            bridge,
            store,
            LocalTrackingController(store, fixedClock),
            modeStore,
            FakeReminderScheduler(),
            testDispatcher,
        )
        val noopInspector = object : com.diabb.precioustracker.mobile.core.update.WatchApkInspector {
            override suspend fun stageAndInspect(contentResolver: ContentResolver, uri: Uri) =
                com.diabb.precioustracker.mobile.core.update.ApkInspectionResult.Invalid
            override fun clearStaged() = Unit
        }
        val viewModel = SettingsViewModel(repo, modeStore, fixedClock, noopInspector)

        viewModel.uiState.test {
            val initial = awaitItem()
            assertEquals(MobileThemeMode.SYSTEM, initial.themeMode)
            assertEquals(false, initial.geekStatsEnabled)

            viewModel.setThemeMode(MobileThemeMode.ALABASTER)
            assertEquals(MobileThemeMode.ALABASTER, awaitItem().themeMode)

            viewModel.setGeekStatsEnabled(true)
            assertTrue(awaitItem().geekStatsEnabled)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private class FakeBridge(state: WatchConnectionState, private val watchInfo: com.diabb.precioustracker.shared.protocol.WatchAppInfo? = null) :
        WatchBridge {
        val stateFlow = MutableStateFlow(state)
        var apkTransfers = 0

        override val connectionState: Flow<WatchConnectionState> = stateFlow

        override suspend fun refreshConnectionState(): WatchConnectionState = stateFlow.value

        override suspend fun sendCommand(nodeId: String, command: WatchCommand): WatchResponse = if (command is WatchCommand.GetWatchInfo) {
            WatchResponse(status = CommandStatus.OK, watchInfo = watchInfo)
        } else {
            WatchResponse(status = CommandStatus.OK)
        }

        override suspend fun sendBackupImport(nodeId: String, rawJsonBytes: ByteArray): Boolean = true

        override suspend fun sendWatchApk(nodeId: String, apkFile: File, onProgress: (Float) -> Unit): Boolean {
            apkTransfers++
            onProgress(1f)
            return true
        }
    }
}
