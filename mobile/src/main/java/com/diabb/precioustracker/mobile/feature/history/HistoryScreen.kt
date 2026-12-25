package com.diabb.precioustracker.mobile.feature.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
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
import kotlin.math.roundToInt

private const val SUCCESS_HIGHLIGHT_PERCENT = 80
private const val MAX_INCOMPLETE_PERCENT = 99
private const val DAYS_PER_WEEK = 7
private const val CALENDAR_EMPTY_CELL_ALPHA = 0.45f
private const val GOAL_HEADROOM_FACTOR = 1.25f
private const val CHART_DOT_BOTTOM_MARGIN_PX = 14f
private const val CHART_TODAY_DOT_RADIUS_PX = 4.5f
private const val CHART_BAR_CORNER_RADIUS_PX = 6f
private const val CHART_MIN_BAR_SIZE_PX = 3f
private const val CHART_BAR_WIDTH_RATIO = 0.62f
private const val CHART_DASH_ON_PX = 10f
private const val CHART_DASH_OFF_PX = 8f
private const val CHART_GOAL_STROKE_PX = 2f
private const val CHART_TODAY_BORDER_DP = 1.5f
private const val CHART_SELECTED_HIGHLIGHT_ALPHA = 0.16f
private const val CHART_SELECTED_BORDER_DP = 1.5f
private const val CHART_SELECTED_BORDER_ALPHA = 0.85f
private const val CHART_TODAY_FILL_ALPHA = 0.28f
private const val CHART_TRACK_ALPHA = 0.45f
private const val CHART_TODAY_TRACK_ALPHA = 0.85f
private const val CHART_GOAL_LINE_ALPHA = 0.75f
private const val CHART_MAX_TAPPABLE_BARS = 7
private const val GOAL_LABEL_HORIZONTAL_PADDING_PX = 6f
private const val GOAL_LABEL_VERTICAL_PADDING_PX = 2f
private const val GOAL_LABEL_BACKDROP_ALPHA = 0.88f

@Composable
fun HistoryRoute(
    onOpenDay: (Long) -> Unit,
    onAddSession: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current

    LaunchedEffect(viewModel, state.isCompanionMode) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status, state.isCompanionMode)))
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
    val datePattern = stringResource(R.string.history_date_pattern)
    val dateFormatter = remember(datePattern) { DateTimeFormatter.ofPattern(datePattern, Locale.getDefault()) }
    val today = remember { LocalDate.now() }
    val yesterday = remember(today) { today.minusDays(1) }
    val goalMillis = state.goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
    val summaryByDate = remember(state.dailySummaries) { state.dailySummaries.associateBy { it.date } }
    var selectedEpochDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val selectedDate = remember(selectedEpochDay) { LocalDate.ofEpochDay(selectedEpochDay) }
    var displayedMonthRaw by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val displayedMonth = remember(displayedMonthRaw) { YearMonth.parse(displayedMonthRaw) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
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
                        summaryByDate = summaryByDate,
                        onPrevMonth = { displayedMonthRaw = displayedMonth.minusMonths(1).toString() },
                        onNextMonth = {
                            if (displayedMonth.isBefore(YearMonth.from(today))) {
                                displayedMonthRaw = displayedMonth.plusMonths(1).toString()
                            }
                        },
                        onSelectDate = { date -> selectedEpochDay = date.toEpochDay() },
                    )
                }
                item(key = "history_selected_day", contentType = "day_row") {
                    val selectedSummary = summaryByDate[selectedDate]
                    if (selectedSummary != null) {
                        val relativeTag = when (selectedSummary.date) {
                            today -> stringResource(R.string.history_today)
                            yesterday -> stringResource(R.string.history_yesterday)
                            else -> null
                        }
                        DaySummaryRow(
                            summary = selectedSummary,
                            dateLabel = dateFormatter.format(selectedSummary.date),
                            relativeTag = relativeTag,
                            isToday = selectedSummary.date == today,
                            goalMillis = goalMillis,
                            onClick = { onOpenDay(selectedSummary.date.toEpochDay()) },
                        )
                    } else {
                        EmptySelectedDayCard(
                            dateLabel = dateFormatter.format(selectedDate),
                            onClick = { onOpenDay(selectedDate.toEpochDay()) },
                        )
                    }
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
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_history),
                contentDescription = null,
                tint = PreciousMobileColors.Primary,
                modifier = Modifier.size(22.dp),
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
    val shortDate = remember(shortDatePattern) { DateTimeFormatter.ofPattern(shortDatePattern, Locale.getDefault()) }
    val locale = remember { Locale.getDefault() }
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
        color = PreciousMobileColors.Success,
    )
    val goalLabelResult = remember(goalHours, goalLabelStyle) {
        textMeasurer.measure("${goalHours}h", style = goalLabelStyle)
    }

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
        ChartXAxisRow(bars = bars, selectedDate = selectedDate, shortDate = shortDate, locale = locale)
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
        Modifier.pointerInput(bars) {
            detectTapGestures { offset ->
                if (bars.isEmpty() || size.width <= 0) return@detectTapGestures
                val index = ((offset.x / size.width) * bars.size).toInt().coerceIn(0, bars.lastIndex)
                onBarTap(bars[index].date)
            }
        }
    } else {
        Modifier
    }
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp)
            .semantics { contentDescription = chartDescription }
            .then(tapModifier)
            .drawWithCache {
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(CHART_DASH_ON_PX, CHART_DASH_OFF_PX))
                onDrawBehind {
                    if (bars.isEmpty()) return@onDrawBehind
                    val slotWidth = size.width / bars.size
                    val barWidth = (slotWidth * CHART_BAR_WIDTH_RATIO).coerceAtLeast(CHART_MIN_BAR_SIZE_PX)
                    val plotBottom = size.height - CHART_DOT_BOTTOM_MARGIN_PX
                    val goalY = plotBottom * (1f - safeGoalHours / scaleHours)
                    bars.forEachIndexed { index, point ->
                        val x = index * slotWidth + (slotWidth - barWidth) / 2f
                        drawBarSlot(
                            point = point,
                            hours = (millisByDate[point.date] ?: 0L).toFloat() / DomainConstants.MILLIS_PER_HOUR,
                            scaleHours = scaleHours,
                            x = x,
                            barWidth = barWidth,
                            plotBottom = plotBottom,
                            isSelected = selectedDate == point.date,
                        )
                    }
                    drawGoalLineWithLabel(goalY = goalY, plotBottom = plotBottom, goalLabelResult = goalLabelResult, dashEffect = dashEffect)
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
    isSelected: Boolean,
) {
    val radius = CornerRadius(CHART_BAR_CORNER_RADIUS_PX, CHART_BAR_CORNER_RADIUS_PX)
    val trackAlpha = if (point.isToday) CHART_TODAY_TRACK_ALPHA else CHART_TRACK_ALPHA
    drawRoundRect(
        color = PreciousMobileColors.Track.copy(alpha = trackAlpha),
        topLeft = Offset(x, 0f),
        size = Size(barWidth, plotBottom),
        cornerRadius = radius,
    )
    if (isSelected) {
        drawRoundRect(
            color = PreciousMobileColors.Primary.copy(alpha = CHART_SELECTED_HIGHLIGHT_ALPHA),
            topLeft = Offset(x, 0f),
            size = Size(barWidth, plotBottom),
            cornerRadius = radius,
        )
    }
    var selectedOutlineTopLeft = Offset(x, 0f)
    var selectedOutlineSize = Size(barWidth, plotBottom)
    if (hours > 0f) {
        val barHeight = (plotBottom * (hours / scaleHours)).coerceIn(CHART_MIN_BAR_SIZE_PX, plotBottom)
        val topLeft = Offset(x, plotBottom - barHeight)
        val barSize = Size(barWidth, barHeight)
        selectedOutlineTopLeft = topLeft
        selectedOutlineSize = barSize
        if (point.isToday && !point.goalReached) {
            drawRoundRect(
                color = PreciousMobileColors.Primary.copy(alpha = CHART_TODAY_FILL_ALPHA),
                topLeft = topLeft,
                size = barSize,
                cornerRadius = radius,
            )
            drawRoundRect(
                color = PreciousMobileColors.Primary,
                topLeft = topLeft,
                size = barSize,
                cornerRadius = radius,
                style = Stroke(width = CHART_TODAY_BORDER_DP.dp.toPx()),
            )
        } else {
            val color = if (point.goalReached) PreciousMobileColors.Success else PreciousMobileColors.Error
            drawRoundRect(color = color, topLeft = topLeft, size = barSize, cornerRadius = radius)
        }
    }
    if (isSelected) {
        drawRoundRect(
            color = PreciousMobileColors.OnSurface.copy(alpha = CHART_SELECTED_BORDER_ALPHA),
            topLeft = selectedOutlineTopLeft,
            size = selectedOutlineSize,
            cornerRadius = radius,
            style = Stroke(width = CHART_SELECTED_BORDER_DP.dp.toPx()),
        )
    }
    if (point.isToday) {
        drawCircle(
            color = if (point.goalReached) PreciousMobileColors.Success else PreciousMobileColors.Primary,
            radius = CHART_TODAY_DOT_RADIUS_PX,
            center = Offset(x + barWidth / 2f, size.height - CHART_TODAY_DOT_RADIUS_PX),
        )
    }
}

private fun DrawScope.drawGoalLineWithLabel(goalY: Float, plotBottom: Float, goalLabelResult: TextLayoutResult, dashEffect: PathEffect) {
    drawLine(
        color = PreciousMobileColors.Success.copy(alpha = CHART_GOAL_LINE_ALPHA),
        start = Offset(0f, goalY),
        end = Offset(size.width, goalY),
        strokeWidth = CHART_GOAL_STROKE_PX,
        pathEffect = dashEffect,
    )
    val labelW = goalLabelResult.size.width.toFloat()
    val labelH = goalLabelResult.size.height.toFloat()
    val pillW = labelW + GOAL_LABEL_HORIZONTAL_PADDING_PX * 2
    val pillH = labelH + GOAL_LABEL_VERTICAL_PADDING_PX * 2
    val pillTop = (goalY - pillH - 2f).coerceIn(0f, (plotBottom - pillH).coerceAtLeast(0f))
    val pillLeft = (size.width - pillW).coerceAtLeast(0f)
    drawRoundRect(
        color = PreciousMobileColors.Surface.copy(alpha = GOAL_LABEL_BACKDROP_ALPHA),
        topLeft = Offset(pillLeft, pillTop),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(CHART_BAR_CORNER_RADIUS_PX, CHART_BAR_CORNER_RADIUS_PX),
    )
    drawText(
        textLayoutResult = goalLabelResult,
        topLeft = Offset(pillLeft + GOAL_LABEL_HORIZONTAL_PADDING_PX, pillTop + GOAL_LABEL_VERTICAL_PADDING_PX),
    )
}

@Composable
private fun ChartXAxisRow(bars: ImmutableList<SnapshotDayBarPoint>, selectedDate: LocalDate?, shortDate: DateTimeFormatter, locale: Locale) {
    if (bars.size in 2..CHART_MAX_TAPPABLE_BARS) {
        Row(modifier = Modifier.fillMaxWidth()) {
            bars.forEach { point ->
                val dayChar = point.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale).uppercase(locale)
                val labelColor = when {
                    selectedDate == point.date -> PreciousMobileColors.OnSurface
                    point.isToday -> PreciousMobileColors.Primary
                    else -> PreciousMobileColors.OnSurfaceMuted
                }
                Text(
                    text = dayChar,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (point.isToday || selectedDate == point.date) FontWeight.SemiBold else FontWeight.Normal,
                    color = labelColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    } else if (bars.size > CHART_MAX_TAPPABLE_BARS) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(shortDate.format(bars.first().date), style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
            Text(shortDate.format(bars[bars.size / 2].date), style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
            Text(shortDate.format(bars.last().date), style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.Primary)
        }
    }
}

@Composable
private fun SelectedBarBanner(date: LocalDate, wornMillis: Long, shortDate: DateTimeFormatter, onOpen: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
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
    summaryByDate: Map<LocalDate, SnapshotDaySummary>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
) {
    val locale = remember { Locale.getDefault() }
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
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    summary: SnapshotDaySummary?,
    isToday: Boolean,
    isSelected: Boolean,
    isFuture: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasWear = summary != null && summary.totalMillis > 0L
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
        modifier = modifier.height(48.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isFuture) PreciousMobileColors.OnSurfaceMuted.copy(alpha = 0.35f) else textColor,
            )
            if (hasWear) {
                Text(
                    text = DurationFormat.formatCompact(summary.totalMillis),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp, fontFeatureSettings = "tnum"),
                    color = textColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

@Composable
private fun EmptySelectedDayCard(dateLabel: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = PreciousMobileColors.Surface,
        border = BorderStroke(1.dp, PreciousMobileColors.HairlineBronze),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.history_calendar_empty_day, dateLabel),
                style = MaterialTheme.typography.bodyMedium,
                color = PreciousMobileColors.OnSurfaceMuted,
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

@Composable
private fun DaySummaryRow(summary: SnapshotDaySummary, dateLabel: String, relativeTag: String?, isToday: Boolean, goalMillis: Long, onClick: () -> Unit) {
    val accent = when {
        summary.goalReached -> PreciousMobileColors.Success
        isToday -> PreciousMobileColors.Primary
        else -> PreciousMobileColors.Error
    }
    val rawProgress = summary.totalMillis.toFloat() / goalMillis.coerceAtLeast(1L)
    val progress = rawProgress.coerceIn(0f, 1f)
    val roundedPercent = (rawProgress * 100f).roundToInt()
    val percent = if (!summary.goalReached) {
        roundedPercent.coerceIn(0, MAX_INCOMPLETE_PERCENT)
    } else {
        roundedPercent.coerceAtLeast(0)
    }
    val deltaMillis = summary.totalMillis - goalMillis
    val sessionCount = summary.sessions.size
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = PreciousMobileColors.Surface,
        border = BorderStroke(1.dp, PreciousMobileColors.HairlineBronze),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = PreciousMobileColors.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (relativeTag != null) {
                            Text(
                                text = relativeTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = PreciousMobileColors.Primary,
                                maxLines = 1,
                                modifier = Modifier
                                    .background(PreciousMobileColors.AmberContainer, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Text(
                        text = pluralStringResource(R.plurals.sessions_count, sessionCount, sessionCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = PreciousMobileColors.OnSurfaceMuted,
                        maxLines = 1,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (summary.goalReached) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = PreciousMobileColors.Success,
                            modifier = Modifier.size(15.dp),
                        )
                        if (deltaMillis > 0L) {
                            Text(
                                text = "+${DurationFormat.formatCompact(deltaMillis)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = PreciousMobileColors.Success,
                                maxLines = 1,
                                modifier = Modifier
                                    .background(PreciousMobileColors.SageContainer, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    } else {
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = PreciousMobileColors.OnSurfaceMuted,
                            maxLines = 1,
                            modifier = Modifier
                                .background(PreciousMobileColors.SurfaceElevated, RoundedCornerShape(999.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = DurationFormat.formatCompact(summary.totalMillis),
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        maxLines = 1,
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = PreciousMobileColors.OnSurfaceMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (!summary.goalReached) {
                Box(modifier = Modifier.fillMaxWidth().height(5.dp).background(PreciousMobileColors.Track, RoundedCornerShape(3.dp))) {
                    if (progress > 0f) {
                        Box(modifier = Modifier.fillMaxWidth(progress).height(5.dp).background(accent, RoundedCornerShape(3.dp)))
                    }
                }
            }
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
