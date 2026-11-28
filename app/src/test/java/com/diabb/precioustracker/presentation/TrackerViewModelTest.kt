package com.diabb.precioustracker.presentation

import app.cash.turbine.test
import com.diabb.precioustracker.data.FakeTrackingDao
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.data.TrackingSegment
import com.diabb.precioustracker.data.TrackingSession
import com.diabb.precioustracker.domain.WearDayCalculator
import com.diabb.precioustracker.domain.time.FakeTimeProvider
import com.diabb.precioustracker.domain.usecase.GetActiveWearDayProgressUseCase
import com.diabb.precioustracker.domain.usecase.PauseTrackingUseCase
import com.diabb.precioustracker.domain.usecase.ResumeTrackingUseCase
import com.diabb.precioustracker.domain.usecase.StartTrackingUseCase
import com.diabb.precioustracker.domain.usecase.StopTrackingUseCase
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class TrackerViewModelTest {

    @Rule
    @JvmField
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var dao: FakeTrackingDao
    private lateinit var repository: TrackingRepository
    private lateinit var startTrackingUseCase: StartTrackingUseCase
    private lateinit var pauseTrackingUseCase: PauseTrackingUseCase
    private lateinit var resumeTrackingUseCase: ResumeTrackingUseCase
    private lateinit var stopTrackingUseCase: StopTrackingUseCase
    private lateinit var viewModel: TrackerViewModel

    @Before
    fun setUp() {
        dao = FakeTrackingDao()
        repository = TrackingRepository(dao)
        val timeProvider = FakeTimeProvider(Instant.now())
        val goalPreferencesMock = mockk<GoalPreferences> {
            every { goalHoursFlow } returns flowOf(15)
        }
        val getActiveWearDayProgressUseCase = GetActiveWearDayProgressUseCase(
            repository, WearDayCalculator(), goalPreferencesMock, timeProvider,
        )

        startTrackingUseCase = mockk(relaxed = true)
        pauseTrackingUseCase = mockk(relaxed = true)
        resumeTrackingUseCase = mockk(relaxed = true)
        stopTrackingUseCase = mockk(relaxed = true)

        viewModel = TrackerViewModel(
            repository = repository,
            startTrackingUseCase = startTrackingUseCase,
            pauseTrackingUseCase = pauseTrackingUseCase,
            resumeTrackingUseCase = resumeTrackingUseCase,
            stopTrackingUseCase = stopTrackingUseCase,
            getActiveWearDayProgressUseCase = getActiveWearDayProgressUseCase,
            timeProvider = timeProvider,
        )
    }

    @Test
    fun uiStateReflectsTrackingThenPausedThenIdle() = runTest(timeout = 5.seconds) {
        viewModel.uiState.test {
            val idle = awaitItem()
            assertFalse(idle.isTracking)
            assertFalse(idle.isPaused)

            dao.insertSession(
                TrackingSession(
                    startedAt = Instant.now(),
                    status = SessionStatus.TRACKING,
                    createdAt = Instant.now(),
                    updatedAt = Instant.now(),
                ),
            )
            val tracking = awaitItem()
            assertTrue(tracking.isTracking)

            dao.updateSession(dao.getActiveSession()!!.copy(status = SessionStatus.PAUSED))
            val paused = awaitItem()
            assertTrue(paused.isPaused)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun startTrackingDelegatesToUseCase() = runTest {
        viewModel.startTracking()
        coVerify { startTrackingUseCase() }
    }

    @Test
    fun pauseTrackingDelegatesToUseCaseWhenActiveSessionExists() = runTest {
        val id = dao.insertSession(
            TrackingSession(
                startedAt = Instant.now(),
                status = SessionStatus.TRACKING,
                createdAt = Instant.now(),
                updatedAt = Instant.now(),
            ),
        )

        viewModel.uiState.test {
            val state = awaitItem()
            assertTrue(state.isTracking)
            viewModel.pauseTracking()
            coVerify { pauseTrackingUseCase(id) }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun resumeTrackingDelegatesToUseCaseWhenActiveSessionExists() = runTest {
        val id = dao.insertSession(
            TrackingSession(
                startedAt = Instant.now(),
                status = SessionStatus.PAUSED,
                createdAt = Instant.now(),
                updatedAt = Instant.now(),
            ),
        )

        viewModel.uiState.test {
            val state = awaitItem()
            assertTrue(state.isPaused)
            viewModel.resumeTracking()
            coVerify { resumeTrackingUseCase(id) }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun resumeTrackingFallsBackToRepositoryBeforeUiStateCollected() = runTest {
        val id = dao.insertSession(
            TrackingSession(
                startedAt = Instant.now(),
                status = SessionStatus.PAUSED,
                createdAt = Instant.now(),
                updatedAt = Instant.now(),
            ),
        )

        viewModel.resumeTracking()

        coVerify { resumeTrackingUseCase(id) }
    }

    @Test
    fun stopTrackingDelegatesToUseCaseWhenActiveSessionExists() = runTest {
        val id = dao.insertSession(
            TrackingSession(
                startedAt = Instant.now(),
                status = SessionStatus.TRACKING,
                createdAt = Instant.now(),
                updatedAt = Instant.now(),
            ),
        )

        viewModel.uiState.test {
            val state = awaitItem()
            assertTrue(state.isTracking)
            viewModel.stopTracking()
            coVerify { stopTrackingUseCase(id) }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun isSessionTooLongIsTrueWhenWearExceeds24Hours() = runTest(timeout = 5.seconds) {
        val now = Instant.parse("2026-08-25T12:00:00Z")
        val twentyFiveHoursAgo = now.minusSeconds(25 * 3600L)
        val timeProvider = FakeTimeProvider(now)
        val goalPreferencesMock = mockk<GoalPreferences> {
            every { goalHoursFlow } returns flowOf(15)
        }

        val id = dao.insertSession(
            TrackingSession(
                startedAt = twentyFiveHoursAgo,
                status = SessionStatus.TRACKING,
                createdAt = twentyFiveHoursAgo,
                updatedAt = twentyFiveHoursAgo,
            ),
        )
        dao.insertSegment(TrackingSegment(sessionId = id, startedAt = twentyFiveHoursAgo))

        val getActiveWearDayProgressUseCase = GetActiveWearDayProgressUseCase(
            repository, WearDayCalculator(), goalPreferencesMock, timeProvider,
        )
        val testViewModel = TrackerViewModel(
            repository = repository,
            startTrackingUseCase = startTrackingUseCase,
            pauseTrackingUseCase = pauseTrackingUseCase,
            resumeTrackingUseCase = resumeTrackingUseCase,
            stopTrackingUseCase = stopTrackingUseCase,
            getActiveWearDayProgressUseCase = getActiveWearDayProgressUseCase,
            timeProvider = timeProvider,
        )

        testViewModel.uiState.test {
            val state = awaitItem()
            assertTrue(state.isSessionTooLong)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun uiStateCatchesFlowExceptionAndEmitsDefaultState() = runTest(timeout = 5.seconds) {
        val errorRepository = mockk<TrackingRepository>(relaxed = true) {
            every { getActiveSessionFlow() } returns flow { throw IllegalStateException("Flow failure") }
        }
        val timeProvider = FakeTimeProvider(Instant.now())
        val goalPreferencesMock = mockk<GoalPreferences> {
            every { goalHoursFlow } returns flowOf(15)
        }
        val getActiveWearDayProgressUseCase = GetActiveWearDayProgressUseCase(
            errorRepository, WearDayCalculator(), goalPreferencesMock, timeProvider,
        )

        val errorViewModel = TrackerViewModel(
            repository = errorRepository,
            startTrackingUseCase = mockk(relaxed = true),
            pauseTrackingUseCase = mockk(relaxed = true),
            resumeTrackingUseCase = mockk(relaxed = true),
            stopTrackingUseCase = mockk(relaxed = true),
            getActiveWearDayProgressUseCase = getActiveWearDayProgressUseCase,
            timeProvider = timeProvider,
        )

        errorViewModel.uiState.test {
            val defaultState = awaitItem()
            assertFalse(defaultState.isTracking)
            assertFalse(defaultState.isPaused)
            assertEquals(0L, defaultState.sessionWearDurationMillis)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
