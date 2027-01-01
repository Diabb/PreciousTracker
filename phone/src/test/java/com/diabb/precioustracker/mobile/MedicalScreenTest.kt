package com.diabb.precioustracker.mobile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.medical.AddSpermTestScreen
import com.diabb.precioustracker.mobile.feature.medical.MedicalScreen
import com.diabb.precioustracker.mobile.feature.medical.MedicalUiState
import com.diabb.precioustracker.mobile.feature.medical.SpermTestItem
import com.diabb.precioustracker.shared.domain.ContraceptionPhase
import com.diabb.precioustracker.shared.domain.SnapshotConcentrationLevel
import com.diabb.precioustracker.shared.domain.SpermTestCompliance
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MedicalScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `medical screen shows who badge and complete note`() {
        composeRule.setContent {
            PreciousMobileTheme {
                MedicalScreen(
                    state = MedicalUiState(
                        tests = persistentListOf(
                            SpermTestItem(
                                SnapshotSpermTest(1L, 1_766_220_000_000L, 0.4, 15, 3, "Lab follow-up note"),
                                SnapshotConcentrationLevel.CONTRACEPTIVE,
                                SpermTestCompliance(1L, 90, 82, 74, 90, 15L * 3_600_000L),
                            ),
                        ),
                        daysUntilNextTest = 30L,
                        phase = ContraceptionPhase.CONFIRMED,
                        isConnected = true,
                    ),
                    onAddSpermTest = {},
                    onDeleteTest = {},
                    onSetOverride = {},
                )
            }
        }
        composeRule.onNodeWithText("Confirmed (2/2 <1 M/mL)").assertIsDisplayed()
        composeRule.onNodeWithText("New test").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Prior 90d: 90% · 15h/d (82/90 d)"))
        composeRule.onNodeWithText("Prior 90d: 90% · 15h/d (82/90 d)").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Lab follow-up note"))
        composeRule.onNodeWithText("Lab follow-up note").assertIsDisplayed()
    }

    @Test
    fun `medical screen opens offline clinical summary dialog`() {
        composeRule.setContent {
            PreciousMobileTheme {
                MedicalScreen(
                    state = MedicalUiState(
                        tests = persistentListOf(
                            SpermTestItem(
                                SnapshotSpermTest(1L, 1_766_220_000_000L, 0.4, 15, 3, "Lab note"),
                                SnapshotConcentrationLevel.CONTRACEPTIVE,
                                SpermTestCompliance(1L, 90, 82, 74, 90, 15L * 3_600_000L),
                            ),
                        ),
                        daysUntilNextTest = 30L,
                        phase = ContraceptionPhase.CONFIRMED,
                        isConnected = true,
                    ),
                    onAddSpermTest = {},
                    onDeleteTest = {},
                    onSetOverride = {},
                )
            }
        }
        composeRule.onNodeWithText("Summary").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Offline clinical summary").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Offline clinical summary").assertDoesNotExist()
    }

    @Test
    fun `medical screen explicit delete button confirms deletion`() {
        var deletedId: Long? = null
        composeRule.setContent {
            PreciousMobileTheme {
                MedicalScreen(
                    state = MedicalUiState(
                        tests = persistentListOf(
                            SpermTestItem(
                                SnapshotSpermTest(7L, 1_766_220_000_000L, 0.4, 15, 3, "Lab note"),
                                SnapshotConcentrationLevel.CONTRACEPTIVE,
                                SpermTestCompliance(7L, 90, 82, 74, 90, 15L * 3_600_000L),
                            ),
                        ),
                        daysUntilNextTest = 30L,
                        phase = ContraceptionPhase.CONFIRMED,
                        isConnected = true,
                    ),
                    onAddSpermTest = {},
                    onDeleteTest = { deletedId = it },
                    onSetOverride = {},
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("0.4 M/mL"))
        composeRule.onNodeWithContentDescription("Delete").performClick()
        composeRule.onNodeWithText("Confirm").performClick()
        assertEquals(7L, deletedId)
    }

    @Test
    fun `medical screen empty state shows cta without fab`() {
        var added = false
        composeRule.setContent {
            PreciousMobileTheme {
                MedicalScreen(
                    state = MedicalUiState(
                        tests = persistentListOf(),
                        daysUntilNextTest = null,
                        phase = ContraceptionPhase.INITIATION,
                        isConnected = true,
                    ),
                    onAddSpermTest = { added = true },
                    onDeleteTest = {},
                    onSetOverride = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("Set checkup date").assertIsDisplayed()
        composeRule.onNodeWithText("New test").assertDoesNotExist()
        composeRule.onNodeWithText("Add result").performScrollTo().performClick()
        assertTrue(added)
    }

    @Test
    fun `medical chart exposes accessibility description and localized abstinence`() {
        composeRule.setContent {
            PreciousMobileTheme {
                MedicalScreen(
                    state = MedicalUiState(
                        tests = persistentListOf(
                            SpermTestItem(
                                SnapshotSpermTest(1L, 1_766_220_000_000L, 0.4, 15, 3, ""),
                                SnapshotConcentrationLevel.CONTRACEPTIVE,
                            ),
                        ),
                        isConnected = true,
                    ),
                    onAddSpermTest = {},
                    onDeleteTest = {},
                    onSetOverride = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("Concentration trend: 1 result, latest 0.4 M/mL").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("3d", substring = true))
        composeRule.onNodeWithText("3d", substring = true).assertIsDisplayed()
    }

    @Test
    fun `add sperm test screen accepts multi-line note and submits`() {
        var savedNote = ""
        composeRule.setContent {
            PreciousMobileTheme {
                AddSpermTestScreen(
                    isEnabled = true,
                    onBack = {},
                    onSave = { _, _, _, _, note -> savedNote = note },
                )
            }
        }
        composeRule.onNodeWithText("Concentration (M/mL)").performScrollTo().performTextInput("0.5")
        composeRule.onNodeWithText("Notes (optional, max 1000)").performScrollTo().performTextInput("Detailed observation")
        composeRule.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals("Detailed observation", savedNote)
    }

    @Test
    fun `add sperm test screen disables save on empty or invalid fields and shows inline errors`() {
        composeRule.setContent {
            PreciousMobileTheme {
                AddSpermTestScreen(
                    isEnabled = true,
                    onBack = {},
                    onSave = { _, _, _, _, _ -> },
                )
            }
        }
        composeRule.onNodeWithText("Enter at least concentration or mobility to save.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithText("Mobility (%)").performScrollTo().performTextInput("150")
        composeRule.onNodeWithText("Enter a whole number between 0 and 100").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithText("Mobility (%)").performScrollTo().performTextReplacement("40")
        composeRule.onNodeWithText("Enter a whole number between 0 and 100").assertDoesNotExist()
        composeRule.onNodeWithText("Save").performScrollTo().assertIsEnabled()
    }

    @Test
    fun `medical screen shows loading state instead of empty card before initial load`() {
        composeRule.setContent {
            PreciousMobileTheme {
                MedicalScreen(
                    state = MedicalUiState(isLoaded = false),
                    onAddSpermTest = {},
                    onEditSpermTest = {},
                    onDeleteTest = {},
                    onSetOverride = {},
                )
            }
        }
        composeRule.onNodeWithText("Loading data...").assertIsDisplayed()
        composeRule.onNodeWithText("No spermogram results yet").assertDoesNotExist()
    }
}
