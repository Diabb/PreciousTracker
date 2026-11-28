package com.diabb.precioustracker.presentation

import android.app.Application
import android.content.Context
import app.cash.turbine.test
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.domain.usecase.ClearAllDataUseCase
import com.diabb.precioustracker.domain.usecase.ExportDataUseCase
import com.diabb.precioustracker.domain.usecase.ImportDataUseCase
import com.diabb.precioustracker.domain.usecase.ImportResult
import com.diabb.precioustracker.domain.usecase.RefreshSchedulingUseCase
import com.diabb.precioustracker.notifications.StartReminderScheduler
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @Rule
    @JvmField
    val mainDispatcherRule = MainDispatcherRule()

    private val goalPreferences = mockk<GoalPreferences>(relaxed = true)
    private val clearAllDataUseCase = mockk<ClearAllDataUseCase>(relaxed = true)
    private val exportDataUseCase = mockk<ExportDataUseCase>(relaxed = true)
    private val importDataUseCase = mockk<ImportDataUseCase>(relaxed = true)
    private val refreshSchedulingUseCase = mockk<RefreshSchedulingUseCase>(relaxed = true)
    private val startReminderScheduler = mockk<StartReminderScheduler>(relaxed = true)
    private val updateManager = mockk<UpdateManager>(relaxed = true)

    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        coEvery { goalPreferences.getGoalHours() } returns 15
        coEvery { goalPreferences.isGoalNotificationEnabled() } returns true
        coEvery { goalPreferences.isReminderNotificationEnabled() } returns true
        coEvery { goalPreferences.isStartReminderEnabled() } returns false
        coEvery { goalPreferences.getStartReminderHour() } returns 7
        coEvery { goalPreferences.getStartReminderMinute() } returns 0

        viewModel = SettingsViewModel(
            goalPreferences = goalPreferences,
            clearAllDataUseCase = clearAllDataUseCase,
            exportDataUseCase = exportDataUseCase,
            importDataUseCase = importDataUseCase,
            refreshSchedulingUseCase = refreshSchedulingUseCase,
            startReminderScheduler = startReminderScheduler,
            updateManager = updateManager,
        )
    }

    @Test
    fun setGoalHoursUpdatesStateAndPreference() = runTest(timeout = 5.seconds) {
        viewModel.settingsState.test {
            val initial = awaitItem()
            assertEquals(15, initial.goalHours)

            viewModel.setGoalHours(18)
            val updated = awaitItem()
            assertEquals(18, updated.goalHours)

            coVerify { goalPreferences.setGoalHours(18) }
            coVerify { refreshSchedulingUseCase() }
            verify { updateManager.requestAllUpdates() }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun setGoalNotifEnabledUpdatesStateAndPreference() = runTest(timeout = 5.seconds) {
        viewModel.settingsState.test {
            val initial = awaitItem()
            assertTrue(initial.isGoalNotifEnabled)

            viewModel.setGoalNotifEnabled(false)
            val updated = awaitItem()
            assertFalse(updated.isGoalNotifEnabled)

            coVerify { goalPreferences.setGoalNotificationEnabled(false) }
            coVerify { refreshSchedulingUseCase() }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun setReminderNotifEnabledUpdatesStateAndPreference() = runTest(timeout = 5.seconds) {
        viewModel.settingsState.test {
            val initial = awaitItem()
            assertTrue(initial.isReminderNotifEnabled)

            viewModel.setReminderNotifEnabled(false)
            val updated = awaitItem()
            assertFalse(updated.isReminderNotifEnabled)

            coVerify { goalPreferences.setReminderNotificationEnabled(false) }
            coVerify { refreshSchedulingUseCase() }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun setStartReminderEnabledUpdatesStateAndSchedules() = runTest(timeout = 5.seconds) {
        viewModel.settingsState.test {
            val initial = awaitItem()
            assertFalse(initial.isStartReminderEnabled)

            viewModel.setStartReminderEnabled(true)
            val updated = awaitItem()
            assertTrue(updated.isStartReminderEnabled)

            coVerify { goalPreferences.setStartReminderEnabled(true) }
            coVerify { startReminderScheduler.schedule() }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun setStartReminderTimeUpdatesStateAndSchedules() = runTest(timeout = 5.seconds) {
        viewModel.settingsState.test {
            awaitItem()

            viewModel.setStartReminderTime(9, 30)
            val updated = awaitItem()
            assertEquals(9, updated.startReminderHour)
            assertEquals(30, updated.startReminderMinute)

            coVerify { goalPreferences.setStartReminderTime(9, 30) }
            coVerify { startReminderScheduler.schedule() }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun exportDataToFileDelegatesToUseCase() = runTest {
        val mockContext = mockk<Context>()
        val mockFile = mockk<File>()
        coEvery { exportDataUseCase(mockContext) } returns mockFile

        val result = viewModel.exportDataToFile(mockContext)

        assertNotNull(result)
        assertEquals(mockFile, result)
        coVerify { exportDataUseCase(mockContext) }
    }

    @Test
    fun importDataFromFileDelegatesAndUpdatesGoalState() = runTest(timeout = 5.seconds) {
        val mockContext = mockk<Context>()
        val expected = ImportResult.Success(daysImported = 10, spermTestsImported = 1, goalHoursUpdated = 16)
        coEvery { importDataUseCase(mockContext) } returns expected

        val result = viewModel.importDataFromFile(mockContext)

        assertEquals(expected, result)
        assertEquals(16, viewModel.settingsState.value.goalHours)
        coVerify { importDataUseCase(mockContext) }
    }

    @Test
    fun clearAllDataDelegatesToUseCase() = runTest {
        viewModel.clearAllData()
        coVerify { clearAllDataUseCase() }
    }
}
