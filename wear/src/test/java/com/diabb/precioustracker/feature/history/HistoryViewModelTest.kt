package com.diabb.precioustracker.feature.history

import app.cash.turbine.test
import com.diabb.precioustracker.MainDispatcherRule
import com.diabb.precioustracker.PreciousTestRule
import com.diabb.precioustracker.awaitUntil
import com.diabb.precioustracker.core.domain.ManualSessionResult
import com.diabb.precioustracker.core.domain.RemoveWearTimeResult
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
import java.time.LocalTime
import java.time.YearMonth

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

    @Test
    fun `removeWearTime emits Saved updates day summary and surfaces validation errors`() = runTest {
        val today = harness.timeSource.now().atZone(harness.timeSource.zoneId()).toLocalDate()
        harness.controller.addManualSession(
            start = today.atTime(8, 0).atZone(harness.timeSource.zoneId()).toInstant(),
            end = today.atTime(18, 0).atZone(harness.timeSource.zoneId()).toInstant(),
        )

        viewModel.removeEvents.test {
            // Reversed range on today -> InvalidRange
            viewModel.onAction(
                HistoryAction.RemoveWearTime(
                    date = today,
                    startTime = LocalTime.of(15, 0),
                    endTime = LocalTime.of(14, 0),
                ),
            )
            assertEquals(RemoveWearTimeEvent.Error(RemoveWearTimeResult.InvalidRange), awaitItem())

            // Range outside recorded wear -> NoOverlap
            viewModel.onAction(
                HistoryAction.RemoveWearTime(
                    date = today,
                    startTime = LocalTime.of(6, 0),
                    endTime = LocalTime.of(7, 0),
                ),
            )
            assertEquals(RemoveWearTimeEvent.Error(RemoveWearTimeResult.NoOverlap), awaitItem())

            // Valid removal inside 08:00-18:00 -> 1h removed
            viewModel.onAction(
                HistoryAction.RemoveWearTime(
                    date = today,
                    startTime = LocalTime.of(14, 0),
                    endTime = LocalTime.of(15, 0),
                ),
            )
            assertEquals(RemoveWearTimeEvent.Saved, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.observeDaySummary(today).test {
            val summary = awaitUntil { it?.totalMillis == 9 * 3_600_000L }
            assertEquals(2, summary?.sessions?.single()?.segments?.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `removeWearTime handles post-midnight range on overnight session without touching next day`() = runTest {
        val zone = harness.timeSource.zoneId()
        val today = harness.timeSource.now().atZone(zone).toLocalDate()
        val yesterday = today.minusDays(1)

        // Overnight session starting yesterday 22:00 -> today 08:00 (10h)
        harness.controller.addManualSession(
            start = yesterday.atTime(22, 0).atZone(zone).toInstant(),
            end = today.atTime(8, 0).atZone(zone).toInstant(),
        )
        // Separate session today 10:00 -> 14:00 (4h)
        harness.controller.addManualSession(
            start = today.atTime(10, 0).atZone(zone).toInstant(),
            end = today.atTime(14, 0).atZone(zone).toInstant(),
        )

        viewModel.removeEvents.test {
            // Remove 02:00 -> 04:00 from yesterday's overnight session
            viewModel.onAction(
                HistoryAction.RemoveWearTime(
                    date = yesterday,
                    startTime = LocalTime.of(2, 0),
                    endTime = LocalTime.of(4, 0),
                ),
            )
            assertEquals(RemoveWearTimeEvent.Saved, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.observeDaySummary(yesterday).test {
            val summary = awaitUntil { it?.totalMillis == 8 * 3_600_000L }
            assertEquals(2, summary?.sessions?.single()?.segments?.size)
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.observeDaySummary(today).test {
            val summary = awaitUntil { it?.totalMillis == 4 * 3_600_000L }
            assertEquals(1, summary?.sessions?.single()?.segments?.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `defaultRemoveStartTime and defaultRemoveEndTime clamp cleanly on today and past days`() {
        val today = java.time.LocalDate.of(2026, 11, 28)
        val yesterday = today.minusDays(1)

        assertEquals(
            LocalTime.of(13, 36),
            defaultRemoveStartTime(today, today, LocalTime.of(14, 36, 42)),
        )
        assertEquals(
            LocalTime.MIDNIGHT,
            defaultRemoveStartTime(today, today, LocalTime.of(0, 30)),
        )
        assertEquals(
            LocalTime.of(12, 0),
            defaultRemoveStartTime(yesterday, today, LocalTime.of(14, 36)),
        )
        assertEquals(
            LocalTime.of(14, 36),
            defaultRemoveEndTime(today, today, LocalTime.of(14, 10), LocalTime.of(14, 36, 42)),
        )
        assertEquals(
            LocalTime.of(15, 0),
            defaultRemoveEndTime(yesterday, today, LocalTime.of(14, 0), LocalTime.of(14, 36)),
        )
    }

    @Test
    fun `removeWearTime returns FutureEnd for active overnight session post-midnight range exceeding now`() = runTest {
        val zone = harness.timeSource.zoneId()
        val today = harness.timeSource.now().atZone(zone).toLocalDate()
        val yesterday = today.minusDays(1)

        // Start active session yesterday at 22:00, then advance now to today 02:30
        harness.timeSource.current = yesterday.atTime(22, 0).atZone(zone).toInstant()
        harness.controller.start()
        harness.timeSource.current = today.atTime(2, 30).atZone(zone).toInstant()

        viewModel.removeEvents.test {
            viewModel.onAction(
                HistoryAction.RemoveWearTime(
                    date = yesterday,
                    startTime = LocalTime.of(1, 0),
                    endTime = LocalTime.of(3, 0),
                ),
            )
            assertEquals(RemoveWearTimeEvent.Error(RemoveWearTimeResult.FutureEnd), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `removeWearTime from today trims overnight session started yesterday and exposes carryover`() = runTest {
        val zone = harness.timeSource.zoneId()
        val today = harness.timeSource.now().atZone(zone).toLocalDate()
        val yesterday = today.minusDays(1)
        val overnightStart = yesterday.atTime(9, 19).atZone(zone).toInstant()
        val overnightEnd = today.atTime(9, 50).atZone(zone).toInstant()
        harness.timeSource.current = today.atTime(9, 54).atZone(zone).toInstant()

        harness.db.sessionDao().insertCompletedSession(
            startedAt = overnightStart,
            endedAt = overnightEnd,
            isManual = false,
        )

        viewModel.observePreviousDayCarryoverSessions(today).test {
            val carryover = awaitItem()
            assertEquals(1, carryover.size)
            assertEquals(overnightStart, carryover.first().segments.first().startedAt)
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.removeEvents.test {
            viewModel.onAction(
                HistoryAction.RemoveWearTime(
                    date = today,
                    startTime = LocalTime.of(2, 30),
                    endTime = LocalTime.of(9, 45),
                ),
            )
            assertEquals(RemoveWearTimeEvent.Saved, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.observeDaySummary(yesterday).test {
            val updated = awaitItem()
            assertEquals(2, updated?.sessions?.first()?.segments?.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `removeWearTime trims both previous-day carryover and same-day session in one range`() = runTest {
        val zone = harness.timeSource.zoneId()
        val today = harness.timeSource.now().atZone(zone).toLocalDate()
        val yesterday = today.minusDays(1)
        harness.db.sessionDao().insertCompletedSession(
            startedAt = yesterday.atTime(22, 0).atZone(zone).toInstant(),
            endedAt = today.atTime(6, 0).atZone(zone).toInstant(),
            isManual = false,
        )
        harness.db.sessionDao().insertCompletedSession(
            startedAt = today.atTime(7, 0).atZone(zone).toInstant(),
            endedAt = today.atTime(11, 0).atZone(zone).toInstant(),
            isManual = false,
        )

        viewModel.removeEvents.test {
            viewModel.onAction(
                HistoryAction.RemoveWearTime(
                    date = today,
                    startTime = LocalTime.of(5, 0),
                    endTime = LocalTime.of(8, 0),
                ),
            )
            assertEquals(RemoveWearTimeEvent.Saved, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.observeDaySummary(yesterday).test {
            assertEquals(7L * 3_600_000L, awaitItem()?.totalMillis)
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.observeDaySummary(today).test {
            assertEquals(3L * 3_600_000L, awaitItem()?.totalMillis)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `groups days older than 7 into olderMonths and hides older flag when none precede window`() = runTest {
        val zone = harness.timeSource.zoneId()
        val today = harness.timeSource.now().atZone(zone).toLocalDate()
        val dayHours = listOf(
            today to 15L,
            today.minusDays(6) to 15L,
            today.minusDays(7) to 10L,
            today.minusDays(15) to 15L,
            today.minusDays(35) to 15L,
        )
        dayHours.forEach { (date, hours) ->
            val start = date.atTime(2, 0).atZone(zone).toInstant()
            harness.db.sessionDao().insertCompletedSession(
                startedAt = start,
                endedAt = start.plusSeconds(hours * 3_600L),
                isManual = false,
            )
        }

        viewModel.uiState.test {
            val state = awaitUntil { it.olderMonths.size == 2 }
            assertEquals(listOf(today, today.minusDays(6)), state.days.map { it.date })
            assertEquals(YearMonth.of(2026, 11), state.olderMonths[0].yearMonth)
            assertEquals(2, state.olderMonths[0].days.size)
            assertEquals(1, state.olderMonths[0].goalMetDays)
            assertEquals(YearMonth.of(2026, 10), state.olderMonths[1].yearMonth)
            assertEquals(1, state.olderMonths[1].days.size)
            assertEquals(1, state.olderMonths[1].goalMetDays)
            assertFalse(state.hasOlderHistory)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `loadMore widens window to include sessions older than 60 days and clears hasOlderHistory`() = runTest {
        val zone = harness.timeSource.zoneId()
        val today = harness.timeSource.now().atZone(zone).toLocalDate()
        val oldDate = today.minusDays(90)

        harness.db.sessionDao().insertCompletedSession(
            startedAt = oldDate.atTime(8, 0).atZone(zone).toInstant(),
            endedAt = oldDate.atTime(20, 0).atZone(zone).toInstant(),
            isManual = false,
        )
        harness.db.sessionDao().insertCompletedSession(
            startedAt = today.atTime(2, 0).atZone(zone).toInstant(),
            endedAt = today.atTime(17, 0).atZone(zone).toInstant(),
            isManual = false,
        )

        viewModel.uiState.test {
            val initial = awaitUntil { it.hasOlderHistory && it.days.any { day -> day.date == today } }
            assertTrue(initial.olderMonths.isEmpty())

            viewModel.onAction(HistoryAction.LoadMore)
            val expanded = awaitUntil { it.olderMonths.any { group -> group.days.any { day -> day.date == oldDate } } }
            assertFalse(expanded.hasOlderHistory)
            assertEquals(YearMonth.from(oldDate), expanded.olderMonths.single().yearMonth)
            assertEquals(0, expanded.olderMonths.single().goalMetDays)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
