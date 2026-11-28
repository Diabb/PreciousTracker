package com.diabb.precioustracker.core.domain

import java.util.Locale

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

    fun hoursOf(millis: Long): Int = ((millis.coerceAtLeast(0L)) / (MILLIS_PER_MINUTE * MINUTES_PER_HOUR)).toInt()

    fun minutesOf(millis: Long): Int = (((millis.coerceAtLeast(0L)) / MILLIS_PER_MINUTE) % MINUTES_PER_HOUR).toInt()
}
