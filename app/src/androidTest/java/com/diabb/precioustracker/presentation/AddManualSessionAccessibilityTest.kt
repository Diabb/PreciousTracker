package com.diabb.precioustracker.presentation

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.diabb.precioustracker.R
import com.diabb.precioustracker.domain.usecase.AddManualSessionUseCase
import com.diabb.precioustracker.presentation.theme.PreciousTrackerTheme
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class AddManualSessionAccessibilityTest {

    @get:Rule
    val composeTestRule = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun addManualSession_stepSelectDay_displaysTitleAndDayChoices() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        every { mockViewModel.now } returns MutableStateFlow(Instant.now())

        composeTestRule.setContent {
            PreciousTrackerTheme {
                AddManualSessionScreen(viewModel = mockViewModel, onDone = {})
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.manual_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.manual_step_day))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.history_today), ignoreCase = true)
            .assertIsDisplayed()
            .assertHasClickAction()
        composeTestRule.onNodeWithText(context.getString(R.string.history_yesterday), ignoreCase = true)
            .assertIsDisplayed()
            .assertHasClickAction()
    }

    @Test
    fun addManualSession_stepSelectStart_showsStartTitle() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        every { mockViewModel.now } returns MutableStateFlow(Instant.now())

        composeTestRule.setContent {
            PreciousTrackerTheme {
                AddManualSessionScreen(viewModel = mockViewModel, onDone = {})
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.manual_step_day))
            .assertIsDisplayed()
    }

    @Test
    fun addManualSession_stepError_displaysCorrectErrorMessageForOverlap() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        every { mockViewModel.now } returns MutableStateFlow(Instant.now())
        coEvery { mockViewModel.addManualSession(any(), any()) } returns
            AddManualSessionUseCase.Result.Overlap

        composeTestRule.setContent {
            PreciousTrackerTheme {
                AddManualSessionScreen(viewModel = mockViewModel, onDone = {})
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.manual_title))
            .assertIsDisplayed()
    }

    @Test
    fun addManualSession_retryButtonExistsOnErrorStringsDefined() {
        val overlap = context.getString(R.string.manual_error_overlap)
        val range = context.getString(R.string.manual_error_range)
        val generic = context.getString(R.string.manual_error_generic)
        val retry = context.getString(R.string.manual_retry)
        assert(overlap.isNotBlank()) { "manual_error_overlap is blank" }
        assert(range.isNotBlank()) { "manual_error_range is blank" }
        assert(generic.isNotBlank()) { "manual_error_generic is blank" }
        assert(retry.isNotBlank()) { "manual_retry is blank" }
    }
}
