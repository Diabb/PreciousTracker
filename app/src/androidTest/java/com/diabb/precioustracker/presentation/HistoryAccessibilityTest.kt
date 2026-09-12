package com.diabb.precioustracker.presentation

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.diabb.precioustracker.R
import com.diabb.precioustracker.domain.DailyTrackingSummary
import com.diabb.precioustracker.domain.SegmentDaySummary
import com.diabb.precioustracker.domain.SessionDaySummary
import com.diabb.precioustracker.presentation.theme.PreciousTrackerTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class HistoryAccessibilityTest {

    @get:Rule
    val composeTestRule = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    // ==================== HistoryScreen (liste) ====================

    @Test
    fun historyScreen_empty_displaysTitleAndNoData() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        every { mockViewModel.historyState } returns MutableStateFlow(emptyList())
        every { mockViewModel.now } returns MutableStateFlow(Instant.now())
        every { mockViewModel.goalHours } returns MutableStateFlow(15)
        every { mockViewModel.currentStreak } returns MutableStateFlow(0)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                HistoryScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    onNavigateToDetail = {},
                    onAddManual = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.history_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.history_no_data))
            .assertIsDisplayed()
    }

    @Test
    fun historyScreen_empty_showsAddManualButton() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        every { mockViewModel.historyState } returns MutableStateFlow(emptyList())
        every { mockViewModel.now } returns MutableStateFlow(Instant.now())
        every { mockViewModel.goalHours } returns MutableStateFlow(15)
        every { mockViewModel.currentStreak } returns MutableStateFlow(0)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                HistoryScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    onNavigateToDetail = {},
                    onAddManual = {},
                )
            }
        }

        composeTestRule.onNodeWithText(
            context.getString(R.string.a11y_add_manual), ignoreCase = true,
        )
            .assertIsDisplayed()
            .assertHasClickAction()
    }

    @Test
    fun historyScreen_withStreak_displaysStreakCount() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        every { mockViewModel.historyState } returns MutableStateFlow(emptyList())
        every { mockViewModel.now } returns MutableStateFlow(Instant.now())
        every { mockViewModel.goalHours } returns MutableStateFlow(15)
        every { mockViewModel.currentStreak } returns MutableStateFlow(3)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                HistoryScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    onNavigateToDetail = {},
                    onAddManual = {},
                )
            }
        }

        composeTestRule.onNodeWithText(
            context.getString(R.string.history_streak, 3), substring = true,
        )
            .assertIsDisplayed()
    }

    @Test
    fun historyScreen_withToday_displaysTodayLabelAndClickAction() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        val today = LocalDate.now()
        val summaries = listOf(
            DailyTrackingSummary(
                date = today,
                totalMillis = 3_600_000L,
                progress = 0.1f,
                isGoalReached = false,
                sessions = emptyList(),
            ),
        )
        every { mockViewModel.historyState } returns MutableStateFlow(summaries)
        every { mockViewModel.now } returns MutableStateFlow(Instant.now())
        every { mockViewModel.goalHours } returns MutableStateFlow(15)
        every { mockViewModel.currentStreak } returns MutableStateFlow(0)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                HistoryScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    onNavigateToDetail = {},
                    onAddManual = {},
                )
            }
        }

        composeTestRule.onNodeWithText(
            context.getString(R.string.history_today), substring = true,
        )
            .assertIsDisplayed()
            .assertHasClickAction()
    }

    @Test
    fun historyScreen_goalReachedDay_displaysSuccessRow() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        val today = LocalDate.now()
        val summaries = listOf(
            DailyTrackingSummary(
                date = today,
                totalMillis = 15L * 3_600_000L,
                progress = 1f,
                isGoalReached = true,
                sessions = emptyList(),
            ),
        )
        every { mockViewModel.historyState } returns MutableStateFlow(summaries)
        every { mockViewModel.now } returns MutableStateFlow(Instant.now())
        every { mockViewModel.goalHours } returns MutableStateFlow(15)
        every { mockViewModel.currentStreak } returns MutableStateFlow(1)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                HistoryScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    onNavigateToDetail = {},
                    onAddManual = {},
                )
            }
        }

        composeTestRule.onNodeWithText(
            context.getString(R.string.history_today), substring = true,
        )
            .assertIsDisplayed()
            .assertHasClickAction()
    }

    @Test
    fun historyScreen_multipleDays_displaysYesterdayLabel() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val summaries = listOf(
            DailyTrackingSummary(
                date = today,
                totalMillis = 3_600_000L,
                progress = 0.1f,
                isGoalReached = false,
                sessions = emptyList(),
            ),
            DailyTrackingSummary(
                date = yesterday,
                totalMillis = 7_200_000L,
                progress = 0.2f,
                isGoalReached = false,
                sessions = emptyList(),
            ),
        )
        every { mockViewModel.historyState } returns MutableStateFlow(summaries)
        every { mockViewModel.now } returns MutableStateFlow(Instant.now())
        every { mockViewModel.goalHours } returns MutableStateFlow(15)
        every { mockViewModel.currentStreak } returns MutableStateFlow(0)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                HistoryScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    onNavigateToDetail = {},
                    onAddManual = {},
                )
            }
        }

        composeTestRule.onNodeWithText(
            context.getString(R.string.history_yesterday), substring = true,
        )
            .assertIsDisplayed()
            .assertHasClickAction()
    }

    // ==================== HistoryDetailScreen (détail d'un jour) ====================

    @Test
    fun historyDetailScreen_displaysDateHeaderAndSessionCard() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        val today = LocalDate.now()
        val session = SessionDaySummary(
            sessionId = 1L,
            totalMillis = 7_200_000L,
            segments = listOf(
                SegmentDaySummary(
                    startedAt = today.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant(),
                    endedAt = today.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant(),
                ),
            ),
        )
        val summary = DailyTrackingSummary(
            date = today,
            totalMillis = 7_200_000L,
            progress = 0.2f,
            isGoalReached = false,
            sessions = listOf(session),
        )
        every { mockViewModel.historyState } returns MutableStateFlow(listOf(summary))
        every { mockViewModel.now } returns MutableStateFlow(Instant.now())

        val datePattern = context.getString(R.string.history_date_pattern)
        val dateFormatter = DateTimeFormatter.ofPattern(datePattern, Locale.getDefault())
        val dateText = today.format(dateFormatter)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                HistoryDetailScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    dateString = today.toString(),
                )
            }
        }

        composeTestRule.onNodeWithText(dateText)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("08:00", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun historyDetailScreen_deleteButtonHasClickAction() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        val today = LocalDate.now()
        val session = SessionDaySummary(
            sessionId = 1L,
            totalMillis = 7_200_000L,
            segments = listOf(
                SegmentDaySummary(
                    startedAt = today.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant(),
                    endedAt = today.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant(),
                ),
            ),
        )
        val summary = DailyTrackingSummary(
            date = today,
            totalMillis = 7_200_000L,
            progress = 0.2f,
            isGoalReached = false,
            sessions = listOf(session),
        )
        every { mockViewModel.historyState } returns MutableStateFlow(listOf(summary))
        every { mockViewModel.now } returns MutableStateFlow(Instant.now())

        composeTestRule.setContent {
            PreciousTrackerTheme {
                HistoryDetailScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    dateString = today.toString(),
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.history_delete_button), ignoreCase = true)
            .assertIsDisplayed()
            .assertHasClickAction()
    }

    @Test
    fun historyDetailScreen_noData_displaysOnlyDateHeader() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        val today = LocalDate.now()
        every { mockViewModel.historyState } returns MutableStateFlow(emptyList())
        every { mockViewModel.now } returns MutableStateFlow(Instant.now())

        val datePattern = context.getString(R.string.history_date_pattern)
        val dateFormatter = DateTimeFormatter.ofPattern(datePattern, Locale.getDefault())
        val dateText = today.format(dateFormatter)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                HistoryDetailScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    dateString = today.toString(),
                )
            }
        }

        composeTestRule.onNodeWithText(dateText)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(
            context.getString(R.string.history_delete_button), ignoreCase = true,
        )
            .assertDoesNotExist()
    }

    @Test
    fun historyDetailScreen_activeSession_showsOpenSegmentTime() {
        val mockViewModel = mockk<HistoryViewModel>(relaxed = true)
        val today = LocalDate.now()
        val now = Instant.now()
        val session = SessionDaySummary(
            sessionId = 1L,
            totalMillis = 0L,
            segments = listOf(
                SegmentDaySummary(
                    startedAt = today.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant(),
                    endedAt = null,
                ),
            ),
        )
        val summary = DailyTrackingSummary(
            date = today,
            totalMillis = 0L,
            progress = 0f,
            isGoalReached = false,
            sessions = listOf(session),
        )
        every { mockViewModel.historyState } returns MutableStateFlow(listOf(summary))
        every { mockViewModel.now } returns MutableStateFlow(now)

        composeTestRule.setContent {
            PreciousTrackerTheme {
                HistoryDetailScreen(
                    viewModel = mockViewModel,
                    isAmbient = false,
                    dateString = today.toString(),
                )
            }
        }

        composeTestRule.onNodeWithText("08:00", substring = true)
            .assertIsDisplayed()
    }
}
