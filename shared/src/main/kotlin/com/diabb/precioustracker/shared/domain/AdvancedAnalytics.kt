package com.diabb.precioustracker.shared.domain

import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

data class SpermTestCompliance(
    val testId: Long,
    val windowDays: Int,
    val trackedDays: Int,
    val goalMetDays: Int,
    val successRatePercent: Int,
    val averageDailyMillis: Long,
)

data class MonthlyStatsPoint(
    val yearMonth: YearMonth,
    val trackedDays: Int,
    val evaluatedDays: Int,
    val goalMetDays: Int,
    val successRatePercent: Int,
    val totalWornMillis: Long,
    val averageActiveDayMillis: Long,
    val deltaSuccessRateVsPrevious: Int?,
)

data class WeekdayStatsPoint(val dayOfWeek: DayOfWeek, val evaluatedDays: Int, val goalMetDays: Int, val successRatePercent: Int, val averageMillis: Long)

data class WearProfileStats(
    val weekdayStats: List<WeekdayStatsPoint>,
    val averageStartMinuteOfDay: Int?,
    val averageEndMinuteOfDay: Int?,
    val averageDailyPauseMillis: Long,
    val averagePausesPerDay: Double,
    val analyzedDays: Int,
)

object AdvancedAnalytics {
    private const val MINUTES_PER_DAY = 1440
    private const val MINUTES_PER_HOUR = 60
    private const val PERCENT_SCALE = 100f
    private const val DEFAULT_MAX_MONTHS = 12
    private const val CIRCULAR_EPSILON = 1e-6
    private const val TWO_PI = 2.0 * PI

    fun computeSpermTestCompliance(
        dailySummaries: List<SnapshotDaySummary>,
        spermTests: List<SnapshotSpermTest>,
        zone: ZoneId,
        windowDays: Int = DomainConstants.WINDOW_90_DAYS,
    ): Map<Long, SpermTestCompliance> {
        if (windowDays <= 0 || dailySummaries.isEmpty() || spermTests.isEmpty()) return emptyMap()
        val result = linkedMapOf<Long, SpermTestCompliance>()
        for (test in spermTests) {
            val testDate = Instant.ofEpochMilli(test.dateEpochMs).atZone(zone).toLocalDate()
            val windowStart = testDate.minusDays(windowDays.toLong())
            val windowEnd = testDate.minusDays(1L)
            val priorDays = dailySummaries.filter {
                it.totalMillis > 0L && !it.date.isBefore(windowStart) && !it.date.isAfter(windowEnd)
            }
            if (priorDays.isEmpty()) continue
            val goalMetDays = priorDays.count { it.goalReached }
            val trackedDays = priorDays.size
            val totalMillis = priorDays.sumOf { it.totalMillis }
            val rate = ((goalMetDays * PERCENT_SCALE) / trackedDays).roundToInt().coerceIn(0, 100)
            result[test.id] = SpermTestCompliance(
                testId = test.id,
                windowDays = windowDays,
                trackedDays = trackedDays,
                goalMetDays = goalMetDays,
                successRatePercent = rate,
                averageDailyMillis = totalMillis / trackedDays,
            )
        }
        return result
    }

    fun computeMonthlyComparison(dailySummaries: List<SnapshotDaySummary>, today: LocalDate, maxMonths: Int = DEFAULT_MAX_MONTHS): List<MonthlyStatsPoint> {
        if (maxMonths <= 0) return emptyList()
        val grouped = dailySummaries
            .filter { it.totalMillis > 0L && !it.date.isAfter(today) }
            .groupBy { YearMonth.from(it.date) }
            .toSortedMap()
        val selectedMonths = grouped.entries.toList().takeLast(maxMonths)
        if (selectedMonths.isEmpty()) return emptyList()

        val points = mutableListOf<MonthlyStatsPoint>()
        var previous: MonthlyStatsPoint? = null
        for ((yearMonth, days) in selectedMonths) {
            val trackedDays = days.size
            // Exclude incomplete today consistently with SnapshotAnalytics.computeWindowStats.
            val evaluated = days.filter { !it.date.isEqual(today) || it.goalReached }
            val evaluatedDays = evaluated.size
            val goalMetDays = days.count { it.goalReached }
            val totalWornMillis = days.sumOf { it.totalMillis }
            val averageActiveDayMillis = if (evaluatedDays > 0) evaluated.sumOf { it.totalMillis } / evaluatedDays else 0L
            val successRatePercent = if (evaluatedDays > 0) {
                ((goalMetDays * PERCENT_SCALE) / evaluatedDays).roundToInt().coerceIn(0, 100)
            } else {
                0
            }
            val prev = previous
            val delta = if (prev != null && prev.evaluatedDays > 0 && evaluatedDays > 0) {
                successRatePercent - prev.successRatePercent
            } else {
                null
            }
            val point = MonthlyStatsPoint(
                yearMonth = yearMonth,
                trackedDays = trackedDays,
                evaluatedDays = evaluatedDays,
                goalMetDays = goalMetDays,
                successRatePercent = successRatePercent,
                totalWornMillis = totalWornMillis,
                averageActiveDayMillis = averageActiveDayMillis,
                deltaSuccessRateVsPrevious = delta,
            )
            points.add(point)
            previous = point
        }
        return points.reversed()
    }

    fun computeWearProfile(
        dailySummaries: List<SnapshotDaySummary>,
        today: LocalDate,
        zone: ZoneId,
        windowDays: Int = DomainConstants.WINDOW_90_DAYS,
    ): WearProfileStats {
        val windowStart = if (windowDays > 0) today.minusDays((windowDays - 1).toLong()) else null
        val analyzed = dailySummaries.filter {
            it.totalMillis > 0L &&
                !it.date.isAfter(today) &&
                (windowStart == null || !it.date.isBefore(windowStart))
        }
        if (analyzed.isEmpty()) {
            return WearProfileStats(
                weekdayStats = DayOfWeek.entries.map { WeekdayStatsPoint(it, 0, 0, 0, 0L) },
                averageStartMinuteOfDay = null,
                averageEndMinuteOfDay = null,
                averageDailyPauseMillis = 0L,
                averagePausesPerDay = 0.0,
                analyzedDays = 0,
            )
        }

        val byWeekday = analyzed.groupBy { it.date.dayOfWeek }
        val weekdayStats = DayOfWeek.entries.map { dayOfWeek ->
            val days = byWeekday[dayOfWeek].orEmpty()
            val evaluated = days.filter { !it.date.isEqual(today) || it.goalReached }
            val evaluatedDays = evaluated.size
            val goalMetDays = days.count { it.goalReached }
            val rate = if (evaluatedDays > 0) {
                ((goalMetDays * PERCENT_SCALE) / evaluatedDays).roundToInt().coerceIn(0, 100)
            } else {
                0
            }
            val averageMillis = if (evaluatedDays > 0) evaluated.sumOf { it.totalMillis } / evaluatedDays else 0L
            WeekdayStatsPoint(
                dayOfWeek = dayOfWeek,
                evaluatedDays = evaluatedDays,
                goalMetDays = goalMetDays,
                successRatePercent = rate,
                averageMillis = averageMillis,
            )
        }

        val startMinutes = mutableListOf<Int>()
        val endMinutes = mutableListOf<Int>()
        var totalPauseCount = 0
        var totalPauseMillis = 0L

        for (day in analyzed) {
            val segments = day.sessions.flatMap { it.segments }.sortedBy { it.startedAt }
            segments.firstOrNull()?.startedAt?.let { instant ->
                startMinutes.add(minuteOfDay(instant, zone))
            }
            segments.mapNotNull { it.endedAt }.maxOrNull()?.let { instant ->
                endMinutes.add(minuteOfDay(instant, zone))
            }
            for (i in 0 until segments.lastIndex) {
                val prevEnd = segments[i].endedAt ?: continue
                val nextStart = segments[i + 1].startedAt
                if (nextStart.isAfter(prevEnd)) {
                    totalPauseCount++
                    totalPauseMillis += nextStart.toEpochMilli() - prevEnd.toEpochMilli()
                }
            }
        }

        val dayCount = analyzed.size
        return WearProfileStats(
            weekdayStats = weekdayStats,
            averageStartMinuteOfDay = circularMeanMinuteOfDay(startMinutes),
            averageEndMinuteOfDay = circularMeanMinuteOfDay(endMinutes),
            averageDailyPauseMillis = totalPauseMillis / dayCount,
            averagePausesPerDay = totalPauseCount.toDouble() / dayCount,
            analyzedDays = dayCount,
        )
    }

    private fun minuteOfDay(instant: Instant, zone: ZoneId): Int {
        val localTime = instant.atZone(zone).toLocalTime()
        return localTime.hour * MINUTES_PER_HOUR + localTime.minute
    }

    private fun circularMeanMinuteOfDay(minutes: List<Int>): Int? {
        if (minutes.isEmpty()) return null
        var sinSum = 0.0
        var cosSum = 0.0
        for (minute in minutes) {
            val angle = (minute.toDouble() / MINUTES_PER_DAY) * TWO_PI
            sinSum += sin(angle)
            cosSum += cos(angle)
        }
        val magnitude = hypot(sinSum, cosSum) / minutes.size
        if (magnitude < CIRCULAR_EPSILON) return null
        var meanAngle = atan2(sinSum, cosSum)
        if (meanAngle < 0.0) meanAngle += TWO_PI
        return ((meanAngle / TWO_PI) * MINUTES_PER_DAY).roundToInt() % MINUTES_PER_DAY
    }
}
