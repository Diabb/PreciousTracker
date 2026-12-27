package com.diabb.precioustracker.shared.domain

import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WearProtocol

data class StagedApkInfo(val packageName: String, val versionName: String, val versionCode: Long, val signingCertSha256: String, val sizeBytes: Long)

sealed interface WatchUpdateCheckResult {
    data object Ready : WatchUpdateCheckResult

    data object AlreadySameVersion : WatchUpdateCheckResult

    data object DowngradeRejected : WatchUpdateCheckResult

    data object PackageMismatch : WatchUpdateCheckResult

    data object SignatureMismatch : WatchUpdateCheckResult

    data object TooLarge : WatchUpdateCheckResult

    data object InvalidApk : WatchUpdateCheckResult
}

object WatchUpdateValidation {
    fun validate(apk: StagedApkInfo, watch: WatchAppInfo): WatchUpdateCheckResult = when {
        apk.sizeBytes <= 0L || apk.packageName.isBlank() || apk.signingCertSha256.isBlank() || apk.versionCode <= 0L ->
            WatchUpdateCheckResult.InvalidApk
        apk.sizeBytes > WearProtocol.MAX_APK_TRANSFER_BYTES ->
            WatchUpdateCheckResult.TooLarge
        apk.packageName != watch.packageName ->
            WatchUpdateCheckResult.PackageMismatch
        !apk.signingCertSha256.equals(watch.signingCertSha256, ignoreCase = true) ->
            WatchUpdateCheckResult.SignatureMismatch
        apk.versionCode < watch.versionCode ->
            WatchUpdateCheckResult.DowngradeRejected
        apk.versionCode == watch.versionCode ->
            WatchUpdateCheckResult.AlreadySameVersion
        else -> WatchUpdateCheckResult.Ready
    }
}
