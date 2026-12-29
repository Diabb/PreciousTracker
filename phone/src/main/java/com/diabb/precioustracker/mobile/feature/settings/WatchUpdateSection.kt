package com.diabb.precioustracker.mobile.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.update.GitHubReleaseInfo
import com.diabb.precioustracker.shared.domain.StagedApkInfo
import com.diabb.precioustracker.shared.domain.WatchUpdateCheckResult
import com.diabb.precioustracker.shared.domain.WatchUpdateValidation
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WatchUpdateStage
import com.diabb.precioustracker.shared.protocol.WatchUpdateStatusPayload

@Composable
internal fun WatchUpdateSectionCard(
    updateState: WatchUpdateUiState,
    nearbyWatchConnected: Boolean,
    isBusy: Boolean,
    onRefreshInfo: () -> Unit,
    onSelectApk: () -> Unit,
    onCancelTransfer: () -> Unit,
    onCheckLatestRelease: () -> Unit,
    onDownloadRelease: () -> Unit,
    onCancelReleaseDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = updateState.transferProgress
    val downloadProgress = updateState.releaseDownloadProgress
    val watchInfo = updateState.watchInfo
    val isTransferring = progress != null
    val isDownloadingRelease = downloadProgress != null
    val actionsEnabled = nearbyWatchConnected && !isBusy && !isTransferring && !isDownloadingRelease

    PreciousCard(modifier = modifier, containerColor = LocalPreciousMobilePalette.current.surfaceHigh) {
        Text(
            text = stringResource(R.string.watch_update_section_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = LocalPreciousMobilePalette.current.onSurface,
        )
        Text(
            text = if (watchInfo != null) {
                stringResource(R.string.watch_update_current_version, watchInfo.versionName, watchInfo.versionCode)
            } else {
                stringResource(R.string.watch_update_version_unknown)
            },
            style = MaterialTheme.typography.bodySmall,
            color = LocalPreciousMobilePalette.current.onSurfaceMuted,
        )
        if (watchInfo != null && !watchInfo.canRequestPackageInstalls) {
            Text(
                text = stringResource(R.string.watch_update_permission_warning),
                style = MaterialTheme.typography.bodySmall,
                color = LocalPreciousMobilePalette.current.primary,
            )
        }
        val validationError = updateState.validationError
        if (validationError != null) {
            Text(
                text = stringResource(validationErrorMessageRes(validationError)),
                style = MaterialTheme.typography.bodySmall,
                color = LocalPreciousMobilePalette.current.error,
            )
        }
        if (progress != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (updateState.transferTotalBytes > 0L) {
                        stringResource(
                            R.string.watch_update_transferring_detail,
                            (progress * 100f).toInt(),
                            WatchUpdateValidation.sizeInMiB(updateState.transferBytesSent),
                            WatchUpdateValidation.sizeInMiB(updateState.transferTotalBytes),
                        )
                    } else {
                        stringResource(R.string.watch_update_transferring, (progress * 100f).toInt())
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = LocalPreciousMobilePalette.current.primary,
                )
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = LocalPreciousMobilePalette.current.primary,
                    trackColor = LocalPreciousMobilePalette.current.track.copy(alpha = 0.35f),
                )
                OutlinedButton(
                    onClick = onCancelTransfer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.action_cancel), maxLines = 1)
                }
            }
        } else {
            val ack = updateState.watchAckStatus
            if (ack != null) {
                WatchAckStatusText(ack = ack)
            } else if (updateState.transferCompleted) {
                Text(
                    text = stringResource(R.string.watch_update_transfer_done),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalPreciousMobilePalette.current.success,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onRefreshInfo,
                enabled = actionsEnabled,
                modifier = Modifier.weight(1f),
            ) {
                Text(text = stringResource(R.string.watch_update_check_button), maxLines = 1)
            }
            Button(
                onClick = onSelectApk,
                enabled = actionsEnabled,
                modifier = Modifier.weight(1f),
            ) {
                Text(text = stringResource(R.string.watch_update_pick_apk), maxLines = 1)
            }
        }
        GitHubReleaseSubSection(
            updateState = updateState,
            nearbyWatchConnected = nearbyWatchConnected,
            isBusy = isBusy || isTransferring,
            onCheckLatestRelease = onCheckLatestRelease,
            onDownloadRelease = onDownloadRelease,
            onCancelReleaseDownload = onCancelReleaseDownload,
        )
    }
}

@Composable
private fun WatchAckStatusText(ack: WatchUpdateStatusPayload) {
    val (messageRes, isError) = when (ack.stage) {
        WatchUpdateStage.RECEIVED_READY -> R.string.watch_update_ack_ready to false
        WatchUpdateStage.INSTALL_SUCCESS -> R.string.watch_update_ack_installed to false
        WatchUpdateStage.INSTALL_CANCELLED -> R.string.watch_update_ack_cancelled to true
        WatchUpdateStage.VALIDATION_FAILED -> R.string.watch_update_ack_validation_failed to true
        WatchUpdateStage.INSTALL_FAILED -> R.string.watch_update_ack_failed to true
    }
    Text(
        text = stringResource(messageRes),
        style = MaterialTheme.typography.bodySmall,
        color = if (isError) LocalPreciousMobilePalette.current.error else LocalPreciousMobilePalette.current.success,
    )
}

@Composable
private fun GitHubReleaseSubSection(
    updateState: WatchUpdateUiState,
    nearbyWatchConnected: Boolean,
    isBusy: Boolean,
    onCheckLatestRelease: () -> Unit,
    onDownloadRelease: () -> Unit,
    onCancelReleaseDownload: () -> Unit,
) {
    val release = updateState.latestRelease
    val downloadProgress = updateState.releaseDownloadProgress
    val watchInfo = updateState.watchInfo

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val releaseError = updateState.releaseCheckError
        if (releaseError != null) {
            Text(
                text = stringResource(releaseErrorMessageRes(releaseError)),
                style = MaterialTheme.typography.bodySmall,
                color = LocalPreciousMobilePalette.current.error,
            )
        }
        if (release != null) {
            ReleaseSummaryLine(release = release, watchInfo = watchInfo)
        }
        if (downloadProgress != null) {
            Text(
                text = stringResource(R.string.watch_update_release_downloading, (downloadProgress * 100f).toInt()),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = LocalPreciousMobilePalette.current.primary,
            )
            LinearProgressIndicator(
                progress = { downloadProgress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = LocalPreciousMobilePalette.current.primary,
                trackColor = LocalPreciousMobilePalette.current.track.copy(alpha = 0.35f),
            )
            OutlinedButton(
                onClick = onCancelReleaseDownload,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.action_cancel), maxLines = 1)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onCheckLatestRelease,
                    enabled = !isBusy && !updateState.isCheckingRelease,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(
                            if (updateState.isCheckingRelease) {
                                R.string.watch_update_release_checking
                            } else {
                                R.string.watch_update_release_check_button
                            },
                        ),
                        maxLines = 1,
                    )
                }
                if (release?.asset != null && isReleaseNewer(release, watchInfo)) {
                    Button(
                        onClick = onDownloadRelease,
                        enabled = nearbyWatchConnected && !isBusy && !updateState.isCheckingRelease,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = stringResource(R.string.watch_update_release_download_button), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseSummaryLine(release: GitHubReleaseInfo, watchInfo: WatchAppInfo?) {
    val isNewer = isReleaseNewer(release, watchInfo)
    val text = when {
        release.asset == null -> stringResource(R.string.watch_update_release_no_apk, release.tagName)
        watchInfo != null && !isNewer -> stringResource(R.string.watch_update_release_up_to_date, release.tagName)
        else -> stringResource(
            R.string.watch_update_release_available,
            release.tagName,
            WatchUpdateValidation.sizeInMiB(release.asset.sizeBytes),
        )
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (isNewer && release.asset != null) {
            LocalPreciousMobilePalette.current.success
        } else {
            LocalPreciousMobilePalette.current.onSurfaceMuted
        },
    )
}

private fun isReleaseNewer(release: GitHubReleaseInfo, watchInfo: WatchAppInfo?): Boolean {
    if (watchInfo == null) return true
    return WatchUpdateValidation.compareVersionNames(release.tagName, watchInfo.versionName) > 0
}

@Composable
internal fun WatchUpdateConfirmDialog(currentInfo: WatchAppInfo, pendingApk: StagedApkInfo, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.watch_update_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(
                        R.string.watch_update_confirm_body_detail,
                        currentInfo.versionName,
                        currentInfo.versionCode,
                        pendingApk.versionName,
                        pendingApk.versionCode,
                    ),
                )
                Text(
                    text = stringResource(
                        R.string.watch_update_confirm_meta,
                        WatchUpdateValidation.sizeInMiB(pendingApk.sizeBytes),
                        WatchUpdateValidation.shortFingerprint(pendingApk.fileSha256.ifBlank { pendingApk.signingCertSha256 }),
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                )
                if (!currentInfo.canRequestPackageInstalls) {
                    Text(
                        text = stringResource(R.string.watch_update_permission_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalPreciousMobilePalette.current.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(text = stringResource(R.string.watch_update_send_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

private fun validationErrorMessageRes(result: WatchUpdateCheckResult): Int = when (result) {
    WatchUpdateCheckResult.AlreadySameVersion -> R.string.watch_update_err_same_version
    WatchUpdateCheckResult.DowngradeRejected -> R.string.watch_update_err_downgrade
    WatchUpdateCheckResult.PackageMismatch -> R.string.watch_update_err_package
    WatchUpdateCheckResult.SignatureMismatch -> R.string.watch_update_err_signature
    WatchUpdateCheckResult.TooLarge -> R.string.watch_update_err_too_large
    WatchUpdateCheckResult.ChecksumMismatch -> R.string.watch_update_err_checksum
    WatchUpdateCheckResult.InvalidApk,
    WatchUpdateCheckResult.Ready,
    -> R.string.watch_update_err_invalid
}

private fun releaseErrorMessageRes(error: ReleaseCheckError): Int = when (error) {
    ReleaseCheckError.NETWORK -> R.string.watch_update_release_err_network
    ReleaseCheckError.NOT_FOUND -> R.string.watch_update_release_err_none
    ReleaseCheckError.NO_ASSET -> R.string.watch_update_release_err_none
    ReleaseCheckError.DOWNLOAD_FAILED -> R.string.watch_update_release_err_download
    ReleaseCheckError.TOO_LARGE -> R.string.watch_update_err_too_large
}
