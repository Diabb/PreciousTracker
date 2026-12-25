@file:Suppress("MatchingDeclarationName")

package com.diabb.precioustracker.mobile.feature.history

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotSegmentSummary
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun AddSessionRoute(
    initialEpochDay: Long?,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current

    LaunchedEffect(viewModel, state.isCompanionMode) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status, state.isCompanionMode)))
        }
    }

    SessionRangeEditorScreen(
        title = stringResource(R.string.history_edit_day_title),
        initialDate = initialEpochDay?.let(LocalDate::ofEpochDay) ?: LocalDate.now(),
        isEnabled = state.isConnected && !state.isBusy,
        onBack = onBack,
        onSave = { startMs, endMs -> viewModel.addManualSession(startMs, endMs, onSaved = onBack) },
        initialRemoval = false,
        dailySummaries = state.dailySummaries,
        goalHours = state.goalHours,
        hasOverlap = viewModel::hasLocalOverlap,
        onRemoveSave = { startMs, endMs, epochDay -> viewModel.removeWearTime(startMs, endMs, epochDay, onSaved = onBack) },
    )
}

@Composable
fun RemoveWearTimeRoute(
    epochDay: Long,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current

    LaunchedEffect(viewModel, state.isCompanionMode) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status, state.isCompanionMode)))
        }
    }

    SessionRangeEditorScreen(
        title = stringResource(R.string.history_edit_day_title),
        initialDate = LocalDate.ofEpochDay(epochDay),
        isEnabled = state.isConnected && !state.isBusy,
        onBack = onBack,
        onSave = { startMs, endMs -> viewModel.addManualSession(startMs, endMs, onSaved = onBack) },
        initialRemoval = true,
        dailySummaries = state.dailySummaries,
        goalHours = state.goalHours,
        hasOverlap = viewModel::hasLocalOverlap,
        onRemoveSave = { startMs, endMs, targetDay -> viewModel.removeWearTime(startMs, endMs, targetDay, onSaved = onBack) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionRangeEditorScreen(
    title: String,
    initialDate: LocalDate,
    isEnabled: Boolean,
    onBack: () -> Unit,
    onSave: (Long, Long) -> Unit,
    initialRemoval: Boolean = false,
    dailySummaries: List<SnapshotDaySummary> = emptyList(),
    goalHours: Int = 15,
    hasOverlap: (Long, Long) -> Boolean = { _, _ -> false },
    onRemoveSave: (Long, Long, Long) -> Unit = { startMs, endMs, _ -> onSave(startMs, endMs) },
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val zone = ZoneId.systemDefault()
    val today = remember { LocalDate.now(zone) }
    val now = remember { Instant.now() }
    val initialRange = remember(initialDate, initialRemoval, dailySummaries) {
        computeInitialRange(initialDate, initialRemoval, dailySummaries, today, now, zone)
    }

    var isRemoval by remember { mutableStateOf(initialRemoval) }
    var selectedDate by remember { mutableStateOf(initialDate) }
    var startHour by remember { mutableIntStateOf(initialRange.first.hour) }
    var startMinute by remember { mutableIntStateOf(initialRange.first.minute) }
    var endHour by remember { mutableIntStateOf(initialRange.second.hour) }
    var endMinute by remember { mutableIntStateOf(initialRange.second.minute) }
    var showDatePicker by remember { mutableStateOf(false) }
    var editingStart by remember { mutableStateOf(false) }
    var editingEnd by remember { mutableStateOf(false) }

    val startMs = selectedDate.atTime(LocalTime.of(startHour, startMinute)).atZone(zone).toInstant().toEpochMilli()
    val crossesMidnight = isCrossMidnight(startHour, startMinute, endHour, endMinute)
    val endDate = if (crossesMidnight) selectedDate.plusDays(1) else selectedDate
    val endMs = endDate.atTime(LocalTime.of(endHour, endMinute)).atZone(zone).toInstant().toEpochMilli()
    val nowMs = Instant.now().toEpochMilli()
    val nowAtComposition = Instant.ofEpochMilli(nowMs)
    val segments = remember(dailySummaries, selectedDate, zone, nowMs) {
        segmentsOverlappingDay(dailySummaries, selectedDate, zone, nowAtComposition)
    }
    val selectedDaySummary = remember(dailySummaries, selectedDate) {
        dailySummaries.firstOrNull { it.date == selectedDate }
    }
    val currentDayTotalMillis = selectedDaySummary?.totalMillis ?: 0L
    val selectedDaySegments = remember(selectedDaySummary) {
        selectedDaySummary?.sessions?.flatMap { it.segments }.orEmpty()
    }
    val overlapMillis = computeOverlapMillis(startMs, endMs, segments, nowMs)
    val projectedDayTotalMillis = computeProjectedDayTotalMillis(currentDayTotalMillis, startMs, endMs, isRemoval, selectedDaySegments, nowMs)
    val hasConflict = !isRemoval && (hasOverlap(startMs, endMs) || overlapMillis > 0L)
    val errorRes = resolveEditorError(endMs <= startMs, endMs > nowMs, isRemoval, hasConflict, overlapMillis)
    val errorText = resolveErrorText(errorRes, hasConflict, startMs, endMs, segments, selectedDate, is24Hour, zone, nowMs)
    val snapTarget = if (hasConflict) computeSnapAfterRange(startMs, endMs, segments, nowMs, zone) else null
    val preview = RangePreviewState(
        selectedDate, startMs, endMs, crossesMidnight, isRemoval, segments,
        overlapMillis, currentDayTotalMillis, projectedDayTotalMillis, goalHours, nowMs, errorText,
    )
    val accent = if (isRemoval) PreciousMobileColors.Error else PreciousMobileColors.Primary
    val durationPresets = remember(isRemoval, goalHours) { computeDurationPresets(isRemoval, goalHours) }
    val applyRange: (LocalTime, LocalTime) -> Unit = { start, end ->
        startHour = start.hour
        startMinute = start.minute
        endHour = end.hour
        endMinute = end.minute
    }
    val onSelectMode: (Boolean) -> Unit = { targetRemoval ->
        isRemoval = targetRemoval
        if (targetRemoval && segments.isNotEmpty() && overlapMillis == 0L) {
            val snapped = computeInitialRange(selectedDate, true, dailySummaries, today, nowAtComposition, zone)
            applyRange(snapped.first, snapped.second)
        }
    }
    val onSegmentClick: (SnapshotSegmentSummary) -> Unit = { seg ->
        val range = computeSegmentClickRange(seg, isRemoval, zone, nowAtComposition)
        applyRange(range.first, range.second)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EditorHeaderRow(title = title, isRemoval = isRemoval, onBack = onBack)
                ModeSegmentedRow(isRemoval = isRemoval, onSelectMode = onSelectMode)
                DateQuickRow(selectedDate = selectedDate, today = today, onSelectDate = { selectedDate = it }, onOpenPicker = { showDatePicker = true })
                RangePreviewCard(
                    preview = preview,
                    is24Hour = is24Hour,
                    onSliderRangeChange = { startSlot, endSlot ->
                        val sMin = startSlot * QUARTER_HOUR_MINUTES
                        val eMin = endSlot * QUARTER_HOUR_MINUTES
                        applyRange(
                            LocalTime.of(sMin / MINUTES_PER_HOUR, sMin % MINUTES_PER_HOUR),
                            LocalTime.of(eMin / MINUTES_PER_HOUR, eMin % MINUTES_PER_HOUR),
                        )
                    },
                )
                if (segments.isNotEmpty()) {
                    ExistingSegmentsRow(selectedDate, segments, isRemoval, is24Hour, zone, onSegmentClick)
                }
                TimeSelectorPairRow(
                    startText = DurationFormat.formatLocalTime(startHour, startMinute, is24Hour),
                    endText = DurationFormat.formatLocalTime(endHour, endMinute, is24Hour),
                    accent = accent,
                    onEditStart = { editingStart = true },
                    onEditEnd = { editingEnd = true },
                )
                QuickDurationRow(
                    presetsMinutes = durationPresets,
                    selectedMinutes = ((endMs - startMs) / MILLIS_PER_MINUTE).toInt(),
                    onSelectPreset = { minutes ->
                        val total = (startHour * MINUTES_PER_HOUR + startMinute + minutes) % MINUTES_PER_DAY
                        endHour = total / MINUTES_PER_HOUR
                        endMinute = total % MINUTES_PER_HOUR
                    },
                )
            }
            EditorFooterBar(
                errorText = errorText,
                onSnapClick = snapTarget?.let { target -> { applyRange(target.first, target.second) } },
                isRemoval = isRemoval,
                submitEnabled = isEnabled && errorRes == null,
                onSubmit = { if (isRemoval) onRemoveSave(startMs, endMs, selectedDate.toEpochDay()) else onSave(startMs, endMs) },
            )
        }
    }

    EditorDialogs(
        showDatePicker = showDatePicker,
        selectedDate = selectedDate,
        targetIsStart = when {
            editingStart -> true
            editingEnd -> false
            else -> null
        },
        initialTime = if (editingStart) LocalTime.of(startHour, startMinute) else LocalTime.of(endHour, endMinute),
        is24Hour = is24Hour,
        onDismissDate = { showDatePicker = false },
        onConfirmDate = { date ->
            selectedDate = date
            showDatePicker = false
        },
        onDismissTime = {
            editingStart = false
            editingEnd = false
        },
        onConfirmTime = { isStart, time ->
            if (isStart) {
                startHour = time.hour
                startMinute = time.minute
            } else {
                endHour = time.hour
                endMinute = time.minute
            }
            editingStart = false
            editingEnd = false
        },
    )
}

@Composable
private fun EditorHeaderRow(title: String, isRemoval: Boolean, onBack: () -> Unit) {
    val iconRes = if (isRemoval) R.drawable.ic_delete else R.drawable.ic_add
    val tint = if (isRemoval) PreciousMobileColors.Error else PreciousMobileColors.Primary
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Icon(painterResource(iconRes), contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.OnSurface, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeSegmentedRow(isRemoval: Boolean, onSelectMode: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = !isRemoval,
            onClick = { onSelectMode(false) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            colors = SegmentedButtonDefaults.colors(
                activeContainerColor = PreciousMobileColors.AmberContainer,
                activeContentColor = PreciousMobileColors.Primary,
                inactiveContainerColor = PreciousMobileColors.Surface,
                inactiveContentColor = PreciousMobileColors.OnSurfaceMuted,
                activeBorderColor = PreciousMobileColors.Primary,
                inactiveBorderColor = PreciousMobileColors.HairlineBronze,
            ),
            icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(16.dp)) },
        ) {
            Text(text = stringResource(R.string.history_mode_add), maxLines = 1)
        }
        SegmentedButton(
            selected = isRemoval,
            onClick = { onSelectMode(true) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            colors = SegmentedButtonDefaults.colors(
                activeContainerColor = PreciousMobileColors.CrimsonContainer,
                activeContentColor = PreciousMobileColors.Error,
                inactiveContainerColor = PreciousMobileColors.Surface,
                inactiveContentColor = PreciousMobileColors.OnSurfaceMuted,
                activeBorderColor = PreciousMobileColors.Error,
                inactiveBorderColor = PreciousMobileColors.HairlineBronze,
            ),
            icon = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null, modifier = Modifier.size(16.dp)) },
        ) {
            Text(text = stringResource(R.string.history_mode_remove), maxLines = 1)
        }
    }
}

@Composable
private fun DateQuickRow(selectedDate: LocalDate, today: LocalDate, onSelectDate: (LocalDate) -> Unit, onOpenPicker: () -> Unit) {
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT) }
    val yesterday = today.minusDays(1)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        AmberChip(label = stringResource(R.string.history_yesterday), selected = selectedDate == yesterday) { onSelectDate(yesterday) }
        AmberChip(label = stringResource(R.string.history_today), selected = selectedDate == today) { onSelectDate(today) }
        OutlinedButton(
            onClick = onOpenPicker,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.weight(1f).height(48.dp),
        ) {
            Text(
                text = dateFormatter.format(selectedDate),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EditorFooterBar(errorText: String?, onSnapClick: (() -> Unit)?, isRemoval: Boolean, submitEnabled: Boolean, onSubmit: () -> Unit) {
    Surface(color = PreciousMobileColors.Background, tonalElevation = 2.dp) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (errorText != null) {
                RangeErrorRow(errorText = errorText, onSnapClick = onSnapClick)
            }
            EditorSubmitButton(isRemoval = isRemoval, enabled = submitEnabled, onClick = onSubmit)
        }
    }
}

@Composable
private fun EditorSubmitButton(isRemoval: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val iconRes = if (isRemoval) R.drawable.ic_delete else R.drawable.ic_add
    val labelRes = if (isRemoval) R.string.action_remove_time else R.string.action_save
    val colors = if (isRemoval) {
        ButtonDefaults.buttonColors(
            containerColor = PreciousMobileColors.DestructiveContainer,
            contentColor = PreciousMobileColors.OnDestructive,
            disabledContainerColor = PreciousMobileColors.SurfaceElevated,
            disabledContentColor = PreciousMobileColors.OnSurfaceMuted,
        )
    } else {
        ButtonDefaults.buttonColors(
            disabledContainerColor = PreciousMobileColors.SurfaceElevated,
            disabledContentColor = PreciousMobileColors.OnSurfaceMuted,
        )
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = colors,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp),
    ) {
        Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(labelRes))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorDatePickerDialog(selectedDate: LocalDate, onDismiss: () -> Unit, onConfirm: (LocalDate) -> Unit) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val picked = pickerState.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    onConfirm(picked ?: selectedDate)
                },
            ) { Text(stringResource(R.string.action_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) {
        DatePicker(state = pickerState)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeInputDialog(initialHour: Int, initialMinute: Int, is24Hour: Boolean, onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    val pickerState = rememberTimePickerState(initialHour = initialHour, initialMinute = initialMinute, is24Hour = is24Hour)
    var useClockDial by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (useClockDial) {
                    TimePicker(state = pickerState)
                } else {
                    TimeInput(state = pickerState)
                }
                TextButton(onClick = { useClockDial = !useClockDial }) {
                    val toggleRes = if (useClockDial) R.string.history_switch_keyboard else R.string.history_switch_clock
                    Text(stringResource(toggleRes))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) { Text(stringResource(R.string.action_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun EditorDialogs(
    showDatePicker: Boolean,
    selectedDate: LocalDate,
    targetIsStart: Boolean?,
    initialTime: LocalTime,
    is24Hour: Boolean,
    onDismissDate: () -> Unit,
    onConfirmDate: (LocalDate) -> Unit,
    onDismissTime: () -> Unit,
    onConfirmTime: (Boolean, LocalTime) -> Unit,
) {
    if (showDatePicker) {
        EditorDatePickerDialog(selectedDate = selectedDate, onDismiss = onDismissDate, onConfirm = onConfirmDate)
    }
    if (targetIsStart != null) {
        TimeInputDialog(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = is24Hour,
            onDismiss = onDismissTime,
            onConfirm = { hour, minute -> onConfirmTime(targetIsStart, LocalTime.of(hour, minute)) },
        )
    }
}

private fun isCrossMidnight(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int): Boolean =
    endHour < startHour || (endHour == startHour && endMinute < startMinute)

@Composable
private fun resolveErrorText(
    errorRes: Int?,
    hasConflict: Boolean,
    startMs: Long,
    endMs: Long,
    segments: List<SnapshotSegmentSummary>,
    selectedDate: LocalDate,
    is24Hour: Boolean,
    zone: ZoneId,
    nowMs: Long,
): String? {
    if (errorRes == null) return null
    val ongoingLabel = stringResource(R.string.history_segment_ongoing)
    val shortDatePattern = stringResource(R.string.history_short_date_pattern)
    val detail = if (hasConflict) {
        formatConflictingSegment(startMs, endMs, segments, selectedDate, is24Hour, zone, nowMs, ongoingLabel, shortDatePattern)
    } else {
        null
    }
    return if (detail != null) stringResource(R.string.history_overlap_detail, detail) else stringResource(errorRes)
}
