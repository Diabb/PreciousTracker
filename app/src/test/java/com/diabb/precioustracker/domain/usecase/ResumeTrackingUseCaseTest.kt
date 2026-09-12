package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.FakeTrackingDao
import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.data.TrackingSession
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.domain.time.FakeTimeProvider
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant

class ResumeTrackingUseCaseTest {

    private lateinit var dao: FakeTrackingDao
    private lateinit var repository: TrackingRepository
    private lateinit var updateManager: UpdateManager
    private lateinit var refreshScheduling: RefreshSchedulingUseCase
    private lateinit var timeProvider: FakeTimeProvider
    private lateinit var useCase: ResumeTrackingUseCase

    private val now = Instant.parse("2026-09-12T10:00:00Z")

    @Before
    fun setUp() {
        dao = FakeTrackingDao()
        repository = TrackingRepository(dao)
        updateManager = mockk(relaxed = true)
        refreshScheduling = mockk(relaxed = true)
        timeProvider = FakeTimeProvider(now)
        useCase = ResumeTrackingUseCase(repository, updateManager, refreshScheduling, timeProvider)
    }

    @Test
    fun invoke_resumesPausedSessionAndRequestsUpdates() = runTest {
        val sessionId = dao.insertSession(
            TrackingSession(
                startedAt = now.minusSeconds(3600),
                status = SessionStatus.PAUSED,
                createdAt = now.minusSeconds(3600),
                updatedAt = now.minusSeconds(1800),
            ),
        )

        useCase(sessionId)

        val active = repository.getActiveSession()
        assertEquals(SessionStatus.TRACKING, active?.status)
        assertEquals(now, active?.updatedAt)
        verify { updateManager.requestAllUpdates() }
        coVerify { refreshScheduling() }
    }

    @Test
    fun invoke_doesNothingWhenSessionAlreadyTracking() = runTest {
        val sessionId = dao.insertSession(
            TrackingSession(
                startedAt = now.minusSeconds(3600),
                status = SessionStatus.TRACKING,
                createdAt = now.minusSeconds(3600),
                updatedAt = now.minusSeconds(3600),
            ),
        )

        useCase(sessionId)

        val active = repository.getActiveSession()
        assertEquals(SessionStatus.TRACKING, active?.status)
    }
}
