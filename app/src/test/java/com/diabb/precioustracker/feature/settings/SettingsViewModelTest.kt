package com.diabb.precioustracker.feature.settings

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.diabb.precioustracker.FakeTimeSource
import com.diabb.precioustracker.MainDispatcherRule
import com.diabb.precioustracker.core.backup.BackupManager
import com.diabb.precioustracker.core.backup.BackupOutcome
import com.diabb.precioustracker.core.data.PreciousDatabase
import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.ReminderCoordinator
import com.diabb.precioustracker.core.domain.SurfaceSync
import com.diabb.precioustracker.core.domain.TrackingController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: PreciousDatabase
    private lateinit var timeSource: FakeTimeSource
    private lateinit var controller: TrackingController
    private lateinit var backupManager: BackupManager
    private lateinit var syncSignals: Channel<Unit>
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = PreciousDatabase.createInMemory(context)
        timeSource = FakeTimeSource()
        syncSignals = Channel(Channel.UNLIMITED)
        val dispatcher = UnconfinedTestDispatcher()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = TestScope(dispatcher),
            produceFile = { File(tempFolder.newFolder(), "settings_vm.preferences_pb") },
        )
        val prefs = PreferencesStore.forTesting(dataStore)
        controller = TrackingController(
            sessionDao = db.sessionDao(),
            spermTestDao = db.spermTestDao(),
            preferences = prefs,
            timeSource = timeSource,
            reminders = object : ReminderCoordinator {
                override suspend fun syncSchedules(progress: ActiveWearProgress, settings: AppSettings) = Unit
                override fun cancelAll() = Unit
            },
            surfaceSync = object : SurfaceSync {
                override fun requestRefresh() {
                    syncSignals.trySend(Unit)
                }
            },
        )
        backupManager = BackupManager.forTesting(
            context = context,
            database = db,
            sessionDao = db.sessionDao(),
            spermTestDao = db.spermTestDao(),
            preferences = prefs,
            timeSource = timeSource,
            controller = controller,
            ioDispatcher = dispatcher,
        )
        viewModel = SettingsViewModel(controller, backupManager)
        viewModelStore = ViewModelStore().apply { put("settings", viewModel) }
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        db.close()
    }

    @Test
    fun `settings actions update preferences and backup actions emit feedback`() = runTest {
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

            viewModel.feedback.test {
                viewModel.onAction(SettingsAction.ExportJson)
                assertEquals(BackupOutcome.NothingToExport, awaitItem())

                controller.start()
                timeSource.advanceHours(2)
                controller.finish()

                viewModel.onAction(SettingsAction.ExportJson)
                val exported = awaitItem()
                assertTrue(exported is BackupOutcome.Exported)

                controller.clearAll()
                viewModel.onAction(SettingsAction.RestoreJson)
                val restored = awaitItem()
                assertEquals(BackupOutcome.Restored(sessionsImported = 1, spermTestsImported = 0), restored)

                // ClearAll without deleting backups preserves the backup file
                viewModel.onAction(SettingsAction.ClearAll(deleteBackups = false))
                assertEquals(BackupOutcome.Cleared(backupsDeleted = false), awaitItem())
                syncSignals.receive()
                assertTrue(db.sessionDao().getAllSessions().isEmpty())

                viewModel.onAction(SettingsAction.RestoreJson)
                assertEquals(BackupOutcome.Restored(sessionsImported = 1, spermTestsImported = 0), awaitItem())

                // ClearAll with deleteBackups = true also deletes backup files
                viewModel.onAction(SettingsAction.ClearAll(deleteBackups = true))
                assertEquals(BackupOutcome.Cleared(backupsDeleted = true), awaitItem())
                syncSignals.receive()

                viewModel.onAction(SettingsAction.RestoreJson)
                assertEquals(BackupOutcome.NoFileFound, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun ReceiveTurbine<SettingsUiState>.awaitUntil(predicate: (SettingsUiState) -> Boolean): SettingsUiState {
        while (true) {
            val item = awaitItem()
            if (predicate(item)) return item
        }
    }
}
