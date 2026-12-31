package com.diabb.precioustracker.surfaces.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.test.core.app.ApplicationProvider
import com.diabb.precioustracker.R
import com.diabb.precioustracker.shared.domain.WatchUpdateCheckResult
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WatchUpdateStage
import com.diabb.precioustracker.shared.protocol.WatchUpdateStatusPayload
import com.diabb.precioustracker.shared.protocol.WearProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
class WatchUpdateManagerTest {
    private val fakeInfoProvider = object : WatchAppInfoProvider {
        override fun currentAppInfo(): WatchAppInfo = WatchAppInfo(
            packageName = "com.diabb.precioustracker.debug",
            versionName = "2.5.0",
            versionCode = 250L,
            signingCertSha256 = "abc123",
            canRequestPackageInstalls = true,
        )
    }

    @Test
    fun `receiveApkStream rejects invalid and empty streams and cleans temp file`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = WatchUpdateManager(context, fakeInfoProvider)
        val tmpFile = File(File(context.cacheDir, WatchUpdateManager.UPDATES_DIR), WatchUpdateManager.TEMP_APK_NAME)

        assertEquals(WatchUpdateCheckResult.InvalidApk, manager.receiveApkStream(ByteArrayInputStream(ByteArray(0))))
        assertFalse(tmpFile.exists())
        assertNull(manager.pendingApkFile())

        assertEquals(WatchUpdateCheckResult.InvalidApk, manager.receiveApkStream(ByteArrayInputStream("not-an-apk".encodeToByteArray())))
        assertFalse(tmpFile.exists())
        assertNull(manager.pendingApkFile())
    }

    @Test
    fun `receiveApkStream rejects oversized stream without keeping temp file`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = WatchUpdateManager(context, fakeInfoProvider)
        val oversizedStream = object : InputStream() {
            private var remaining = WearProtocol.MAX_APK_TRANSFER_BYTES.toLong() + 1024L

            override fun read(): Int = if (remaining > 0L) {
                remaining--
                1
            } else {
                -1
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (remaining <= 0L) return -1
                val chunk = minOf(remaining, len.toLong()).toInt()
                remaining -= chunk
                return chunk
            }
        }

        assertEquals(WatchUpdateCheckResult.TooLarge, manager.receiveApkStream(oversizedStream))
        val tmpFile = File(File(context.cacheDir, WatchUpdateManager.UPDATES_DIR), WatchUpdateManager.TEMP_APK_NAME)
        assertFalse(tmpFile.exists())
        assertNull(manager.inspectPendingApk())
    }

    @Test
    fun `clearPendingUpdate deletes staged and temp files`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = WatchUpdateManager(context, fakeInfoProvider)
        val dir = File(context.cacheDir, WatchUpdateManager.UPDATES_DIR).apply { mkdirs() }
        val staged = File(dir, WatchUpdateManager.PENDING_APK_NAME).apply { writeText("x") }
        val tmp = File(dir, WatchUpdateManager.TEMP_APK_NAME).apply { writeText("y") }

        manager.clearPendingUpdate()
        assertFalse(staged.exists())
        assertFalse(tmp.exists())
    }

    @Test
    fun `install feedback lifecycle and status payload encoding work`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = WatchUpdateManager(context, fakeInfoProvider)

        assertNull(manager.installFeedback.value)
        manager.recordInstallFeedback(WatchInstallFeedback.StorageFull)
        assertEquals(WatchInstallFeedback.StorageFull, manager.installFeedback.value)
        manager.consumeInstallFeedback()
        assertNull(manager.installFeedback.value)

        val payload = WatchUpdateStatusPayload(
            stage = WatchUpdateStage.INSTALL_FAILED,
            versionName = "2.6.2",
            versionCode = 262L,
            detail = "disk full",
            installStatusCode = PackageInstaller.STATUS_FAILURE_STORAGE,
        )
        val encoded = manager.encodeStatusPayload(payload)
        val decoded = WearProtocol.JsonFormat.decodeFromString(WatchUpdateStatusPayload.serializer(), encoded.decodeToString())
        assertEquals(payload, decoded)
        assertFalse(manager.launchPackageInstaller())
    }

    @Test
    fun `WatchUpdateResultReceiver maps PackageInstaller statuses and records feedback`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = WatchUpdateManager(context, fakeInfoProvider)
        val receiver = WatchUpdateResultReceiver().apply { watchUpdateManager = manager }

        assertEquals(
            Triple(WatchInstallFeedback.Cancelled, WatchUpdateStage.INSTALL_CANCELLED, R.string.watch_update_err_cancelled),
            receiver.mapFailureStatus(PackageInstaller.STATUS_FAILURE_ABORTED, null),
        )
        assertEquals(
            Triple(WatchInstallFeedback.StorageFull, WatchUpdateStage.INSTALL_FAILED, R.string.watch_update_err_storage),
            receiver.mapFailureStatus(PackageInstaller.STATUS_FAILURE_STORAGE, null),
        )
        assertEquals(
            Triple(WatchInstallFeedback.Incompatible, WatchUpdateStage.INSTALL_FAILED, R.string.watch_update_err_incompatible),
            receiver.mapFailureStatus(PackageInstaller.STATUS_FAILURE_INCOMPATIBLE, null),
        )
        assertEquals(
            Triple(WatchInstallFeedback.Incompatible, WatchUpdateStage.INSTALL_FAILED, R.string.watch_update_err_incompatible),
            receiver.mapFailureStatus(PackageInstaller.STATUS_FAILURE_CONFLICT, null),
        )
        assertEquals(
            Triple(WatchInstallFeedback.Blocked, WatchUpdateStage.INSTALL_FAILED, R.string.watch_update_err_blocked),
            receiver.mapFailureStatus(PackageInstaller.STATUS_FAILURE_BLOCKED, null),
        )
        assertEquals(
            Triple(WatchInstallFeedback.Failed("boom"), WatchUpdateStage.INSTALL_FAILED, R.string.watch_update_failed),
            receiver.mapFailureStatus(PackageInstaller.STATUS_FAILURE, "boom"),
        )

        val dir = File(context.cacheDir, WatchUpdateManager.UPDATES_DIR).apply { mkdirs() }
        val staged = File(dir, WatchUpdateManager.PENDING_APK_NAME).apply { writeText("staged") }
        val tmp = File(dir, WatchUpdateManager.TEMP_APK_NAME).apply { writeText("temp") }
        manager.cleanupTempApk()
        assertTrue(staged.exists())
        assertFalse(tmp.exists())

        val abortedIntent = Intent().putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE_ABORTED)
        receiver.onReceive(context, abortedIntent)
        assertEquals(WatchInstallFeedback.Cancelled, receiver.watchUpdateManager.installFeedback.value)
        assertTrue(staged.exists())

        val storageIntent = Intent().putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE_STORAGE)
        receiver.onReceive(context, storageIntent)
        assertEquals(WatchInstallFeedback.StorageFull, receiver.watchUpdateManager.installFeedback.value)
        assertFalse(staged.exists())

        val successIntent = Intent().putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_SUCCESS)
        receiver.onReceive(context, successIntent)
        assertEquals(WatchInstallFeedback.Success, receiver.watchUpdateManager.installFeedback.value)
        assertTrue(receiver.watchUpdateManager.pendingApkFile() == null)
    }
}
