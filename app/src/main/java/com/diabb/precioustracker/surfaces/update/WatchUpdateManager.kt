package com.diabb.precioustracker.surfaces.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.diabb.precioustracker.R
import com.diabb.precioustracker.feature.update.WatchUpdateActivity
import com.diabb.precioustracker.shared.domain.StagedApkInfo
import com.diabb.precioustracker.shared.domain.WatchUpdateCheckResult
import com.diabb.precioustracker.shared.domain.WatchUpdateValidation
import com.diabb.precioustracker.shared.protocol.WearProtocol
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WatchUpdateManager @Inject constructor(@ApplicationContext private val context: Context, private val appInfoProvider: WatchAppInfoProvider) {
    private val updatesDir: File
        get() = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }

    private val tempApkFile: File
        get() = File(updatesDir, TEMP_APK_NAME)

    private val stagedApkFile: File
        get() = File(updatesDir, PENDING_APK_NAME)

    private val notificationManager: NotificationManager?
        get() = context.getSystemService(NotificationManager::class.java)

    fun receiveApkStream(input: InputStream): WatchUpdateCheckResult {
        val tmp = tempApkFile
        val copiedBytes = copyBounded(input, tmp, WearProtocol.MAX_APK_TRANSFER_BYTES.toLong())
        val stagedInfo = if (copiedBytes > 0L) inspectApkFile(tmp) else null
        val outcome = when {
            copiedBytes == COPY_TOO_LARGE -> WatchUpdateCheckResult.TooLarge
            stagedInfo == null -> WatchUpdateCheckResult.InvalidApk
            else -> WatchUpdateValidation.validate(stagedInfo, appInfoProvider.currentAppInfo())
        }
        val finalResult = if (outcome == WatchUpdateCheckResult.Ready && stagedInfo != null) {
            val target = stagedApkFile
            if (target.exists()) target.delete()
            if (tmp.renameTo(target)) {
                postUpdateReadyNotification(stagedInfo.versionName)
                WatchUpdateCheckResult.Ready
            } else {
                WatchUpdateCheckResult.InvalidApk
            }
        } else {
            outcome
        }
        if (finalResult != WatchUpdateCheckResult.Ready) {
            tmp.delete()
        }
        return finalResult
    }

    fun inspectPendingApk(): StagedApkInfo? {
        val file = stagedApkFile
        if (!file.exists()) return null
        val info = inspectApkFile(file)
        if (info == null || WatchUpdateValidation.validate(info, appInfoProvider.currentAppInfo()) != WatchUpdateCheckResult.Ready) {
            clearPendingUpdate()
            return null
        }
        return info
    }

    fun pendingApkFile(): File? = stagedApkFile.takeIf { it.exists() }

    fun canRequestPackageInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun launchPackageInstaller(): Boolean {
        val apk = pendingApkFile() ?: return false
        if (!canRequestPackageInstalls()) return false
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

    private fun inspectApkFile(file: File): StagedApkInfo? = runCatching {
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
            signingCertSha256 = AndroidWatchAppInfoProvider.extractPrimaryCertSha256(archiveInfo),
            sizeBytes = file.length(),
        )
    }.getOrNull()

    private fun copyBounded(input: InputStream, target: File, maxBytes: Long): Long = runCatching {
        target.parentFile?.mkdirs()
        var total = 0L
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        FileOutputStream(target).use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    return COPY_TOO_LARGE
                }
                output.write(buffer, 0, read)
            }
            output.flush()
        }
        total
    }.getOrDefault(-1L)

    private fun postUpdateReadyNotification(versionName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val manager = notificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.watch_update_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)

        val launchIntent = Intent(context, WatchUpdateActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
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
    }
}
