package com.diabb.precioustracker.mobile

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.history.SessionRangeEditorScreen
import com.diabb.precioustracker.mobile.feature.tracker.TrackerScreen
import com.diabb.precioustracker.mobile.feature.tracker.TrackerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MobileReviewRegressionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `tracker screen does not trigger goal forged haptic on cold start when snapshot loads already reached`() {
        val haptics = mutableListOf<HapticFeedbackType>()
        val recordingHaptic = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                haptics.add(hapticFeedbackType)
            }
        }
        var state by mutableStateOf(TrackerUiState(hasSnapshot = false, isGoalReached = false))

        composeRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides recordingHaptic) {
                PreciousMobileTheme {
                    TrackerScreen(
                        state = state,
                        onRefresh = {},
                        onStart = {},
                        onPause = {},
                        onResume = {},
                        onFinish = {},
                    )
                }
            }
        }

        state = TrackerUiState(hasSnapshot = true, isGoalReached = true)
        composeRule.waitForIdle()
        assertTrue("Cold start with reached goal must not trigger haptic", haptics.isEmpty())

        state = TrackerUiState(hasSnapshot = true, isGoalReached = false)
        composeRule.waitForIdle()
        state = TrackerUiState(hasSnapshot = true, isGoalReached = true)
        composeRule.waitForIdle()
        assertEquals(listOf(HapticFeedbackType.Confirm), haptics)
    }

    @Test
    fun `session range editor refreshes clock on range edit and accepts end time once clock advances`() {
        val today = LocalDate.of(2026, 12, 20)
        var nowEpochMs by mutableLongStateOf(Instant.parse("2026-12-20T14:00:50Z").toEpochMilli())
        var clockMs = nowEpochMs

        composeRule.setContent {
            PreciousMobileTheme {
                SessionRangeEditorScreen(
                    title = "Edit wear time",
                    initialDate = today,
                    isEnabled = true,
                    onBack = {},
                    onSave = { _, _ -> },
                    today = today,
                    nowEpochMs = nowEpochMs,
                    zoneId = ZoneOffset.UTC,
                    onRefreshClock = { nowEpochMs = clockMs },
                )
            }
        }

        composeRule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
        composeRule.onNodeWithText("4h").performClick()
        composeRule.onNodeWithText("End time cannot be in the future").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()

        clockMs = Instant.parse("2026-12-20T16:05:00Z").toEpochMilli()
        composeRule.onNodeWithText("2h").performClick()
        composeRule.onNodeWithText("4h").performClick()
        composeRule.onNodeWithText("End time cannot be in the future").assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertIsEnabled()
    }
}
