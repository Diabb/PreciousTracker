package com.diabb.precioustracker.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.CompactButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListSubHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.feature.SettingsTestTags

internal const val MIN_GOAL_HOURS = 1
internal const val MAX_GOAL_HOURS = 24

internal fun TransformingLazyColumnScope.settingsGoalSection(
    goalHours: Int,
    transformationSpec: TransformationSpec,
    onSetGoal: (Int) -> Unit,
) {
    item(key = "section_goal") {
        ListSubHeader(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .transformedHeight(this, transformationSpec),
            transformation = SurfaceTransformation(transformationSpec),
        ) {
            Text(text = stringResource(R.string.settings_section_goal))
        }
    }

    item(key = "goal_stepper") {
        GoalStepperRow(
            goalHours = goalHours,
            onDecrement = { onSetGoal((goalHours - 1).coerceAtLeast(MIN_GOAL_HOURS)) },
            onIncrement = { onSetGoal((goalHours + 1).coerceAtMost(MAX_GOAL_HOURS)) },
        )
    }
}

internal fun TransformingLazyColumnScope.settingsRemindersSection(
    settings: AppSettings,
    transformationSpec: TransformationSpec,
    onAction: (SettingsAction) -> Unit,
    onEditMorningTime: () -> Unit,
) {
    item(key = "section_notifications") {
        ListSubHeader(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .transformedHeight(this, transformationSpec),
            transformation = SurfaceTransformation(transformationSpec),
        ) {
            Text(text = stringResource(R.string.settings_section_notifications))
        }
    }

    item(key = "notif_goal") {
        ReminderToggleItem(
            label = stringResource(R.string.settings_notif_goal),
            checked = settings.goalNotifEnabled,
            onCheckedChange = { onAction(SettingsAction.SetGoalNotif(it)) },
            transformation = SurfaceTransformation(transformationSpec),
            modifier = Modifier
                .fillMaxWidth()
                .transformedHeight(this, transformationSpec)
                .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
        )
    }

    item(key = "notif_pause") {
        ReminderToggleItem(
            label = stringResource(R.string.settings_notif_pause),
            checked = settings.pauseNotifEnabled,
            onCheckedChange = { onAction(SettingsAction.SetPauseNotif(it)) },
            transformation = SurfaceTransformation(transformationSpec),
            modifier = Modifier
                .fillMaxWidth()
                .transformedHeight(this, transformationSpec)
                .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
        )
    }

    item(key = "notif_morning") {
        ReminderToggleItem(
            label = stringResource(R.string.settings_notif_morning),
            checked = settings.morningNotifEnabled,
            onCheckedChange = { onAction(SettingsAction.SetMorningNotif(it)) },
            transformation = SurfaceTransformation(transformationSpec),
            modifier = Modifier
                .fillMaxWidth()
                .transformedHeight(this, transformationSpec)
                .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
        )
    }

    if (settings.morningNotifEnabled) {
        item(key = "notif_morning_time") {
            val locale = LocalConfiguration.current.locales[0]
            val formattedTime = String.format(locale, "%02d:%02d", settings.morningHour, settings.morningMinute)
            DataActionButton(
                label = stringResource(R.string.settings_morning_time, formattedTime),
                iconRes = R.drawable.ic_clock,
                onClick = onEditMorningTime,
                transformation = SurfaceTransformation(transformationSpec),
                modifier = Modifier
                    .fillMaxWidth()
                    .transformedHeight(this, transformationSpec)
                    .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
            )
        }
    }
}

internal fun TransformingLazyColumnScope.settingsDataSection(
    isBusy: Boolean,
    transformationSpec: TransformationSpec,
    onAction: (SettingsAction) -> Unit,
    onRequestClearAll: () -> Unit,
) {
    item(key = "section_data") {
        ListSubHeader(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .transformedHeight(this, transformationSpec),
            transformation = SurfaceTransformation(transformationSpec),
        ) {
            Text(text = stringResource(R.string.settings_section_data))
        }
    }

    item(key = "backup_export_row") {
        BackupActionRow(
            caption = stringResource(R.string.settings_backup_export_label),
            iconRes = R.drawable.ic_export,
            enabled = !isBusy,
            jsonAction = BackupButtonSpec(
                a11y = stringResource(R.string.settings_backup_json),
                tag = SettingsTestTags.BACKUP_JSON,
                onClick = { onAction(SettingsAction.ExportJson) },
            ),
            csvAction = BackupButtonSpec(
                a11y = stringResource(R.string.settings_export_csv),
                onClick = { onAction(SettingsAction.ExportCsv) },
            ),
        )
    }

    item(key = "backup_import_row") {
        BackupActionRow(
            caption = stringResource(R.string.settings_backup_import_label),
            iconRes = R.drawable.ic_import,
            enabled = !isBusy,
            jsonAction = BackupButtonSpec(
                a11y = stringResource(R.string.settings_restore_json),
                onClick = { onAction(SettingsAction.RestoreJson) },
            ),
            csvAction = BackupButtonSpec(
                a11y = stringResource(R.string.settings_import_csv),
                onClick = { onAction(SettingsAction.ImportCsv) },
            ),
        )
    }

    item(key = "clear_all") {
        CompactButton(
            onClick = onRequestClearAll,
            enabled = !isBusy,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
            transformation = SurfaceTransformation(transformationSpec),
            modifier = Modifier
                .testTag(SettingsTestTags.CLEAR_ALL)
                .transformedHeight(this, transformationSpec),
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(CompactButtonDefaults.ExtraSmallIconSize),
                )
            },
            label = {
                Text(
                    text = stringResource(R.string.settings_clear_all),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )
    }
}

private data class BackupButtonSpec(
    val a11y: String,
    val tag: String? = null,
    val onClick: () -> Unit,
)

@Composable
private fun BackupActionRow(
    caption: String,
    iconRes: Int,
    enabled: Boolean,
    jsonAction: BackupButtonSpec,
    csvAction: BackupButtonSpec,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = caption,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val jsonModifier = Modifier
                .weight(1f)
                .semantics { contentDescription = jsonAction.a11y }
                .let { mod -> if (jsonAction.tag != null) mod.testTag(jsonAction.tag) else mod }
            CompactFormatButton(
                formatLabel = stringResource(R.string.settings_format_json),
                iconRes = iconRes,
                enabled = enabled,
                onClick = jsonAction.onClick,
                modifier = jsonModifier,
            )
            CompactFormatButton(
                formatLabel = stringResource(R.string.settings_format_csv),
                iconRes = iconRes,
                enabled = enabled,
                onClick = csvAction.onClick,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = csvAction.a11y },
            )
        }
    }
}

@Composable
private fun CompactFormatButton(
    formatLabel: String,
    iconRes: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CompactButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.filledTonalButtonColors(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = modifier,
        icon = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(CompactButtonDefaults.ExtraSmallIconSize),
            )
        },
        label = {
            Text(
                text = formatLabel,
                maxLines = 1,
                softWrap = false,
            )
        },
    )
}

@WearPreviewDevices
@Composable
private fun SettingsBackupSectionPreview() {
    PreciousTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_section_data),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            BackupActionRow(
                caption = stringResource(R.string.settings_backup_export_label),
                iconRes = R.drawable.ic_export,
                enabled = true,
                jsonAction = BackupButtonSpec(a11y = "Exporter JSON", onClick = {}),
                csvAction = BackupButtonSpec(a11y = "Exporter CSV", onClick = {}),
            )
            BackupActionRow(
                caption = stringResource(R.string.settings_backup_import_label),
                iconRes = R.drawable.ic_import,
                enabled = true,
                jsonAction = BackupButtonSpec(a11y = "Importer JSON", onClick = {}),
                csvAction = BackupButtonSpec(a11y = "Importer CSV", onClick = {}),
            )
            CompactButton(
                onClick = {},
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(CompactButtonDefaults.ExtraSmallIconSize),
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.settings_clear_all),
                        maxLines = 1,
                    )
                },
            )
        }
    }
}
