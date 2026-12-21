package com.diabb.precioustracker.mobile.feature.history

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotSessionSummary
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun DayDetailRoute(
    epochDay: Long,
    onBack: () -> Unit,
    onAddSession: (Long) -> Unit,
    onRemoveWearTime: (Long) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val summary = state.dailySummaries.firstOrNull { it.date.toEpochDay() == epochDay }
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status)))
        }
    }

    DayDetailScreen(
        date = LocalDate.ofEpochDay(epochDay),
        summary = summary,
        isConnected = state.isConnected,
        isBusy = state.isBusy,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onAddSession = { onAddSession(epochDay) },
        onRemoveWearTime = { onRemoveWearTime(epochDay) },
        onDeleteSession = viewModel::deleteSession,
    )
}

@Composable
fun DayDetailScreen(
    date: LocalDate,
    summary: SnapshotDaySummary?,
    isConnected: Boolean,
    isBusy: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onAddSession: () -> Unit,
    onRemoveWearTime: () -> Unit,
    onDeleteSession: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val zone = ZoneId.systemDefault()
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
                    Text(
                        text = dateFormatter.format(date),
                        style = MaterialTheme.typography.titleMedium,
                        color = PreciousMobileColors.OnSurface,
                    )
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onAddSession,
                        enabled = isConnected && !isBusy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.action_add_session))
                    }
                    OutlinedButton(
                        onClick = onRemoveWearTime,
                        enabled = isConnected && !isBusy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.action_remove_time))
                    }
                }
            }
            val sessions = summary?.sessions.orEmpty()
            if (sessions.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PreciousMobileColors.OnSurfaceMuted,
                    )
                }
            } else {
                items(sessions, key = { it.sessionId }) { session ->
                    SessionDetailCard(
                        session = session,
                        is24Hour = is24Hour,
                        zone = zone,
                        canDelete = isConnected && !isBusy,
                        onDeleteClick = { pendingDeleteId = session.sessionId },
                    )
                }
            }
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }

    val deleteId = pendingDeleteId
    if (deleteId != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(stringResource(R.string.history_delete_session_title)) },
            text = { Text(stringResource(R.string.history_delete_session_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteId = null
                        onDeleteSession(deleteId)
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SessionDetailCard(session: SnapshotSessionSummary, is24Hour: Boolean, zone: ZoneId, canDelete: Boolean, onDeleteClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = PreciousMobileColors.Surface,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = DurationFormat.formatCompact(session.totalMillis),
                    style = MaterialTheme.typography.titleMedium,
                    color = PreciousMobileColors.OnSurface,
                )
                if (session.isManual) {
                    Text(
                        text = stringResource(R.string.history_manual_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = PreciousMobileColors.Primary,
                    )
                }
            }
            session.segments.forEach { seg ->
                val startText = DurationFormat.formatTimeOfDay(seg.startedAt, zone, is24Hour)
                val endText = seg.endedAt?.let { DurationFormat.formatTimeOfDay(it, zone, is24Hour) } ?: "..."
                Text(
                    text = "$startText - $endText",
                    style = MaterialTheme.typography.bodySmall,
                    color = PreciousMobileColors.OnSurfaceMuted,
                )
            }
            if (canDelete) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDeleteClick) {
                        Text(text = stringResource(R.string.action_delete), color = PreciousMobileColors.Error)
                    }
                }
            }
        }
    }
}
