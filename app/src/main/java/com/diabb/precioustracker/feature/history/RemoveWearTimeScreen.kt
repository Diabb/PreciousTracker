package com.diabb.precioustracker.feature.history

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimePickerType
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousDialogConfirmButton
import com.diabb.precioustracker.core.designsystem.PreciousDialogDismissButton
import com.diabb.precioustracker.core.designsystem.PreciousPickerScaffold
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.RemoveWearTimeResult
import java.time.LocalDate
import java.time.LocalTime

private enum class RemoveWearTimeStep {
    PICK_START,
    PICK_END,
}

private const val DEFAULT_PAST_START_HOUR = 12
private const val DEFAULT_REMOVE_HOURS = 1
private const val DEFAULT_PREVIEW_NOW_HOUR = 16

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
    val today = remember(viewModel) { viewModel.currentDate() }
    val nowTime = remember(viewModel) { viewModel.currentNow().atZone(viewModel.currentZoneId()).toLocalTime() }
    val targetDate = remember(dateIso, today) { runCatching { LocalDate.parse(dateIso) }.getOrDefault(today) }
    var errorResult by remember { mutableStateOf<RemoveWearTimeResult?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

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
        nowTime = nowTime,
        errorResult = errorResult,
        onDismissError = { errorResult = null },
        onCancel = onFinished,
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
    onCancel: () -> Unit,
    onSubmit: (LocalTime, LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    nowTime: LocalTime = LocalTime.of(DEFAULT_PREVIEW_NOW_HOUR, 0),
) {
    var step by remember { mutableStateOf(RemoveWearTimeStep.PICK_START) }
    var selectedStart by remember(selectedDate, today, nowTime) {
        mutableStateOf(defaultRemoveStartTime(selectedDate, today, nowTime))
    }
    var selectedEnd by remember(selectedDate, today, nowTime) {
        mutableStateOf<LocalTime?>(null)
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
            confirmButton = {
                PreciousDialogConfirmButton(
                    onClick = {
                        onDismissError()
                        step = RemoveWearTimeStep.PICK_START
                    },
                    contentDescription = stringResource(R.string.action_retry),
                )
            },
            dismissButton = {
                PreciousDialogDismissButton(onClick = onDismissError)
            },
        )
    }

    val timePickerType = if (DateFormat.is24HourFormat(LocalContext.current)) {
        TimePickerType.HoursMinutes24H
    } else {
        TimePickerType.HoursMinutesAmPm12H
    }

    when (step) {
        RemoveWearTimeStep.PICK_START -> PreciousPickerScaffold(
            label = stringResource(R.string.remove_time_pick_start),
            onDismiss = onCancel,
            modifier = modifier,
        ) {
            TimePicker(
                initialTime = selectedStart,
                timePickerType = timePickerType,
                onTimePicked = { time ->
                    if (time != selectedStart || selectedEnd == null) {
                        selectedEnd = defaultRemoveEndTime(
                            selectedDate = selectedDate,
                            today = today,
                            startTime = time,
                            nowTime = nowTime,
                        )
                    }
                    selectedStart = time
                    step = RemoveWearTimeStep.PICK_END
                },
            )
        }
        RemoveWearTimeStep.PICK_END -> PreciousPickerScaffold(
            label = stringResource(R.string.remove_time_pick_end),
            onDismiss = { step = RemoveWearTimeStep.PICK_START },
            modifier = modifier,
        ) {
            val initialEnd = selectedEnd ?: defaultRemoveEndTime(
                selectedDate = selectedDate,
                today = today,
                startTime = selectedStart,
                nowTime = nowTime,
            )
            TimePicker(
                initialTime = initialEnd,
                timePickerType = timePickerType,
                onTimePicked = { endTime ->
                    selectedEnd = endTime
                    onSubmit(selectedStart, endTime)
                },
            )
        }
    }
}

@WearPreviewDevices
@Composable
private fun RemoveWearTimeScreenPreview() {
    PreciousTheme {
        RemoveWearTimeScreen(
            selectedDate = LocalDate.of(2026, 11, 28),
            today = LocalDate.of(2026, 11, 28),
            errorResult = null,
            onDismissError = {},
            onCancel = {},
            onSubmit = { _, _ -> },
        )
    }
}
