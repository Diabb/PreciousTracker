package com.diabb.precioustracker.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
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
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.util.Locale

/**
 * Écran de configuration de l'application.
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
    var showPermissionDialog by remember { mutableStateOf(false) }
    var pendingNotifToggle by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }

    val settings by viewModel.settingsState.collectAsState()
    val goalValueText = stringResource(R.string.settings_goal_hours_format, settings.goalHours)
    val a11yDecrease = "${stringResource(R.string.a11y_decrease_goal)}. $goalValueText"
    val a11yIncrease = "${stringResource(R.string.a11y_increase_goal)}. $goalValueText"
    val exportNoDataText = stringResource(R.string.settings_export_no_data)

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

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        if (isGranted && pendingNotifToggle != null) {
            val (type, value) = pendingNotifToggle!!
            if (type == "goal") viewModel.setGoalNotifEnabled(value)
            else viewModel.setReminderNotifEnabled(value)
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

        if (type == "goal") viewModel.setGoalNotifEnabled(enabled)
        else viewModel.setReminderNotifEnabled(enabled)
    }

    AlertDialog(
        visible = showPermissionDialog,
        onDismissRequest = { showPermissionDialog = false },
        title = { Text(stringResource(R.string.perm_notif_title), textAlign = TextAlign.Center) },
        text = { Text(stringResource(R.string.perm_notif_desc), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall) },
        confirmButton = {
            Button(onClick = {
                showPermissionDialog = false
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }) { Text(stringResource(R.string.perm_notif_ok)) }
        },
        dismissButton = {
            FilledTonalButton(onClick = { showPermissionDialog = false }) {
                Text(stringResource(R.string.perm_notif_cancel))
            }
        },
    )

    ScreenScaffold(scrollState = scrollState) { padding ->
        ScalingLazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(top = 40.dp, bottom = 32.dp, start = 8.dp, end = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "header") {
                ListHeader {
                    Text(stringResource(R.string.settings_title), color = MaterialTheme.colorScheme.primary)
                }
            }

            item(key = "goal_section") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(0.95f),
                ) {
                    SettingsGoalSection(
                        goalHours = settings.goalHours,
                        isExporting = isExporting,
                        a11yDecrease = a11yDecrease,
                        a11yIncrease = a11yIncrease,
                        onDecrease = { if (settings.goalHours > 1) viewModel.setGoalHours(settings.goalHours - 1) },
                        onIncrease = { if (settings.goalHours < 24) viewModel.setGoalHours(settings.goalHours + 1) },
                    )
                }
            }

            item(key = "notif_section") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(0.95f),
                ) {
                    SettingsNotificationSection(
                        settings = settings,
                        isExporting = isExporting,
                        onNotifToggle = ::handleNotifToggle,
                        onStartReminderToggle = { viewModel.setStartReminderEnabled(it) },
                        onShowTimePicker = { showTimePicker = true },
                    )
                }
            }

            item(key = "data_section") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(0.95f),
                ) {
                    SettingsDataSection(
                        isExporting = isExporting,
                        onNavigateToMedical = onNavigateToMedical,
                        onExportCsv = {
                            scope.launch {
                                isExporting = true
                                try {
                                    val file = viewModel.exportDataToFile(context)
                                    if (file != null) {
                                        Log.i("PreciousTracker", "Export CSV: ${file.absolutePath}")
                                        Toast.makeText(context, file.name, Toast.LENGTH_LONG).show()
                                    } else {
                                        Toast.makeText(context, exportNoDataText, Toast.LENGTH_SHORT).show()
                                    }
                                } finally {
                                    isExporting = false
                                }
                            }
                        },
                    )
                }
            }

            item(key = "danger_section") {
                SettingsDeleteAllButton(
                    isExporting = isExporting,
                    onClearAllData = { viewModel.clearAllData() },
                )
            }

            item(key = "spacer_bottom") {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    icon: ImageVector,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.padding(bottom = 4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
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
private fun SettingsGoalSection(
    goalHours: Int,
    isExporting: Boolean,
    a11yDecrease: String,
    a11yIncrease: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(8.dp),
    ) {
        SettingsSectionHeader(
            title = stringResource(R.string.settings_goal_label),
            icon = Icons.Default.Adjust,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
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
private fun SettingsNotificationSection(
    settings: SettingsUiState,
    isExporting: Boolean,
    onNotifToggle: (String, Boolean) -> Unit,
    onStartReminderToggle: (Boolean) -> Unit,
    onShowTimePicker: () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(8.dp),
    ) {
        SettingsSectionHeader(
            title = stringResource(R.string.settings_notif_label),
            icon = Icons.Default.Notifications,
        )
        SwitchButton(
            checked = settings.isGoalNotifEnabled,
            onCheckedChange = { onNotifToggle("goal", it) },
            enabled = !isExporting,
            label = { Text(text = stringResource(R.string.settings_notif_goal_reached), style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.fillMaxWidth(),
        )
        SwitchButton(
            checked = settings.isReminderNotifEnabled,
            onCheckedChange = { onNotifToggle("reminder", it) },
            enabled = !isExporting,
            label = { Text(text = stringResource(R.string.settings_notif_pause_reminder), style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.fillMaxWidth(),
        )
        SwitchButton(
            checked = settings.isStartReminderEnabled,
            onCheckedChange = onStartReminderToggle,
            enabled = !isExporting,
            label = { Text(text = stringResource(R.string.settings_notif_start_reminder), style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.fillMaxWidth(),
        )
        if (settings.isStartReminderEnabled) {
            val timeText = String.format(Locale.getDefault(), "%02d:%02d", settings.startReminderHour, settings.startReminderMinute)
            val reminderLabel = stringResource(R.string.settings_start_reminder_time)
            FilledTonalButton(
                onClick = onShowTimePicker,
                enabled = !isExporting,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(imageVector = Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "$reminderLabel : $timeText", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun SettingsDataSection(
    isExporting: Boolean,
    onNavigateToMedical: () -> Unit,
    onExportCsv: () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(8.dp),
    ) {
        SettingsSectionHeader(
            title = stringResource(R.string.settings_data_label),
            icon = Icons.Default.Folder,
        )
        Button(
            onClick = onNavigateToMedical,
            icon = {
                Icon(
                    imageVector = Icons.Default.Science,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.filledTonalButtonColors(),
        ) {
            Text(
                text = stringResource(R.string.tracker_nav_medical),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        SettingsExportButton(
            isExporting = isExporting,
            onExportCsv = onExportCsv,
        )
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
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.filledTonalButtonColors(),
    ) {
        Text(
            text = stringResource(R.string.settings_export_csv),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SettingsDeleteAllButton(
    isExporting: Boolean,
    onClearAllData: () -> Unit,
) {
    var showConfirmDeleteAll by remember { mutableStateOf(false) }

    if (!showConfirmDeleteAll) {
        Button(
            onClick = { showConfirmDeleteAll = true },
            enabled = !isExporting,
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            },
            modifier = Modifier.fillMaxWidth(0.95f),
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
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(0.95f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Button(
                onClick = {
                    onClearAllData()
                    showConfirmDeleteAll = false
                },
                enabled = !isExporting,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(
                    text = stringResource(R.string.history_confirm_yes),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Button(
                onClick = { showConfirmDeleteAll = false },
                enabled = !isExporting,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.filledTonalButtonColors(),
            ) {
                Text(
                    text = stringResource(R.string.history_confirm_no),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
