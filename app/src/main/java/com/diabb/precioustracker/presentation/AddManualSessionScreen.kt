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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Today
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.DatePicker
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimePickerType
import com.diabb.precioustracker.R
import com.diabb.precioustracker.domain.usecase.AddManualSessionUseCase
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Écran d'ajout manuel de session : Guide l'utilisateur pas à pas.
 */
@Composable
fun AddManualSessionScreen(
    viewModel: HistoryViewModel,
    onDone: () -> Unit,
) {
    val nowInstant by viewModel.now.collectAsState()
    val today = nowInstant.atZone(ZoneId.systemDefault()).toLocalDate()

    var day by remember { mutableStateOf(value = today) }
    var step by remember { mutableIntStateOf(value = 0) } // 0: Jour, 1: Début, 2: Fin, 3: Erreur
    var showDatePicker by remember { mutableStateOf(false) }
    var startTime by remember { mutableStateOf(value = LocalTime.of(8, 0)) }
    var endTime by remember { mutableStateOf(value = LocalTime.of(9, 0)) }
    var errorType by remember { mutableStateOf<AddManualSessionUseCase.Result?>(value = null) }
    val scope = rememberCoroutineScope()

    if (showDatePicker) {
        DatePicker(
            initialDate = today,
            onDatePicked = { date ->
                val safeDate = if (date.isAfter(today)) today else date
                day = safeDate
                showDatePicker = false
                step = 1
            },
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (step) {
            0 -> StepSelectDay(
                today = today,
                onDaySelected = {
                    day = it
                    step = 1
                },
                onShowDatePicker = { showDatePicker = true },
            )
            1 -> StepSelectTime(
                title = stringResource(R.string.manual_step_start),
                currentStep = 1,
                initialTime = startTime,
                onTimePicked = {
                    startTime = it
                    endTime = it.plusHours(1)
                    step = 2
                },
            )
            2 -> StepSelectTime(
                title = stringResource(R.string.manual_step_end),
                currentStep = 2,
                initialTime = endTime,
                onTimePicked = { pickedEndTime ->
                    endTime = pickedEndTime
                    val zone = ZoneId.systemDefault()
                    val startInstant = day.atTime(startTime).atZone(zone).toInstant()
                    val endInstant = day.atTime(endTime).atZone(zone).toInstant()

                    scope.launch {
                        val result = viewModel.addManualSession(startInstant, endInstant)
                        if (result is AddManualSessionUseCase.Result.Success) {
                            onDone()
                        } else {
                            errorType = result
                            step = 3
                        }
                    }
                },
            )
            3 -> StepError(
                errorType = errorType,
                onRetry = { step = 0 },
            )
        }
    }
}

@Composable
private fun WizardStepIndicator(
    currentStep: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0..2) {
            val isActive = i == currentStep
            Box(
                modifier = Modifier
                    .size(width = if (isActive) 16.dp else 8.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                        },
                    ),
            )
            if (i < 2) {
                Spacer(modifier = Modifier.width(4.dp))
            }
        }
    }
}

@Composable
private fun StepSelectDay(
    today: LocalDate,
    onDaySelected: (LocalDate) -> Unit,
    onShowDatePicker: () -> Unit,
) {
    val scrollState = rememberScalingLazyListState()
    ScreenScaffold(scrollState = scrollState) { padding ->
        ScalingLazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize().padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
        item {
            ListHeader {
                Text(
                    text = stringResource(R.string.manual_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        item {
            WizardStepIndicator(currentStep = 0)
        }
        item {
            Text(
                text = stringResource(R.string.manual_step_day),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        item {
            Button(
                onClick = { onDaySelected(today) },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Today,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                modifier = Modifier.fillMaxWidth(0.85f),
            ) {
                Text(
                    text = stringResource(R.string.history_today),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        item {
            FilledTonalButton(
                onClick = { onDaySelected(today.minusDays(1)) },
                icon = {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                modifier = Modifier.fillMaxWidth(0.85f),
            ) {
                Text(
                    text = stringResource(R.string.history_yesterday),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        item {
            FilledTonalButton(
                onClick = { onDaySelected(today.minusDays(2)) },
                icon = {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                modifier = Modifier.fillMaxWidth(0.85f),
            ) {
                Text(
                    text = stringResource(R.string.manual_day_before_yesterday),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        item {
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
                    text = stringResource(R.string.manual_other_day),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
    }
}

@Composable
private fun StepSelectTime(
    title: String,
    currentStep: Int,
    initialTime: LocalTime,
    onTimePicked: (LocalTime) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        WizardStepIndicator(currentStep = currentStep)
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
        )
        TimePicker(
            initialTime = initialTime,
            onTimePicked = onTimePicked,
            timePickerType = TimePickerType.HoursMinutes24H,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StepError(
    errorType: AddManualSessionUseCase.Result?,
    onRetry: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(errorType) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Error,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(32.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        val errorMsg = when (errorType) {
            is AddManualSessionUseCase.Result.Overlap -> stringResource(R.string.manual_error_overlap)
            is AddManualSessionUseCase.Result.FutureEnd -> stringResource(R.string.manual_error_future)
            is AddManualSessionUseCase.Result.InvalidRange -> stringResource(R.string.manual_error_range)
            else -> stringResource(R.string.manual_error_generic)
        }
        Text(
            text = errorMsg,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth(0.6f),
        ) {
            Text(
                text = stringResource(R.string.manual_retry),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
}
