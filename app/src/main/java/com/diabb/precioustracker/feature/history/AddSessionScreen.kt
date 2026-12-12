package com.diabb.precioustracker.feature.history

import android.text.format.DateFormat
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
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
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimePickerType
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousDialogConfirmButton
import com.diabb.precioustracker.core.designsystem.PreciousDialogDismissButton
import com.diabb.precioustracker.core.designsystem.PreciousPickerScaffold
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.ManualSessionResult
import java.time.LocalDate
import java.time.LocalTime

private enum class AddSessionStep {
    PICK_DAY,
    CUSTOM_DATE,
    PICK_START,
    PICK_END,
}

private const val DEFAULT_START_HOUR = 8
private const val DEFAULT_END_HOUR = 23
private const val DEFAULT_GOAL_HOURS = 15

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
    val today = remember(viewModel) { viewModel.currentDate() }
    val nowTime = remember(viewModel) { viewModel.currentNow().atZone(viewModel.currentZoneId()).toLocalTime() }
    val goalHours by viewModel.goalHours.collectAsStateWithLifecycle()
    var errorResult by remember { mutableStateOf<ManualSessionResult?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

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
        nowTime = nowTime,
        goalHours = goalHours,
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
    nowTime: LocalTime = LocalTime.of(DEFAULT_END_HOUR, 0),
    goalHours: Int = DEFAULT_GOAL_HOURS,
) {
    var step by remember { mutableStateOf(AddSessionStep.PICK_DAY) }
    var selectedDate by remember { mutableStateOf(today) }
    var selectedStart by remember { mutableStateOf(LocalTime.of(DEFAULT_START_HOUR, 0)) }
    var selectedEnd by remember { mutableStateOf<LocalTime?>(null) }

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
            confirmButton = {
                PreciousDialogConfirmButton(
                    onClick = {
                        onDismissError()
                        step = AddSessionStep.PICK_START
                    },
                    contentDescription = stringResource(R.string.action_retry),
                )
            },
            dismissButton = {
                PreciousDialogDismissButton(onClick = onDismissError)
            },
        )
    }

    when (step) {
        AddSessionStep.PICK_DAY -> DayChoiceStep(
            today = today,
            onPickDate = { date ->
                if (date != selectedDate) {
                    selectedDate = date
                    selectedEnd = null
                }
                step = AddSessionStep.PICK_START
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
                initialDate = selectedDate,
                maxValidDate = today,
                onDatePicked = { date ->
                    if (date != selectedDate) {
                        selectedDate = date
                        selectedEnd = null
                    }
                    step = AddSessionStep.PICK_START
                },
            )
        }
        AddSessionStep.PICK_START -> PreciousPickerScaffold(
            label = stringResource(R.string.manual_pick_start),
            onDismiss = { step = AddSessionStep.PICK_DAY },
            modifier = modifier,
        ) {
            val timePickerType = if (DateFormat.is24HourFormat(LocalContext.current)) {
                TimePickerType.HoursMinutes24H
            } else {
                TimePickerType.HoursMinutesAmPm12H
            }
            TimePicker(
                initialTime = selectedStart,
                timePickerType = timePickerType,
                onTimePicked = { time ->
                    if (time != selectedStart || selectedEnd == null) {
                        selectedEnd = defaultManualEndTime(
                            selectedDate = selectedDate,
                            today = today,
                            startTime = time,
                            goalHours = goalHours,
                            nowTime = nowTime,
                        )
                    }
                    selectedStart = time
                    step = AddSessionStep.PICK_END
                },
            )
        }
        AddSessionStep.PICK_END -> PreciousPickerScaffold(
            label = stringResource(R.string.manual_pick_end),
            onDismiss = { step = AddSessionStep.PICK_START },
            modifier = modifier,
        ) {
            val timePickerType = if (DateFormat.is24HourFormat(LocalContext.current)) {
                TimePickerType.HoursMinutes24H
            } else {
                TimePickerType.HoursMinutesAmPm12H
            }
            val initialEnd = selectedEnd ?: defaultManualEndTime(
                selectedDate = selectedDate,
                today = today,
                startTime = selectedStart,
                goalHours = goalHours,
                nowTime = nowTime,
            )
            TimePicker(
                initialTime = initialEnd,
                timePickerType = timePickerType,
                onTimePicked = { endTime ->
                    selectedEnd = endTime
                    onSubmit(selectedDate, selectedStart, endTime)
                },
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
