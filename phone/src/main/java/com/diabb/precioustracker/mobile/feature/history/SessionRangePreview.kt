@file:Suppress("MatchingDeclarationName")

package com.diabb.precioustracker.mobile.feature.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotSegmentSummary
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private const val OVERLAP_MIN_WIDTH_PX = 4f
private const val SEGMENT_CORNER_RADIUS_PX = 8f

@Composable
internal fun AmberChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = LocalPreciousMobilePalette.current.primaryContainer,
            selectedLabelColor = LocalPreciousMobilePalette.current.primary,
            containerColor = LocalPreciousMobilePalette.current.surface,
            labelColor = LocalPreciousMobilePalette.current.onSurfaceMuted,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = LocalPreciousMobilePalette.current.hairline,
            selectedBorderColor = LocalPreciousMobilePalette.current.primary,
        ),
    )
}

@Immutable
internal data class RangePreviewState(
    val selectedDate: LocalDate,
    val startMs: Long,
    val endMs: Long,
    val crossesMidnight: Boolean,
    val isRemoval: Boolean,
    val segments: List<SnapshotSegmentSummary>,
    val overlapMillis: Long,
    val currentDayTotalMillis: Long,
    val projectedDayTotalMillis: Long,
    val goalHours: Int,
    val nowMs: Long,
    val errorText: String?,
)

@Composable
internal fun RangePreviewCard(preview: RangePreviewState, is24Hour: Boolean, onSliderRangeChange: (Int, Int) -> Unit) {
    val zone = ZoneId.systemDefault()
    val dayStart = preview.selectedDate.atStartOfDay(zone).toInstant()
    val existingColor = LocalPreciousMobilePalette.current.primary.copy(alpha = if (preview.isRemoval) 0.9f else 0.35f)
    val selectionColor = if (preview.isRemoval || preview.errorText != null) {
        LocalPreciousMobilePalette.current.error
    } else {
        LocalPreciousMobilePalette.current.success
    }
    val accent = if (preview.isRemoval || preview.errorText != null) LocalPreciousMobilePalette.current.error else LocalPreciousMobilePalette.current.primary
    val labelText = if (preview.isRemoval) {
        stringResource(R.string.history_removed_duration_label, DurationFormat.formatCompact(preview.overlapMillis))
    } else {
        stringResource(R.string.history_duration_label, DurationFormat.formatCompact((preview.endMs - preview.startMs).coerceAtLeast(0L)))
    }
    val startSlot = (Duration.between(dayStart, Instant.ofEpochMilli(preview.startMs)).toMinutes() / QUARTER_HOUR_MINUTES)
        .toInt().coerceIn(0, MAX_QUARTER_SLOT)
    val endSlot = (Duration.between(dayStart, Instant.ofEpochMilli(preview.endMs)).toMinutes() / QUARTER_HOUR_MINUTES)
        .toInt().coerceIn(startSlot, MAX_QUARTER_SLOT)

    PreciousCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = labelText,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = LocalPreciousMobilePalette.current.onSurface,
            )
            if (preview.crossesMidnight) {
                Text(
                    text = stringResource(R.string.history_next_day_tag),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalPreciousMobilePalette.current.primary,
                    modifier = Modifier
                        .background(LocalPreciousMobilePalette.current.primaryContainer, RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        if (preview.errorText == null) {
            ProjectedDayTotalText(
                currentMillis = preview.currentDayTotalMillis,
                projectedMillis = preview.projectedDayTotalMillis,
                goalHours = preview.goalHours,
                isRemoval = preview.isRemoval,
            )
        }
        RangeTimelineCanvas(
            preview = preview,
            dayStart = dayStart,
            existingColor = existingColor,
            selectionColor = selectionColor,
        )
        val axisTicks = if (is24Hour) {
            listOf("00h", "06h", "12h", "18h", "24h")
        } else {
            listOf("12a", "6a", "12p", "6p", "12a")
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = if (preview.crossesMidnight) 0.dp else 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            axisTicks.forEach { label ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = LocalPreciousMobilePalette.current.onSurfaceMuted)
            }
        }
        if (!preview.crossesMidnight) {
            QuarterHourRangeSlider(startSlot = startSlot, endSlot = endSlot, accent = accent, onSliderRangeChange = onSliderRangeChange)
        }
    }
}

@Composable
private fun ProjectedDayTotalText(currentMillis: Long, projectedMillis: Long, goalHours: Int, isRemoval: Boolean) {
    val projectedColor = when {
        isRemoval -> LocalPreciousMobilePalette.current.onSurfaceMuted
        projectedMillis >= goalHours * MINUTES_PER_HOUR * MILLIS_PER_MINUTE -> LocalPreciousMobilePalette.current.success
        else -> LocalPreciousMobilePalette.current.primary
    }
    Text(
        text = stringResource(
            R.string.history_day_total_impact,
            DurationFormat.formatCompact(currentMillis),
            DurationFormat.formatCompact(projectedMillis),
            goalHours,
        ),
        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
        color = projectedColor,
    )
}

@Composable
private fun RangeTimelineCanvas(preview: RangePreviewState, dayStart: Instant, existingColor: Color, selectionColor: Color) {
    val now = Instant.ofEpochMilli(preview.nowMs)
    val trackColor = LocalPreciousMobilePalette.current.track
    val errorColor = LocalPreciousMobilePalette.current.error
    Canvas(modifier = Modifier.fillMaxWidth().height(22.dp)) {
        drawRoundRect(color = trackColor, size = size, cornerRadius = CornerRadius(11f, 11f))
        preview.segments.forEach { seg ->
            val segEnd = seg.endedAt ?: now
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
        val selStartFrac = (Duration.between(dayStart, Instant.ofEpochMilli(preview.startMs)).seconds / SECONDS_PER_DAY).coerceIn(0f, 1f)
        val selEndFrac = (Duration.between(dayStart, Instant.ofEpochMilli(preview.endMs)).seconds / SECONDS_PER_DAY).coerceIn(0f, 1f)
        if (selEndFrac > selStartFrac) {
            drawRoundRect(
                color = selectionColor.copy(alpha = 0.85f),
                topLeft = Offset(selStartFrac * size.width, 0f),
                size = Size((selEndFrac - selStartFrac) * size.width, size.height),
                cornerRadius = CornerRadius(8f, 8f),
            )
        }
        if (!preview.isRemoval && preview.overlapMillis > 0L) {
            drawOverlapHighlights(
                segments = preview.segments,
                dayStart = dayStart,
                selStartInst = Instant.ofEpochMilli(preview.startMs),
                selEndInst = Instant.ofEpochMilli(preview.endMs),
                now = now,
                overlapColor = errorColor,
            )
        }
    }
}

@Composable
internal fun RangeErrorRow(errorText: String, onSnapClick: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_error),
            contentDescription = null,
            tint = LocalPreciousMobilePalette.current.error,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = errorText,
            style = MaterialTheme.typography.bodySmall,
            color = LocalPreciousMobilePalette.current.error,
            modifier = Modifier.weight(1f),
        )
        if (onSnapClick != null) {
            TextButton(onClick = onSnapClick) {
                Text(stringResource(R.string.history_snap_after), color = LocalPreciousMobilePalette.current.primary)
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
        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = LocalPreciousMobilePalette.current.track),
    )
}

private fun DrawScope.drawOverlapHighlights(
    segments: List<SnapshotSegmentSummary>,
    dayStart: Instant,
    selStartInst: Instant,
    selEndInst: Instant,
    now: Instant,
    overlapColor: Color,
) {
    segments.forEach { seg ->
        val segEnd = seg.endedAt ?: now
        val ovStart = maxOf(seg.startedAt, selStartInst)
        val ovEnd = minOf(segEnd, selEndInst)
        if (ovEnd.isAfter(ovStart)) {
            val ovStartFrac = (Duration.between(dayStart, ovStart).seconds / SECONDS_PER_DAY).coerceIn(0f, 1f)
            val ovEndFrac = (Duration.between(dayStart, ovEnd).seconds / SECONDS_PER_DAY).coerceIn(ovStartFrac, 1f)
            drawRoundRect(
                color = overlapColor,
                topLeft = Offset(ovStartFrac * size.width, 0f),
                size = Size(((ovEndFrac - ovStartFrac) * size.width).coerceAtLeast(OVERLAP_MIN_WIDTH_PX), size.height),
                cornerRadius = CornerRadius(SEGMENT_CORNER_RADIUS_PX, SEGMENT_CORNER_RADIUS_PX),
            )
        }
    }
}

@Composable
internal fun ExistingSegmentsRow(
    selectedDate: LocalDate,
    segments: List<SnapshotSegmentSummary>,
    isRemoval: Boolean,
    is24Hour: Boolean,
    zone: ZoneId,
    onSegmentClick: (SnapshotSegmentSummary) -> Unit,
) {
    val shortDatePattern = stringResource(R.string.history_short_date_pattern)
    val locale = LocalConfiguration.current.locales[0]
    val shortDate = remember(shortDatePattern, locale) { DateTimeFormatter.ofPattern(shortDatePattern, locale) }
    val ongoingLabel = stringResource(R.string.history_segment_ongoing)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.history_existing_segments),
            style = MaterialTheme.typography.labelMedium,
            color = LocalPreciousMobilePalette.current.onSurfaceMuted,
        )
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            segments.forEach { seg ->
                val segStartDate = seg.startedAt.atZone(zone).toLocalDate()
                val startTime = DurationFormat.formatTimeOfDay(seg.startedAt, zone, is24Hour)
                val startText = if (segStartDate != selectedDate) "${shortDate.format(segStartDate)} $startTime" else startTime
                val endText = seg.endedAt?.let { endInst ->
                    val segEndDate = endInst.atZone(zone).toLocalDate()
                    val endTime = DurationFormat.formatTimeOfDay(endInst, zone, is24Hour)
                    if (segEndDate != selectedDate) "${shortDate.format(segEndDate)} $endTime" else endTime
                } ?: ongoingLabel
                AmberChip(label = "$startText - $endText", selected = isRemoval, onClick = { onSegmentClick(seg) })
            }
        }
    }
}

@Composable
internal fun TimeSelectorPairRow(startText: String, endText: String, accent: Color, onEditStart: () -> Unit, onEditEnd: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TimeSelectorCard(stringResource(R.string.history_start_label), startText, accent, Modifier.weight(1f), onEditStart)
        TimeSelectorCard(stringResource(R.string.history_end_label), endText, accent, Modifier.weight(1f), onEditEnd)
    }
}

@Composable
private fun TimeSelectorCard(label: String, timeText: String, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = LocalPreciousMobilePalette.current.surface,
        border = BorderStroke(1.dp, LocalPreciousMobilePalette.current.hairline),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                textAlign = TextAlign.Center,
            )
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
internal fun QuickDurationRow(presetsMinutes: List<Int>, selectedMinutes: Int, onSelectPreset: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.history_quick_duration),
            style = MaterialTheme.typography.labelMedium,
            color = LocalPreciousMobilePalette.current.onSurfaceMuted,
        )
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presetsMinutes.forEach { minutes ->
                AmberChip(label = formatPresetLabel(minutes), selected = selectedMinutes == minutes, onClick = { onSelectPreset(minutes) })
            }
        }
    }
}
