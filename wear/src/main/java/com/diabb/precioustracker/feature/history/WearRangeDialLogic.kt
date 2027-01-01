package com.diabb.precioustracker.feature.history

import androidx.compose.runtime.Immutable
import com.diabb.precioustracker.core.domain.SegmentSummary
import com.diabb.precioustracker.core.domain.WearEngine
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

enum class DialMode {
    ADD,
    REMOVE,
}

enum class DialHandle {
    START,
    END,
}

enum class DialStepPrecision(val minutes: Int) {
    FIVE_MIN(5),
    ONE_MIN(1),
    FIFTEEN_MIN(15),
    ;

    fun next(): DialStepPrecision = when (this) {
        FIVE_MIN -> ONE_MIN
        ONE_MIN -> FIFTEEN_MIN
        FIFTEEN_MIN -> FIVE_MIN
    }
}

enum class DialValidation {
    VALID,
    INVALID_RANGE,
    FUTURE_END,
    OVERLAP,
    NO_WEAR,
}

@Immutable
data class DialArc(val startDegrees: Float, val sweepDegrees: Float)

@Immutable
data class DialPreview(
    val deltaMillis: Long,
    val validation: DialValidation,
    val overlapArcs: List<DialArc> = emptyList(),
    val startInConflict: Boolean = false,
    val endInConflict: Boolean = false,
    val previousDayTargetDate: LocalDate? = null,
) {
    val isValid: Boolean
        get() = validation == DialValidation.VALID && deltaMillis > 0L
}

internal const val MINUTES_PER_HOUR = 60
internal const val MINUTES_PER_DAY = 1_440
internal const val DEGREES_PER_CIRCLE = 360f
internal const val TOP_ANGLE_OFFSET_DEGREES = -90f
private const val SECONDS_PER_MINUTE_F = 60f
private const val DEFAULT_ADD_START_HOUR = 8
private const val DEFAULT_REMOVE_MINUTES = 60L
private const val DEFAULT_SNAP_MINUTES = 5

internal data class ResolvedAddRange(val startInstant: Instant, val endInstant: Instant, val wrapsToPreviousDay: Boolean)

internal sealed interface ResolvedRemoveRange {
    data object InvalidRange : ResolvedRemoveRange
    data object FutureEnd : ResolvedRemoveRange
    data class Candidates(
        val primaryStart: Instant,
        val primaryEnd: Instant,
        val nextDayStart: Instant?,
        val nextDayEnd: Instant?,
        val nextDayEndInFuture: Boolean,
    ) : ResolvedRemoveRange
}

/**
 * Resolves a manual ADD range on [selectedDate].
 *
 * When `endTime < startTime` (overnight session), `selectedDate -> selectedDate + 1` is tried first.
 * If that end falls in the future (e.g. logging last night while viewing today), the range shifts
 * backward to `selectedDate - 1 -> selectedDate` so overnight sessions ending today remain valid.
 */
internal fun resolveAddTimeRange(selectedDate: LocalDate, startTime: LocalTime, endTime: LocalTime, now: Instant, zone: ZoneId): ResolvedAddRange? {
    if (startTime == endTime) return null
    val crossesMidnight = endTime.isBefore(startTime)
    var startDate = selectedDate
    var endDate = if (crossesMidnight) selectedDate.plusDays(1) else selectedDate
    var endInstant = endDate.atTime(endTime).atZone(zone).toInstant()
    var wrapsToPreviousDay = false
    if (crossesMidnight && endInstant.isAfter(now)) {
        startDate = selectedDate.minusDays(1)
        endDate = selectedDate
        endInstant = endDate.atTime(endTime).atZone(zone).toInstant()
        wrapsToPreviousDay = true
    }
    val startInstant = startDate.atTime(startTime).atZone(zone).toInstant()
    return ResolvedAddRange(
        startInstant = startInstant,
        endInstant = endInstant,
        wrapsToPreviousDay = wrapsToPreviousDay,
    )
}

/**
 * Resolves candidate removal windows for a session group attached to [selectedDate].
 *
 * Because overnight sessions remain attached to their start date, a daytime-looking window
 * (e.g. `01:00 -> 03:00`) on a past day may target either [selectedDate] itself or the post-midnight
 * tail on `selectedDate + 1`. Callers evaluate `primary` first and fall back to `nextDay`.
 */
internal fun resolveRemoveTimeRanges(selectedDate: LocalDate, startTime: LocalTime, endTime: LocalTime, now: Instant, zone: ZoneId): ResolvedRemoveRange {
    val today = now.atZone(zone).toLocalDate()
    val crossesMidnight = endTime.isBefore(startTime)
    if (startTime == endTime || (crossesMidnight && !selectedDate.isBefore(today))) {
        return ResolvedRemoveRange.InvalidRange
    }
    val startInstant = selectedDate.atTime(startTime).atZone(zone).toInstant()
    val endDate = if (crossesMidnight) selectedDate.plusDays(1) else selectedDate
    val endInstant = endDate.atTime(endTime).atZone(zone).toInstant()
    if (endInstant.isAfter(now)) {
        return ResolvedRemoveRange.FutureEnd
    }
    val nextDay = selectedDate.plusDays(1)
    val nextStart = if (crossesMidnight) null else nextDay.atTime(startTime).atZone(zone).toInstant()
    val nextEnd = if (crossesMidnight) null else nextDay.atTime(endTime).atZone(zone).toInstant()
    return ResolvedRemoveRange.Candidates(
        primaryStart = startInstant,
        primaryEnd = endInstant,
        nextDayStart = nextStart,
        nextDayEnd = nextEnd,
        nextDayEndInFuture = nextEnd != null && nextEnd.isAfter(now),
    )
}

internal fun timeToMinuteOfDay(time: LocalTime): Int = time.hour * MINUTES_PER_HOUR + time.minute

internal fun minuteOfDayToTime(minuteOfDay: Int): LocalTime {
    val normalized = ((minuteOfDay % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
    return LocalTime.of(normalized / MINUTES_PER_HOUR, normalized % MINUTES_PER_HOUR)
}

internal fun minuteToDialDegrees(minuteOfDay: Int): Float {
    val normalized = ((minuteOfDay % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
    return (normalized.toFloat() / MINUTES_PER_DAY) * DEGREES_PER_CIRCLE + TOP_ANGLE_OFFSET_DEGREES
}

internal fun stepDialTime(current: LocalTime, stepDelta: Int, stepMinutes: Int = DialStepPrecision.FIVE_MIN.minutes, maxMinuteToday: Int? = null): LocalTime {
    if (stepDelta == 0) return current.withSecond(0).withNano(0)
    val step = stepMinutes.coerceAtLeast(1)
    val curMin = timeToMinuteOfDay(current)
    val targetMin = if (stepDelta > 0) {
        ((curMin / step) + stepDelta) * step
    } else {
        (((curMin + step - 1) / step) + stepDelta) * step
    }
    return if (maxMinuteToday != null) {
        val clamped = targetMin.coerceIn(0, maxMinuteToday.coerceIn(0, MINUTES_PER_DAY - 1))
        minuteOfDayToTime(clamped)
    } else {
        minuteOfDayToTime(targetMin)
    }
}

internal fun angleToDialTime(clockwiseDegreesFromTop: Float, stepMinutes: Int = DialStepPrecision.FIVE_MIN.minutes, maxMinuteToday: Int? = null): LocalTime {
    val step = stepMinutes.coerceAtLeast(1)
    val normalizedDeg = ((clockwiseDegreesFromTop % DEGREES_PER_CIRCLE) + DEGREES_PER_CIRCLE) % DEGREES_PER_CIRCLE
    val rawMinutes = (normalizedDeg / DEGREES_PER_CIRCLE) * MINUTES_PER_DAY
    val snapped = ((rawMinutes / step).roundToInt() * step) % MINUTES_PER_DAY
    val resultMin = if (maxMinuteToday != null) {
        snapped.coerceIn(0, maxMinuteToday.coerceIn(0, MINUTES_PER_DAY - 1))
    } else {
        snapped
    }
    return minuteOfDayToTime(resultMin)
}

internal fun selectionToDialArc(start: LocalTime, end: LocalTime): DialArc? {
    val startMin = timeToMinuteOfDay(start)
    val endMin = timeToMinuteOfDay(end)
    if (startMin == endMin) return null
    val sweepMin = (endMin - startMin + MINUTES_PER_DAY) % MINUTES_PER_DAY
    return DialArc(
        startDegrees = minuteToDialDegrees(startMin),
        sweepDegrees = (sweepMin.toFloat() / MINUTES_PER_DAY) * DEGREES_PER_CIRCLE,
    )
}

// Projects instants using zoned wall-clock LocalTime so arcs stay aligned with the 24h dial ticks
// across DST transitions, while preview deltaMillis still reflects true elapsed duration.
private fun instantRangeToDialArc(start: Instant, end: Instant, zone: ZoneId, minVisibleSeconds: Long = 1L): DialArc? {
    val elapsedSeconds = ChronoUnit.SECONDS.between(start, end)
    if (elapsedSeconds < minVisibleSeconds) return null
    val startZoned = start.atZone(zone)
    val endZoned = end.atZone(zone)
    val startMin = timeToMinuteOfDay(startZoned.toLocalTime()) + startZoned.second / SECONDS_PER_MINUTE_F
    val endMin = timeToMinuteOfDay(endZoned.toLocalTime()) + endZoned.second / SECONDS_PER_MINUTE_F
    val rawSweepMin = (endMin - startMin + MINUTES_PER_DAY) % MINUTES_PER_DAY
    val sweepMin = when {
        rawSweepMin > 0f -> rawSweepMin.coerceIn(1f, MINUTES_PER_DAY.toFloat())
        startZoned.toLocalDate() != endZoned.toLocalDate() -> MINUTES_PER_DAY.toFloat()
        else -> (elapsedSeconds.toFloat() / SECONDS_PER_MINUTE_F).coerceIn(1f, MINUTES_PER_DAY.toFloat())
    }
    return DialArc(
        startDegrees = (startMin / MINUTES_PER_DAY) * DEGREES_PER_CIRCLE + TOP_ANGLE_OFFSET_DEGREES,
        sweepDegrees = (sweepMin / MINUTES_PER_DAY) * DEGREES_PER_CIRCLE,
    )
}

internal fun segmentsToDialArcs(
    segments: List<SegmentSummary>,
    mode: DialMode,
    selectedDate: LocalDate,
    now: Instant,
    zone: ZoneId,
    wrappedAddWindowStart: Instant? = null,
): List<DialArc> {
    val dayStart = selectedDate.atStartOfDay(zone).toInstant()
    val dayEnd = selectedDate.plusDays(1).atStartOfDay(zone).toInstant()
    val addWindowStart = if (wrappedAddWindowStart != null && wrappedAddWindowStart.isBefore(dayStart)) {
        wrappedAddWindowStart
    } else {
        dayStart
    }
    return segments.mapNotNull { seg ->
        val rawEnd = (seg.endedAt ?: now).coerceAtLeast(seg.startedAt)
        val startsBeforeDay = seg.startedAt.isBefore(dayStart)
        val effectiveStart = when {
            mode == DialMode.ADD -> maxOf(seg.startedAt, addWindowStart)
            startsBeforeDay -> dayStart
            else -> seg.startedAt
        }
        val effectiveEnd = if (mode == DialMode.ADD || startsBeforeDay) minOf(rawEnd, dayEnd) else rawEnd
        instantRangeToDialArc(
            start = effectiveStart,
            end = effectiveEnd,
            zone = zone,
            minVisibleSeconds = MINUTES_PER_HOUR.toLong(),
        )
    }
}

internal fun defaultDialRange(
    mode: DialMode,
    selectedDate: LocalDate,
    today: LocalDate,
    now: Instant,
    zone: ZoneId,
    segments: List<SegmentSummary>,
    goalHours: Int,
): Pair<LocalTime, LocalTime> {
    val nowTime = now.atZone(zone).toLocalTime().withSecond(0).withNano(0)
    return when (mode) {
        DialMode.ADD -> defaultAddDialRange(selectedDate, today, nowTime, goalHours)
        DialMode.REMOVE -> defaultRemoveDialRange(selectedDate, today, now, nowTime, zone, segments)
    }
}

private fun defaultAddDialRange(selectedDate: LocalDate, today: LocalDate, nowTime: LocalTime, goalHours: Int): Pair<LocalTime, LocalTime> {
    val defaultStart = LocalTime.of(DEFAULT_ADD_START_HOUR, 0)
    val start = if (selectedDate == today && nowTime.isBefore(defaultStart.plusMinutes(DEFAULT_SNAP_MINUTES.toLong()))) {
        val flooredNow = floorToDefaultStep(nowTime)
        if (!flooredNow.isBefore(LocalTime.of(1, 0))) flooredNow.minusHours(1) else LocalTime.MIDNIGHT
    } else {
        defaultStart
    }
    val rawEnd = defaultManualEndTime(
        selectedDate = selectedDate,
        today = today,
        startTime = start,
        goalHours = goalHours,
        nowTime = nowTime,
    )
    val flooredEnd = floorToDefaultStep(rawEnd)
    val end = if (selectedDate == today && !flooredEnd.isAfter(start) && rawEnd.isAfter(start)) {
        rawEnd
    } else {
        flooredEnd
    }
    return start to end
}

private fun defaultRemoveDialRange(
    selectedDate: LocalDate,
    today: LocalDate,
    now: Instant,
    nowTime: LocalTime,
    zone: ZoneId,
    segments: List<SegmentSummary>,
): Pair<LocalTime, LocalTime> {
    val latest = segments.maxByOrNull { it.endedAt ?: now }
    if (latest == null) {
        val start = floorToDefaultStep(defaultRemoveStartTime(selectedDate, today, nowTime))
        val end = floorToDefaultStep(defaultRemoveEndTime(selectedDate, today, start, nowTime))
        return start to end
    }
    val segStart = latest.startedAt
    val segEnd = (latest.endedAt ?: now).coerceAtLeast(segStart)
    val segEndTime = segEnd.atZone(zone).toLocalTime().withSecond(0).withNano(0)
    val segDurationMin = ChronoUnit.MINUTES.between(segStart, segEnd).coerceAtLeast(0L)
    val flooredEnd = floorToDefaultStep(segEndTime)
    val trimSeconds = ((segEndTime.minute % DEFAULT_SNAP_MINUTES) * MINUTES_PER_HOUR + segEndTime.second).toLong()
    val flooredEndInstant = segEnd.minusSeconds(trimSeconds)
    val endTime = if (segDurationMin >= DEFAULT_SNAP_MINUTES && !flooredEndInstant.isBefore(segStart)) {
        flooredEnd
    } else {
        segEndTime
    }
    val startTime = if (segDurationMin >= DEFAULT_REMOVE_MINUTES) {
        endTime.minusMinutes(DEFAULT_REMOVE_MINUTES)
    } else {
        floorToDefaultStep(segStart.atZone(zone).toLocalTime())
    }
    return startTime to endTime
}

private fun floorToDefaultStep(time: LocalTime): LocalTime {
    val minute = (time.minute / DEFAULT_SNAP_MINUTES) * DEFAULT_SNAP_MINUTES
    return LocalTime.of(time.hour, minute)
}

internal fun computeDialPreview(
    mode: DialMode,
    selectedDate: LocalDate,
    startTime: LocalTime,
    endTime: LocalTime,
    now: Instant,
    zone: ZoneId,
    segments: List<SegmentSummary>,
): DialPreview = when (mode) {
    DialMode.ADD -> computeAddPreview(selectedDate, startTime, endTime, now, zone, segments)
    DialMode.REMOVE -> computeRemovePreview(selectedDate, startTime, endTime, now, zone, segments)
}

private data class AddOverlapDetails(val arcs: List<DialArc>, val startInConflict: Boolean, val endInConflict: Boolean)

private fun computeAddOverlapDetails(
    segments: List<SegmentSummary>,
    startInstant: Instant,
    endInstant: Instant,
    zone: ZoneId,
    now: Instant,
): AddOverlapDetails {
    if (!endInstant.isAfter(startInstant)) return AddOverlapDetails(emptyList(), startInConflict = false, endInConflict = false)
    val arcs = mutableListOf<DialArc>()
    var startHits = false
    var endHits = false
    segments.forEach { seg ->
        val segStart = seg.startedAt
        val segEnd = (seg.endedAt ?: now).coerceAtLeast(segStart)
        val overlapStart = maxOf(startInstant, segStart)
        val overlapEnd = minOf(endInstant, segEnd)
        if (overlapEnd.isAfter(overlapStart)) {
            instantRangeToDialArc(overlapStart, overlapEnd, zone)?.let(arcs::add)
            val encloses = startInstant.isBefore(segStart) && endInstant.isAfter(segEnd)
            if (encloses || (!startInstant.isBefore(segStart) && startInstant.isBefore(segEnd))) {
                startHits = true
            }
            if (encloses || (endInstant.isAfter(segStart) && !endInstant.isAfter(segEnd))) {
                endHits = true
            }
        }
    }
    return AddOverlapDetails(arcs = arcs, startInConflict = startHits, endInConflict = endHits)
}

private fun computeAddPreview(
    selectedDate: LocalDate,
    startTime: LocalTime,
    endTime: LocalTime,
    now: Instant,
    zone: ZoneId,
    segments: List<SegmentSummary>,
): DialPreview {
    val resolved = resolveAddTimeRange(selectedDate, startTime, endTime, now, zone)
        ?: return DialPreview(0L, DialValidation.INVALID_RANGE)
    val durationMillis = (resolved.endInstant.toEpochMilli() - resolved.startInstant.toEpochMilli()).coerceAtLeast(0L)
    val overlap = computeAddOverlapDetails(segments, resolved.startInstant, resolved.endInstant, zone, now)
    val isFuture = resolved.endInstant.isAfter(now)
    val validation = when {
        !resolved.endInstant.isAfter(resolved.startInstant) -> DialValidation.INVALID_RANGE
        isFuture -> DialValidation.FUTURE_END
        overlap.arcs.isNotEmpty() -> DialValidation.OVERLAP
        else -> DialValidation.VALID
    }
    return DialPreview(
        deltaMillis = durationMillis,
        validation = validation,
        overlapArcs = overlap.arcs,
        startInConflict = overlap.startInConflict,
        endInConflict = isFuture || overlap.endInConflict,
    )
}

private fun computeRemovePreview(
    selectedDate: LocalDate,
    startTime: LocalTime,
    endTime: LocalTime,
    now: Instant,
    zone: ZoneId,
    segments: List<SegmentSummary>,
): DialPreview = when (val resolved = resolveRemoveTimeRanges(selectedDate, startTime, endTime, now, zone)) {
    ResolvedRemoveRange.InvalidRange -> DialPreview(0L, DialValidation.INVALID_RANGE)
    ResolvedRemoveRange.FutureEnd -> DialPreview(0L, DialValidation.FUTURE_END, endInConflict = true)
    is ResolvedRemoveRange.Candidates -> evaluateRemoveCandidates(selectedDate, resolved, now, zone, segments)
}

private fun evaluateRemoveCandidates(
    selectedDate: LocalDate,
    resolved: ResolvedRemoveRange.Candidates,
    now: Instant,
    zone: ZoneId,
    segments: List<SegmentSummary>,
): DialPreview {
    val primaryOverlap = WearEngine.computeOverlapMillis(segments, resolved.primaryStart, resolved.primaryEnd, now)
    val nextStart = resolved.nextDayStart
    val nextEnd = resolved.nextDayEnd
    return when {
        primaryOverlap > 0L -> {
            val dayStart = selectedDate.atStartOfDay(zone).toInstant()
            val hitsSelectedDay = segments.any { seg ->
                !seg.startedAt.isBefore(dayStart) &&
                    WearEngine.computeOverlapMillis(listOf(seg), resolved.primaryStart, resolved.primaryEnd, now) > 0L
            }
            val previousDayTarget = if (!hitsSelectedDay) {
                segments.firstOrNull { seg ->
                    seg.startedAt.isBefore(dayStart) &&
                        WearEngine.computeOverlapMillis(listOf(seg), resolved.primaryStart, resolved.primaryEnd, now) > 0L
                }?.startedAt?.atZone(zone)?.toLocalDate()
            } else {
                null
            }
            DialPreview(
                deltaMillis = primaryOverlap,
                validation = DialValidation.VALID,
                previousDayTargetDate = previousDayTarget,
            )
        }
        nextStart == null || nextEnd == null -> DialPreview(deltaMillis = 0L, validation = DialValidation.NO_WEAR)
        resolved.nextDayEndInFuture -> {
            // Only report FUTURE_END when the post-midnight window actually intersects active overnight
            // wear before now; daytime-only past days with no wear in that slot must still show NO_WEAR.
            val hitsOvernightWear = nextStart.isBefore(now) &&
                WearEngine.computeOverlapMillis(segments, nextStart, now, now) > 0L
            if (hitsOvernightWear) {
                DialPreview(deltaMillis = 0L, validation = DialValidation.FUTURE_END, endInConflict = true)
            } else {
                DialPreview(deltaMillis = 0L, validation = DialValidation.NO_WEAR)
            }
        }
        else -> {
            val nextOverlap = WearEngine.computeOverlapMillis(segments, nextStart, nextEnd, now)
            if (nextOverlap > 0L) {
                DialPreview(deltaMillis = nextOverlap, validation = DialValidation.VALID)
            } else {
                DialPreview(deltaMillis = 0L, validation = DialValidation.NO_WEAR)
            }
        }
    }
}
