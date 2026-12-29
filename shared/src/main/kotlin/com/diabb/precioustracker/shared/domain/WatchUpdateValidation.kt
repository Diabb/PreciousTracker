package com.diabb.precioustracker.shared.domain

import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WearProtocol

data class StagedApkInfo(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val signingCertSha256: String,
    val sizeBytes: Long,
    val fileSha256: String = "",
)

sealed interface WatchUpdateCheckResult {
    data object Ready : WatchUpdateCheckResult

    data object AlreadySameVersion : WatchUpdateCheckResult

    data object DowngradeRejected : WatchUpdateCheckResult

    data object PackageMismatch : WatchUpdateCheckResult

    data object SignatureMismatch : WatchUpdateCheckResult

    data object TooLarge : WatchUpdateCheckResult

    data object InvalidApk : WatchUpdateCheckResult

    data object ChecksumMismatch : WatchUpdateCheckResult
}

object WatchUpdateValidation {
    private const val BYTES_PER_MIB = 1024.0 * 1024.0
    private const val FINGERPRINT_PREFIX_LENGTH = 12
    private val VERSION_SPLIT_REGEX = Regex("[.\\-_+]")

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

    fun matchesExpectedHash(actualSha256: String, expectedSha256: String?): Boolean {
        if (expectedSha256.isNullOrBlank()) return true
        return actualSha256.equals(expectedSha256.trim(), ignoreCase = true)
    }

    fun sizeInMiB(sizeBytes: Long): Double = (sizeBytes.coerceAtLeast(0L)).toDouble() / BYTES_PER_MIB

    fun shortFingerprint(sha256: String): String = sha256.trim().take(FINGERPRINT_PREFIX_LENGTH).uppercase()

    /**
     * Compares two dot-separated version strings (ignoring leading 'v'/'V' and pre-release/build suffixes
     * like `-debug` or `-staging`). Returns positive if [candidate] is newer than [current],
     * 0 if equal, negative if older.
     */
    fun compareVersionNames(candidate: String, current: String): Int {
        val candParts = parseVersionParts(candidate)
        val currParts = parseVersionParts(current)
        val maxLen = maxOf(candParts.size, currParts.size)
        for (i in 0 until maxLen) {
            val c = candParts.getOrElse(i) { 0 }
            val u = currParts.getOrElse(i) { 0 }
            if (c != u) return c.compareTo(u)
        }
        return 0
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val core = cleaned.substringBefore('-').substringBefore('+')
        if (core.isBlank()) return emptyList()
        return core.split(VERSION_SPLIT_REGEX).mapNotNull { it.toIntOrNull() }
    }
}
