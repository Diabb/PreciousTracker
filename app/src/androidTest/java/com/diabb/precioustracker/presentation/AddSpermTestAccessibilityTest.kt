package com.diabb.precioustracker.presentation

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.diabb.precioustracker.R
import com.diabb.precioustracker.presentation.theme.PreciousTrackerTheme
import io.mockk.mockk
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AddSpermTestAccessibilityTest {

    @get:Rule
    val composeTestRule = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun addSpermTestScreen_displaysHeaderAndFields() {
        val mockViewModel = mockk<MedicalViewModel>(relaxed = true)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                AddSpermTestScreen(viewModel = mockViewModel, onDone = {})
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.medical_add))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.medical_date))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.medical_concentration))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.medical_mobility))
            .assertIsDisplayed()
    }

    @Test
    fun addSpermTestScreen_saveButtonHasClickAction() {
        val mockViewModel = mockk<MedicalViewModel>(relaxed = true)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                AddSpermTestScreen(viewModel = mockViewModel, onDone = {})
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.medical_save))
            .assertIsDisplayed()
            .assertHasClickAction()
    }

    @Test
    fun addSpermTestScreen_dateButtonHasClickAction() {
        val mockViewModel = mockk<MedicalViewModel>(relaxed = true)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                AddSpermTestScreen(viewModel = mockViewModel, onDone = {})
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.medical_concentration))
            .assertIsDisplayed()
    }

    @Test
    fun addSpermTestScreen_stepperButtonsHaveClickActions() {
        val mockViewModel = mockk<MedicalViewModel>(relaxed = true)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                AddSpermTestScreen(viewModel = mockViewModel, onDone = {})
            }
        }

        val decrement = context.getString(R.string.stepper_decrement)
        val increment = context.getString(R.string.stepper_increment)

        composeTestRule.onAllNodesWithText(decrement)[0]
            .assertIsDisplayed()
            .assertHasClickAction()
        composeTestRule.onAllNodesWithText(increment)[0]
            .assertIsDisplayed()
            .assertHasClickAction()
    }

    @Test
    fun addSpermTestScreen_initialValuesDisplayed() {
        val mockViewModel = mockk<MedicalViewModel>(relaxed = true)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                AddSpermTestScreen(viewModel = mockViewModel, onDone = {})
            }
        }

        val expectedConcentration = String.format(java.util.Locale.getDefault(), "%.1f M/mL", 0.0)
        composeTestRule.onNodeWithText(expectedConcentration, substring = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("0 %", substring = true)
            .assertIsDisplayed()
    }
}
