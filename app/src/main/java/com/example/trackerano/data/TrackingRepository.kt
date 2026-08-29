package com.example.trackerano.data

import com.example.trackerano.domain.TrackingCalculator
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Point d'accès unique aux données de suivi pour le reste de l'application.
 * Abstraite la source de données (Room DAO) et fournit des méthodes de haut niveau
 * pour manipuler les sessions et les segments.
 */
class TrackingRepository(private val dao: TrackingDao) {

    /**
     * Récupère l'intégralité des sessions avec leurs segments associés sous forme de flux.
     */
    fun getAllSessionsWithSegments(): Flow<List<SessionWithSegments>> = dao.getAllSessionsWithSegments()

    /**
     * Observe la session active (Tracking ou Pausé).
     */
    fun getActiveSessionFlow(): Flow<TrackingSession?> = dao.getActiveSessionFlow()

    /**
     * Récupère de manière unique la session active actuelle.
     */
    suspend fun getActiveSession(): TrackingSession? = dao.getActiveSession()

    /**
     * Initialise une nouvelle session de suivi à l'instant [now].
     * @return L'identifiant unique de la session créée.
     */
    suspend fun startNewSession(now: Instant): Long {
        return dao.startSessionTransaction(now)
    }

    /**
     * Met en pause la session [sessionId] à l'instant [now].
     */
    suspend fun pauseSession(sessionId: Long, now: Instant) {
        dao.pauseSessionTransaction(sessionId, now)
    }

    /**
     * Reprend la session [sessionId] à l'instant [now].
     */
    suspend fun resumeSession(sessionId: Long, now: Instant) {
        dao.resumeSessionTransaction(sessionId, now)
    }

    /**
     * Clôture définitivement la session [sessionId] à l'instant [now].
     */
    suspend fun stopSession(sessionId: Long, now: Instant) {
        dao.stopSessionTransaction(sessionId, now)
    }

    /**
     * Supprime une session et tous les segments rattachés.
     */
    suspend fun deleteSession(sessionId: Long) {
        dao.deleteSessionById(sessionId)
    }

    /**
     * Récupère les sessions qui ont au moins un segment actif entre [start] et [end].
     */
    fun getSessionsOverlapping(start: Instant, end: Instant): Flow<List<SessionWithSegments>> {
        return dao.getSessionsWithSegmentsOverlapping(start, end)
    }

    /**
     * Purge l'intégralité de la base de données.
     */
    suspend fun clearAllData() {
        dao.deleteAllSegments()
        dao.deleteAllSessions()
    }

    /**
     * Utilitaire de calcul de durée pour une fenêtre temporelle donnée.
     * Délègue le calcul complexe au [TrackingCalculator].
     */
    fun calculateDurationInWindow(
        sessions: List<SessionWithSegments>,
        windowStart: Instant,
        windowEnd: Instant,
        now: Instant = Instant.now()
    ): Long {
        return TrackingCalculator().calculateDurationInWindow(sessions, windowStart, windowEnd, now)
    }
}
