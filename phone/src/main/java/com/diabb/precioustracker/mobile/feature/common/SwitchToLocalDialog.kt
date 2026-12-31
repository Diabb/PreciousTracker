package com.diabb.precioustracker.mobile.feature.common

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.defaultCardBorder
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.protocol.SessionConflict
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SwitchToLocalConfirmDialog(hasOpenSession: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val palette = LocalPreciousMobilePalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_switch_local_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.settings_switch_local_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onSurface,
                )
                Text(
                    text = stringResource(R.string.settings_switch_local_how_it_works),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onSurfaceMuted,
                )
                if (hasOpenSession) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = palette.errorContainer,
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_switch_local_open_session_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.error,
                            )
                            Text(
                                text = stringResource(R.string.settings_switch_local_open_session_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onSurface,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.action_confirm_switch_local))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun MigrateToWatchConfirmDialog(hasOpenSession: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val palette = LocalPreciousMobilePalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_migrate_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.settings_migrate_confirm_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onSurface,
                )
                Text(
                    text = stringResource(R.string.settings_migrate_how_it_works),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onSurfaceMuted,
                )
                if (hasOpenSession) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = palette.errorContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.msg_migration_active_session),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.error,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !hasOpenSession) {
                Text(stringResource(R.string.settings_migrate_to_watch))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun MigrationConflictsDialog(
    conflicts: List<SessionConflict>,
    zoneId: ZoneId,
    onDismiss: () -> Unit,
    onKeepWatch: () -> Unit,
    onUsePhone: () -> Unit,
    isBusy: Boolean = false,
) {
    val palette = LocalPreciousMobilePalette.current
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val locale = LocalConfiguration.current.locales[0]
    val dateFormatter = DateTimeFormatter.ofPattern("d MMM", locale).withZone(zoneId)
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text(stringResource(R.string.migration_conflicts_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.migration_conflicts_body, conflicts.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onSurfaceMuted,
                )
                conflicts.forEach { conflict ->
                    ConflictComparisonCard(
                        conflict = conflict,
                        dateFormatter = dateFormatter,
                        zoneId = zoneId,
                        is24Hour = is24Hour,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(onClick = onKeepWatch, enabled = !isBusy, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.action_keep_watch))
                    }
                    TextButton(onClick = onUsePhone, enabled = !isBusy, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.action_keep_phone))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun ConflictComparisonCard(conflict: SessionConflict, dateFormatter: DateTimeFormatter, zoneId: ZoneId, is24Hour: Boolean) {
    val palette = LocalPreciousMobilePalette.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = palette.surfaceHigh,
        border = defaultCardBorder(palette),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ConflictRangeRow(
                label = stringResource(R.string.conflict_label_watch),
                startMs = conflict.watchStartEpochMs,
                endMs = conflict.watchEndEpochMs,
                dateFormatter = dateFormatter,
                zoneId = zoneId,
                is24Hour = is24Hour,
                labelColor = palette.onSurfaceMuted,
            )
            ConflictRangeRow(
                label = stringResource(R.string.conflict_label_phone),
                startMs = conflict.phoneStartEpochMs,
                endMs = conflict.phoneEndEpochMs,
                dateFormatter = dateFormatter,
                zoneId = zoneId,
                is24Hour = is24Hour,
                labelColor = palette.primary,
            )
        }
    }
}

@Composable
private fun ConflictRangeRow(
    label: String,
    startMs: Long,
    endMs: Long,
    dateFormatter: DateTimeFormatter,
    zoneId: ZoneId,
    is24Hour: Boolean,
    labelColor: Color,
) {
    val palette = LocalPreciousMobilePalette.current
    val startInstant = Instant.ofEpochMilli(startMs)
    val endInstant = Instant.ofEpochMilli(endMs)
    val dateLabel = dateFormatter.format(startInstant)
    val startTime = DurationFormat.formatTimeOfDay(startInstant, zoneId, is24Hour)
    val endTime = DurationFormat.formatTimeOfDay(endInstant, zoneId, is24Hour)
    val duration = DurationFormat.formatCompact((endMs - startMs).coerceAtLeast(0L))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = labelColor,
        )
        Text(
            text = "$dateLabel · $startTime–$endTime ($duration)",
            style = MaterialTheme.typography.bodySmall,
            color = palette.onSurface,
        )
    }
}
