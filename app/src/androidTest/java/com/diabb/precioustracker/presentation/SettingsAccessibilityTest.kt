package com.diabb.precioustracker.presentation

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.diabb.precioustracker.R
import com.diabb.precioustracker.presentation.theme.PreciousTrackerTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsAccessibilityTest {

    @get:Rule
    val composeTestRule = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun settingsScreen_displaysHeaderAndGoalSection() {
        val mockViewModel = mockk<SettingsViewModel>(relaxed = true)
        every { mockViewModel.settingsState } returns MutableStateFlow(SettingsUiState())
        every { mockViewModel.themeState } returns MutableStateFlow(0)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                SettingsScreen(
                    viewModel = mockViewModel,
                    onNavigateToMedical = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.settings_goal_label))
            .assertIsDisplayed()
    }

    @Test
    fun settingsScreen_showsGoalHoursValue() {
        val mockViewModel = mockk<SettingsViewModel>(relaxed = true)
        every { mockViewModel.settingsState } returns MutableStateFlow(SettingsUiState(goalHours = 15))
        every { mockViewModel.themeState } returns MutableStateFlow(0)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                SettingsScreen(
                    viewModel = mockViewModel,
                    onNavigateToMedical = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_goal_hours_format, 15))
            .assertIsDisplayed()
    }

    @Test
    fun settingsScreen_increaseDecreaseButtonsHaveClickActions() {
        val mockViewModel = mockk<SettingsViewModel>(relaxed = true)
        every { mockViewModel.settingsState } returns MutableStateFlow(SettingsUiState(goalHours = 15))
        every { mockViewModel.themeState } returns MutableStateFlow(0)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                SettingsScreen(
                    viewModel = mockViewModel,
                    onNavigateToMedical = {},
                )
            }
        }

        val goalValueText = context.getString(R.string.settings_goal_hours_format, 15)
        val a11yDecrease = "${context.getString(R.string.a11y_decrease_goal)}. $goalValueText"
        val a11yIncrease = "${context.getString(R.string.a11y_increase_goal)}. $goalValueText"

        composeTestRule.onNodeWithText(a11yDecrease, ignoreCase = true)
            .assertHasClickAction()
        composeTestRule.onNodeWithText(a11yIncrease, ignoreCase = true)
            .assertHasClickAction()
    }

    @Test
    fun settingsScreen_displaysNotificationToggles() {
        val mockViewModel = mockk<SettingsViewModel>(relaxed = true)
        every { mockViewModel.settingsState } returns MutableStateFlow(
            SettingsUiState(isGoalNotifEnabled = true, isReminderNotifEnabled = true),
        )
        every { mockViewModel.themeState } returns MutableStateFlow(0)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                SettingsScreen(
                    viewModel = mockViewModel,
                    onNavigateToMedical = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_notif_goal_reached))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.settings_notif_pause_reminder))
            .assertIsDisplayed()
    }

    @Test
    fun settingsScreen_displaysDataSectionButtons() {
        val mockViewModel = mockk<SettingsViewModel>(relaxed = true)
        every { mockViewModel.settingsState } returns MutableStateFlow(SettingsUiState())
        every { mockViewModel.themeState } returns MutableStateFlow(0)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                SettingsScreen(
                    viewModel = mockViewModel,
                    onNavigateToMedical = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.tracker_nav_medical), ignoreCase = true)
            .assertHasClickAction()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.settings_export_csv), ignoreCase = true)
            .assertHasClickAction()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.settings_delete_all), ignoreCase = true)
            .assertHasClickAction()
            .assertIsDisplayed()
    }

    @Test
    fun settingsScreen_deleteConfirmShowsYesNoButtonsAfterClick() {
        val mockViewModel = mockk<SettingsViewModel>(relaxed = true)
        every { mockViewModel.settingsState } returns MutableStateFlow(SettingsUiState())
        every { mockViewModel.themeState } returns MutableStateFlow(0)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                SettingsScreen(
                    viewModel = mockViewModel,
                    onNavigateToMedical = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_delete_all), ignoreCase = true)
            .performClick()

        composeTestRule.onNodeWithText(context.getString(R.string.history_confirm_yes), ignoreCase = true)
            .assertIsDisplayed()
            .assertHasClickAction()
        composeTestRule.onNodeWithText(context.getString(R.string.history_confirm_no), ignoreCase = true)
            .assertIsDisplayed()
            .assertHasClickAction()
    }

    @Test
    fun settingsScreen_startReminderTimeVisibleWhenEnabled() {
        val mockViewModel = mockk<SettingsViewModel>(relaxed = true)
        every { mockViewModel.settingsState } returns MutableStateFlow(
            SettingsUiState(isStartReminderEnabled = true, startReminderHour = 8, startReminderMinute = 0),
        )
        every { mockViewModel.themeState } returns MutableStateFlow(0)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                SettingsScreen(
                    viewModel = mockViewModel,
                    onNavigateToMedical = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_start_reminder_time), substring = true)
            .assertIsDisplayed()
    }
}
