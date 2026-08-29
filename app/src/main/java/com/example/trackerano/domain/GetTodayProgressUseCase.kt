package com.example.trackerano.domain

import com.example.trackerano.data.GoalPreferences
import com.example.trackerano.data.SessionStatus
import com.example.trackerano.data.TrackingRepository
import com.example.trackerano.data.TrackingSession
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.time.Instant
import java.time.ZoneId

/**
 * Encapsule la logique de calcul de la progression quotidienne.
 * Utilisé par le ViewModel, les Tiles, les Complications et le GoalWorker.
 */
class GetTodayProgressUseCase(
    private val repository: TrackingRepository,
    private val goalPreferences: GoalPreferences,
    private val calculator: TrackingCalculator = TrackingCalculator()
) {
    data class TodayProgress(
        val totalMillis: Long,
        val progress: Float,
        val isGoalReached: Boolean,
        val now: Instant,
        val activeSession: TrackingSession?,
        val activeSessionDurationMillis: Long = 0L
    )

    private fun getGoalCalculator() = GoalCalculator(goalPreferences.getGoalHours())

    /**
     * Récupère la progression actuelle pour aujourd'hui.
     * Utilise un cache pour limiter les accès DB lors d'appels rapprochés (Complications/Tiles).
     */
    suspend fun invokeOnce(now: Instant = Instant.now()): TodayProgress {
        val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
        val startOfDay = today.atStartOfDay(ZoneId.systemDefault()).toInstant()
        val endOfDay = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
        
        val sessions = if (ProgressCache.isValid()) {
            ProgressCache.getSessions()
        } else {
            val dbSessions = repository.getSessionsOverlapping(startOfDay, endOfDay).first()
            ProgressCache.setSessions(dbSessions)
            dbSessions
        }

        val totalMillis = calculator.calculateDurationInWindow(sessions, startOfDay, endOfDay, now)
        
        val activeSessionWithSegments = sessions.find {
            it.session.status == SessionStatus.TRACKING || it.session.status == SessionStatus.PAUSED
        }
        
        val activeSessionDuration = activeSessionWithSegments?.segments?.sumOf { seg ->
            val end = seg.endedAt ?: now
            end.toEpochMilli() - seg.startedAt.toEpochMilli()
        } ?: 0L
        
        val gc = getGoalCalculator()
        return TodayProgress(
            totalMillis = totalMillis,
            progress = gc.calculateProgress(totalMillis),
            isGoalReached = gc.isGoalReached(totalMillis),
            now = now,
            activeSession = activeSessionWithSegments?.session,
            activeSessionDurationMillis = activeSessionDuration
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(tick: Flow<Instant>): Flow<TodayProgress> {
        // Source réactive optimisée : on ne re-calcule le "fond" (sessions passées) 
        // que lorsque la DB change. Le tick ne sert qu'à mettre à jour la partie "live".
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
            
            val activeSessionDuration = activeSessionWithSegments?.segments?.sumOf { seg ->
                val end = seg.endedAt ?: now
                end.toEpochMilli() - seg.startedAt.toEpochMilli()
            } ?: 0L

            val gc = getGoalCalculator()
            TodayProgress(
                totalMillis = totalMillis,
                progress = gc.calculateProgress(totalMillis),
                isGoalReached = gc.isGoalReached(totalMillis),
                now = now,
                activeSession = activeSessionWithSegments?.session,
                activeSessionDurationMillis = activeSessionDuration
            )
        }
    }
}
