package com.diabb.precioustracker.feature.history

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
import com.diabb.precioustracker.core.domain.ManualSessionResult
import com.diabb.precioustracker.core.domain.ReminderCoordinator
import com.diabb.precioustracker.core.domain.SurfaceSync
import com.diabb.precioustracker.core.domain.TrackingController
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
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: PreciousDatabase
    private lateinit var timeSource: FakeTimeSource
    private lateinit var controller: TrackingController
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var viewModel: HistoryViewModel

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = PreciousDatabase.createInMemory(context)
        timeSource = FakeTimeSource(current = Instant.parse("2026-11-28T20:00:00Z"))
        val dataStore = PreferenceDataStoreFactory.create(
            scope = TestScope(UnconfinedTestDispatcher()),
            produceFile = { File(tempFolder.newFolder(), "history_vm.preferences_pb") },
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
                override fun requestRefresh() = Unit
            },
        )
        viewModel = HistoryViewModel(controller, timeSource, mainDispatcherRule.dispatcher)
        viewModelStore = ViewModelStore().apply { put("history", viewModel) }
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        db.close()
    }

    @Test
    fun `addManualSession emits Saved and updates summaries then DeleteSession removes it`() = runTest {
        val today = timeSource.now().atZone(timeSource.zoneId()).toLocalDate()
        viewModel.uiState.test {
            awaitUntil { it.last7Days.size == 7 }

            viewModel.events.test {
                viewModel.onAction(
                    HistoryAction.AddManualSession(
                        date = today,
                        startTime = LocalTime.of(8, 0),
                        endTime = LocalTime.of(16, 0),
                    ),
                )
                assertEquals(ManualSessionEvent.Saved, awaitItem())

                // Overlapping range emits Overlap error
                viewModel.onAction(
                    HistoryAction.AddManualSession(
                        date = today,
                        startTime = LocalTime.of(10, 0),
                        endTime = LocalTime.of(12, 0),
                    ),
                )
                assertEquals(ManualSessionEvent.Error(ManualSessionResult.Overlap), awaitItem())
                cancelAndIgnoreRemainingEvents()
            }

            val withSession = awaitUntil { it.days.isNotEmpty() }
            assertEquals(8 * 3_600_000L, withSession.days.first().totalMillis)

            val sessionId = withSession.days.first().sessions.first().sessionId
            viewModel.onAction(HistoryAction.DeleteSession(sessionId))
            val afterDelete = awaitUntil { it.days.isEmpty() }
            assertEquals(0, afterDelete.days.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `addManualSession on today with end before start logs previous night as single session on start date`() = runTest {
        val today = timeSource.now().atZone(timeSource.zoneId()).toLocalDate()
        val yesterday = today.minusDays(1)
        viewModel.events.test {
            viewModel.onAction(
                HistoryAction.AddManualSession(
                    date = today,
                    startTime = LocalTime.of(23, 0),
                    endTime = LocalTime.of(7, 0),
                ),
            )
            assertEquals(ManualSessionEvent.Saved, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        val stored = db.sessionDao().getAllSessions().single().session
        assertEquals(Instant.parse("2026-11-27T23:00:00Z"), stored.startedAt)
        assertEquals(Instant.parse("2026-11-28T07:00:00Z"), stored.endedAt)

        viewModel.observeDaySummary(yesterday).test {
            val summary = awaitItem()
            assertEquals(yesterday, summary?.date)
            assertEquals(8 * 3_600_000L, summary?.totalMillis)
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.observeDaySummary(today).test {
            assertEquals(null, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeDaySummary returns only requested date summary`() = runTest {
        val today = timeSource.now().atZone(timeSource.zoneId()).toLocalDate()
        val yesterday = today.minusDays(1)
        controller.addManualSession(
            start = yesterday.atTime(9, 0).atZone(timeSource.zoneId()).toInstant(),
            end = yesterday.atTime(13, 0).atZone(timeSource.zoneId()).toInstant(),
        )
        controller.addManualSession(
            start = today.atTime(8, 0).atZone(timeSource.zoneId()).toInstant(),
            end = today.atTime(14, 0).atZone(timeSource.zoneId()).toInstant(),
        )

        viewModel.observeDaySummary(yesterday).test {
            val summary = awaitItem()
            assertEquals(yesterday, summary?.date)
            assertEquals(4 * 3_600_000L, summary?.totalMillis)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `adaptive history window excludes old sessions for short streak and widens for long streaks`() = runTest {
        val zone = timeSource.zoneId()
        val today = timeSource.now().atZone(zone).toLocalDate()

        // Insert a 65-day consecutive streak exceeding the initial 60-day query window
        for (daysAgo in 0L until 65L) {
            val date = today.minusDays(daysAgo)
            val start = date.atTime(2, 0).atZone(zone).toInstant()
            val end = date.atTime(17, 0).atZone(zone).toInstant()
            db.sessionDao().insertCompletedSession(startedAt = start, endedAt = end, isManual = false)
        }

        viewModel.uiState.test {
            val widened = awaitUntil { it.streak == 65 }
            assertEquals(65, widened.streak)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun ReceiveTurbine<HistoryUiState>.awaitUntil(predicate: (HistoryUiState) -> Boolean): HistoryUiState {
        while (true) {
            val item = awaitItem()
            if (predicate(item)) return item
        }
    }
}
