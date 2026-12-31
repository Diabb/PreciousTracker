package com.diabb.precioustracker.mobile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.diabb.precioustracker.mobile.core.data.MobileThemeMode
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.tracker.TrackerScreen
import com.diabb.precioustracker.mobile.feature.tracker.TrackerUiState
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrackerScreenTest {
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
        composeRule.onNodeWithText("Start").assertIsDisplayed().assertIsNotEnabled()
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
        composeRule.onNodeWithText("Pause").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("Finish").assertIsDisplayed().assertIsEnabled()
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
    fun `tracker screen renders in alabaster light theme with paused controls`() {
        composeRule.setContent {
            PreciousMobileTheme(themeMode = MobileThemeMode.ALABASTER) {
                TrackerScreen(
                    state = TrackerUiState(
                        connectionState = WatchConnectionState.AutonomousLocal,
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
                    onFinish = {},
                )
            }
        }
        composeRule.onNodeWithText("Paused").assertIsDisplayed()
        composeRule.onNodeWithText("Resume").assertIsEnabled()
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
    fun `offline tracker shortcut opens explanation dialog with open-session warning`() {
        var switched = false
        composeRule.setContent {
            PreciousMobileTheme {
                TrackerScreen(
                    state = TrackerUiState(
                        connectionState = WatchConnectionState.Disconnected,
                        hasSnapshot = true,
                        status = SnapshotWearStatus.WEARING,
                        wornMillis = 2L * 3_600_000L,
                        goalHours = 15,
                    ),
                    onRefresh = {},
                    onStart = {},
                    onPause = {},
                    onResume = {},
                    onFinish = {},
                    onSwitchToLocal = { switched = true },
                )
            }
        }
        composeRule.onNodeWithText("Use phone").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Continue on this phone").assertIsDisplayed()
        composeRule.onNodeWithText("Open session detected on watch").assertIsDisplayed()
        composeRule.onNodeWithText("Switch to phone").performClick()
        assertEquals(true, switched)
    }

    @Test
    fun `autonomous tracker shows return banner when watch is nearby and confirms transfer`() {
        var migrated = false
        composeRule.setContent {
            PreciousMobileTheme {
                TrackerScreen(
                    state = TrackerUiState(
                        connectionState = WatchConnectionState.AutonomousLocal,
                        nearbyWatchConnected = true,
                        hasSnapshot = true,
                        status = SnapshotWearStatus.IDLE,
                    ),
                    onRefresh = {},
                    onStart = {},
                    onPause = {},
                    onResume = {},
                    onFinish = {},
                    onMigrateToWatch = { migrated = true },
                )
            }
        }
        composeRule.onNodeWithText("Transfer").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Transfer data to watch").assertIsDisplayed()
        composeRule.onNodeWithText("Transfer to watch").assertIsEnabled().performClick()
        assertEquals(true, migrated)
    }

    @Test
    fun `return banner disables transfer confirmation when local session is open`() {
        composeRule.setContent {
            PreciousMobileTheme {
                TrackerScreen(
                    state = TrackerUiState(
                        connectionState = WatchConnectionState.AutonomousLocal,
                        nearbyWatchConnected = true,
                        hasSnapshot = true,
                        status = SnapshotWearStatus.WEARING,
                    ),
                    onRefresh = {},
                    onStart = {},
                    onPause = {},
                    onResume = {},
                    onFinish = {},
                )
            }
        }
        composeRule.onNodeWithText("Transfer").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Finish the active session before transferring").assertIsDisplayed()
        composeRule.onNodeWithText("Transfer to watch").assertIsNotEnabled()
    }

    @Test
    fun `duration format respects 12h and 24h settings`() {
        assertEquals("21:05", DurationFormat.formatLocalTime(21, 5, is24Hour = true, locale = Locale.US))
        assertEquals("9:05 PM", DurationFormat.formatLocalTime(21, 5, is24Hour = false, locale = Locale.US))
    }
}
