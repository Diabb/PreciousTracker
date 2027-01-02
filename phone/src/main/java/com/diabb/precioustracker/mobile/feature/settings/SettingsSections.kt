package com.diabb.precioustracker.mobile.feature.settings

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.data.MobileThemeMode
import com.diabb.precioustracker.mobile.core.data.PersistentNotifConfig
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalSectionCard(settings: SnapshotSettings, enabled: Boolean, onUpdateSettings: (SnapshotSettings) -> Unit) {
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
internal fun RemindersSectionCard(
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
internal fun PhoneNotificationSectionCard(config: PersistentNotifConfig, onUpdateConfig: (PersistentNotifConfig) -> Unit) {
    val palette = LocalPreciousMobilePalette.current
    val dividerColor = palette.hairline.copy(alpha = 0.35f)
    PreciousCard {
        Text(
            text = stringResource(R.string.settings_phone_notif_section),
            style = MaterialTheme.typography.titleMedium,
            color = palette.onSurface,
        )
        DisplaySwitchRow(
            title = stringResource(R.string.settings_persistent_notif),
            subtitle = stringResource(R.string.settings_persistent_notif_subtitle),
            checked = config.enabled,
            onCheckedChange = { onUpdateConfig(config.copy(enabled = it)) },
        )
        if (config.enabled) {
            HorizontalDivider(color = dividerColor)
            NotifGroupLabel(stringResource(R.string.settings_notif_content_label))
            ToggleRow(stringResource(R.string.settings_notif_goal_info), config.showGoalInfo, true, null, null) {
                onUpdateConfig(config.copy(showGoalInfo = it))
            }
            HorizontalDivider(color = dividerColor)
            ToggleRow(stringResource(R.string.settings_notif_progress_percent), config.showProgressPercent, true, null, null) {
                onUpdateConfig(config.copy(showProgressPercent = it))
            }
            HorizontalDivider(color = dividerColor)
            ToggleRow(stringResource(R.string.settings_notif_estimated_end), config.showEstimatedEnd, true, null, null) {
                onUpdateConfig(config.copy(showEstimatedEnd = it))
            }
            HorizontalDivider(color = dividerColor)
            NotifGroupLabel(stringResource(R.string.settings_notif_actions_label))
            ToggleRow(stringResource(R.string.settings_notif_action_pause_resume), config.showPauseResumeAction, true, null, null) {
                onUpdateConfig(config.copy(showPauseResumeAction = it))
            }
            HorizontalDivider(color = dividerColor)
            ToggleRow(stringResource(R.string.settings_notif_action_finish), config.showFinishAction, true, null, null) {
                onUpdateConfig(config.copy(showFinishAction = it))
            }
            HorizontalDivider(color = dividerColor)
            ToggleRow(stringResource(R.string.settings_notif_action_start_idle), config.showStartActionWhenIdle, true, null, null) {
                onUpdateConfig(config.copy(showStartActionWhenIdle = it))
            }
            HorizontalDivider(color = dividerColor)
            NotifGroupLabel(stringResource(R.string.settings_notif_behavior_label))
            ToggleRow(stringResource(R.string.settings_notif_show_when_idle), config.showWhenIdle, true, null, null) {
                onUpdateConfig(config.copy(showWhenIdle = it))
            }
            HorizontalDivider(color = dividerColor)
            DisplaySwitchRow(
                title = stringResource(R.string.settings_notif_show_lockscreen),
                subtitle = stringResource(R.string.settings_notif_show_lockscreen_subtitle),
                checked = config.showOnLockscreen,
                onCheckedChange = { onUpdateConfig(config.copy(showOnLockscreen = it)) },
            )
        }
    }
}

@Composable
private fun NotifGroupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = LocalPreciousMobilePalette.current.onSurfaceMuted,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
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
internal fun BackupSectionCard(canExport: Boolean, canImport: Boolean, onExportClick: () -> Unit, onImportClick: () -> Unit) {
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
internal fun DangerSectionCard(enabled: Boolean, onClearClick: () -> Unit) {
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
internal fun AboutSectionCard(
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
internal fun SettingsConfirmDialog(titleRes: Int, bodyRes: Int, onDismiss: () -> Unit, onConfirm: () -> Unit, isDestructive: Boolean = false) {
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
internal fun SettingsTimePickerDialog(initialHour: Int, initialMinute: Int, is24Hour: Boolean, onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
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

@Composable
internal fun DisplayPreferencesCard(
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
