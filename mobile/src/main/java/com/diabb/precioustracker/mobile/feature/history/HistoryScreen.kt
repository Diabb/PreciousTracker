package com.diabb.precioustracker.mobile.feature.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.nav_history),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PreciousMobileColors.OnSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.windowDays == HistoryViewModel.WINDOW_7_DAYS,
                            onClick = { onSelectWindow(HistoryViewModel.WINDOW_7_DAYS) },
                            label = { Text(stringResource(R.string.history_range_7d)) },
                        )
                        FilterChip(
                            selected = state.windowDays == HistoryViewModel.WINDOW_30_DAYS,
                            onClick = { onSelectWindow(HistoryViewModel.WINDOW_30_DAYS) },
                            label = { Text(stringResource(R.string.history_range_30d)) },
                        )
                    }
                }
            }
            item { HistoryBarChartCard(bars = state.bars, goalHours = state.goalHours) }
            item { HistoryStatsRow(stats = state.stats) }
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
private fun HistoryBarChartCard(bars: ImmutableList<SnapshotDayBarPoint>, goalHours: Int) {
    val shortDate = remember { DateTimeFormatter.ofPattern("d/MM") }
    PreciousCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = stringResource(R.string.tracker_goal_label, goalHours),
                style = MaterialTheme.typography.labelMedium,
                color = PreciousMobileColors.OnSurfaceMuted,
            )
            Text(stringResource(R.string.history_goal_met_label), style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.Success)
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(150.dp)) {
            if (bars.isEmpty()) return@Canvas
            val slotWidth = size.width / bars.size
            val barWidth = (slotWidth * 0.62f).coerceAtLeast(3f)
            val goalY = size.height * 0.08f
            drawLine(
                color = PreciousMobileColors.Success.copy(alpha = 0.55f),
                start = Offset(0f, goalY),
                end = Offset(size.width, goalY),
                strokeWidth = 2f,
            )
            bars.forEachIndexed { index, point ->
                val maxBarHeight = size.height - goalY
                val barHeight = (maxBarHeight * point.progress.coerceIn(0f, 1f)).coerceAtLeast(3f)
                val x = index * slotWidth + (slotWidth - barWidth) / 2f
                val color = if (point.goalReached) PreciousMobileColors.Success else PreciousMobileColors.Primary
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(6f, 6f),
                )
            }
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
private fun HistoryStatsRow(stats: HistoryWindowStats) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatCard(
            label = stringResource(R.string.tracker_streak_label),
            value = pluralStringResource(R.plurals.days_count, stats.streakDays, stats.streakDays),
            modifier = Modifier.weight(1f),
        )
        StatCard(stringResource(R.string.history_avg_label), DurationFormat.formatCompact(stats.averageDailyMillis), Modifier.weight(1f))
        StatCard(stringResource(R.string.history_goal_met_label), "${stats.goalMetDays}/${stats.totalDays}", Modifier.weight(1f))
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    PreciousCard(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = PreciousMobileColors.OnSurfaceMuted)
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.OnSurface)
    }
}

@Composable
private fun DaySummaryRow(summary: SnapshotDaySummary, dateLabel: String, progress: Float, onClick: () -> Unit) {
    val accent = if (summary.goalReached) PreciousMobileColors.Success else PreciousMobileColors.Primary
    PreciousCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = dateLabel, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = PreciousMobileColors.OnSurface)
            Text(text = DurationFormat.formatCompact(summary.totalMillis), style = MaterialTheme.typography.titleMedium, color = accent)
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
                stats = HistoryWindowStats(streakDays = 2, averageDailyMillis = 12L * 3_600_000L, goalMetDays = 4, totalDays = 7),
                isConnected = true,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onSelectWindow = {},
            onOpenDay = {},
            onAddSession = {},
        )
    }
}
