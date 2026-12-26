package com.diabb.precioustracker.surfaces.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

interface WatchAppInfoProvider {
    fun currentAppInfo(): WatchAppInfo
}

@Singleton
class AndroidWatchAppInfoProvider @Inject constructor(@ApplicationContext private val context: Context) : WatchAppInfoProvider {
    override fun currentAppInfo(): WatchAppInfo {
        val pm = context.packageManager
        val info = getPackageInfo(pm, context.packageName)
        val versionCode = info?.longVersionCode ?: 0L
        val versionName = info?.versionName.orEmpty()
        val certSha256 = extractPrimaryCertSha256(info)
        return WatchAppInfo(
            packageName = context.packageName,
            versionName = versionName,
            versionCode = versionCode,
            signingCertSha256 = certSha256,
            canRequestPackageInstalls = pm.canRequestPackageInstalls(),
        )
    }

    private fun getPackageInfo(pm: PackageManager, packageName: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        }
    }.getOrNull()

    companion object {
        internal fun extractPrimaryCertSha256(info: PackageInfo?): String {
            val signingInfo = info?.signingInfo ?: return ""
            val certBytes = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners.firstOrNull()?.toByteArray()
            } else {
                signingInfo.signingCertificateHistory.firstOrNull()?.toByteArray()
            } ?: return ""
            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            return digest.joinToString("") { byte -> "%02x".format(byte) }
        }
    }
}
