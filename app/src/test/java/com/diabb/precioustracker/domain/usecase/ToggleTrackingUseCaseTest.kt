package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.FakeTrackingDao
import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.data.TrackingSession
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.domain.time.FakeTimeProvider
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant

class ToggleTrackingUseCaseTest {

    private lateinit var dao: FakeTrackingDao
    private lateinit var repository: TrackingRepository
    private lateinit var startTracking: StartTrackingUseCase
    private lateinit var pauseTracking: PauseTrackingUseCase
    private lateinit var resumeTracking: ResumeTrackingUseCase
    private lateinit var useCase: ToggleTrackingUseCase

    private val now = Instant.parse("2026-09-12T10:00:00Z")

    @Before
    fun setUp() {
        dao = FakeTrackingDao()
        repository = TrackingRepository(dao)
        val updateManager = mockk<UpdateManager>(relaxed = true)
        val refreshScheduling = mockk<RefreshSchedulingUseCase>(relaxed = true)
        val timeProvider = FakeTimeProvider(now)
        startTracking = StartTrackingUseCase(repository, updateManager, refreshScheduling, timeProvider)
        pauseTracking = PauseTrackingUseCase(repository, updateManager, refreshScheduling, timeProvider)
        resumeTracking = ResumeTrackingUseCase(repository, updateManager, refreshScheduling, timeProvider)
        useCase = ToggleTrackingUseCase(repository, startTracking, pauseTracking, resumeTracking)
    }

    @Test
    fun invoke_whenNoActiveSession_startsNewSession() = runTest {
        useCase()

        val active = repository.getActiveSession()
        assertEquals(SessionStatus.TRACKING, active?.status)
    }

    @Test
    fun invoke_whenTracking_pausesSession() = runTest {
        dao.insertSession(
            TrackingSession(
                startedAt = now.minusSeconds(3600),
                status = SessionStatus.TRACKING,
                createdAt = now.minusSeconds(3600),
                updatedAt = now.minusSeconds(3600),
            ),
        )

        useCase()

        val active = repository.getActiveSession()
        assertEquals(SessionStatus.PAUSED, active?.status)
    }

    @Test
    fun invoke_whenPaused_resumesSession() = runTest {
        dao.insertSession(
            TrackingSession(
                startedAt = now.minusSeconds(3600),
                status = SessionStatus.PAUSED,
                createdAt = now.minusSeconds(3600),
                updatedAt = now.minusSeconds(1800),
            ),
        )

        useCase()

        val active = repository.getActiveSession()
        assertEquals(SessionStatus.TRACKING, active?.status)
    }

    @Test
    fun invoke_whenCompleted_doesNothing() = runTest {
        dao.insertSession(
            TrackingSession(
                startedAt = now.minusSeconds(7200),
                endedAt = now.minusSeconds(3600),
                status = SessionStatus.COMPLETED,
                createdAt = now.minusSeconds(7200),
                updatedAt = now.minusSeconds(3600),
            ),
        )

        useCase()

        val active = repository.getActiveSession()
        assertEquals(SessionStatus.TRACKING, active?.status)
    }
}
