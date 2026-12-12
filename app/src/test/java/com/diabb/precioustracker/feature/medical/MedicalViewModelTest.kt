package com.diabb.precioustracker.feature.medical

import app.cash.turbine.test
import com.diabb.precioustracker.MainDispatcherRule
import com.diabb.precioustracker.PreciousTestRule
import com.diabb.precioustracker.awaitUntil
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MedicalViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val harness = PreciousTestRule(
        initialInstant = Instant.parse("2026-11-28T12:00:00Z"),
        prefsFileName = "medical_vm.preferences_pb",
    )

    private lateinit var viewModel: MedicalViewModel

    @Before
    fun setUp() {
        viewModel = harness.register(
            "medical",
            MedicalViewModel(harness.controller, harness.timeSource, mainDispatcherRule.dispatcher),
        )
    }

    @Test
    fun `add shift reset and delete sperm test update countdown and override`() = runTest {
        viewModel.uiState.test {
            awaitItem()

            viewModel.onAction(
                MedicalAction.AddTest(
                    date = LocalDate.of(2026, 11, 1),
                    concentrationMillionPerMl = 0.8,
                    mobilityPercent = 20,
                    abstinenceDays = 7,
                ),
            )
            val afterAdd = awaitUntil { it.tests.size == 1 }
            assertEquals(63L, afterAdd.daysUntilNextTest)
            assertEquals(7, afterAdd.tests.first().abstinenceDays)
            assertFalse(afterAdd.hasManualOverride)

            viewModel.onAction(MedicalAction.ShiftNextTestDays(7))
            val afterShift = awaitUntil { it.hasManualOverride && it.daysUntilNextTest == 70L }
            assertTrue(afterShift.hasManualOverride)

            viewModel.onAction(MedicalAction.ResetNextTestAuto)
            val afterReset = awaitUntil { !it.hasManualOverride && it.daysUntilNextTest == 63L }
            assertFalse(afterReset.hasManualOverride)

            viewModel.onAction(MedicalAction.DeleteTest(afterReset.tests.first().id))
            val afterDelete = awaitUntil { it.tests.isEmpty() }
            assertEquals(0, afterDelete.tests.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `refresh recalculates today and daysUntilNextTest after day rollover`() = runTest {
        viewModel.uiState.test {
            awaitItem()

            viewModel.onAction(
                MedicalAction.AddTest(
                    date = LocalDate.of(2026, 11, 1),
                    concentrationMillionPerMl = 0.8,
                    mobilityPercent = 20,
                ),
            )
            val initial = awaitUntil { it.tests.size == 1 }
            assertEquals(LocalDate.of(2026, 11, 28), initial.today)
            assertEquals(63L, initial.daysUntilNextTest)

            harness.timeSource.advanceHours(48)
            viewModel.onAction(MedicalAction.Refresh)

            val refreshed = awaitUntil { it.today == LocalDate.of(2026, 11, 30) }
            assertEquals(61L, refreshed.daysUntilNextTest)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `stepConcentration uses fine step below 2, medium up to 10, coarse above 10`() {
        assertEquals(0.0, stepConcentration(0.0, increment = false), 0.0001)
        assertEquals(0.6, stepConcentration(0.5, increment = true), 0.0001)
        assertEquals(2.0, stepConcentration(1.9, increment = true), 0.0001)
        assertEquals(2.5, stepConcentration(2.0, increment = true), 0.0001)
        assertEquals(2.0, stepConcentration(2.5, increment = false), 0.0001)
        assertEquals(1.9, stepConcentration(2.0, increment = false), 0.0001)
        assertEquals(10.0, stepConcentration(9.5, increment = true), 0.0001)
        assertEquals(11.0, stepConcentration(10.0, increment = true), 0.0001)
        assertEquals(10.0, stepConcentration(11.0, increment = false), 0.0001)
        assertEquals(9.5, stepConcentration(10.0, increment = false), 0.0001)
        assertEquals(150.0, stepConcentration(150.0, increment = true), 0.0001)
    }
}
