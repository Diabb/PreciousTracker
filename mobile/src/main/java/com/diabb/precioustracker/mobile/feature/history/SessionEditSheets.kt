@file:Suppress("MatchingDeclarationName")

package com.diabb.precioustracker.mobile.feature.history

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.shared.domain.DurationFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun AddSessionRoute(initialEpochDay: Long?, onBack: () -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status)))
        }
    }

    SessionRangeEditorScreen(
        title = stringResource(R.string.history_add_session_title),
        initialDate = initialEpochDay?.let(LocalDate::ofEpochDay) ?: LocalDate.now(),
        isEnabled = state.isConnected && !state.isBusy,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onSave = { startMs, endMs -> viewModel.addManualSession(startMs, endMs, onSaved = onBack) },
    )
}

@Composable
fun RemoveWearTimeRoute(epochDay: Long, onBack: () -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status)))
        }
    }

    SessionRangeEditorScreen(
        title = stringResource(R.string.history_remove_time_title),
        initialDate = LocalDate.ofEpochDay(epochDay),
        isEnabled = state.isConnected && !state.isBusy,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onSave = { startMs, endMs -> viewModel.removeWearTime(startMs, endMs, epochDay, onSaved = onBack) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionRangeEditorScreen(
    title: String,
    initialDate: LocalDate,
    isEnabled: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onSave: (Long, Long) -> Unit,
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val zone = ZoneId.systemDefault()
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }

    var selectedDate by remember { mutableStateOf(initialDate) }
    var startHour by remember { mutableIntStateOf(8) }
    var startMinute by remember { mutableIntStateOf(0) }
    var endHour by remember { mutableIntStateOf(12) }
    var endMinute by remember { mutableIntStateOf(0) }
    var showDatePicker by remember { mutableStateOf(false) }
    var editingStart by remember { mutableStateOf(false) }
    var editingEnd by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.OnSurface)
            }

            OutlinedButton(onClick = { showDatePicker = true }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Text(text = dateFormatter.format(selectedDate))
            }

            TimeSelectorCard(
                label = stringResource(R.string.history_start_label),
                timeText = DurationFormat.formatLocalTime(startHour, startMinute, is24Hour),
                onClick = { editingStart = true },
            )
            TimeSelectorCard(
                label = stringResource(R.string.history_end_label),
                timeText = DurationFormat.formatLocalTime(endHour, endMinute, is24Hour),
                onClick = { editingEnd = true },
            )

            Button(
                onClick = {
                    val startMs = selectedDate.atTime(LocalTime.of(startHour, startMinute)).atZone(zone).toInstant().toEpochMilli()
                    val endDate = if (endHour < startHour || (endHour == startHour && endMinute < startMinute)) {
                        selectedDate.plusDays(1)
                    } else {
                        selectedDate
                    }
                    val endMs = endDate.atTime(LocalTime.of(endHour, endMinute)).atZone(zone).toInstant().toEpochMilli()
                    onSave(startMs, endMs)
                },
                enabled = isEnabled,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    },
                ) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (editingStart || editingEnd) {
        val isStart = editingStart
        val pickerState = rememberTimePickerState(
            initialHour = if (isStart) startHour else endHour,
            initialMinute = if (isStart) startMinute else endMinute,
            is24Hour = is24Hour,
        )
        AlertDialog(
            onDismissRequest = {
                editingStart = false
                editingEnd = false
            },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (isStart) {
                            startHour = pickerState.hour
                            startMinute = pickerState.minute
                        } else {
                            endHour = pickerState.hour
                            endMinute = pickerState.minute
                        }
                        editingStart = false
                        editingEnd = false
                    },
                ) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        editingStart = false
                        editingEnd = false
                    },
                ) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun TimeSelectorCard(label: String, timeText: String, onClick: () -> Unit) {
    PreciousCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = PreciousMobileColors.OnSurfaceMuted)
            Text(text = timeText, style = MaterialTheme.typography.headlineSmall, color = PreciousMobileColors.Primary)
        }
    }
}
