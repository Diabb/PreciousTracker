package com.diabb.precioustracker.feature.medical

import app.cash.turbine.test
import com.diabb.precioustracker.MainDispatcherRule
import com.diabb.precioustracker.PreciousTestRule
import com.diabb.precioustracker.awaitUntil
import com.diabb.precioustracker.shared.domain.ContraceptionPhase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    @get:Rule(order = 0)
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule(order = 1)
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

    @Test
    fun `addTest emits Saved event after persisting and clearing manual override`() = runTest {
        harness.controller.setNextTestOverride(Instant.parse("2027-01-15T12:00:00Z"))

        viewModel.events.test {
            viewModel.onAction(
                MedicalAction.AddTest(
                    date = LocalDate.of(2026, 11, 20),
                    concentrationMillionPerMl = 0.4,
                    mobilityPercent = null,
                    abstinenceDays = 4,
                ),
            )
            assertEquals(MedicalEvent.Saved, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        val stored = harness.db.spermTestDao().getAll().single()
        assertEquals(0.4, stored.concentrationMillionPerMl ?: -1.0, 0.0001)
        assertNull(stored.mobilityPercent)
        assertEquals(4, stored.abstinenceDays)
        assertNull(harness.prefs.getSettings().nextTestOverride)
    }

    @Test
    fun `stepMobility supports optional null value and tiered 1-percent steps`() {
        assertNull(stepMobility(null, increment = false))
        assertEquals(0, stepMobility(null, increment = true))
        assertEquals(1, stepMobility(0, increment = true))
        assertEquals(10, stepMobility(9, increment = true))
        assertEquals(15, stepMobility(10, increment = true))
        assertNull(stepMobility(0, increment = false))
        assertEquals(9, stepMobility(10, increment = false))
        assertEquals(10, stepMobility(15, increment = false))
        assertEquals(100, stepMobility(95, increment = true))
        assertEquals(100, stepMobility(100, increment = true))
        assertEquals(95, stepMobility(100, increment = false))
    }

    @Test
    fun `updateTest preserves existing note and advances contraception phase`() = runTest {
        harness.controller.addSpermTest(
            date = Instant.parse("2026-08-01T12:00:00Z"),
            concentrationMillionPerMl = 0.6,
            mobilityPercent = 10,
            abstinenceDays = 3,
            note = "Keep phone note",
        )
        harness.controller.addSpermTest(
            date = Instant.parse("2026-11-01T12:00:00Z"),
            concentrationMillionPerMl = 2.0,
            mobilityPercent = 20,
            abstinenceDays = 4,
            note = "Second note",
        )

        viewModel.uiState.test {
            val loaded = awaitUntil { it.tests.size == 2 }
            assertEquals(ContraceptionPhase.INITIATION, loaded.phase)
            val latest = loaded.tests.first()

            viewModel.onAction(
                MedicalAction.UpdateTest(
                    id = latest.id,
                    date = LocalDate.of(2026, 11, 1),
                    concentrationMillionPerMl = 0.3,
                    mobilityPercent = 12,
                    abstinenceDays = 5,
                ),
            )
            val confirmed = awaitUntil { it.phase == ContraceptionPhase.CONFIRMED }
            val updated = confirmed.tests.first { it.id == latest.id }
            assertEquals(0.3, updated.concentrationMillionPerMl ?: -1.0, 0.0001)
            assertEquals("Second note", updated.note)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
