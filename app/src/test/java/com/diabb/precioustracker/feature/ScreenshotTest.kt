package com.diabb.precioustracker.feature

import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.WearStatus
import com.diabb.precioustracker.feature.history.HistoryScreen
import com.diabb.precioustracker.feature.history.HistoryUiState
import com.diabb.precioustracker.feature.hub.MoreScreen
import com.diabb.precioustracker.feature.settings.SettingsScreen
import com.diabb.precioustracker.feature.settings.SettingsUiState
import com.diabb.precioustracker.feature.tracker.TrackerScreen
import com.diabb.precioustracker.feature.tracker.TrackerUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun saveScreenshot(name: String) {
        val image = composeRule.onRoot().captureToImage()
        val dir = File("build/reports/screenshots")
        dir.mkdirs()
        val file = File(dir, "$name.png")
        file.outputStream().use { out ->
            val bitmap = image.asAndroidBitmap()
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    @Test
    fun capture_tracker_wearing() {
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
                        now = Instant.parse("2026-11-28T14:00:00Z"),
                        zoneId = ZoneId.of("UTC"),
                    ),
                    isAmbient = false,
                    onAction = {},
                )
            }
        }
        composeRule.onNodeWithTag(TrackerTestTags.CLOCK_TEXT).assertExists()
        saveScreenshot("tracker_wearing")
    }

    @Test
    fun capture_tracker_idle() {
        composeRule.setContent {
            PreciousTheme {
                TrackerScreen(
                    uiState = TrackerUiState(
                        progress = ActiveWearProgress(status = WearStatus.IDLE),
                        now = Instant.parse("2026-11-28T09:00:00Z"),
                        zoneId = ZoneId.of("UTC"),
                    ),
                    isAmbient = false,
                    onAction = {},
                )
            }
        }
        saveScreenshot("tracker_idle")
    }

    @Test
    fun capture_history_empty() {
        composeRule.setContent {
            PreciousTheme {
                HistoryScreen(
                    uiState = HistoryUiState(
                        today = LocalDate.of(2026, 11, 28),
                        zoneId = ZoneId.of("UTC"),
                    ),
                    onOpenDay = {},
                    onAddSession = {},
                )
            }
        }
        composeRule.onNodeWithTag(HistoryTestTags.EMPTY_TEXT).assertExists()
        saveScreenshot("history_empty")
    }

    @Test
    fun capture_more_hub() {
        composeRule.setContent {
            PreciousTheme {
                MoreScreen(
                    daysUntilNextTest = 34L,
                    onOpenMedical = {},
                    onOpenSettings = {},
                )
            }
        }
        saveScreenshot("more_hub")
    }

    @Test
    fun capture_settings() {
        composeRule.setContent {
            PreciousTheme {
                SettingsScreen(
                    uiState = SettingsUiState(settings = AppSettings(goalHours = 15)),
                    feedbackOutcome = null,
                    onDismissFeedback = {},
                    onAction = {},
                )
            }
        }
        composeRule.onNodeWithTag(SettingsTestTags.GOAL_VALUE).assertExists()
        saveScreenshot("settings")
    }
}
