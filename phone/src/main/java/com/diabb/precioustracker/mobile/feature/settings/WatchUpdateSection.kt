package com.diabb.precioustracker.mobile.feature.settings

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.shared.domain.StagedApkInfo
import com.diabb.precioustracker.shared.domain.WatchUpdateCheckResult
import com.diabb.precioustracker.shared.domain.WatchUpdateValidation
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WatchUpdateStage
import com.diabb.precioustracker.shared.protocol.WatchUpdateStatusPayload

private const val GITHUB_RELEASES_URL = "https://github.com/Diabb/PreciousTracker/releases/latest"

@Composable
internal fun WatchUpdateSectionCard(
    updateState: WatchUpdateUiState,
    nearbyWatchConnected: Boolean,
    isBusy: Boolean,
    onRefreshInfo: () -> Unit,
    onSelectApk: () -> Unit,
    onCancelTransfer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val progress = updateState.transferProgress
    val watchInfo = updateState.watchInfo
    val isTransferring = progress != null
    val actionsEnabled = nearbyWatchConnected && !isBusy && !isTransferring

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
        OutlinedButton(
            onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_RELEASES_URL)))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.watch_update_release_check_button), maxLines = 1)
        }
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
