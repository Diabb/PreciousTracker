package com.diabb.precioustracker.mobile.feature.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
    val goalMillis = state.goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                HistoryHeaderRow(
                    windowDays = state.windowDays,
                    onSelectWindow = onSelectWindow,
                )
            }
            item { HistoryBarChartCard(bars = state.bars, goalHours = state.goalHours, totalWornMillis = state.stats.totalWornMillis) }
            item { HistoryStatsGrid(stats = state.stats) }
            item {
                Button(
                    onClick = onAddSession,
                    enabled = state.isConnected && !state.isBusy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_add_session))
                }
            }
            if (state.dailySummaries.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PreciousMobileColors.OnSurfaceMuted,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            } else {
                items(state.dailySummaries, key = { it.date.toEpochDay() }) { summary ->
                    DaySummaryRow(
                        summary = summary,
                        dateLabel = dateFormatter.format(summary.date),
                        progress = (summary.totalMillis.toFloat() / goalMillis).coerceIn(0f, 1f),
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
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
            )
        }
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
        }
    }
}

@Composable
private fun RangeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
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
private fun HistoryBarChartCard(bars: ImmutableList<SnapshotDayBarPoint>, goalHours: Int, totalWornMillis: Long) {
    val shortDate = remember { DateTimeFormatter.ofPattern("d/MM") }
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
        Canvas(modifier = Modifier.fillMaxWidth().height(156.dp)) {
            if (bars.isEmpty()) return@Canvas
            val slotWidth = size.width / bars.size
            val barWidth = (slotWidth * 0.62f).coerceAtLeast(3f)
            val goalY = size.height * 0.08f
            val maxBarHeight = size.height - goalY
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
            bars.forEachIndexed { index, point ->
                val x = index * slotWidth + (slotWidth - barWidth) / 2f
                drawRoundRect(
                    color = PreciousMobileColors.Track.copy(alpha = 0.45f),
                    topLeft = Offset(x, goalY),
                    size = Size(barWidth, maxBarHeight),
                    cornerRadius = CornerRadius(6f, 6f),
                )
                if (point.progress > 0f) {
                    val barHeight = (maxBarHeight * point.progress.coerceIn(0f, 1f)).coerceAtLeast(3f)
                    val color = if (point.goalReached) PreciousMobileColors.Success else PreciousMobileColors.Primary
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(6f, 6f),
                    )
                }
            }
            drawLine(
                color = PreciousMobileColors.Success.copy(alpha = 0.65f),
                start = Offset(0f, goalY),
                end = Offset(size.width, goalY),
                strokeWidth = 2f,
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
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                iconRes = R.drawable.ic_flame,
                iconTint = PreciousMobileColors.Primary,
                label = stringResource(R.string.tracker_streak_label),
                value = pluralStringResource(R.plurals.days_count, stats.streakDays, stats.streakDays),
                valueColor = PreciousMobileColors.Primary,
                subtitle = stringResource(R.string.history_best_streak, stats.bestStreakDays),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            StatCard(
                iconRes = R.drawable.ic_precious,
                iconTint = rateColor,
                label = stringResource(R.string.history_success_rate_label),
                value = "${stats.successRatePercent}%",
                valueColor = rateColor,
                subtitle = "${stats.goalMetDays}/${stats.totalDays}",
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                iconRes = R.drawable.ic_clock,
                iconTint = PreciousMobileColors.OnSurfaceMuted,
                label = stringResource(R.string.history_avg_active_label),
                value = DurationFormat.formatCompact(stats.averageActiveDayMillis),
                valueColor = PreciousMobileColors.OnSurface,
                subtitle = stringResource(R.string.history_tracked_days, stats.activeDays),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            StatCard(
                iconRes = R.drawable.ic_history,
                iconTint = PreciousMobileColors.Primary,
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
private fun StatCard(iconRes: Int, iconTint: Color, label: String, value: String, valueColor: Color, subtitle: String, modifier: Modifier = Modifier) {
    PreciousCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(iconRes), contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            color = valueColor,
        )
        Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
    }
}

@Composable
private fun DaySummaryRow(summary: SnapshotDaySummary, dateLabel: String, progress: Float, onClick: () -> Unit) {
    val accent = if (summary.goalReached) PreciousMobileColors.Success else PreciousMobileColors.Primary
    val percent = (progress * 100).toInt()
    PreciousCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = dateLabel, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = PreciousMobileColors.OnSurface)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = PreciousMobileColors.OnSurfaceMuted,
                    modifier = Modifier
                        .background(PreciousMobileColors.SurfaceElevated, RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Text(
                    text = DurationFormat.formatCompact(summary.totalMillis),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = accent,
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(6.dp).background(PreciousMobileColors.Track, RoundedCornerShape(3.dp))) {
            Box(modifier = Modifier.fillMaxWidth(progress.coerceAtLeast(0.02f)).height(6.dp).background(accent, RoundedCornerShape(3.dp)))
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
