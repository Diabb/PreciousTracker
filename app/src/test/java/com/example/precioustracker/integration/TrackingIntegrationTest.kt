package com.example.precioustracker.integration

import com.example.precioustracker.data.*
import com.example.precioustracker.domain.GetTodayProgressUseCase
import com.example.precioustracker.domain.UpdateManager
import com.example.precioustracker.domain.usecase.*
import com.example.precioustracker.notifications.GoalScheduler
import io.mockk.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant

class TrackingIntegrationTest {
    // Mocks for system components
    private val scheduler = mockk<GoalScheduler>(relaxed = true)
    private val updateManager = mockk<UpdateManager>(relaxed = true)
    private val goalPreferences = mockk<GoalPreferences>(relaxed = true)
    private val timeProvider = mockk<com.example.precioustracker.domain.time.TimeProvider>(relaxed = true)
    
    // Real repository with Fake DAO
    private val dao = FakeTrackingDao()
    private val repository = TrackingRepository(dao)
    
    // Use Cases
    private lateinit var getTodayProgressUseCase: GetTodayProgressUseCase
    private lateinit var refreshScheduling: RefreshSchedulingUseCase
    private lateinit var startTracking: StartTrackingUseCase
    private lateinit var pauseTracking: PauseTrackingUseCase
    private lateinit var resumeTracking: ResumeTrackingUseCase
    private lateinit var stopTracking: StopTrackingUseCase
    private lateinit var toggleTracking: ToggleTrackingUseCase

    @Before
    fun setUp() {
        getTodayProgressUseCase = GetTodayProgressUseCase(repository, goalPreferences)
        refreshScheduling = RefreshSchedulingUseCase(repository, scheduler, getTodayProgressUseCase, timeProvider)
        
        startTracking = StartTrackingUseCase(repository, updateManager, refreshScheduling, timeProvider)
        pauseTracking = PauseTrackingUseCase(repository, updateManager, refreshScheduling, timeProvider)
        resumeTracking = ResumeTrackingUseCase(repository, updateManager, refreshScheduling, timeProvider)
        stopTracking = StopTrackingUseCase(repository, scheduler, updateManager, timeProvider)
        
        toggleTracking = ToggleTrackingUseCase(repository, startTracking, pauseTracking, resumeTracking)
        
        every { goalPreferences.getGoalHours() } returns 15
        every { timeProvider.now() } returns Instant.now()
    }

    @Test
    fun `full start to stop cycle verifies all side effects`() = runBlocking {
        // 1. START
        startTracking()
        
        val active = repository.getActiveSession()
        assertEquals(SessionStatus.TRACKING, active?.status)
        verify { scheduler.scheduleMaintenance() }
        verify { updateManager.requestAllUpdates() }
        
        // 2. PAUSE
        pauseTracking(active!!.id)
        val paused = repository.getActiveSession()
        assertEquals(SessionStatus.PAUSED, paused?.status)
        verify { scheduler.schedulePauseReminder(any()) }
        
        // 3. RESUME
        resumeTracking(paused!!.id)
        val resumed = repository.getActiveSession()
        assertEquals(SessionStatus.TRACKING, resumed?.status)
        verify { scheduler.cancelPauseReminder() }
        
        // 4. STOP
        stopTracking(resumed!!.id)
        assertEquals(null, repository.getActiveSession())
        verify { scheduler.cancelGoalCheck() }
        verify { scheduler.cancelPauseReminder() }
        
        // Verify updateManager was called at each step (start, pause, resume, stop)
        verify(exactly = 4) { updateManager.requestAllUpdates() }
    }

    @Test
    fun `toggleTracking handles complete cycle automatically`() = runBlocking {
        // IDLE -> START
        toggleTracking()
        assertEquals(SessionStatus.TRACKING, repository.getActiveSession()?.status)
        
        // TRACKING -> PAUSE
        toggleTracking()
        assertEquals(SessionStatus.PAUSED, repository.getActiveSession()?.status)
        
        // PAUSED -> RESUME
        toggleTracking()
        assertEquals(SessionStatus.TRACKING, repository.getActiveSession()?.status)
    }
}

// Reuse the Fake DAO from RepositoryTest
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
