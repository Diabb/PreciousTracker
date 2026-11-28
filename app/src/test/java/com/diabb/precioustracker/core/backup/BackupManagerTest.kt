package com.diabb.precioustracker.core.backup

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.diabb.precioustracker.FakeTimeSource
import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.data.PreciousDatabase
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.ReminderCoordinator
import com.diabb.precioustracker.core.domain.SurfaceSync
import com.diabb.precioustracker.core.domain.TrackingController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupManagerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: PreciousDatabase
    private lateinit var prefs: PreferencesStore
    private lateinit var timeSource: FakeTimeSource
    private lateinit var controller: TrackingController
    private lateinit var backupManager: BackupManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = PreciousDatabase.createInMemory(context)
        timeSource = FakeTimeSource()
        val dispatcher = UnconfinedTestDispatcher()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = TestScope(dispatcher),
            produceFile = { File(tempFolder.newFolder(), "backup_prefs.preferences_pb") },
        )
        prefs = PreferencesStore.forTesting(dataStore)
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
                override fun requestRefresh() = Unit
            },
        )
        backupManager = BackupManager.forTesting(
            context = context,
            sessionDao = db.sessionDao(),
            spermTestDao = db.spermTestDao(),
            preferences = prefs,
            timeSource = timeSource,
            controller = controller,
            ioDispatcher = dispatcher,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `json export and restore preserves sessions tests settings and is idempotent`() = runTest {
        controller.setGoalHours(16)
        controller.start()
        timeSource.advanceHours(3)
        controller.pause()
        timeSource.advanceHours(1)
        controller.resume()
        timeSource.advanceHours(4)
        controller.finish()
        controller.addSpermTest(
            date = Instant.parse("2026-10-01T12:00:00Z"),
            concentrationMillionPerMl = 0.7,
            mobilityPercent = 15,
        )

        val exported = backupManager.exportJsonBackup()
        assertTrue(exported is BackupOutcome.Exported)
        val fileName = (exported as BackupOutcome.Exported).fileName
        val savedJson = File(File(context.getExternalFilesDir(null), "exports"), fileName).readText()

        controller.clearAll()
        controller.setGoalHours(12)
        assertTrue(db.sessionDao().getAllSessions().isEmpty())

        val restored = backupManager.importJsonContent(savedJson)
        assertEquals(BackupOutcome.Restored(sessionsImported = 1, spermTestsImported = 1), restored)
        assertEquals(16, prefs.getSettings().goalHours)
        assertEquals(2, db.sessionDao().getAllSessions().single().segments.size)

        // Second import is idempotent
        assertEquals(BackupOutcome.AlreadyUpToDate, backupManager.importJsonContent(savedJson))
    }

    @Test
    fun `csv import restores daily durations and sperm tests`() = runTest {
        val sampleCsv = """
            Date,Duration (min),Duration (h),Goal (h),Goal Reached
            2026-11-26,900,15.00,15,YES
            2026-11-27,720,12.00,15,NO

            Date,Concentration (M/mL),Mobility (%)
            2026-10-15,0.50,10
        """.trimIndent()

        val result = backupManager.importCsvContent(sampleCsv)
        assertEquals(BackupOutcome.Restored(sessionsImported = 2, spermTestsImported = 1), result)
        assertEquals(2, db.sessionDao().getAllSessions().size)
        assertEquals(1, db.spermTestDao().getAll().size)

        assertEquals(BackupOutcome.AlreadyUpToDate, backupManager.importCsvContent(sampleCsv))
    }

    @Test
    fun `invalid json returns InvalidFile`() = runTest {
        assertEquals(BackupOutcome.InvalidFile, backupManager.importJsonContent("{not valid json"))
    }
}
