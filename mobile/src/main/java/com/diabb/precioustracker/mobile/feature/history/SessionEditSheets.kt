@file:Suppress("MatchingDeclarationName")

package com.diabb.precioustracker.mobile.feature.history

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotSegmentSummary
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

private const val SECONDS_PER_DAY = 86_400f
private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 24 * 60
private const val QUARTER_HOUR_MINUTES = 15
private const val MAX_QUARTER_SLOT = 95
private const val DEFAULT_ADD_DURATION_HOURS = 2
private const val DEFAULT_START_HOUR = 8
private const val DEFAULT_END_HOUR = 12
private const val DEFAULT_REMOVE_END_HOUR = 9
private const val DEFAULT_REMOVE_LOOKBACK_SECONDS = 3_600L
private const val MILLIS_PER_MINUTE = 60_000L
private const val OVERLAP_MIN_WIDTH_PX = 4f
private const val SEGMENT_CORNER_RADIUS_PX = 8f
private const val PRESET_15M = 15
private const val PRESET_30M = 30
private const val PRESET_1H = 60
private const val PRESET_2H = 120
private const val PRESET_4H = 240
private const val PRESET_8H = 480

@Composable
fun AddSessionRoute(initialEpochDay: Long?, onBack: () -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status)))
        }
    }

    SessionRangeEditorScreen(
        title = stringResource(R.string.history_edit_day_title),
        initialDate = initialEpochDay?.let(LocalDate::ofEpochDay) ?: LocalDate.now(),
        isEnabled = state.isConnected && !state.isBusy,
        snackbarHostState = snackbarHostState,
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
fun RemoveWearTimeRoute(epochDay: Long, onBack: () -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status)))
        }
    }

    SessionRangeEditorScreen(
        title = stringResource(R.string.history_edit_day_title),
        initialDate = LocalDate.ofEpochDay(epochDay),
        isEnabled = state.isConnected && !state.isBusy,
        snackbarHostState = snackbarHostState,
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
    snackbarHostState: SnackbarHostState,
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
    val crossesMidnight = endHour < startHour || (endHour == startHour && endMinute < startMinute)
    val endDate = if (crossesMidnight) selectedDate.plusDays(1) else selectedDate
    val endMs = endDate.atTime(LocalTime.of(endHour, endMinute)).atZone(zone).toInstant().toEpochMilli()
    val nowMs = Instant.now().toEpochMilli()
    val segments = remember(dailySummaries, selectedDate, zone, nowMs) {
        segmentsOverlappingDay(dailySummaries, selectedDate, zone, Instant.ofEpochMilli(nowMs))
    }
    val overlapMillis = computeOverlapMillis(startMs, endMs, segments, nowMs)
    val hasConflict = !isRemoval && (hasOverlap(startMs, endMs) || overlapMillis > 0L)
    val errorRes = resolveEditorError(endMs <= startMs, endMs > nowMs, isRemoval, hasConflict, overlapMillis)
    val errorText = resolveErrorText(errorRes, hasConflict, startMs, endMs, segments, selectedDate, is24Hour, zone, nowMs)
    val snapTarget = if (hasConflict) computeSnapAfterRange(startMs, endMs, segments, nowMs, zone) else null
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
            val snapped = computeInitialRange(selectedDate, true, dailySummaries, today, Instant.now(), zone)
            applyRange(snapped.first, snapped.second)
        }
    }
    val onSegmentClick: (SnapshotSegmentSummary) -> Unit = { seg ->
        val range = computeSegmentClickRange(seg, isRemoval, zone)
        applyRange(range.first, range.second)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EditorHeaderRow(title = title, isRemoval = isRemoval, onBack = onBack)
            ModeSegmentedRow(isRemoval = isRemoval, onSelectMode = onSelectMode)
            DateQuickRow(selectedDate = selectedDate, today = today, onSelectDate = { selectedDate = it }, onOpenPicker = { showDatePicker = true })
            RangePreviewCard(
                selectedDate = selectedDate,
                startMs = startMs,
                endMs = endMs,
                crossesMidnight = crossesMidnight,
                isRemoval = isRemoval,
                segments = segments,
                overlapMillis = overlapMillis,
                errorText = errorText,
                onSliderRangeChange = { startSlot, endSlot ->
                    val sMin = startSlot * QUARTER_HOUR_MINUTES
                    val eMin = endSlot * QUARTER_HOUR_MINUTES
                    applyRange(
                        LocalTime.of(sMin / MINUTES_PER_HOUR, sMin % MINUTES_PER_HOUR),
                        LocalTime.of(eMin / MINUTES_PER_HOUR, eMin % MINUTES_PER_HOUR),
                    )
                },
                onSnapClick = snapTarget?.let { target -> { applyRange(target.first, target.second) } },
            )
            if (segments.isNotEmpty()) {
                ExistingSegmentsRow(selectedDate, segments, isRemoval, is24Hour, zone, now, onSegmentClick)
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
            EditorSubmitButton(
                isRemoval = isRemoval,
                enabled = isEnabled && errorRes == null,
                onClick = { if (isRemoval) onRemoveSave(startMs, endMs, selectedDate.toEpochDay()) else onSave(startMs, endMs) },
            )
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }

    if (showDatePicker) {
        EditorDatePickerDialog(selectedDate = selectedDate, onDismiss = { showDatePicker = false }) { date ->
            selectedDate = date
            showDatePicker = false
        }
    }
    val editTargetIsStart: Boolean? = when {
        editingStart -> true
        editingEnd -> false
        else -> null
    }
    EditorTimeDialogHost(
        targetIsStart = editTargetIsStart,
        initial = if (editingStart) LocalTime.of(startHour, startMinute) else LocalTime.of(endHour, endMinute),
        is24h = is24Hour,
        onDismiss = {
            editingStart = false
            editingEnd = false
        },
        onConfirm = { isStart, time ->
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

@Composable
private fun ModeSegmentedRow(isRemoval: Boolean, onSelectMode: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = !isRemoval,
            onClick = { onSelectMode(false) },
            label = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(text = stringResource(R.string.history_mode_add), maxLines = 1)
                }
            },
            modifier = Modifier.weight(1f).height(48.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = PreciousMobileColors.AmberContainer,
                selectedLabelColor = PreciousMobileColors.Primary,
                containerColor = PreciousMobileColors.Surface,
                labelColor = PreciousMobileColors.OnSurfaceMuted,
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = !isRemoval,
                borderColor = PreciousMobileColors.HairlineBronze,
                selectedBorderColor = PreciousMobileColors.Primary,
            ),
        )
        FilterChip(
            selected = isRemoval,
            onClick = { onSelectMode(true) },
            label = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_delete), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(text = stringResource(R.string.history_mode_remove), maxLines = 1)
                }
            },
            modifier = Modifier.weight(1f).height(48.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = PreciousMobileColors.CrimsonContainer,
                selectedLabelColor = PreciousMobileColors.Error,
                containerColor = PreciousMobileColors.Surface,
                labelColor = PreciousMobileColors.OnSurfaceMuted,
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = isRemoval,
                borderColor = PreciousMobileColors.HairlineBronze,
                selectedBorderColor = PreciousMobileColors.Error,
            ),
        )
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
private fun AmberChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = PreciousMobileColors.AmberContainer,
            selectedLabelColor = PreciousMobileColors.Primary,
            containerColor = PreciousMobileColors.Surface,
            labelColor = PreciousMobileColors.OnSurfaceMuted,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = PreciousMobileColors.HairlineBronze,
            selectedBorderColor = PreciousMobileColors.Primary,
        ),
    )
}

@Composable
private fun RangePreviewCard(
    selectedDate: LocalDate,
    startMs: Long,
    endMs: Long,
    crossesMidnight: Boolean,
    isRemoval: Boolean,
    segments: List<SnapshotSegmentSummary>,
    overlapMillis: Long,
    errorText: String?,
    onSliderRangeChange: (Int, Int) -> Unit,
    onSnapClick: (() -> Unit)? = null,
) {
    val zone = ZoneId.systemDefault()
    val dayStart = selectedDate.atStartOfDay(zone).toInstant()
    val existingColor = PreciousMobileColors.Primary.copy(alpha = if (isRemoval) 0.9f else 0.35f)
    val selectionColor = if (isRemoval || errorText != null) PreciousMobileColors.Error else PreciousMobileColors.Success
    val accent = if (isRemoval || errorText != null) PreciousMobileColors.Error else PreciousMobileColors.Primary
    val labelText = if (isRemoval) {
        stringResource(R.string.history_removed_duration_label, DurationFormat.formatCompact(overlapMillis))
    } else {
        stringResource(R.string.history_duration_label, DurationFormat.formatCompact((endMs - startMs).coerceAtLeast(0L)))
    }
    val startSlot = (Duration.between(dayStart, Instant.ofEpochMilli(startMs)).toMinutes() / QUARTER_HOUR_MINUTES).toInt().coerceIn(0, MAX_QUARTER_SLOT)
    val endSlot = (Duration.between(dayStart, Instant.ofEpochMilli(endMs)).toMinutes() / QUARTER_HOUR_MINUTES).toInt().coerceIn(startSlot, MAX_QUARTER_SLOT)

    PreciousCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = labelText, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"), color = PreciousMobileColors.OnSurface)
            if (crossesMidnight) {
                Text(
                    text = stringResource(R.string.history_next_day_tag),
                    style = MaterialTheme.typography.labelSmall,
                    color = PreciousMobileColors.Primary,
                    modifier = Modifier
                        .background(PreciousMobileColors.AmberContainer, RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(22.dp)) {
            drawRoundRect(color = PreciousMobileColors.Track, size = size, cornerRadius = CornerRadius(11f, 11f))
            segments.forEach { seg ->
                val segEnd = seg.endedAt ?: Instant.now()
                val startFrac = (Duration.between(dayStart, seg.startedAt).seconds / SECONDS_PER_DAY).coerceIn(0f, 1f)
                val endFrac = (Duration.between(dayStart, segEnd).seconds / SECONDS_PER_DAY).coerceIn(0f, 1f)
                if (endFrac > startFrac) {
                    drawRoundRect(
                        color = existingColor,
                        topLeft = Offset(startFrac * size.width, 0f),
                        size = Size((endFrac - startFrac) * size.width, size.height),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                }
            }
            val selStartFrac = (Duration.between(dayStart, Instant.ofEpochMilli(startMs)).seconds / SECONDS_PER_DAY).coerceIn(0f, 1f)
            val selEndFrac = (Duration.between(dayStart, Instant.ofEpochMilli(endMs)).seconds / SECONDS_PER_DAY).coerceIn(0f, 1f)
            if (selEndFrac > selStartFrac) {
                drawRoundRect(
                    color = selectionColor.copy(alpha = 0.85f),
                    topLeft = Offset(selStartFrac * size.width, 0f),
                    size = Size((selEndFrac - selStartFrac) * size.width, size.height),
                    cornerRadius = CornerRadius(8f, 8f),
                )
            }
            if (!isRemoval && overlapMillis > 0L) {
                drawOverlapHighlights(
                    segments = segments,
                    dayStart = dayStart,
                    selStartInst = Instant.ofEpochMilli(startMs),
                    selEndInst = Instant.ofEpochMilli(endMs),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("00h", "06h", "12h", "18h", "24h").forEach { label ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
            }
        }
        if (!crossesMidnight) {
            QuarterHourRangeSlider(startSlot = startSlot, endSlot = endSlot, accent = accent, onSliderRangeChange = onSliderRangeChange)
        }
        if (errorText != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = PreciousMobileColors.Error,
                    modifier = Modifier.weight(1f),
                )
                if (onSnapClick != null) {
                    TextButton(onClick = onSnapClick) {
                        Text(stringResource(R.string.history_snap_after), color = PreciousMobileColors.Primary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuarterHourRangeSlider(startSlot: Int, endSlot: Int, accent: Color, onSliderRangeChange: (Int, Int) -> Unit) {
    val rangeSliderState = remember {
        RangeSliderState(
            startValue = startSlot.toFloat(),
            endValue = endSlot.toFloat(),
            trackRange = 0f..MAX_QUARTER_SLOT.toFloat(),
        )
    }
    LaunchedEffect(startSlot, endSlot) {
        if (rangeSliderState.startValue.roundToInt() != startSlot) {
            rangeSliderState.startValue = startSlot.toFloat()
        }
        if (rangeSliderState.endValue.roundToInt() != endSlot) {
            rangeSliderState.endValue = endSlot.toFloat()
        }
    }
    RangeSlider(
        state = rangeSliderState,
        onValueChange = { range ->
            rangeSliderState.startValue = range.start
            rangeSliderState.endValue = range.endInclusive
            onSliderRangeChange(
                range.start.roundToInt().coerceIn(0, MAX_QUARTER_SLOT),
                range.endInclusive.roundToInt().coerceIn(0, MAX_QUARTER_SLOT),
            )
        },
        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = PreciousMobileColors.Track),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOverlapHighlights(
    segments: List<SnapshotSegmentSummary>,
    dayStart: Instant,
    selStartInst: Instant,
    selEndInst: Instant,
) {
    segments.forEach { seg ->
        val segEnd = seg.endedAt ?: Instant.now()
        val ovStart = maxOf(seg.startedAt, selStartInst)
        val ovEnd = minOf(segEnd, selEndInst)
        if (ovEnd.isAfter(ovStart)) {
            val ovStartFrac = (Duration.between(dayStart, ovStart).seconds / SECONDS_PER_DAY).coerceIn(0f, 1f)
            val ovEndFrac = (Duration.between(dayStart, ovEnd).seconds / SECONDS_PER_DAY).coerceIn(ovStartFrac, 1f)
            drawRoundRect(
                color = PreciousMobileColors.Error,
                topLeft = Offset(ovStartFrac * size.width, 0f),
                size = Size(((ovEndFrac - ovStartFrac) * size.width).coerceAtLeast(OVERLAP_MIN_WIDTH_PX), size.height),
                cornerRadius = CornerRadius(SEGMENT_CORNER_RADIUS_PX, SEGMENT_CORNER_RADIUS_PX),
            )
        }
    }
}

@Composable
private fun ExistingSegmentsRow(
    selectedDate: LocalDate,
    segments: List<SnapshotSegmentSummary>,
    isRemoval: Boolean,
    is24Hour: Boolean,
    zone: ZoneId,
    now: Instant,
    onSegmentClick: (SnapshotSegmentSummary) -> Unit,
) {
    val shortDate = remember { DateTimeFormatter.ofPattern("d/MM") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.history_existing_segments), style = MaterialTheme.typography.labelMedium, color = PreciousMobileColors.OnSurfaceMuted)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            segments.forEach { seg ->
                val segStartDate = seg.startedAt.atZone(zone).toLocalDate()
                val segEndInst = seg.endedAt ?: now
                val segEndDate = segEndInst.atZone(zone).toLocalDate()
                val startTime = DurationFormat.formatTimeOfDay(seg.startedAt, zone, is24Hour)
                val endTime = DurationFormat.formatTimeOfDay(segEndInst, zone, is24Hour)
                val startText = if (segStartDate != selectedDate) "${shortDate.format(segStartDate)} $startTime" else startTime
                val endText = if (segEndDate != selectedDate) "${shortDate.format(segEndDate)} $endTime" else endTime
                AmberChip(label = "$startText - $endText", selected = isRemoval, onClick = { onSegmentClick(seg) })
            }
        }
    }
}

@Composable
private fun TimeSelectorCard(label: String, timeText: String, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = PreciousMobileColors.Surface,
        border = BorderStroke(1.dp, PreciousMobileColors.HairlineBronze),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted, textAlign = TextAlign.Center)
            Text(
                text = timeText,
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                color = accent,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun QuickDurationRow(presetsMinutes: List<Int>, selectedMinutes: Int, onSelectPreset: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.history_quick_duration), style = MaterialTheme.typography.labelMedium, color = PreciousMobileColors.OnSurfaceMuted)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presetsMinutes.forEach { minutes ->
                AmberChip(label = formatPresetLabel(minutes), selected = selectedMinutes == minutes, onClick = { onSelectPreset(minutes) })
            }
        }
    }
}

@Composable
private fun EditorSubmitButton(isRemoval: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val iconRes = if (isRemoval) R.drawable.ic_delete else R.drawable.ic_add
    val labelRes = if (isRemoval) R.string.action_remove_time else R.string.action_save
    val colors = if (isRemoval) {
        ButtonDefaults.buttonColors(containerColor = PreciousMobileColors.Error, contentColor = PreciousMobileColors.OnError)
    } else {
        ButtonDefaults.buttonColors()
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = colors,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().height(46.dp),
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

private fun resolveEditorError(isInvalidOrder: Boolean, isFuture: Boolean, isRemoval: Boolean, hasConflict: Boolean, overlapMillis: Long): Int? = when {
    isInvalidOrder -> R.string.msg_command_invalid_range
    isFuture -> R.string.msg_command_future_end
    hasConflict -> R.string.msg_command_overlap
    isRemoval && overlapMillis == 0L -> R.string.msg_command_no_overlap
    else -> null
}

private fun computeOverlapMillis(startMs: Long, endMs: Long, segments: List<SnapshotSegmentSummary>, nowMs: Long): Long {
    if (endMs <= startMs) return 0L
    return segments.sumOf { seg ->
        val segStart = seg.startedAt.toEpochMilli()
        val segEnd = (seg.endedAt?.toEpochMilli() ?: nowMs).coerceAtLeast(segStart)
        (minOf(endMs, segEnd) - maxOf(startMs, segStart)).coerceAtLeast(0L)
    }
}

private fun computeSnapAfterRange(startMs: Long, endMs: Long, segments: List<SnapshotSegmentSummary>, nowMs: Long, zone: ZoneId): Pair<LocalTime, LocalTime>? {
    val maxConflictEnd = segments
        .mapNotNull { seg ->
            val segStart = seg.startedAt.toEpochMilli()
            val segEnd = seg.endedAt?.toEpochMilli() ?: return@mapNotNull null
            if (startMs < segEnd && endMs > segStart) segEnd else null
        }
        .maxOrNull() ?: return null
    val durationMs = (endMs - startMs).coerceAtLeast(QUARTER_HOUR_MINUTES * MILLIS_PER_MINUTE)
    val snappedEndMs = (maxConflictEnd + durationMs).coerceAtMost(nowMs)
    return if (snappedEndMs > maxConflictEnd) {
        Instant.ofEpochMilli(maxConflictEnd).atZone(zone).toLocalTime() to Instant.ofEpochMilli(snappedEndMs).atZone(zone).toLocalTime()
    } else {
        null
    }
}

private fun computeInitialRange(
    initialDate: LocalDate,
    isRemoval: Boolean,
    dailySummaries: List<SnapshotDaySummary>,
    today: LocalDate,
    now: Instant,
    zone: ZoneId,
): Pair<LocalTime, LocalTime> = when {
    isRemoval -> {
        val lastSeg = dailySummaries.firstOrNull { it.date == initialDate }
            ?.sessions
            ?.flatMap { it.segments }
            ?.maxByOrNull { it.startedAt }
        if (lastSeg != null) {
            val endInst = lastSeg.endedAt ?: now
            val startInst = if (Duration.between(lastSeg.startedAt, endInst).seconds > DEFAULT_REMOVE_LOOKBACK_SECONDS) {
                endInst.minusSeconds(DEFAULT_REMOVE_LOOKBACK_SECONDS)
            } else {
                lastSeg.startedAt
            }
            startInst.atZone(zone).toLocalTime() to endInst.atZone(zone).toLocalTime()
        } else {
            LocalTime.of(DEFAULT_START_HOUR, 0) to LocalTime.of(DEFAULT_REMOVE_END_HOUR, 0)
        }
    }
    initialDate == today -> {
        val nowLocal = now.atZone(zone).toLocalTime()
        val endMin = (nowLocal.minute / QUARTER_HOUR_MINUTES) * QUARTER_HOUR_MINUTES
        val endTime = LocalTime.of(nowLocal.hour, endMin)
        val startTime = if (endTime.hour < 1) {
            LocalTime.of(0, 0)
        } else {
            LocalTime.of((endTime.hour - DEFAULT_ADD_DURATION_HOURS).coerceAtLeast(0), endTime.minute)
        }
        val safeEnd = if (endTime.hour < 1) LocalTime.of(1, 0) else endTime
        startTime to safeEnd
    }
    else -> LocalTime.of(DEFAULT_START_HOUR, 0) to LocalTime.of(DEFAULT_END_HOUR, 0)
}

@Composable
private fun TimeSelectorPairRow(startText: String, endText: String, accent: Color, onEditStart: () -> Unit, onEditEnd: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TimeSelectorCard(stringResource(R.string.history_start_label), startText, accent, Modifier.weight(1f), onEditStart)
        TimeSelectorCard(stringResource(R.string.history_end_label), endText, accent, Modifier.weight(1f), onEditEnd)
    }
}

@Composable
private fun EditorTimeDialogHost(targetIsStart: Boolean?, initial: LocalTime, is24h: Boolean, onDismiss: () -> Unit, onConfirm: (Boolean, LocalTime) -> Unit) {
    if (targetIsStart != null) {
        TimeInputDialog(
            initialHour = initial.hour,
            initialMinute = initial.minute,
            is24Hour = is24h,
            onDismiss = onDismiss,
            onConfirm = { hour, minute -> onConfirm(targetIsStart, LocalTime.of(hour, minute)) },
        )
    }
}

private fun computeSegmentClickRange(seg: SnapshotSegmentSummary, isRemoval: Boolean, zone: ZoneId): Pair<LocalTime, LocalTime> {
    val segEnd = (seg.endedAt ?: Instant.now()).atZone(zone).toLocalTime()
    return if (isRemoval) {
        seg.startedAt.atZone(zone).toLocalTime() to segEnd
    } else {
        val endMin = (segEnd.hour * MINUTES_PER_HOUR + segEnd.minute + DEFAULT_ADD_DURATION_HOURS * MINUTES_PER_HOUR) % MINUTES_PER_DAY
        segEnd to LocalTime.of(endMin / MINUTES_PER_HOUR, endMin % MINUTES_PER_HOUR)
    }
}

private fun computeDurationPresets(isRemoval: Boolean, goalHours: Int): List<Int> = if (isRemoval) {
    listOf(PRESET_15M, PRESET_30M, PRESET_1H, PRESET_2H)
} else {
    (listOf(PRESET_1H, PRESET_2H, PRESET_4H, PRESET_8H) + (goalHours * MINUTES_PER_HOUR)).distinct().sorted()
}

internal fun segmentsOverlappingDay(dailySummaries: List<SnapshotDaySummary>, date: LocalDate, zone: ZoneId, now: Instant): List<SnapshotSegmentSummary> {
    val dayStartInst = date.atStartOfDay(zone).toInstant()
    val dayEndInst = date.plusDays(1).atStartOfDay(zone).toInstant()
    return dailySummaries.asSequence()
        .flatMap { it.sessions.asSequence() }
        .flatMap { it.segments.asSequence() }
        .filter { seg ->
            val segEnd = seg.endedAt ?: now
            seg.startedAt.isBefore(dayEndInst) && segEnd.isAfter(dayStartInst)
        }
        .sortedBy { it.startedAt }
        .toList()
}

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
    val detail = if (hasConflict) formatConflictingSegment(startMs, endMs, segments, selectedDate, is24Hour, zone, nowMs) else null
    return if (detail != null) stringResource(R.string.history_overlap_detail, detail) else stringResource(errorRes)
}

private fun formatConflictingSegment(
    startMs: Long,
    endMs: Long,
    segments: List<SnapshotSegmentSummary>,
    selectedDate: LocalDate,
    is24Hour: Boolean,
    zone: ZoneId,
    nowMs: Long,
): String? {
    val conflict = segments.firstOrNull { seg ->
        val segStart = seg.startedAt.toEpochMilli()
        val segEnd = (seg.endedAt?.toEpochMilli() ?: nowMs).coerceAtLeast(segStart)
        startMs < segEnd && endMs > segStart
    } ?: return null
    val shortDate = DateTimeFormatter.ofPattern("d/MM")
    val segStartDate = conflict.startedAt.atZone(zone).toLocalDate()
    val segEndInst = conflict.endedAt ?: Instant.ofEpochMilli(nowMs)
    val segEndDate = segEndInst.atZone(zone).toLocalDate()
    val startTime = DurationFormat.formatTimeOfDay(conflict.startedAt, zone, is24Hour)
    val endTime = DurationFormat.formatTimeOfDay(segEndInst, zone, is24Hour)
    val startLabel = if (segStartDate != selectedDate) "${shortDate.format(segStartDate)} $startTime" else startTime
    val endLabel = if (segEndDate != selectedDate) "${shortDate.format(segEndDate)} $endTime" else endTime
    return "$startLabel - $endLabel"
}

private fun formatPresetLabel(minutes: Int): String = if (minutes < MINUTES_PER_HOUR) "${minutes}m" else "${minutes / MINUTES_PER_HOUR}h"
