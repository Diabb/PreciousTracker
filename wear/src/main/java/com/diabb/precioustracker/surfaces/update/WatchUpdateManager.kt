package com.diabb.precioustracker.surfaces.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.diabb.precioustracker.R
import com.diabb.precioustracker.feature.update.WatchUpdateActivity
import com.diabb.precioustracker.shared.domain.StagedApkInfo
import com.diabb.precioustracker.shared.domain.WatchUpdateCheckResult
import com.diabb.precioustracker.shared.domain.WatchUpdateValidation
import com.diabb.precioustracker.shared.protocol.WatchUpdateStatusPayload
import com.diabb.precioustracker.shared.protocol.WearProtocol
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class ReceiveApkOutcome(val result: WatchUpdateCheckResult, val stagedInfo: StagedApkInfo? = null)

sealed interface WatchInstallFeedback {
    data object Success : WatchInstallFeedback

    data object Cancelled : WatchInstallFeedback

    data object StorageFull : WatchInstallFeedback

    data object Incompatible : WatchInstallFeedback

    data object Blocked : WatchInstallFeedback

    data class Failed(val detail: String? = null) : WatchInstallFeedback
}

@Singleton
class WatchUpdateManager @Inject constructor(@ApplicationContext private val context: Context, private val appInfoProvider: WatchAppInfoProvider) {
    private val isReceiving = AtomicBoolean(false)
    private val _installFeedback = MutableStateFlow<WatchInstallFeedback?>(null)
    val installFeedback: StateFlow<WatchInstallFeedback?> = _installFeedback.asStateFlow()

    private val updatesDir: File
        get() = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }

    private val tempApkFile: File
        get() = File(updatesDir, TEMP_APK_NAME)

    private val stagedApkFile: File
        get() = File(updatesDir, PENDING_APK_NAME)

    private val notificationManager: NotificationManager?
        get() = context.getSystemService(NotificationManager::class.java)

    fun receiveApkStream(input: InputStream): WatchUpdateCheckResult = receiveApkStreamDetailed(input).result

    fun receiveApkStreamDetailed(input: InputStream, expectedSha256: String? = null): ReceiveApkOutcome {
        if (!isReceiving.compareAndSet(false, true)) {
            return ReceiveApkOutcome(WatchUpdateCheckResult.InvalidApk)
        }
        val tmp = tempApkFile
        return try {
            val copyResult = copyBoundedWithSha256(input, tmp, WearProtocol.MAX_APK_TRANSFER_BYTES.toLong())
            val stagedInfo = if (copyResult.bytesCopied > 0L) inspectApkFile(tmp, copyResult.sha256) else null
            val outcome = when {
                copyResult.bytesCopied == COPY_TOO_LARGE -> WatchUpdateCheckResult.TooLarge
                stagedInfo == null -> WatchUpdateCheckResult.InvalidApk
                !WatchUpdateValidation.matchesExpectedHash(copyResult.sha256, expectedSha256) ->
                    WatchUpdateCheckResult.ChecksumMismatch
                else -> WatchUpdateValidation.validate(stagedInfo, appInfoProvider.currentAppInfo())
            }
            val finalResult = if (outcome == WatchUpdateCheckResult.Ready && stagedInfo != null) {
                val target = stagedApkFile
                if (target.exists()) target.delete()
                if (tmp.renameTo(target)) {
                    _installFeedback.value = null
                    postUpdateReadyNotification(stagedInfo.versionName)
                    ReceiveApkOutcome(WatchUpdateCheckResult.Ready, stagedInfo)
                } else {
                    ReceiveApkOutcome(WatchUpdateCheckResult.InvalidApk)
                }
            } else {
                ReceiveApkOutcome(outcome, stagedInfo)
            }
            if (finalResult.result != WatchUpdateCheckResult.Ready) {
                tmp.delete()
            }
            finalResult
        } finally {
            isReceiving.set(false)
        }
    }

    fun inspectPendingApk(): StagedApkInfo? {
        val file = stagedApkFile
        if (!file.exists()) return null
        val info = inspectApkFile(file, fileSha256 = "")
        if (info == null || WatchUpdateValidation.validate(info, appInfoProvider.currentAppInfo()) != WatchUpdateCheckResult.Ready) {
            clearPendingUpdate()
            return null
        }
        return info
    }

    fun pendingApkFile(): File? = stagedApkFile.takeIf { it.exists() }

    fun canRequestPackageInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun canPostNotifications(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun recordInstallFeedback(feedback: WatchInstallFeedback) {
        _installFeedback.value = feedback
    }

    fun consumeInstallFeedback() {
        _installFeedback.value = null
    }

    fun launchPackageInstaller(): Boolean {
        val apk = pendingApkFile() ?: return false
        if (!canRequestPackageInstalls()) return false
        _installFeedback.value = null
        val installer = context.packageManager.packageInstaller
        var sessionId = -1
        var committed = false
        return runCatching {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite(PENDING_APK_NAME, 0L, apk.length()).use { output ->
                        input.copyTo(output, COPY_BUFFER_BYTES)
                        session.fsync(output)
                    }
                }
                val callbackIntent = Intent(context, WatchUpdateResultReceiver::class.java)
                val statusFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, statusFlags)
                session.commit(pendingIntent.intentSender)
                committed = true
            }
            true
        }.onFailure { error ->
            if (!committed && sessionId != -1) {
                runCatching { installer.abandonSession(sessionId) }
            }
            Timber.w(error, "Failed to commit PackageInstaller session")
        }.getOrDefault(false)
    }

    fun clearPendingUpdate() {
        stagedApkFile.delete()
        tempApkFile.delete()
        notificationManager?.cancel(NOTIFICATION_ID)
    }

    fun cleanupTempApk() {
        if (!isReceiving.get()) {
            tempApkFile.delete()
        }
    }

    fun postInstallFailedNotification(bodyText: String) {
        if (!canPostNotifications()) return
        val manager = notificationManager ?: return
        ensureChannel(manager)
        val launchIntent = Intent(context, WatchUpdateActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentTitle(context.getString(R.string.watch_update_notif_failed_title))
            .setContentText(bodyText)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .extend(NotificationCompat.WearableExtender().setHintContentIntentLaunchesActivity(true))
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    fun encodeStatusPayload(payload: WatchUpdateStatusPayload): ByteArray =
        WearProtocol.JsonFormat.encodeToString(WatchUpdateStatusPayload.serializer(), payload).encodeToByteArray()

    private fun inspectApkFile(file: File, fileSha256: String): StagedApkInfo? = runCatching {
        val pm = context.packageManager
        val archiveInfo = pm.getPackageArchiveInfo(
            file.absolutePath,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
        ) ?: return null
        StagedApkInfo(
            packageName = archiveInfo.packageName.orEmpty(),
            versionName = archiveInfo.versionName.orEmpty(),
            versionCode = archiveInfo.longVersionCode,
            signingCertSha256 = AndroidWatchAppInfoProvider.extractPrimaryCertSha256(archiveInfo),
            sizeBytes = file.length(),
            fileSha256 = fileSha256,
        )
    }.getOrNull()

    private data class CopyResult(val bytesCopied: Long, val sha256: String)

    private fun copyBoundedWithSha256(input: InputStream, target: File, maxBytes: Long): CopyResult = runCatching {
        target.parentFile?.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        var nextLogBytes = LOG_PROGRESS_STEP_BYTES
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        FileOutputStream(target).use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    return CopyResult(COPY_TOO_LARGE, "")
                }
                digest.update(buffer, 0, read)
                output.write(buffer, 0, read)
                if (total >= nextLogBytes) {
                    Timber.d("Watch APK receive progress: %d bytes", total)
                    nextLogBytes += LOG_PROGRESS_STEP_BYTES
                }
            }
            output.flush()
        }
        Timber.i("Watch APK receive completed: %d bytes", total)
        val hex = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        CopyResult(total, hex)
    }.onFailure { error ->
        Timber.w(error, "Failed to read watch APK stream")
    }.getOrDefault(CopyResult(-1L, ""))

    private fun ensureChannel(manager: NotificationManager) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.watch_update_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    private fun postUpdateReadyNotification(versionName: String) {
        if (!canPostNotifications()) return
        val manager = notificationManager ?: return
        ensureChannel(manager)

        val launchIntent = Intent(context, WatchUpdateActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_precious)
            .setContentTitle(context.getString(R.string.watch_update_notif_title))
            .setContentText(context.getString(R.string.watch_update_notif_body, versionName))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .extend(NotificationCompat.WearableExtender().setHintContentIntentLaunchesActivity(true))
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val UPDATES_DIR = "updates"
        const val PENDING_APK_NAME = "pending.apk"
        const val TEMP_APK_NAME = "pending.apk.tmp"
        const val CHANNEL_ID = "precious_watch_updates"
        const val NOTIFICATION_ID = 2001
        private const val COPY_BUFFER_BYTES = 16 * 1024
        private const val COPY_TOO_LARGE = -2L
        private const val LOG_PROGRESS_STEP_BYTES = 1024L * 1024L
    }
}
