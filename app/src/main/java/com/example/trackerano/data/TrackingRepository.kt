package com.example.trackerano.data

import com.example.trackerano.domain.TrackingCalculator
import kotlinx.coroutines.flow.Flow
import java.time.Instant

class TrackingRepository(private val dao: TrackingDao) {

    fun getAllSessionsWithSegments(): Flow<List<SessionWithSegments>> = dao.getAllSessionsWithSegments()

    fun getActiveSessionFlow(): Flow<TrackingSession?> = dao.getActiveSessionFlow()

    suspend fun getActiveSession(): TrackingSession? = dao.getActiveSession()

    suspend fun startNewSession(now: Instant): Long {
        return dao.startSessionTransaction(now)
    }

    suspend fun pauseSession(sessionId: Long, now: Instant) {
        dao.pauseSessionTransaction(sessionId, now)
    }

    suspend fun resumeSession(sessionId: Long, now: Instant) {
        dao.resumeSessionTransaction(sessionId, now)
    }

    suspend fun stopSession(sessionId: Long, now: Instant) {
        dao.stopSessionTransaction(sessionId, now)
    }

    suspend fun deleteSession(sessionId: Long) {
        dao.deleteSessionById(sessionId)
    }

    fun getSessionsOverlapping(start: Instant, end: Instant): Flow<List<SessionWithSegments>> {
        return dao.getSessionsWithSegmentsOverlapping(start, end)
    }

    suspend fun clearAllData() {
        dao.deleteAllSegments()
        dao.deleteAllSessions()
    }

    fun calculateDurationInWindow(
        sessions: List<SessionWithSegments>,
        windowStart: Instant,
        windowEnd: Instant,
        now: Instant = Instant.now()
    ): Long {
        return TrackingCalculator().calculateDurationInWindow(sessions, windowStart, windowEnd, now)
    }
}
