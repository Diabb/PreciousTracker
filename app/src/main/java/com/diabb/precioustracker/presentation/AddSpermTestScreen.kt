package com.diabb.precioustracker.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.DatePicker
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.diabb.precioustracker.R
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AddSpermTestScreen(
    viewModel: MedicalViewModel,
    onDone: () -> Unit,
) {
    val scrollState = rememberScalingLazyListState()
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var concentration by remember { mutableDoubleStateOf(0.0) }
    var mobility by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault()) }
    val haptic = LocalHapticFeedback.current

    if (showDatePicker) {
        DatePicker(
            initialDate = selectedDate,
            onDatePicked = { date ->
                selectedDate = if (date.isAfter(LocalDate.now())) LocalDate.now() else date
                showDatePicker = false
            },
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScalingLazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                ListHeader {
                    Text(
                        text = stringResource(R.string.medical_add),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            item {
                SpermTestDateSelector(
                    selectedDate = selectedDate,
                    onShowDatePicker = { showDatePicker = true },
                    dateFormatter = dateFormatter,
                )
            }

            item {
                SpermTestFieldStepper(
                    label = stringResource(R.string.medical_concentration),
                    valueText = "$concentration M/mL",
                    onDecrement = { concentration = (concentration - 5.0).coerceAtLeast(0.0) },
                    onIncrement = { concentration = (concentration + 5.0).coerceAtMost(200.0) },
                )
            }

            item {
                SpermTestFieldStepper(
                    label = stringResource(R.string.medical_mobility),
                    valueText = "$mobility %",
                    onDecrement = { mobility = (mobility - 5).coerceAtLeast(0) },
                    onIncrement = { mobility = (mobility + 5).coerceAtMost(100) },
                )
            }

            item {
                SpermTestSaveButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        scope.launch {
                            viewModel.addResult(selectedDate, concentration, mobility)
                            onDone()
                        }
                    },
                )
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SpermTestDateSelector(
    selectedDate: LocalDate,
    onShowDatePicker: () -> Unit,
    dateFormatter: DateTimeFormatter,
    modifier: Modifier = Modifier,
) {
    val formattedDate = remember(selectedDate) { dateFormatter.format(selectedDate) }
    val today = remember { LocalDate.now() }
    val dateText = if (selectedDate == today) {
        stringResource(R.string.medical_today_date, formattedDate)
    } else {
        formattedDate
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(
            text = stringResource(R.string.medical_date),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        FilledTonalButton(
            onClick = onShowDatePicker,
            icon = {
                Icon(
                    imageVector = Icons.Default.CalendarToday,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            },
            modifier = Modifier.fillMaxWidth(0.85f),
        ) {
            Text(
                text = dateText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SpermTestFieldStepper(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(0.85f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onDecrement,
                colors = ButtonDefaults.filledTonalButtonColors(),
                modifier = Modifier.size(44.dp),
            ) {
                Text(
                    text = stringResource(R.string.stepper_decrement),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onIncrement,
                colors = ButtonDefaults.filledTonalButtonColors(),
                modifier = Modifier.size(44.dp),
            ) {
                Text(
                    text = stringResource(R.string.stepper_increment),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun SpermTestSaveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = modifier.fillMaxWidth(0.85f).padding(top = 8.dp),
    ) {
        Text(
            text = stringResource(R.string.medical_save),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}
