package com.diabb.precioustracker.feature.history

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.RemoveWearTimeResult
import com.diabb.precioustracker.core.domain.SegmentSummary
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds

private const val DEFAULT_PAST_START_HOUR = 12
private const val DEFAULT_REMOVE_HOURS = 1
private const val DEFAULT_GOAL_HOURS = 15
private const val MILLIS_PER_MINUTE = 60_000L
private const val MIN_TICK_DELAY_MS = 1_000L

internal fun defaultRemoveStartTime(selectedDate: LocalDate, today: LocalDate, nowTime: LocalTime): LocalTime = if (selectedDate == today) {
    if (!nowTime.isBefore(LocalTime.of(DEFAULT_REMOVE_HOURS, 0))) {
        nowTime.minusHours(DEFAULT_REMOVE_HOURS.toLong()).withSecond(0).withNano(0)
    } else {
        LocalTime.MIDNIGHT
    }
} else {
    LocalTime.of(DEFAULT_PAST_START_HOUR, 0)
}

internal fun defaultRemoveEndTime(selectedDate: LocalDate, today: LocalDate, startTime: LocalTime, nowTime: LocalTime): LocalTime {
    val targetDateTime = selectedDate.atTime(startTime).plusHours(DEFAULT_REMOVE_HOURS.toLong())
    if (selectedDate == today && nowTime.isAfter(startTime)) {
        val nowDateTime = today.atTime(nowTime)
        if (targetDateTime.isAfter(nowDateTime)) {
            return nowTime.withSecond(0).withNano(0)
        }
    }
    return targetDateTime.toLocalTime()
}

@Composable
fun RemoveWearTimeRoute(dateIso: String, onFinished: () -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    var now by remember(viewModel) { mutableStateOf(viewModel.currentNow()) }
    var zoneId by remember(viewModel) { mutableStateOf(viewModel.currentZoneId()) }
    val today = remember(now, zoneId) { now.atZone(zoneId).toLocalDate() }
    val targetDate = remember(dateIso, today) { runCatching { LocalDate.parse(dateIso) }.getOrDefault(today) }
    val daySummary by remember(viewModel, targetDate) {
        viewModel.observeDaySummary(targetDate)
    }.collectAsStateWithLifecycle(initialValue = null)
    val carryoverSessions by remember(viewModel, targetDate) {
        viewModel.observePreviousDayCarryoverSessions(targetDate)
    }.collectAsStateWithLifecycle(initialValue = persistentListOf())
    val existingSegments = remember(daySummary, carryoverSessions) {
        buildList {
            carryoverSessions.forEach { session -> addAll(session.segments) }
            daySummary?.sessions?.forEach { session -> addAll(session.segments) }
        }
            .sortedBy { it.startedAt }
            .toImmutableList()
    }
    var errorResult by remember { mutableStateOf<RemoveWearTimeResult?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        now = viewModel.currentNow()
        zoneId = viewModel.currentZoneId()
        viewModel.onAction(HistoryAction.Refresh)
    }

    LaunchedEffect(viewModel, targetDate == today) {
        if (targetDate == today) {
            while (true) {
                val current = viewModel.currentNow()
                now = current
                val zone = viewModel.currentZoneId()
                if (zone != zoneId) zoneId = zone
                val millisIntoMinute = current.toEpochMilli().mod(MILLIS_PER_MINUTE)
                delay((MILLIS_PER_MINUTE - millisIntoMinute).coerceAtLeast(MIN_TICK_DELAY_MS).milliseconds)
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.removeEvents.collect { event ->
            when (event) {
                RemoveWearTimeEvent.Saved -> onFinished()
                is RemoveWearTimeEvent.Error -> {
                    isSubmitting = false
                    errorResult = event.result
                }
            }
        }
    }

    RemoveWearTimeScreen(
        selectedDate = targetDate,
        today = today,
        now = now,
        zoneId = zoneId,
        existingSegments = existingSegments,
        errorResult = errorResult,
        onDismissError = { errorResult = null },
        onSubmit = { start, end ->
            if (!isSubmitting) {
                isSubmitting = true
                viewModel.onAction(HistoryAction.RemoveWearTime(targetDate, start, end))
            }
        },
    )
}

@Composable
fun RemoveWearTimeScreen(
    selectedDate: LocalDate,
    today: LocalDate,
    errorResult: RemoveWearTimeResult?,
    onDismissError: () -> Unit,
    onSubmit: (LocalTime, LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = today.atTime(16, 0).atZone(ZoneId.of("UTC")).toInstant(),
    zoneId: ZoneId = ZoneId.of("UTC"),
    existingSegments: ImmutableList<SegmentSummary> = persistentListOf(),
) {
    val initialRange = remember(selectedDate) {
        defaultDialRange(
            mode = DialMode.REMOVE,
            selectedDate = selectedDate,
            today = today,
            now = now,
            zone = zoneId,
            segments = existingSegments,
            goalHours = DEFAULT_GOAL_HOURS,
        )
    }
    var selectedStart by rememberSaveable(selectedDate, stateSaver = LocalTimeSaver) { mutableStateOf(initialRange.first) }
    var selectedEnd by rememberSaveable(selectedDate, stateSaver = LocalTimeSaver) { mutableStateOf(initialRange.second) }
    var initializedFromData by rememberSaveable(selectedDate) { mutableStateOf(existingSegments.isNotEmpty()) }
    var userEdited by rememberSaveable(selectedDate) { mutableStateOf(false) }

    LaunchedEffect(existingSegments, initializedFromData, userEdited) {
        if (existingSegments.isNotEmpty() && !initializedFromData && !userEdited) {
            val smart = defaultDialRange(
                mode = DialMode.REMOVE,
                selectedDate = selectedDate,
                today = today,
                now = now,
                zone = zoneId,
                segments = existingSegments,
                goalHours = DEFAULT_GOAL_HOURS,
            )
            selectedStart = smart.first
            selectedEnd = smart.second
            initializedFromData = true
        }
    }

    val errorMessage = when (errorResult) {
        RemoveWearTimeResult.InvalidRange -> stringResource(R.string.remove_time_err_range)
        RemoveWearTimeResult.FutureEnd -> stringResource(R.string.remove_time_err_future)
        RemoveWearTimeResult.NoOverlap -> stringResource(R.string.remove_time_err_no_overlap)
        RemoveWearTimeResult.Success, null -> ""
    }

    if (errorResult != null && errorResult != RemoveWearTimeResult.Success) {
        AlertDialog(
            visible = true,
            onDismissRequest = onDismissError,
            title = {
                Text(
                    text = stringResource(R.string.remove_time_title),
                    textAlign = TextAlign.Center,
                )
            },
            text = {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            },
            edgeButton = {
                AlertDialogDefaults.EdgeButton(onClick = onDismissError) {
                    Text(text = stringResource(R.string.action_retry))
                }
            },
        )
    }

    WearRangeDial(
        state = WearRangeDialState(
            mode = DialMode.REMOVE,
            selectedDate = selectedDate,
            today = today,
            now = now,
            zoneId = zoneId,
            existingSegments = existingSegments,
            startTime = selectedStart,
            endTime = selectedEnd,
        ),
        onStartTimeChange = {
            userEdited = true
            selectedStart = it
        },
        onEndTimeChange = {
            userEdited = true
            selectedEnd = it
        },
        onConfirm = { onSubmit(selectedStart, selectedEnd) },
        modifier = modifier,
    )
}

@WearPreviewDevices
@Composable
private fun RemoveWearTimeScreenPreview() {
    val today = LocalDate.of(2026, 11, 28)
    PreciousTheme {
        RemoveWearTimeScreen(
            selectedDate = today,
            today = today,
            now = Instant.parse("2026-11-28T16:37:00Z"),
            zoneId = ZoneId.of("UTC"),
            existingSegments = persistentListOf(
                SegmentSummary(Instant.parse("2026-11-28T07:00:00Z"), Instant.parse("2026-11-28T16:37:00Z")),
            ),
            errorResult = null,
            onDismissError = {},
            onSubmit = { _, _ -> },
        )
    }
}
