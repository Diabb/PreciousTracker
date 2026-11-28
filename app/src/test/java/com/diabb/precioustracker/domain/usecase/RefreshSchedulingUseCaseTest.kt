package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.FakeTrackingDao
import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.data.TrackingSession
import com.diabb.precioustracker.domain.WearDay
import com.diabb.precioustracker.domain.time.FakeTimeProvider
import com.diabb.precioustracker.notifications.GoalScheduler
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.Instant

class RefreshSchedulingUseCaseTest {

    private lateinit var dao: FakeTrackingDao
    private lateinit var repository: TrackingRepository
    private lateinit var scheduler: GoalScheduler
    private lateinit var getActiveWearDayProgressUseCase: GetActiveWearDayProgressUseCase
    private lateinit var timeProvider: FakeTimeProvider
    private lateinit var useCase: RefreshSchedulingUseCase

    private val now = Instant.parse("2026-09-12T10:00:00Z")

    @Before
    fun setUp() {
        dao = FakeTrackingDao()
        repository = TrackingRepository(dao)
        scheduler = mockk(relaxed = true)
        getActiveWearDayProgressUseCase = mockk(relaxed = true)
        timeProvider = FakeTimeProvider(now)
        useCase = RefreshSchedulingUseCase(repository, scheduler, getActiveWearDayProgressUseCase, timeProvider)
    }

    @Test
    fun invoke_schedulesMaintenanceAlways() = runTest {
        useCase()

        verify { scheduler.scheduleMaintenance() }
    }

    @Test
    fun invoke_whenNoActiveSession_cancelsGoalCheckAndPauseReminder() = runTest {
        useCase()

        verify { scheduler.cancelGoalCheck() }
        verify { scheduler.cancelPauseReminder() }
    }

    @Test
    fun invoke_whenTrackingAndGoalNotReached_schedulesGoalReachedCheck() = runTest {
        dao.insertSession(
            TrackingSession(
                startedAt = now.minusSeconds(3600),
                status = SessionStatus.TRACKING,
                createdAt = now.minusSeconds(3600),
                updatedAt = now.minusSeconds(3600),
            ),
        )
        val wearDay = WearDay(
            startedAt = now.minusSeconds(3600),
            effectiveWearMillis = 3600_000L,
            goalDurationMillis = 14400_000L,
            progress = 0.25f,
            isGoalReached = false,
            isOngoing = true,
            estimatedEndAt = null,
        )
        coEvery { getActiveWearDayProgressUseCase.invokeOnce() } returns wearDay

        useCase()

        val expectedRemaining = 14400_000L - 3600_000L
        verify { scheduler.scheduleGoalReachedCheck(expectedRemaining) }
        verify { scheduler.cancelPauseReminder() }
    }

    @Test
    fun invoke_whenTrackingAndGoalReached_cancelsGoalCheckAndPauseReminder() = runTest {
        dao.insertSession(
            TrackingSession(
                startedAt = now.minusSeconds(3600),
                status = SessionStatus.TRACKING,
                createdAt = now.minusSeconds(3600),
                updatedAt = now.minusSeconds(3600),
            ),
        )
        val wearDay = WearDay(
            startedAt = now.minusSeconds(3600),
            effectiveWearMillis = 14400_000L,
            goalDurationMillis = 14400_000L,
            progress = 1.0f,
            isGoalReached = true,
            isOngoing = true,
            estimatedEndAt = null,
        )
        coEvery { getActiveWearDayProgressUseCase.invokeOnce() } returns wearDay

        useCase()

        verify(exactly = 0) { scheduler.scheduleGoalReachedCheck(any()) }
        verify { scheduler.cancelGoalCheck() }
        verify { scheduler.triggerImmediateCheck() }
        verify { scheduler.cancelPauseReminder() }
    }

    @Test
    fun invoke_whenPaused_schedulesPauseReminderWithRemainingTime() = runTest {
        val pausedAt = now.minusSeconds(3600)
        dao.insertSession(
            TrackingSession(
                startedAt = now.minusSeconds(7200),
                endedAt = pausedAt,
                status = SessionStatus.PAUSED,
                createdAt = now.minusSeconds(7200),
                updatedAt = pausedAt,
            ),
        )

        useCase()

        val twoHoursMillis = 2 * 60 * 60 * 1000L
        val elapsedMillis = 3600_000L
        val expectedRemaining = twoHoursMillis - elapsedMillis
        verify { scheduler.schedulePauseReminder(expectedRemaining) }
        verify { scheduler.cancelGoalCheck() }
    }

    @Test
    fun invoke_whenPausedOver2Hours_schedulesPauseReminderWithZeroRemaining() = runTest {
        val pausedAt = now.minusSeconds(3 * 3600)
        dao.insertSession(
            TrackingSession(
                startedAt = now.minusSeconds(4 * 3600),
                endedAt = pausedAt,
                status = SessionStatus.PAUSED,
                createdAt = now.minusSeconds(4 * 3600),
                updatedAt = pausedAt,
            ),
        )

        useCase()

        verify { scheduler.schedulePauseReminder(0L) }
    }
}
