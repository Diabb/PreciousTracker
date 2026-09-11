package com.example.precioustracker.presentation

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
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
import com.example.precioustracker.R
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.export.CsvShareIntentFactory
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
    val exportNoAppText = stringResource(R.string.settings_export_no_app)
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
                SettingsGoalSection(
                    goalHours = settings.goalHours,
                    isExporting = isExporting,
                    a11yDecrease = a11yDecrease,
                    a11yIncrease = a11yIncrease,
                    onDecrease = { if (settings.goalHours > 1) viewModel.setGoalHours(settings.goalHours - 1) },
                    onIncrease = { if (settings.goalHours < 24) viewModel.setGoalHours(settings.goalHours + 1) },
                )
            }

            item(key = "notif_section") {
                SettingsNotificationSection(
                    settings = settings,
                    isExporting = isExporting,
                    onNotifToggle = ::handleNotifToggle,
                    onStartReminderToggle = { viewModel.setStartReminderEnabled(it) },
                    onShowTimePicker = { showTimePicker = true },
                    onContraceptionToggle = { viewModel.setGoalTrackingActive(it) },
                )
            }

            item(key = "theme_section") {
                val themeMode by viewModel.themeState.collectAsState()
                val isDark = themeMode == GoalPreferences.THEME_DARK
                SwitchButton(
                    checked = isDark,
                    onCheckedChange = { viewModel.toggleTheme() },
                    label = { Text(if (isDark) stringResource(R.string.settings_theme_dark) else stringResource(R.string.settings_theme_light)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item(key = "data_section") {
                SettingsDataSection(
                    isExporting = isExporting,
                    onNavigateToMedical = onNavigateToMedical,
                    onExportCsv = {
                        scope.launch {
                            isExporting = true
                            try {
                                val file = viewModel.exportDataToFile(context)
                                if (file != null) {
                                    try {
                                        val intent = CsvShareIntentFactory.createShareIntent(context, file)
                                        context.startActivity(intent)
                                    } catch (_: ActivityNotFoundException) {
                                        Toast.makeText(context, exportNoAppText, Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    Toast.makeText(context, exportNoDataText, Toast.LENGTH_SHORT).show()
                                }
                            } finally {
                                isExporting = false
                            }
                        }
                    },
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
private fun SettingsGoalSection(
    goalHours: Int,
    isExporting: Boolean,
    a11yDecrease: String,
    a11yIncrease: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.settings_goal_label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(0.9f),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onDecrease,
                enabled = !isExporting,
                modifier = Modifier.size(48.dp).semantics { contentDescription = a11yDecrease },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(imageVector = Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(24.dp))
            }

            Text(
                text = stringResource(R.string.settings_goal_hours_format, goalHours),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 12.dp),
            )

            Button(
                onClick = onIncrease,
                enabled = !isExporting,
                modifier = Modifier.size(48.dp).semantics { contentDescription = a11yIncrease },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun SettingsNotificationSection(
    settings: SettingsUiState,
    isExporting: Boolean,
    onNotifToggle: (String, Boolean) -> Unit,
    onStartReminderToggle: (Boolean) -> Unit,
    onShowTimePicker: () -> Unit,
    onContraceptionToggle: (Boolean) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.settings_notif_label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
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
        SwitchButton(
            checked = settings.isGoalTrackingActive,
            onCheckedChange = onContraceptionToggle,
            enabled = !isExporting,
            label = { Text(text = stringResource(R.string.settings_contraception_active), style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SettingsDataSection(
    isExporting: Boolean,
    onNavigateToMedical: () -> Unit,
    onExportCsv: () -> Unit,
    onClearAllData: () -> Unit,
) {
    var showConfirmDeleteAll by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.settings_data_label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
        )
        Button(
            onClick = onNavigateToMedical,
            icon = { Icon(imageVector = Icons.Default.Science, contentDescription = null, modifier = Modifier.size(24.dp)) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Text(text = stringResource(R.string.tracker_nav_medical), style = MaterialTheme.typography.labelMedium)
        }

        Button(
            onClick = onExportCsv,
            enabled = !isExporting,
            icon = {
                if (isExporting) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                } else {
                    Icon(imageVector = Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(24.dp))
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Text(text = stringResource(R.string.settings_export_csv), style = MaterialTheme.typography.labelMedium)
        }

        if (!showConfirmDeleteAll) {
            Button(
                onClick = { showConfirmDeleteAll = true },
                enabled = !isExporting,
                icon = { Icon(imageVector = Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(24.dp)) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            ) {
                Text(text = stringResource(R.string.settings_delete_all), style = MaterialTheme.typography.labelMedium)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
                Button(
                    onClick = { showConfirmDeleteAll = false },
                    enabled = !isExporting,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.history_confirm_no),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
