package com.diabb.precioustracker.feature.history

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.CompactButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.DayBarPoint
import com.diabb.precioustracker.core.domain.DaySummary
import com.diabb.precioustracker.core.domain.SegmentSummary
import com.diabb.precioustracker.core.domain.SessionSummary
import com.diabb.precioustracker.core.domain.WearEngine
import com.diabb.precioustracker.feature.HistoryTestTags
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HistoryRoute(onOpenDay: (LocalDate) -> Unit, onAddSession: () -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.onAction(HistoryAction.Refresh)
    }
    HistoryScreen(
        uiState = uiState,
        onOpenDay = onOpenDay,
        onAddSession = onAddSession,
        onLoadMore = { viewModel.onAction(HistoryAction.LoadMore) },
    )
}

@Composable
fun HistoryScreen(
    uiState: HistoryUiState,
    onOpenDay: (LocalDate) -> Unit,
    onAddSession: () -> Unit,
    modifier: Modifier = Modifier,
    onLoadMore: () -> Unit = {},
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val locale = LocalConfiguration.current.locales[0]
    val datePattern = stringResource(R.string.history_date_pattern)
    val dateFormatter = remember(datePattern, locale) { DateTimeFormatter.ofPattern(datePattern, locale) }
    val monthFormatter = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    val todayLabel = stringResource(R.string.history_today)
    val yesterdayLabel = stringResource(R.string.history_yesterday)
    var expandedMonthKey by rememberSaveable { mutableStateOf<String?>(null) }
    val isCompletelyEmpty = uiState.days.isEmpty() && uiState.olderMonths.isEmpty() && !uiState.hasOlderHistory

    ScreenScaffold(
        scrollState = columnState,
        modifier = modifier,
        scrollIndicator = {
            if (!LocalScrollCaptureInProgress.current) {
                ScrollIndicator(state = columnState)
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = contentPadding,
        ) {
            item(key = "history_header", contentType = "header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(R.string.history_title),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            item(key = "history_add_session", contentType = "action") {
                CompactButton(
                    onClick = onAddSession,
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = null,
                            modifier = Modifier.size(CompactButtonDefaults.ExtraSmallIconSize),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.history_add_session),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .testTag(HistoryTestTags.ADD_BUTTON)
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(CompactButtonDefaults.minimumVerticalListContentPadding),
                )
            }

            if (uiState.streak > 0) {
                item(key = "history_streak", contentType = "streak") {
                    StreakBadge(
                        streak = uiState.streak,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(HistoryTestTags.STREAK_ROW),
                    )
                }
            }

            if (uiState.last7Days.isNotEmpty()) {
                item(key = "history_chart", contentType = "chart") {
                    WeeklyBarsChart(
                        points = uiState.last7Days,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                    )
                }
            }

            if (isCompletelyEmpty) {
                item(key = "history_empty", contentType = "empty") {
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 12.dp)
                            .testTag(HistoryTestTags.EMPTY_TEXT),
                    )
                }
            } else {
                if (uiState.days.isNotEmpty()) {
                    recentDaysSection(
                        days = uiState.days,
                        today = uiState.today,
                        goalHours = uiState.goalHours,
                        dateFormatter = dateFormatter,
                        todayLabel = todayLabel,
                        yesterdayLabel = yesterdayLabel,
                        transformationSpec = transformationSpec,
                        onOpenDay = onOpenDay,
                    )
                }
                if (uiState.olderMonths.isNotEmpty() || uiState.hasOlderHistory) {
                    olderMonthsSection(
                        months = uiState.olderMonths,
                        expandedMonthKey = expandedMonthKey,
                        hasOlderHistory = uiState.hasOlderHistory,
                        goalHours = uiState.goalHours,
                        formatConfig = OlderMonthsFormatConfig(locale, monthFormatter, dateFormatter),
                        transformationSpec = transformationSpec,
                        onToggleMonth = { key -> expandedMonthKey = if (expandedMonthKey == key) null else key },
                        onOpenDay = onOpenDay,
                        onLoadMore = onLoadMore,
                    )
                }
            }
        }
    }
}

private data class OlderMonthsFormatConfig(val locale: Locale, val monthFormatter: DateTimeFormatter, val dateFormatter: DateTimeFormatter)

private fun TransformingLazyColumnScope.recentDaysSection(
    days: ImmutableList<DaySummary>,
    today: LocalDate,
    goalHours: Int,
    dateFormatter: DateTimeFormatter,
    todayLabel: String,
    yesterdayLabel: String,
    transformationSpec: TransformationSpec,
    onOpenDay: (LocalDate) -> Unit,
) {
    val goalMillis = goalHours.coerceAtLeast(1) * WearEngine.MILLIS_PER_HOUR.toFloat()
    item(key = "history_recent_header", contentType = "subheader") {
        ListHeader(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .transformedHeight(this, transformationSpec),
            contentColor = ListHeaderDefaults.subHeaderContentColor,
            contentPadding = ListHeaderDefaults.SubHeaderContentPadding,
            transformation = SurfaceTransformation(transformationSpec),
        ) {
            Text(
                text = stringResource(R.string.history_section_recent),
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
    items(
        items = days,
        key = { it.date.toEpochDay() },
        contentType = { "day_row" },
    ) { day ->
        val dateLabel = when (day.date) {
            today -> todayLabel
            today.minusDays(1) -> yesterdayLabel
            else -> day.date.format(dateFormatter)
        }
        DaySummaryRow(
            day = day,
            progress = (day.totalMillis / goalMillis).coerceIn(0f, 1f),
            dateLabel = dateLabel,
            onClick = { onOpenDay(day.date) },
            transformation = SurfaceTransformation(transformationSpec),
            modifier = Modifier
                .fillMaxWidth()
                .transformedHeight(this, transformationSpec)
                .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
        )
    }
}

private fun TransformingLazyColumnScope.olderMonthsSection(
    months: ImmutableList<HistoryMonthGroup>,
    expandedMonthKey: String?,
    hasOlderHistory: Boolean,
    goalHours: Int,
    formatConfig: OlderMonthsFormatConfig,
    transformationSpec: TransformationSpec,
    onToggleMonth: (String) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onLoadMore: () -> Unit,
) {
    val goalMillis = goalHours.coerceAtLeast(1) * WearEngine.MILLIS_PER_HOUR.toFloat()
    val dateFormatter = formatConfig.dateFormatter
    item(key = "history_months_header", contentType = "subheader") {
        ListHeader(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .transformedHeight(this, transformationSpec),
            contentColor = ListHeaderDefaults.subHeaderContentColor,
            contentPadding = ListHeaderDefaults.SubHeaderContentPadding,
            transformation = SurfaceTransformation(transformationSpec),
        ) {
            Text(
                text = stringResource(R.string.history_section_months),
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
    months.forEach { group ->
        val monthKey = group.yearMonth.toString()
        val isExpanded = expandedMonthKey == monthKey
        val rawTitle = formatConfig.monthFormatter.format(group.yearMonth.atDay(1))
        val monthTitle = rawTitle.replaceFirstChar { if (it.isLowerCase()) it.titlecase(formatConfig.locale) else it.toString() }
        item(key = "month_$monthKey", contentType = "month_row") {
            MonthSummaryRow(
                monthTitle = monthTitle,
                goalMetDays = group.goalMetDays,
                totalDays = group.days.size,
                isExpanded = isExpanded,
                onClick = { onToggleMonth(monthKey) },
                transformation = SurfaceTransformation(transformationSpec),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(HistoryTestTags.monthRow(monthKey))
                    .transformedHeight(this, transformationSpec)
                    .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
            )
        }
        if (isExpanded) {
            items(
                items = group.days,
                key = { it.date.toEpochDay() },
                contentType = { "day_row" },
            ) { day ->
                DaySummaryRow(
                    day = day,
                    progress = (day.totalMillis / goalMillis).coerceIn(0f, 1f),
                    dateLabel = day.date.format(dateFormatter),
                    onClick = { onOpenDay(day.date) },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                )
            }
        }
    }
    if (hasOlderHistory) {
        item(key = "history_show_more", contentType = "action") {
            HistoryShowMoreButton(
                onClick = onLoadMore,
                transformation = SurfaceTransformation(transformationSpec),
                modifier = Modifier
                    .testTag(HistoryTestTags.OLDER_MONTHS_BUTTON)
                    .transformedHeight(this, transformationSpec)
                    .minimumVerticalContentPadding(CompactButtonDefaults.minimumVerticalListContentPadding),
            )
        }
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
private fun HistoryScreenPreview() {
    val today = LocalDate.of(2026, 11, 28)
    val points = persistentListOf(
        DayBarPoint(date = today.minusDays(6), progress = 1.0f, goalReached = true, isToday = false),
        DayBarPoint(date = today.minusDays(5), progress = 0.72f, goalReached = false, isToday = false),
        DayBarPoint(date = today.minusDays(4), progress = 1.0f, goalReached = true, isToday = false),
        DayBarPoint(date = today.minusDays(3), progress = 1.0f, goalReached = true, isToday = false),
        DayBarPoint(date = today.minusDays(2), progress = 0.95f, goalReached = false, isToday = false),
        DayBarPoint(date = today.minusDays(1), progress = 1.0f, goalReached = true, isToday = false),
        DayBarPoint(date = today, progress = 0.58f, goalReached = false, isToday = true),
    )
    val days = persistentListOf(
        DaySummary(
            date = today,
            totalMillis = (8 * 60 + 42) * 60_000L,
            goalReached = false,
            sessions = persistentListOf(
                SessionSummary(
                    sessionId = 1L,
                    totalMillis = (8 * 60 + 42) * 60_000L,
                    isManual = false,
                    segments = persistentListOf(
                        SegmentSummary(Instant.parse("2026-11-28T07:00:00Z"), Instant.parse("2026-11-28T15:42:00Z")),
                    ),
                ),
            ),
        ),
        DaySummary(
            date = today.minusDays(1),
            totalMillis = (15 * 60 + 18) * 60_000L,
            goalReached = true,
        ),
    )
    PreciousTheme {
        HistoryScreen(
            uiState = HistoryUiState(
                days = days,
                last7Days = points,
                streak = 4,
                goalHours = 15,
                today = today,
                zoneId = ZoneId.of("UTC"),
            ),
            onOpenDay = {},
            onAddSession = {},
        )
    }
}
