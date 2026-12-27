package com.diabb.precioustracker.feature.settings

import app.cash.turbine.test
import com.diabb.precioustracker.MainDispatcherRule
import com.diabb.precioustracker.PreciousTestRule
import com.diabb.precioustracker.awaitUntil
import com.diabb.precioustracker.core.backup.BackupManager
import com.diabb.precioustracker.core.backup.BackupOutcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {
    @get:Rule(order = 0)
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule(order = 1)
    val harness = PreciousTestRule(prefsFileName = "settings_vm.preferences_pb")

    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        val backupManager = BackupManager.forTesting(
            context = harness.context,
            database = harness.db,
            sessionDao = harness.db.sessionDao(),
            spermTestDao = harness.db.spermTestDao(),
            preferences = harness.prefs,
            timeSource = harness.timeSource,
            controller = harness.controller,
            ioDispatcher = harness.dispatcher,
        )
        viewModel = harness.register("settings", SettingsViewModel(harness.controller, backupManager))
    }

    @After
    fun tearDown() {
        File(harness.context.getExternalFilesDir(null), "exports").deleteRecursively()
    }

    @Test
    fun `preference actions persist goal and reminder schedule settings`() = runTest {
        viewModel.uiState.test {
            awaitItem()

            viewModel.onAction(SettingsAction.SetGoalHours(18))
            viewModel.onAction(SettingsAction.SetGoalNotif(false))
            viewModel.onAction(SettingsAction.SetPauseNotif(false))
            viewModel.onAction(SettingsAction.SetMorningNotif(true))
            viewModel.onAction(SettingsAction.SetMorningTime(9, 30))
            viewModel.onAction(SettingsAction.SetEveningNotif(true))
            viewModel.onAction(SettingsAction.SetEveningTime(21, 30))

            val updated = awaitUntil {
                it.settings.goalHours == 18 &&
                    !it.settings.goalNotifEnabled &&
                    !it.settings.pauseNotifEnabled &&
                    it.settings.morningNotifEnabled &&
                    it.settings.morningHour == 9 &&
                    it.settings.morningMinute == 30 &&
                    it.settings.eveningNotifEnabled &&
                    it.settings.eveningHour == 21 &&
                    it.settings.eveningMinute == 30
            }
            assertFalse(updated.isBusy)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `export and restore round-trip sessions with expected feedback`() = runTest {
        viewModel.feedback.test {
            viewModel.onAction(SettingsAction.ExportJson)
            assertEquals(BackupOutcome.NothingToExport, awaitItem())

            harness.controller.start()
            harness.timeSource.advanceHours(2)
            harness.controller.finish()

            viewModel.onAction(SettingsAction.ExportJson)
            assertTrue(awaitItem() is BackupOutcome.Exported)

            harness.controller.clearAll()
            viewModel.onAction(SettingsAction.RestoreJson)
            assertEquals(BackupOutcome.Restored(sessionsImported = 1, spermTestsImported = 0), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `clearAll respects deleteBackups flag when preserving or wiping backups`() = runTest {
        harness.controller.start()
        harness.timeSource.advanceHours(2)
        harness.controller.finish()

        viewModel.feedback.test {
            viewModel.onAction(SettingsAction.ExportJson)
            assertTrue(awaitItem() is BackupOutcome.Exported)

            viewModel.onAction(SettingsAction.ClearAll(deleteBackups = false))
            assertEquals(BackupOutcome.Cleared(backupsDeleted = false), awaitItem())
            assertTrue(harness.db.sessionDao().getAllSessions().isEmpty())

            viewModel.onAction(SettingsAction.RestoreJson)
            assertEquals(BackupOutcome.Restored(sessionsImported = 1, spermTestsImported = 0), awaitItem())

            viewModel.onAction(SettingsAction.ClearAll(deleteBackups = true))
            assertEquals(BackupOutcome.Cleared(backupsDeleted = true), awaitItem())

            viewModel.onAction(SettingsAction.RestoreJson)
            assertEquals(BackupOutcome.NoFileFound, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
