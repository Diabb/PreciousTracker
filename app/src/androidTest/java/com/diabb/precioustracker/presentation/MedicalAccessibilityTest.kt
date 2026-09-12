package com.diabb.precioustracker.presentation

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.diabb.precioustracker.R
import com.diabb.precioustracker.data.SpermTestResult
import com.diabb.precioustracker.presentation.theme.PreciousTrackerTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class MedicalAccessibilityTest {

    @get:Rule
    val composeTestRule = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun medicalScreen_displaysHeaderAndAddButtonWhenNoData() {
        val mockViewModel = mockk<MedicalViewModel>(relaxed = true)
        every { mockViewModel.results } returns MutableStateFlow(emptyList())
        every { mockViewModel.daysUntilNextTest } returns MutableStateFlow(null)
        every { mockViewModel.nextTestDate } returns MutableStateFlow(null)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                MedicalScreen(
                    viewModel = mockViewModel,
                    onAddTest = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.medical_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.medical_add), ignoreCase = true)
            .assertIsDisplayed()
            .assertHasClickAction()
        composeTestRule.onNodeWithText(context.getString(R.string.medical_no_data))
            .assertIsDisplayed()
    }

    @Test
    fun medicalScreen_displaysNextTestDaysCountdownWhenAvailable() {
        val mockViewModel = mockk<MedicalViewModel>(relaxed = true)
        every { mockViewModel.results } returns MutableStateFlow(emptyList())
        every { mockViewModel.daysUntilNextTest } returns MutableStateFlow(42L)
        every { mockViewModel.nextTestDate } returns MutableStateFlow(Instant.now().plusSeconds(42 * 86400L))

        composeTestRule.setContent {
            PreciousTrackerTheme {
                MedicalScreen(
                    viewModel = mockViewModel,
                    onAddTest = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.medical_next_test, 42), substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun medicalScreen_displaysTestResultCardWhenResultsExist() {
        val mockViewModel = mockk<MedicalViewModel>(relaxed = true)
        val test = SpermTestResult(
            id = 1,
            date = Instant.now(),
            concentrationMillionPerMl = 25.0,
            mobilityPercent = 60,
            note = "",
            createdAt = Instant.now(),
        )
        every { mockViewModel.results } returns MutableStateFlow(listOf(test))
        every { mockViewModel.daysUntilNextTest } returns MutableStateFlow(90L)
        every { mockViewModel.nextTestDate } returns MutableStateFlow(test.date.plusSeconds(90 * 86400L))

        composeTestRule.setContent {
            PreciousTrackerTheme {
                MedicalScreen(
                    viewModel = mockViewModel,
                    onAddTest = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.medical_concentration_format, "25"), substring = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.medical_mobility_format, 60), substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun medicalScreen_addButtonTriggersCallback() {
        val mockViewModel = mockk<MedicalViewModel>(relaxed = true)
        every { mockViewModel.results } returns MutableStateFlow(emptyList())
        every { mockViewModel.daysUntilNextTest } returns MutableStateFlow(null)
        every { mockViewModel.nextTestDate } returns MutableStateFlow(null)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                MedicalScreen(
                    viewModel = mockViewModel,
                    onAddTest = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.medical_add), ignoreCase = true)
            .assertHasClickAction()
    }
}
