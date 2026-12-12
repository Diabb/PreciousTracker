package com.diabb.precioustracker.feature.tracker

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.diabb.precioustracker.FakeTimeSource
import com.diabb.precioustracker.MainDispatcherRule
import com.diabb.precioustracker.core.data.PreciousDatabase
import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.ReminderCoordinator
import com.diabb.precioustracker.core.domain.SurfaceSync
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrackerViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: PreciousDatabase
    private lateinit var timeSource: FakeTimeSource
    private lateinit var controller: TrackingController
    private lateinit var syncSignals: Channel<Unit>
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var viewModel: TrackerViewModel

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = PreciousDatabase.createInMemory(context)
        timeSource = FakeTimeSource()
        syncSignals = Channel(Channel.UNLIMITED)
        val dataStore = PreferenceDataStoreFactory.create(
            scope = TestScope(UnconfinedTestDispatcher()),
            produceFile = { File(tempFolder.newFolder(), "tracker_vm.preferences_pb") },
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
        viewModel = TrackerViewModel(controller, timeSource, mainDispatcherRule.dispatcher)
        viewModelStore = ViewModelStore().apply { put("tracker", viewModel) }
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        db.close()
    }

    @Test
    fun `togglePrimary and finish update status and worn duration`() = runTest {
        try {
            viewModel.uiState.test {
                var latest = awaitItem()
                assertEquals(WearStatus.IDLE, latest.progress.status)

                viewModel.onAction(TrackerAction.TogglePrimary)
                syncSignals.receive()
                latest = awaitUntil { it.progress.status == WearStatus.WEARING }
                assertEquals(WearStatus.WEARING, latest.progress.status)

                timeSource.advanceHours(5)
                viewModel.onAction(TrackerAction.TickNow)
                latest = awaitUntil { it.progress.wornMillis == 5 * 3_600_000L }
                assertEquals(5 * 3_600_000L, latest.progress.wornMillis)

                viewModel.onAction(TrackerAction.TogglePrimary)
                syncSignals.receive()
                latest = awaitUntil { it.progress.status == WearStatus.PAUSED }
                assertEquals(WearStatus.PAUSED, latest.progress.status)

                viewModel.onAction(TrackerAction.FinishSession)
                syncSignals.receive()
                latest = awaitUntil { it.progress.status == WearStatus.IDLE }
                assertTrue(latest.progress.wornMillis >= 5 * 3_600_000L)
                cancelAndIgnoreRemainingEvents()
            }
        } finally {
            viewModelStore.clear()
        }
    }

    @Test
    fun `periodic ticker emits while subscribed and stops when unsubscribed`() = runTest(mainDispatcherRule.dispatcher) {
        viewModel.uiState.test {
            awaitItem()
            viewModel.onAction(TrackerAction.TogglePrimary)
            syncSignals.receive()
            awaitUntil { it.progress.status == WearStatus.WEARING }

            timeSource.advanceMinutes(10)
            testScheduler.advanceTimeBy(TrackerViewModel.TICK_INTERVAL_MS)
            val ticked = awaitUntil { it.progress.wornMillis == 10 * 60_000L }
            assertEquals(10 * 60_000L, ticked.progress.wornMillis)
            cancelAndIgnoreRemainingEvents()
        }

        testScheduler.advanceTimeBy(TrackerViewModel.STOP_TIMEOUT_MS + 1_000L)
        val snapshotWhileUnsubscribed = viewModel.uiState.value.now

        timeSource.advanceHours(1)
        testScheduler.advanceTimeBy(TrackerViewModel.TICK_INTERVAL_MS * 4)
        assertEquals(snapshotWhileUnsubscribed, viewModel.uiState.value.now)

        viewModel.uiState.test {
            val resumed = awaitUntil { it.now == timeSource.now() }
            assertEquals(70 * 60_000L, resumed.progress.wornMillis)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `togglePrimary after idle delay uses fresh now for estimatedGoalEnd`() = runTest(mainDispatcherRule.dispatcher) {
        viewModel.uiState.test {
            awaitUntil { it.progress.status == WearStatus.IDLE }

            timeSource.advanceMinutes(45)
            viewModel.onAction(TrackerAction.TogglePrimary)
            syncSignals.receive()

            val wearing = awaitUntil { it.progress.status == WearStatus.WEARING }
            assertEquals(timeSource.now(), wearing.now)
            assertEquals(timeSource.now().plusSeconds(15 * 3600L), wearing.progress.estimatedGoalEnd)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `minuteAlignedTicks keeps counting continuously across midnight and resets after finish on new day`() = runTest(mainDispatcherRule.dispatcher) {
        timeSource.current = java.time.Instant.parse("2026-11-28T23:59:45Z")
        viewModel.uiState.test {
            awaitUntil { it.progress.status == WearStatus.IDLE }

            viewModel.onAction(TrackerAction.TogglePrimary)
            syncSignals.receive()
            awaitUntil { it.progress.status == WearStatus.WEARING }

            // 15 seconds until 2026-11-29T00:00:00Z -> continuous session keeps the 15s
            timeSource.current = java.time.Instant.parse("2026-11-29T00:00:00Z")
            testScheduler.advanceTimeBy(15_000L)
            val atMidnight = awaitUntil { it.now == java.time.Instant.parse("2026-11-29T00:00:00Z") }
            assertEquals(15_000L, atMidnight.progress.wornMillis)

            // Next full minute tick (60s) -> 75s cumulative
            timeSource.advanceMinutes(1)
            testScheduler.advanceTimeBy(60_000L)
            val afterOneMinute = awaitUntil { it.progress.wornMillis == 75_000L }
            assertEquals(75_000L, afterOneMinute.progress.wornMillis)

            // Finishing on the new day logs the session to 2026-11-28 and leaves 2026-11-29 at 0
            viewModel.onAction(TrackerAction.FinishSession)
            syncSignals.receive()
            val finished = awaitUntil { it.progress.status == WearStatus.IDLE }
            assertEquals(0L, finished.progress.wornMillis)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `redundant TickNow within same minute does not emit duplicate uiState`() = runTest(mainDispatcherRule.dispatcher) {
        timeSource.current = java.time.Instant.parse("2026-11-28T10:00:00Z")
        viewModel.uiState.test {
            awaitUntil { it.progress.status == WearStatus.IDLE }

            viewModel.onAction(TrackerAction.TogglePrimary)
            syncSignals.receive()
            awaitUntil { it.progress.status == WearStatus.WEARING }

            // Simulate AmbientTickEffect firing 20s later in the exact same minute
            timeSource.current = java.time.Instant.parse("2026-11-28T10:00:20Z")
            viewModel.onAction(TrackerAction.TickNow)
            expectNoEvents()

            // Once the minute actually rolls over, uiState emits normally
            timeSource.current = java.time.Instant.parse("2026-11-28T10:01:00Z")
            viewModel.onAction(TrackerAction.TickNow)
            val nextMinute = awaitUntil { it.progress.wornMillis == 60_000L }
            assertEquals(60_000L, nextMinute.progress.wornMillis)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun ReceiveTurbine<TrackerUiState>.awaitUntil(predicate: (TrackerUiState) -> Boolean): TrackerUiState {
        while (true) {
            val item = awaitItem()
            if (predicate(item)) return item
        }
    }
}
