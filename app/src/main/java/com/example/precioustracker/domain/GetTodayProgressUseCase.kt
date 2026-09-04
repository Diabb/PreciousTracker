package com.example.precioustracker.domain

import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.data.TrackingSession
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.time.Instant
import java.time.ZoneId

/**
 * Encapsule la logique de calcul de la progression quotidienne.
 * Utilisé par le ViewModel, les Tiles, les Complications et le GoalWorker.
 * Assure la cohérence des calculs à travers toute l'application.
 */
class GetTodayProgressUseCase(
    private val repository: TrackingRepository,
    private val goalPreferences: GoalPreferences,
    private val calculator: TrackingCalculator = TrackingCalculator()
) {
    /**
     * Résultat consolidé de la progression pour une date donnée.
     * @property totalMillis Durée totale cumulée sur la journée (toutes sessions confondues).
     * @property progress Ratio entre 0.0 et 1.0 par rapport à l'objectif.
     * @property isGoalReached Vrai si l'objectif quotidien est atteint ou dépassé.
     * @property now Instant de référence pour le calcul (temps réel).
     * @property activeSession Référence à la session en cours, si elle existe.
     * @property activeSessionTotalDurationMillis Durée totale de la session active (depuis son début réel).
     * @property activeSessionTodayDurationMillis Part de la session active réalisée aujourd'hui uniquement.
     */
    data class TodayProgress(
        val totalMillis: Long,
        val progress: Float,
        val isGoalReached: Boolean,
        val now: Instant,
        val activeSession: TrackingSession?,
        val activeSessionTotalDurationMillis: Long = 0L,
        val activeSessionTodayDurationMillis: Long = 0L
    )

    /**
     * Récupère l'outil de calcul d'objectif basé sur les préférences utilisateur.
     */
    fun getGoalCalculator() = GoalCalculator(goalPreferences.getGoalHours())

    /**
     * Récupère la progression actuelle pour aujourd'hui (One-shot).
     * @param now L'instant actuel de référence.
     */
    suspend fun invokeOnce(now: Instant): TodayProgress {
        val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
        val startOfDay = today.atStartOfDay(ZoneId.systemDefault()).toInstant()
        val endOfDay = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
        
        val sessions = repository.getSessionsOverlapping(startOfDay, endOfDay).first()

        val totalMillis = calculator.calculateDurationInWindow(sessions, startOfDay, endOfDay, now)
        
        val activeSessionWithSegments = sessions.find {
            it.session.status == SessionStatus.TRACKING || it.session.status == SessionStatus.PAUSED
        }
        
        val activeSessionTotalDuration = activeSessionWithSegments?.segments?.sumOf { seg ->
            val end = seg.endedAt ?: now
            end.toEpochMilli() - seg.startedAt.toEpochMilli()
        } ?: 0L

        val activeSessionTodayDuration = activeSessionWithSegments?.let {
            calculator.calculateDurationInWindow(listOf(it), startOfDay, endOfDay, now)
        } ?: 0L
        
        val gc = getGoalCalculator()
        val effectiveMillis = if (activeSessionWithSegments != null) {
            activeSessionTotalDuration
        } else {
            totalMillis
        }

        return TodayProgress(
            totalMillis = totalMillis,
            progress = gc.calculateProgress(effectiveMillis),
            isGoalReached = gc.isGoalReached(effectiveMillis),
            now = now,
            activeSession = activeSessionWithSegments?.session,
            activeSessionTotalDurationMillis = activeSessionTotalDuration,
            activeSessionTodayDurationMillis = activeSessionTodayDuration
        )
    }

    /**
     * Observe la progression quotidienne en temps réel.
     * Combine les données Room avec un "tick" pour mettre à jour l'UI chaque seconde.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(tick: Flow<Instant>): Flow<TodayProgress> {
        val sessionsFlow = tick
            .map { it.atZone(ZoneId.systemDefault()).toLocalDate() }
            .distinctUntilChanged()
            .flatMapLatest { today ->
                val startOfDay = today.atStartOfDay(ZoneId.systemDefault()).toInstant()
                val endOfDay = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
                repository.getSessionsOverlapping(startOfDay, endOfDay)
            }

        return combine(tick, sessionsFlow) { now, sessions ->
            val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
            val startOfDay = today.atStartOfDay(ZoneId.systemDefault()).toInstant()
            val endOfDay = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
            
            val totalMillis = calculator.calculateDurationInWindow(sessions, startOfDay, endOfDay, now)
            
            val activeSessionWithSegments = sessions.find {
                it.session.status == SessionStatus.TRACKING || it.session.status == SessionStatus.PAUSED
            }
            
            val activeSessionTotalDuration = activeSessionWithSegments?.segments?.sumOf { seg ->
                val end = seg.endedAt ?: now
                end.toEpochMilli() - seg.startedAt.toEpochMilli()
            } ?: 0L

            val activeSessionTodayDuration = activeSessionWithSegments?.let {
                calculator.calculateDurationInWindow(listOf(it), startOfDay, endOfDay, now)
            } ?: 0L

            val gc = getGoalCalculator()
            val effectiveMillis = if (activeSessionWithSegments != null) {
                activeSessionTotalDuration
            } else {
                totalMillis
            }

            TodayProgress(
                totalMillis = totalMillis,
                progress = gc.calculateProgress(effectiveMillis),
                isGoalReached = gc.isGoalReached(effectiveMillis),
                now = now,
                activeSession = activeSessionWithSegments?.session,
                activeSessionTotalDurationMillis = activeSessionTotalDuration,
                activeSessionTodayDurationMillis = activeSessionTodayDuration
            )
        }
    }
}
