package com.diabb.precioustracker.core.domain

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class EstimatedEndDisplay(val formattedTime: String, val isNextDay: Boolean)

object DurationFormat {
    private const val MILLIS_PER_MINUTE = 60_000L
    private const val MINUTES_PER_HOUR = 60L

    fun formatClock(millis: Long): String {
        val totalMinutes = (millis.coerceAtLeast(0L)) / MILLIS_PER_MINUTE
        val hours = totalMinutes / MINUTES_PER_HOUR
        val minutes = totalMinutes % MINUTES_PER_HOUR
        return String.format(Locale.getDefault(), "%02d:%02d", hours, minutes)
    }

    fun formatCompact(millis: Long): String {
        val totalMinutes = (millis.coerceAtLeast(0L)) / MILLIS_PER_MINUTE
        val hours = totalMinutes / MINUTES_PER_HOUR
        val minutes = totalMinutes % MINUTES_PER_HOUR
        return when {
            hours > 0L && minutes > 0L -> String.format(Locale.getDefault(), "%dh%02d", hours, minutes)
            hours > 0L -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    fun formatVerbose(millis: Long): String {
        val totalMinutes = (millis.coerceAtLeast(0L)) / MILLIS_PER_MINUTE
        val hours = totalMinutes / MINUTES_PER_HOUR
        val minutes = totalMinutes % MINUTES_PER_HOUR
        return if (hours > 0L) "${hours}h ${minutes}m" else "${minutes}m"
    }

    fun formatTimeOfDay(instant: Instant, zoneId: ZoneId, is24Hour: Boolean = true, locale: Locale = Locale.getDefault()): String {
        val zoned = instant.atZone(zoneId)
        return formatLocalTime(zoned.hour, zoned.minute, is24Hour, locale)
    }

    fun formatLocalTime(hour: Int, minute: Int, is24Hour: Boolean = true, locale: Locale = Locale.getDefault()): String {
        val localTime = LocalTime.of(hour, minute)
        return if (is24Hour) {
            String.format(locale, "%02d:%02d", localTime.hour, localTime.minute)
        } else {
            DateTimeFormatter.ofPattern("h:mm a", locale).format(localTime)
        }
    }

    fun formatEstimatedEnd(
        estimatedGoalEnd: Instant,
        now: Instant,
        zoneId: ZoneId,
        is24Hour: Boolean = true,
        locale: Locale = Locale.getDefault(),
    ): EstimatedEndDisplay {
        val formattedTime = formatTimeOfDay(estimatedGoalEnd, zoneId, is24Hour, locale)
        val isNextDay = estimatedGoalEnd.atZone(zoneId).toLocalDate() != now.atZone(zoneId).toLocalDate()
        return EstimatedEndDisplay(formattedTime = formattedTime, isNextDay = isNextDay)
    }

    fun hoursOf(millis: Long): Int = ((millis.coerceAtLeast(0L)) / (MILLIS_PER_MINUTE * MINUTES_PER_HOUR)).toInt()

    fun minutesOf(millis: Long): Int = (((millis.coerceAtLeast(0L)) / MILLIS_PER_MINUTE) % MINUTES_PER_HOUR).toInt()
}
