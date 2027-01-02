package com.diabb.precioustracker.mobile

import android.content.ContentResolver
import android.net.Uri
import app.cash.turbine.test
import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.data.MobileThemeMode
import com.diabb.precioustracker.mobile.core.data.PersistentNotifConfig
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.update.ApkInspectionResult
import com.diabb.precioustracker.mobile.core.update.StagedWatchApk
import com.diabb.precioustracker.mobile.core.update.WatchApkInspector
import com.diabb.precioustracker.mobile.core.update.WatchUpdateStatusHub
import com.diabb.precioustracker.mobile.feature.settings.SettingsFeedback
import com.diabb.precioustracker.mobile.feature.settings.SettingsViewModel
import com.diabb.precioustracker.shared.backup.BackupPayloadV1
import com.diabb.precioustracker.shared.backup.toBackupPayload
import com.diabb.precioustracker.shared.domain.StagedApkInfo
import com.diabb.precioustracker.shared.domain.WatchUpdateCheckResult
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WearProtocol
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val testDispatcher get() = mainDispatcherRule.testDispatcher
    private val fixedNow = Instant.parse("2026-12-20T12:00:00Z")

    private val noopInspector = object : WatchApkInspector {
        override suspend fun stageAndInspect(contentResolver: ContentResolver, uri: Uri) = ApkInspectionResult.Invalid
        override suspend fun inspectFile(file: File, fileSha256: String) = ApkInspectionResult.Invalid
        override fun clearStaged() = Unit
    }

    @Test
    fun `settings validation, offline saf export, import rejection, and clear all work`() = runTest {
        val bridge = FakeWatchBridge(WatchConnectionState.Connected("w1", "Pixel Watch"))
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME), testDispatcher)
        val snapshot = CompanionSnapshot(
            revisionEpochMs = fixedNow.toEpochMilli(),
            settings = SnapshotSettings(goalHours = 15),
            sessions = emptyList(),
            spermTests = emptyList(),
        )
        store.save(snapshot)

        val fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC)
        val repo = testCompanionRepository(bridge, store, fixedClock, MobileModeStore.forTesting(true), testDispatcher)
        val viewModel = SettingsViewModel(repo, MobileModeStore.forTesting(false), FakeReminderScheduler(), fixedClock, noopInspector, WatchUpdateStatusHub())

        val outStream = ByteArrayOutputStream()
        val uri = mockk<Uri>()
        val resolver = mockk<ContentResolver>()
        every { resolver.openOutputStream(uri) } returns outStream
        val validBackup = WearProtocol.JsonFormat
            .encodeToString(BackupPayloadV1.serializer(), snapshot.toBackupPayload(fixedNow.toEpochMilli()))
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
        val watchInfo = WatchAppInfo(
            packageName = "com.diabb.precioustracker.debug",
            versionName = "2.5.0",
            versionCode = 250L,
            signingCertSha256 = "abc123",
            canRequestPackageInstalls = true,
        )
        val bridge = FakeWatchBridge(WatchConnectionState.Connected("w1", "Pixel Watch"), watchInfo = watchInfo)
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, "upd_snapshot.json"), testDispatcher)
        val fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC)
        val repo = testCompanionRepository(bridge, store, fixedClock, MobileModeStore.forTesting(true), testDispatcher)
        val apkFile = tempFolder.newFile("update.apk").apply { writeBytes(ByteArray(128)) }
        var clearCalls = 0
        var nextInspection: ApkInspectionResult = ApkInspectionResult.Valid(
            StagedWatchApk(
                file = apkFile,
                info = StagedApkInfo(
                    packageName = watchInfo.packageName,
                    versionName = "2.6.0",
                    versionCode = 260L,
                    signingCertSha256 = "bad",
                    sizeBytes = 128L,
                ),
            ),
        )
        val inspector = object : WatchApkInspector {
            override suspend fun stageAndInspect(contentResolver: ContentResolver, uri: Uri) = nextInspection
            override suspend fun inspectFile(file: File, fileSha256: String) = nextInspection
            override fun clearStaged() {
                clearCalls++
            }
        }
        val viewModel = SettingsViewModel(repo, MobileModeStore.forTesting(false), FakeReminderScheduler(), fixedClock, inspector, WatchUpdateStatusHub())
        val resolver = mockk<ContentResolver>()
        val uri = mockk<Uri>()

        viewModel.uiState.test {
            awaitItem()
            viewModel.inspectWatchApk(resolver, uri)
            val rejected = awaitItem()
            assertEquals(WatchUpdateCheckResult.SignatureMismatch, rejected.watchUpdate.validationError)
            assertTrue(clearCalls > 0)

            nextInspection = ApkInspectionResult.Valid(
                StagedWatchApk(
                    file = apkFile,
                    info = StagedApkInfo(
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
        val bridge = FakeWatchBridge(WatchConnectionState.AutonomousLocal)
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, "display_snapshot.json"), testDispatcher)
        val fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC)
        val modeStore = MobileModeStore.forTesting(false)
        val repo = testCompanionRepository(bridge, store, fixedClock, modeStore, testDispatcher)
        val scheduler = FakeReminderScheduler()
        val viewModel = SettingsViewModel(repo, modeStore, scheduler, fixedClock, noopInspector, WatchUpdateStatusHub())

        viewModel.uiState.test {
            val initial = awaitItem()
            assertEquals(MobileThemeMode.SYSTEM, initial.themeMode)
            assertFalse(initial.oledBlackEnabled)
            assertFalse(initial.geekStatsEnabled)
            assertEquals(PersistentNotifConfig(), initial.persistentNotifConfig)

            viewModel.setOledBlackEnabled(true)
            assertTrue(awaitItem().oledBlackEnabled)

            viewModel.setThemeMode(MobileThemeMode.ALABASTER)
            assertEquals(MobileThemeMode.ALABASTER, awaitItem().themeMode)

            viewModel.setGeekStatsEnabled(true)
            assertTrue(awaitItem().geekStatsEnabled)

            val syncsBefore = scheduler.syncCalls
            val updatedConfig = PersistentNotifConfig(enabled = true, showWhenIdle = true, showOnLockscreen = true)
            viewModel.updatePersistentNotifConfig(updatedConfig)
            assertEquals(updatedConfig, awaitItem().persistentNotifConfig)
            assertEquals(syncsBefore + 1, scheduler.syncCalls)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(MobileThemeMode.OBSIDIAN, MobileThemeMode.fromStorage("OLED"))
    }
}
