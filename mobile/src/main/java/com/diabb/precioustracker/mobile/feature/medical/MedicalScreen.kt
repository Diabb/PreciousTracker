package com.diabb.precioustracker.mobile.feature.medical

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.history.commandMessageRes
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.SnapshotConcentrationLevel
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun MedicalRoute(onAddSpermTest: () -> Unit, viewModel: MedicalViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status)))
        }
    }

    MedicalScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onAddSpermTest = onAddSpermTest,
        onDeleteTest = viewModel::deleteSpermTest,
        onSetOverride = viewModel::setNextTestOverride,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicalScreen(
    state: MedicalUiState,
    snackbarHostState: SnackbarHostState,
    onAddSpermTest: () -> Unit,
    onDeleteTest: (Long) -> Unit,
    onSetOverride: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val zone = ZoneId.systemDefault()
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    var showOverridePicker by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                CountdownCard(
                    state = state,
                    onPickDate = { showOverridePicker = true },
                    onResetAuto = { onSetOverride(null) },
                )
            }
            if (state.tests.any { it.test.concentrationMillionPerMl != null }) {
                item {
                    ConcentrationChartCard(tests = state.tests)
                }
            }
            item {
                Button(
                    onClick = onAddSpermTest,
                    enabled = state.isConnected && !state.isBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.action_add_sperm_test))
                }
            }
            if (state.tests.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.medical_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PreciousMobileColors.OnSurfaceMuted,
                    )
                }
            } else {
                items(state.tests, key = { it.test.id }) { item ->
                    val dateLabel = dateFormatter.format(Instant.ofEpochMilli(item.test.dateEpochMs).atZone(zone).toLocalDate())
                    SpermTestCard(
                        item = item,
                        dateLabel = dateLabel,
                        canDelete = state.isConnected && !state.isBusy,
                        onDeleteClick = { pendingDeleteId = item.test.id },
                    )
                }
            }
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }

    val deleteId = pendingDeleteId
    if (deleteId != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(stringResource(R.string.medical_delete_title)) },
            text = { Text(stringResource(R.string.medical_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteId = null
                        onDeleteTest(deleteId)
                    },
                ) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (showOverridePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = state.nextTestDateEpochMs)
        DatePickerDialog(
            onDismissRequest = { showOverridePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            onSetOverride(date.atStartOfDay(zone).toInstant().toEpochMilli())
                        }
                        showOverridePicker = false
                    },
                ) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showOverridePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun CountdownCard(state: MedicalUiState, onPickDate: () -> Unit, onResetAuto: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = PreciousMobileColors.Surface,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.medical_countdown_title),
                style = MaterialTheme.typography.labelLarge,
                color = PreciousMobileColors.OnSurfaceMuted,
            )
            val label = when (val days = state.daysUntilNextTest) {
                null -> stringResource(R.string.medical_countdown_unset)
                0L -> stringResource(R.string.medical_countdown_due)
                else -> if (days < 0L) {
                    stringResource(R.string.medical_countdown_overdue, -days)
                } else {
                    stringResource(R.string.medical_countdown_remaining, days)
                }
            }
            Text(text = label, style = MaterialTheme.typography.headlineSmall, color = PreciousMobileColors.Primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPickDate, enabled = state.isConnected && !state.isBusy) {
                    Text(stringResource(R.string.medical_override_date))
                }
                if (state.hasOverride) {
                    TextButton(onClick = onResetAuto, enabled = state.isConnected && !state.isBusy) {
                        Text(stringResource(R.string.action_reset_auto))
                    }
                }
            }
        }
    }
}

@Composable
private fun ConcentrationChartCard(tests: ImmutableList<SpermTestItem>) {
    val points = tests.reversed().mapNotNull { it.test.concentrationMillionPerMl }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = PreciousMobileColors.Surface,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .padding(16.dp),
        ) {
            if (points.isEmpty()) return@Canvas
            val maxVal = maxOf(20.0, points.maxOrNull() ?: 20.0)
            val y1 = size.height * (1f - (DomainConstants.SPERM_CONTRACEPTIVE_THRESHOLD / maxVal).toFloat())
            val y15 = size.height * (1f - (DomainConstants.SPERM_NORMAL_THRESHOLD / maxVal).toFloat())
            drawLine(PreciousMobileColors.Success.copy(alpha = 0.5f), Offset(0f, y1), Offset(size.width, y1), strokeWidth = 2f)
            drawLine(PreciousMobileColors.Error.copy(alpha = 0.5f), Offset(0f, y15), Offset(size.width, y15), strokeWidth = 2f)

            val step = if (points.size > 1) size.width / (points.size - 1) else 0f
            val coords = points.mapIndexed { idx, conc ->
                val x = if (points.size > 1) idx * step else size.width / 2f
                val y = size.height * (1f - (conc / maxVal).toFloat().coerceIn(0f, 1f))
                Offset(x, y)
            }
            coords.zipWithNext().forEach { (a, b) ->
                drawLine(PreciousMobileColors.Primary, a, b, strokeWidth = 4f)
            }
            coords.forEach { center ->
                drawCircle(PreciousMobileColors.Primary, radius = 6f, center = center)
            }
        }
    }
}

@Composable
private fun SpermTestCard(item: SpermTestItem, dateLabel: String, canDelete: Boolean, onDeleteClick: () -> Unit) {
    val badge = when (item.level) {
        SnapshotConcentrationLevel.CONTRACEPTIVE -> stringResource(R.string.medical_level_contraceptive) to PreciousMobileColors.Success
        SnapshotConcentrationLevel.INTERMEDIATE -> stringResource(R.string.medical_level_intermediate) to PreciousMobileColors.Primary
        SnapshotConcentrationLevel.NORMAL -> stringResource(R.string.medical_level_normal) to PreciousMobileColors.Error
        null -> null
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = PreciousMobileColors.Surface,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text = dateLabel, style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.OnSurface)
                if (badge != null) {
                    Text(text = badge.first, style = MaterialTheme.typography.labelMedium, color = badge.second)
                }
            }
            val metrics = buildList {
                item.test.concentrationMillionPerMl?.let { add("$it M/mL") }
                item.test.mobilityPercent?.let { add("$it%") }
                item.test.abstinenceDays?.let { add("${it}d") }
            }.joinToString("  |  ")
            if (metrics.isNotEmpty()) {
                Text(text = metrics, style = MaterialTheme.typography.bodyMedium, color = PreciousMobileColors.OnSurface)
            }
            if (item.test.note.isNotBlank()) {
                Text(text = item.test.note, style = MaterialTheme.typography.bodySmall, color = PreciousMobileColors.OnSurfaceMuted)
            }
            if (canDelete) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDeleteClick) {
                        Text(text = stringResource(R.string.action_delete), color = PreciousMobileColors.Error)
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun MedicalScreenPreview() {
    PreciousMobileTheme {
        MedicalScreen(
            state = MedicalUiState(
                tests = persistentListOf(
                    SpermTestItem(
                        SnapshotSpermTest(1L, 1_766_220_000_000L, 0.4, 15, 3, "Lab follow-up"),
                        SnapshotConcentrationLevel.CONTRACEPTIVE,
                    ),
                ),
                daysUntilNextTest = 42L,
                isConnected = true,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onAddSpermTest = {},
            onDeleteTest = {},
            onSetOverride = {},
        )
    }
}
