package com.diabb.precioustracker.presentation

import android.app.Application
import app.cash.turbine.test
import com.diabb.precioustracker.data.FakeTrackingDao
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.TrackingCalculator
import com.diabb.precioustracker.domain.time.FakeTimeProvider
import com.diabb.precioustracker.domain.usecase.AddManualSessionUseCase
import com.diabb.precioustracker.domain.usecase.DeleteSessionUseCase
import com.diabb.precioustracker.export.CsvExporter
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    @Rule
    @JvmField
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var dao: FakeTrackingDao
    private lateinit var repository: TrackingRepository
    private val calculator = TrackingCalculator()
    private val goalPreferences = mockk<GoalPreferences>(relaxed = true)
    private val csvExporter = mockk<CsvExporter>(relaxed = true)
    private val addManualSessionUseCase = mockk<AddManualSessionUseCase>(relaxed = true)
    private val deleteSessionUseCase = mockk<DeleteSessionUseCase>(relaxed = true)

    private val zone = ZoneId.systemDefault()
    private val now = Instant.parse("2026-08-25T12:00:00Z")
    private val today = now.atZone(zone).toLocalDate()
    private val timeProvider = FakeTimeProvider(now, zone)

    private lateinit var viewModel: HistoryViewModel

    @Before
    fun setUp() {
        dao = FakeTrackingDao()
        repository = TrackingRepository(dao)
        every { goalPreferences.goalHoursFlow } returns flowOf(15)
        coEvery { goalPreferences.getGoalHours() } returns 15
    }

    private fun createViewModel(): HistoryViewModel {
        return HistoryViewModel(
            repository = repository,
            calculator = calculator,
            goalPreferences = goalPreferences,
            csvExporter = csvExporter,
            addManualSessionUseCase = addManualSessionUseCase,
            deleteSessionUseCase = deleteSessionUseCase,
            timeProvider = timeProvider,
        )
    }

    @Test
    fun currentStreak_zeroDays_whenNoGoalReached() = runTest(timeout = 5.seconds) {
        val start = today.atTime(8, 0).atZone(zone).toInstant()
        val end = today.atTime(9, 0).atZone(zone).toInstant()
        dao.insertManualSessionTransaction(start = start, end = end, now = now)

        viewModel = createViewModel()

        viewModel.currentStreak.test {
            assertEquals(0, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun currentStreak_countsConsecutiveGoalReachedDaysFromToday() = runTest(timeout = 5.seconds) {
        val startToday = today.atTime(1, 0).atZone(zone).toInstant()
        val endToday = today.atTime(16, 0).atZone(zone).toInstant()
        dao.insertManualSessionTransaction(start = startToday, end = endToday, now = now)

        val yesterday = today.minusDays(1)
        val startYesterday = yesterday.atTime(1, 0).atZone(zone).toInstant()
        val endYesterday = yesterday.atTime(16, 0).atZone(zone).toInstant()
        dao.insertManualSessionTransaction(start = startYesterday, end = endYesterday, now = now)

        viewModel = createViewModel()

        viewModel.currentStreak.test {
            var streak = awaitItem()
            while (streak == 0) {
                streak = awaitItem()
            }
            assertEquals(2, streak)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun currentStreak_breaksOnFirstNonReachedDay() = runTest(timeout = 5.seconds) {
        val startToday = today.atTime(8, 0).atZone(zone).toInstant()
        val endToday = today.atTime(9, 0).atZone(zone).toInstant()
        dao.insertManualSessionTransaction(start = startToday, end = endToday, now = now)

        val yesterday = today.minusDays(1)
        val startYesterday = yesterday.atTime(1, 0).atZone(zone).toInstant()
        val endYesterday = yesterday.atTime(16, 0).atZone(zone).toInstant()
        dao.insertManualSessionTransaction(start = startYesterday, end = endYesterday, now = now)

        viewModel = createViewModel()

        viewModel.currentStreak.test {
            assertEquals(0, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun currentStreak_allDaysReached_countsAll() = runTest(timeout = 5.seconds) {
        for (i in 0..4) {
            val day = today.minusDays(i.toLong())
            val start = day.atTime(1, 0).atZone(zone).toInstant()
            val end = day.atTime(16, 0).atZone(zone).toInstant()
            dao.insertManualSessionTransaction(start = start, end = end, now = now)
        }

        viewModel = createViewModel()

        viewModel.currentStreak.test {
            var streak = awaitItem()
            while (streak == 0) {
                streak = awaitItem()
            }
            assertEquals(5, streak)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun currentStreak_emptyHistory_returnsZero() = runTest(timeout = 5.seconds) {
        viewModel = createViewModel()

        viewModel.currentStreak.test {
            assertEquals(0, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
