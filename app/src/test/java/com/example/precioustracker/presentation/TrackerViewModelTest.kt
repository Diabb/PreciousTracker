package com.example.precioustracker.presentation

import app.cash.turbine.test
import com.example.precioustracker.data.FakeTrackingDao
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.data.TrackingSession
import com.example.precioustracker.domain.WearDayCalculator
import com.example.precioustracker.domain.time.FakeTimeProvider
import com.example.precioustracker.domain.usecase.GetActiveWearDayProgressUseCase
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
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

        viewModel = TrackerViewModel(
            repository = repository,
            startTrackingUseCase = mockk(relaxed = true),
            pauseTrackingUseCase = mockk(relaxed = true),
            resumeTrackingUseCase = mockk(relaxed = true),
            stopTrackingUseCase = mockk(relaxed = true),
            getActiveWearDayProgressUseCase = getActiveWearDayProgressUseCase,
            themeStateHolder = mockk(relaxed = true) { every { theme } returns MutableStateFlow(GoalPreferences.THEME_DARK) },
            timeProvider = timeProvider,
        )
    }

    @Test
    fun `uiState reflects tracking then paused then idle`() = runTest(timeout = 5.seconds) {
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
}
