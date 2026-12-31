package com.diabb.precioustracker.feature.settings

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimePickerType
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.backup.BackupOutcome
import com.diabb.precioustracker.core.designsystem.PreciousPickerScaffold
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.AppSettings
import java.time.LocalTime

@Composable
fun SettingsRoute(viewModel: SettingsViewModel = hiltViewModel()) {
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
            (action is SettingsAction.SetMorningNotif && action.enabled) ||
            (action is SettingsAction.SetEveningNotif && action.enabled)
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
                runCatching { context.startActivity(intent) }.onFailure {
                    pendingNotifAction = null
                }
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

private fun Context.hasNotificationPermission(): Boolean = ContextCompat.checkSelfPermission(
    this,
    Manifest.permission.POST_NOTIFICATIONS,
) == PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private enum class ReminderTimeTarget {
    MORNING,
    EVENING,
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
    var activeTimePicker by remember { mutableStateOf<ReminderTimeTarget?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }

    val timePickerTarget = activeTimePicker
    if (timePickerTarget != null) {
        val (initialTime, pickerLabel) = when (timePickerTarget) {
            ReminderTimeTarget.MORNING -> LocalTime.of(settings.morningHour, settings.morningMinute) to
                stringResource(R.string.settings_picker_morning)
            ReminderTimeTarget.EVENING -> LocalTime.of(settings.eveningHour, settings.eveningMinute) to
                stringResource(R.string.settings_picker_evening)
        }
        val timePickerType = if (DateFormat.is24HourFormat(LocalContext.current)) {
            TimePickerType.HoursMinutes24H
        } else {
            TimePickerType.HoursMinutesAmPm12H
        }
        PreciousPickerScaffold(
            label = pickerLabel,
            onDismiss = { activeTimePicker = null },
            modifier = modifier,
        ) {
            TimePicker(
                initialTime = initialTime,
                timePickerType = timePickerType,
                onTimePicked = { picked ->
                    activeTimePicker = null
                    when (timePickerTarget) {
                        ReminderTimeTarget.MORNING -> onAction(SettingsAction.SetMorningTime(picked.hour, picked.minute))
                        ReminderTimeTarget.EVENING -> onAction(SettingsAction.SetEveningTime(picked.hour, picked.minute))
                    }
                },
            )
        }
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
            item(key = "settings_header", contentType = "header") {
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
                onEditMorningTime = { activeTimePicker = ReminderTimeTarget.MORNING },
                onEditEveningTime = { activeTimePicker = ReminderTimeTarget.EVENING },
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

@WearPreviewDevices
@WearPreviewFontScales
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
