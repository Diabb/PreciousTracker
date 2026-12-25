package com.diabb.precioustracker.mobile.feature.medical

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.history.commandMessageRes
import com.diabb.precioustracker.shared.domain.ContraceptionPhase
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
fun MedicalRoute(
    onAddSpermTest: () -> Unit,
    onEditSpermTest: (Long) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    viewModel: MedicalViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current

    LaunchedEffect(viewModel, state.isCompanionMode) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status, state.isCompanionMode)))
        }
    }

    MedicalScreen(
        state = state,
        onAddSpermTest = onAddSpermTest,
        onEditSpermTest = onEditSpermTest,
        onDeleteTest = viewModel::deleteSpermTest,
        onSetOverride = viewModel::setNextTestOverride,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicalScreen(
    state: MedicalUiState,
    onAddSpermTest: () -> Unit,
    onDeleteTest: (Long) -> Unit,
    onSetOverride: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    onEditSpermTest: (Long) -> Unit = {},
) {
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val zone = ZoneId.systemDefault()
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    var showOverridePicker by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "medical_header", contentType = "header") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_science),
                        contentDescription = null,
                        tint = PreciousMobileColors.Success,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = stringResource(R.string.nav_medical),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PreciousMobileColors.OnSurface,
                    )
                }
            }
            item(key = "medical_countdown", contentType = "countdown") {
                CountdownCard(state = state, onPickDate = { showOverridePicker = true }, onResetAuto = { onSetOverride(null) })
            }
            if (state.tests.any { it.test.concentrationMillionPerMl != null }) {
                item(key = "medical_chart", contentType = "chart") { ConcentrationChartCard(tests = state.tests) }
            }
            if (state.tests.isEmpty()) {
                item(key = "medical_empty", contentType = "empty") {
                    MedicalEmptyStateCard(
                        enabled = state.isConnected && !state.isBusy,
                        onAddSpermTest = onAddSpermTest,
                    )
                }
            } else {
                items(state.tests, key = { it.test.id }, contentType = { "test_card" }) { item ->
                    val dateLabel = dateFormatter.format(Instant.ofEpochMilli(item.test.dateEpochMs).atZone(zone).toLocalDate())
                    SpermTestCard(
                        item = item,
                        dateLabel = dateLabel,
                        canModify = state.isConnected && !state.isBusy,
                        onEditClick = { onEditSpermTest(item.test.id) },
                        onDeleteClick = { pendingDeleteId = item.test.id },
                    )
                }
            }
        }
        if (state.tests.isNotEmpty() && state.isConnected && !state.isBusy) {
            FloatingActionButton(
                onClick = onAddSpermTest,
                containerColor = PreciousMobileColors.Primary,
                contentColor = PreciousMobileColors.OnPrimary,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                    Text(stringResource(R.string.medical_new_test_fab))
                }
            }
        }
    }

    val deleteId = pendingDeleteId
    if (deleteId != null) {
        val deleteBodyRes = if (state.isCompanionMode) R.string.medical_delete_body else R.string.medical_delete_body_local
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(stringResource(R.string.medical_delete_title)) },
            text = { Text(stringResource(deleteBodyRes)) },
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
    val (phaseText, phaseColor, phaseBg) = when (state.phase) {
        ContraceptionPhase.INITIATION -> Triple(
            stringResource(R.string.medical_phase_initiation),
            PreciousMobileColors.Primary,
            PreciousMobileColors.AmberContainer,
        )
        ContraceptionPhase.PENDING_CONFIRMATION -> Triple(
            stringResource(R.string.medical_phase_pending),
            PreciousMobileColors.Primary,
            PreciousMobileColors.AmberContainer,
        )
        ContraceptionPhase.CONFIRMED -> Triple(
            stringResource(R.string.medical_phase_confirmed),
            PreciousMobileColors.Success,
            PreciousMobileColors.SageContainer,
        )
    }
    val progress = state.daysUntilNextTest?.let { days ->
        ((DomainConstants.SPERM_CYCLE_DAYS - days).toFloat() / DomainConstants.SPERM_CYCLE_DAYS).coerceIn(0f, 1f)
    } ?: 0f

    PreciousCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.medical_countdown_title), style = MaterialTheme.typography.labelLarge, color = PreciousMobileColors.OnSurfaceMuted)
            Text(
                text = phaseText,
                style = MaterialTheme.typography.labelSmall,
                color = phaseColor,
                modifier = Modifier
                    .background(phaseBg, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        val label = when (val days = state.daysUntilNextTest) {
            null -> stringResource(R.string.medical_countdown_unset)
            0L -> stringResource(R.string.medical_countdown_due)
            else -> if (days < 0L) {
                stringResource(R.string.medical_countdown_overdue, -days)
            } else {
                stringResource(R.string.medical_countdown_remaining, days)
            }
        }
        val headlineStyle = if (state.daysUntilNextTest == null) {
            MaterialTheme.typography.titleMedium
        } else {
            MaterialTheme.typography.headlineSmall
        }
        val headlineColor = if (state.daysUntilNextTest == null) {
            PreciousMobileColors.OnSurface
        } else {
            PreciousMobileColors.Primary
        }
        Text(text = label, style = headlineStyle, color = headlineColor)
        Box(modifier = Modifier.fillMaxWidth().height(6.dp).background(PreciousMobileColors.Track, RoundedCornerShape(3.dp))) {
            if (progress > 0f) {
                Box(modifier = Modifier.fillMaxWidth(progress).height(6.dp).background(phaseColor, RoundedCornerShape(3.dp)))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPickDate, enabled = state.isConnected && !state.isBusy, shape = RoundedCornerShape(12.dp)) {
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

@Composable
private fun MedicalEmptyStateCard(enabled: Boolean, onAddSpermTest: () -> Unit) {
    PreciousCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_science),
                contentDescription = null,
                tint = PreciousMobileColors.OnSurfaceMuted,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = stringResource(R.string.medical_empty),
                style = MaterialTheme.typography.titleSmall,
                color = PreciousMobileColors.OnSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.medical_empty_hint),
                style = MaterialTheme.typography.bodySmall,
                color = PreciousMobileColors.OnSurfaceMuted,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onAddSpermTest,
                enabled = enabled,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(48.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_add_sperm_test))
            }
        }
    }
}

@Composable
private fun ConcentrationChartCard(tests: ImmutableList<SpermTestItem>) {
    val points = tests.reversed().mapNotNull { it.test.concentrationMillionPerMl }
    val latestText = points.lastOrNull()?.toString().orEmpty()
    val chartA11y = pluralStringResource(R.plurals.medical_chart_a11y, points.size, points.size, latestText)
    PreciousCard {
        Text(stringResource(R.string.medical_who_legend), style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .semantics { contentDescription = chartA11y },
        ) {
            if (points.isEmpty()) return@Canvas
            val maxVal = maxOf(20.0, points.maxOrNull() ?: 20.0)
            val y1 = size.height * (1f - (DomainConstants.SPERM_CONTRACEPTIVE_THRESHOLD / maxVal).toFloat())
            val y15 = size.height * (1f - (DomainConstants.SPERM_NORMAL_THRESHOLD / maxVal).toFloat())
            drawLine(PreciousMobileColors.Success.copy(alpha = 0.55f), Offset(0f, y1), Offset(size.width, y1), strokeWidth = 2f)
            drawLine(PreciousMobileColors.Error.copy(alpha = 0.55f), Offset(0f, y15), Offset(size.width, y15), strokeWidth = 2f)

            val step = if (points.size > 1) size.width / (points.size - 1) else 0f
            val coords = points.mapIndexed { idx, conc ->
                val x = if (points.size > 1) idx * step else size.width / 2f
                val y = size.height * (1f - (conc / maxVal).toFloat().coerceIn(0f, 1f))
                Offset(x, y)
            }
            coords.zipWithNext().forEach { (a, b) -> drawLine(PreciousMobileColors.Primary, a, b, strokeWidth = 4f) }
            coords.forEach { center -> drawCircle(PreciousMobileColors.Primary, radius = 6f, center = center) }
        }
    }
}

@Composable
private fun SpermTestCard(item: SpermTestItem, dateLabel: String, canModify: Boolean, onEditClick: () -> Unit, onDeleteClick: () -> Unit) {
    val badge = when (item.level) {
        SnapshotConcentrationLevel.CONTRACEPTIVE -> Triple(
            stringResource(R.string.medical_level_contraceptive),
            PreciousMobileColors.Success,
            PreciousMobileColors.SageContainer,
        )
        SnapshotConcentrationLevel.INTERMEDIATE -> Triple(
            stringResource(R.string.medical_level_intermediate),
            PreciousMobileColors.Primary,
            PreciousMobileColors.AmberContainer,
        )
        SnapshotConcentrationLevel.NORMAL -> Triple(
            stringResource(R.string.medical_level_normal),
            PreciousMobileColors.Error,
            PreciousMobileColors.CrimsonContainer,
        )
        null -> null
    }

    PreciousCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = dateLabel, style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.OnSurface)
            if (badge != null) {
                Text(
                    text = badge.first,
                    style = MaterialTheme.typography.labelSmall,
                    color = badge.second,
                    modifier = Modifier
                        .background(badge.third, RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        val metrics = buildList {
            item.test.concentrationMillionPerMl?.let { add("$it M/mL") }
            item.test.mobilityPercent?.let { add("$it%") }
            item.test.abstinenceDays?.let { add(stringResource(R.string.medical_abstinence_short, it)) }
        }.joinToString("  |  ")
        if (metrics.isNotEmpty()) {
            Text(text = metrics, style = MaterialTheme.typography.bodyMedium, color = PreciousMobileColors.OnSurface)
        }
        if (item.test.note.isNotBlank()) {
            Text(text = item.test.note, style = MaterialTheme.typography.bodySmall, color = PreciousMobileColors.OnSurfaceMuted)
        }
        if (canModify) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onEditClick) {
                    Text(text = stringResource(R.string.action_edit), color = PreciousMobileColors.Primary)
                }
                TextButton(onClick = onDeleteClick) {
                    Text(text = stringResource(R.string.action_delete), color = PreciousMobileColors.Error)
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
            onAddSpermTest = {},
            onDeleteTest = {},
            onSetOverride = {},
        )
    }
}
