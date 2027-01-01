package com.diabb.precioustracker.mobile.feature.medical

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.MobileContentMaxWidth
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousLoadingCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.core.designsystem.PreciousSectionLabel
import com.diabb.precioustracker.mobile.feature.common.commandMessageRes
import com.diabb.precioustracker.shared.domain.ContraceptionPhase
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotConcentrationLevel
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val COMPLIANCE_HIGHLIGHT_PERCENT = 80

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableSpermTestRow(
    item: SpermTestItem,
    dateLabel: String,
    canModify: Boolean,
    showTopLine: Boolean,
    showBottomLine: Boolean,
    onEditClick: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val palette = LocalPreciousMobilePalette.current
    val dotColor = when (item.level) {
        SnapshotConcentrationLevel.CONTRACEPTIVE -> palette.success
        SnapshotConcentrationLevel.INTERMEDIATE -> palette.primary
        SnapshotConcentrationLevel.NORMAL -> palette.error
        null -> palette.onSurfaceMuted
    }
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TimelineRail(
            dotColor = dotColor,
            showTopLine = showTopLine,
            showBottomLine = showBottomLine,
        )
        val dismissState = rememberSwipeToDismissBoxState()
        LaunchedEffect(dismissState.currentValue, canModify) {
            if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
                if (canModify) {
                    onRequestDelete()
                }
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            }
        }
        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = false,
            enableDismissFromEndToStart = canModify,
            backgroundContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.errorContainer)
                        .padding(end = 20.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        tint = palette.error,
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
            modifier = Modifier.weight(1f),
        ) {
            SpermTestCard(
                item = item,
                dateLabel = dateLabel,
                canModify = canModify,
                onEditClick = onEditClick,
                onRequestDelete = onRequestDelete,
            )
        }
    }
}

@Composable
private fun MedicalExportSummaryDialog(
    state: MedicalUiState,
    dateFormatter: DateTimeFormatter,
    zone: ZoneId,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalPreciousMobilePalette.current
    val latest = state.tests.firstOrNull()
    val summaryText = buildString {
        appendLine(stringResource(R.string.medical_export_header))
        if (latest != null) {
            val dateStr = dateFormatter.format(Instant.ofEpochMilli(latest.test.dateEpochMs).atZone(zone).toLocalDate())
            val conc = latest.test.concentrationMillionPerMl?.let { "$it M/mL" } ?: "-"
            val mob = latest.test.mobilityPercent?.let { "$it%" } ?: "-"
            val abst = latest.test.abstinenceDays?.let { "${it}d" } ?: "-"
            appendLine("$dateStr · $conc · $mob · $abst")
            latest.compliance90d?.let { c ->
                appendLine("90d: ${c.successRatePercent}% (${c.goalMetDays}/${c.trackedDays})")
            }
        }
        state.nextTestDateEpochMs?.let { nextMs ->
            val nextDate = dateFormatter.format(Instant.ofEpochMilli(nextMs).atZone(zone).toLocalDate())
            append(stringResource(R.string.medical_export_next_line, nextDate))
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.medical_export_dialog_title)) },
        text = {
            Surface(shape = RoundedCornerShape(12.dp), color = palette.surfaceHigh) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = palette.onSurface,
                    modifier = Modifier.padding(12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onCopy(summaryText) }) {
                Text(stringResource(R.string.medical_export_copy_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun CountdownCard(state: MedicalUiState, dateFormatter: DateTimeFormatter, zone: ZoneId, onPickDate: () -> Unit, onResetAuto: () -> Unit) {
    val (phaseText, phaseColor, filledDots) = when (state.phase) {
        ContraceptionPhase.INITIATION -> Triple(stringResource(R.string.medical_phase_initiation), LocalPreciousMobilePalette.current.primary, 0)
        ContraceptionPhase.PENDING_CONFIRMATION -> Triple(stringResource(R.string.medical_phase_pending), LocalPreciousMobilePalette.current.primary, 1)
        ContraceptionPhase.CONFIRMED -> Triple(stringResource(R.string.medical_phase_confirmed), LocalPreciousMobilePalette.current.success, 2)
    }
    val progress = state.daysUntilNextTest?.let { days ->
        ((DomainConstants.SPERM_CYCLE_DAYS - days).toFloat() / DomainConstants.SPERM_CYCLE_DAYS).coerceIn(0f, 1f)
    } ?: 0f
    val targetDateLabel = state.nextTestDateEpochMs?.let {
        dateFormatter.format(Instant.ofEpochMilli(it).atZone(zone).toLocalDate())
    }
    val countdownLabel = when (val days = state.daysUntilNextTest) {
        null -> stringResource(R.string.medical_countdown_unset)
        0L -> stringResource(R.string.medical_countdown_due)
        else -> if (days < 0L) {
            stringResource(R.string.medical_countdown_overdue, -days)
        } else {
            stringResource(R.string.medical_countdown_remaining, days)
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = LocalPreciousMobilePalette.current.surface,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PhaseStepperDots(filledDots = filledDots, activeColor = phaseColor)
                        Text(
                            text = phaseText,
                            style = MaterialTheme.typography.labelSmall,
                            color = phaseColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = countdownLabel,
                            style = if (state.daysUntilNextTest == null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.daysUntilNextTest == null) {
                                LocalPreciousMobilePalette.current.onSurface
                            } else {
                                LocalPreciousMobilePalette.current.primary
                            },
                            maxLines = 2,
                        )
                        if (targetDateLabel != null) {
                            Text(
                                text = "· $targetDateLabel",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
                IconButton(onClick = onPickDate, enabled = state.isConnected && !state.isBusy, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_clock),
                        contentDescription = stringResource(R.string.medical_override_date),
                        tint = if (state.isConnected && !state.isBusy) {
                            LocalPreciousMobilePalette.current.primary
                        } else {
                            LocalPreciousMobilePalette.current.onSurfaceMuted
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(4.dp).background(LocalPreciousMobilePalette.current.track, RoundedCornerShape(2.dp))) {
                if (progress > 0f) {
                    Box(modifier = Modifier.fillMaxWidth(progress).height(4.dp).background(phaseColor, RoundedCornerShape(2.dp)))
                }
            }
            if (state.hasOverride) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onResetAuto, enabled = state.isConnected && !state.isBusy) {
                        Text(stringResource(R.string.action_reset_auto))
                    }
                }
            }
        }
    }
}

@Composable
private fun PhaseStepperDots(filledDots: Int, activeColor: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(2) { index ->
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(if (index < filledDots) activeColor else LocalPreciousMobilePalette.current.track, RoundedCornerShape(4.dp)),
            )
        }
    }
}

@Composable
private fun MedicalEmptyStateCard(enabled: Boolean, onAddSpermTest: () -> Unit) {
    PreciousCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_science),
                contentDescription = null,
                tint = LocalPreciousMobilePalette.current.onSurfaceMuted,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = stringResource(R.string.medical_empty),
                style = MaterialTheme.typography.titleSmall,
                color = LocalPreciousMobilePalette.current.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.medical_empty_hint),
                style = MaterialTheme.typography.bodySmall,
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onAddSpermTest,
                enabled = enabled,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp),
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
    val ordered = remember(tests) { tests.reversed().filter { it.test.concentrationMillionPerMl != null } }
    val points = remember(ordered) { ordered.mapNotNull { it.test.concentrationMillionPerMl } }
    val latestText = points.lastOrNull()?.toString().orEmpty()
    val chartA11y = pluralStringResource(R.plurals.medical_chart_a11y, points.size, points.size, latestText)
    val locale = LocalConfiguration.current.locales[0]
    val shortDate = remember(locale) { DateTimeFormatter.ofPattern("d MMM", locale) }
    val zone = remember { ZoneId.systemDefault() }
    val textMeasurer = rememberTextMeasurer()
    val label1Style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", color = LocalPreciousMobilePalette.current.success)
    val label15Style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", color = LocalPreciousMobilePalette.current.error)
    val label1 = remember(label1Style) { textMeasurer.measure("1", style = label1Style) }
    val label15 = remember(label15Style) { textMeasurer.measure("15", style = label15Style) }
    val density = LocalDensity.current
    val rightGutterDp = with(density) { maxOf(label1.size.width, label15.size.width).toDp() } + 8.dp

    PreciousCard {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (latestText.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.medical_latest_value, latestText),
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        color = LocalPreciousMobilePalette.current.onSurface,
                        maxLines = 1,
                    )
                }
            }
            Text(
                text = stringResource(R.string.medical_who_legend),
                style = MaterialTheme.typography.labelSmall,
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                maxLines = 2,
            )
        }
        val chartPalette = LocalPreciousMobilePalette.current
        val chartSuccess = chartPalette.success
        val chartError = chartPalette.error
        val chartPrimary = chartPalette.primary
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .semantics { contentDescription = chartA11y },
        ) {
            if (points.isEmpty()) return@Canvas
            val gapPx = 8.dp.toPx()
            val gutterPx = maxOf(label1.size.width, label15.size.width) + gapPx
            val plotWidth = (size.width - gutterPx).coerceAtLeast(1f)
            val maxVal = maxOf(20.0, (points.maxOrNull() ?: 20.0) * 1.1)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
            val y1 = size.height * (1f - (DomainConstants.SPERM_CONTRACEPTIVE_THRESHOLD / maxVal).toFloat())
            val y15 = size.height * (1f - (DomainConstants.SPERM_NORMAL_THRESHOLD / maxVal).toFloat())
            drawLine(chartSuccess.copy(alpha = 0.55f), Offset(0f, y1), Offset(plotWidth, y1), strokeWidth = 2f, pathEffect = dashEffect)
            drawLine(chartError.copy(alpha = 0.55f), Offset(0f, y15), Offset(plotWidth, y15), strokeWidth = 2f, pathEffect = dashEffect)
            drawText(label1, topLeft = Offset(plotWidth + gapPx, (y1 - label1.size.height / 2f).coerceIn(0f, size.height - label1.size.height)))
            drawText(label15, topLeft = Offset(plotWidth + gapPx, (y15 - label15.size.height / 2f).coerceIn(0f, size.height - label15.size.height)))

            val step = if (points.size > 1) plotWidth / (points.size - 1) else 0f
            val coords = points.mapIndexed { idx, conc ->
                val x = if (points.size > 1) idx * step else plotWidth / 2f
                val y = size.height * (1f - (conc / maxVal).toFloat().coerceIn(0f, 1f))
                Offset(x, y)
            }
            coords.zipWithNext().forEach { (a, b) -> drawLine(chartPrimary, a, b, strokeWidth = 4f) }
            coords.forEach { center -> drawCircle(chartPrimary, radius = 6f, center = center) }
        }
        if (ordered.size >= 2) {
            Row(modifier = Modifier.fillMaxWidth().padding(end = rightGutterDp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = shortDate.format(Instant.ofEpochMilli(ordered.first().test.dateEpochMs).atZone(zone).toLocalDate()),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                )
                Text(
                    text = shortDate.format(Instant.ofEpochMilli(ordered.last().test.dateEpochMs).atZone(zone).toLocalDate()),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalPreciousMobilePalette.current.primary,
                )
            }
        }
    }
}

@Composable
private fun TimelineRail(dotColor: Color, showTopLine: Boolean, showBottomLine: Boolean) {
    Column(
        modifier = Modifier.width(16.dp).fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(18.dp)
                .background(if (showTopLine) LocalPreciousMobilePalette.current.hairline else Color.Transparent),
        )
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(dotColor, RoundedCornerShape(5.dp)),
        )
        Box(
            modifier = Modifier
                .width(2.dp)
                .weight(1f)
                .background(if (showBottomLine) LocalPreciousMobilePalette.current.hairline else Color.Transparent),
        )
    }
}

@Composable
private fun SpermTestCard(
    item: SpermTestItem,
    dateLabel: String,
    canModify: Boolean,
    onEditClick: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val badge = when (item.level) {
        SnapshotConcentrationLevel.CONTRACEPTIVE -> Triple(
            stringResource(R.string.medical_level_short_contraceptive),
            LocalPreciousMobilePalette.current.success,
            LocalPreciousMobilePalette.current.successContainer,
        )
        SnapshotConcentrationLevel.INTERMEDIATE -> Triple(
            stringResource(R.string.medical_level_short_intermediate),
            LocalPreciousMobilePalette.current.primary,
            LocalPreciousMobilePalette.current.primaryContainer,
        )
        SnapshotConcentrationLevel.NORMAL -> Triple(
            stringResource(R.string.medical_level_short_normal),
            LocalPreciousMobilePalette.current.error,
            LocalPreciousMobilePalette.current.errorContainer,
        )
        null -> null
    }
    val concValue = item.test.concentrationMillionPerMl?.let { "$it M/mL" } ?: "-"
    val mobilityValue = item.test.mobilityPercent?.let { "$it%" } ?: "-"
    val abstinenceValue = item.test.abstinenceDays?.let { stringResource(R.string.medical_abstinence_short, it) } ?: "-"
    val concColor = badge?.second ?: LocalPreciousMobilePalette.current.onSurface

    val deleteLabel = stringResource(R.string.action_delete)
    Surface(
        onClick = onEditClick,
        enabled = canModify,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (canModify) {
                    Modifier.semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(deleteLabel) {
                                onRequestDelete()
                                true
                            },
                        )
                    }
                } else {
                    Modifier
                },
            ),
        shape = RoundedCornerShape(20.dp),
        color = LocalPreciousMobilePalette.current.surface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = LocalPreciousMobilePalette.current.onSurface,
                )
                if (badge != null) {
                    Text(
                        text = badge.first,
                        style = MaterialTheme.typography.labelSmall,
                        color = badge.second,
                        modifier = Modifier
                            .background(badge.third, RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (canModify) {
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = deleteLabel,
                            tint = LocalPreciousMobilePalette.current.onSurfaceMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricColumn(stringResource(R.string.medical_conc_short), concValue, concColor, Modifier.weight(1f))
                MetricColumn(stringResource(R.string.medical_mobility_short), mobilityValue, LocalPreciousMobilePalette.current.onSurface, Modifier.weight(1f))
                MetricColumn(
                    stringResource(R.string.medical_abstinence_column),
                    abstinenceValue,
                    LocalPreciousMobilePalette.current.onSurface,
                    Modifier.weight(1f),
                )
            }
            val compliance = item.compliance90d
            if (compliance != null) {
                val complianceColor = if (compliance.successRatePercent >= COMPLIANCE_HIGHLIGHT_PERCENT) {
                    LocalPreciousMobilePalette.current.success
                } else {
                    LocalPreciousMobilePalette.current.primary
                }
                val ratio = (compliance.successRatePercent / 100f).coerceIn(0f, 1f)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LocalPreciousMobilePalette.current.surfaceHigh,
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.medical_prior_90d_compliance,
                                compliance.successRatePercent,
                                DurationFormat.formatCompact(compliance.averageDailyMillis),
                                compliance.trackedDays,
                                compliance.windowDays,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalPreciousMobilePalette.current.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(modifier = Modifier.fillMaxWidth().height(4.dp).background(LocalPreciousMobilePalette.current.track, RoundedCornerShape(2.dp))) {
                            if (ratio > 0f) {
                                Box(modifier = Modifier.fillMaxWidth(ratio).height(4.dp).background(complianceColor, RoundedCornerShape(2.dp)))
                            }
                        }
                    }
                }
            }
            if (item.test.note.isNotBlank()) {
                Text(
                    text = item.test.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun MetricColumn(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = LocalPreciousMobilePalette.current.onSurfaceMuted, maxLines = 1)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
        )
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
