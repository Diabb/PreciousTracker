package com.example.precioustracker.domain.usecase

import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.WearDay
import com.example.precioustracker.domain.WearDayCalculator
import com.example.precioustracker.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * UseCase retournant la progression réactive de la "Journée de port" (WearDay) active.
 * Consommé par le ViewModel principal, la Tuile, la Complication et le MaintenanceWorker.
 */
class GetActiveWearDayProgressUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val calculator: WearDayCalculator,
    private val goalPreferences: GoalPreferences,
    private val timeProvider: TimeProvider,
) {
    companion object {
        // Fenêtre de reconstruction technique — NE PAS RÉDUIRE sans certitude que ça ne peut pas
        // tronquer la frontière d'un WearDay antérieur. Le calculateur reconstruit les cycles à
        // partir de TOUS les segments fournis ; une fenêtre trop courte pourrait faire disparaître
        // le début d'un cycle encore pertinent et fausser la reconstruction.
        private const val LOOKBACK_DAYS = 30L
    }

    /**
     * Observe la progression de la [WearDay] active en temps réel.
     *
     * @param tick Flux d'horloge (Instant) d'actualisation.
     */
    fun observe(tick: Flow<Instant>): Flow<WearDay?> {
        val since = timeProvider.now().minus(LOOKBACK_DAYS, ChronoUnit.DAYS)
        return combine(
            repository.getRecentSessionsWithSegments(since),
            goalPreferences.goalHoursFlow,
            tick,
        ) { sessions, goalHours, now ->
            val coercedGoalHours = goalHours.coerceIn(GoalPreferences.MIN_GOAL_HOURS, GoalPreferences.MAX_GOAL_HOURS)
            val goalMillis = coercedGoalHours * 3_600_000L
            val thresholdMillis = (24L - coercedGoalHours) * 3_600_000L
            calculator.calculateCurrentWearDayFromSessions(sessions, goalMillis, thresholdMillis, now)
        }
    }

    /**
     * Calcule la [WearDay] active de manière ponctuelle.
     */
    suspend fun invokeOnce(): WearDay? {
        val since = timeProvider.now().minus(LOOKBACK_DAYS, ChronoUnit.DAYS)
        val sessions = repository.getRecentSessionsWithSegments(since).first()
        val goalHours = goalPreferences.getGoalHours().coerceIn(GoalPreferences.MIN_GOAL_HOURS, GoalPreferences.MAX_GOAL_HOURS)
        val goalMillis = goalHours * 3_600_000L
        val thresholdMillis = (24L - goalHours) * 3_600_000L
        return calculator.calculateCurrentWearDayFromSessions(sessions, goalMillis, thresholdMillis, timeProvider.now())
    }
}
