package com.diabb.precioustracker.mobile.feature.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.data.MobileThemeMode
import com.diabb.precioustracker.mobile.core.data.PersistentNotifConfig
import com.diabb.precioustracker.mobile.core.datalayer.MigrationConflictResolution
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.MobileContentMaxWidth
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.common.MigrateToWatchConfirmDialog
import com.diabb.precioustracker.mobile.feature.common.MigrationConflictsDialog
import com.diabb.precioustracker.mobile.feature.common.SwitchToLocalConfirmDialog
import com.diabb.precioustracker.shared.protocol.SnapshotSettings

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
    var pendingPersistentNotifConfig by remember { mutableStateOf<PersistentNotifConfig?>(null) }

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
        val pendingConfig = pendingPersistentNotifConfig
        pendingNotifSettings = null
        pendingPersistentNotifConfig = null
        if (granted) {
            if (pending != null) viewModel.updateSettings(pending)
            if (pendingConfig != null) viewModel.updatePersistentNotifConfig(pendingConfig)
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
        onUpdatePersistentNotifConfig = { updated ->
            if (!state.persistentNotifConfig.enabled && updated.enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    pendingPersistentNotifConfig = updated
                    showNotifRationaleDialog = true
                    return@SettingsScreen
                }
            }
            viewModel.updatePersistentNotifConfig(updated)
        },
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
            pendingPersistentNotifConfig = null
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
    onUpdatePersistentNotifConfig: (PersistentNotifConfig) -> Unit = {},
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
            item(key = "settings_phone_notif", contentType = "phone_notif") {
                PhoneNotificationSectionCard(
                    config = state.persistentNotifConfig,
                    onUpdateConfig = onUpdatePersistentNotifConfig,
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
