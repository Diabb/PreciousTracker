package com.diabb.precioustracker.feature.history

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.CompactButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.RevealValue
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwipeToReveal
import androidx.wear.compose.material3.SwipeToRevealDefaults
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.material3.rememberRevealState
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.LocalPreciousColors
import com.diabb.precioustracker.core.designsystem.PreciousDialogConfirmButton
import com.diabb.precioustracker.core.designsystem.PreciousDialogDismissButton
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.DaySummary
import com.diabb.precioustracker.core.domain.SegmentSummary
import com.diabb.precioustracker.core.domain.SessionSummary
import com.diabb.precioustracker.feature.HistoryTestTags
import com.diabb.precioustracker.shared.domain.DurationFormat
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun DayDetailRoute(dateIso: String, onRemoveWearTime: () -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    var today by remember { mutableStateOf(viewModel.currentDate()) }
    var zoneId by remember { mutableStateOf(viewModel.currentZoneId()) }
    val targetDate = remember(dateIso, today) { runCatching { LocalDate.parse(dateIso) }.getOrDefault(today) }
    val daySummary by remember(viewModel, targetDate) {
        viewModel.observeDaySummary(targetDate)
    }.collectAsStateWithLifecycle(initialValue = null)
    val carryoverSessions by remember(viewModel, targetDate) {
        viewModel.observePreviousDayCarryoverSessions(targetDate)
    }.collectAsStateWithLifecycle(initialValue = persistentListOf())

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        today = viewModel.currentDate()
        zoneId = viewModel.currentZoneId()
        viewModel.onAction(HistoryAction.Refresh)
    }

    DayDetailScreen(
        date = targetDate,
        today = today,
        zoneId = zoneId,
        daySummary = daySummary,
        previousDayCarryoverSessions = carryoverSessions,
        onRemoveWearTime = onRemoveWearTime,
        onDeleteSession = { sessionId -> viewModel.onAction(HistoryAction.DeleteSession(sessionId)) },
    )
}

@Composable
fun DayDetailScreen(
    date: LocalDate,
    today: LocalDate,
    zoneId: ZoneId,
    daySummary: DaySummary?,
    onRemoveWearTime: () -> Unit,
    onDeleteSession: (Long) -> Unit,
    modifier: Modifier = Modifier,
    previousDayCarryoverSessions: ImmutableList<SessionSummary> = persistentListOf(),
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    var sessionPendingDelete by remember { mutableStateOf<Long?>(null) }
    var dismissRevealCounter by remember { mutableIntStateOf(0) }
    val extended = LocalPreciousColors.current
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val locale = LocalConfiguration.current.locales[0]

    if (sessionPendingDelete != null) {
        DeleteSessionConfirmDialog(
            onConfirm = {
                val target = sessionPendingDelete
                sessionPendingDelete = null
                target?.let(onDeleteSession)
            },
            onDismiss = {
                sessionPendingDelete = null
                dismissRevealCounter++
            },
        )
    }

    ScreenScaffold(
        scrollState = columnState,
        modifier = modifier,
        scrollIndicator = {
            if (!LocalScrollCaptureInProgress.current) {
                ScrollIndicator(state = columnState)
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = contentPadding,
        ) {
            item(key = "detail_header", contentType = "header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = formatDayLabel(date, today),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (daySummary == null && previousDayCarryoverSessions.isEmpty()) {
                item(key = "detail_empty", contentType = "empty") {
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                    )
                }
            } else {
                if (daySummary != null) {
                    item(key = "detail_total", contentType = "total") {
                        val totalHours = DurationFormat.hoursOf(daySummary.totalMillis)
                        val totalMinutes = DurationFormat.minutesOf(daySummary.totalMillis)
                        val totalA11y = stringResource(
                            if (daySummary.goalReached) {
                                R.string.a11y_total_goal_reached
                            } else {
                                R.string.a11y_total_goal_not_reached
                            },
                            pluralStringResource(R.plurals.a11y_duration_hours, totalHours, totalHours),
                            pluralStringResource(R.plurals.a11y_duration_minutes, totalMinutes, totalMinutes),
                        )
                        Text(
                            text = DurationFormat.formatClock(daySummary.totalMillis),
                            style = MaterialTheme.typography.displayMedium,
                            color = if (daySummary.goalReached) extended.sage else MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = totalA11y },
                        )
                    }
                }

                item(key = "detail_remove_time", contentType = "action") {
                    CompactButton(
                        onClick = onRemoveWearTime,
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_remove),
                                contentDescription = null,
                                modifier = Modifier.size(CompactButtonDefaults.ExtraSmallIconSize),
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.history_remove_time),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier
                            .testTag(HistoryTestTags.REMOVE_TIME_BUTTON)
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CompactButtonDefaults.minimumVerticalListContentPadding),
                    )
                }

                items(
                    items = previousDayCarryoverSessions,
                    key = { "carryover_${it.sessionId}" },
                    contentType = { "carryover_card" },
                ) { session ->
                    CarryoverSessionCard(
                        session = session,
                        dayDate = date,
                        zoneId = zoneId,
                        is24Hour = is24Hour,
                        locale = locale,
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                    )
                }

                if (daySummary != null) {
                    items(
                        items = daySummary.sessions,
                        key = { it.sessionId },
                        contentType = { "session_card" },
                    ) { session ->
                        SessionCard(
                            session = session,
                            dayDate = date,
                            zoneId = zoneId,
                            is24Hour = is24Hour,
                            locale = locale,
                            isListScrolling = { columnState.isScrollInProgress },
                            dismissRevealCounter = dismissRevealCounter,
                            onDeleteClick = { sessionPendingDelete = session.sessionId },
                            transformation = SurfaceTransformation(transformationSpec),
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec)
                                .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeleteSessionConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.history_delete_session_title),
                textAlign = TextAlign.Center,
            )
        },
        confirmButton = {
            PreciousDialogConfirmButton(
                onClick = onConfirm,
                contentDescription = stringResource(R.string.action_delete),
                destructive = true,
            )
        },
        dismissButton = {
            PreciousDialogDismissButton(onClick = onDismiss)
        },
    )
}

@Composable
private fun CarryoverSessionCard(
    session: SessionSummary,
    dayDate: LocalDate,
    zoneId: ZoneId,
    is24Hour: Boolean,
    locale: Locale,
    transformation: SurfaceTransformation,
    modifier: Modifier = Modifier,
) {
    val shortDatePattern = stringResource(R.string.history_short_date_pattern)
    val shortDateFormatter = remember(shortDatePattern, locale) {
        DateTimeFormatter.ofPattern(shortDatePattern, locale)
    }
    val dayStart = dayDate.atStartOfDay(zoneId).toInstant()
    val dayEnd = dayDate.plusDays(1).atStartOfDay(zoneId).toInstant()
    val visibleSegments = session.segments.filter { seg ->
        val segEnd = seg.endedAt
        seg.startedAt.isBefore(dayEnd) && (segEnd == null || segEnd.isAfter(dayStart))
    }
    val originDate = session.segments.minOfOrNull { it.startedAt }?.atZone(zoneId)?.toLocalDate() ?: dayDate.minusDays(1)
    val originDateLabel = shortDateFormatter.format(originDate)

    Card(
        onClick = {},
        transformation = transformation,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.history_segment_previous_day_note, originDateLabel),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            visibleSegments.forEach { seg ->
                val startDate = seg.startedAt.atZone(zoneId).toLocalDate()
                val startTime = DurationFormat.formatTimeOfDay(seg.startedAt, zoneId, is24Hour, locale)
                val startText = if (startDate != dayDate) "${shortDateFormatter.format(startDate)} $startTime" else startTime
                val endInstant = seg.endedAt
                val endText = if (endInstant == null) {
                    stringResource(R.string.history_segment_ongoing)
                } else {
                    val dayDelta = ChronoUnit.DAYS.between(dayDate, endInstant.atZone(zoneId).toLocalDate())
                    val formattedEnd = DurationFormat.formatTimeOfDay(endInstant, zoneId, is24Hour, locale)
                    if (dayDelta > 0L) {
                        stringResource(R.string.history_segment_end_next_days, formattedEnd, dayDelta)
                    } else {
                        formattedEnd
                    }
                }
                Text(
                    text = "$startText – $endText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SessionCard(
    session: SessionSummary,
    dayDate: LocalDate,
    zoneId: ZoneId,
    is24Hour: Boolean,
    locale: Locale,
    isListScrolling: () -> Boolean,
    dismissRevealCounter: Int,
    onDeleteClick: () -> Unit,
    transformation: SurfaceTransformation,
    modifier: Modifier = Modifier,
) {
    val revealState = rememberRevealState()
    val scope = rememberCoroutineScope()
    val deleteLabel = stringResource(R.string.action_delete)

    LaunchedEffect(revealState) {
        snapshotFlow(isListScrolling).collect { scrolling ->
            if (scrolling && revealState.currentValue != RevealValue.Covered) {
                revealState.animateTo(RevealValue.Covered)
            }
        }
    }
    LaunchedEffect(dismissRevealCounter) {
        if (dismissRevealCounter > 0 && revealState.currentValue != RevealValue.Covered) {
            revealState.animateTo(RevealValue.Covered)
        }
    }

    SwipeToReveal(
        revealState = revealState,
        primaryAction = {
            PrimaryActionButton(
                onClick = onDeleteClick,
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = deleteLabel,
                    )
                },
                text = { Text(text = deleteLabel) },
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
                modifier = Modifier.height(SwipeToRevealDefaults.LargeActionButtonHeight),
            )
        },
        onSwipePrimaryAction = onDeleteClick,
        modifier = modifier,
    ) {
        Card(
            onClick = {
                if (revealState.currentValue != RevealValue.Covered) {
                    scope.launch { revealState.animateTo(RevealValue.Covered) }
                }
            },
            transformation = transformation,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(deleteLabel) {
                            onDeleteClick()
                            true
                        },
                    )
                },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = DurationFormat.formatClock(session.totalMillis),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                session.segments.forEach { seg ->
                    val startText = DurationFormat.formatTimeOfDay(seg.startedAt, zoneId, is24Hour, locale)
                    val endInstant = seg.endedAt
                    val endText = if (endInstant == null) {
                        stringResource(R.string.history_segment_ongoing)
                    } else {
                        val dayDelta = ChronoUnit.DAYS.between(dayDate, endInstant.atZone(zoneId).toLocalDate())
                        val formattedEnd = DurationFormat.formatTimeOfDay(endInstant, zoneId, is24Hour, locale)
                        if (dayDelta > 0L) {
                            stringResource(R.string.history_segment_end_next_days, formattedEnd, dayDelta)
                        } else {
                            formattedEnd
                        }
                    }
                    Text(
                        text = "$startText – $endText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (session.isManual) {
                    Text(
                        text = stringResource(R.string.history_session_manual_tag),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
private fun DayDetailScreenPreview() {
    val today = LocalDate.of(2026, 11, 28)
    PreciousTheme {
        DayDetailScreen(
            date = today,
            today = today,
            zoneId = ZoneId.of("UTC"),
            daySummary = DaySummary(
                date = today,
                totalMillis = (8 * 60 + 42) * 60_000L,
                goalReached = false,
                sessions = persistentListOf(
                    SessionSummary(
                        sessionId = 1L,
                        totalMillis = (8 * 60 + 42) * 60_000L,
                        isManual = false,
                        segments = persistentListOf(
                            SegmentSummary(Instant.parse("2026-11-28T07:00:00Z"), Instant.parse("2026-11-28T15:42:00Z")),
                        ),
                    ),
                ),
            ),
            onRemoveWearTime = {},
            onDeleteSession = {},
        )
    }
}
