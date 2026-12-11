package com.diabb.precioustracker.core.domain

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.diabb.precioustracker.FakeTimeSource
import com.diabb.precioustracker.core.data.PreciousDatabase
import com.diabb.precioustracker.core.data.PreferencesStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrackingControllerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: PreciousDatabase
    private lateinit var timeSource: FakeTimeSource
    private lateinit var controller: TrackingController
    private var syncCalls = 0
    private var reminderSyncs = 0

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = PreciousDatabase.createInMemory(context)
        timeSource = FakeTimeSource()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = TestScope(UnconfinedTestDispatcher()),
            produceFile = { File(tempFolder.newFolder(), "prefs.preferences_pb") },
        )
        val prefs = PreferencesStore.forTesting(dataStore)
        controller = TrackingController(
            sessionDao = db.sessionDao(),
            spermTestDao = db.spermTestDao(),
            preferences = prefs,
            timeSource = timeSource,
            reminders = object : ReminderCoordinator {
                override suspend fun syncSchedules(progress: ActiveWearProgress, settings: AppSettings) {
                    reminderSyncs++
                }

                override fun cancelAll() {
                    reminderSyncs = 0
                }
            },
            surfaceSync = object : SurfaceSync {
                override fun requestRefresh() {
                    syncCalls++
                }
            },
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `togglePrimaryAction cycles idle to wearing to paused to wearing`() = runTest {
        assertEquals(WearStatus.IDLE, controller.currentProgressSnapshot().status)

        controller.togglePrimaryAction()
        assertEquals(WearStatus.WEARING, controller.currentProgressSnapshot().status)

        timeSource.advanceHours(2)
        controller.togglePrimaryAction()
        assertEquals(WearStatus.PAUSED, controller.currentProgressSnapshot().status)

        timeSource.advanceHours(1)
        controller.togglePrimaryAction()
        assertEquals(WearStatus.WEARING, controller.currentProgressSnapshot().status)

        controller.finish()
        assertEquals(WearStatus.IDLE, controller.currentProgressSnapshot().status)
        assertEquals(2 * 3_600_000L, controller.currentProgressSnapshot().wornMillis)
        assertEquals(4, syncCalls)
    }

    @Test
    fun `addManualSession validates range future and overlap`() = runTest {
        val now = timeSource.now()
        assertEquals(
            ManualSessionResult.InvalidRange,
            controller.addManualSession(now.minusSeconds(100), now.minusSeconds(200)),
        )
        assertEquals(
            ManualSessionResult.FutureEnd,
            controller.addManualSession(now.minusSeconds(100), now.plusSeconds(100)),
        )

        val start = now.minusSeconds(4 * 3600)
        val end = now.minusSeconds(2 * 3600)
        assertEquals(ManualSessionResult.Success, controller.addManualSession(start, end))
        assertEquals(
            ManualSessionResult.Overlap,
            controller.addManualSession(start.plusSeconds(1800), end.plusSeconds(1800)),
        )
    }

    @Test
    fun `currentProgressSnapshot accumulates overnight session continuously and resets after finish on next day`() = runTest {
        timeSource.advanceHours(5) // 14:00
        controller.start()
        timeSource.advanceHours(14) // 04:00 next day => 14h worn
        val overnight = controller.currentProgressSnapshot()
        assertEquals(WearStatus.WEARING, overnight.status)
        assertEquals(14 * 3_600_000L, overnight.wornMillis)
        assertEquals(false, overnight.isGoalReached)
        assertEquals(false, overnight.isOvertime24h)

        timeSource.advanceHours(11) // 25h total continuous
        val overtime = controller.currentProgressSnapshot()
        assertEquals(25 * 3_600_000L, overtime.wornMillis)
        assertEquals(true, overtime.isGoalReached)
        assertEquals(true, overtime.isOvertime24h)

        controller.finish()
        val afterFinish = controller.currentProgressSnapshot()
        assertEquals(WearStatus.IDLE, afterFinish.status)
        assertEquals(0L, afterFinish.wornMillis)
    }

    @Test
    fun `timezone change mid-session keeps active progress accurate across local date shift`() = runTest {
        timeSource.zone = ZoneId.of("Europe/Paris")
        timeSource.current = Instant.parse("2026-06-10T21:30:00Z") // 23:30 Paris
        controller.start()

        timeSource.zone = ZoneId.of("Asia/Tokyo") // shifts session start to 2026-06-11 06:30 JST
        timeSource.advanceHours(4)
        val snapshot = controller.currentProgressSnapshot()

        assertEquals(WearStatus.WEARING, snapshot.status)
        assertEquals(4 * WearEngine.MILLIS_PER_HOUR, snapshot.wornMillis)
        assertEquals(Instant.parse("2026-06-11T12:30:00Z"), snapshot.estimatedGoalEnd)
    }
}
