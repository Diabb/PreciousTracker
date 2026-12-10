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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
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
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private const val DEFAULT_CONCENTRATION = 0.5
private const val CONCENTRATION_STEP = 0.1
private const val CONCENTRATION_MAX = 150.0
private const val CONCENTRATION_ROUND_FACTOR = 10.0
private const val DEFAULT_MOBILITY = 10
private const val MOBILITY_STEP = 5
private const val MOBILITY_MAX = 100
private const val ABSTINENCE_MAX = 30

@Composable
fun AddSpermTestRoute(onFinished: () -> Unit, viewModel: MedicalViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AddSpermTestScreen(
        today = uiState.today,
        onSave = { date, concentration, mobility, abstinenceDays ->
            viewModel.onAction(MedicalAction.AddTest(date, concentration, mobility, abstinenceDays))
            onFinished()
        },
    )
}

@Composable
fun AddSpermTestScreen(today: LocalDate, onSave: (LocalDate, Double, Int, Int?) -> Unit, modifier: Modifier = Modifier) {
    var date by remember { mutableStateOf(today) }
    var concentration by remember { mutableDoubleStateOf(DEFAULT_CONCENTRATION) }
    var mobility by remember { mutableIntStateOf(DEFAULT_MOBILITY) }
    var abstinenceDays by remember { mutableStateOf<Int?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        DatePicker(
            initialDate = date,
            maxValidDate = today,
            onDatePicked = { picked ->
                date = picked
                showDatePicker = false
            },
            modifier = modifier,
        )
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
                onClick = { onSave(date, concentration, mobility, abstinenceDays) },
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
            item(key = "add_test_header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(R.string.medical_add),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            item(key = "add_test_date") {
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

            item(key = "add_test_concentration") {
                val label = stringResource(R.string.medical_concentration_label)
                ValueStepperRow(
                    label = label,
                    valueText = String.format(locale, "%.1f", concentration),
                    onDecrement = {
                        concentration = ((concentration - CONCENTRATION_STEP) * CONCENTRATION_ROUND_FACTOR)
                            .roundToInt() / CONCENTRATION_ROUND_FACTOR
                        if (concentration < 0.0) concentration = 0.0
                    },
                    onIncrement = {
                        concentration = ((concentration + CONCENTRATION_STEP) * CONCENTRATION_ROUND_FACTOR)
                            .roundToInt() / CONCENTRATION_ROUND_FACTOR
                        if (concentration > CONCENTRATION_MAX) concentration = CONCENTRATION_MAX
                    },
                )
            }

            item(key = "add_test_mobility") {
                val label = stringResource(R.string.medical_mobility_label)
                ValueStepperRow(
                    label = label,
                    valueText = "$mobility%",
                    onDecrement = { mobility = (mobility - MOBILITY_STEP).coerceAtLeast(0) },
                    onIncrement = { mobility = (mobility + MOBILITY_STEP).coerceAtMost(MOBILITY_MAX) },
                )
            }

            item(key = "add_test_abstinence") {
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
private fun ValueStepperRow(label: String, valueText: String, onDecrement: () -> Unit, onIncrement: () -> Unit) {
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
                onClick = onDecrement,
                modifier = Modifier
                    .size(36.dp)
                    .semantics { contentDescription = a11yDec },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_remove),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FilledTonalIconButton(
                onClick = onIncrement,
                modifier = Modifier
                    .size(36.dp)
                    .semantics { contentDescription = a11yInc },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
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
