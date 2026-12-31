package com.diabb.precioustracker.mobile.feature.history

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.MobileContentMaxWidth
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.common.commandMessageRes
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotSegmentSummary
import com.diabb.precioustracker.shared.domain.SnapshotSessionSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun DayDetailRoute(
    epochDay: Long,
    onBack: () -> Unit,
    onAddSession: (Long) -> Unit,
    onRemoveWearTime: (Long) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val summary = state.dailySummaries.firstOrNull { it.date.toEpochDay() == epochDay }
    val resources = LocalResources.current
    val latestIsCompanion by rememberUpdatedState(state.isCompanionMode)

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.refresh()
    }

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status, latestIsCompanion)))
        }
    }

    val date = LocalDate.ofEpochDay(epochDay)
    val zone = state.zoneId
    val nowEpochMs = if (state.nowEpochMs > 0L) state.nowEpochMs else viewModel.currentNow().toEpochMilli()
    val overlappingSegments = remember(state.dailySummaries, epochDay, zone, nowEpochMs) {
        segmentsOverlappingDay(state.dailySummaries, date, zone, Instant.ofEpochMilli(nowEpochMs))
    }

    DayDetailScreen(
        date = date,
        summary = summary,
        goalHours = state.goalHours,
        isConnected = state.isConnected,
        isCompanionMode = state.isCompanionMode,
        isBusy = state.isBusy,
        onBack = onBack,
        onAddSession = { onAddSession(epochDay) },
        onRemoveWearTime = { onRemoveWearTime(epochDay) },
        onDeleteSession = viewModel::deleteSession,
        timelineSegments = overlappingSegments,
        nowEpochMs = nowEpochMs,
        zoneId = zone,
    )
}

@Composable
fun DayDetailScreen(
    date: LocalDate,
    summary: SnapshotDaySummary?,
    isConnected: Boolean,
    isBusy: Boolean,
    onBack: () -> Unit,
    onAddSession: () -> Unit,
    onRemoveWearTime: () -> Unit,
    onDeleteSession: (Long) -> Unit,
    modifier: Modifier = Modifier,
    goalHours: Int = 15,
    isCompanionMode: Boolean = true,
    timelineSegments: List<SnapshotSegmentSummary> = summary?.sessions?.flatMap { it.segments }.orEmpty(),
    nowEpochMs: Long = Instant.now().toEpochMilli(),
    zoneId: ZoneId = ZoneId.systemDefault(),
) {
    val locale = LocalConfiguration.current.locales[0]
    val datePattern = stringResource(R.string.history_date_pattern)
    val dateFormatter = remember(datePattern, locale) { DateTimeFormatter.ofPattern(datePattern, locale) }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val is24Hour = DateFormat.is24HourFormat(context)
    var pendingDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    val sessions = summary?.sessions.orEmpty()

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = MobileContentMaxWidth)
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "day_header", contentType = "header") {
                Box(modifier = Modifier.fillMaxWidth()) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).align(Alignment.CenterStart),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back),
                            tint = LocalPreciousMobilePalette.current.onSurface,
                        )
                    }
                    Text(
                        text = dateFormatter.format(date),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = LocalPreciousMobilePalette.current.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
            item(key = "day_timeline", contentType = "timeline") {
                DayTimelineCard(
                    date = date,
                    totalMillis = summary?.totalMillis ?: 0L,
                    goalHours = goalHours,
                    goalReached = summary?.goalReached ?: false,
                    segments = timelineSegments,
                    zone = zoneId,
                    nowEpochMs = nowEpochMs,
                    is24Hour = is24Hour,
                )
            }
            item(key = "day_actions", contentType = "actions") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onAddSession,
                        enabled = isConnected && !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.history_mode_add),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onRemoveWearTime,
                        enabled = isConnected && !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_remove_time),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (sessions.isEmpty()) {
                item(key = "day_empty", contentType = "empty") {
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    )
                }
            } else {
                items(sessions, key = { it.sessionId }, contentType = { "session_card" }) { session ->
                    SessionDetailCard(session, is24Hour, zoneId, isConnected && !isBusy) { pendingDeleteId = session.sessionId }
                }
            }
        }
    }

    val deleteId = pendingDeleteId
    if (deleteId != null) {
        val deleteBodyRes = if (isCompanionMode) R.string.history_delete_session_body else R.string.history_delete_session_body_local
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(stringResource(R.string.history_delete_session_title)) },
            text = { Text(stringResource(deleteBodyRes)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteId = null
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onDeleteSession(deleteId)
                    },
                ) { Text(stringResource(R.string.action_confirm), color = LocalPreciousMobilePalette.current.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun DayTimelineCard(
    date: LocalDate,
    totalMillis: Long,
    goalHours: Int,
    goalReached: Boolean,
    segments: List<SnapshotSegmentSummary>,
    zone: ZoneId,
    nowEpochMs: Long,
    is24Hour: Boolean,
) {
    val dayStartSec = date.atStartOfDay(zone).toEpochSecond()
    val nowSec = Instant.ofEpochMilli(nowEpochMs).epochSecond
    val goalMillis = goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
    val percent = ((totalMillis.toFloat() / goalMillis).coerceIn(0f, 1f) * 100).toInt()
    val accent = if (goalReached) LocalPreciousMobilePalette.current.success else LocalPreciousMobilePalette.current.primary
    PreciousCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.history_timeline_title),
                style = MaterialTheme.typography.labelMedium,
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                    modifier = Modifier
                        .background(LocalPreciousMobilePalette.current.surfaceHighest, RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Text(
                    text = DurationFormat.formatCompact(totalMillis),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = accent,
                )
            }
        }
        val timelinePalette = LocalPreciousMobilePalette.current
        val timelineTrack = timelinePalette.track
        val timelinePrimary = timelinePalette.primary
        Canvas(modifier = Modifier.fillMaxWidth().height(18.dp)) {
            drawRoundRect(
                color = timelineTrack,
                topLeft = Offset.Zero,
                size = Size(size.width, size.height),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
            )
            segments.forEach { seg ->
                val segEndSec = seg.endedAt?.epochSecond ?: nowSec
                val startFrac = ((seg.startedAt.epochSecond - dayStartSec) / SECONDS_PER_DAY).coerceIn(0f, 1f)
                val endFrac = ((segEndSec - dayStartSec) / SECONDS_PER_DAY).coerceIn(startFrac, 1f)
                if (endFrac > startFrac) {
                    val isCarryOver = seg.startedAt.atZone(zone).toLocalDate() != date
                    val barW = ((endFrac - startFrac) * size.width).coerceAtLeast(4f)
                    drawRoundRect(
                        color = if (isCarryOver) timelinePrimary.copy(alpha = 0.45f) else timelinePrimary,
                        topLeft = Offset(startFrac * size.width, 0f),
                        size = Size(barW, size.height),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    )
                }
            }
        }
        val axisTicks = if (is24Hour) {
            listOf("00h", "06h", "12h", "18h", "24h")
        } else {
            listOf("12a", "6a", "12p", "6p", "12a")
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            axisTicks.forEach { tick ->
                Text(text = tick, style = MaterialTheme.typography.labelSmall, color = LocalPreciousMobilePalette.current.onSurfaceMuted)
            }
        }
        val hasCarryOver = segments.any { it.startedAt.atZone(zone).toLocalDate() != date }
        if (hasCarryOver) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(width = 12.dp, height = 6.dp)
                        .background(LocalPreciousMobilePalette.current.primary.copy(alpha = 0.45f), RoundedCornerShape(3.dp)),
                )
                Text(
                    text = stringResource(R.string.history_carryover_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                )
            }
        }
    }
}

@Composable
private fun SessionDetailCard(session: SnapshotSessionSummary, is24Hour: Boolean, zone: ZoneId, canDelete: Boolean, onDeleteClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = LocalPreciousMobilePalette.current.surface,
        border = BorderStroke(1.dp, LocalPreciousMobilePalette.current.hairline),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = if (canDelete) 4.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_clock),
                        contentDescription = null,
                        tint = LocalPreciousMobilePalette.current.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = DurationFormat.formatCompact(session.totalMillis),
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = LocalPreciousMobilePalette.current.onSurface,
                    )
                    if (session.isManual) {
                        Text(
                            text = stringResource(R.string.history_manual_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalPreciousMobilePalette.current.primary,
                            maxLines = 1,
                            modifier = Modifier
                                .background(LocalPreciousMobilePalette.current.primaryContainer, RoundedCornerShape(999.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                val ongoingLabel = stringResource(R.string.history_segment_ongoing)
                val nextDayTag = stringResource(R.string.history_next_day_tag)
                session.segments.forEach { seg ->
                    val startDate = seg.startedAt.atZone(zone).toLocalDate()
                    val startText = DurationFormat.formatTimeOfDay(seg.startedAt, zone, is24Hour)
                    val endText = seg.endedAt?.let { endInst ->
                        val formatted = DurationFormat.formatTimeOfDay(endInst, zone, is24Hour)
                        if (endInst.atZone(zone).toLocalDate() != startDate) "$formatted ($nextDayTag)" else formatted
                    } ?: ongoingLabel
                    Text(
                        text = "$startText - $endText",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                    )
                }
            }
            if (canDelete) {
                IconButton(onClick = onDeleteClick, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(R.string.action_delete),
                        tint = LocalPreciousMobilePalette.current.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun DayDetailScreenPreview() {
    val date = LocalDate.of(2026, 12, 20)
    val zone = ZoneId.of("UTC")
    val start = date.atTime(8, 0).atZone(zone).toInstant()
    val end = date.atTime(20, 30).atZone(zone).toInstant()
    val segment = SnapshotSegmentSummary(startedAt = start, endedAt = end)
    val session = SnapshotSessionSummary(
        sessionId = 1L,
        totalMillis = 12L * 3_600_000L + 30L * 60_000L,
        isManual = false,
        segments = listOf(segment),
    )
    PreciousMobileTheme {
        DayDetailScreen(
            date = date,
            summary = SnapshotDaySummary(
                date = date,
                totalMillis = session.totalMillis,
                goalReached = false,
                sessions = listOf(session),
            ),
            isConnected = true,
            isBusy = false,
            onBack = {},
            onAddSession = {},
            onRemoveWearTime = {},
            onDeleteSession = {},
            nowEpochMs = end.plusSeconds(3600).toEpochMilli(),
            zoneId = zone,
        )
    }
}
