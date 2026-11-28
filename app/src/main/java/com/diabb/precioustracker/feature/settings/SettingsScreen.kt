package com.diabb.precioustracker.feature.settings

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CheckboxButton
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.CompactButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.ListSubHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimePickerType
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.backup.BackupOutcome
import com.diabb.precioustracker.core.designsystem.LocalPreciousColors
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.feature.SettingsTestTags
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.time.Duration.Companion.milliseconds

private const val MIN_GOAL_HOURS = 1
private const val MAX_GOAL_HOURS = 24
private const val FEEDBACK_TOAST_DURATION_MS = 1_800L
private const val FEEDBACK_FADE_IN_MS = 140
private const val FEEDBACK_FADE_OUT_MS = 180
private const val FEEDBACK_BORDER_ALPHA = 0.45f

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var feedbackOutcome by remember { mutableStateOf<BackupOutcome?>(null) }
    var pendingNotifAction by remember { mutableStateOf<SettingsAction?>(null) }
    var showPermissionRationale by remember { mutableStateOf(false) }
    var showOpenSettingsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { outcome ->
            feedbackOutcome = outcome
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val action = pendingNotifAction
        if (action != null && context.hasNotificationPermission()) {
            pendingNotifAction = null
            showOpenSettingsDialog = false
            viewModel.onAction(action)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingNotifAction
        if (granted) {
            pendingNotifAction = null
            if (action != null) viewModel.onAction(action)
        } else {
            val canShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.POST_NOTIFICATIONS,
                )
            if (!canShowRationale) {
                showOpenSettingsDialog = true
            } else {
                pendingNotifAction = null
            }
        }
    }

    val onActionWithPermission: (SettingsAction) -> Unit = { action ->
        val enablesNotif = (action is SettingsAction.SetGoalNotif && action.enabled) ||
            (action is SettingsAction.SetPauseNotif && action.enabled) ||
            (action is SettingsAction.SetMorningNotif && action.enabled)
        if (enablesNotif && !context.hasNotificationPermission()) {
            pendingNotifAction = action
            showPermissionRationale = true
        } else {
            viewModel.onAction(action)
        }
    }

    if (showPermissionRationale) {
        NotificationPermissionDialog(
            onAllow = {
                showPermissionRationale = false
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onDismiss = {
                showPermissionRationale = false
                pendingNotifAction = null
            },
        )
    }

    if (showOpenSettingsDialog) {
        NotificationSettingsDialog(
            onOpenSettings = {
                showOpenSettingsDialog = false
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                context.startActivity(intent)
            },
            onDismiss = {
                showOpenSettingsDialog = false
                pendingNotifAction = null
            },
        )
    }

    SettingsScreen(
        uiState = uiState,
        feedbackOutcome = feedbackOutcome,
        onDismissFeedback = { feedbackOutcome = null },
        onAction = onActionWithPermission,
    )
}

private fun Context.hasNotificationPermission(): Boolean =
    ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    feedbackOutcome: BackupOutcome?,
    onDismissFeedback: () -> Unit,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = uiState.settings
    var showTimePicker by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }

    if (showTimePicker) {
        TimePicker(
            initialTime = LocalTime.of(settings.morningHour, settings.morningMinute),
            timePickerType = TimePickerType.HoursMinutes24H,
            onTimePicked = { picked ->
                showTimePicker = false
                onAction(SettingsAction.SetMorningTime(picked.hour, picked.minute))
            },
            modifier = modifier,
        )
        return
    }

    if (showClearDialog) {
        ClearAllConfirmDialog(
            onConfirm = { deleteBackups ->
                showClearDialog = false
                onAction(SettingsAction.ClearAll(deleteBackups = deleteBackups))
            },
            onDismiss = { showClearDialog = false },
        )
    }

    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    ScreenScaffold(
        scrollState = columnState,
        modifier = modifier,
        scrollIndicator = {
            if (!LocalScrollCaptureInProgress.current) {
                ScrollIndicator(state = columnState)
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = contentPadding,
        ) {
            item(key = "settings_header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            settingsGoalSection(
                goalHours = settings.goalHours,
                transformationSpec = transformationSpec,
                onSetGoal = { onAction(SettingsAction.SetGoalHours(it)) },
            )

            settingsRemindersSection(
                settings = settings,
                transformationSpec = transformationSpec,
                onAction = onAction,
                onEditMorningTime = { showTimePicker = true },
            )

            settingsDataSection(
                isBusy = uiState.isBusy,
                transformationSpec = transformationSpec,
                onAction = onAction,
                onRequestClearAll = { showClearDialog = true },
            )
        }

        FeedbackToastOverlay(
            outcome = feedbackOutcome,
            onDismiss = onDismissFeedback,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp, start = 16.dp, end = 16.dp),
        )
    }
}

private fun TransformingLazyColumnScope.settingsGoalSection(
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

private fun TransformingLazyColumnScope.settingsRemindersSection(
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

private fun TransformingLazyColumnScope.settingsDataSection(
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

@Composable
private fun ReminderToggleItem(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    transformation: SurfaceTransformation,
    modifier: Modifier = Modifier,
) {
    SwitchButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        transformation = transformation,
        modifier = modifier,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

@Composable
private fun GoalStepperRow(
    goalHours: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    val a11yDec = stringResource(R.string.a11y_decrease_goal)
    val a11yInc = stringResource(R.string.a11y_increase_goal)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        FilledTonalIconButton(
            onClick = onDecrement,
            enabled = goalHours > MIN_GOAL_HOURS,
            modifier = Modifier
                .size(38.dp)
                .semantics { contentDescription = a11yDec },
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_remove),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = stringResource(R.string.settings_goal_hours, goalHours),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag(SettingsTestTags.GOAL_VALUE),
        )
        FilledTonalIconButton(
            onClick = onIncrement,
            enabled = goalHours < MAX_GOAL_HOURS,
            modifier = Modifier
                .size(38.dp)
                .semantics { contentDescription = a11yInc },
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_add),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun DataActionButton(
    label: String,
    iconRes: Int,
    onClick: () -> Unit,
    transformation: SurfaceTransformation,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        transformation = transformation,
        modifier = modifier,
        icon = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        },
    ) {
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NotificationPermissionDialog(
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
) {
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
            AlertDialogDefaults.ConfirmButton(onClick = onAllow)
        },
        dismissButton = {
            AlertDialogDefaults.DismissButton(onClick = onDismiss)
        },
    )
}

@Composable
private fun NotificationSettingsDialog(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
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
            AlertDialogDefaults.ConfirmButton(onClick = onOpenSettings)
        },
        dismissButton = {
            AlertDialogDefaults.DismissButton(onClick = onDismiss)
        },
    )
}

@Composable
private fun ClearAllConfirmDialog(
    onConfirm: (deleteBackups: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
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
            AlertDialogDefaults.ConfirmButton(
                onClick = { onConfirm(deleteBackups) },
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            )
        },
        dismissButton = {
            AlertDialogDefaults.DismissButton(onClick = onDismiss)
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

@Composable
private fun FeedbackToastOverlay(
    outcome: BackupOutcome?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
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

    AnimatedVisibility(
        visible = outcome != null,
        enter = fadeIn(tween(FEEDBACK_FADE_IN_MS)),
        exit = fadeOut(tween(FEEDBACK_FADE_OUT_MS)),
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
private fun FeedbackToastPill(
    outcome: BackupOutcome,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = LocalPreciousColors.current
    val isSuccess = outcome.isPositiveOutcome()
    val accent = if (isSuccess) extended.sage else MaterialTheme.colorScheme.error
    val iconRes = if (isSuccess) R.drawable.ic_check else R.drawable.ic_error
    val message = when (outcome) {
        is BackupOutcome.Exported -> if (outcome.fileName.endsWith(".csv")) {
            stringResource(R.string.settings_feedback_csv_export_ok)
        } else {
            stringResource(R.string.settings_feedback_backup_ok)
        }
        is BackupOutcome.Restored -> stringResource(
            R.string.settings_feedback_restore_ok,
            outcome.sessionsImported + outcome.spermTestsImported,
        )
        BackupOutcome.NothingToExport -> stringResource(R.string.settings_feedback_no_data)
        BackupOutcome.WriteFailed -> stringResource(R.string.settings_feedback_write_failed)
        BackupOutcome.NoFileFound -> stringResource(R.string.settings_feedback_no_file)
        BackupOutcome.InvalidFile -> stringResource(R.string.settings_feedback_invalid)
        BackupOutcome.AlreadyUpToDate -> stringResource(R.string.settings_feedback_up_to_date)
        is BackupOutcome.Cleared -> if (outcome.backupsDeleted) {
            stringResource(R.string.settings_feedback_cleared_with_backups)
        } else {
            stringResource(R.string.settings_feedback_cleared)
        }
    }

    Row(
        modifier = modifier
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

private fun BackupOutcome.isPositiveOutcome(): Boolean =
    this is BackupOutcome.Exported ||
        this is BackupOutcome.Restored ||
        this is BackupOutcome.AlreadyUpToDate ||
        this is BackupOutcome.Cleared

@WearPreviewDevices
@Composable
private fun SettingsScreenPreview() {
    PreciousTheme {
        SettingsScreen(
            uiState = SettingsUiState(
                settings = AppSettings(
                    goalHours = 15,
                    goalNotifEnabled = true,
                    pauseNotifEnabled = true,
                    morningNotifEnabled = true,
                    morningHour = 8,
                    morningMinute = 15,
                ),
            ),
            feedbackOutcome = null,
            onDismissFeedback = {},
            onAction = {},
        )
    }
}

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
