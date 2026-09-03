package com.example.precioustracker.presentation

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.precioustracker.R
import com.example.precioustracker.presentation.theme.PreciousTrackerTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrackerAccessibilityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun trackerScreen_hasProperAccessibilitySemantics() {
        // Setup mock ViewModel and UI State
        val mockViewModel = mockk<TrackerViewModel>(relaxed = true)
        val uiState = TrackingUiState(
            totalDurationMillis = (8 * 3600 + 32 * 60) * 1000L, // 8h 32m
            progress = 0.57f,
            isTracking = true,
            isGoalReached = false
        )
        every { mockViewModel.uiState } returns MutableStateFlow(uiState)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                TrackerScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    onNavigateToHistory = {},
                    onNavigateToSettings = {}
                )
            }
        }

        // Verify that the merged hero group announces time and status
        composeTestRule.onNode(hasContentDescription(Regex(".*8.*32.*").pattern, substring = true))
            .assertExists()

        // Verify Status
        val statusActive = context.getString(com.example.precioustracker.R.string.tracker_status_active)
        composeTestRule.onNodeWithText(statusActive, substring = true, ignoreCase = true)
            .assertExists()

        // Verify Buttons have click actions and clear labels
        val pauseLabel = context.getString(com.example.precioustracker.R.string.tracker_action_pause)
        composeTestRule.onNodeWithText(pauseLabel, ignoreCase = true)
            .assertHasClickAction()
            .assertIsDisplayed()
    }

    @Test
    fun trackerScreen_buttonChangesWithState() {
        val mockViewModel = mockk<TrackerViewModel>(relaxed = true)
        val uiStateFlow = MutableStateFlow(TrackingUiState())
        every { mockViewModel.uiState } returns uiStateFlow

        composeTestRule.setContent {
            PreciousTrackerTheme {
                TrackerScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    onNavigateToHistory = {},
                    onNavigateToSettings = {}
                )
            }
        }

        // 1. IDLE State -> Start Button
        uiStateFlow.value = TrackingUiState(isTracking = false, isPaused = false, activeSession = null)
        val startLabel = context.getString(com.example.precioustracker.R.string.tracker_action_start)
        composeTestRule.onNodeWithText(startLabel, ignoreCase = true)
            .assertExists()
            .assertHasClickAction()

        // 2. TRACKING State -> Pause Button
        uiStateFlow.value = TrackingUiState(isTracking = true, isPaused = false)
        val pauseLabel = context.getString(com.example.precioustracker.R.string.tracker_action_pause)
        composeTestRule.onNodeWithText(pauseLabel, ignoreCase = true)
            .assertExists()
            .assertHasClickAction()

        // 3. PAUSED State -> Resume & Stop Buttons
        uiStateFlow.value = TrackingUiState(isTracking = false, isPaused = true)
        val resumeLabel = context.getString(com.example.precioustracker.R.string.tracker_action_resume)
        val stopLabel = context.getString(com.example.precioustracker.R.string.tracker_action_stop)
        composeTestRule.onNodeWithText(resumeLabel, ignoreCase = true)
            .assertExists()
            .assertHasClickAction()
        composeTestRule.onNodeWithText(stopLabel, ignoreCase = true)
            .assertExists()
            .assertHasClickAction()
    }

    @Test
    fun trackerScreen_heroContentDescriptionChangesWithState() {
        val mockViewModel = mockk<TrackerViewModel>(relaxed = true)
        val uiStateFlow = MutableStateFlow(TrackingUiState())
        every { mockViewModel.uiState } returns uiStateFlow

        composeTestRule.setContent {
            PreciousTrackerTheme {
                TrackerScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    onNavigateToHistory = {},
                    onNavigateToSettings = {}
                )
            }
        }

        // 1. Ready State
        uiStateFlow.value = TrackingUiState(
            totalDurationMillis = 0L,
            progress = 0f,
            isTracking = false,
            isPaused = false
        )
        val statusReady = context.getString(com.example.precioustracker.R.string.tracker_status_ready)
        composeTestRule.onNode(hasContentDescription(statusReady, substring = true, ignoreCase = true))
            .assertExists()

        // 2. Active State
        uiStateFlow.value = TrackingUiState(
            totalDurationMillis = 3600000L,
            progress = 0.1f,
            isTracking = true,
            isPaused = false
        )
        val statusActive = context.getString(com.example.precioustracker.R.string.tracker_status_active)
        composeTestRule.onNode(hasContentDescription(Regex(".*10.*$statusActive.*").pattern, substring = true, ignoreCase = true))
            .assertExists()

        // 3. Paused State
        uiStateFlow.value = TrackingUiState(
            totalDurationMillis = 3600000L,
            progress = 0.1f,
            isTracking = false,
            isPaused = true
        )
        val statusPaused = context.getString(com.example.precioustracker.R.string.tracker_status_paused)
        composeTestRule.onNode(hasContentDescription(statusPaused, substring = true, ignoreCase = true))
            .assertExists()
    }

    @Test
    fun historyScreen_itemsHaveMergedSemantics() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        // Simulate one day in history
        val today = java.time.LocalDate.now()
        val summaries = listOf(
            com.example.precioustracker.domain.DailyTrackingSummary(
                date = today,
                totalMillis = 3600000L,
                progress = 0.1f,
                isGoalReached = false,
                sessions = emptyList()
            )
        )
        every { mockViewModel.historyState } returns MutableStateFlow(summaries)
        every { mockViewModel.themeState } returns MutableStateFlow(0)
        every { mockViewModel.now } returns MutableStateFlow(java.time.Instant.now())

        composeTestRule.setContent {
            PreciousTrackerTheme {
                HistoryScreen(
                    viewModel = mockViewModel,
                    onNavigateToDetail = {},
                    onAddManual = {}
                )
            }
        }

        // Verify that the history card merges its children (date + time) into one announcement
        val todayString = context.getString(R.string.history_today)
        composeTestRule.onNode(
            hasContentDescription(todayString, substring = true) and 
            hasClickAction()
        ).assertExists()
    }
}
