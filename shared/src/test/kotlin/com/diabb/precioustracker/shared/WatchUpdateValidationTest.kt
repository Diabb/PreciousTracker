package com.diabb.precioustracker.shared

import com.diabb.precioustracker.shared.domain.StagedApkInfo
import com.diabb.precioustracker.shared.domain.WatchUpdateCheckResult
import com.diabb.precioustracker.shared.domain.WatchUpdateValidation
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WearProtocol
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchUpdateValidationTest {
    private val watch = WatchAppInfo(
        packageName = "com.diabb.precioustracker.debug",
        versionName = "2.5.0",
        versionCode = 250L,
        signingCertSha256 = "abcdef1234567890",
        canRequestPackageInstalls = true,
    )

    private val validApk = StagedApkInfo(
        packageName = "com.diabb.precioustracker.debug",
        versionName = "2.6.0",
        versionCode = 260L,
        signingCertSha256 = "ABCDEF1234567890",
        sizeBytes = 12_000_000L,
    )

    @Test
    fun `validate accepts valid newer apk with case-insensitive matching signature`() {
        assertEquals(WatchUpdateCheckResult.Ready, WatchUpdateValidation.validate(validApk, watch))
    }

    @Test
    fun `validate rejects same version, downgrade, package mismatch, signature mismatch, too large, and invalid apk`() {
        assertEquals(WatchUpdateCheckResult.AlreadySameVersion, WatchUpdateValidation.validate(validApk.copy(versionCode = 250L), watch))
        assertEquals(WatchUpdateCheckResult.DowngradeRejected, WatchUpdateValidation.validate(validApk.copy(versionCode = 249L), watch))
        assertEquals(
            WatchUpdateCheckResult.PackageMismatch,
            WatchUpdateValidation.validate(validApk.copy(packageName = "com.diabb.precioustracker"), watch),
        )
        assertEquals(
            WatchUpdateCheckResult.SignatureMismatch,
            WatchUpdateValidation.validate(validApk.copy(signingCertSha256 = "deadbeef"), watch),
        )
        assertEquals(
            WatchUpdateCheckResult.TooLarge,
            WatchUpdateValidation.validate(validApk.copy(sizeBytes = WearProtocol.MAX_APK_TRANSFER_BYTES.toLong() + 1L), watch),
        )
        assertEquals(WatchUpdateCheckResult.InvalidApk, WatchUpdateValidation.validate(validApk.copy(sizeBytes = 0L), watch))
        assertEquals(WatchUpdateCheckResult.InvalidApk, WatchUpdateValidation.validate(validApk.copy(packageName = ""), watch))
        assertEquals(WatchUpdateCheckResult.InvalidApk, WatchUpdateValidation.validate(validApk.copy(signingCertSha256 = ""), watch))
        assertEquals(WatchUpdateCheckResult.InvalidApk, WatchUpdateValidation.validate(validApk.copy(versionCode = 0L), watch))
    }
}
