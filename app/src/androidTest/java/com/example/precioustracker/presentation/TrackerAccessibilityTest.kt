package com.example.precioustracker.presentation

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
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

    @Test
    fun trackerScreen_hasProperAccessibilitySemantics() {
        // Setup mock ViewModel and UI State
        val mockViewModel = mockk<TrackingViewModel>(relaxed = true)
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
                    onNavigateToHistory = {},
                    onNavigateToSettings = {}
                )
            }
        }

        // 1. Verify Time Announcement
        // "Temps de port : 8 heures 32 minutes" (localized)
        // Since we are in test, we might need to check the resource string or the exact text if locale is fixed
        // For now, let's check for the presence of a node with that content description pattern
        composeTestRule.onNode(hasContentDescription(Regex(".*8.*32.*").pattern, substring = true))
            .assertExists()

        // 2. Verify Progress Announcement
        // "Progression : 57 pour cent"
        composeTestRule.onNode(hasContentDescription(Regex(".*57.*").pattern, substring = true))
            .assertExists()

        // 3. Verify Status
        composeTestRule.onNodeWithText("SUIVI ACTIF", substring = true, ignoreCase = true)
            .assertExists()

        // 4. Verify Buttons have click actions and clear labels
        composeTestRule.onNodeWithText("Pause", ignoreCase = true)
            .assertHasClickAction()
            .assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription(Regex(".*historique.*").pattern, substring = true, ignoreCase = true)
            .assertHasClickAction()
            .assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription(Regex(".*réglages.*").pattern, substring = true, ignoreCase = true)
            .assertHasClickAction()
            .assertIsDisplayed()
    }

    @Test
    fun historyScreen_itemsHaveMergedSemantics() {
        val mockViewModel = mockk<TrackingViewModel>(relaxed = true)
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
        every { mockViewModel.uiState } returns MutableStateFlow(TrackingUiState())

        composeTestRule.setContent {
            PreciousTrackerTheme {
                HistoryScreen(
                    viewModel = mockViewModel,
                    onNavigateToDetail = {}
                )
            }
        }

        // Verify that the history card merges its children (date + time) into one announcement
        // It should contain "AUJOURD'HUI" and something about the time
        composeTestRule.onNode(
            hasContentDescription("AUJOURD'HUI", substring = true) and 
            hasClickAction()
        ).assertExists()
    }
}
