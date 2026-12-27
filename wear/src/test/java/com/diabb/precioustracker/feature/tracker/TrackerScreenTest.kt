package com.diabb.precioustracker.feature.tracker

import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.diabb.precioustracker.core.designsystem.GoalForgedEffectOverlay
import com.diabb.precioustracker.core.designsystem.PreciousMotion
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.WearStatus
import com.diabb.precioustracker.feature.TrackerTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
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

    @Test
    fun trackerScreen_initialGoalReachedDoesNotMountForgedOverlay() {
        composeRule.setContent {
            PreciousTheme {
                TrackerScreen(
                    uiState = TrackerUiState(
                        progress = ActiveWearProgress(
                            status = WearStatus.WEARING,
                            wornMillis = 15 * 60 * 60_000L,
                            goalHours = 15,
                            progress = 1f,
                            isGoalReached = true,
                        ),
                        now = Instant.parse("2026-11-28T23:00:00Z"),
                        zoneId = ZoneId.of("UTC"),
                    ),
                    isAmbient = false,
                    onAction = {},
                )
            }
        }

        composeRule.onNodeWithTag(TrackerTestTags.GOAL_FORGED_OVERLAY).assertDoesNotExist()
    }

    @Test
    fun trackerScreen_goalTransitionMountsOverlayThenUnmountsAfterCompletion() {
        var reached by mutableStateOf(false)
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            PreciousTheme {
                TrackerScreen(
                    uiState = TrackerUiState(
                        progress = ActiveWearProgress(
                            status = WearStatus.WEARING,
                            wornMillis = if (reached) 15 * 60 * 60_000L else (14 * 60 + 59) * 60_000L,
                            goalHours = 15,
                            progress = if (reached) 1f else 0.99f,
                            isGoalReached = reached,
                        ),
                        now = Instant.parse("2026-11-28T23:00:00Z"),
                        zoneId = ZoneId.of("UTC"),
                    ),
                    isAmbient = false,
                    onAction = {},
                )
            }
        }

        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TrackerTestTags.CLOCK_TEXT).assertTextEquals("14:59")
        composeRule.onNodeWithTag(TrackerTestTags.GOAL_FORGED_OVERLAY).assertDoesNotExist()

        composeRule.runOnIdle { reached = true }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TrackerTestTags.CLOCK_TEXT).assertTextEquals("15:00")
        composeRule.onNodeWithTag(TrackerTestTags.GOAL_FORGED_OVERLAY).assertExists()

        composeRule.mainClock.advanceTimeBy(1_750L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TrackerTestTags.GOAL_FORGED_OVERLAY).assertDoesNotExist()
    }

    @Test
    fun trackerScreen_goalTransitionInAmbientDefersOverlayUntilWake() {
        var reached by mutableStateOf(false)
        var ambient by mutableStateOf(true)
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            PreciousTheme {
                TrackerScreen(
                    uiState = TrackerUiState(
                        progress = ActiveWearProgress(
                            status = WearStatus.WEARING,
                            wornMillis = if (reached) 15 * 60 * 60_000L else (14 * 60 + 59) * 60_000L,
                            goalHours = 15,
                            progress = if (reached) 1f else 0.99f,
                            isGoalReached = reached,
                        ),
                        now = Instant.parse("2026-11-28T23:00:00Z"),
                        zoneId = ZoneId.of("UTC"),
                    ),
                    isAmbient = ambient,
                    onAction = {},
                )
            }
        }

        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TrackerTestTags.CLOCK_TEXT).assertTextEquals("14:59")
        composeRule.runOnIdle { reached = true }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TrackerTestTags.CLOCK_TEXT).assertTextEquals("15:00")
        composeRule.onNodeWithTag(TrackerTestTags.GOAL_FORGED_OVERLAY).assertDoesNotExist()

        composeRule.runOnIdle { ambient = false }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TrackerTestTags.GOAL_FORGED_OVERLAY).assertExists()

        composeRule.mainClock.advanceTimeBy(1_750L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TrackerTestTags.GOAL_FORGED_OVERLAY).assertDoesNotExist()
    }

    @Test
    fun goalForgedEffectOverlay_respectsReducedMotion() {
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            PreciousTheme {
                GoalForgedEffectOverlay(
                    triggerKey = 1,
                    reducedMotion = true,
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TrackerTestTags.GOAL_FORGED_OVERLAY).assertDoesNotExist()
    }

    @Test
    fun goalForgedEffectOverlay_mountsDuringAnimationAndUnmountsWhenDone() {
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            PreciousTheme {
                GoalForgedEffectOverlay(
                    triggerKey = 1,
                    reducedMotion = false,
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TrackerTestTags.GOAL_FORGED_OVERLAY).assertExists()

        composeRule.mainClock.advanceTimeBy(1_750L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TrackerTestTags.GOAL_FORGED_OVERLAY).assertDoesNotExist()
    }

    @Test
    fun trackerScreen_pausedBreathingRendersInActiveAndAmbientModes() {
        var ambient by mutableStateOf(false)
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            PreciousTheme {
                TrackerScreen(
                    uiState = TrackerUiState(
                        progress = ActiveWearProgress(
                            status = WearStatus.PAUSED,
                            wornMillis = 4 * 60 * 60_000L,
                            goalHours = 15,
                            progress = 0.27f,
                        ),
                        now = Instant.parse("2026-11-28T14:00:00Z"),
                        zoneId = ZoneId.of("UTC"),
                    ),
                    isAmbient = ambient,
                    onAction = {},
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(900L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TrackerTestTags.CLOCK_TEXT)
            .assertIsDisplayed()
            .assertTextEquals("04:00")
        composeRule.onNodeWithTag(TrackerTestTags.PRIMARY_BUTTON).assertIsDisplayed()

        composeRule.runOnIdle { ambient = true }
        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TrackerTestTags.CLOCK_TEXT).assertIsDisplayed()
        composeRule.onNodeWithTag(TrackerTestTags.PRIMARY_BUTTON).assertDoesNotExist()
    }

    @Test
    fun performGoalReachedHaptic_handlesAmplitudeBasicAndMissingVibrators() {
        val amplitudeVibrator = mockk<Vibrator>(relaxed = true)
        every { amplitudeVibrator.hasVibrator() } returns true
        every { amplitudeVibrator.hasAmplitudeControl() } returns true

        PreciousMotion.performGoalReachedHaptic(amplitudeVibrator)
        verify(exactly = 1) { amplitudeVibrator.vibrate(any<VibrationEffect>()) }

        val basicVibrator = mockk<Vibrator>(relaxed = true)
        every { basicVibrator.hasVibrator() } returns true
        every { basicVibrator.hasAmplitudeControl() } returns false

        PreciousMotion.performGoalReachedHaptic(basicVibrator)
        verify(exactly = 1) { basicVibrator.vibrate(any<VibrationEffect>()) }

        val absentVibrator = mockk<Vibrator>(relaxed = true)
        every { absentVibrator.hasVibrator() } returns false

        PreciousMotion.performGoalReachedHaptic(absentVibrator)
        verify(exactly = 0) { absentVibrator.vibrate(any<VibrationEffect>()) }

        PreciousMotion.performGoalReachedHaptic(null as Vibrator?)
    }
}
