package com.diabb.precioustracker.shared.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

data class DurationBucket(val label: String, val count: Int, val level: BucketLevel)

enum class BucketLevel {
    LOW,
    MID,
    HIGH,
}

data class SessionLogEntry(val date: LocalDate, val totalMillis: Long, val deltaMillis: Long, val goalReached: Boolean, val isToday: Boolean)

data class HistoryTelemetryStats(
    val stdDevMillis: Long,
    val medianMillis: Long,
    val iqrLowMillis: Long,
    val iqrHighMillis: Long,
    val p90Millis: Long,
    val cvPercent: Double,
    val ewma7Millis: Long,
    val ma14Millis: Long,
    val ma30Millis: Long,
    val linearSlopeMinutesPerWeek: Double,
    val rSquared: Double,
    val adherence14hPercent: Double,
    val overtime16hDays: Int,
    val maxPauseMillis: Long,
    val heatmap90d: List<Int>,
    val hourlyWearProbability: List<Int>,
    val durationBuckets: List<DurationBucket>,
    val startStdDevMinutes: Int?,
    val endStdDevMinutes: Int?,
    val medianPauseMillis: Long,
    val nocturnalSharePercent: Double,
    val scheduleEntropy: Double,
    val recentLog: List<SessionLogEntry>,
    val analyzedDays: Int,
)

object HistoryTelemetryAnalytics {
    private const val MILLIS_PER_MINUTE = 60_000.0
    private const val MILLIS_PER_MINUTE_LONG = 60_000L
    private const val MINUTES_PER_DAY = 1440
    private const val MINUTES_PER_HOUR = 60
    private const val HOURS_PER_DAY = 24
    private const val TWO_PI = 2.0 * PI
    private const val CIRCULAR_VARIANCE_FACTOR = -2.0
    private const val CIRCULAR_EPSILON = 1e-6
    private const val PERCENT_SCALE = 100.0
    private const val EWMA_WINDOW = 7
    private const val MA_14_WINDOW = 14
    private const val MA_30_WINDOW = 30
    private const val RECENT_LOG_DAYS = 5
    private const val DAYS_PER_WEEK = 7.0
    private const val NOCTURNAL_START_HOUR = 22
    private const val NOCTURNAL_END_HOUR = 6
    private const val HOURS_12 = 12L
    private const val HOURS_13 = 13L
    private const val HOURS_14 = 14L
    private const val HOURS_15 = 15L
    private const val HOURS_16 = 16L
    private const val P25 = 0.25
    private const val P50 = 0.50
    private const val P75 = 0.75
    private const val P90 = 0.90
    private const val LEVEL_EMPTY = 0
    private const val LEVEL_MISS = 1
    private const val LEVEL_NEAR = 2
    private const val LEVEL_GOAL = 3
    private const val LEVEL_TODAY = 4
    private const val NEAR_GOAL_RATIO = 0.85

    fun compute(
        dailySummaries: List<SnapshotDaySummary>,
        today: LocalDate,
        zone: ZoneId,
        goalHours: Int,
        windowDays: Int = DomainConstants.WINDOW_90_DAYS,
    ): HistoryTelemetryStats? {
        val goalMillis = goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
        val windowStart = today.minusDays((windowDays - 1).toLong())
        val analyzed = dailySummaries
            .filter { it.totalMillis > 0L && !it.date.isAfter(today) && !it.date.isBefore(windowStart) }
            .sortedBy { it.date }
        if (analyzed.isEmpty()) return null

        val evaluated = analyzed.filter { !it.date.isEqual(today) || it.goalReached }
        val series = if (evaluated.isNotEmpty()) evaluated else analyzed
        val durations = series.map { it.totalMillis }
        val sortedDurations = durations.sorted()

        val mean = durations.average()
        val stdDev = computeStdDev(durations, mean)
        val cvPercent = if (mean > 0.0) (stdDev / mean) * PERCENT_SCALE else 0.0
        val (slopeMinPerWeek, rSquared) = computeLinearTrend(durations)

        val adherence14h = (durations.count { it >= HOURS_14 * DomainConstants.MILLIS_PER_HOUR } * PERCENT_SCALE) / durations.size
        val overtime16h = durations.count { it >= HOURS_16 * DomainConstants.MILLIS_PER_HOUR }

        val pauseStats = computePauseStats(analyzed)
        val (startStdMin, endStdMin) = computeCircularStdDevs(analyzed, zone)
        val hourlyProbs = computeHourlyProbability(analyzed, zone)
        val nocturnalShare = computeNocturnalShare(hourlyProbs)
        val entropy = computeNormalizedEntropy(hourlyProbs)

        val heatmap = computeHeatmap90d(dailySummaries, today, goalMillis)
        val buckets = computeDurationBuckets(durations)
        val recentLog = computeRecentLog(dailySummaries, today, goalMillis)

        return HistoryTelemetryStats(
            stdDevMillis = stdDev.roundToLong(),
            medianMillis = percentile(sortedDurations, P50),
            iqrLowMillis = percentile(sortedDurations, P25),
            iqrHighMillis = percentile(sortedDurations, P75),
            p90Millis = percentile(sortedDurations, P90),
            cvPercent = cvPercent,
            ewma7Millis = computeEwma(durations, EWMA_WINDOW),
            ma14Millis = durations.takeLast(MA_14_WINDOW).average().roundToLong(),
            ma30Millis = durations.takeLast(MA_30_WINDOW).average().roundToLong(),
            linearSlopeMinutesPerWeek = slopeMinPerWeek,
            rSquared = rSquared,
            adherence14hPercent = adherence14h,
            overtime16hDays = overtime16h,
            maxPauseMillis = pauseStats.maxPauseMillis,
            heatmap90d = heatmap,
            hourlyWearProbability = hourlyProbs,
            durationBuckets = buckets,
            startStdDevMinutes = startStdMin,
            endStdDevMinutes = endStdMin,
            medianPauseMillis = pauseStats.medianPauseMillis,
            nocturnalSharePercent = nocturnalShare,
            scheduleEntropy = entropy,
            recentLog = recentLog,
            analyzedDays = analyzed.size,
        )
    }

    private fun computeStdDev(values: List<Long>, mean: Double): Double {
        if (values.size < 2) return 0.0
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return sqrt(variance)
    }

    private fun percentile(sorted: List<Long>, p: Double): Long {
        if (sorted.isEmpty()) return 0L
        if (sorted.size == 1) return sorted.first()
        val index = p * (sorted.size - 1)
        val lower = index.toInt()
        val upper = (lower + 1).coerceAtMost(sorted.lastIndex)
        val weight = index - lower
        return (sorted[lower] * (1.0 - weight) + sorted[upper] * weight).roundToLong()
    }

    private fun computeEwma(values: List<Long>, window: Int): Long {
        if (values.isEmpty()) return 0L
        val alpha = 2.0 / (window + 1.0)
        var acc = values.first().toDouble()
        for (i in 1 until values.size) {
            acc = alpha * values[i] + (1.0 - alpha) * acc
        }
        return acc.roundToLong()
    }

    private fun computeLinearTrend(values: List<Long>): Pair<Double, Double> {
        val n = values.size
        if (n < 2) return 0.0 to 0.0
        val meanX = (n - 1) / 2.0
        val meanY = values.average()
        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for (i in 0 until n) {
            val dx = i - meanX
            val dy = values[i] - meanY
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }
        if (sxx <= 0.0) return 0.0 to 0.0
        val slopePerDay = sxy / sxx
        val slopeMinPerWeek = (slopePerDay / MILLIS_PER_MINUTE) * DAYS_PER_WEEK
        val rSquared = if (syy > 0.0) ((sxy * sxy) / (sxx * syy)).coerceIn(0.0, 1.0) else 0.0
        return slopeMinPerWeek to rSquared
    }

    private data class PauseStats(val maxPauseMillis: Long, val medianPauseMillis: Long)

    private fun computePauseStats(days: List<SnapshotDaySummary>): PauseStats {
        val pauses = mutableListOf<Long>()
        for (day in days) {
            val segments = day.sessions.flatMap { it.segments }.sortedBy { it.startedAt }
            for (i in 0 until segments.lastIndex) {
                val prevEnd = segments[i].endedAt ?: continue
                val nextStart = segments[i + 1].startedAt
                if (nextStart.isAfter(prevEnd)) {
                    pauses.add(nextStart.toEpochMilli() - prevEnd.toEpochMilli())
                }
            }
        }
        if (pauses.isEmpty()) return PauseStats(0L, 0L)
        pauses.sort()
        return PauseStats(
            maxPauseMillis = pauses.last(),
            medianPauseMillis = percentile(pauses, P50),
        )
    }

    private fun computeCircularStdDevs(days: List<SnapshotDaySummary>, zone: ZoneId): Pair<Int?, Int?> {
        val starts = mutableListOf<Int>()
        val ends = mutableListOf<Int>()
        for (day in days) {
            val segments = day.sessions.flatMap { it.segments }.sortedBy { it.startedAt }
            segments.firstOrNull()?.startedAt?.let { starts.add(minuteOfDay(it, zone)) }
            segments.mapNotNull { it.endedAt }.maxOrNull()?.let { ends.add(minuteOfDay(it, zone)) }
        }
        return circularStdDevMinutes(starts) to circularStdDevMinutes(ends)
    }

    private fun minuteOfDay(instant: Instant, zone: ZoneId): Int {
        val local = instant.atZone(zone).toLocalTime()
        return local.hour * MINUTES_PER_HOUR + local.minute
    }

    private fun circularStdDevMinutes(minutes: List<Int>): Int? {
        if (minutes.size < 2) return null
        var sinSum = 0.0
        var cosSum = 0.0
        for (m in minutes) {
            val angle = (m.toDouble() / MINUTES_PER_DAY) * TWO_PI
            sinSum += sin(angle)
            cosSum += cos(angle)
        }
        val r = hypot(sinSum, cosSum) / minutes.size
        if (r < CIRCULAR_EPSILON) return null
        val clampedR = r.coerceIn(CIRCULAR_EPSILON, 1.0)
        val stdRadians = sqrt(CIRCULAR_VARIANCE_FACTOR * ln(clampedR))
        val stdMinutes = (stdRadians / TWO_PI) * MINUTES_PER_DAY
        return stdMinutes.roundToInt()
    }

    private fun computeHourlyProbability(days: List<SnapshotDaySummary>, zone: ZoneId): List<Int> {
        val counts = IntArray(HOURS_PER_DAY)
        val total = days.size
        for (day in days) {
            val covered = BooleanArray(HOURS_PER_DAY)
            val segments = day.sessions.flatMap { it.segments }
            for (segment in segments) {
                val end = segment.endedAt
                if (end != null && end.isAfter(segment.startedAt)) {
                    markCoveredHours(segment.startedAt, end, zone, covered)
                }
            }
            for (h in 0 until HOURS_PER_DAY) {
                if (covered[h]) counts[h]++
            }
        }
        return counts.map { ((it * PERCENT_SCALE) / total).roundToInt().coerceIn(0, 100) }
    }

    private fun markCoveredHours(start: Instant, end: Instant, zone: ZoneId, covered: BooleanArray) {
        val startLocal = start.atZone(zone).toLocalTime()
        val startHour = startLocal.hour
        val durationMin = ((end.toEpochMilli() - start.toEpochMilli()) / MILLIS_PER_MINUTE_LONG).toInt().coerceAtMost(MINUTES_PER_DAY)
        val startTotalMin = startHour * MINUTES_PER_HOUR + startLocal.minute
        val steps = (durationMin / MINUTES_PER_HOUR).coerceAtLeast(1)
        for (step in 0..steps) {
            val hour = ((startTotalMin + step * MINUTES_PER_HOUR) / MINUTES_PER_HOUR) % HOURS_PER_DAY
            covered[hour] = true
        }
    }

    private fun computeNocturnalShare(hourlyProbs: List<Int>): Double {
        val total = hourlyProbs.sum()
        if (total == 0) return 0.0
        val nightSum = hourlyProbs.indices
            .filter { it >= NOCTURNAL_START_HOUR || it < NOCTURNAL_END_HOUR }
            .sumOf { hourlyProbs[it] }
        return (nightSum * PERCENT_SCALE) / total
    }

    private fun computeNormalizedEntropy(hourlyProbs: List<Int>): Double {
        val total = hourlyProbs.sum().toDouble()
        if (total <= 0.0) return 0.0
        var h = 0.0
        for (v in hourlyProbs) {
            if (v > 0) {
                val p = v / total
                h -= p * ln(p)
            }
        }
        return (h / ln(HOURS_PER_DAY.toDouble())).coerceIn(0.0, 1.0)
    }

    private fun computeHeatmap90d(dailySummaries: List<SnapshotDaySummary>, today: LocalDate, goalMillis: Long): List<Int> {
        val byDate = dailySummaries.associateBy { it.date }
        val nearThreshold = (goalMillis * NEAR_GOAL_RATIO).roundToLong()
        return (DomainConstants.WINDOW_90_DAYS - 1 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val summary = byDate[date]
            when {
                date.isEqual(today) -> LEVEL_TODAY
                summary == null || summary.totalMillis <= 0L -> LEVEL_EMPTY
                summary.goalReached -> LEVEL_GOAL
                summary.totalMillis >= nearThreshold -> LEVEL_NEAR
                else -> LEVEL_MISS
            }
        }
    }

    private fun computeDurationBuckets(durations: List<Long>): List<DurationBucket> {
        val h12 = HOURS_12 * DomainConstants.MILLIS_PER_HOUR
        val h13 = HOURS_13 * DomainConstants.MILLIS_PER_HOUR
        val h14 = HOURS_14 * DomainConstants.MILLIS_PER_HOUR
        val h15 = HOURS_15 * DomainConstants.MILLIS_PER_HOUR
        val h16 = HOURS_16 * DomainConstants.MILLIS_PER_HOUR
        return listOf(
            DurationBucket("<12h", durations.count { it < h12 }, BucketLevel.LOW),
            DurationBucket("12-13", durations.count { it in h12 until h13 }, BucketLevel.LOW),
            DurationBucket("13-14", durations.count { it in h13 until h14 }, BucketLevel.MID),
            DurationBucket("14-15", durations.count { it in h14 until h15 }, BucketLevel.MID),
            DurationBucket("15-16", durations.count { it in h15 until h16 }, BucketLevel.HIGH),
            DurationBucket(">16h", durations.count { it >= h16 }, BucketLevel.HIGH),
        )
    }

    private fun computeRecentLog(dailySummaries: List<SnapshotDaySummary>, today: LocalDate, goalMillis: Long): List<SessionLogEntry> = dailySummaries
        .filter { !it.date.isAfter(today) && (it.totalMillis > 0L || it.date.isEqual(today)) }
        .sortedByDescending { it.date }
        .take(RECENT_LOG_DAYS)
        .map {
            SessionLogEntry(
                date = it.date,
                totalMillis = it.totalMillis,
                deltaMillis = it.totalMillis - goalMillis,
                goalReached = it.goalReached,
                isToday = it.date.isEqual(today),
            )
        }

    fun formatSignedMinutes(deltaMillis: Long): String {
        val minutes = (deltaMillis / MILLIS_PER_MINUTE_LONG).toInt()
        return if (minutes >= 0) "+${minutes}m" else "-${abs(minutes)}m"
    }

    internal fun circularMeanDebug(minutes: List<Int>): Int? {
        if (minutes.isEmpty()) return null
        val sinSum = minutes.sumOf { sin((it.toDouble() / MINUTES_PER_DAY) * TWO_PI) }
        val cosSum = minutes.sumOf { cos((it.toDouble() / MINUTES_PER_DAY) * TWO_PI) }
        if (hypot(sinSum, cosSum) / minutes.size < CIRCULAR_EPSILON) return null
        var angle = atan2(sinSum, cosSum)
        if (angle < 0.0) angle += TWO_PI
        return ((angle / TWO_PI) * MINUTES_PER_DAY).roundToInt() % MINUTES_PER_DAY
    }
}
