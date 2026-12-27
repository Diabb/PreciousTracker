package com.diabb.precioustracker.mobile.feature.history

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.MobileContentMaxWidth
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.common.commandMessageRes
import com.diabb.precioustracker.shared.domain.HistoryWindowStats
import com.diabb.precioustracker.shared.domain.SnapshotDayBarPoint
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private enum class HistorySection(val labelRes: Int) {
    SUMMARY(R.string.history_tab_summary),
    TRENDS(R.string.history_tab_trends),
    PROFILE(R.string.history_tab_profile),
}

@Composable
fun HistoryRoute(
    onOpenDay: (Long) -> Unit,
    onAddSession: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val latestIsCompanion by rememberUpdatedState(state.isCompanionMode)

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.refresh()
    }

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status, latestIsCompanion)))
        }
    }

    HistoryScreen(
        state = state,
        onSelectWindow = viewModel::setWindowDays,
        onOpenDay = onOpenDay,
        onAddSession = onAddSession,
    )
}

@Composable
fun HistoryScreen(state: HistoryUiState, onSelectWindow: (Int) -> Unit, onOpenDay: (Long) -> Unit, onAddSession: () -> Unit, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val datePattern = stringResource(R.string.history_date_pattern)
    val dateFormatter = remember(datePattern, locale) { DateTimeFormatter.ofPattern(datePattern, locale) }
    val today = state.today
    val summaryByDate = remember(state.dailySummaries) { state.dailySummaries.associateBy { it.date } }
    var selectedSection by rememberSaveable { mutableStateOf(HistorySection.SUMMARY) }
    var selectedEpochDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val selectedDate = remember(selectedEpochDay) { LocalDate.ofEpochDay(selectedEpochDay) }
    var displayedMonthRaw by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val displayedMonth = remember(displayedMonthRaw) { YearMonth.parse(displayedMonthRaw) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = MobileContentMaxWidth)
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "history_header", contentType = "header") {
                HistoryHeaderRow(
                    windowDays = state.windowDays,
                    showWindowChips = selectedSection != HistorySection.TRENDS,
                    onSelectWindow = onSelectWindow,
                )
            }
            item(key = "history_segments", contentType = "segments") {
                HistorySectionTabs(
                    selected = selectedSection,
                    onSelect = { selectedSection = it },
                )
            }
            when (selectedSection) {
                HistorySection.SUMMARY -> {
                    item(key = "history_chart", contentType = "chart") {
                        HistoryBarChartCard(
                            bars = state.bars,
                            dailySummaries = state.dailySummaries,
                            goalHours = state.goalHours,
                            stats = state.stats,
                            onBarClick = onOpenDay,
                        )
                    }
                    item(key = "history_stats", contentType = "stats") {
                        HistoryStatsGrid(stats = state.stats, goalHours = state.goalHours, dateFormatter = dateFormatter)
                    }
                    if (state.dailySummaries.isEmpty()) {
                        item(key = "history_empty", contentType = "empty") {
                            HistoryEmptyHint()
                        }
                    } else {
                        item(key = "history_calendar", contentType = "calendar") {
                            HistoryCalendarCard(
                                displayedMonth = displayedMonth,
                                today = today,
                                selectedDate = selectedDate,
                                dateFormatter = dateFormatter,
                                summaryByDate = summaryByDate,
                                onPrevMonth = { displayedMonthRaw = displayedMonth.minusMonths(1).toString() },
                                onNextMonth = {
                                    if (displayedMonth.isBefore(YearMonth.from(today))) {
                                        displayedMonthRaw = displayedMonth.plusMonths(1).toString()
                                    }
                                },
                                onSelectDate = { date ->
                                    if (selectedDate == date) {
                                        onOpenDay(date.toEpochDay())
                                    } else {
                                        selectedEpochDay = date.toEpochDay()
                                    }
                                },
                                onOpenDay = { date -> onOpenDay(date.toEpochDay()) },
                            )
                        }
                    }
                }
                HistorySection.TRENDS -> {
                    if (state.monthlyComparison.isNotEmpty()) {
                        item(key = "history_monthly", contentType = "monthly_comparison") {
                            MonthlyComparisonCard(months = state.monthlyComparison)
                        }
                    } else {
                        item(key = "history_trends_empty", contentType = "empty") {
                            HistoryEmptyHint()
                        }
                    }
                }
                HistorySection.PROFILE -> {
                    val wearProfile = state.wearProfile
                    if (wearProfile != null) {
                        item(key = "history_profile", contentType = "wear_profile") {
                            WearProfileCard(profile = wearProfile)
                        }
                    } else {
                        item(key = "history_profile_empty", contentType = "empty") {
                            HistoryEmptyHint()
                        }
                    }
                }
            }
        }
        if (state.isConnected && !state.isBusy) {
            FloatingActionButton(
                onClick = onAddSession,
                containerColor = PreciousMobileColors.Primary,
                contentColor = PreciousMobileColors.OnPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.action_add_session))
            }
        }
    }
}

@Composable
private fun HistoryEmptyHint() {
    Text(
        text = stringResource(R.string.history_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = PreciousMobileColors.OnSurfaceMuted,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
    )
}

@Composable
private fun HistorySectionTabs(selected: HistorySection, onSelect: (HistorySection) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
        color = PreciousMobileColors.SurfaceHigh,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            HistorySection.entries.forEach { section ->
                val isSelected = section == selected
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) PreciousMobileColors.AmberContainer else Color.Transparent,
                    animationSpec = tween(durationMillis = 160),
                    label = "historySegmentBg",
                )
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) PreciousMobileColors.Primary else PreciousMobileColors.OnSurfaceMuted,
                    animationSpec = tween(durationMillis = 160),
                    label = "historySegmentText",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(bgColor)
                        .selectable(
                            selected = isSelected,
                            onClick = { onSelect(section) },
                            role = Role.Tab,
                        )
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(section.labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryHeaderRow(windowDays: Int, showWindowChips: Boolean, onSelectWindow: (Int) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_history),
                contentDescription = null,
                tint = PreciousMobileColors.Primary,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = stringResource(R.string.nav_history),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = PreciousMobileColors.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showWindowChips) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RangeChip(
                    label = stringResource(R.string.history_range_7d),
                    selected = windowDays == HistoryViewModel.WINDOW_7_DAYS,
                    onClick = { onSelectWindow(HistoryViewModel.WINDOW_7_DAYS) },
                )
                RangeChip(
                    label = stringResource(R.string.history_range_30d),
                    selected = windowDays == HistoryViewModel.WINDOW_30_DAYS,
                    onClick = { onSelectWindow(HistoryViewModel.WINDOW_30_DAYS) },
                )
                RangeChip(
                    label = stringResource(R.string.history_range_90d),
                    selected = windowDays == HistoryViewModel.WINDOW_90_DAYS,
                    onClick = { onSelectWindow(HistoryViewModel.WINDOW_90_DAYS) },
                )
            }
        }
    }
}

@Composable
private fun RangeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        label = { Text(label, maxLines = 1, softWrap = false) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = PreciousMobileColors.AmberContainer,
            selectedLabelColor = PreciousMobileColors.Primary,
            containerColor = PreciousMobileColors.Surface,
            labelColor = PreciousMobileColors.OnSurfaceMuted,
        ),
        border = null,
    )
}

@Preview
@Composable
private fun HistoryScreenPreview() {
    val today = LocalDate.of(2026, 12, 20)
    PreciousMobileTheme {
        HistoryScreen(
            state = HistoryUiState(
                windowDays = 7,
                bars = persistentListOf(
                    SnapshotDayBarPoint(today.minusDays(2), 1f, true, false),
                    SnapshotDayBarPoint(today.minusDays(1), 0.7f, false, false),
                    SnapshotDayBarPoint(today, 0.9f, false, true),
                ),
                stats = HistoryWindowStats(
                    streakDays = 2,
                    averageDailyMillis = 12L * 3_600_000L,
                    goalMetDays = 4,
                    totalDays = 7,
                    bestStreakDays = 5,
                    totalWornMillis = 84L * 3_600_000L,
                    activeDays = 7,
                    averageActiveDayMillis = 12L * 3_600_000L,
                    successRatePercent = 57,
                ),
                isConnected = true,
            ),
            onSelectWindow = {},
            onOpenDay = {},
            onAddSession = {},
        )
    }
}
