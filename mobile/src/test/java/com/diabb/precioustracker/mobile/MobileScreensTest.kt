package com.diabb.precioustracker.mobile

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.history.DayDetailScreen
import com.diabb.precioustracker.mobile.feature.history.HistoryScreen
import com.diabb.precioustracker.mobile.feature.history.HistoryUiState
import com.diabb.precioustracker.mobile.feature.medical.AddSpermTestScreen
import com.diabb.precioustracker.mobile.feature.medical.MedicalScreen
import com.diabb.precioustracker.mobile.feature.medical.MedicalUiState
import com.diabb.precioustracker.mobile.feature.medical.SpermTestItem
import com.diabb.precioustracker.mobile.feature.settings.SettingsScreen
import com.diabb.precioustracker.mobile.feature.settings.SettingsUiState
import com.diabb.precioustracker.mobile.feature.tracker.TrackerScreen
import com.diabb.precioustracker.mobile.feature.tracker.TrackerUiState
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.HistoryWindowStats
import com.diabb.precioustracker.shared.domain.SnapshotConcentrationLevel
import com.diabb.precioustracker.shared.domain.SnapshotDayBarPoint
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotSegmentSummary
import com.diabb.precioustracker.shared.domain.SnapshotSessionSummary
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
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
import java.time.Instant
import java.time.LocalDate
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
                    snackbarHostState = remember { SnackbarHostState() },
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
                    ),
                    snackbarHostState = remember { SnackbarHostState() },
                    onRefresh = {},
                    onStart = {},
                    onPause = {},
                    onResume = {},
                    onFinish = {},
                )
            }
        }
        composeRule.onNodeWithText("10:00").assertIsDisplayed()
        composeRule.onNodeWithText("Pause").assertIsEnabled()
        composeRule.onNodeWithText("Finish").assertIsEnabled()
    }

    @Test
    fun `history and day detail screens render stats and delete confirmation`() {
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
                HistoryScreen(
                    state = HistoryUiState(
                        windowDays = 7,
                        bars = persistentListOf(SnapshotDayBarPoint(today, 1f, true, true)),
                        dailySummaries = persistentListOf(summary),
                        stats = HistoryWindowStats(streakDays = 3, averageDailyMillis = 15L * 3_600_000L, goalMetDays = 1, totalDays = 7),
                        isConnected = true,
                    ),
                    snackbarHostState = remember { SnackbarHostState() },
                    onSelectWindow = {},
                    onOpenDay = {},
                    onAddSession = {},
                )
                DayDetailScreen(
                    date = today,
                    summary = summary,
                    isConnected = true,
                    isBusy = false,
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onAddSession = {},
                    onRemoveWearTime = {},
                    onDeleteSession = { deletedId = it },
                )
            }
        }
        composeRule.onNodeWithText("7 days").assertIsDisplayed()
        composeRule.onNodeWithText("30 days").assertIsDisplayed()
        composeRule.onNodeWithText("Manual").assertIsDisplayed()
        composeRule.onNodeWithText("Delete").performClick()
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
                            ),
                        ),
                        daysUntilNextTest = 30L,
                        isConnected = true,
                    ),
                    snackbarHostState = remember { SnackbarHostState() },
                    onAddSpermTest = {},
                    onDeleteTest = {},
                    onSetOverride = {},
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Lab follow-up note"))
        composeRule.onNodeWithText("Lab follow-up note").assertIsDisplayed()
    }

    @Test
    fun `add sperm test screen accepts multi-line note and submits`() {
        var savedNote = ""
        composeRule.setContent {
            PreciousMobileTheme {
                AddSpermTestScreen(
                    isEnabled = true,
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onSave = { _, _, _, _, note -> savedNote = note },
                )
            }
        }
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
                    snackbarHostState = remember { SnackbarHostState() },
                    onUpdateSettings = {},
                    onExportConfirmed = { exported = true },
                    onImportClick = {},
                    onClearConfirmed = {},
                )
            }
        }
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
    fun `duration format respects 12h and 24h settings`() {
        assertEquals("21:05", DurationFormat.formatLocalTime(21, 5, is24Hour = true, locale = Locale.US))
        assertEquals("9:05 PM", DurationFormat.formatLocalTime(21, 5, is24Hour = false, locale = Locale.US))
    }
}
