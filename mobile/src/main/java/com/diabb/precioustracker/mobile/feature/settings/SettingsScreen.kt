package com.diabb.precioustracker.mobile.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import kotlin.math.roundToInt

private const val DEFAULT_EXPORT_NAME = "precious_backup.json"
private const val MIME_JSON = "application/json"
private val IMPORT_MIME_TYPES = arrayOf(MIME_JSON, "text/plain", "application/octet-stream")

@Composable
fun SettingsRoute(viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val resources = LocalResources.current

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(MIME_JSON),
    ) { uri -> if (uri != null) viewModel.exportBackup(context.contentResolver, uri) }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.importBackup(context.contentResolver, uri) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {}

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { feedback ->
            val msgRes = when (feedback) {
                SettingsFeedback.COMMAND_OK -> R.string.msg_command_ok
                SettingsFeedback.COMMAND_INVALID -> R.string.msg_command_invalid_range
                SettingsFeedback.COMMAND_FAILED -> R.string.msg_command_failed
                SettingsFeedback.EXPORT_SUCCESS -> R.string.msg_export_success
                SettingsFeedback.EXPORT_FAILED -> R.string.msg_export_failed
                SettingsFeedback.IMPORT_SENT -> R.string.msg_import_sent
                SettingsFeedback.IMPORT_INVALID -> R.string.msg_import_invalid
                SettingsFeedback.IMPORT_FAILED -> R.string.msg_import_failed
                SettingsFeedback.CLEARED -> R.string.msg_cleared
                SettingsFeedback.MIGRATION_OK -> R.string.msg_migration_ok
                SettingsFeedback.MIGRATION_ACTIVE_SESSION -> R.string.msg_migration_active_session
                SettingsFeedback.MIGRATION_FAILED -> R.string.msg_migration_failed
                SettingsFeedback.SWITCHED_TO_LOCAL -> R.string.msg_switched_to_local
            }
            snackbarHostState.showSnackbar(resources.getString(msgRes))
        }
    }

    SettingsScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onUpdateSettings = { updated ->
            val enablingNotif = updated.goalNotifEnabled || updated.pauseNotifEnabled || updated.morningNotifEnabled || updated.eveningNotifEnabled
            if (enablingNotif && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (!granted) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            viewModel.updateSettings(updated)
        },
        onExportConfirmed = { exportLauncher.launch(DEFAULT_EXPORT_NAME) },
        onImportClick = { importLauncher.launch(IMPORT_MIME_TYPES) },
        onClearConfirmed = viewModel::clearAll,
        onMigrateConfirmed = viewModel::migrateToWatch,
        onSwitchLocalConfirmed = viewModel::switchToAutonomousLocal,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    snackbarHostState: SnackbarHostState,
    onUpdateSettings: (SnapshotSettings) -> Unit,
    onExportConfirmed: () -> Unit,
    onImportClick: () -> Unit,
    onClearConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    onMigrateConfirmed: () -> Unit = {},
    onSwitchLocalConfirmed: () -> Unit = {},
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val enabled = state.isConnected && !state.isBusy
    var showExportWarning by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showMigrateConfirm by remember { mutableStateOf(false) }
    var showSwitchLocalConfirm by remember { mutableStateOf(false) }
    var editingMorningTime by remember { mutableStateOf(false) }
    var editingEveningTime by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = null,
                        tint = PreciousMobileColors.Primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = stringResource(R.string.nav_settings),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PreciousMobileColors.OnSurface,
                    )
                }
            }
            item { GoalSectionCard(state.settings, enabled, onUpdateSettings) }
            item {
                RemindersSectionCard(
                    settings = state.settings,
                    enabled = enabled,
                    is24Hour = is24Hour,
                    onUpdateSettings = onUpdateSettings,
                    onEditMorning = { editingMorningTime = true },
                    onEditEvening = { editingEveningTime = true },
                )
            }
            item {
                BackupSectionCard(state.hasSnapshot && !state.isBusy, enabled, { showExportWarning = true }, onImportClick)
            }
            item {
                DangerSectionCard(
                    enabled = enabled,
                    canSwitchToLocal = state.isCompanionMode && !state.isBusy,
                    onClearClick = { showClearConfirm = true },
                    onSwitchLocalClick = { showSwitchLocalConfirm = true },
                )
            }
            item {
                AboutSectionCard(
                    connectionState = state.connectionState,
                    canMigrate = !state.isCompanionMode && state.nearbyWatchConnected && !state.isBusy,
                    onMigrateClick = { showMigrateConfirm = true },
                )
            }
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }

    if (showExportWarning) {
        SettingsConfirmDialog(
            titleRes = R.string.settings_export_warning_title,
            bodyRes = R.string.settings_export_warning_body,
            onDismiss = { showExportWarning = false },
            onConfirm = {
                showExportWarning = false
                onExportConfirmed()
            },
        )
    }

    if (showClearConfirm) {
        SettingsConfirmDialog(
            titleRes = R.string.settings_clear_confirm_title,
            bodyRes = R.string.settings_clear_confirm_body,
            isDestructive = true,
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                showClearConfirm = false
                onClearConfirmed()
            },
        )
    }

    if (showMigrateConfirm) {
        SettingsConfirmDialog(
            titleRes = R.string.settings_migrate_confirm_title,
            bodyRes = R.string.settings_migrate_confirm_body,
            onDismiss = { showMigrateConfirm = false },
            onConfirm = {
                showMigrateConfirm = false
                onMigrateConfirmed()
            },
        )
    }

    if (showSwitchLocalConfirm) {
        SettingsConfirmDialog(
            titleRes = R.string.settings_switch_local_title,
            bodyRes = R.string.settings_switch_local_body,
            onDismiss = { showSwitchLocalConfirm = false },
            onConfirm = {
                showSwitchLocalConfirm = false
                onSwitchLocalConfirmed()
            },
        )
    }

    if (editingMorningTime || editingEveningTime) {
        val isMorning = editingMorningTime
        SettingsTimePickerDialog(
            initialHour = if (isMorning) state.settings.morningHour else state.settings.eveningHour,
            initialMinute = if (isMorning) state.settings.morningMinute else state.settings.eveningMinute,
            is24Hour = is24Hour,
            onDismiss = {
                editingMorningTime = false
                editingEveningTime = false
            },
            onConfirm = { hour, minute ->
                val updated = if (isMorning) {
                    state.settings.copy(morningHour = hour, morningMinute = minute)
                } else {
                    state.settings.copy(eveningHour = hour, eveningMinute = minute)
                }
                onUpdateSettings(updated)
                editingMorningTime = false
                editingEveningTime = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoalSectionCard(settings: SnapshotSettings, enabled: Boolean, onUpdateSettings: (SnapshotSettings) -> Unit) {
    val sliderState = remember {
        SliderState(
            value = settings.goalHours.toFloat(),
            steps = DomainConstants.MAX_GOAL_HOURS - DomainConstants.MIN_GOAL_HOURS - 1,
            trackRange = DomainConstants.MIN_GOAL_HOURS.toFloat()..DomainConstants.MAX_GOAL_HOURS.toFloat(),
        )
    }
    LaunchedEffect(settings.goalHours) {
        if (sliderState.value.roundToInt() != settings.goalHours) {
            sliderState.value = settings.goalHours.toFloat()
        }
    }
    val displayedHours = sliderState.value.roundToInt().coerceIn(DomainConstants.MIN_GOAL_HOURS, DomainConstants.MAX_GOAL_HOURS)
    val updateHours: (Int) -> Unit = { target ->
        val clamped = target.coerceIn(DomainConstants.MIN_GOAL_HOURS, DomainConstants.MAX_GOAL_HOURS)
        sliderState.value = clamped.toFloat()
        if (clamped != settings.goalHours) {
            onUpdateSettings(settings.copy(goalHours = clamped))
        }
    }
    PreciousCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.ic_clock), contentDescription = null, tint = PreciousMobileColors.Primary, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.settings_goal_section), style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.OnSurface)
            }
            Text(
                text = "${displayedHours}h",
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = PreciousMobileColors.Primary,
                modifier = Modifier
                    .background(PreciousMobileColors.AmberContainer, RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalIconButton(
                onClick = { updateHours(displayedHours - 1) },
                enabled = enabled && displayedHours > DomainConstants.MIN_GOAL_HOURS,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = PreciousMobileColors.SurfaceElevated,
                    contentColor = PreciousMobileColors.Primary,
                ),
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_remove),
                    contentDescription = stringResource(R.string.settings_goal_decrease_cd),
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Slider(
                    state = sliderState,
                    onValueChange = { value ->
                        sliderState.value = value
                    },
                    onValueChangeFinished = {
                        val hours = sliderState.value.roundToInt().coerceIn(DomainConstants.MIN_GOAL_HOURS, DomainConstants.MAX_GOAL_HOURS)
                        if (hours != settings.goalHours) {
                            onUpdateSettings(settings.copy(goalHours = hours))
                        }
                    },
                    enabled = enabled,
                    colors = SliderDefaults.colors(
                        thumbColor = PreciousMobileColors.Primary,
                        activeTrackColor = PreciousMobileColors.Primary,
                        inactiveTrackColor = PreciousMobileColors.Track,
                        activeTickColor = PreciousMobileColors.OnPrimary,
                        inactiveTickColor = PreciousMobileColors.OnSurfaceMuted,
                    ),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${DomainConstants.MIN_GOAL_HOURS}h", style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
                    Text("${DomainConstants.MAX_GOAL_HOURS}h", style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
                }
            }
            FilledTonalIconButton(
                onClick = { updateHours(displayedHours + 1) },
                enabled = enabled && displayedHours < DomainConstants.MAX_GOAL_HOURS,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = PreciousMobileColors.SurfaceElevated,
                    contentColor = PreciousMobileColors.Primary,
                ),
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.settings_goal_increase_cd),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun RemindersSectionCard(
    settings: SnapshotSettings,
    enabled: Boolean,
    is24Hour: Boolean,
    onUpdateSettings: (SnapshotSettings) -> Unit,
    onEditMorning: () -> Unit,
    onEditEvening: () -> Unit,
) {
    PreciousCard {
        Text(stringResource(R.string.settings_reminders_section), style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.OnSurface)
        ToggleRow(stringResource(R.string.settings_goal_notif), settings.goalNotifEnabled, enabled, null, null) {
            onUpdateSettings(settings.copy(goalNotifEnabled = it))
        }
        ToggleRow(stringResource(R.string.settings_pause_notif), settings.pauseNotifEnabled, enabled, null, null) {
            onUpdateSettings(settings.copy(pauseNotifEnabled = it))
        }
        ToggleRow(
            label = stringResource(R.string.settings_morning_notif),
            checked = settings.morningNotifEnabled,
            enabled = enabled,
            timeText = DurationFormat.formatLocalTime(settings.morningHour, settings.morningMinute, is24Hour),
            onTimeClick = onEditMorning,
        ) { onUpdateSettings(settings.copy(morningNotifEnabled = it)) }
        ToggleRow(
            label = stringResource(R.string.settings_evening_notif),
            checked = settings.eveningNotifEnabled,
            enabled = enabled,
            timeText = DurationFormat.formatLocalTime(settings.eveningHour, settings.eveningMinute, is24Hour),
            onTimeClick = onEditEvening,
        ) { onUpdateSettings(settings.copy(eveningNotifEnabled = it)) }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, enabled: Boolean, timeText: String?, onTimeClick: (() -> Unit)?, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = PreciousMobileColors.OnSurface, modifier = Modifier.weight(1f))
        if (timeText != null && onTimeClick != null) {
            TextButton(onClick = onTimeClick, enabled = enabled) {
                val timeColor = if (checked) PreciousMobileColors.Primary else PreciousMobileColors.OnSurfaceMuted
                Text(text = timeText, color = timeColor)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PreciousMobileColors.OnPrimary,
                checkedTrackColor = PreciousMobileColors.Primary,
                uncheckedThumbColor = PreciousMobileColors.OnSurfaceMuted,
                uncheckedTrackColor = PreciousMobileColors.SurfaceElevated,
                uncheckedBorderColor = PreciousMobileColors.HairlineBronze,
            ),
        )
    }
}

@Composable
private fun BackupSectionCard(canExport: Boolean, canImport: Boolean, onExportClick: () -> Unit, onImportClick: () -> Unit) {
    PreciousCard {
        Text(stringResource(R.string.settings_backup_section), style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.OnSurface)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onExportClick, enabled = canExport, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(48.dp)) {
                Icon(painterResource(R.drawable.ic_export), contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_export_json))
            }
            Button(onClick = onImportClick, enabled = canImport, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(48.dp)) {
                Icon(painterResource(R.drawable.ic_import), contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_import_json))
            }
        }
    }
}

@Composable
private fun DangerSectionCard(enabled: Boolean, canSwitchToLocal: Boolean, onClearClick: () -> Unit, onSwitchLocalClick: () -> Unit) {
    PreciousCard {
        Text(stringResource(R.string.settings_danger_section), style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.Error)
        if (canSwitchToLocal) {
            OutlinedButton(onClick = onSwitchLocalClick, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(stringResource(R.string.settings_switch_to_local))
            }
        }
        Button(
            onClick = onClearClick,
            enabled = enabled,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PreciousMobileColors.Error),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(painterResource(R.drawable.ic_delete), contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_clear_all))
        }
    }
}

@Composable
private fun AboutSectionCard(connectionState: WatchConnectionState, canMigrate: Boolean, onMigrateClick: () -> Unit) {
    PreciousCard {
        Text(stringResource(R.string.settings_about_section), style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.OnSurface)
        val status = when (connectionState) {
            is WatchConnectionState.Connected -> stringResource(R.string.connection_connected, connectionState.displayName)
            WatchConnectionState.Disconnected -> stringResource(R.string.connection_offline_title)
            WatchConnectionState.WatchAppNotInstalled -> stringResource(R.string.connection_watch_missing_title)
            WatchConnectionState.AutonomousLocal -> stringResource(R.string.connection_autonomous_title)
            WatchConnectionState.PlayServicesUnavailable -> stringResource(R.string.connection_gms_missing_title)
        }
        Text(status, style = MaterialTheme.typography.bodyMedium, color = PreciousMobileColors.Primary)
        if (canMigrate) {
            Button(onClick = onMigrateClick, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(stringResource(R.string.settings_migrate_to_watch))
            }
        }
        Text(stringResource(R.string.settings_standalone_note), style = MaterialTheme.typography.bodySmall, color = PreciousMobileColors.OnSurfaceMuted)
    }
}

@Composable
private fun SettingsConfirmDialog(titleRes: Int, bodyRes: Int, onDismiss: () -> Unit, onConfirm: () -> Unit, isDestructive: Boolean = false) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = { Text(stringResource(bodyRes)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                if (isDestructive) {
                    Text(stringResource(R.string.action_confirm), color = PreciousMobileColors.Error)
                } else {
                    Text(stringResource(R.string.action_confirm))
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsTimePickerDialog(initialHour: Int, initialMinute: Int, is24Hour: Boolean, onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    val pickerState = rememberTimePickerState(initialHour = initialHour, initialMinute = initialMinute, is24Hour = is24Hour)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state = pickerState) },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) { Text(stringResource(R.string.action_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Preview
@Composable
private fun SettingsScreenPreview() {
    PreciousMobileTheme {
        SettingsScreen(
            state = SettingsUiState(
                settings = SnapshotSettings(goalHours = 15, morningNotifEnabled = true),
                hasSnapshot = true,
                connectionState = WatchConnectionState.Connected("w1", "Pixel Watch"),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onUpdateSettings = {},
            onExportConfirmed = {},
            onImportClick = {},
            onClearConfirmed = {},
        )
    }
}
