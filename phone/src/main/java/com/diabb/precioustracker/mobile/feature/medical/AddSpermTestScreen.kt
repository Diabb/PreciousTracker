package com.diabb.precioustracker.mobile.feature.medical

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.MobileContentMaxWidth
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.common.commandMessageRes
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
    val latestIsCompanion by rememberUpdatedState(state.isCompanionMode)
    val initialTest = remember(editTestId, state.tests) {
        editTestId?.let { id -> state.tests.firstOrNull { it.test.id == id }?.test }
    }

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status, latestIsCompanion)))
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
    val locale = LocalConfiguration.current.locales[0]
    val dateFormatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val haptic = LocalHapticFeedback.current
    val zone = ZoneId.systemDefault()
    val initialEpochDay = remember(initialTest?.id, zone) {
        (initialTest?.let { Instant.ofEpochMilli(it.dateEpochMs).atZone(zone).toLocalDate() } ?: LocalDate.now()).toEpochDay()
    }
    var selectedEpochDay by rememberSaveable(initialTest?.id) { mutableLongStateOf(initialEpochDay) }
    val selectedDate = remember(selectedEpochDay) { LocalDate.ofEpochDay(selectedEpochDay) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var concentration by rememberSaveable(initialTest?.id) {
        mutableStateOf(initialTest?.concentrationMillionPerMl?.toString().orEmpty())
    }
    var mobility by rememberSaveable(initialTest?.id) {
        mutableStateOf(initialTest?.mobilityPercent?.toString().orEmpty())
    }
    var abstinence by rememberSaveable(initialTest?.id) {
        mutableStateOf(initialTest?.abstinenceDays?.toString().orEmpty())
    }
    var note by rememberSaveable(initialTest?.id) {
        mutableStateOf(initialTest?.note.orEmpty())
    }

    val validation = validateSpermTestForm(concentration, mobility, abstinence)

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .widthIn(max = MobileContentMaxWidth)
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AddSpermTestHeader(isEdit = initialTest != null, onBack = onBack)

            OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
                Text("${stringResource(R.string.medical_date_label)}: ${dateFormatter.format(selectedDate)}")
            }

            OutlinedTextField(
                value = concentration,
                onValueChange = { concentration = it },
                label = { Text(stringResource(R.string.medical_concentration_label)) },
                isError = validation.concError,
                supportingText = validation.concError.takeIf { it }?.let { { Text(stringResource(R.string.medical_conc_error)) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = mobility,
                onValueChange = { mobility = it },
                label = { Text(stringResource(R.string.medical_mobility_label)) },
                isError = validation.mobError,
                supportingText = validation.mobError.takeIf { it }?.let { { Text(stringResource(R.string.medical_mobility_error)) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = abstinence,
                onValueChange = { abstinence = it },
                label = { Text(stringResource(R.string.medical_abstinence_label)) },
                isError = validation.abstError,
                supportingText = validation.abstError.takeIf { it }?.let { { Text(stringResource(R.string.medical_abstinence_error)) } },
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

            if (!validation.hasPrimaryMetric && !validation.concError && !validation.mobError) {
                Text(
                    text = stringResource(R.string.medical_form_hint_required),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                )
            }

            Button(
                onClick = {
                    // Anchor sperm test dates at local noon so timezone shifts never roll the day backwards.
                    val dateMs = selectedDate.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSave(dateMs, validation.concVal, validation.mobVal, validation.abstVal, note)
                },
                enabled = isEnabled && validation.isValid,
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
                            selectedEpochDay = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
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

private data class SpermTestFormValidation(
    val concVal: Double?,
    val mobVal: Int?,
    val abstVal: Int?,
    val concError: Boolean,
    val mobError: Boolean,
    val abstError: Boolean,
    val hasPrimaryMetric: Boolean,
    val isValid: Boolean,
)

private fun validateSpermTestForm(concentration: String, mobility: String, abstinence: String): SpermTestFormValidation {
    val concTrimmed = concentration.trim()
    val concVal = concTrimmed.replace(',', '.').toDoubleOrNull()
    val concError = concTrimmed.isNotEmpty() &&
        (concVal == null || !concVal.isFinite() || concVal !in 0.0..DomainConstants.MAX_CONCENTRATION_MILLION_PER_ML)
    val mobTrimmed = mobility.trim()
    val mobVal = mobTrimmed.toIntOrNull()
    val mobError = mobTrimmed.isNotEmpty() && (mobVal == null || mobVal !in 0..DomainConstants.MAX_MOBILITY_PERCENT)
    val abstTrimmed = abstinence.trim()
    val abstVal = abstTrimmed.toIntOrNull()
    val abstError = abstTrimmed.isNotEmpty() &&
        (abstVal == null || abstVal !in DomainConstants.MIN_ABSTINENCE_DAYS..DomainConstants.MAX_ABSTINENCE_DAYS)
    val hasPrimaryMetric = concVal != null || mobVal != null
    return SpermTestFormValidation(
        concVal = concVal,
        mobVal = mobVal,
        abstVal = abstVal,
        concError = concError,
        mobError = mobError,
        abstError = abstError,
        hasPrimaryMetric = hasPrimaryMetric,
        isValid = !concError && !mobError && !abstError && hasPrimaryMetric,
    )
}

@Composable
private fun AddSpermTestHeader(isEdit: Boolean, onBack: () -> Unit) {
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
            text = stringResource(if (isEdit) R.string.medical_edit_title else R.string.medical_add_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = LocalPreciousMobilePalette.current.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Preview
@Composable
private fun AddSpermTestScreenPreview() {
    PreciousMobileTheme {
        AddSpermTestScreen(
            isEnabled = true,
            onBack = {},
            onSave = { _, _, _, _, _ -> },
        )
    }
}
