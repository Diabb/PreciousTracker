package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.FakeTrackingDao
import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.data.TrackingSession
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.domain.time.FakeTimeProvider
import com.diabb.precioustracker.notifications.GoalScheduler
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Instant

class StopTrackingUseCaseTest {

    private lateinit var dao: FakeTrackingDao
    private lateinit var repository: TrackingRepository
    private lateinit var scheduler: GoalScheduler
    private lateinit var updateManager: UpdateManager
    private lateinit var timeProvider: FakeTimeProvider
    private lateinit var useCase: StopTrackingUseCase

    private val now = Instant.parse("2026-09-12T10:00:00Z")

    @Before
    fun setUp() {
        dao = FakeTrackingDao()
        repository = TrackingRepository(dao)
        scheduler = mockk(relaxed = true)
        updateManager = mockk(relaxed = true)
        timeProvider = FakeTimeProvider(now)
        useCase = StopTrackingUseCase(repository, scheduler, updateManager, timeProvider)
    }

    @Test
    fun invoke_completesSessionAndCancelsAllScheduling() = runTest {
        val sessionId = dao.insertSession(
            TrackingSession(
                startedAt = now.minusSeconds(3600),
                status = SessionStatus.TRACKING,
                createdAt = now.minusSeconds(3600),
                updatedAt = now.minusSeconds(3600),
            ),
        )

        useCase(sessionId)

        assertNull(repository.getActiveSession())
        val completed = dao.getSessionById(sessionId)
        assertEquals(SessionStatus.COMPLETED, completed?.status)
        verify { scheduler.triggerImmediateCheck() }
        verify { scheduler.cancelGoalCheck() }
        verify { scheduler.cancelPauseReminder() }
        verify { updateManager.requestAllUpdates() }
    }

    @Test
    fun invoke_usesTimeProviderNowForEndedAt() = runTest {
        val sessionId = dao.insertSession(
            TrackingSession(
                startedAt = now.minusSeconds(3600),
                status = SessionStatus.TRACKING,
                createdAt = now.minusSeconds(3600),
                updatedAt = now.minusSeconds(3600),
            ),
        )

        useCase(sessionId)

        val completed = dao.getSessionById(sessionId)
        assertEquals(now, completed?.endedAt)
    }
}
