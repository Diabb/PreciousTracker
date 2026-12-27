package com.diabb.precioustracker.mobile.feature.widget

import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotAnalytics
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

private const val MAX_INCOMPLETE_PERCENT = 99
private const val DEFAULT_GOAL_HOURS = 15

data class WidgetUiState(
    val hasSnapshot: Boolean = false,
    val status: SnapshotWearStatus = SnapshotWearStatus.IDLE,
    val wornMillis: Long = 0L,
    val goalHours: Int = DEFAULT_GOAL_HOURS,
    val remainingMillis: Long = DEFAULT_GOAL_HOURS * DomainConstants.MILLIS_PER_HOUR,
    val progress: Float = 0f,
    val percent: Int = 0,
    val isGoalReached: Boolean = false,
    val isOvertime24h: Boolean = false,
    val streakDays: Int = 0,
    val estimatedEndTime: String? = null,
    val estimatedEndNextDay: Boolean = false,
)

fun buildWidgetUiState(snapshot: CompanionSnapshot?, now: Instant, zone: ZoneId, is24Hour: Boolean): WidgetUiState {
    if (snapshot == null) return WidgetUiState()
    val active = SnapshotAnalytics.computeActiveProgress(snapshot, now, zone)
    val summaries = SnapshotAnalytics.computeDailySummaries(snapshot, now, zone)
    val today = now.atZone(zone).toLocalDate()
    val streak = SnapshotAnalytics.computeStreak(summaries, today)
    val goalMillis = active.goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
    val remainingMillis = (goalMillis - active.wornMillis).coerceAtLeast(0L)
    val rawPercent = ((active.wornMillis.toFloat() / goalMillis) * 100f).roundToInt()
    val percent = if (active.isGoalReached) rawPercent.coerceAtLeast(0) else rawPercent.coerceIn(0, MAX_INCOMPLETE_PERCENT)
    val estimated = active.estimatedGoalEnd?.let { end ->
        DurationFormat.formatEstimatedEnd(
            estimatedGoalEnd = end,
            now = now,
            zoneId = zone,
            is24Hour = is24Hour,
        )
    }
    return WidgetUiState(
        hasSnapshot = true,
        status = active.status,
        wornMillis = active.wornMillis,
        goalHours = active.goalHours,
        remainingMillis = remainingMillis,
        progress = active.progress,
        percent = percent,
        isGoalReached = active.isGoalReached,
        isOvertime24h = active.isOvertime24h,
        streakDays = streak,
        estimatedEndTime = estimated?.formattedTime,
        estimatedEndNextDay = estimated?.isNextDay == true,
    )
}
