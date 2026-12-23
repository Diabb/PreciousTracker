package com.diabb.precioustracker.mobile.feature.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val SUCCESS_HIGHLIGHT_PERCENT = 80
private const val GOAL_HEADROOM_FACTOR = 1.25f
private const val CHART_DOT_BOTTOM_MARGIN_PX = 14f
private const val CHART_TODAY_DOT_RADIUS_PX = 4.5f
private const val CHART_BAR_CORNER_RADIUS_PX = 6f
private const val CHART_MIN_BAR_SIZE_PX = 3f
private const val CHART_BAR_WIDTH_RATIO = 0.62f
private const val CHART_DASH_ON_PX = 10f
private const val CHART_DASH_OFF_PX = 8f
private const val CHART_GOAL_STROKE_PX = 2f
private const val CHART_TRACK_ALPHA = 0.45f
private const val CHART_TODAY_TRACK_ALPHA = 0.85f
private const val CHART_GOAL_LINE_ALPHA = 0.75f
private const val CHART_MAX_TAPPABLE_BARS = 7

@Composable
fun HistoryRoute(onOpenDay: (Long) -> Unit, onAddSession: () -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            snackbarHostState.showSnackbar(resources.getString(commandMessageRes(status)))
        }
    }

    HistoryScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onSelectWindow = viewModel::setWindowDays,
        onOpenDay = onOpenDay,
        onAddSession = onAddSession,
    )
}

@Composable
fun HistoryScreen(
    state: HistoryUiState,
    snackbarHostState: SnackbarHostState,
    onSelectWindow: (Int) -> Unit,
    onOpenDay: (Long) -> Unit,
    onAddSession: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val today = remember { LocalDate.now() }
    val yesterday = remember(today) { today.minusDays(1) }
    val goalMillis = state.goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                HistoryHeaderRow(
                    windowDays = state.windowDays,
                    onSelectWindow = onSelectWindow,
                )
            }
            item {
                HistoryBarChartCard(
                    bars = state.bars,
                    dailySummaries = state.dailySummaries,
                    goalHours = state.goalHours,
                    goalMetDays = state.stats.goalMetDays,
                    totalWornMillis = state.stats.totalWornMillis,
                    onBarClick = { epochDay -> onOpenDay(epochDay) },
                )
            }
            item { HistoryStatsGrid(stats = state.stats) }
            item {
                Button(
                    onClick = onAddSession,
                    enabled = state.isConnected && !state.isBusy,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_add_session), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (state.dailySummaries.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PreciousMobileColors.OnSurfaceMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    )
                }
            } else {
                item {
                    Text(
                        text = stringResource(R.string.history_section_days),
                        style = MaterialTheme.typography.labelLarge,
                        color = PreciousMobileColors.OnSurfaceMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(state.dailySummaries, key = { it.date.toEpochDay() }) { summary ->
                    val relativeTag = when (summary.date) {
                        today -> stringResource(R.string.history_today)
                        yesterday -> stringResource(R.string.history_yesterday)
                        else -> null
                    }
                    DaySummaryRow(
                        summary = summary,
                        dateLabel = dateFormatter.format(summary.date),
                        relativeTag = relativeTag,
                        rawProgress = summary.totalMillis.toFloat() / goalMillis,
                        onClick = { onOpenDay(summary.date.toEpochDay()) },
                    )
                }
            }
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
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
    goalMetDays: Int,
    totalWornMillis: Long,
    onBarClick: (Long) -> Unit,
) {
    val shortDate = remember { DateTimeFormatter.ofPattern("d/MM") }
    val millisByDate = remember(dailySummaries) { dailySummaries.associate { it.date to it.totalMillis } }
    val safeGoalHours = goalHours.coerceAtLeast(1).toFloat()
    val maxBarHours = remember(bars, millisByDate) {
        bars.maxOfOrNull { (millisByDate[it.date] ?: 0L).toFloat() / DomainConstants.MILLIS_PER_HOUR } ?: 0f
    }
    val scaleHours = maxOf(safeGoalHours * GOAL_HEADROOM_FACTOR, maxBarHours, 1f)
    val chartDescription = stringResource(
        R.string.history_chart_a11y,
        goalMetDays,
        bars.size,
        DurationFormat.formatCompact(totalWornMillis),
    )
    val isTappable = bars.size <= CHART_MAX_TAPPABLE_BARS
    PreciousCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.tracker_goal_label, goalHours),
                style = MaterialTheme.typography.labelMedium,
                color = PreciousMobileColors.OnSurfaceMuted,
            )
            Text(
                text = DurationFormat.formatCompact(totalWornMillis),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = PreciousMobileColors.Primary,
            )
        }
        val tapModifier = if (isTappable) {
            Modifier.pointerInput(bars) {
                detectTapGestures { offset ->
                    if (bars.isEmpty() || size.width <= 0) return@detectTapGestures
                    val index = ((offset.x / size.width) * bars.size).toInt().coerceIn(0, bars.lastIndex)
                    onBarClick(bars[index].date.toEpochDay())
                }
            }
        } else {
            Modifier
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .semantics { contentDescription = chartDescription }
                .then(tapModifier),
        ) {
            if (bars.isEmpty()) return@Canvas
            val slotWidth = size.width / bars.size
            val barWidth = (slotWidth * CHART_BAR_WIDTH_RATIO).coerceAtLeast(CHART_MIN_BAR_SIZE_PX)
            val plotBottom = size.height - CHART_DOT_BOTTOM_MARGIN_PX
            val goalY = plotBottom * (1f - safeGoalHours / scaleHours)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(CHART_DASH_ON_PX, CHART_DASH_OFF_PX))
            bars.forEachIndexed { index, point ->
                val x = index * slotWidth + (slotWidth - barWidth) / 2f
                val trackAlpha = if (point.isToday) CHART_TODAY_TRACK_ALPHA else CHART_TRACK_ALPHA
                drawRoundRect(
                    color = PreciousMobileColors.Track.copy(alpha = trackAlpha),
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, plotBottom),
                    cornerRadius = CornerRadius(CHART_BAR_CORNER_RADIUS_PX, CHART_BAR_CORNER_RADIUS_PX),
                )
                val hours = (millisByDate[point.date] ?: 0L).toFloat() / DomainConstants.MILLIS_PER_HOUR
                if (hours > 0f) {
                    val barHeight = (plotBottom * (hours / scaleHours)).coerceIn(CHART_MIN_BAR_SIZE_PX, plotBottom)
                    val color = if (point.goalReached) PreciousMobileColors.Success else PreciousMobileColors.Primary
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, plotBottom - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(CHART_BAR_CORNER_RADIUS_PX, CHART_BAR_CORNER_RADIUS_PX),
                    )
                }
                if (point.isToday) {
                    drawCircle(
                        color = PreciousMobileColors.Primary,
                        radius = CHART_TODAY_DOT_RADIUS_PX,
                        center = Offset(x + barWidth / 2f, size.height - CHART_TODAY_DOT_RADIUS_PX),
                    )
                }
            }
            drawLine(
                color = PreciousMobileColors.Success.copy(alpha = CHART_GOAL_LINE_ALPHA),
                start = Offset(0f, goalY),
                end = Offset(size.width, goalY),
                strokeWidth = CHART_GOAL_STROKE_PX,
                pathEffect = dashEffect,
            )
        }
        if (bars.size >= 2) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(shortDate.format(bars.first().date), style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
                Text(shortDate.format(bars[bars.size / 2].date), style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
                Text(shortDate.format(bars.last().date), style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.Primary)
            }
        }
    }
}

@Composable
private fun HistoryStatsGrid(stats: HistoryWindowStats) {
    val rateColor = if (stats.successRatePercent >= SUCCESS_HIGHLIGHT_PERCENT) {
        PreciousMobileColors.Success
    } else {
        PreciousMobileColors.Primary
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(
                label = stringResource(R.string.tracker_streak_label),
                value = pluralStringResource(R.plurals.days_count, stats.streakDays, stats.streakDays),
                valueColor = PreciousMobileColors.Primary,
                subtitle = stringResource(R.string.history_best_streak, stats.bestStreakDays),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            StatCard(
                label = stringResource(R.string.history_success_rate_label),
                value = "${stats.successRatePercent}%",
                valueColor = rateColor,
                subtitle = "${stats.goalMetDays}/${stats.totalDays}",
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(
                label = stringResource(R.string.history_avg_active_label),
                value = DurationFormat.formatCompact(stats.averageActiveDayMillis),
                valueColor = PreciousMobileColors.OnSurface,
                subtitle = stringResource(R.string.history_tracked_days, stats.activeDays),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            StatCard(
                label = stringResource(R.string.history_total_label),
                value = DurationFormat.formatCompact(stats.totalWornMillis),
                valueColor = PreciousMobileColors.OnSurface,
                subtitle = "${stringResource(R.string.history_avg_label)}: ${DurationFormat.formatCompact(stats.averageDailyMillis)}",
                modifier = Modifier.weight(1f).fillMaxHeight(),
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
private fun DaySummaryRow(summary: SnapshotDaySummary, dateLabel: String, relativeTag: String?, rawProgress: Float, onClick: () -> Unit) {
    val accent = if (summary.goalReached) PreciousMobileColors.Success else PreciousMobileColors.Primary
    val progress = rawProgress.coerceIn(0f, 1f)
    val percent = (rawProgress * 100).toInt().coerceAtLeast(0)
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
                    }
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = PreciousMobileColors.OnSurfaceMuted,
                        maxLines = 1,
                        modifier = Modifier
                            .background(PreciousMobileColors.SurfaceElevated, RoundedCornerShape(999.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                    Text(
                        text = DurationFormat.formatCompact(summary.totalMillis),
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        maxLines = 1,
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(5.dp).background(PreciousMobileColors.Track, RoundedCornerShape(3.dp))) {
                if (progress > 0f) {
                    Box(modifier = Modifier.fillMaxWidth(progress).height(5.dp).background(accent, RoundedCornerShape(3.dp)))
                }
            }
        }
    }
}

internal fun commandMessageRes(status: CommandStatus): Int = when (status) {
    CommandStatus.OK -> R.string.msg_command_ok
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
            snackbarHostState = remember { SnackbarHostState() },
            onSelectWindow = {},
            onOpenDay = {},
            onAddSession = {},
        )
    }
}
