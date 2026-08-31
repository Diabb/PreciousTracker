package com.example.precioustracker.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Instant

class TrackingRepositoryTest {

    private lateinit var repository: TrackingRepository
    private lateinit var dao: FakeTrackingDao

    @Before
    fun setup() {
        dao = FakeTrackingDao()
        repository = TrackingRepository(dao)
    }

    @Test
    fun `full lifecycle START - PAUSE - RESUME - STOP works correctly`() = runBlocking {
        val now = Instant.now()
        // 1. START
        val sessionId = repository.startNewSession(now)
        val active = repository.getActiveSession()
        assertNotNull(active)
        assertEquals(SessionStatus.TRACKING, active?.status)
        
        // 2. PAUSE
        repository.pauseSession(sessionId, now.plusSeconds(3600))
        val paused = repository.getActiveSession()
        assertEquals(SessionStatus.PAUSED, paused?.status)
        
        // 3. RESUME
        repository.resumeSession(sessionId, now.plusSeconds(7200))
        val resumed = repository.getActiveSession()
        assertEquals(SessionStatus.TRACKING, resumed?.status)
        
        // 4. STOP
        repository.stopSession(sessionId, now.plusSeconds(10800))
        val stopped = repository.getActiveSession()
        assertNull(stopped)
    }

    @Test
    fun `active session crossing midnight is correctly split in windows`() = runBlocking {
        val yesterday = Instant.parse("2026-08-25T23:00:00Z")
        val now = Instant.parse("2026-08-26T01:00:00Z")
        
        // Création manuelle d'une session commencée hier et toujours active
        dao.startSessionTransaction(yesterday)
        
        val windowYesterdayStart = Instant.parse("2026-08-25T00:00:00Z")
        val windowYesterdayEnd = Instant.parse("2026-08-26T00:00:00Z")
        val windowTodayStart = Instant.parse("2026-08-26T00:00:00Z")
        val windowTodayEnd = Instant.parse("2026-08-27T00:00:00Z")
        
        val sessions = dao.getSessionsWithSegmentsOverlapping(windowYesterdayStart, windowTodayEnd).first()
        
        val durYesterday = repository.calculateDurationInWindow(sessions, windowYesterdayStart, windowYesterdayEnd, now)
        val durToday = repository.calculateDurationInWindow(sessions, windowTodayStart, windowTodayEnd, now)
        
        assertEquals(1 * 60 * 60 * 1000L, durYesterday) // 1h hier (23h-00h)
        assertEquals(1 * 60 * 60 * 1000L, durToday)     // 1h aujourd'hui (00h-01h)
    }

    @Test
    fun `multiple sessions in same day are summed correctly`() = runBlocking {
        val windowStart = Instant.parse("2026-08-26T00:00:00Z")
        val windowEnd = Instant.parse("2026-08-27T00:00:00Z")

        // Session 1: 08:00 - 10:00 (2h)
        val s1 = dao.startSessionTransaction(Instant.parse("2026-08-26T08:00:00Z"))
        dao.stopSessionTransaction(s1, Instant.parse("2026-08-26T10:00:00Z"))
        
        // Session 2: 14:00 - 15:30 (1h30)
        val s2 = dao.startSessionTransaction(Instant.parse("2026-08-26T14:00:00Z"))
        dao.stopSessionTransaction(s2, Instant.parse("2026-08-26T15:30:00Z"))
        
        val sessions = dao.getSessionsWithSegmentsOverlapping(windowStart, windowEnd).first()
        val now = Instant.parse("2026-08-26T20:00:00Z")
        val total = repository.calculateDurationInWindow(sessions, windowStart, windowEnd, now)
        
        assertEquals((3.5 * 60 * 60 * 1000).toLong(), total)
    }

    @Test
    fun `deleteSession during tracking should clear active session`() = runBlocking {
        val now = Instant.now()
        val sessionId = repository.startNewSession(now)
        
        assertNotNull(repository.getActiveSession())
        
        repository.deleteSession(sessionId)
        
        assertNull(repository.getActiveSession())
        val sessions = dao.getAllSessionsWithSegments().first()
        assertEquals(0, sessions.size)
    }

    @Test
    fun `double startNewSession returns existing active session ID`() = runBlocking {
        val now = Instant.now()
        val s1 = repository.startNewSession(now)
        val s2 = repository.startNewSession(now.plusSeconds(10))
        
        assertEquals(s1, s2)
        val sessions = dao.getAllSessionsWithSegments().first()
        assertEquals(1, sessions.size)
    }
}

// Full memory-based implementation for testing logic
class FakeTrackingDao : TrackingDao() {
    private val sessions = MutableStateFlow<List<TrackingSession>>(emptyList())
    private val segments = MutableStateFlow<List<TrackingSegment>>(emptyList())
    private var nextId = 1L

    override fun getAllSessionsWithSegments(): Flow<List<SessionWithSegments>> = 
        sessions.map { sessionList ->
            sessionList.map { s -> 
                SessionWithSegments(s, segments.value.filter { it.sessionId == s.id }) 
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

    override fun getSessionsWithSegmentsOverlapping(start: Instant, end: Instant): Flow<List<SessionWithSegments>> = 
        getAllSessionsWithSegments()

    override fun getSessionWithSegments(sessionId: Long): Flow<SessionWithSegments> = 
        getAllSessionsWithSegments().map { list -> 
            list.find { it.session.id == sessionId } ?: throw NoSuchElementException()
        }

    override suspend fun deleteAllSessions() { sessions.value = emptyList() }
    override suspend fun deleteAllSegments() { segments.value = emptyList() }
}
