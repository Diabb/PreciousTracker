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
 * Assure la cohérence des calculs à travers toute l'application.
 */
class GetTodayProgressUseCase(
    private val repository: TrackingRepository,
    private val goalPreferences: GoalPreferences,
    private val calculator: TrackingCalculator = TrackingCalculator()
) {
    /**
     * Résultat consolidé de la progression pour une date donnée.
     * @property totalMillis Durée totale cumulée sur la journée.
     * @property progress Ratio entre 0.0 et 1.0 par rapport à l'objectif.
     * @property isGoalReached Vrai si l'objectif quotidien est atteint ou dépassé.
     * @property now Instant de référence pour le calcul (temps réel).
     * @property activeSession Référence à la session en cours, si elle existe.
     * @property activeSessionDurationMillis Durée de la session active uniquement.
     */
    data class TodayProgress(
        val totalMillis: Long,
        val progress: Float,
        val isGoalReached: Boolean,
        val now: Instant,
        val activeSession: TrackingSession?,
        val activeSessionDurationMillis: Long = 0L
    )

    /**
     * Récupère l'outil de calcul d'objectif basé sur les préférences utilisateur.
     */
    fun getGoalCalculator() = GoalCalculator(goalPreferences.getGoalHours())

    /**
     * Récupère la progression actuelle pour aujourd'hui de manière unique (One-shot).
     * Utilise un cache pour limiter les accès DB lors d'appels rapprochés (ex: rafraîchissement Complications).
     * 
     * @param now L'instant actuel (utile pour les tests ou les calculs précis).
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

    /**
     * Observe la progression en temps réel sous forme de flux (Flow).
     * Combine les changements de la base de données avec un "tick" temporel pour mettre à jour
     * les secondes qui défilent à l'écran.
     * 
     * @param tick Un flux d'instants émis périodiquement (ex: chaque seconde).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(tick: Flow<Instant>): Flow<TodayProgress> {
        // 1. Branche qui écoute la DB et met à jour le cache (Source de Vérité)
        val dbObserver = tick
            .map { it.atZone(ZoneId.systemDefault()).toLocalDate() }
            .distinctUntilChanged()
            .flatMapLatest { today ->
                val startOfDay = today.atStartOfDay(ZoneId.systemDefault()).toInstant()
                val endOfDay = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
                repository.getSessionsOverlapping(startOfDay, endOfDay)
            }
            .onEach { sessions ->
                ProgressCache.setSessions(sessions)
            }

        // 2. Branche qui produit la progression en lisant UNIQUEMENT le cache
        // On utilise 'dbObserver' uniquement pour déclencher les mises à jour du cache.
        // combine s'assure que si le cache (sessionsState) ou le tick change, on recalcule.
        return combine(tick, ProgressCache.sessionsState, dbObserver) { now, sessions, _ ->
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
