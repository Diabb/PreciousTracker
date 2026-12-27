package com.diabb.precioustracker.feature.settings

import android.text.format.DateFormat
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.CompactButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.feature.SettingsTestTags
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat

internal const val MIN_GOAL_HOURS = DomainConstants.MIN_GOAL_HOURS
internal const val MAX_GOAL_HOURS = DomainConstants.MAX_GOAL_HOURS

internal fun TransformingLazyColumnScope.settingsGoalSection(goalHours: Int, transformationSpec: TransformationSpec, onSetGoal: (Int) -> Unit) {
    item(key = "section_goal", contentType = "subheader") {
        ListHeader(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .transformedHeight(this, transformationSpec),
            contentColor = ListHeaderDefaults.subHeaderContentColor,
            contentPadding = ListHeaderDefaults.SubHeaderContentPadding,
            transformation = SurfaceTransformation(transformationSpec),
        ) {
            Text(
                text = stringResource(R.string.settings_section_goal),
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }

    item(key = "goal_stepper", contentType = "stepper") {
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
    onEditEveningTime: () -> Unit,
) {
    item(key = "section_notifications", contentType = "subheader") {
        ListHeader(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .transformedHeight(this, transformationSpec),
            contentColor = ListHeaderDefaults.subHeaderContentColor,
            contentPadding = ListHeaderDefaults.SubHeaderContentPadding,
            transformation = SurfaceTransformation(transformationSpec),
        ) {
            Text(
                text = stringResource(R.string.settings_section_notifications),
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }

    item(key = "notif_goal", contentType = "toggle") {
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

    item(key = "notif_pause", contentType = "toggle") {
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

    item(key = "notif_morning", contentType = "toggle") {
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
        item(key = "notif_morning_time", contentType = "time_action") {
            val context = LocalContext.current
            val locale = LocalConfiguration.current.locales[0]
            val formattedTime = DurationFormat.formatLocalTime(
                hour = settings.morningHour,
                minute = settings.morningMinute,
                is24Hour = DateFormat.is24HourFormat(context),
                locale = locale,
            )
            DataActionButton(
                label = stringResource(R.string.settings_reminder_time, formattedTime),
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

    item(key = "notif_evening", contentType = "toggle") {
        ReminderToggleItem(
            label = stringResource(R.string.settings_notif_evening),
            checked = settings.eveningNotifEnabled,
            onCheckedChange = { onAction(SettingsAction.SetEveningNotif(it)) },
            transformation = SurfaceTransformation(transformationSpec),
            modifier = Modifier
                .fillMaxWidth()
                .transformedHeight(this, transformationSpec)
                .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
        )
    }

    if (settings.eveningNotifEnabled) {
        item(key = "notif_evening_time", contentType = "time_action") {
            val context = LocalContext.current
            val locale = LocalConfiguration.current.locales[0]
            val formattedTime = DurationFormat.formatLocalTime(
                hour = settings.eveningHour,
                minute = settings.eveningMinute,
                is24Hour = DateFormat.is24HourFormat(context),
                locale = locale,
            )
            DataActionButton(
                label = stringResource(R.string.settings_reminder_time, formattedTime),
                iconRes = R.drawable.ic_clock,
                onClick = onEditEveningTime,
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
    item(key = "section_data", contentType = "subheader") {
        ListHeader(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .transformedHeight(this, transformationSpec),
            contentColor = ListHeaderDefaults.subHeaderContentColor,
            contentPadding = ListHeaderDefaults.SubHeaderContentPadding,
            transformation = SurfaceTransformation(transformationSpec),
        ) {
            Text(
                text = stringResource(R.string.settings_section_data),
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }

    item(key = "backup_json", contentType = "data_action") {
        DataActionButton(
            label = stringResource(R.string.settings_backup_json),
            iconRes = R.drawable.ic_export,
            enabled = !isBusy,
            onClick = { onAction(SettingsAction.ExportJson) },
            transformation = SurfaceTransformation(transformationSpec),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(SettingsTestTags.BACKUP_JSON)
                .transformedHeight(this, transformationSpec)
                .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
        )
    }

    item(key = "restore_json", contentType = "data_action") {
        DataActionButton(
            label = stringResource(R.string.settings_restore_json),
            iconRes = R.drawable.ic_import,
            enabled = !isBusy,
            onClick = { onAction(SettingsAction.RestoreJson) },
            transformation = SurfaceTransformation(transformationSpec),
            modifier = Modifier
                .fillMaxWidth()
                .transformedHeight(this, transformationSpec)
                .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
        )
    }

    item(key = "backup_encryption_warning", contentType = "caption") {
        Text(
            text = stringResource(R.string.settings_backup_encryption_warning),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .transformedHeight(this, transformationSpec),
        )
    }

    item(key = "clear_all", contentType = "destructive_action") {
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

@WearPreviewDevices
@Composable
private fun SettingsSectionsPreview() {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    PreciousTheme {
        ScreenScaffold(scrollState = columnState) { contentPadding ->
            TransformingLazyColumn(
                state = columnState,
                contentPadding = contentPadding,
            ) {
                settingsGoalSection(
                    goalHours = 15,
                    transformationSpec = transformationSpec,
                    onSetGoal = {},
                )
                settingsRemindersSection(
                    settings = AppSettings(),
                    transformationSpec = transformationSpec,
                    onAction = {},
                    onEditMorningTime = {},
                    onEditEveningTime = {},
                )
                settingsDataSection(
                    isBusy = false,
                    transformationSpec = transformationSpec,
                    onAction = {},
                    onRequestClearAll = {},
                )
            }
        }
    }
}
