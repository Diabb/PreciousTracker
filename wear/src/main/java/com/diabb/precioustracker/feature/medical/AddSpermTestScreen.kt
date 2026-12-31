package com.diabb.precioustracker.feature.medical

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.DatePicker
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.material3.touchTargetAwareSize
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousPickerScaffold
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private const val DEFAULT_CONCENTRATION = 0.5
private const val CONCENTRATION_FINE_LIMIT = 2.0
private const val CONCENTRATION_MEDIUM_LIMIT = 10.0
private const val CONCENTRATION_FINE_STEP = 0.1
private const val CONCENTRATION_MEDIUM_STEP = 0.5
private const val CONCENTRATION_COARSE_STEP = 1.0
private const val CONCENTRATION_MAX = 150.0
private const val CONCENTRATION_ROUND_FACTOR = 10.0
private const val MOBILITY_FINE_LIMIT = 10
private const val MOBILITY_FINE_STEP = 1
private const val MOBILITY_COARSE_STEP = 5
private const val MOBILITY_MAX = 100
private const val ABSTINENCE_MAX = 30

internal fun stepConcentration(current: Double, increment: Boolean): Double {
    val step = if (increment) {
        when {
            current < CONCENTRATION_FINE_LIMIT -> CONCENTRATION_FINE_STEP
            current < CONCENTRATION_MEDIUM_LIMIT -> CONCENTRATION_MEDIUM_STEP
            else -> CONCENTRATION_COARSE_STEP
        }
    } else {
        when {
            current <= CONCENTRATION_FINE_LIMIT -> CONCENTRATION_FINE_STEP
            current <= CONCENTRATION_MEDIUM_LIMIT -> CONCENTRATION_MEDIUM_STEP
            else -> CONCENTRATION_COARSE_STEP
        }
    }
    val raw = if (increment) current + step else current - step
    return ((raw * CONCENTRATION_ROUND_FACTOR).roundToInt() / CONCENTRATION_ROUND_FACTOR)
        .coerceIn(0.0, CONCENTRATION_MAX)
}

internal fun stepMobility(current: Int?, increment: Boolean): Int? = if (increment) {
    when {
        current == null -> 0
        current < MOBILITY_FINE_LIMIT -> (current + MOBILITY_FINE_STEP).coerceAtMost(MOBILITY_MAX)
        else -> (current + MOBILITY_COARSE_STEP).coerceAtMost(MOBILITY_MAX)
    }
} else {
    when {
        current == null || current <= 0 -> null
        current <= MOBILITY_FINE_LIMIT -> (current - MOBILITY_FINE_STEP).coerceAtLeast(0)
        else -> (current - MOBILITY_COARSE_STEP).coerceAtLeast(0)
    }
}

@Composable
fun AddSpermTestRoute(onFinished: () -> Unit, editTestId: Long? = null, viewModel: MedicalViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val today = remember(viewModel) { viewModel.currentDate() }
    val existing = remember(editTestId, uiState.tests) {
        if (editTestId != null) uiState.tests.firstOrNull { it.id == editTestId } else null
    }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                MedicalEvent.Saved -> onFinished()
            }
        }
    }

    key(existing?.id) {
        AddSpermTestScreen(
            today = today,
            isSaving = isSaving,
            isEditing = editTestId != null,
            initialDate = existing?.date?.atZone(uiState.zoneId)?.toLocalDate() ?: today,
            initialConcentration = existing?.concentrationMillionPerMl,
            initialMobility = existing?.mobilityPercent,
            initialAbstinenceDays = existing?.abstinenceDays,
            onSave = { date, concentration, mobility, abstinenceDays ->
                if (!isSaving) {
                    isSaving = true
                    if (editTestId != null) {
                        viewModel.onAction(MedicalAction.UpdateTest(editTestId, date, concentration, mobility, abstinenceDays))
                    } else {
                        viewModel.onAction(MedicalAction.AddTest(date, concentration, mobility, abstinenceDays))
                    }
                }
            },
        )
    }
}

@Composable
fun AddSpermTestScreen(
    today: LocalDate,
    onSave: (LocalDate, Double, Int?, Int?) -> Unit,
    modifier: Modifier = Modifier,
    isSaving: Boolean = false,
    isEditing: Boolean = false,
    initialDate: LocalDate = today,
    initialConcentration: Double? = null,
    initialMobility: Int? = null,
    initialAbstinenceDays: Int? = null,
) {
    val haptic = LocalHapticFeedback.current
    var date by remember { mutableStateOf(initialDate) }
    var concentration by remember { mutableStateOf(initialConcentration) }
    var mobility by remember { mutableStateOf(initialMobility) }
    var abstinenceDays by remember { mutableStateOf(initialAbstinenceDays) }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        PreciousPickerScaffold(
            label = stringResource(R.string.medical_date_label),
            onDismiss = { showDatePicker = false },
            modifier = modifier,
        ) {
            DatePicker(
                initialDate = date,
                maxValidDate = today,
                onDatePicked = { picked ->
                    date = picked
                    showDatePicker = false
                },
            )
        }
        return
    }

    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val locale = LocalConfiguration.current.locales[0]
    val dateFormatter = remember(locale) { DateTimeFormatter.ofPattern("d MMM yyyy", locale) }

    ScreenScaffold(
        scrollState = columnState,
        modifier = modifier,
        scrollIndicator = {
            if (!LocalScrollCaptureInProgress.current) {
                ScrollIndicator(state = columnState)
            }
        },
        edgeButton = {
            EdgeButton(
                onClick = {
                    val value = concentration ?: return@EdgeButton
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSave(date, value, mobility, abstinenceDays)
                },
                enabled = !isSaving && concentration != null,
                buttonSize = EdgeButtonSize.Small,
                modifier = Modifier.scrollable(
                    columnState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_save),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = contentPadding,
        ) {
            item(key = "add_test_header", contentType = "header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(if (isEditing) R.string.medical_edit_title else R.string.medical_add),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            item(key = "add_test_date", contentType = "date") {
                FilledTonalButton(
                    onClick = { showDatePicker = true },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_calendar),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    secondaryLabel = {
                        Text(text = stringResource(R.string.medical_date_label))
                    },
                ) {
                    Text(text = date.format(dateFormatter))
                }
            }

            item(key = "add_test_concentration", contentType = "stepper") {
                val label = stringResource(R.string.medical_concentration_label)
                val concentrationValue = concentration
                ValueStepperRow(
                    label = label,
                    valueText = concentrationValue?.let { String.format(locale, "%.1f", it) }
                        ?: stringResource(R.string.medical_abstinence_unset),
                    canDecrement = concentrationValue != null,
                    canIncrement = (concentrationValue ?: -1.0) < CONCENTRATION_MAX,
                    onDecrement = {
                        concentration = when {
                            concentrationValue == null || concentrationValue <= 0.0 -> null
                            else -> stepConcentration(concentrationValue, increment = false)
                        }
                    },
                    onIncrement = {
                        concentration = if (concentrationValue == null) {
                            DEFAULT_CONCENTRATION
                        } else {
                            stepConcentration(concentrationValue, increment = true)
                        }
                    },
                )
            }

            item(key = "add_test_mobility", contentType = "stepper") {
                val label = stringResource(R.string.medical_mobility_label)
                val valueText = mobility?.let { "$it%" } ?: stringResource(R.string.medical_abstinence_unset)
                ValueStepperRow(
                    label = label,
                    valueText = valueText,
                    canDecrement = mobility != null,
                    canIncrement = (mobility ?: -1) < MOBILITY_MAX,
                    onDecrement = { mobility = stepMobility(mobility, increment = false) },
                    onIncrement = { mobility = stepMobility(mobility, increment = true) },
                )
            }

            item(key = "add_test_abstinence", contentType = "stepper") {
                AbstinenceStepperRow(
                    abstinenceDays = abstinenceDays,
                    onValueChange = { abstinenceDays = it },
                )
            }
        }
    }
}

@Composable
private fun AbstinenceStepperRow(abstinenceDays: Int?, onValueChange: (Int?) -> Unit) {
    val label = stringResource(R.string.medical_abstinence_label)
    val valueText = abstinenceDays?.let {
        stringResource(R.string.medical_abstinence_days_short, it)
    } ?: stringResource(R.string.medical_abstinence_unset)
    ValueStepperRow(
        label = label,
        valueText = valueText,
        canDecrement = abstinenceDays != null,
        canIncrement = (abstinenceDays ?: 0) < ABSTINENCE_MAX,
        onDecrement = {
            onValueChange(
                when {
                    abstinenceDays == null || abstinenceDays <= 1 -> null
                    else -> abstinenceDays - 1
                },
            )
        },
        onIncrement = {
            onValueChange(((abstinenceDays ?: 0) + 1).coerceAtMost(ABSTINENCE_MAX))
        },
    )
}

@Composable
private fun ValueStepperRow(label: String, valueText: String, canDecrement: Boolean, canIncrement: Boolean, onDecrement: () -> Unit, onIncrement: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val a11yDec = stringResource(R.string.a11y_decrease_value, label)
    val a11yInc = stringResource(R.string.a11y_increase_value, label)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            FilledTonalIconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onDecrement()
                },
                enabled = canDecrement,
                modifier = Modifier
                    .touchTargetAwareSize(IconButtonDefaults.SmallButtonSize)
                    .semantics { contentDescription = a11yDec },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_remove),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FilledTonalIconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onIncrement()
                },
                enabled = canIncrement,
                modifier = Modifier
                    .touchTargetAwareSize(IconButtonDefaults.SmallButtonSize)
                    .semantics { contentDescription = a11yInc },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@WearPreviewDevices
@Composable
private fun AddSpermTestScreenPreview() {
    PreciousTheme {
        AddSpermTestScreen(
            today = LocalDate.of(2026, 11, 28),
            onSave = { _, _, _, _ -> },
        )
    }
}
