package com.diabb.precioustracker.mobile.feature.medical

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.MobileContentMaxWidth
import com.diabb.precioustracker.mobile.core.designsystem.PreciousLoadingCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.core.designsystem.PreciousSectionLabel
import com.diabb.precioustracker.mobile.feature.common.commandMessageRes
import com.diabb.precioustracker.shared.domain.SnapshotConcentrationLevel
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal const val COMPLIANCE_HIGHLIGHT_PERCENT = 80

@Composable
fun MedicalRoute(
    onAddSpermTest: () -> Unit,
    onEditSpermTest: (Long) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    viewModel: MedicalViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val latestIsCompanion by rememberUpdatedState(state.isCompanionMode)

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.refresh()
    }

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status, latestIsCompanion)))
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
    val locale = LocalConfiguration.current.locales[0]
    val dateFormatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val zone = ZoneId.systemDefault()
    var pendingDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showOverridePicker by rememberSaveable { mutableStateOf(false) }
    var showExportDialog by rememberSaveable { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = MobileContentMaxWidth)
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "medical_header", contentType = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_science),
                        contentDescription = null,
                        tint = LocalPreciousMobilePalette.current.success,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = stringResource(R.string.nav_medical),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = LocalPreciousMobilePalette.current.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.tests.isNotEmpty()) {
                        TextButton(onClick = { showExportDialog = true }) {
                            Text(
                                text = stringResource(R.string.medical_export_summary_action),
                                color = LocalPreciousMobilePalette.current.primary,
                            )
                        }
                    }
                }
            }
            if (!state.isLoaded) {
                item(key = "medical_loading", contentType = "loading") {
                    PreciousLoadingCard(text = stringResource(R.string.data_loading))
                }
            } else {
                item(key = "medical_countdown", contentType = "countdown") {
                    CountdownCard(
                        state = state,
                        dateFormatter = dateFormatter,
                        zone = zone,
                        onPickDate = { showOverridePicker = true },
                        onResetAuto = { onSetOverride(null) },
                    )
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
                    item(key = "medical_timeline_label", contentType = "section_label") {
                        PreciousSectionLabel(
                            text = stringResource(R.string.medical_timeline_section),
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                        )
                    }
                    itemsIndexed(state.tests, key = { _, item -> item.test.id }, contentType = { _, _ -> "test_card" }) { index, item ->
                        val dateLabel = dateFormatter.format(Instant.ofEpochMilli(item.test.dateEpochMs).atZone(zone).toLocalDate())
                        val canModify = state.isConnected && !state.isBusy
                        SwipeableSpermTestRow(
                            item = item,
                            dateLabel = dateLabel,
                            canModify = canModify,
                            showTopLine = index > 0,
                            showBottomLine = index < state.tests.lastIndex,
                            onEditClick = { onEditSpermTest(item.test.id) },
                            onRequestDelete = { pendingDeleteId = item.test.id },
                        )
                    }
                }
            }
        }
        if (state.tests.isNotEmpty() && state.isConnected && !state.isBusy) {
            FloatingActionButton(
                onClick = onAddSpermTest,
                containerColor = LocalPreciousMobilePalette.current.primary,
                contentColor = LocalPreciousMobilePalette.current.onPrimary,
                shape = RoundedCornerShape(999.dp),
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
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onDeleteTest(deleteId)
                    },
                ) { Text(stringResource(R.string.action_confirm), color = LocalPreciousMobilePalette.current.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (showExportDialog) {
        MedicalExportSummaryDialog(
            state = state,
            dateFormatter = dateFormatter,
            zone = zone,
            onCopy = { summaryText ->
                clipboard.setText(AnnotatedString(summaryText))
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                showExportDialog = false
            },
            onDismiss = { showExportDialog = false },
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
