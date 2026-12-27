package com.diabb.precioustracker.surfaces.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.diabb.precioustracker.shared.domain.WatchUpdateCheckResult
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WearProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
}
