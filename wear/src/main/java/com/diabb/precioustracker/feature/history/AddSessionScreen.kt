package com.diabb.precioustracker.feature.history

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.DatePicker
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousPickerScaffold
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.ManualSessionResult
import com.diabb.precioustracker.core.domain.SegmentSummary
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds

private enum class AddSessionStep {
    PICK_DAY,
    CUSTOM_DATE,
    PICK_RANGE,
}

private const val DEFAULT_GOAL_HOURS = 15
private const val MILLIS_PER_MINUTE = 60_000L
private const val MIN_TICK_DELAY_MS = 1_000L

internal fun defaultManualEndTime(selectedDate: LocalDate, today: LocalDate, startTime: LocalTime, goalHours: Int, nowTime: LocalTime): LocalTime {
    val targetDateTime = selectedDate.atTime(startTime).plusHours(goalHours.toLong())
    if (selectedDate == today && nowTime.isAfter(startTime)) {
        val nowDateTime = today.atTime(nowTime)
        if (targetDateTime.isAfter(nowDateTime)) {
            return nowTime.withSecond(0).withNano(0)
        }
    }
    return targetDateTime.toLocalTime()
}

@Composable
fun AddSessionRoute(onFinished: () -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    var now by remember(viewModel) { mutableStateOf(viewModel.currentNow()) }
    var zoneId by remember(viewModel) { mutableStateOf(viewModel.currentZoneId()) }
    val today = remember(now, zoneId) { now.atZone(zoneId).toLocalDate() }
    val goalHours by viewModel.goalHours.collectAsStateWithLifecycle()
    var selectedDate by rememberSaveable(today, stateSaver = LocalDateSaver) { mutableStateOf(today) }
    val existingSegments by remember(viewModel, selectedDate) {
        viewModel.observeSegmentsAroundDate(selectedDate)
    }.collectAsStateWithLifecycle(initialValue = persistentListOf())
    var errorResult by remember { mutableStateOf<ManualSessionResult?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        now = viewModel.currentNow()
        zoneId = viewModel.currentZoneId()
    }

    LaunchedEffect(viewModel, selectedDate == today) {
        if (selectedDate == today) {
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
        viewModel.events.collect { event ->
            when (event) {
                ManualSessionEvent.Saved -> onFinished()
                is ManualSessionEvent.Error -> {
                    isSubmitting = false
                    errorResult = event.result
                }
            }
        }
    }

    AddSessionScreen(
        today = today,
        selectedDate = selectedDate,
        onSelectedDateChange = { selectedDate = it },
        now = now,
        zoneId = zoneId,
        goalHours = goalHours,
        existingSegments = existingSegments,
        errorResult = errorResult,
        onDismissError = { errorResult = null },
        onSubmit = { date, start, end ->
            if (!isSubmitting) {
                isSubmitting = true
                viewModel.onAction(HistoryAction.AddManualSession(date, start, end))
            }
        },
    )
}

@Composable
fun AddSessionScreen(
    today: LocalDate,
    errorResult: ManualSessionResult?,
    onDismissError: () -> Unit,
    onSubmit: (LocalDate, LocalTime, LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    selectedDate: LocalDate = today,
    onSelectedDateChange: (LocalDate) -> Unit = {},
    now: Instant = today.atTime(23, 0).atZone(ZoneId.of("UTC")).toInstant(),
    zoneId: ZoneId = ZoneId.of("UTC"),
    goalHours: Int = DEFAULT_GOAL_HOURS,
    existingSegments: ImmutableList<SegmentSummary> = persistentListOf(),
) {
    var step by rememberSaveable { mutableStateOf(AddSessionStep.PICK_DAY) }
    var currentDate by rememberSaveable(selectedDate, stateSaver = LocalDateSaver) { mutableStateOf(selectedDate) }
    val defaultRange = remember(currentDate, today, now, zoneId, goalHours) {
        defaultDialRange(
            mode = DialMode.ADD,
            selectedDate = currentDate,
            today = today,
            now = now,
            zone = zoneId,
            segments = existingSegments,
            goalHours = goalHours,
        )
    }
    var userEdited by rememberSaveable(currentDate) { mutableStateOf(false) }
    var selectedStart by rememberSaveable(currentDate, stateSaver = LocalTimeSaver) { mutableStateOf(defaultRange.first) }
    var selectedEnd by rememberSaveable(currentDate, stateSaver = LocalTimeSaver) { mutableStateOf(defaultRange.second) }

    LaunchedEffect(defaultRange, userEdited) {
        if (!userEdited) {
            selectedStart = defaultRange.first
            selectedEnd = defaultRange.second
        }
    }

    val errorMessage = when (errorResult) {
        ManualSessionResult.InvalidRange -> stringResource(R.string.manual_err_range)
        ManualSessionResult.FutureEnd -> stringResource(R.string.manual_err_future)
        ManualSessionResult.Overlap -> stringResource(R.string.manual_err_overlap)
        ManualSessionResult.Success, null -> ""
    }

    if (errorResult != null && errorResult != ManualSessionResult.Success) {
        AlertDialog(
            visible = true,
            onDismissRequest = onDismissError,
            title = {
                Text(
                    text = stringResource(R.string.manual_title),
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

    when (step) {
        AddSessionStep.PICK_DAY -> DayChoiceStep(
            today = today,
            onPickDate = { date ->
                currentDate = date
                onSelectedDateChange(date)
                step = AddSessionStep.PICK_RANGE
            },
            onOpenCalendar = { step = AddSessionStep.CUSTOM_DATE },
            modifier = modifier,
        )
        AddSessionStep.CUSTOM_DATE -> PreciousPickerScaffold(
            label = stringResource(R.string.medical_date_label),
            onDismiss = { step = AddSessionStep.PICK_DAY },
            modifier = modifier,
        ) {
            DatePicker(
                initialDate = currentDate,
                maxValidDate = today,
                onDatePicked = { date ->
                    currentDate = date
                    onSelectedDateChange(date)
                    step = AddSessionStep.PICK_RANGE
                },
            )
        }
        AddSessionStep.PICK_RANGE -> {
            val navState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
            NavigationBackHandler(
                state = navState,
                isBackEnabled = true,
                onBackCompleted = { step = AddSessionStep.PICK_DAY },
            )
            WearRangeDial(
                state = WearRangeDialState(
                    mode = DialMode.ADD,
                    selectedDate = currentDate,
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
                onConfirm = { onSubmit(currentDate, selectedStart, selectedEnd) },
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun DayChoiceStep(today: LocalDate, onPickDate: (LocalDate) -> Unit, onOpenCalendar: () -> Unit, modifier: Modifier = Modifier) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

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
            item(key = "manual_header", contentType = "header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(R.string.manual_pick_day),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            item(key = "day_today", contentType = "day_option") {
                DayQuickOption(
                    label = stringResource(R.string.history_today),
                    iconRes = R.drawable.ic_today,
                    onClick = { onPickDate(today) },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                )
            }

            item(key = "day_yesterday", contentType = "day_option") {
                DayQuickOption(
                    label = stringResource(R.string.history_yesterday),
                    iconRes = R.drawable.ic_history,
                    onClick = { onPickDate(today.minusDays(1)) },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                )
            }

            item(key = "day_two_ago", contentType = "day_option") {
                DayQuickOption(
                    label = stringResource(R.string.manual_two_days_ago),
                    iconRes = R.drawable.ic_history,
                    onClick = { onPickDate(today.minusDays(2)) },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                )
            }

            item(key = "day_other", contentType = "day_option") {
                DayQuickOption(
                    label = stringResource(R.string.manual_other_day),
                    iconRes = R.drawable.ic_calendar,
                    onClick = onOpenCalendar,
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                )
            }
        }
    }
}

@Composable
private fun DayQuickOption(label: String, iconRes: Int, onClick: () -> Unit, transformation: SurfaceTransformation, modifier: Modifier = Modifier) {
    FilledTonalButton(
        onClick = onClick,
        transformation = transformation,
        modifier = modifier,
        icon = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        },
    ) {
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@WearPreviewDevices
@Composable
private fun AddSessionScreenPreview() {
    PreciousTheme {
        AddSessionScreen(
            today = LocalDate.of(2026, 11, 28),
            errorResult = null,
            onDismissError = {},
            onSubmit = { _, _, _ -> },
        )
    }
}
