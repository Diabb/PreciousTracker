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
