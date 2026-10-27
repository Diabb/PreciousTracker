package com.diabb.precioustracker.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant

/**
 * Implémentation factice (Fake) du DAO pour les tests unitaires et d'intégration.
 */
class FakeTrackingDao : TrackingDao() {
    private val sessions = MutableStateFlow<List<TrackingSession>>(emptyList())
    private val segments = MutableStateFlow<List<TrackingSegment>>(emptyList())
    private var nextId = 1L

    override fun getAllSessionsWithSegments(): Flow<List<SessionWithSegments>> = 
        combine(sessions, segments) { sessionList, segmentList ->
            sessionList.map { s -> 
                SessionWithSegments(s, segmentList.filter { it.sessionId == s.id }) 
            }
        }

    override fun getAllSessions(): Flow<List<TrackingSession>> = sessions

    override fun getSessionsBetween(start: Instant, end: Instant): Flow<List<TrackingSession>> = 
        sessions.map { list ->
            list.filter { it.startedAt >= start && it.startedAt < end }
        }

    override suspend fun getActiveSession(): TrackingSession? = 
        sessions.value.find { it.status == SessionStatus.TRACKING || it.status == SessionStatus.PAUSED }

    override suspend fun getAllActiveSessions(): List<TrackingSession> =
        sessions.value.filter { it.status == SessionStatus.TRACKING || it.status == SessionStatus.PAUSED }

    override fun getActiveSessionFlow(): Flow<TrackingSession?> = 
        sessions.map { list -> list.find { it.status == SessionStatus.TRACKING || it.status == SessionStatus.PAUSED } }

    override fun getActiveSessionWithSegmentsFlow(): Flow<SessionWithSegments?> = 
        combine(sessions, segments) { list, segmentList ->
            val active = list.find { it.status == SessionStatus.TRACKING || it.status == SessionStatus.PAUSED }
            active?.let { s ->
                SessionWithSegments(s, segmentList.filter { it.sessionId == s.id })
            }
        }

    override suspend fun getSessionById(sessionId: Long): TrackingSession? = 
        sessions.value.find { it.id == sessionId }

    override suspend fun insertSession(session: TrackingSession): Long {
        val s = session.copy(id = nextId++)
        sessions.value = sessions.value + s
        return s.id
    }

    override suspend fun updateSession(session: TrackingSession) {
        sessions.value = sessions.value.map { if (it.id == session.id) session else it }
    }

    override suspend fun deleteSessionById(sessionId: Long) {
        sessions.value = sessions.value.filter { it.id != sessionId }
        segments.value = segments.value.filter { it.sessionId != sessionId }
    }

    override suspend fun deleteSession(session: TrackingSession) {
        deleteSessionById(session.id)
    }

    override fun getSegmentsForSession(sessionId: Long): Flow<List<TrackingSegment>> = 
        segments.map { list -> list.filter { it.sessionId == sessionId } }

    override fun getRecentSegmentsChronological(since: Instant): Flow<List<TrackingSegment>> = 
        segments.map { list ->
            list.filter { it.endedAt == null || it.endedAt!! >= since }
                .sortedBy { it.startedAt }
        }

    override fun getRecentSessionsWithSegments(since: Instant): Flow<List<SessionWithSegments>> = 
        getAllSessionsWithSegments().map { list ->
            list.filter { it.session.endedAt == null || it.session.endedAt!! >= since }
                .sortedBy { it.session.startedAt }
        }

    override suspend fun insertSegment(segment: TrackingSegment): Long {
        val seg = segment.copy(id = nextId++)
        segments.value = segments.value + seg
        return seg.id
    }

    override suspend fun updateSegment(segment: TrackingSegment) {
        segments.value = segments.value.map { if (it.id == segment.id) segment else it }
    }

    override suspend fun getActiveSegment(sessionId: Long): TrackingSegment? = 
        segments.value.find { it.sessionId == sessionId && it.endedAt == null }

    override suspend fun getSegmentsStraddling(now: Instant): List<TrackingSegment> =
        segments.value.filter { it.endedAt != null && it.startedAt < now && it.endedAt > now }

    override fun getSessionsWithSegmentsOverlapping(start: Instant, end: Instant): Flow<List<SessionWithSegments>> = 
        getAllSessionsWithSegments()

    override fun getSessionWithSegments(sessionId: Long): Flow<SessionWithSegments> = 
        getAllSessionsWithSegments().map { list -> 
            list.find { it.session.id == sessionId } ?: throw NoSuchElementException()
        }

    override suspend fun deleteAllSessions() { sessions.value = emptyList() }
    override suspend fun deleteAllSegments() { segments.value = emptyList() }
}
