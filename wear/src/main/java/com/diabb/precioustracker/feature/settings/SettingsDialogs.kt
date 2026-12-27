package com.diabb.precioustracker.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CheckboxButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousDialogConfirmButton
import com.diabb.precioustracker.core.designsystem.PreciousDialogDismissButton

@Composable
internal fun NotificationPermissionDialog(onAllow: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.perm_notif_title),
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.perm_notif_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        },
        confirmButton = {
            PreciousDialogConfirmButton(
                onClick = onAllow,
                contentDescription = stringResource(R.string.perm_notif_allow),
            )
        },
        dismissButton = {
            PreciousDialogDismissButton(
                onClick = onDismiss,
                contentDescription = stringResource(R.string.perm_notif_later),
            )
        },
    )
}

@Composable
internal fun NotificationSettingsDialog(onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.perm_notif_settings_title),
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.perm_notif_settings_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        },
        confirmButton = {
            PreciousDialogConfirmButton(
                onClick = onOpenSettings,
                contentDescription = stringResource(R.string.perm_notif_settings_open),
            )
        },
        dismissButton = {
            PreciousDialogDismissButton(onClick = onDismiss)
        },
    )
}

@Composable
internal fun ClearAllConfirmDialog(onConfirm: (deleteBackups: Boolean) -> Unit, onDismiss: () -> Unit) {
    var deleteBackups by remember { mutableStateOf(false) }
    val dialogTransformSpec = rememberTransformationSpec()

    AlertDialog(
        visible = true,
        onDismissRequest = onDismiss,
        transformationSpec = dialogTransformSpec,
        title = {
            Text(
                text = stringResource(R.string.settings_clear_all_title),
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.settings_clear_all_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        },
        confirmButton = {
            PreciousDialogConfirmButton(
                onClick = { onConfirm(deleteBackups) },
                contentDescription = stringResource(R.string.action_delete),
                destructive = true,
            )
        },
        dismissButton = {
            PreciousDialogDismissButton(onClick = onDismiss)
        },
    ) {
        item(key = "clear_include_backups") {
            CheckboxButton(
                checked = deleteBackups,
                onCheckedChange = { deleteBackups = it },
                transformation = SurfaceTransformation(dialogTransformSpec),
                modifier = Modifier
                    .fillMaxWidth()
                    .transformedHeight(this, dialogTransformSpec)
                    .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
            ) {
                Text(
                    text = stringResource(R.string.settings_clear_include_backups),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
