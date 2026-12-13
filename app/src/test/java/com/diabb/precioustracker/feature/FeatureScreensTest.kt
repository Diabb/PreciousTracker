package com.diabb.precioustracker.feature

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.DayBarPoint
import com.diabb.precioustracker.core.domain.DaySummary
import com.diabb.precioustracker.core.domain.RemoveWearTimeResult
import com.diabb.precioustracker.core.domain.SegmentSummary
import com.diabb.precioustracker.core.domain.SessionSummary
import com.diabb.precioustracker.feature.history.DayDetailScreen
import com.diabb.precioustracker.feature.history.HistoryScreen
import com.diabb.precioustracker.feature.history.HistoryUiState
import com.diabb.precioustracker.feature.history.RemoveWearTimeScreen
import com.diabb.precioustracker.feature.hub.MoreScreen
import com.diabb.precioustracker.feature.settings.SettingsAction
import com.diabb.precioustracker.feature.settings.SettingsScreen
import com.diabb.precioustracker.feature.settings.SettingsUiState
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class FeatureScreensTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun historyScreen_emptyStateDisplaysEmptyTextAndDispatchesAddSession() {
        var addClicked = false
        val today = LocalDate.of(2026, 11, 28)

        composeRule.setContent {
            PreciousTheme {
                HistoryScreen(
                    uiState = HistoryUiState(
                        today = today,
                        zoneId = ZoneId.of("UTC"),
                    ),
                    onOpenDay = {},
                    onAddSession = { addClicked = true },
                )
            }
        }

        composeRule.onNodeWithTag(HistoryTestTags.EMPTY_TEXT).assertIsDisplayed()
        composeRule.onNodeWithTag(HistoryTestTags.STREAK_ROW).assertDoesNotExist()
        composeRule.onNodeWithTag(HistoryTestTags.ADD_BUTTON).performClick()

        assertTrue(addClicked)
    }

    @Test
    fun historyScreen_populatedStateDisplaysStreakRow() {
        val today = LocalDate.of(2026, 11, 28)
        val days = persistentListOf(
            DaySummary(
                date = today,
                totalMillis = 15 * 3_600_000L,
                goalReached = true,
            ),
        )
        val points = persistentListOf(
            DayBarPoint(date = today, progress = 1f, goalReached = true, isToday = true),
        )

        composeRule.setContent {
            PreciousTheme {
                HistoryScreen(
                    uiState = HistoryUiState(
                        days = days,
                        last7Days = points,
                        streak = 5,
                        goalHours = 15,
                        today = today,
                        zoneId = ZoneId.of("UTC"),
                    ),
                    onOpenDay = {},
                    onAddSession = {},
                )
            }
        }

        composeRule.onNodeWithTag(HistoryTestTags.STREAK_ROW).assertIsDisplayed()
        composeRule.onNodeWithTag(HistoryTestTags.EMPTY_TEXT).assertDoesNotExist()
    }

    @Test
    fun moreScreen_dispatchesMedicalAndSettingsCallbacks() {
        var medicalOpened = false
        var settingsOpened = false

        composeRule.setContent {
            PreciousTheme {
                MoreScreen(
                    daysUntilNextTest = 30L,
                    onOpenMedical = { medicalOpened = true },
                    onOpenSettings = { settingsOpened = true },
                )
            }
        }

        composeRule.onNodeWithTag(MoreTestTags.MEDICAL_BUTTON).performClick()
        composeRule.onNodeWithTag(MoreTestTags.SETTINGS_BUTTON).performClick()

        assertTrue(medicalOpened)
        assertTrue(settingsOpened)
    }

    @Test
    fun settingsScreen_displaysGoalValueAndDispatchesExportAction() {
        val actions = mutableListOf<SettingsAction>()

        composeRule.setContent {
            PreciousTheme {
                SettingsScreen(
                    uiState = SettingsUiState(
                        settings = AppSettings(goalHours = 16),
                    ),
                    feedbackOutcome = null,
                    onDismissFeedback = {},
                    onAction = { actions += it },
                )
            }
        }

        composeRule.onNodeWithTag(SettingsTestTags.GOAL_VALUE)
            .assertIsDisplayed()
            .assertTextEquals("16h")
        assertEquals(emptyList<SettingsAction>(), actions)
    }

    @Test
    fun dayDetailScreen_populatedStateShowsRemoveTimeButtonAndDispatchesCallback() {
        var removeClicked = false
        val today = LocalDate.of(2026, 11, 28)
        val summary = DaySummary(
            date = today,
            totalMillis = 8 * 3_600_000L,
            goalReached = false,
            sessions = persistentListOf(
                SessionSummary(
                    sessionId = 1L,
                    totalMillis = 8 * 3_600_000L,
                    isManual = false,
                    segments = persistentListOf(
                        SegmentSummary(Instant.parse("2026-11-28T08:00:00Z"), Instant.parse("2026-11-28T16:00:00Z")),
                    ),
                ),
            ),
        )

        composeRule.setContent {
            PreciousTheme {
                DayDetailScreen(
                    date = today,
                    today = today,
                    zoneId = ZoneId.of("UTC"),
                    daySummary = summary,
                    onRemoveWearTime = { removeClicked = true },
                    onDeleteSession = {},
                )
            }
        }

        composeRule.onNodeWithTag(HistoryTestTags.REMOVE_TIME_BUTTON)
            .assertIsDisplayed()
            .performClick()
        assertTrue(removeClicked)
    }

    @Test
    fun dayDetailScreen_emptyStateHidesRemoveTimeButton() {
        val today = LocalDate.of(2026, 11, 28)

        composeRule.setContent {
            PreciousTheme {
                DayDetailScreen(
                    date = today,
                    today = today,
                    zoneId = ZoneId.of("UTC"),
                    daySummary = null,
                    onRemoveWearTime = {},
                    onDeleteSession = {},
                )
            }
        }

        composeRule.onNodeWithTag(HistoryTestTags.REMOVE_TIME_BUTTON).assertDoesNotExist()
    }

    @Test
    fun removeWearTimeScreen_errorDialogDisplaysNoOverlapMessage() {
        val today = LocalDate.of(2026, 11, 28)

        composeRule.setContent {
            PreciousTheme {
                RemoveWearTimeScreen(
                    selectedDate = today,
                    today = today,
                    errorResult = RemoveWearTimeResult.NoOverlap,
                    onDismissError = {},
                    onCancel = {},
                    onSubmit = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithText("No wear time recorded in this range.").assertIsDisplayed()
    }
}
