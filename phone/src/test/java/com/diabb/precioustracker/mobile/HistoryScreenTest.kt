package com.diabb.precioustracker.mobile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.history.DayDetailScreen
import com.diabb.precioustracker.mobile.feature.history.HistoryScreen
import com.diabb.precioustracker.mobile.feature.history.HistoryUiState
import com.diabb.precioustracker.mobile.feature.history.SessionRangeEditorScreen
import com.diabb.precioustracker.shared.domain.HistoryTelemetryAnalytics
import com.diabb.precioustracker.shared.domain.HistoryWindowStats
import com.diabb.precioustracker.shared.domain.MonthlyStatsPoint
import com.diabb.precioustracker.shared.domain.SnapshotDayBarPoint
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotSegmentSummary
import com.diabb.precioustracker.shared.domain.SnapshotSessionSummary
import com.diabb.precioustracker.shared.domain.WearProfileStats
import com.diabb.precioustracker.shared.domain.WeekdayStatsPoint
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `history screen renders chart labels, summary cards, and add fab`() {
        val today = LocalDate.of(2026, 12, 20)
        val summary = SnapshotDaySummary(
            date = today,
            totalMillis = 15L * 3_600_000L,
            goalReached = true,
            sessions = listOf(
                SnapshotSessionSummary(
                    sessionId = 7L,
                    totalMillis = 15L * 3_600_000L,
                    isManual = true,
                    segments = listOf(
                        SnapshotSegmentSummary(
                            Instant.parse("2026-12-20T06:00:00Z"),
                            Instant.parse("2026-12-20T21:00:00Z"),
                        ),
                    ),
                ),
            ),
        )
        var added = false
        composeRule.setContent {
            PreciousMobileTheme {
                HistoryScreen(
                    state = HistoryUiState(
                        windowDays = 7,
                        bars = persistentListOf(SnapshotDayBarPoint(today, 1f, true, true)),
                        dailySummaries = persistentListOf(summary),
                        stats = HistoryWindowStats(
                            streakDays = 3,
                            averageDailyMillis = 15L * 3_600_000L,
                            goalMetDays = 1,
                            totalDays = 7,
                            bestStreakDays = 4,
                            totalWornMillis = 15L * 3_600_000L,
                            activeDays = 1,
                            averageActiveDayMillis = 15L * 3_600_000L,
                            successRatePercent = 100,
                        ),
                        monthlyComparison = persistentListOf(
                            MonthlyStatsPoint(
                                yearMonth = YearMonth.of(2026, 12),
                                trackedDays = 10,
                                evaluatedDays = 10,
                                goalMetDays = 9,
                                successRatePercent = 90,
                                totalWornMillis = 150L * 3_600_000L,
                                averageActiveDayMillis = 15L * 3_600_000L,
                                deltaSuccessRateVsPrevious = 5,
                            ),
                        ),
                        wearProfile = WearProfileStats(
                            weekdayStats = DayOfWeek.entries.map {
                                WeekdayStatsPoint(it, 2, 2, 100, 15L * 3_600_000L)
                            },
                            averageStartMinuteOfDay = 7 * 60,
                            averageEndMinuteOfDay = 22 * 60,
                            averageDailyPauseMillis = 30 * 60_000L,
                            averagePausesPerDay = 1.0,
                            analyzedDays = 10,
                        ),
                        isConnected = true,
                    ),
                    onSelectWindow = {},
                    onOpenDay = {},
                    onAddSession = { added = true },
                )
            }
        }
        composeRule.onNodeWithText("7 days").assertIsDisplayed()
        composeRule.onNodeWithText("30 days").assertIsDisplayed()
        composeRule.onNodeWithText("90 days").assertIsDisplayed()
        composeRule.onNodeWithText("15h · 15h/d avg").assertIsDisplayed()
        composeRule.onNodeWithText("Stats").assertDoesNotExist()
        composeRule.onNodeWithText("Success rate").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Best day").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("All-time total").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Trends"))
        composeRule.onNodeWithText("Trends").performClick()
        composeRule.onNodeWithText("Monthly evolution").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Profile"))
        composeRule.onNodeWithText("Profile").performClick()
        composeRule.onNodeWithText("Wear profile").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Add session").assertIsDisplayed().performClick()
        assertTrue(added)
    }

    @Test
    fun `history screen shows conditional stats tab when geek stats enabled`() {
        val today = LocalDate.of(2026, 12, 20)
        val summary = SnapshotDaySummary(
            date = today,
            totalMillis = 15L * 3_600_000L,
            goalReached = true,
            sessions = listOf(
                SnapshotSessionSummary(
                    sessionId = 7L,
                    totalMillis = 15L * 3_600_000L,
                    isManual = true,
                    segments = listOf(
                        SnapshotSegmentSummary(
                            Instant.parse("2026-12-20T06:00:00Z"),
                            Instant.parse("2026-12-20T21:00:00Z"),
                        ),
                    ),
                ),
            ),
        )
        val telemetry = HistoryTelemetryAnalytics.compute(listOf(summary), today, ZoneId.systemDefault(), goalHours = 15)
        composeRule.setContent {
            PreciousMobileTheme {
                HistoryScreen(
                    state = HistoryUiState(
                        windowDays = 7,
                        bars = persistentListOf(SnapshotDayBarPoint(today, 1f, true, true)),
                        dailySummaries = persistentListOf(summary),
                        isConnected = true,
                        today = today,
                        geekStatsEnabled = true,
                        telemetry = telemetry,
                    ),
                    onSelectWindow = {},
                    onOpenDay = {},
                    onAddSession = {},
                )
            }
        }
        composeRule.onNodeWithText("Stats").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("STATISTICAL TELEMETRY").assertIsDisplayed()
    }

    @Test
    fun `history screen shows loading state instead of empty hint before initial load`() {
        composeRule.setContent {
            PreciousMobileTheme {
                HistoryScreen(
                    state = HistoryUiState(isLoaded = false),
                    onSelectWindow = {},
                    onOpenDay = {},
                    onAddSession = {},
                )
            }
        }
        composeRule.onNodeWithText("Loading data...").assertIsDisplayed()
        composeRule.onNodeWithText("No wear history yet").assertDoesNotExist()
    }

    @Test
    fun `day detail screen renders manual badge and delete confirmation`() {
        val today = LocalDate.of(2026, 12, 20)
        val summary = SnapshotDaySummary(
            date = today,
            totalMillis = 15L * 3_600_000L,
            goalReached = true,
            sessions = listOf(
                SnapshotSessionSummary(
                    sessionId = 7L,
                    totalMillis = 15L * 3_600_000L,
                    isManual = true,
                    segments = listOf(
                        SnapshotSegmentSummary(
                            Instant.parse("2026-12-20T06:00:00Z"),
                            Instant.parse("2026-12-20T21:00:00Z"),
                        ),
                    ),
                ),
            ),
        )
        var deletedId: Long? = null

        composeRule.setContent {
            PreciousMobileTheme {
                DayDetailScreen(
                    date = today,
                    summary = summary,
                    isConnected = true,
                    isBusy = false,
                    onBack = {},
                    onAddSession = {},
                    onRemoveWearTime = {},
                    onDeleteSession = { deletedId = it },
                )
            }
        }
        composeRule.onNodeWithText("Manual").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Delete").performClick()
        composeRule.onNodeWithText("Confirm").performClick()
        assertEquals(7L, deletedId)
    }

    @Test
    fun `day detail renders overnight and ongoing markers`() {
        val day = LocalDate.of(2026, 12, 20)
        val summary = SnapshotDaySummary(
            date = day,
            totalMillis = 10L * 3_600_000L,
            goalReached = false,
            sessions = listOf(
                SnapshotSessionSummary(
                    sessionId = 1L,
                    totalMillis = 10L * 3_600_000L,
                    isManual = false,
                    segments = listOf(
                        SnapshotSegmentSummary(
                            Instant.parse("2026-12-20T22:00:00Z"),
                            Instant.parse("2026-12-21T02:00:00Z"),
                        ),
                        SnapshotSegmentSummary(
                            Instant.parse("2026-12-20T10:00:00Z"),
                            null,
                        ),
                    ),
                ),
            ),
        )
        composeRule.setContent {
            PreciousMobileTheme {
                DayDetailScreen(
                    date = day,
                    summary = summary,
                    isConnected = true,
                    isBusy = false,
                    onBack = {},
                    onAddSession = {},
                    onRemoveWearTime = {},
                    onDeleteSession = {},
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("(+1d)", substring = true))
        composeRule.onNodeWithText("(+1d)", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("ongoing", substring = true).assertIsDisplayed()
    }

    @Test
    fun `history screen calendar exposes accessible day description and uses state today`() {
        val today = LocalDate.of(2026, 12, 20)
        val yesterday = today.minusDays(1)
        val formatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
        val goalDayDescription = "${formatter.format(yesterday)}, 15h worn, goal reached"
        val todayDescription = "${formatter.format(today)}, no wear recorded"
        val summary = SnapshotDaySummary(
            date = yesterday,
            totalMillis = 15L * 3_600_000L,
            goalReached = true,
        )

        composeRule.setContent {
            PreciousMobileTheme {
                HistoryScreen(
                    state = HistoryUiState(
                        windowDays = 7,
                        bars = persistentListOf(
                            SnapshotDayBarPoint(yesterday, 1f, true, false),
                            SnapshotDayBarPoint(today, 0f, false, true),
                        ),
                        dailySummaries = persistentListOf(summary),
                        stats = HistoryWindowStats(
                            streakDays = 1,
                            averageDailyMillis = 15L * 3_600_000L,
                            goalMetDays = 1,
                            totalDays = 7,
                        ),
                        isConnected = true,
                        today = today,
                    ),
                    onSelectWindow = {},
                    onOpenDay = {},
                    onAddSession = {},
                )
            }
        }

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription(goalDayDescription))
        composeRule.onNodeWithContentDescription(goalDayDescription).assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription(todayDescription))
        composeRule.onNodeWithContentDescription(todayDescription).assertIsDisplayed()
    }

    @Test
    fun `session range editor submits valid range`() {
        var savedStart = 0L
        var savedEnd = 0L
        val day = LocalDate.of(2026, 12, 20)
        val summary = SnapshotDaySummary(
            date = day,
            totalMillis = 2L * 3_600_000L,
            goalReached = false,
            sessions = listOf(
                SnapshotSessionSummary(
                    sessionId = 1L,
                    totalMillis = 2L * 3_600_000L,
                    isManual = false,
                    segments = listOf(
                        SnapshotSegmentSummary(
                            day.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant(),
                            day.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant(),
                        ),
                    ),
                ),
            ),
        )
        composeRule.setContent {
            PreciousMobileTheme {
                SessionRangeEditorScreen(
                    title = "Edit wear time",
                    initialDate = day,
                    isEnabled = true,
                    onBack = {},
                    onSave = { startMs, endMs ->
                        savedStart = startMs
                        savedEnd = endMs
                    },
                    dailySummaries = listOf(summary),
                )
            }
        }
        composeRule.onNodeWithText("Snap to free slot").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Start").performScrollTo().performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Save").assertIsDisplayed().performClick()
        assertTrue(savedEnd > savedStart)
    }

    @Test
    fun `session range editor removal mode applies quick duration preset`() {
        val day = LocalDate.of(2026, 12, 20)
        val summary = SnapshotDaySummary(
            date = day,
            totalMillis = 4L * 3_600_000L,
            goalReached = false,
            sessions = listOf(
                SnapshotSessionSummary(
                    sessionId = 1L,
                    totalMillis = 4L * 3_600_000L,
                    isManual = false,
                    segments = listOf(
                        SnapshotSegmentSummary(
                            Instant.parse("2026-12-20T08:00:00Z"),
                            Instant.parse("2026-12-20T12:00:00Z"),
                        ),
                    ),
                ),
            ),
        )
        var removedStart = 0L
        var removedEnd = 0L
        var removedTargetDay: Long? = day.toEpochDay()
        composeRule.setContent {
            PreciousMobileTheme {
                SessionRangeEditorScreen(
                    title = "Edit wear time",
                    initialDate = day,
                    isEnabled = true,
                    onBack = {},
                    onSave = { _, _ -> },
                    initialRemoval = true,
                    dailySummaries = listOf(summary),
                    onRemoveSave = { startMs, endMs, targetDay ->
                        removedStart = startMs
                        removedEnd = endMs
                        removedTargetDay = targetDay
                    },
                )
            }
        }
        composeRule.onNodeWithText("Add").assertIsDisplayed()
        composeRule.onNodeWithText("Remove").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
        composeRule.onNodeWithText("30m").performClick()
        composeRule.onNodeWithText("Day total: 4h to 3h30 / 15h").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Remove time").assertIsDisplayed().performClick()
        assertEquals(30L * 60_000L, removedEnd - removedStart)
        assertEquals(null, removedTargetDay)
    }
}
