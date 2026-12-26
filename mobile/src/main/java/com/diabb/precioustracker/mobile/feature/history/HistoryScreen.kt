package com.diabb.precioustracker.mobile.feature.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.MobileContentMaxWidth
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.HistoryWindowStats
import com.diabb.precioustracker.shared.domain.SnapshotDayBarPoint
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.protocol.CommandStatus
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

private const val SUCCESS_HIGHLIGHT_PERCENT = 80
private const val DAYS_PER_WEEK = 7
private const val CALENDAR_EMPTY_CELL_ALPHA = 0.45f
private const val GOAL_HEADROOM_FACTOR = 1.25f
private const val CHART_BAR_CORNER_RADIUS_PX = 8f
private const val CHART_MIN_BAR_SIZE_PX = 3f
private const val CHART_BAR_WIDTH_RATIO_7D = 0.48f
private const val CHART_BAR_WIDTH_RATIO_30D = 0.70f
private const val CHART_DASH_ON_PX = 10f
private const val CHART_DASH_OFF_PX = 8f
private const val CHART_GOAL_STROKE_PX = 2f
private const val CHART_TRACK_ALPHA = 0.30f
private const val CHART_INCOMPLETE_BAR_ALPHA = 0.72f
private const val CHART_DIMMED_BAR_ALPHA = 0.35f
private const val CHART_GOAL_LINE_ALPHA = 0.45f
private const val CHART_GOAL_LABEL_GAP_DP = 8f
private const val CHART_MAX_TAPPABLE_BARS = 7
private const val CHART_DAY_NUMBER_MUTED_ALPHA = 0.72f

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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "history_header", contentType = "header") {
                HistoryHeaderRow(
                    windowDays = state.windowDays,
                    onSelectWindow = onSelectWindow,
                )
            }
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
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PreciousMobileColors.OnSurfaceMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    )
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
        if (state.isConnected && !state.isBusy) {
            FloatingActionButton(
                onClick = onAddSession,
                containerColor = PreciousMobileColors.Primary,
                contentColor = PreciousMobileColors.OnPrimary,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.action_add_session))
            }
        }
    }
}

@Composable
private fun HistoryHeaderRow(windowDays: Int, onSelectWindow: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
        }
    }
}

@Composable
private fun RangeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, softWrap = false) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = PreciousMobileColors.AmberContainer,
            selectedLabelColor = PreciousMobileColors.Primary,
            containerColor = PreciousMobileColors.Surface,
            labelColor = PreciousMobileColors.OnSurfaceMuted,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = PreciousMobileColors.HairlineBronze,
            selectedBorderColor = PreciousMobileColors.Primary,
        ),
    )
}

@Composable
private fun HistoryBarChartCard(
    bars: ImmutableList<SnapshotDayBarPoint>,
    dailySummaries: ImmutableList<SnapshotDaySummary>,
    goalHours: Int,
    stats: HistoryWindowStats,
    onBarClick: (Long) -> Unit,
) {
    val shortDatePattern = stringResource(R.string.history_short_date_pattern)
    val locale = LocalConfiguration.current.locales[0]
    val shortDate = remember(shortDatePattern, locale) { DateTimeFormatter.ofPattern(shortDatePattern, locale) }
    val millisByDate = remember(dailySummaries) { dailySummaries.associate { it.date to it.totalMillis } }
    val safeGoalHours = goalHours.coerceAtLeast(1).toFloat()
    val maxBarHours = remember(bars, millisByDate) {
        bars.maxOfOrNull { (millisByDate[it.date] ?: 0L).toFloat() / DomainConstants.MILLIS_PER_HOUR } ?: 0f
    }
    val scaleHours = maxOf(safeGoalHours * GOAL_HEADROOM_FACTOR, maxBarHours, 1f)
    val chartDescription = stringResource(
        R.string.history_chart_a11y,
        stats.goalMetDays,
        bars.size,
        DurationFormat.formatCompact(stats.totalWornMillis),
    )
    val isTappable = bars.size <= CHART_MAX_TAPPABLE_BARS
    var selectedDate by remember(bars) { mutableStateOf<LocalDate?>(null) }
    val textMeasurer = rememberTextMeasurer()
    val goalLabelStyle = MaterialTheme.typography.labelSmall.copy(
        fontFeatureSettings = "tnum",
        color = PreciousMobileColors.OnSurfaceMuted,
    )
    val goalLabelResult = remember(goalHours, goalLabelStyle) {
        textMeasurer.measure("${goalHours}h", style = goalLabelStyle)
    }
    val density = LocalDensity.current
    val rightGutterDp = with(density) { goalLabelResult.size.width.toDp() } + CHART_GOAL_LABEL_GAP_DP.dp

    PreciousCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.tracker_goal_label, goalHours),
                style = MaterialTheme.typography.labelMedium,
                color = PreciousMobileColors.OnSurfaceMuted,
            )
            val totalCompact = DurationFormat.formatCompact(stats.totalWornMillis)
            val avgCompact = DurationFormat.formatCompact(stats.averageDailyMillis)
            Text(
                text = "$totalCompact · ${stringResource(R.string.history_chart_avg_suffix, avgCompact)}",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = PreciousMobileColors.OnSurface,
            )
        }
        HistoryBarsCanvas(
            bars = bars,
            millisByDate = millisByDate,
            selectedDate = selectedDate,
            safeGoalHours = safeGoalHours,
            scaleHours = scaleHours,
            goalLabelResult = goalLabelResult,
            chartDescription = chartDescription,
            isTappable = isTappable,
            onBarTap = { tapped ->
                if (selectedDate == tapped) onBarClick(tapped.toEpochDay()) else selectedDate = tapped
            },
        )
        ChartXAxisRow(
            bars = bars,
            selectedDate = selectedDate,
            shortDate = shortDate,
            locale = locale,
            modifier = Modifier.padding(end = rightGutterDp),
        )
        val activeSelected = selectedDate
        AnimatedVisibility(visible = isTappable && activeSelected != null) {
            if (activeSelected != null) {
                SelectedBarBanner(
                    date = activeSelected,
                    wornMillis = millisByDate[activeSelected] ?: 0L,
                    shortDate = shortDate,
                    onOpen = { onBarClick(activeSelected.toEpochDay()) },
                )
            }
        }
    }
}

@Composable
private fun HistoryBarsCanvas(
    bars: ImmutableList<SnapshotDayBarPoint>,
    millisByDate: Map<LocalDate, Long>,
    selectedDate: LocalDate?,
    safeGoalHours: Float,
    scaleHours: Float,
    goalLabelResult: TextLayoutResult,
    chartDescription: String,
    isTappable: Boolean,
    onBarTap: (LocalDate) -> Unit,
) {
    val tapModifier = if (isTappable) {
        Modifier.pointerInput(bars, goalLabelResult) {
            val gutterPx = goalLabelResult.size.width + CHART_GOAL_LABEL_GAP_DP.dp.toPx()
            detectTapGestures { offset ->
                val plotWidth = (size.width - gutterPx).coerceAtLeast(1f)
                if (bars.isEmpty() || offset.x > plotWidth) return@detectTapGestures
                val index = ((offset.x / plotWidth) * bars.size).toInt().coerceIn(0, bars.lastIndex)
                onBarTap(bars[index].date)
            }
        }
    } else {
        Modifier
    }
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .semantics { contentDescription = chartDescription }
            .then(tapModifier)
            .drawWithCache {
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(CHART_DASH_ON_PX, CHART_DASH_OFF_PX))
                val labelGapPx = CHART_GOAL_LABEL_GAP_DP.dp.toPx()
                val gutterPx = goalLabelResult.size.width + labelGapPx
                onDrawBehind {
                    if (bars.isEmpty()) return@onDrawBehind
                    val plotWidth = (size.width - gutterPx).coerceAtLeast(1f)
                    val plotBottom = size.height
                    val goalY = plotBottom * (1f - safeGoalHours / scaleHours)
                    // Draw goal line behind bars with its label isolated in the reserved right gutter.
                    drawGoalLineWithLabel(
                        goalY = goalY,
                        plotWidth = plotWidth,
                        plotBottom = plotBottom,
                        labelGapPx = labelGapPx,
                        goalLabelResult = goalLabelResult,
                        dashEffect = dashEffect,
                    )
                    val slotWidth = plotWidth / bars.size
                    val widthRatio = if (bars.size <= CHART_MAX_TAPPABLE_BARS) CHART_BAR_WIDTH_RATIO_7D else CHART_BAR_WIDTH_RATIO_30D
                    val barWidth = (slotWidth * widthRatio).coerceAtLeast(CHART_MIN_BAR_SIZE_PX)
                    bars.forEachIndexed { index, point ->
                        val x = index * slotWidth + (slotWidth - barWidth) / 2f
                        val isDimmed = selectedDate != null && selectedDate != point.date
                        drawBarSlot(
                            point = point,
                            hours = (millisByDate[point.date] ?: 0L).toFloat() / DomainConstants.MILLIS_PER_HOUR,
                            scaleHours = scaleHours,
                            x = x,
                            barWidth = barWidth,
                            plotBottom = plotBottom,
                            isDimmed = isDimmed,
                        )
                    }
                }
            },
    )
}

private fun DrawScope.drawBarSlot(
    point: SnapshotDayBarPoint,
    hours: Float,
    scaleHours: Float,
    x: Float,
    barWidth: Float,
    plotBottom: Float,
    isDimmed: Boolean,
) {
    val radius = CornerRadius(CHART_BAR_CORNER_RADIUS_PX, CHART_BAR_CORNER_RADIUS_PX)
    drawRoundRect(
        color = PreciousMobileColors.Track.copy(alpha = CHART_TRACK_ALPHA),
        topLeft = Offset(x, 0f),
        size = Size(barWidth, plotBottom),
        cornerRadius = radius,
    )
    if (hours > 0f) {
        val barHeight = (plotBottom * (hours / scaleHours)).coerceIn(CHART_MIN_BAR_SIZE_PX, plotBottom)
        val baseColor = when {
            point.goalReached -> PreciousMobileColors.Success
            point.isToday -> PreciousMobileColors.Primary
            else -> PreciousMobileColors.Error.copy(alpha = CHART_INCOMPLETE_BAR_ALPHA)
        }
        val color = if (isDimmed) baseColor.copy(alpha = baseColor.alpha * CHART_DIMMED_BAR_ALPHA) else baseColor
        drawRoundRect(
            color = color,
            topLeft = Offset(x, plotBottom - barHeight),
            size = Size(barWidth, barHeight),
            cornerRadius = radius,
        )
    }
}

private fun DrawScope.drawGoalLineWithLabel(
    goalY: Float,
    plotWidth: Float,
    plotBottom: Float,
    labelGapPx: Float,
    goalLabelResult: TextLayoutResult,
    dashEffect: PathEffect,
) {
    drawLine(
        color = PreciousMobileColors.OnSurfaceMuted.copy(alpha = CHART_GOAL_LINE_ALPHA),
        start = Offset(0f, goalY),
        end = Offset(plotWidth, goalY),
        strokeWidth = CHART_GOAL_STROKE_PX,
        pathEffect = dashEffect,
    )
    val labelH = goalLabelResult.size.height.toFloat()
    val labelTop = (goalY - labelH / 2f).coerceIn(0f, (plotBottom - labelH).coerceAtLeast(0f))
    drawText(
        textLayoutResult = goalLabelResult,
        topLeft = Offset(plotWidth + labelGapPx, labelTop),
    )
}

@Composable
private fun ChartXAxisRow(
    bars: ImmutableList<SnapshotDayBarPoint>,
    selectedDate: LocalDate?,
    shortDate: DateTimeFormatter,
    locale: Locale,
    modifier: Modifier = Modifier,
) {
    if (bars.size in 2..CHART_MAX_TAPPABLE_BARS) {
        Row(modifier = modifier.fillMaxWidth()) {
            bars.forEach { point ->
                val dayChar = point.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale).uppercase(locale)
                val labelColor = when {
                    selectedDate == point.date -> PreciousMobileColors.OnSurface
                    point.isToday -> PreciousMobileColors.Primary
                    else -> PreciousMobileColors.OnSurfaceMuted
                }
                val isHighlighted = point.isToday || selectedDate == point.date
                val fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Normal
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = dayChar,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = fontWeight,
                        color = labelColor,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = point.date.dayOfMonth.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = fontWeight,
                        color = labelColor.copy(alpha = if (isHighlighted) 1f else CHART_DAY_NUMBER_MUTED_ALPHA),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    } else if (bars.size > CHART_MAX_TAPPABLE_BARS) {
        Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(shortDate.format(bars.first().date), style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
            Text(shortDate.format(bars[bars.size / 2].date), style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
            Text(shortDate.format(bars.last().date), style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.Primary)
        }
    }
}

@Composable
private fun SelectedBarBanner(date: LocalDate, wornMillis: Long, shortDate: DateTimeFormatter, onOpen: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen),
        shape = RoundedCornerShape(10.dp),
        color = PreciousMobileColors.SurfaceElevated,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${shortDate.format(date)} · ${DurationFormat.formatCompact(wornMillis)}",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = PreciousMobileColors.OnSurface,
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = stringResource(R.string.history_day_detail_title),
                tint = PreciousMobileColors.Primary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun HistoryStatsGrid(stats: HistoryWindowStats, goalHours: Int, dateFormatter: DateTimeFormatter) {
    val rateColor = if (stats.successRatePercent >= SUCCESS_HIGHLIGHT_PERCENT) {
        PreciousMobileColors.Success
    } else {
        PreciousMobileColors.Primary
    }
    val deltaColor = when {
        stats.evaluatedDays == 0 -> PreciousMobileColors.OnSurfaceMuted
        stats.averageDeltaMillis >= 0L -> PreciousMobileColors.Success
        else -> PreciousMobileColors.Error
    }
    val deltaValue = if (stats.evaluatedDays == 0) {
        "-"
    } else {
        val prefix = if (stats.averageDeltaMillis >= 0L) "+" else "-"
        "$prefix${DurationFormat.formatCompact(abs(stats.averageDeltaMillis))}"
    }
    val bestDaySub = stats.bestDayEpochDay?.let { dateFormatter.format(LocalDate.ofEpochDay(it)) } ?: "-"

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(
                label = stringResource(R.string.tracker_streak_label),
                value = pluralStringResource(R.plurals.days_count, stats.streakDays, stats.streakDays),
                valueColor = PreciousMobileColors.OnSurface,
                subtitle = stringResource(R.string.history_best_streak, stats.bestStreakDays),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            StatCard(
                label = stringResource(R.string.history_success_rate_label),
                value = "${stats.successRatePercent}%",
                valueColor = rateColor,
                subtitle = "${stats.goalMetDays}/${stats.evaluatedDays}",
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(
                label = stringResource(R.string.history_avg_active_label),
                value = DurationFormat.formatCompact(stats.averageActiveDayMillis),
                valueColor = PreciousMobileColors.OnSurface,
                subtitle = stringResource(R.string.history_avg_active_sub, stats.activeDays, stats.totalDays),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            StatCard(
                label = stringResource(R.string.history_avg_delta_label),
                value = deltaValue,
                valueColor = deltaColor,
                subtitle = stringResource(R.string.history_avg_delta_sub, goalHours),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(
                label = stringResource(R.string.history_best_day_label),
                value = if (stats.bestDayMillis > 0L) DurationFormat.formatCompact(stats.bestDayMillis) else "-",
                valueColor = PreciousMobileColors.Primary,
                subtitle = bestDaySub,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            StatCard(
                label = stringResource(R.string.history_all_time_label),
                value = DurationFormat.formatCompact(stats.allTimeTotalMillis),
                valueColor = PreciousMobileColors.OnSurface,
                subtitle = pluralStringResource(R.plurals.history_tracked_days, stats.allTimeDaysCount, stats.allTimeDaysCount),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun HistoryCalendarCard(
    displayedMonth: YearMonth,
    today: LocalDate,
    selectedDate: LocalDate,
    dateFormatter: DateTimeFormatter,
    summaryByDate: Map<LocalDate, SnapshotDaySummary>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val monthTitle = remember(displayedMonth, locale) {
        val raw = DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(displayedMonth.atDay(1))
        raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }
    val canGoNext = displayedMonth.isBefore(YearMonth.from(today))
    val firstDay = displayedMonth.atDay(1)
    val leadingEmpty = firstDay.dayOfWeek.value - 1
    val daysInMonth = displayedMonth.lengthOfMonth()
    val totalSlots = leadingEmpty + daysInMonth
    val weeks = (totalSlots + DAYS_PER_WEEK - 1) / DAYS_PER_WEEK

    PreciousCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = onPrevMonth, modifier = Modifier.size(48.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(R.string.history_calendar_prev),
                    tint = PreciousMobileColors.Primary,
                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = 180f },
                )
            }
            Text(text = monthTitle, style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.OnSurface)
            IconButton(onClick = onNextMonth, enabled = canGoNext, modifier = Modifier.size(48.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(R.string.history_calendar_next),
                    tint = if (canGoNext) PreciousMobileColors.Primary else PreciousMobileColors.OnSurfaceMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            DayOfWeek.entries.forEach { dayOfWeek ->
                Text(
                    text = dayOfWeek.getDisplayName(TextStyle.NARROW, locale).uppercase(locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = PreciousMobileColors.OnSurfaceMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (week in 0 until weeks) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (col in 0 until DAYS_PER_WEEK) {
                        val dayIndex = week * DAYS_PER_WEEK + col - leadingEmpty + 1
                        if (dayIndex in 1..daysInMonth) {
                            val date = displayedMonth.atDay(dayIndex)
                            CalendarDayCell(
                                date = date,
                                summary = summaryByDate[date],
                                dateFormatter = dateFormatter,
                                isToday = date == today,
                                isSelected = date == selectedDate,
                                isFuture = date.isAfter(today),
                                onClick = { onSelectDate(date) },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Box(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = PreciousMobileColors.HairlineBronze.copy(alpha = 0.35f))
        CalendarSelectedFooter(
            date = selectedDate,
            summary = summaryByDate[selectedDate],
            dateFormatter = dateFormatter,
            onOpen = { onOpenDay(selectedDate) },
        )
    }
}

@Composable
private fun CalendarSelectedFooter(date: LocalDate, summary: SnapshotDaySummary?, dateFormatter: DateTimeFormatter, onOpen: () -> Unit) {
    val label = if (summary != null) {
        val count = summary.sessions.size
        val sessionsLabel = pluralStringResource(R.plurals.sessions_count, count, count)
        "${dateFormatter.format(date)} · ${DurationFormat.formatCompact(summary.totalMillis)} · $sessionsLabel"
    } else {
        "${dateFormatter.format(date)} · ${DurationFormat.formatCompact(0L)}"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = PreciousMobileColors.OnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = stringResource(R.string.history_day_detail_title),
            tint = PreciousMobileColors.Primary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    summary: SnapshotDaySummary?,
    dateFormatter: DateTimeFormatter,
    isToday: Boolean,
    isSelected: Boolean,
    isFuture: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasWear = summary != null && summary.totalMillis > 0L
    val formattedDate = remember(date, dateFormatter) { dateFormatter.format(date) }
    val dayDescription = when {
        summary?.goalReached == true -> stringResource(
            R.string.history_calendar_day_goal_reached,
            formattedDate,
            DurationFormat.formatCompact(summary.totalMillis),
        )
        hasWear -> stringResource(
            R.string.history_calendar_day_worn,
            formattedDate,
            DurationFormat.formatCompact(summary.totalMillis),
        )
        else -> stringResource(R.string.history_calendar_day_empty, formattedDate)
    }
    val (bgColor, textColor) = when {
        summary?.goalReached == true -> PreciousMobileColors.SageContainer to PreciousMobileColors.Success
        isToday -> PreciousMobileColors.AmberContainer to PreciousMobileColors.Primary
        hasWear -> PreciousMobileColors.CrimsonContainer to PreciousMobileColors.Error
        else -> PreciousMobileColors.SurfaceElevated.copy(alpha = CALENDAR_EMPTY_CELL_ALPHA) to PreciousMobileColors.OnSurfaceMuted
    }
    val borderStroke = when {
        isSelected -> BorderStroke(1.5.dp, PreciousMobileColors.OnSurface)
        isToday -> BorderStroke(1.dp, PreciousMobileColors.Primary)
        else -> null
    }
    Surface(
        onClick = onClick,
        enabled = !isFuture,
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = borderStroke,
        modifier = modifier
            .height(48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = dayDescription
                selected = isSelected
            },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                color = if (isFuture) PreciousMobileColors.OnSurfaceMuted.copy(alpha = 0.35f) else textColor,
                modifier = Modifier.clearAndSetSemantics {},
            )
            if (hasWear) {
                Text(
                    text = DurationFormat.formatCompact(summary.totalMillis),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp, fontFeatureSettings = "tnum"),
                    color = textColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, valueColor: Color, subtitle: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = PreciousMobileColors.Surface,
        border = BorderStroke(1.dp, PreciousMobileColors.HairlineBronze),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = PreciousMobileColors.OnSurfaceMuted,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = valueColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = PreciousMobileColors.OnSurfaceMuted,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal fun commandMessageRes(status: CommandStatus, isCompanionMode: Boolean = true): Int = when (status) {
    CommandStatus.OK -> if (isCompanionMode) R.string.msg_command_ok else R.string.msg_command_ok_local
    CommandStatus.OVERLAP -> R.string.msg_command_overlap
    CommandStatus.NO_OVERLAP -> R.string.msg_command_no_overlap
    CommandStatus.INVALID_RANGE -> R.string.msg_command_invalid_range
    CommandStatus.FUTURE_END -> R.string.msg_command_future_end
    else -> R.string.msg_command_failed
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
