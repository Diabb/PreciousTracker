package com.diabb.precioustracker.mobile.feature.medical

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.mobile.feature.history.commandMessageRes
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun AddSpermTestRoute(
    onBack: () -> Unit,
    editTestId: Long? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    viewModel: MedicalViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val initialTest = remember(editTestId, state.tests) {
        editTestId?.let { id -> state.tests.firstOrNull { it.test.id == id }?.test }
    }

    LaunchedEffect(viewModel, state.isCompanionMode) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status, state.isCompanionMode)))
        }
    }

    AddSpermTestScreen(
        isEnabled = state.isConnected && !state.isBusy,
        onBack = onBack,
        onSave = { dateMs, conc, mob, abst, note ->
            if (editTestId != null) {
                viewModel.updateSpermTest(editTestId, dateMs, conc, mob, abst, note, onSaved = onBack)
            } else {
                viewModel.addSpermTest(dateMs, conc, mob, abst, note, onSaved = onBack)
            }
        },
        initialTest = initialTest,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSpermTestScreen(
    isEnabled: Boolean,
    onBack: () -> Unit,
    onSave: (Long, Double?, Int?, Int?, String) -> Unit,
    modifier: Modifier = Modifier,
    initialTest: SnapshotSpermTest? = null,
) {
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val zone = ZoneId.systemDefault()
    var selectedDate by remember(initialTest?.id) {
        mutableStateOf(
            initialTest?.let { Instant.ofEpochMilli(it.dateEpochMs).atZone(zone).toLocalDate() } ?: LocalDate.now(),
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var concentration by remember(initialTest?.id) {
        mutableStateOf(initialTest?.concentrationMillionPerMl?.toString().orEmpty())
    }
    var mobility by remember(initialTest?.id) {
        mutableStateOf(initialTest?.mobilityPercent?.toString().orEmpty())
    }
    var abstinence by remember(initialTest?.id) {
        mutableStateOf(initialTest?.abstinenceDays?.toString().orEmpty())
    }
    var note by remember(initialTest?.id) {
        mutableStateOf(initialTest?.note.orEmpty())
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).align(Alignment.CenterStart),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.action_back),
                        tint = PreciousMobileColors.OnSurface,
                    )
                }
                Text(
                    text = stringResource(
                        if (initialTest != null) R.string.medical_edit_title else R.string.medical_add_title,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PreciousMobileColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
                Text("${stringResource(R.string.medical_date_label)}: ${dateFormatter.format(selectedDate)}")
            }

            OutlinedTextField(
                value = concentration,
                onValueChange = { concentration = it },
                label = { Text(stringResource(R.string.medical_concentration_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = mobility,
                onValueChange = { mobility = it },
                label = { Text(stringResource(R.string.medical_mobility_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = abstinence,
                onValueChange = { abstinence = it },
                label = { Text(stringResource(R.string.medical_abstinence_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(DomainConstants.MAX_NOTE_LENGTH) },
                label = { Text(stringResource(R.string.medical_note_label)) },
                supportingText = { Text("${note.length}/${DomainConstants.MAX_NOTE_LENGTH}") },
                minLines = 3,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = {
                    // Anchor sperm test dates at local noon so timezone shifts never roll the day backwards.
                    val dateMs = selectedDate.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
                    val concVal = concentration.replace(',', '.').toDoubleOrNull()
                    val mobVal = mobility.toIntOrNull()
                    val abstVal = abstinence.toIntOrNull()
                    onSave(dateMs, concVal, mobVal, abstVal, note)
                },
                enabled = isEnabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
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
}
