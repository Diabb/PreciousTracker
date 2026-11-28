package com.diabb.precioustracker.presentation

import android.app.Application
import app.cash.turbine.test
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.SpermTestDao
import com.diabb.precioustracker.data.SpermTestResult
import com.diabb.precioustracker.domain.time.FakeTimeProvider
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class MedicalViewModelTest {

    @Rule
    @JvmField
    val mainDispatcherRule = MainDispatcherRule()

    private val dao = mockk<SpermTestDao>(relaxed = true)
    private val goalPreferences = mockk<GoalPreferences>(relaxed = true)
    private val now = Instant.parse("2026-08-25T12:00:00Z")
    private val timeProvider = FakeTimeProvider(now)
    private val resultsFlow = MutableStateFlow<List<SpermTestResult>>(emptyList())
    private val overrideFlow = MutableStateFlow<Instant?>(null)

    private lateinit var viewModel: MedicalViewModel

    @Before
    fun setUp() {
        every { dao.getAll() } returns resultsFlow
        every { goalPreferences.nextTestDateOverrideFlow } returns overrideFlow

        viewModel = MedicalViewModel(
            dao = dao,
            goalPreferences = goalPreferences,
            timeProvider = timeProvider,
        )
    }

    @Test
    fun nextTestDateCalculates90DaysFromLatestTest() = runTest(timeout = 5.seconds) {
        viewModel.nextTestDate.test {
            assertNull(awaitItem())

            val testDate = Instant.parse("2026-08-01T00:00:00Z")
            resultsFlow.value = listOf(
                SpermTestResult(
                    id = 1,
                    date = testDate,
                    concentrationMillionPerMl = 20.0,
                    mobilityPercent = 50,
                    note = "",
                    createdAt = testDate,
                ),
            )

            val expected = testDate.plus(90, ChronoUnit.DAYS)
            val updated = awaitItem()
            assertNotNull(updated)
            assertEquals(expected, updated)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun nextTestDateUsesOverrideWhenPresent() = runTest(timeout = 5.seconds) {
        viewModel.nextTestDate.test {
            assertNull(awaitItem())

            val overrideDate = Instant.parse("2026-10-15T00:00:00Z")
            overrideFlow.value = overrideDate

            val updated = awaitItem()
            assertEquals(overrideDate, updated)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun addResultInsertsIntoDao() = runTest {
        val testDate = LocalDate.of(2026, 8, 25)
        viewModel.addResult(testDate, 25.0, 60)

        coVerify { dao.insert(any()) }
    }

    @Test
    fun deleteResultDeletesFromDao() = runTest {
        viewModel.deleteResult(42L)

        coVerify { dao.delete(42L) }
    }

    @Test
    fun setNextTestDateUpdatesOverride() = runTest {
        val date = Instant.parse("2026-11-01T00:00:00Z")
        viewModel.setNextTestDate(date)

        coVerify { goalPreferences.setNextTestDateOverride(date) }
    }

    @Test
    fun resetNextTestDateToAutoResetsOverride() = runTest {
        viewModel.resetNextTestDateToAuto()

        coVerify { goalPreferences.setNextTestDateOverride(null) }
    }

    @Test
    fun daysUntilNextTestUsesCalendarDayDifference() = runTest(timeout = 5.seconds) {
        viewModel.daysUntilNextTest.test {
            assertNull(awaitItem())

            // now = 2026-08-25T12:00:00Z, target = 2026-08-26T00:00:00Z -> 1 calendar day (not 0 from 12h truncation)
            overrideFlow.value = Instant.parse("2026-08-26T00:00:00Z")

            assertEquals(1L, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
