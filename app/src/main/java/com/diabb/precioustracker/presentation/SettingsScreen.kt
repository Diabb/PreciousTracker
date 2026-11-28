package com.diabb.precioustracker.presentation

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Adjust
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Science
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimePickerType
import com.diabb.precioustracker.R
import com.diabb.precioustracker.presentation.theme.LocalSuccessColors
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.LocalTime
import java.util.Locale

private const val SETTINGS_ITEM_WIDTH_FRACTION = 0.95f
private const val SETTINGS_STATUS_WIDTH_FRACTION = 0.9f

/**
 * Écran de configuration de l'application.
 * Utilise des sections directes (ListHeader + contrôles plein écran) adaptées aux cadrans Wear OS.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateToMedical: () -> Unit,
) {
    val scrollState = rememberScalingLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var isExporting by remember { mutableStateOf(false) }
    var exportStatusText by remember { mutableStateOf<String?>(null) }
    var exportSucceeded by remember { mutableStateOf(false) }
    var showPermissionDialog by remember { mutableStateOf(false) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var pendingNotifToggle by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }

    val settings by viewModel.settingsState.collectAsState()
    val goalValueText = stringResource(R.string.settings_goal_hours_format, settings.goalHours)
    val a11yDecrease = "${stringResource(R.string.a11y_decrease_goal)}. $goalValueText"
    val a11yIncrease = "${stringResource(R.string.a11y_increase_goal)}. $goalValueText"
    val exportNoDataText = stringResource(R.string.settings_export_no_data)
    val exportSuccessText = stringResource(R.string.settings_export_success)

    if (showTimePicker) {
        TimePicker(
            initialTime = LocalTime.of(settings.startReminderHour, settings.startReminderMinute),
            onTimePicked = {
                viewModel.setStartReminderTime(it.hour, it.minute)
                showTimePicker = false
            },
            timePickerType = TimePickerType.HoursMinutes24H,
        )
        return
    }

    fun applyNotifToggle(type: String, enabled: Boolean) {
        when (type) {
            "goal" -> viewModel.setGoalNotifEnabled(enabled)
            "reminder" -> viewModel.setReminderNotifEnabled(enabled)
            "start" -> viewModel.setStartReminderEnabled(enabled)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        if (isGranted && pendingNotifToggle != null) {
            val (type, value) = pendingNotifToggle!!
            applyNotifToggle(type, value)
        }
        pendingNotifToggle = null
    }

    fun handleNotifToggle(type: String, enabled: Boolean) {
        if (enabled) {
            val hasPermission = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasPermission) {
                pendingNotifToggle = type to enabled
                showPermissionDialog = true
                return
            }
        }

        applyNotifToggle(type, enabled)
    }

    SettingsPermissionDialog(
        visible = showPermissionDialog,
        onConfirm = {
            showPermissionDialog = false
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        onDismiss = { showPermissionDialog = false },
    )

    SettingsDeleteAllDialog(
        visible = showDeleteAllDialog,
        onConfirm = {
            viewModel.clearAllData()
            exportStatusText = null
            showDeleteAllDialog = false
        },
        onDismiss = { showDeleteAllDialog = false },
    )

    ScreenScaffold(scrollState = scrollState) { padding ->
        ScalingLazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(top = 40.dp, bottom = 32.dp, start = 8.dp, end = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "header") {
                ListHeader {
                    Text(stringResource(R.string.settings_title), color = MaterialTheme.colorScheme.primary)
                }
            }

            item(key = "goal_header") {
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_goal_label),
                    icon = Icons.Default.Adjust,
                )
            }

            item(key = "goal_controls") {
                SettingsGoalControls(
                    goalHours = settings.goalHours,
                    isExporting = isExporting,
                    a11yDecrease = a11yDecrease,
                    a11yIncrease = a11yIncrease,
                    onDecrease = { if (settings.goalHours > 1) viewModel.setGoalHours(settings.goalHours - 1) },
                    onIncrease = { if (settings.goalHours < 24) viewModel.setGoalHours(settings.goalHours + 1) },
                )
            }

            settingsNotificationSection(
                settings = settings,
                isExporting = isExporting,
                onToggle = ::handleNotifToggle,
                onPickTime = { showTimePicker = true },
            )

            settingsDataSection(
                isExporting = isExporting,
                exportStatusText = exportStatusText,
                exportSucceeded = exportSucceeded,
                onNavigateToMedical = onNavigateToMedical,
                onExportCsv = {
                    scope.launch {
                        isExporting = true
                        try {
                            val file = viewModel.exportDataToFile(context)
                            if (file != null) {
                                Timber.i("Export CSV: %s", file.absolutePath)
                                exportSucceeded = true
                                exportStatusText = exportSuccessText
                            } else {
                                exportSucceeded = false
                                exportStatusText = exportNoDataText
                            }
                        } finally {
                            isExporting = false
                        }
                    }
                },
                onRequestDeleteAll = { showDeleteAllDialog = true },
            )

            item(key = "spacer_bottom") {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SettingsPermissionDialog(
    visible: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.perm_notif_title), textAlign = TextAlign.Center) },
        text = {
            Text(
                stringResource(R.string.perm_notif_desc),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.perm_notif_ok))
            }
        },
        dismissButton = {
            FilledTonalButton(onClick = onDismiss) {
                Text(stringResource(R.string.perm_notif_cancel))
            }
        },
    )
}

@Composable
private fun SettingsDeleteAllDialog(
    visible: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_delete_all_title), textAlign = TextAlign.Center) },
        text = {
            Text(
                stringResource(R.string.settings_delete_all_confirm),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(stringResource(R.string.history_confirm_yes))
            }
        },
        dismissButton = {
            FilledTonalButton(onClick = onDismiss) {
                Text(stringResource(R.string.history_confirm_no))
            }
        },
    )
}

private fun ScalingLazyListScope.settingsNotificationSection(
    settings: SettingsUiState,
    isExporting: Boolean,
    onToggle: (String, Boolean) -> Unit,
    onPickTime: () -> Unit,
) {
    item(key = "notif_header") {
        SettingsSectionHeader(
            title = stringResource(R.string.settings_notif_label),
            icon = Icons.Default.Notifications,
            modifier = Modifier.padding(top = 6.dp),
        )
    }

    item(key = "notif_goal") {
        SwitchButton(
            checked = settings.isGoalNotifEnabled,
            onCheckedChange = { onToggle("goal", it) },
            enabled = !isExporting,
            label = { Text(text = stringResource(R.string.settings_notif_goal_reached), style = MaterialTheme.typography.bodySmall) },
            modifier = Modifier.fillMaxWidth(SETTINGS_ITEM_WIDTH_FRACTION),
        )
    }

    item(key = "notif_pause") {
        SwitchButton(
            checked = settings.isReminderNotifEnabled,
            onCheckedChange = { onToggle("reminder", it) },
            enabled = !isExporting,
            label = { Text(text = stringResource(R.string.settings_notif_pause_reminder), style = MaterialTheme.typography.bodySmall) },
            modifier = Modifier.fillMaxWidth(SETTINGS_ITEM_WIDTH_FRACTION),
        )
    }

    item(key = "notif_start") {
        SwitchButton(
            checked = settings.isStartReminderEnabled,
            onCheckedChange = { onToggle("start", it) },
            enabled = !isExporting,
            label = { Text(text = stringResource(R.string.settings_notif_start_reminder), style = MaterialTheme.typography.bodySmall) },
            modifier = Modifier.fillMaxWidth(SETTINGS_ITEM_WIDTH_FRACTION),
        )
    }

    if (settings.isStartReminderEnabled) {
        item(key = "notif_start_time") {
            val timeText = String.format(
                Locale.getDefault(),
                "%02d:%02d",
                settings.startReminderHour,
                settings.startReminderMinute,
            )
            val reminderLabel = stringResource(R.string.settings_start_reminder_time)
            FilledTonalButton(
                onClick = onPickTime,
                enabled = !isExporting,
                modifier = Modifier.fillMaxWidth(SETTINGS_ITEM_WIDTH_FRACTION),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(imageVector = Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "$reminderLabel : $timeText", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun ScalingLazyListScope.settingsDataSection(
    isExporting: Boolean,
    exportStatusText: String?,
    exportSucceeded: Boolean,
    onNavigateToMedical: () -> Unit,
    onExportCsv: () -> Unit,
    onRequestDeleteAll: () -> Unit,
) {
    item(key = "data_header") {
        SettingsSectionHeader(
            title = stringResource(R.string.settings_data_label),
            icon = Icons.Default.Folder,
            modifier = Modifier.padding(top = 6.dp),
        )
    }

    item(key = "data_medical") {
        Button(
            onClick = onNavigateToMedical,
            icon = {
                Icon(
                    imageVector = Icons.Default.Science,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            },
            modifier = Modifier.fillMaxWidth(SETTINGS_ITEM_WIDTH_FRACTION),
            colors = ButtonDefaults.filledTonalButtonColors(),
        ) {
            Text(
                text = stringResource(R.string.tracker_nav_medical),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }

    item(key = "data_export") {
        SettingsExportButton(
            isExporting = isExporting,
            onExportCsv = onExportCsv,
        )
    }

    exportStatusText?.let { status ->
        item(key = "data_export_status") {
            Text(
                text = status,
                style = MaterialTheme.typography.labelSmall,
                color = if (exportSucceeded) {
                    LocalSuccessColors.current.success
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(SETTINGS_STATUS_WIDTH_FRACTION),
            )
        }
    }

    item(key = "danger_section") {
        Button(
            onClick = onRequestDeleteAll,
            enabled = !isExporting,
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            },
            modifier = Modifier.fillMaxWidth(SETTINGS_ITEM_WIDTH_FRACTION).padding(top = 6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
        ) {
            Text(
                text = stringResource(R.string.settings_delete_all),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier.padding(vertical = 2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun SettingsGoalControls(
    goalHours: Int,
    isExporting: Boolean,
    a11yDecrease: String,
    a11yIncrease: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(SETTINGS_ITEM_WIDTH_FRACTION),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsGoalAdjustButton(
            iconVector = Icons.Default.Remove,
            a11yLabel = a11yDecrease,
            enabled = !isExporting,
            onClick = onDecrease,
        )

        Text(
            text = stringResource(R.string.settings_goal_hours_format, goalHours),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 12.dp),
        )

        SettingsGoalAdjustButton(
            iconVector = Icons.Default.Add,
            a11yLabel = a11yIncrease,
            enabled = !isExporting,
            onClick = onIncrease,
        )
    }
}

@Composable
private fun SettingsGoalAdjustButton(
    iconVector: ImageVector,
    a11yLabel: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(44.dp).semantics { contentDescription = a11yLabel },
        colors = ButtonDefaults.filledTonalButtonColors(),
    ) {
        Icon(imageVector = iconVector, contentDescription = null, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SettingsExportButton(
    isExporting: Boolean,
    onExportCsv: () -> Unit,
) {
    Button(
        onClick = onExportCsv,
        enabled = !isExporting,
        icon = {
            if (isExporting) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
            } else {
                Icon(
                    imageVector = Icons.Default.FileDownload,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        modifier = Modifier.fillMaxWidth(0.95f),
        colors = ButtonDefaults.filledTonalButtonColors(),
    ) {
        Text(
            text = stringResource(R.string.settings_export_csv),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}
