@file:Suppress("MatchingDeclarationName")

package com.diabb.precioustracker.mobile.feature.history

import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotSegmentSummary
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal const val SECONDS_PER_DAY = 86_400f
internal const val MINUTES_PER_HOUR = 60
internal const val MINUTES_PER_DAY = 24 * 60
internal const val QUARTER_HOUR_MINUTES = 15
internal const val MAX_QUARTER_SLOT = 95
internal const val MILLIS_PER_MINUTE = 60_000L

private const val DEFAULT_ADD_DURATION_HOURS = 2
private const val DEFAULT_START_HOUR = 8
private const val DEFAULT_END_HOUR = 12
private const val DEFAULT_REMOVE_END_HOUR = 9
private const val DEFAULT_REMOVE_LOOKBACK_SECONDS = 3_600L
private const val PRESET_15M = 15
private const val PRESET_30M = 30
private const val PRESET_1H = 60
private const val PRESET_2H = 120
private const val PRESET_4H = 240
private const val PRESET_8H = 480

internal fun resolveEditorError(isInvalidOrder: Boolean, isFuture: Boolean, isRemoval: Boolean, hasConflict: Boolean, overlapMillis: Long): Int? = when {
    isInvalidOrder -> R.string.msg_command_invalid_range
    isFuture -> R.string.msg_command_future_end
    hasConflict -> R.string.msg_command_overlap
    isRemoval && overlapMillis == 0L -> R.string.msg_command_no_overlap
    else -> null
}

internal fun computeOverlapMillis(startMs: Long, endMs: Long, segments: List<SnapshotSegmentSummary>, nowMs: Long): Long {
    if (endMs <= startMs) return 0L
    return segments.sumOf { seg ->
        val segStart = seg.startedAt.toEpochMilli()
        val segEnd = (seg.endedAt?.toEpochMilli() ?: nowMs).coerceAtLeast(segStart)
        (minOf(endMs, segEnd) - maxOf(startMs, segStart)).coerceAtLeast(0L)
    }
}

internal fun computeProjectedDayTotalMillis(
    currentDayTotalMillis: Long,
    selectedDate: LocalDate,
    startMs: Long,
    endMs: Long,
    isRemoval: Boolean,
    segments: List<SnapshotSegmentSummary>,
    nowMs: Long,
    zone: ZoneId,
): Long {
    if (endMs <= startMs) return currentDayTotalMillis
    val dayStartMs = selectedDate.atStartOfDay(zone).toInstant().toEpochMilli()
    val dayEndMs = selectedDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val clampedStart = maxOf(startMs, dayStartMs)
    val clampedEnd = minOf(endMs, dayEndMs)
    if (clampedEnd <= clampedStart) return currentDayTotalMillis

    return if (isRemoval) {
        val removedOnDay = computeOverlapMillis(clampedStart, clampedEnd, segments, nowMs)
        (currentDayTotalMillis - removedOnDay).coerceAtLeast(0L)
    } else {
        currentDayTotalMillis + (clampedEnd - clampedStart)
    }
}

internal fun computeSnapAfterRange(
    startMs: Long,
    endMs: Long,
    segments: List<SnapshotSegmentSummary>,
    nowMs: Long,
    zone: ZoneId,
): Pair<LocalTime, LocalTime>? {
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

internal fun computeInitialRange(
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

internal fun computeSegmentClickRange(seg: SnapshotSegmentSummary, isRemoval: Boolean, zone: ZoneId): Pair<LocalTime, LocalTime> {
    val segEnd = (seg.endedAt ?: Instant.now()).atZone(zone).toLocalTime()
    return if (isRemoval) {
        seg.startedAt.atZone(zone).toLocalTime() to segEnd
    } else {
        val endMin = (segEnd.hour * MINUTES_PER_HOUR + segEnd.minute + DEFAULT_ADD_DURATION_HOURS * MINUTES_PER_HOUR) % MINUTES_PER_DAY
        segEnd to LocalTime.of(endMin / MINUTES_PER_HOUR, endMin % MINUTES_PER_HOUR)
    }
}

internal fun computeDurationPresets(isRemoval: Boolean, goalHours: Int): List<Int> = if (isRemoval) {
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

internal fun formatConflictingSegment(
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

internal fun formatPresetLabel(minutes: Int): String = if (minutes < MINUTES_PER_HOUR) "${minutes}m" else "${minutes / MINUTES_PER_HOUR}h"
