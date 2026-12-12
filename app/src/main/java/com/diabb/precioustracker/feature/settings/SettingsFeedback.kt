package com.diabb.precioustracker.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.backup.BackupOutcome
import com.diabb.precioustracker.core.designsystem.LocalPreciousColors
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.designsystem.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private const val FEEDBACK_TOAST_DURATION_MS = 1_800L
private const val FEEDBACK_FADE_IN_MS = 140
private const val FEEDBACK_FADE_OUT_MS = 180
private const val FEEDBACK_BORDER_ALPHA = 0.45f

@Composable
internal fun FeedbackToastOverlay(outcome: BackupOutcome?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    var lastOutcome by remember { mutableStateOf(outcome) }
    if (outcome != null) {
        lastOutcome = outcome
    }

    LaunchedEffect(outcome) {
        if (outcome != null) {
            val isOk = outcome.isPositiveOutcome()
            haptic.performHapticFeedback(
                if (isOk) HapticFeedbackType.Confirm else HapticFeedbackType.Reject,
            )
            delay(FEEDBACK_TOAST_DURATION_MS.milliseconds)
            onDismiss()
        }
    }

    val reducedMotion = rememberReducedMotion()
    AnimatedVisibility(
        visible = outcome != null,
        enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(FEEDBACK_FADE_IN_MS)),
        exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(FEEDBACK_FADE_OUT_MS)),
        modifier = modifier,
    ) {
        val displayed = lastOutcome ?: return@AnimatedVisibility
        FeedbackToastPill(
            outcome = displayed,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun FeedbackToastPill(outcome: BackupOutcome, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val extended = LocalPreciousColors.current
    val isSuccess = outcome.isPositiveOutcome()
    val accent = if (isSuccess) extended.sage else MaterialTheme.colorScheme.error
    val iconRes = if (isSuccess) R.drawable.ic_check else R.drawable.ic_error
    val message = when (outcome) {
        is BackupOutcome.Exported -> stringResource(R.string.settings_feedback_backup_ok)
        is BackupOutcome.Restored -> stringResource(
            R.string.settings_feedback_restore_ok,
            outcome.sessionsImported + outcome.spermTestsImported,
        )
        BackupOutcome.NothingToExport -> stringResource(R.string.settings_feedback_no_data)
        BackupOutcome.WriteFailed -> stringResource(R.string.settings_feedback_write_failed)
        BackupOutcome.NoFileFound -> stringResource(R.string.settings_feedback_no_file)
        BackupOutcome.InvalidFile -> stringResource(R.string.settings_feedback_invalid)
        BackupOutcome.AlreadyUpToDate -> stringResource(R.string.settings_feedback_up_to_date)
        BackupOutcome.SettingsApplied -> stringResource(R.string.settings_feedback_settings_applied)
        is BackupOutcome.Cleared -> if (outcome.backupsDeleted) {
            stringResource(R.string.settings_feedback_cleared_with_backups)
        } else {
            stringResource(R.string.settings_feedback_cleared)
        }
    }

    Row(
        modifier = modifier
            .semantics { liveRegion = LiveRegionMode.Polite }
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, accent.copy(alpha = FEEDBACK_BORDER_ALPHA), CircleShape)
            .clickable(onClick = onDismiss)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun BackupOutcome.isPositiveOutcome(): Boolean = this is BackupOutcome.Exported ||
    this is BackupOutcome.Restored ||
    this is BackupOutcome.AlreadyUpToDate ||
    this is BackupOutcome.SettingsApplied ||
    this is BackupOutcome.Cleared

@WearPreviewDevices
@Composable
private fun SettingsBackupFeedbackPreview() {
    PreciousTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            FeedbackToastPill(
                outcome = BackupOutcome.Exported("precious_backup.json"),
                onDismiss = {},
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp),
            )
        }
    }
}
