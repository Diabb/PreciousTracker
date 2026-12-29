package com.diabb.precioustracker.mobile.core.update

import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.diabb.precioustracker.mobile.core.di.IoDispatcher
import com.diabb.precioustracker.shared.domain.StagedApkInfo
import com.diabb.precioustracker.shared.protocol.WearProtocol
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class StagedWatchApk(val file: File, val info: StagedApkInfo)

sealed interface ApkInspectionResult {
    data class Valid(val staged: StagedWatchApk) : ApkInspectionResult

    data object TooLarge : ApkInspectionResult

    data object Invalid : ApkInspectionResult
}

interface WatchApkInspector {
    suspend fun stageAndInspect(contentResolver: ContentResolver, uri: Uri): ApkInspectionResult

    suspend fun inspectFile(file: File, fileSha256: String): ApkInspectionResult

    fun clearStaged()
}

@Singleton
class AndroidApkInspector @Inject constructor(@ApplicationContext private val context: Context, @IoDispatcher private val ioDispatcher: CoroutineDispatcher) :
    WatchApkInspector {
    private val stagingDir: File
        get() = File(context.cacheDir, UPDATE_CACHE_DIR).apply { mkdirs() }

    private val stagedFile: File
        get() = File(stagingDir, STAGED_APK_NAME)

    override suspend fun stageAndInspect(contentResolver: ContentResolver, uri: Uri): ApkInspectionResult = withContext(ioDispatcher) {
        val target = stagedFile
        val copyResult = copyUriBoundedWithSha256(contentResolver, uri, target, WearProtocol.MAX_APK_TRANSFER_BYTES.toLong())
        if (copyResult.bytesCopied == COPY_TOO_LARGE) {
            target.delete()
            return@withContext ApkInspectionResult.TooLarge
        }
        if (copyResult.bytesCopied <= 0L) {
            target.delete()
            return@withContext ApkInspectionResult.Invalid
        }
        val info = parseArchiveInfo(target, copyResult.sha256)
        if (info == null) {
            target.delete()
            return@withContext ApkInspectionResult.Invalid
        }
        ApkInspectionResult.Valid(StagedWatchApk(target, info))
    }

    override suspend fun inspectFile(file: File, fileSha256: String): ApkInspectionResult = withContext(ioDispatcher) {
        if (!file.exists() || file.length() <= 0L) return@withContext ApkInspectionResult.Invalid
        if (file.length() > WearProtocol.MAX_APK_TRANSFER_BYTES) return@withContext ApkInspectionResult.TooLarge
        val info = parseArchiveInfo(file, fileSha256) ?: return@withContext ApkInspectionResult.Invalid
        ApkInspectionResult.Valid(StagedWatchApk(file, info))
    }

    override fun clearStaged() {
        stagedFile.delete()
    }

    private data class CopyResult(val bytesCopied: Long, val sha256: String)

    private fun copyUriBoundedWithSha256(contentResolver: ContentResolver, uri: Uri, target: File, maxBytes: Long): CopyResult = try {
        val input = contentResolver.openInputStream(uri) ?: return CopyResult(-1L, "")
        target.parentFile?.mkdirs()
        input.use { stream -> streamBounded(stream, target, maxBytes) }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Timber.w(error, "Failed to stage watch APK from URI")
        CopyResult(-1L, "")
    }

    private fun streamBounded(input: InputStream, target: File, maxBytes: Long): CopyResult {
        var total = 0L
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        FileOutputStream(target).use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) return CopyResult(COPY_TOO_LARGE, "")
                digest.update(buffer, 0, read)
                output.write(buffer, 0, read)
            }
            output.flush()
        }
        val sha256 = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        return CopyResult(total, sha256)
    }

    private fun parseArchiveInfo(file: File, fileSha256: String): StagedApkInfo? = runCatching {
        val pm = context.packageManager
        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                file.absolutePath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } ?: return null
        StagedApkInfo(
            packageName = archiveInfo.packageName.orEmpty(),
            versionName = archiveInfo.versionName.orEmpty(),
            versionCode = archiveInfo.longVersionCode,
            signingCertSha256 = extractPrimaryCertSha256(archiveInfo),
            sizeBytes = file.length(),
            fileSha256 = fileSha256,
        )
    }.getOrNull()

    private fun extractPrimaryCertSha256(info: PackageInfo): String {
        val signingInfo = info.signingInfo ?: return ""
        val certBytes = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners.firstOrNull()?.toByteArray()
        } else {
            signingInfo.signingCertificateHistory.lastOrNull()?.toByteArray()
        } ?: return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }

    companion object {
        private const val UPDATE_CACHE_DIR = "watch_update"
        private const val STAGED_APK_NAME = "staged.apk"
        private const val COPY_BUFFER_BYTES = 16 * 1024
        private const val COPY_TOO_LARGE = -2L
    }
}
