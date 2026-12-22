package com.diabb.precioustracker.mobile.feature.history

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotSessionSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val SECONDS_PER_DAY = 86_400f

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
    val sessions = summary?.sessions.orEmpty()

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
                    Text(text = dateFormatter.format(date), style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.OnSurface)
                }
            }
            item {
                DayTimelineCard(date = date, sessions = sessions, zone = zone)
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onAddSession, enabled = isConnected && !isBusy, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.action_add_session))
                    }
                    OutlinedButton(
                        onClick = onRemoveWearTime,
                        enabled = isConnected && !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.action_remove_time))
                    }
                }
            }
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
                    SessionDetailCard(session, is24Hour, zone, isConnected && !isBusy) { pendingDeleteId = session.sessionId }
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
                ) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun DayTimelineCard(date: LocalDate, sessions: List<SnapshotSessionSummary>, zone: ZoneId) {
    val dayStartSec = date.atStartOfDay(zone).toEpochSecond()
    val nowSec = Instant.now().epochSecond
    PreciousCard {
        Text(stringResource(R.string.history_timeline_title), style = MaterialTheme.typography.labelMedium, color = PreciousMobileColors.OnSurfaceMuted)
        Canvas(modifier = Modifier.fillMaxWidth().height(18.dp)) {
            drawRoundRect(
                color = PreciousMobileColors.Track,
                topLeft = Offset.Zero,
                size = Size(size.width, size.height),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
            )
            sessions.forEach { session ->
                session.segments.forEach { seg ->
                    val startFrac = ((seg.startedAt.epochSecond - dayStartSec) / SECONDS_PER_DAY).coerceIn(0f, 1f)
                    val endSec = seg.endedAt?.epochSecond ?: nowSec
                    val endFrac = ((endSec - dayStartSec) / SECONDS_PER_DAY).coerceIn(startFrac, 1f)
                    val barW = ((endFrac - startFrac) * size.width).coerceAtLeast(4f)
                    drawRoundRect(
                        color = PreciousMobileColors.Primary,
                        topLeft = Offset(startFrac * size.width, 0f),
                        size = Size(barW, size.height),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("00h", "06h", "12h", "18h", "24h").forEach { tick ->
                Text(text = tick, style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
            }
        }
    }
}

@Composable
private fun SessionDetailCard(session: SnapshotSessionSummary, is24Hour: Boolean, zone: ZoneId, canDelete: Boolean, onDeleteClick: () -> Unit) {
    PreciousCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.ic_clock), contentDescription = null, tint = PreciousMobileColors.Primary, modifier = Modifier.size(16.dp))
                Text(
                    text = DurationFormat.formatCompact(session.totalMillis),
                    style = MaterialTheme.typography.titleMedium,
                    color = PreciousMobileColors.OnSurface,
                )
            }
            if (session.isManual) {
                Text(
                    text = stringResource(R.string.history_manual_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = PreciousMobileColors.Primary,
                    modifier = Modifier
                        .background(PreciousMobileColors.AmberContainer, RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            session.segments.forEach { seg ->
                val startText = DurationFormat.formatTimeOfDay(seg.startedAt, zone, is24Hour)
                val endText = seg.endedAt?.let { DurationFormat.formatTimeOfDay(it, zone, is24Hour) } ?: "..."
                Text(text = "$startText - $endText", style = MaterialTheme.typography.bodySmall, color = PreciousMobileColors.OnSurfaceMuted)
            }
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
