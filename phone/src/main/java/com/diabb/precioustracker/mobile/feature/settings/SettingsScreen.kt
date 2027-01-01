package com.diabb.precioustracker.mobile.feature.settings

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.data.MobileThemeMode
import com.diabb.precioustracker.mobile.core.datalayer.MigrationConflictResolution
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.MobileContentMaxWidth
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.common.MigrateToWatchConfirmDialog
import com.diabb.precioustracker.mobile.feature.common.MigrationConflictsDialog
import com.diabb.precioustracker.mobile.feature.common.SwitchToLocalConfirmDialog
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import kotlin.math.roundToInt

private const val DEFAULT_EXPORT_NAME = "precious_backup.json"
private const val MIME_JSON = "application/json"
private val IMPORT_MIME_TYPES = arrayOf(MIME_JSON, "text/plain", "application/octet-stream")
private val APK_MIME_TYPES = arrayOf("application/vnd.android.package-archive", "application/octet-stream")

@Composable
fun SettingsRoute(
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    sharedApkUri: Uri? = null,
    onSharedApkConsumed: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingConflicts by viewModel.pendingMigrationConflicts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val latestIsCompanion by rememberUpdatedState(state.isCompanionMode)
    var showNotifDeniedDialog by rememberSaveable { mutableStateOf(false) }
    var showNotifRationaleDialog by rememberSaveable { mutableStateOf(false) }
    var pendingNotifSettings by remember { mutableStateOf<SnapshotSettings?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(MIME_JSON),
    ) { uri -> if (uri != null) viewModel.exportBackup(context.contentResolver, uri) }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.importBackup(context.contentResolver, uri) }
    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.inspectWatchApk(context.contentResolver, uri) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val pending = pendingNotifSettings
        pendingNotifSettings = null
        if (granted) {
            if (pending != null) viewModel.updateSettings(pending)
        } else {
            showNotifDeniedDialog = true
        }
    }

    LaunchedEffect(sharedApkUri) {
        if (sharedApkUri != null) {
            viewModel.inspectWatchApk(context.contentResolver, sharedApkUri)
            onSharedApkConsumed()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { feedback ->
            snackbarHostState.showSnackbar(resources.getString(settingsFeedbackMessageRes(feedback, latestIsCompanion)))
        }
    }

    SettingsScreen(
        state = state,
        onUpdateSettings = { updated ->
            if (enablesNewReminder(state.settings, updated) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    pendingNotifSettings = updated
                    showNotifRationaleDialog = true
                    return@SettingsScreen
                }
            }
            viewModel.updateSettings(updated)
        },
        onExportConfirmed = { exportLauncher.launch(DEFAULT_EXPORT_NAME) },
        onImportClick = { importLauncher.launch(IMPORT_MIME_TYPES) },
        onClearConfirmed = viewModel::clearAll,
        onMigrateConfirmed = { viewModel.migrateToWatch(MigrationConflictResolution.PROMPT) },
        onSwitchLocalConfirmed = viewModel::switchToAutonomousLocal,
        onRefreshWatchInfo = viewModel::refreshWatchInfo,
        onSelectWatchApk = { apkPickerLauncher.launch(APK_MIME_TYPES) },
        onConfirmSendWatchApk = viewModel::confirmSendWatchApk,
        onCancelPendingWatchApk = viewModel::cancelPendingWatchApk,
        onCancelWatchApkTransfer = viewModel::cancelWatchApkTransfer,
        onSelectThemeMode = viewModel::setThemeMode,
        onToggleOledBlack = viewModel::setOledBlackEnabled,
        onToggleGeekStats = viewModel::setGeekStatsEnabled,
    )

    if (pendingConflicts.isNotEmpty()) {
        MigrationConflictsDialog(
            conflicts = pendingConflicts,
            zoneId = viewModel.zoneId,
            onDismiss = viewModel::dismissMigrationConflicts,
            onKeepWatch = { viewModel.migrateToWatch(MigrationConflictResolution.KEEP_WATCH) },
            onUsePhone = { viewModel.migrateToWatch(MigrationConflictResolution.REPLACE_WITH_PHONE) },
            isBusy = state.isBusy,
        )
    }

    NotificationPermissionDialogs(
        showRationale = showNotifRationaleDialog,
        showDenied = showNotifDeniedDialog,
        onConfirmRationale = {
            showNotifRationaleDialog = false
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        onDismissRationale = {
            showNotifRationaleDialog = false
            pendingNotifSettings = null
        },
        onOpenSettings = {
            showNotifDeniedDialog = false
            openNotificationSettings(context)
        },
        onDismissDenied = { showNotifDeniedDialog = false },
    )
}

private fun enablesNewReminder(prev: SnapshotSettings, updated: SnapshotSettings): Boolean = (!prev.goalNotifEnabled && updated.goalNotifEnabled) ||
    (!prev.pauseNotifEnabled && updated.pauseNotifEnabled) ||
    (!prev.morningNotifEnabled && updated.morningNotifEnabled) ||
    (!prev.eveningNotifEnabled && updated.eveningNotifEnabled)

private fun openNotificationSettings(context: Context) {
    val opened = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }.isSuccess
    if (!opened) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ),
            )
        }
    }
}

@Composable
private fun NotificationPermissionDialogs(
    showRationale: Boolean,
    showDenied: Boolean,
    onConfirmRationale: () -> Unit,
    onDismissRationale: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissDenied: () -> Unit,
) {
    if (showRationale) {
        AlertDialog(
            onDismissRequest = onDismissRationale,
            title = { Text(stringResource(R.string.settings_notif_rationale_title)) },
            text = { Text(stringResource(R.string.settings_notif_rationale_body)) },
            confirmButton = {
                TextButton(onClick = onConfirmRationale) { Text(stringResource(R.string.settings_notif_rationale_allow)) }
            },
            dismissButton = {
                TextButton(onClick = onDismissRationale) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (showDenied) {
        AlertDialog(
            onDismissRequest = onDismissDenied,
            title = { Text(stringResource(R.string.settings_notif_denied_title)) },
            text = { Text(stringResource(R.string.settings_notif_denied_body)) },
            confirmButton = {
                TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.settings_open_app_settings)) }
            },
            dismissButton = {
                TextButton(onClick = onDismissDenied) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onUpdateSettings: (SnapshotSettings) -> Unit,
    onExportConfirmed: () -> Unit,
    onImportClick: () -> Unit,
    onClearConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    onMigrateConfirmed: () -> Unit = {},
    onSwitchLocalConfirmed: () -> Unit = {},
    onRefreshWatchInfo: () -> Unit = {},
    onSelectWatchApk: () -> Unit = {},
    onConfirmSendWatchApk: () -> Unit = {},
    onCancelPendingWatchApk: () -> Unit = {},
    onCancelWatchApkTransfer: () -> Unit = {},
    onSelectThemeMode: (MobileThemeMode) -> Unit = {},
    onToggleOledBlack: (Boolean) -> Unit = {},
    onToggleGeekStats: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val enabled = state.isConnected && !state.isBusy
    var activeDialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = MobileContentMaxWidth)
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "settings_header", contentType = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = null,
                        tint = LocalPreciousMobilePalette.current.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = stringResource(R.string.nav_settings),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = LocalPreciousMobilePalette.current.onSurface,
                    )
                }
            }
            item(key = "settings_goal", contentType = "goal") { GoalSectionCard(state.settings, enabled, onUpdateSettings) }
            item(key = "settings_display", contentType = "display") {
                DisplayPreferencesCard(
                    themeMode = state.themeMode,
                    oledBlackEnabled = state.oledBlackEnabled,
                    geekStatsEnabled = state.geekStatsEnabled,
                    onSelectThemeMode = onSelectThemeMode,
                    onToggleOledBlack = onToggleOledBlack,
                    onToggleGeekStats = onToggleGeekStats,
                )
            }
            item(key = "settings_reminders", contentType = "reminders") {
                RemindersSectionCard(
                    settings = state.settings,
                    enabled = enabled,
                    isCompanionMode = state.isCompanionMode,
                    is24Hour = is24Hour,
                    onUpdateSettings = onUpdateSettings,
                    onEditMorning = { activeDialog = SettingsDialog.MORNING_TIME },
                    onEditEvening = { activeDialog = SettingsDialog.EVENING_TIME },
                )
            }
            item(key = "settings_backup", contentType = "backup") {
                BackupSectionCard(
                    canExport = state.hasSnapshot && !state.isBusy,
                    canImport = enabled,
                    onExportClick = { activeDialog = SettingsDialog.EXPORT },
                    onImportClick = { activeDialog = SettingsDialog.IMPORT },
                )
            }
            if (state.isCompanionMode) {
                item(key = "settings_watch_update", contentType = "watch_update") {
                    WatchUpdateSectionCard(
                        updateState = state.watchUpdate,
                        nearbyWatchConnected = state.nearbyWatchConnected,
                        isBusy = state.isBusy,
                        onRefreshInfo = onRefreshWatchInfo,
                        onSelectApk = onSelectWatchApk,
                        onCancelTransfer = onCancelWatchApkTransfer,
                    )
                }
            }
            item(key = "settings_danger", contentType = "danger") {
                DangerSectionCard(enabled = enabled, onClearClick = { activeDialog = SettingsDialog.CLEAR })
            }
            item(key = "settings_about", contentType = "about") {
                AboutSectionCard(
                    connectionState = state.connectionState,
                    canMigrate = !state.isCompanionMode && state.nearbyWatchConnected && !state.isBusy,
                    canSwitchToLocal = state.isCompanionMode && !state.isBusy,
                    onMigrateClick = { activeDialog = SettingsDialog.MIGRATE },
                    onSwitchLocalClick = { activeDialog = SettingsDialog.SWITCH_LOCAL },
                )
            }
        }
    }

    val pendingApk = state.watchUpdate.pendingApk
    val currentWatchInfo = state.watchUpdate.watchInfo
    if (pendingApk != null && currentWatchInfo != null) {
        WatchUpdateConfirmDialog(
            currentInfo = currentWatchInfo,
            pendingApk = pendingApk,
            onConfirm = onConfirmSendWatchApk,
            onDismiss = onCancelPendingWatchApk,
        )
    }

    val currentDialog = activeDialog
    if (currentDialog == SettingsDialog.MORNING_TIME || currentDialog == SettingsDialog.EVENING_TIME) {
        val isMorning = currentDialog == SettingsDialog.MORNING_TIME
        SettingsTimePickerDialog(
            initialHour = if (isMorning) state.settings.morningHour else state.settings.eveningHour,
            initialMinute = if (isMorning) state.settings.morningMinute else state.settings.eveningMinute,
            is24Hour = is24Hour,
            onDismiss = { activeDialog = null },
            onConfirm = { hour, minute ->
                val updated = if (isMorning) {
                    state.settings.copy(morningHour = hour, morningMinute = minute)
                } else {
                    state.settings.copy(eveningHour = hour, eveningMinute = minute)
                }
                onUpdateSettings(updated)
                activeDialog = null
            },
        )
    } else if (currentDialog != null) {
        SettingsActionDialog(
            dialog = currentDialog,
            isCompanionMode = state.isCompanionMode,
            hasOpenSession = state.hasOpenSession,
            onDismiss = { activeDialog = null },
            onConfirm = {
                activeDialog = null
                if (currentDialog != SettingsDialog.EXPORT) {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                }
                when (currentDialog) {
                    SettingsDialog.EXPORT -> onExportConfirmed()
                    SettingsDialog.IMPORT -> onImportClick()
                    SettingsDialog.CLEAR -> onClearConfirmed()
                    SettingsDialog.MIGRATE -> onMigrateConfirmed()
                    SettingsDialog.SWITCH_LOCAL -> onSwitchLocalConfirmed()
                    SettingsDialog.MORNING_TIME, SettingsDialog.EVENING_TIME -> Unit
                }
            },
        )
    }
}

private enum class SettingsDialog { EXPORT, IMPORT, CLEAR, MIGRATE, SWITCH_LOCAL, MORNING_TIME, EVENING_TIME }

@Composable
private fun SettingsActionDialog(dialog: SettingsDialog, isCompanionMode: Boolean, hasOpenSession: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    when (dialog) {
        SettingsDialog.SWITCH_LOCAL -> {
            SwitchToLocalConfirmDialog(
                hasOpenSession = hasOpenSession,
                onDismiss = onDismiss,
                onConfirm = onConfirm,
            )
            return
        }
        SettingsDialog.MIGRATE -> {
            MigrateToWatchConfirmDialog(
                hasOpenSession = hasOpenSession,
                onDismiss = onDismiss,
                onConfirm = onConfirm,
            )
            return
        }
        else -> Unit
    }
    val (titleRes, bodyRes, isDestructive) = when (dialog) {
        SettingsDialog.EXPORT -> Triple(R.string.settings_export_warning_title, R.string.settings_export_warning_body, false)
        SettingsDialog.IMPORT -> Triple(R.string.settings_import_confirm_title, R.string.settings_import_confirm_body, true)
        SettingsDialog.CLEAR -> Triple(
            R.string.settings_clear_confirm_title,
            if (isCompanionMode) R.string.settings_clear_confirm_body else R.string.settings_clear_confirm_body_local,
            true,
        )
        SettingsDialog.MIGRATE, SettingsDialog.SWITCH_LOCAL, SettingsDialog.MORNING_TIME, SettingsDialog.EVENING_TIME -> return
    }
    SettingsConfirmDialog(
        titleRes = titleRes,
        bodyRes = bodyRes,
        isDestructive = isDestructive,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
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
                Icon(
                    painterResource(R.drawable.ic_clock),
                    contentDescription = null,
                    tint = LocalPreciousMobilePalette.current.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    stringResource(R.string.settings_goal_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = LocalPreciousMobilePalette.current.onSurface,
                )
            }
            Text(
                text = "${displayedHours}h",
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = LocalPreciousMobilePalette.current.primary,
                modifier = Modifier
                    .background(LocalPreciousMobilePalette.current.primaryContainer, RoundedCornerShape(999.dp))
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
                    containerColor = LocalPreciousMobilePalette.current.surfaceHighest,
                    contentColor = LocalPreciousMobilePalette.current.primary,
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
                        thumbColor = LocalPreciousMobilePalette.current.primary,
                        activeTrackColor = LocalPreciousMobilePalette.current.primary,
                        inactiveTrackColor = LocalPreciousMobilePalette.current.track,
                        activeTickColor = LocalPreciousMobilePalette.current.onPrimary,
                        inactiveTickColor = LocalPreciousMobilePalette.current.onSurfaceMuted,
                    ),
                )
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${DomainConstants.MIN_GOAL_HOURS}h",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                    )
                    Text(
                        "${DomainConstants.MAX_GOAL_HOURS}h",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                    )
                }
            }
            FilledTonalIconButton(
                onClick = { updateHours(displayedHours + 1) },
                enabled = enabled && displayedHours < DomainConstants.MAX_GOAL_HOURS,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = LocalPreciousMobilePalette.current.surfaceHighest,
                    contentColor = LocalPreciousMobilePalette.current.primary,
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
    isCompanionMode: Boolean,
    is24Hour: Boolean,
    onUpdateSettings: (SnapshotSettings) -> Unit,
    onEditMorning: () -> Unit,
    onEditEvening: () -> Unit,
) {
    val sectionTitleRes = if (isCompanionMode) {
        R.string.settings_reminders_section
    } else {
        R.string.settings_reminders_section_local
    }
    PreciousCard {
        Text(stringResource(sectionTitleRes), style = MaterialTheme.typography.titleMedium, color = LocalPreciousMobilePalette.current.onSurface)
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            ToggleRow(stringResource(R.string.settings_goal_notif), settings.goalNotifEnabled, enabled, null, null) {
                onUpdateSettings(settings.copy(goalNotifEnabled = it))
            }
            HorizontalDivider(color = LocalPreciousMobilePalette.current.hairline.copy(alpha = 0.35f))
            ToggleRow(stringResource(R.string.settings_pause_notif), settings.pauseNotifEnabled, enabled, null, null) {
                onUpdateSettings(settings.copy(pauseNotifEnabled = it))
            }
            HorizontalDivider(color = LocalPreciousMobilePalette.current.hairline.copy(alpha = 0.35f))
            ToggleRow(
                label = stringResource(R.string.settings_morning_notif),
                checked = settings.morningNotifEnabled,
                enabled = enabled,
                timeText = DurationFormat.formatLocalTime(settings.morningHour, settings.morningMinute, is24Hour),
                onTimeClick = onEditMorning,
            ) { onUpdateSettings(settings.copy(morningNotifEnabled = it)) }
            HorizontalDivider(color = LocalPreciousMobilePalette.current.hairline.copy(alpha = 0.35f))
            ToggleRow(
                label = stringResource(R.string.settings_evening_notif),
                checked = settings.eveningNotifEnabled,
                enabled = enabled,
                timeText = DurationFormat.formatLocalTime(settings.eveningHour, settings.eveningMinute, is24Hour),
                onTimeClick = onEditEvening,
            ) { onUpdateSettings(settings.copy(eveningNotifEnabled = it)) }
            val anyReminderEnabled = listOf(
                settings.goalNotifEnabled,
                settings.pauseNotifEnabled,
                settings.morningNotifEnabled,
                settings.eveningNotifEnabled,
            ).any { it }
            if (anyReminderEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ExactAlarmPromptRow()
            }
        }
    }
}

@Composable
private fun ExactAlarmPromptRow() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val context = LocalContext.current
    var canExact by remember(context) { mutableStateOf(canScheduleExactAlarms(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canExact = canScheduleExactAlarms(context)
    }
    if (canExact) return
    HorizontalDivider(color = LocalPreciousMobilePalette.current.hairline.copy(alpha = 0.35f))
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_exact_alarm_hint),
            style = MaterialTheme.typography.bodySmall,
            color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { openExactAlarmSettings(context) }) {
            Text(stringResource(R.string.settings_exact_alarm_action))
        }
    }
}

private fun canScheduleExactAlarms(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
    context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() != false

private fun openExactAlarmSettings(context: Context) {
    val packageUri = Uri.fromParts("package", context.packageName, null)
    val opened = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri))
        }.isSuccess
    } else {
        false
    }
    if (!opened) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, enabled: Boolean, timeText: String?, onTimeClick: (() -> Unit)?, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = LocalPreciousMobilePalette.current.onSurface, modifier = Modifier.weight(1f))
        if (timeText != null && onTimeClick != null) {
            val timeColor = if (checked && enabled) LocalPreciousMobilePalette.current.primary else LocalPreciousMobilePalette.current.onSurfaceMuted
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onTimeClick),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = LocalPreciousMobilePalette.current.surfaceHighest,
                    border = BorderStroke(1.dp, LocalPreciousMobilePalette.current.hairline),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = timeColor,
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = timeColor,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LocalPreciousMobilePalette.current.onPrimary,
                checkedTrackColor = LocalPreciousMobilePalette.current.primary,
                uncheckedThumbColor = LocalPreciousMobilePalette.current.onSurfaceMuted,
                uncheckedTrackColor = LocalPreciousMobilePalette.current.surfaceHighest,
                uncheckedBorderColor = LocalPreciousMobilePalette.current.hairline,
            ),
        )
    }
}

@Composable
private fun BackupSectionCard(canExport: Boolean, canImport: Boolean, onExportClick: () -> Unit, onImportClick: () -> Unit) {
    PreciousCard {
        Text(
            stringResource(R.string.settings_backup_section),
            style = MaterialTheme.typography.titleMedium,
            color = LocalPreciousMobilePalette.current.onSurface,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onExportClick, enabled = canExport, shape = RoundedCornerShape(999.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_export), contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_export_json))
            }
            OutlinedButton(
                onClick = onImportClick,
                enabled = canImport,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
                Icon(painterResource(R.drawable.ic_import), contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_import_json))
            }
        }
    }
}

@Composable
private fun DangerSectionCard(enabled: Boolean, onClearClick: () -> Unit) {
    PreciousCard(containerColor = LocalPreciousMobilePalette.current.surface) {
        Text(stringResource(R.string.settings_danger_section), style = MaterialTheme.typography.titleMedium, color = LocalPreciousMobilePalette.current.error)
        Button(
            onClick = onClearClick,
            enabled = enabled,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = LocalPreciousMobilePalette.current.errorContainer,
                contentColor = LocalPreciousMobilePalette.current.error,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Icon(painterResource(R.drawable.ic_delete), contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_clear_all))
        }
    }
}

@Composable
private fun AboutSectionCard(
    connectionState: WatchConnectionState,
    canMigrate: Boolean,
    canSwitchToLocal: Boolean,
    onMigrateClick: () -> Unit,
    onSwitchLocalClick: () -> Unit,
) {
    PreciousCard {
        Text(
            stringResource(R.string.settings_about_section),
            style = MaterialTheme.typography.titleMedium,
            color = LocalPreciousMobilePalette.current.onSurface,
        )
        val (dotColor, statusColor, status) = when (connectionState) {
            is WatchConnectionState.Connected -> Triple(
                LocalPreciousMobilePalette.current.success,
                LocalPreciousMobilePalette.current.success,
                stringResource(R.string.connection_connected, connectionState.displayName),
            )
            WatchConnectionState.Disconnected -> Triple(
                LocalPreciousMobilePalette.current.primary,
                LocalPreciousMobilePalette.current.onSurface,
                stringResource(R.string.connection_offline_title),
            )
            WatchConnectionState.WatchAppNotInstalled -> Triple(
                LocalPreciousMobilePalette.current.primary,
                LocalPreciousMobilePalette.current.onSurface,
                stringResource(R.string.connection_watch_missing_title),
            )
            WatchConnectionState.AutonomousLocal -> Triple(
                LocalPreciousMobilePalette.current.primary,
                LocalPreciousMobilePalette.current.onSurface,
                stringResource(R.string.connection_autonomous_title),
            )
            WatchConnectionState.PlayServicesUnavailable -> Triple(
                LocalPreciousMobilePalette.current.error,
                LocalPreciousMobilePalette.current.error,
                stringResource(R.string.connection_gms_missing_title),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.size(8.dp).background(dotColor, RoundedCornerShape(4.dp)))
            Text(status, style = MaterialTheme.typography.bodyMedium, color = statusColor)
        }
        if (canMigrate) {
            Button(onClick = onMigrateClick, shape = RoundedCornerShape(999.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.settings_migrate_to_watch))
            }
        }
        if (canSwitchToLocal) {
            OutlinedButton(onClick = onSwitchLocalClick, shape = RoundedCornerShape(999.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.settings_switch_to_local))
            }
            Text(
                text = stringResource(R.string.settings_switch_local_hint),
                style = MaterialTheme.typography.bodySmall,
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            )
        }
        Text(
            stringResource(R.string.settings_standalone_note),
            style = MaterialTheme.typography.bodySmall,
            color = LocalPreciousMobilePalette.current.onSurfaceMuted,
        )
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
                    Text(stringResource(R.string.action_confirm), color = LocalPreciousMobilePalette.current.error)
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

private fun settingsFeedbackMessageRes(feedback: SettingsFeedback, isCompanion: Boolean): Int = when (feedback) {
    SettingsFeedback.COMMAND_OK -> if (isCompanion) R.string.msg_command_ok else R.string.msg_command_ok_local
    SettingsFeedback.COMMAND_INVALID -> R.string.msg_command_invalid_range
    SettingsFeedback.COMMAND_FAILED -> R.string.msg_command_failed
    SettingsFeedback.EXPORT_SUCCESS -> R.string.msg_export_success
    SettingsFeedback.EXPORT_FAILED -> R.string.msg_export_failed
    SettingsFeedback.IMPORT_SENT -> if (isCompanion) R.string.msg_import_sent else R.string.msg_import_ok_local
    SettingsFeedback.IMPORT_INVALID -> R.string.msg_import_invalid
    SettingsFeedback.IMPORT_FAILED -> R.string.msg_import_failed
    SettingsFeedback.CLEARED -> R.string.msg_cleared
    SettingsFeedback.MIGRATION_OK -> R.string.msg_migration_ok
    SettingsFeedback.MIGRATION_ACTIVE_SESSION -> R.string.msg_migration_active_session
    SettingsFeedback.MIGRATION_WATCH_ACTIVE_SESSION -> R.string.msg_migration_watch_active_session
    SettingsFeedback.MIGRATION_FAILED -> R.string.msg_migration_failed
    SettingsFeedback.SWITCHED_TO_LOCAL -> R.string.msg_switched_to_local
    SettingsFeedback.UPDATE_SENT -> R.string.watch_update_transfer_done
    SettingsFeedback.UPDATE_FAILED -> R.string.watch_update_err_transfer
    SettingsFeedback.UPDATE_CANCELLED -> R.string.watch_update_transfer_cancelled
    SettingsFeedback.UPDATE_DISCONNECTED -> R.string.watch_update_err_disconnected
}

@Composable
private fun DisplayPreferencesCard(
    themeMode: MobileThemeMode,
    oledBlackEnabled: Boolean,
    geekStatsEnabled: Boolean,
    onSelectThemeMode: (MobileThemeMode) -> Unit,
    onToggleOledBlack: (Boolean) -> Unit,
    onToggleGeekStats: (Boolean) -> Unit,
) {
    val palette = LocalPreciousMobilePalette.current
    PreciousCard {
        Text(
            text = stringResource(R.string.settings_display_section),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = palette.onSurface,
        )
        Text(
            text = stringResource(R.string.settings_theme_label),
            style = MaterialTheme.typography.bodySmall,
            color = palette.onSurfaceMuted,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = palette.surfaceHigh,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    MobileThemeMode.SYSTEM to R.string.settings_theme_system,
                    MobileThemeMode.OBSIDIAN to R.string.settings_theme_dark,
                    MobileThemeMode.ALABASTER to R.string.settings_theme_light,
                ).forEach { (mode, labelRes) ->
                    val selected = themeMode == mode
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) palette.primaryContainer else palette.surfaceHigh,
                        onClick = { onSelectThemeMode(mode) },
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) palette.primary else palette.onSurfaceMuted,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        if (themeMode != MobileThemeMode.ALABASTER) {
            HorizontalDivider(color = palette.hairline.copy(alpha = 0.5f))
            DisplaySwitchRow(
                title = stringResource(R.string.settings_oled_black_title),
                subtitle = stringResource(R.string.settings_oled_black_subtitle),
                checked = oledBlackEnabled,
                onCheckedChange = onToggleOledBlack,
            )
        }
        HorizontalDivider(color = palette.hairline.copy(alpha = 0.5f))
        DisplaySwitchRow(
            title = stringResource(R.string.settings_geek_stats_title),
            subtitle = stringResource(R.string.settings_geek_stats_subtitle),
            checked = geekStatsEnabled,
            onCheckedChange = onToggleGeekStats,
        )
    }
}

@Composable
private fun DisplaySwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalPreciousMobilePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = palette.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.onSurfaceMuted,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onPrimary,
                checkedTrackColor = palette.primary,
            ),
        )
    }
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
            onUpdateSettings = {},
            onExportConfirmed = {},
            onImportClick = {},
            onClearConfirmed = {},
        )
    }
}
