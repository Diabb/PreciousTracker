package com.diabb.precioustracker.mobile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.history.DayDetailScreen
import com.diabb.precioustracker.mobile.feature.history.HistoryScreen
import com.diabb.precioustracker.mobile.feature.history.HistoryUiState
import com.diabb.precioustracker.mobile.feature.history.SessionRangeEditorScreen
import com.diabb.precioustracker.mobile.feature.medical.AddSpermTestScreen
import com.diabb.precioustracker.mobile.feature.medical.MedicalScreen
import com.diabb.precioustracker.mobile.feature.medical.MedicalUiState
import com.diabb.precioustracker.mobile.feature.medical.SpermTestItem
import com.diabb.precioustracker.mobile.feature.settings.SettingsScreen
import com.diabb.precioustracker.mobile.feature.settings.SettingsUiState
import com.diabb.precioustracker.mobile.feature.tracker.TrackerScreen
import com.diabb.precioustracker.mobile.feature.tracker.TrackerUiState
import com.diabb.precioustracker.shared.domain.ContraceptionPhase
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.HistoryWindowStats
import com.diabb.precioustracker.shared.domain.MonthlyStatsPoint
import com.diabb.precioustracker.shared.domain.SnapshotConcentrationLevel
import com.diabb.precioustracker.shared.domain.SnapshotDayBarPoint
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotSegmentSummary
import com.diabb.precioustracker.shared.domain.SnapshotSessionSummary
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.domain.SpermTestCompliance
import com.diabb.precioustracker.shared.domain.WearProfileStats
import com.diabb.precioustracker.shared.domain.WeekdayStatsPoint
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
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
import java.time.format.DateTimeFormatter
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MobileScreensTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `tracker screen shows offline read-only banner and disables start`() {
        composeRule.setContent {
            PreciousMobileTheme {
                TrackerScreen(
                    state = TrackerUiState(
                        connectionState = WatchConnectionState.Disconnected,
                        hasSnapshot = true,
                        status = SnapshotWearStatus.IDLE,
                    ),
                    onRefresh = {},
                    onStart = {},
                    onPause = {},
                    onResume = {},
                    onFinish = {},
                )
            }
        }
        composeRule.onNodeWithText("Offline (read-only)").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Start"))
        composeRule.onNodeWithText("Start").assertIsNotEnabled()
    }

    @Test
    fun `tracker screen enables controls when connected and wearing`() {
        var medicalOpened = false
        composeRule.setContent {
            PreciousMobileTheme {
                TrackerScreen(
                    state = TrackerUiState(
                        connectionState = WatchConnectionState.Connected("w1", "Pixel Watch"),
                        hasSnapshot = true,
                        status = SnapshotWearStatus.WEARING,
                        wornMillis = 10L * 3_600_000L,
                        goalHours = 15,
                        progress = 0.66f,
                        estimatedGoalEndEpochMs = Instant.now().plusSeconds(5 * 3600L).toEpochMilli(),
                        remainingPauseMillis = 6L * 3_600_000L,
                        catchUp48hCombinedMillis = 20L * 3_600_000L,
                        catchUp48hTargetMillis = 30L * 3_600_000L,
                        catchUp48hRemainingMillis = 10L * 3_600_000L,
                    ),
                    onRefresh = {},
                    onStart = {},
                    onPause = {},
                    onResume = {},
                    onFinish = {},
                    onOpenMedical = { medicalOpened = true },
                )
            }
        }
        composeRule.onNodeWithText("10:00").assertIsDisplayed()
        composeRule.onNodeWithText("67% · 5h left").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Pause"))
        composeRule.onNodeWithText("Pause").assertIsEnabled()
        composeRule.onNodeWithText("Finish").assertIsEnabled()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("48h catch-up"))
        composeRule.onNodeWithText("48h catch-up").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("No results"))
        composeRule.onNodeWithText("No results").performClick()
        assertTrue(medicalOpened)
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Pause margin (24h)"))
        composeRule.onNodeWithText("Pause margin (24h)").assertIsDisplayed()
    }

    @Test
    fun `tracker screen shows paused controls and confirms finish`() {
        var finished = false
        composeRule.setContent {
            PreciousMobileTheme {
                TrackerScreen(
                    state = TrackerUiState(
                        connectionState = WatchConnectionState.Connected("w1", "Pixel Watch"),
                        hasSnapshot = true,
                        status = SnapshotWearStatus.PAUSED,
                        wornMillis = 5L * 3_600_000L,
                        goalHours = 15,
                        progress = 0.33f,
                        remainingPauseMillis = 7L * 3_600_000L,
                    ),
                    onRefresh = {},
                    onStart = {},
                    onPause = {},
                    onResume = {},
                    onFinish = { finished = true },
                )
            }
        }
        composeRule.onNodeWithText("Paused").assertIsDisplayed()
        composeRule.onNodeWithText("Resume").assertIsEnabled()
        composeRule.onNodeWithText("Finish").assertIsEnabled().performClick()
        assertEquals(false, finished)
        composeRule.onNodeWithText("Finish day?").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm").performClick()
        assertTrue(finished)
    }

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
        composeRule.onNodeWithText("Success rate").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Best day").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("All-time total").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Monthly evolution"))
        composeRule.onNodeWithText("Monthly evolution").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Wear profile"))
        composeRule.onNodeWithText("Wear profile").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Add session").assertIsDisplayed().performClick()
        assertTrue(added)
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
    fun `medical screen shows who badge and complete note`() {
        composeRule.setContent {
            PreciousMobileTheme {
                MedicalScreen(
                    state = MedicalUiState(
                        tests = persistentListOf(
                            SpermTestItem(
                                SnapshotSpermTest(1L, 1_766_220_000_000L, 0.4, 15, 3, "Lab follow-up note"),
                                SnapshotConcentrationLevel.CONTRACEPTIVE,
                                SpermTestCompliance(1L, 90, 82, 74, 90, 15L * 3_600_000L),
                            ),
                        ),
                        daysUntilNextTest = 30L,
                        phase = ContraceptionPhase.CONFIRMED,
                        isConnected = true,
                    ),
                    onAddSpermTest = {},
                    onDeleteTest = {},
                    onSetOverride = {},
                )
            }
        }
        composeRule.onNodeWithText("Confirmed (2/2 <1 M/mL)").assertIsDisplayed()
        composeRule.onNodeWithText("New test").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Prior 90d: 90% · 15h/d (82/90 d)"))
        composeRule.onNodeWithText("Prior 90d: 90% · 15h/d (82/90 d)").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Lab follow-up note"))
        composeRule.onNodeWithText("Lab follow-up note").assertIsDisplayed()
    }

    @Test
    fun `medical screen empty state shows cta without fab`() {
        var added = false
        composeRule.setContent {
            PreciousMobileTheme {
                MedicalScreen(
                    state = MedicalUiState(
                        tests = persistentListOf(),
                        daysUntilNextTest = null,
                        phase = ContraceptionPhase.INITIATION,
                        isConnected = true,
                    ),
                    onAddSpermTest = { added = true },
                    onDeleteTest = {},
                    onSetOverride = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("Set checkup date").assertIsDisplayed()
        composeRule.onNodeWithText("New test").assertDoesNotExist()
        composeRule.onNodeWithText("Add result").performScrollTo().performClick()
        assertTrue(added)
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
                            day.atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toInstant(),
                            day.atTime(10, 0).atZone(java.time.ZoneId.systemDefault()).toInstant(),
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
                    onRemoveSave = { startMs, endMs, _ ->
                        removedStart = startMs
                        removedEnd = endMs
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
    }

    @Test
    fun `add sperm test screen accepts multi-line note and submits`() {
        var savedNote = ""
        composeRule.setContent {
            PreciousMobileTheme {
                AddSpermTestScreen(
                    isEnabled = true,
                    onBack = {},
                    onSave = { _, _, _, _, note -> savedNote = note },
                )
            }
        }
        composeRule.onNodeWithText("Concentration (M/mL)").performScrollTo().performTextInput("0.5")
        composeRule.onNodeWithText("Notes (optional, max 1000)").performScrollTo().performTextInput("Detailed observation")
        composeRule.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals("Detailed observation", savedNote)
    }

    @Test
    fun `settings offline enables export warning while disabling import and clear`() {
        var exported = false
        composeRule.setContent {
            PreciousMobileTheme {
                SettingsScreen(
                    state = SettingsUiState(
                        settings = SnapshotSettings(goalHours = 15),
                        hasSnapshot = true,
                        connectionState = WatchConnectionState.Disconnected,
                    ),
                    onUpdateSettings = {},
                    onExportConfirmed = { exported = true },
                    onImportClick = {},
                    onClearConfirmed = {},
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Reminders"))
        composeRule.onNodeWithText("Reminders").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Import JSON"))
        composeRule.onNodeWithText("Import JSON").assertIsNotEnabled()
        composeRule.onNodeWithText("Export JSON").assertIsEnabled().performClick()
        composeRule.onNodeWithText("Unencrypted export").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm").performClick()
        assertTrue(exported)

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Clear all data"))
        composeRule.onNodeWithText("Clear all data").assertIsNotEnabled()
    }

    @Test
    fun `settings import asks confirmation before launching picker`() {
        var importLaunched = false
        composeRule.setContent {
            PreciousMobileTheme {
                SettingsScreen(
                    state = SettingsUiState(
                        settings = SnapshotSettings(goalHours = 15),
                        hasSnapshot = true,
                        connectionState = WatchConnectionState.Connected("w1", "Pixel Watch"),
                    ),
                    onUpdateSettings = {},
                    onExportConfirmed = {},
                    onImportClick = { importLaunched = true },
                    onClearConfirmed = {},
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Reminders"))
        composeRule.onNodeWithText("Reminders").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Import JSON"))
        composeRule.onNodeWithText("Import JSON").assertIsEnabled().performClick()
        assertEquals(false, importLaunched)
        composeRule.onNodeWithText("Import JSON backup").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm").performClick()
        assertTrue(importLaunched)
    }

    @Test
    fun `duration format respects 12h and 24h settings`() {
        assertEquals("21:05", DurationFormat.formatLocalTime(21, 5, is24Hour = true, locale = Locale.US))
        assertEquals("9:05 PM", DurationFormat.formatLocalTime(21, 5, is24Hour = false, locale = Locale.US))
    }

    @Test
    fun `autonomous tracker displays phone-only empty copy`() {
        composeRule.setContent {
            PreciousMobileTheme {
                TrackerScreen(
                    state = TrackerUiState(
                        connectionState = WatchConnectionState.AutonomousLocal,
                        hasSnapshot = false,
                    ),
                    onRefresh = {},
                    onStart = {},
                    onPause = {},
                    onResume = {},
                    onFinish = {},
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Start a session or import a JSON backup to begin"))
        composeRule.onNodeWithText("Start a session or import a JSON backup to begin").assertIsDisplayed()
    }

    @Test
    fun `autonomous settings clear dialog displays phone-only copy`() {
        composeRule.setContent {
            PreciousMobileTheme {
                SettingsScreen(
                    state = SettingsUiState(
                        settings = SnapshotSettings(goalHours = 15),
                        hasSnapshot = true,
                        connectionState = WatchConnectionState.AutonomousLocal,
                    ),
                    onUpdateSettings = {},
                    onExportConfirmed = {},
                    onImportClick = {},
                    onClearConfirmed = {},
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Clear all data"))
        composeRule.onNodeWithText("Clear all data").performClick()
        composeRule.onNodeWithText("All sessions and spermograms will be erased from this phone.").assertIsDisplayed()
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
    fun `medical chart exposes accessibility description and localized abstinence`() {
        composeRule.setContent {
            PreciousMobileTheme {
                MedicalScreen(
                    state = MedicalUiState(
                        tests = persistentListOf(
                            SpermTestItem(
                                SnapshotSpermTest(1L, 1_766_220_000_000L, 0.4, 15, 3, ""),
                                SnapshotConcentrationLevel.CONTRACEPTIVE,
                            ),
                        ),
                        isConnected = true,
                    ),
                    onAddSpermTest = {},
                    onDeleteTest = {},
                    onSetOverride = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("Concentration trend: 1 result, latest 0.4 M/mL").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("3d", substring = true))
        composeRule.onNodeWithText("3d", substring = true).assertIsDisplayed()
    }

    @Test
    fun `add sperm test screen disables save on empty or invalid fields and shows inline errors`() {
        composeRule.setContent {
            PreciousMobileTheme {
                AddSpermTestScreen(
                    isEnabled = true,
                    onBack = {},
                    onSave = { _, _, _, _, _ -> },
                )
            }
        }
        composeRule.onNodeWithText("Enter at least concentration or mobility to save.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithText("Mobility (%)").performScrollTo().performTextInput("150")
        composeRule.onNodeWithText("Enter a whole number between 0 and 100").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithText("Mobility (%)").performScrollTo().performTextReplacement("40")
        composeRule.onNodeWithText("Enter a whole number between 0 and 100").assertDoesNotExist()
        composeRule.onNodeWithText("Save").performScrollTo().assertIsEnabled()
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

        composeRule.onNode(hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasContentDescription(goalDayDescription))
        composeRule.onNodeWithContentDescription(goalDayDescription).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(todayDescription).assertIsDisplayed()
    }

    @Test
    fun `settings companion mode renders offline watch update card and confirmation dialog`() {
        var confirmed = false
        val watchInfo = com.diabb.precioustracker.shared.protocol.WatchAppInfo(
            packageName = "com.diabb.precioustracker.debug",
            versionName = "2.5.0",
            versionCode = 250L,
            signingCertSha256 = "abc123",
            canRequestPackageInstalls = true,
        )
        composeRule.setContent {
            PreciousMobileTheme {
                SettingsScreen(
                    state = SettingsUiState(
                        isCompanionMode = true,
                        nearbyWatchConnected = true,
                        connectionState = WatchConnectionState.Connected("w1", "Pixel Watch"),
                        watchUpdate = com.diabb.precioustracker.mobile.feature.settings.WatchUpdateUiState(
                            watchInfo = watchInfo,
                        ),
                    ),
                    onUpdateSettings = {},
                    onExportConfirmed = {},
                    onImportClick = {},
                    onClearConfirmed = {},
                    onConfirmSendWatchApk = { confirmed = true },
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Watch update (offline)"))
        composeRule.onNodeWithText("Installed on watch: v2.5.0 (250)").assertIsDisplayed()
        assertEquals(false, confirmed)
    }

    @Test
    fun `settings watch update confirmation dialog sends apk`() {
        var confirmed = false
        val watchInfo = com.diabb.precioustracker.shared.protocol.WatchAppInfo(
            packageName = "com.diabb.precioustracker.debug",
            versionName = "2.5.0",
            versionCode = 250L,
            signingCertSha256 = "abc123",
            canRequestPackageInstalls = true,
        )
        val pendingApk = com.diabb.precioustracker.shared.domain.StagedApkInfo(
            packageName = watchInfo.packageName,
            versionName = "2.6.0",
            versionCode = 260L,
            signingCertSha256 = "abc123",
            sizeBytes = 10_000_000L,
        )
        composeRule.setContent {
            PreciousMobileTheme {
                SettingsScreen(
                    state = SettingsUiState(
                        isCompanionMode = true,
                        nearbyWatchConnected = true,
                        connectionState = WatchConnectionState.Connected("w1", "Pixel Watch"),
                        watchUpdate = com.diabb.precioustracker.mobile.feature.settings.WatchUpdateUiState(
                            watchInfo = watchInfo,
                            pendingApk = pendingApk,
                        ),
                    ),
                    onUpdateSettings = {},
                    onExportConfirmed = {},
                    onImportClick = {},
                    onClearConfirmed = {},
                    onConfirmSendWatchApk = { confirmed = true },
                )
            }
        }
        composeRule.onNodeWithText("Send watch update?").assertIsDisplayed()
        composeRule.onNodeWithText("Send").performClick()
        assertTrue(confirmed)
    }
}
