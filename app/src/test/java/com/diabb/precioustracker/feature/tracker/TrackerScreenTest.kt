package com.diabb.precioustracker.feature.tracker

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.WearStatus
import com.diabb.precioustracker.feature.TrackerTestTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class TrackerScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun trackerScreen_displaysClockAndDispatchesPrimaryToggle() {
        var lastAction: TrackerAction? = null
        val now = Instant.parse("2026-11-28T14:00:00Z")

        composeRule.setContent {
            PreciousTheme {
                TrackerScreen(
                    uiState = TrackerUiState(
                        progress = ActiveWearProgress(
                            status = WearStatus.WEARING,
                            wornMillis = (8 * 60 + 42) * 60_000L,
                            goalHours = 15,
                            progress = 0.58f,
                        ),
                        now = now,
                        zoneId = ZoneId.of("UTC"),
                    ),
                    isAmbient = false,
                    onAction = { lastAction = it },
                )
            }
        }

        composeRule.onNodeWithTag(TrackerTestTags.CLOCK_TEXT)
            .assertIsDisplayed()
            .assertTextEquals("08:42")
        composeRule.onNodeWithTag(TrackerTestTags.FINISH_BUTTON).assertIsDisplayed()
        composeRule.onNodeWithTag(TrackerTestTags.PRIMARY_BUTTON).performClick()

        assertEquals(TrackerAction.TogglePrimary, lastAction)
    }

    @Test
    fun trackerScreen_ambientModeHidesInteractiveControls() {
        composeRule.setContent {
            PreciousTheme {
                TrackerScreen(
                    uiState = TrackerUiState(
                        progress = ActiveWearProgress(
                            status = WearStatus.WEARING,
                            wornMillis = (5 * 60 + 15) * 60_000L,
                            goalHours = 15,
                            progress = 0.35f,
                        ),
                        now = Instant.parse("2026-11-28T14:00:00Z"),
                        zoneId = ZoneId.of("UTC"),
                    ),
                    isAmbient = true,
                    onAction = {},
                )
            }
        }

        composeRule.onNodeWithTag(TrackerTestTags.CLOCK_TEXT).assertIsDisplayed()
        composeRule.onNodeWithTag(TrackerTestTags.PRIMARY_BUTTON).assertDoesNotExist()
        composeRule.onNodeWithTag(TrackerTestTags.FINISH_BUTTON).assertDoesNotExist()
    }
}
