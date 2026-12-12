package com.diabb.precioustracker.feature.history

import app.cash.turbine.test
import com.diabb.precioustracker.MainDispatcherRule
import com.diabb.precioustracker.PreciousTestRule
import com.diabb.precioustracker.awaitUntil
import com.diabb.precioustracker.core.domain.ManualSessionResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HistoryViewModelTest {
    @get:Rule(order = 0)
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule(order = 1)
    val harness = PreciousTestRule(
        initialInstant = Instant.parse("2026-11-28T20:00:00Z"),
        prefsFileName = "history_vm.preferences_pb",
    )

    private lateinit var viewModel: HistoryViewModel

    @Before
    fun setUp() {
        viewModel = harness.register(
            "history",
            HistoryViewModel(harness.controller, harness.timeSource, mainDispatcherRule.dispatcher),
        )
    }

    @Test
    fun `addManualSession emits Saved and updates summaries then DeleteSession removes it`() = runTest {
        val today = harness.timeSource.now().atZone(harness.timeSource.zoneId()).toLocalDate()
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
        val today = harness.timeSource.now().atZone(harness.timeSource.zoneId()).toLocalDate()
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
        val stored = harness.db.sessionDao().getAllSessions().single().session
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
        val today = harness.timeSource.now().atZone(harness.timeSource.zoneId()).toLocalDate()
        val yesterday = today.minusDays(1)
        harness.controller.addManualSession(
            start = yesterday.atTime(9, 0).atZone(harness.timeSource.zoneId()).toInstant(),
            end = yesterday.atTime(13, 0).atZone(harness.timeSource.zoneId()).toInstant(),
        )
        harness.controller.addManualSession(
            start = today.atTime(8, 0).atZone(harness.timeSource.zoneId()).toInstant(),
            end = today.atTime(14, 0).atZone(harness.timeSource.zoneId()).toInstant(),
        )

        viewModel.observeDaySummary(yesterday).test {
            val summary = awaitItem()
            assertEquals(yesterday, summary?.date)
            assertEquals(4 * 3_600_000L, summary?.totalMillis)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `initial 60-day history window skips older sessions when streak is short`() = runTest {
        val zone = harness.timeSource.zoneId()
        val today = harness.timeSource.now().atZone(zone).toLocalDate()
        val oldDate = today.minusDays(90)

        harness.db.sessionDao().insertCompletedSession(
            startedAt = oldDate.atTime(8, 0).atZone(zone).toInstant(),
            endedAt = oldDate.atTime(16, 0).atZone(zone).toInstant(),
            isManual = false,
        )
        harness.db.sessionDao().insertCompletedSession(
            startedAt = today.atTime(2, 0).atZone(zone).toInstant(),
            endedAt = today.atTime(17, 0).atZone(zone).toInstant(),
            isManual = false,
        )

        viewModel.uiState.test {
            val state = awaitUntil { it.days.any { day -> day.date == today } }
            assertEquals(1, state.streak)
            assertFalse("Sessions older than 60 days should not be loaded for short streaks", state.days.any { it.date == oldDate })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `adaptive history window widens automatically for streaks longer than 60 days`() = runTest {
        val zone = harness.timeSource.zoneId()
        val today = harness.timeSource.now().atZone(zone).toLocalDate()

        for (daysAgo in 0L until 65L) {
            val date = today.minusDays(daysAgo)
            val start = date.atTime(2, 0).atZone(zone).toInstant()
            val end = date.atTime(17, 0).atZone(zone).toInstant()
            harness.db.sessionDao().insertCompletedSession(startedAt = start, endedAt = end, isManual = false)
        }

        viewModel.uiState.test {
            val widened = awaitUntil { it.streak == 65 }
            assertEquals(65, widened.streak)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `defaultManualEndTime caps at current time on today and adds goalHours on past days`() {
        val today = java.time.LocalDate.of(2026, 11, 28)
        val yesterday = today.minusDays(1)

        // Today at 14:36, start 08:00, goal 15h (23:00 > 14:36) -> capped to 14:36
        assertEquals(
            LocalTime.of(14, 36),
            defaultManualEndTime(
                selectedDate = today,
                today = today,
                startTime = LocalTime.of(8, 0),
                goalHours = 15,
                nowTime = LocalTime.of(14, 36, 42),
            ),
        )

        // Today at 23:30, start 08:00, goal 15h (23:00 <= 23:30) -> 23:00
        assertEquals(
            LocalTime.of(23, 0),
            defaultManualEndTime(
                selectedDate = today,
                today = today,
                startTime = LocalTime.of(8, 0),
                goalHours = 15,
                nowTime = LocalTime.of(23, 30),
            ),
        )

        // Past day, start 09:00, goal 15h -> 00:00 next day
        assertEquals(
            LocalTime.of(0, 0),
            defaultManualEndTime(
                selectedDate = yesterday,
                today = today,
                startTime = LocalTime.of(9, 0),
                goalHours = 15,
                nowTime = LocalTime.of(14, 36),
            ),
        )
    }
}
