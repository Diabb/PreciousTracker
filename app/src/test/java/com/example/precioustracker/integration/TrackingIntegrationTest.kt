package com.example.precioustracker.integration

import com.example.precioustracker.data.FakeTrackingDao
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.GetTodayProgressUseCase
import com.example.precioustracker.domain.UpdateManager
import com.example.precioustracker.domain.WearDayCalculator
import com.example.precioustracker.domain.time.TimeProvider
import com.example.precioustracker.domain.usecase.GetActiveWearDayProgressUseCase
import com.example.precioustracker.domain.usecase.PauseTrackingUseCase
import com.example.precioustracker.domain.usecase.RefreshSchedulingUseCase
import com.example.precioustracker.domain.usecase.ResumeTrackingUseCase
import com.example.precioustracker.domain.usecase.StartTrackingUseCase
import com.example.precioustracker.domain.usecase.StopTrackingUseCase
import com.example.precioustracker.domain.usecase.ToggleTrackingUseCase
import com.example.precioustracker.notifications.GoalScheduler
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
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
    private val timeProvider = mockk<TimeProvider>(relaxed = true)
    
    // Real repository with Fake DAO
    private val dao = FakeTrackingDao()
    private val repository = TrackingRepository(dao)
    
    // Use Cases
    private lateinit var getTodayProgressUseCase: GetTodayProgressUseCase
    private lateinit var getActiveWearDayProgressUseCase: GetActiveWearDayProgressUseCase
    private lateinit var refreshScheduling: RefreshSchedulingUseCase
    private lateinit var startTracking: StartTrackingUseCase
    private lateinit var pauseTracking: PauseTrackingUseCase
    private lateinit var resumeTracking: ResumeTrackingUseCase
    private lateinit var stopTracking: StopTrackingUseCase
    private lateinit var toggleTracking: ToggleTrackingUseCase

    @Before
    fun setUp() {
        getTodayProgressUseCase = GetTodayProgressUseCase(repository, goalPreferences)
        getActiveWearDayProgressUseCase = GetActiveWearDayProgressUseCase(repository,
            WearDayCalculator(), goalPreferences, timeProvider)
        refreshScheduling = RefreshSchedulingUseCase(repository, scheduler, getActiveWearDayProgressUseCase, timeProvider)
        
        startTracking = StartTrackingUseCase(repository, updateManager, refreshScheduling, timeProvider)
        pauseTracking = PauseTrackingUseCase(repository, updateManager, refreshScheduling, timeProvider)
        resumeTracking = ResumeTrackingUseCase(repository, updateManager, refreshScheduling, timeProvider)
        stopTracking = StopTrackingUseCase(repository, scheduler, updateManager, timeProvider)
        
        toggleTracking = ToggleTrackingUseCase(repository, startTracking, pauseTracking, resumeTracking)
        
        every { goalPreferences.goalHoursFlow } returns flowOf(15)
        coEvery { goalPreferences.getGoalHours() } returns 15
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
