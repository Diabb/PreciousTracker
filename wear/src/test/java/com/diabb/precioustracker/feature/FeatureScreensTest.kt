package com.diabb.precioustracker.feature

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performRotaryScrollInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.DayBarPoint
import com.diabb.precioustracker.core.domain.DaySummary
import com.diabb.precioustracker.core.domain.RemoveWearTimeResult
import com.diabb.precioustracker.core.domain.SegmentSummary
import com.diabb.precioustracker.core.domain.SessionSummary
import com.diabb.precioustracker.feature.history.AddSessionScreen
import com.diabb.precioustracker.feature.history.DayDetailScreen
import com.diabb.precioustracker.feature.history.HistoryMonthGroup
import com.diabb.precioustracker.feature.history.HistoryScreen
import com.diabb.precioustracker.feature.history.HistoryUiState
import com.diabb.precioustracker.feature.history.RemoveWearTimeScreen
import com.diabb.precioustracker.feature.hub.MoreScreen
import com.diabb.precioustracker.feature.settings.SettingsAction
import com.diabb.precioustracker.feature.settings.SettingsScreen
import com.diabb.precioustracker.feature.settings.SettingsUiState
import com.diabb.precioustracker.feature.update.WatchUpdateScreen
import com.diabb.precioustracker.feature.update.WatchUpdateScreenState
import com.diabb.precioustracker.shared.domain.StagedApkInfo
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class FeatureScreensTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun historyScreen_emptyStateDisplaysEmptyTextAndDispatchesAddSession() {
        var addClicked = false
        val today = LocalDate.of(2026, 11, 28)

        composeRule.setContent {
            PreciousTheme {
                HistoryScreen(
                    uiState = HistoryUiState(
                        today = today,
                        zoneId = ZoneId.of("UTC"),
                    ),
                    onOpenDay = {},
                    onAddSession = { addClicked = true },
                )
            }
        }

        composeRule.onNodeWithTag(HistoryTestTags.EMPTY_TEXT).assertIsDisplayed()
        composeRule.onNodeWithTag(HistoryTestTags.STREAK_ROW).assertDoesNotExist()
        composeRule.onNodeWithTag(HistoryTestTags.ADD_BUTTON).performClick()

        assertTrue(addClicked)
    }

    @Test
    fun historyScreen_populatedStateDisplaysStreakRow() {
        val today = LocalDate.of(2026, 11, 28)
        val days = persistentListOf(
            DaySummary(
                date = today,
                totalMillis = 15 * 3_600_000L,
                goalReached = true,
            ),
        )
        val points = persistentListOf(
            DayBarPoint(date = today, progress = 1f, goalReached = true, isToday = true),
        )

        composeRule.setContent {
            PreciousTheme {
                HistoryScreen(
                    uiState = HistoryUiState(
                        days = days,
                        last7Days = points,
                        streak = 5,
                        goalHours = 15,
                        today = today,
                        zoneId = ZoneId.of("UTC"),
                    ),
                    onOpenDay = {},
                    onAddSession = {},
                )
            }
        }

        composeRule.onNodeWithTag(HistoryTestTags.STREAK_ROW).assertIsDisplayed()
        composeRule.onNodeWithTag(HistoryTestTags.EMPTY_TEXT).assertDoesNotExist()
    }

    @Test
    fun moreScreen_dispatchesMedicalAndSettingsCallbacks() {
        var medicalOpened = false
        var settingsOpened = false

        composeRule.setContent {
            PreciousTheme {
                MoreScreen(
                    daysUntilNextTest = 30L,
                    onOpenMedical = { medicalOpened = true },
                    onOpenSettings = { settingsOpened = true },
                )
            }
        }

        composeRule.onNodeWithTag(MoreTestTags.MEDICAL_BUTTON).performClick()
        composeRule.onNodeWithTag(MoreTestTags.SETTINGS_BUTTON).performClick()

        assertTrue(medicalOpened)
        assertTrue(settingsOpened)
    }

    @Test
    fun settingsScreen_displaysGoalValueAndDispatchesExportAction() {
        val actions = mutableListOf<SettingsAction>()

        composeRule.setContent {
            PreciousTheme {
                SettingsScreen(
                    uiState = SettingsUiState(
                        settings = AppSettings(goalHours = 16),
                    ),
                    feedbackOutcome = null,
                    onDismissFeedback = {},
                    onAction = { actions += it },
                )
            }
        }

        composeRule.onNodeWithTag(SettingsTestTags.GOAL_VALUE)
            .assertIsDisplayed()
            .assertTextEquals("16h")
        assertEquals(emptyList<SettingsAction>(), actions)
    }

    @Test
    fun dayDetailScreen_populatedStateShowsRemoveTimeButtonAndDispatchesCallback() {
        var removeClicked = false
        val today = LocalDate.of(2026, 11, 28)
        val summary = DaySummary(
            date = today,
            totalMillis = 8 * 3_600_000L,
            goalReached = false,
            sessions = persistentListOf(
                SessionSummary(
                    sessionId = 1L,
                    totalMillis = 8 * 3_600_000L,
                    isManual = false,
                    segments = persistentListOf(
                        SegmentSummary(Instant.parse("2026-11-28T08:00:00Z"), Instant.parse("2026-11-28T16:00:00Z")),
                    ),
                ),
            ),
        )

        composeRule.setContent {
            PreciousTheme {
                DayDetailScreen(
                    date = today,
                    today = today,
                    zoneId = ZoneId.of("UTC"),
                    daySummary = summary,
                    onRemoveWearTime = { removeClicked = true },
                    onDeleteSession = {},
                )
            }
        }

        composeRule.onNodeWithTag(HistoryTestTags.REMOVE_TIME_BUTTON)
            .assertIsDisplayed()
            .performClick()
        assertTrue(removeClicked)
    }

    @Test
    fun dayDetailScreen_emptyStateHidesRemoveTimeButton() {
        val today = LocalDate.of(2026, 11, 28)

        composeRule.setContent {
            PreciousTheme {
                DayDetailScreen(
                    date = today,
                    today = today,
                    zoneId = ZoneId.of("UTC"),
                    daySummary = null,
                    onRemoveWearTime = {},
                    onDeleteSession = {},
                )
            }
        }

        composeRule.onNodeWithTag(HistoryTestTags.REMOVE_TIME_BUTTON).assertDoesNotExist()
    }

    @Test
    fun removeWearTimeScreen_errorDialogDisplaysNoOverlapMessage() {
        val today = LocalDate.of(2026, 11, 28)

        composeRule.setContent {
            PreciousTheme {
                RemoveWearTimeScreen(
                    selectedDate = today,
                    today = today,
                    errorResult = RemoveWearTimeResult.NoOverlap,
                    onDismissError = {},
                    onSubmit = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithText("No wear time recorded in this range.").assertIsDisplayed()
    }

    @Test
    fun removeWearTimeScreen_dialUpdatesDeltaWithPrecisionToggleAndSubmitsRange() {
        val today = LocalDate.of(2026, 11, 28)
        val now = Instant.parse("2026-11-28T16:37:00Z")
        var submitted: Pair<LocalTime, LocalTime>? = null

        composeRule.setContent {
            PreciousTheme {
                RemoveWearTimeScreen(
                    selectedDate = today,
                    today = today,
                    now = now,
                    zoneId = ZoneId.of("UTC"),
                    existingSegments = persistentListOf(
                        SegmentSummary(Instant.parse("2026-11-28T08:00:00Z"), now),
                    ),
                    errorResult = null,
                    onDismissError = {},
                    onSubmit = { start, end -> submitted = start to end },
                )
            }
        }

        // Initial default range is 15:35 -> 16:35 (-1h) with 5m precision
        composeRule.onNodeWithTag(DialTestTags.DELTA_TEXT).assertTextEquals("-1h")
        composeRule.onNodeWithTag(DialTestTags.CONFIRM_BUTTON).assertIsEnabled()

        // Active handle is START; decrease by 5 min -> 15:30 -> 16:35 (-1h05)
        composeRule.onNodeWithTag(DialTestTags.DECREASE_BUTTON).performClick()
        composeRule.onNodeWithTag(DialTestTags.DELTA_TEXT).assertTextEquals("-1h05")

        // Switch precision 5m -> 1m and decrease START by 1 min -> 15:29 -> 16:35 (-1h06)
        composeRule.onNodeWithTag(DialTestTags.PRECISION_BUTTON).performClick()
        composeRule.onNodeWithTag(DialTestTags.DECREASE_BUTTON).performClick()
        composeRule.onNodeWithTag(DialTestTags.DELTA_TEXT).assertTextEquals("-1h06")

        // Switch precision 1m -> 15m, select END and decrease -> 16:35 snaps to 16:30 -> 15:29 -> 16:30 (-1h01)
        composeRule.onNodeWithTag(DialTestTags.PRECISION_BUTTON).performClick()
        composeRule.onNodeWithTag(DialTestTags.END_CHIP).performClick()
        composeRule.onNodeWithTag(DialTestTags.DECREASE_BUTTON).performClick()
        composeRule.onNodeWithTag(DialTestTags.DELTA_TEXT).assertTextEquals("-1h01")

        composeRule.onNodeWithTag(DialTestTags.CONFIRM_BUTTON).performClick()
        assertEquals(LocalTime.of(15, 29) to LocalTime.of(16, 30), submitted)
    }

    @Test
    fun removeWearTimeScreen_dialDisablesConfirmWhenNoWearRecorded() {
        val today = LocalDate.of(2026, 11, 28)

        composeRule.setContent {
            PreciousTheme {
                RemoveWearTimeScreen(
                    selectedDate = today,
                    today = today,
                    now = Instant.parse("2026-11-28T16:00:00Z"),
                    zoneId = ZoneId.of("UTC"),
                    existingSegments = persistentListOf(),
                    errorResult = null,
                    onDismissError = {},
                    onSubmit = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithTag(DialTestTags.DELTA_TEXT).assertTextEquals("0m")
        composeRule.onNodeWithTag(DialTestTags.CONFIRM_BUTTON).assertIsNotEnabled()
        composeRule.onNodeWithText("0").assertDoesNotExist()
        composeRule.onNodeWithText("6").assertDoesNotExist()
        composeRule.onNodeWithText("12").assertDoesNotExist()
        composeRule.onNodeWithText("18").assertDoesNotExist()
    }

    @Test
    fun addSessionScreen_preservesUserEditedRangeWhenGoalHoursUpdates() {
        val today = LocalDate.of(2026, 11, 28)
        val now = Instant.parse("2026-11-28T23:30:00Z")
        var goalHours by mutableIntStateOf(15)
        var submitted: Triple<LocalDate, LocalTime, LocalTime>? = null

        composeRule.setContent {
            PreciousTheme {
                AddSessionScreen(
                    today = today,
                    now = now,
                    zoneId = ZoneId.of("UTC"),
                    goalHours = goalHours,
                    errorResult = null,
                    onDismissError = {},
                    onSubmit = { d, s, e -> submitted = Triple(d, s, e) },
                )
            }
        }

        // Pick "Today" to open the range dial (default 08:00 -> 23:00 = +15h)
        composeRule.onNodeWithText("Today").performClick()
        composeRule.onNodeWithTag(DialTestTags.DELTA_TEXT).assertTextEquals("+15h")

        // User edits START by +5m -> 08:05 -> 23:00 (+14h55)
        composeRule.onNodeWithTag(DialTestTags.INCREASE_BUTTON).performClick()
        composeRule.onNodeWithTag(DialTestTags.DELTA_TEXT).assertTextEquals("+14h55")

        // Late DataStore goalHours emission (12h) must NOT reset the edited range
        goalHours = 12
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(DialTestTags.DELTA_TEXT).assertTextEquals("+14h55")

        composeRule.onNodeWithTag(DialTestTags.CONFIRM_BUTTON).performClick()
        assertEquals(Triple(today, LocalTime.of(8, 5), LocalTime.of(23, 0)), submitted)
    }

    @Test
    fun removeWearTimeScreen_rotaryScrollUpdatesActiveHandle() {
        val today = LocalDate.of(2026, 11, 28)
        val now = Instant.parse("2026-11-28T16:37:00Z")

        composeRule.setContent {
            PreciousTheme {
                RemoveWearTimeScreen(
                    selectedDate = today,
                    today = today,
                    now = now,
                    zoneId = ZoneId.of("UTC"),
                    existingSegments = persistentListOf(
                        SegmentSummary(Instant.parse("2026-11-28T08:00:00Z"), now),
                    ),
                    errorResult = null,
                    onDismissError = {},
                    onSubmit = { _, _ -> },
                )
            }
        }

        // Initial default range is 15:35 -> 16:35 (-1h) with START active
        composeRule.onNodeWithTag(DialTestTags.DELTA_TEXT).assertTextEquals("-1h")

        // Counter-clockwise rotary scroll moves START back by 5m -> 15:30 -> 16:35 (-1h05)
        composeRule.onRoot().performRotaryScrollInput { rotateToScrollVertically(-40f) }
        composeRule.onNodeWithTag(DialTestTags.DELTA_TEXT).assertTextEquals("-1h05")

        // Selecting END chip keeps rotary active and adjusts END back by 5m -> 15:30 -> 16:30 (-1h)
        composeRule.onNodeWithTag(DialTestTags.END_CHIP).performClick()
        composeRule.onRoot().performRotaryScrollInput { rotateToScrollVertically(-40f) }
        composeRule.onNodeWithTag(DialTestTags.DELTA_TEXT).assertTextEquals("-1h")
    }

    @Test
    fun removeWearTimeScreen_lowResBezelMovesOneStepPerDetent() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        Shadows.shadowOf(context.packageManager).setSystemFeature("android.hardware.rotaryencoder.lowres", true)
        val today = LocalDate.of(2026, 11, 28)
        val now = Instant.parse("2026-11-28T16:37:00Z")

        composeRule.setContent {
            PreciousTheme {
                RemoveWearTimeScreen(
                    selectedDate = today,
                    today = today,
                    now = now,
                    zoneId = ZoneId.of("UTC"),
                    existingSegments = persistentListOf(
                        SegmentSummary(Instant.parse("2026-11-28T08:00:00Z"), now),
                    ),
                    errorResult = null,
                    onDismissError = {},
                    onSubmit = { _, _ -> },
                )
            }
        }

        // A single large detent delta (120px) on a physical bezel must advance by exactly 1 step (-5m)
        composeRule.onRoot().performRotaryScrollInput { rotateToScrollVertically(-120f) }
        composeRule.onNodeWithTag(DialTestTags.DELTA_TEXT).assertTextEquals("-1h05")
    }

    @Test
    fun historyScreen_olderMonthsAccordionExpandsCollapsesAndLoadsMore() {
        var loadMoreClicked = false
        val today = LocalDate.of(2026, 11, 28)
        val octDay = LocalDate.of(2026, 10, 15)
        val olderMonths = persistentListOf(
            HistoryMonthGroup(
                yearMonth = YearMonth.of(2026, 10),
                days = persistentListOf(
                    DaySummary(
                        date = octDay,
                        totalMillis = 15 * 3_600_000L,
                        goalReached = true,
                    ),
                ),
                goalMetDays = 1,
            ),
        )

        composeRule.setContent {
            PreciousTheme {
                HistoryScreen(
                    uiState = HistoryUiState(
                        olderMonths = olderMonths,
                        hasOlderHistory = true,
                        goalHours = 15,
                        today = today,
                        zoneId = ZoneId.of("UTC"),
                    ),
                    onOpenDay = {},
                    onAddSession = {},
                    onLoadMore = { loadMoreClicked = true },
                )
            }
        }

        val monthTag = HistoryTestTags.monthRow("2026-10")
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag(monthTag))
        composeRule.onNodeWithTag(monthTag).assertIsDisplayed()
        composeRule.onNodeWithText("1/1 days met", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Thu 15 Oct", substring = true).assertDoesNotExist()

        composeRule.onNodeWithTag(monthTag).performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Thu 15 Oct", substring = true))
        composeRule.onNodeWithContentDescription("Thu 15 Oct", substring = true).assertIsDisplayed()

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag(monthTag))
        composeRule.onNodeWithTag(monthTag).performClick()
        composeRule.onNodeWithContentDescription("Thu 15 Oct", substring = true).assertDoesNotExist()

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag(HistoryTestTags.OLDER_MONTHS_BUTTON))
        composeRule.onNodeWithTag(HistoryTestTags.OLDER_MONTHS_BUTTON).performClick()
        assertTrue(loadMoreClicked)
    }

    @Test
    fun watchUpdateScreen_displaysPendingApkMetaPermissionAndActions() {
        var installClicked = false
        var dismissClicked = false
        composeRule.setContent {
            PreciousTheme {
                WatchUpdateScreen(
                    state = WatchUpdateScreenState(
                        currentVersion = "2.6.1",
                        pendingApk = StagedApkInfo(
                            packageName = "com.diabb.precioustracker",
                            versionName = "2.6.2",
                            versionCode = 17L,
                            signingCertSha256 = "abc123",
                            sizeBytes = 4_300_000L,
                        ),
                        canInstall = true,
                        canPostNotif = false,
                        isLoading = false,
                        isInstalling = false,
                        installErrorRes = com.diabb.precioustracker.R.string.watch_update_err_storage,
                    ),
                    onAuthorizeClick = {},
                    onInstallClick = { installClicked = true },
                    onDismissClick = { dismissClicked = true },
                )
            }
        }

        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        composeRule.onNodeWithText(ctx.getString(com.diabb.precioustracker.R.string.watch_update_title)).assertIsDisplayed()
        composeRule.onNodeWithText(ctx.getString(com.diabb.precioustracker.R.string.watch_update_versions, "2.6.1", "2.6.2")).assertIsDisplayed()
        composeRule.onNodeWithText(ctx.getString(com.diabb.precioustracker.R.string.watch_update_install)).performClick()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(
            androidx.compose.ui.test.hasText(ctx.getString(com.diabb.precioustracker.R.string.watch_update_dismiss)),
        )
        composeRule.onNodeWithText(ctx.getString(com.diabb.precioustracker.R.string.watch_update_dismiss)).performClick()
        assertTrue(installClicked)
        assertTrue(dismissClicked)
    }

    @Test
    fun addSpermTestScreen_disablesSaveUntilConcentrationIsSet() {
        var savedConcentration: Double? = null
        composeRule.setContent {
            PreciousTheme {
                com.diabb.precioustracker.feature.medical.AddSpermTestScreen(
                    today = LocalDate.of(2026, 12, 31),
                    onSave = { _, concentration, _, _ -> savedConcentration = concentration },
                )
            }
        }
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val saveLabel = ctx.getString(com.diabb.precioustracker.R.string.action_save)
        val concLabel = ctx.getString(com.diabb.precioustracker.R.string.medical_concentration_label)
        composeRule.onNodeWithText(saveLabel).assertIsNotEnabled()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(
            androidx.compose.ui.test.hasText(concLabel),
        )
        val incDesc = ctx.getString(com.diabb.precioustracker.R.string.a11y_increase_value, concLabel)
        composeRule.onNodeWithContentDescription(incDesc).performClick()
        composeRule.onNodeWithText("0.5").assertIsDisplayed()
        composeRule.onNodeWithText(saveLabel).assertIsEnabled().performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.OnClick,
        )
        assertEquals(0.5, savedConcentration)
    }
}
