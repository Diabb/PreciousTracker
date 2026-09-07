package com.example.precioustracker.domain

import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.data.TrackingSession
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/**
 * Encapsule la logique de calcul de la progression quotidienne.
 * Utilisé par le ViewModel, les Tiles, les Complications et le GoalWorker.
 * Assure la cohérence des calculs à travers toute l'application.
 */
class GetTodayProgressUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val goalPreferences: GoalPreferences,
    private val calculator: TrackingCalculator = TrackingCalculator()
) {
    /**
     * Résultat consolidé de la progression pour une date donnée.
     */
    data class TodayProgress(
        val totalMillis: Long,
        val progress: Float,
        val isGoalReached: Boolean,
        val now: Instant,
        val activeSession: TrackingSession?,
        val activeSessionTotalDurationMillis: Long = 0L,
        val activeSessionTodayDurationMillis: Long = 0L,
        val goalHours: Int = 15
    )

    suspend fun getGoalCalculator() = GoalCalculator(goalPreferences.getGoalHours())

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
        
        val goalHours = goalPreferences.getGoalHours()
        val gc = GoalCalculator(goalHours)
        return TodayProgress(
            totalMillis = totalMillis,
            progress = gc.calculateProgress(totalMillis),
            isGoalReached = gc.isGoalReached(totalMillis),
            now = now,
            activeSession = activeSessionWithSegments?.session,
            activeSessionTotalDurationMillis = activeSessionTotalDuration,
            activeSessionTodayDurationMillis = activeSessionTodayDuration,
            goalHours = goalHours
        )
    }

    /**
     * Observe la progression quotidienne en temps réel.
     * Combine les données Room avec un "tick" et le flux d'objectif.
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

        return combine(tick, sessionsFlow, goalPreferences.goalHoursFlow) { now, sessions, goalHours ->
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

            val gc = GoalCalculator(goalHours)
            TodayProgress(
                totalMillis = totalMillis,
                progress = gc.calculateProgress(totalMillis),
                isGoalReached = gc.isGoalReached(totalMillis),
                now = now,
                activeSession = activeSessionWithSegments?.session,
                activeSessionTotalDurationMillis = activeSessionTotalDuration,
                activeSessionTodayDurationMillis = activeSessionTodayDuration,
                goalHours = goalHours
            )
        }
    }
}
