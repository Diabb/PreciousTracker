package com.example.precioustracker.data

import com.example.precioustracker.domain.TrackingCalculator
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Source de vérité unique pour les données de suivi.
 * Abstraite le DAO Room et coordonne les transactions complexes.
 */
class TrackingRepository(private val dao: TrackingDao) {

    fun getAllSessionsWithSegments(): Flow<List<SessionWithSegments>> = dao.getAllSessionsWithSegments()

    fun getActiveSessionFlow(): Flow<TrackingSession?> = dao.getActiveSessionFlow()

    fun getActiveSessionWithSegments(): Flow<SessionWithSegments?> = dao.getActiveSessionWithSegmentsFlow()

    suspend fun getActiveSession(): TrackingSession? = dao.getActiveSession()

    suspend fun startNewSession(now: Instant): Long = dao.startSessionTransaction(now)

    suspend fun pauseSession(sessionId: Long, now: Instant) = dao.pauseSessionTransaction(sessionId, now)

    suspend fun resumeSession(sessionId: Long, now: Instant) = dao.resumeSessionTransaction(sessionId, now)

    suspend fun stopSession(sessionId: Long, now: Instant) = dao.stopSessionTransaction(sessionId, now)

    suspend fun deleteSession(sessionId: Long) = dao.deleteSessionById(sessionId)

    fun getSessionsOverlapping(start: Instant, end: Instant): Flow<List<SessionWithSegments>> = 
        dao.getSessionsWithSegmentsOverlapping(start, end)

    fun getRecentSegments(since: Instant): Flow<List<TrackingSegment>> = 
        dao.getRecentSegmentsChronological(since)

    fun getRecentSessionsWithSegments(since: Instant): Flow<List<SessionWithSegments>> = 
        dao.getRecentSessionsWithSegments(since)

    suspend fun insertManualSession(start: Instant, end: Instant, now: Instant): Long = 
        dao.insertManualSessionTransaction(start, end, now)

    suspend fun clearAllData() {
        dao.deleteAllSegments()
        dao.deleteAllSessions()
    }

    /**
     * Utilitaire de calcul déléguant au [TrackingCalculator].
     */
    fun calculateDurationInWindow(
        sessions: List<SessionWithSegments>,
        windowStart: Instant,
        windowEnd: Instant,
        now: Instant
    ): Long = TrackingCalculator().calculateDurationInWindow(sessions, windowStart, windowEnd, now)
}
