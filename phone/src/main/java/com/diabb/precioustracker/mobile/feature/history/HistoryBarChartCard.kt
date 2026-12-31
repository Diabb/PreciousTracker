package com.diabb.precioustracker.mobile.feature.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.HistoryWindowStats
import com.diabb.precioustracker.shared.domain.SnapshotDayBarPoint
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import kotlinx.collections.immutable.ImmutableList
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private const val GOAL_HEADROOM_FACTOR = 1.25f
private const val CHART_BAR_CORNER_RADIUS_PX = 8f
private const val CHART_MIN_BAR_SIZE_PX = 3f
private const val CHART_BAR_WIDTH_RATIO_7D = 0.48f
private const val CHART_BAR_WIDTH_RATIO_30D = 0.70f
private const val CHART_BAR_WIDTH_RATIO_90D = 0.78f
private const val CHART_30D_THRESHOLD = 30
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
internal fun HistoryBarChartCard(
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
        color = LocalPreciousMobilePalette.current.onSurfaceMuted,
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
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            )
            val totalCompact = DurationFormat.formatCompact(stats.totalWornMillis)
            val avgCompact = DurationFormat.formatCompact(stats.averageDailyMillis)
            Text(
                text = "$totalCompact · ${stringResource(R.string.history_chart_avg_suffix, avgCompact)}",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = LocalPreciousMobilePalette.current.onSurface,
            )
        }
        HistoryBarsCanvas(
            bars = bars,
            millisByDate = millisByDate,
            selectedDate = selectedDate,
            safeGoalHours = safeGoalHours,
            scaleHours = scaleHours,
            goalLabelResult = goalLabelResult,
            shortDate = shortDate,
            chartDescription = chartDescription,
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
    shortDate: DateTimeFormatter,
    chartDescription: String,
    onBarTap: (LocalDate) -> Unit,
) {
    val palette = LocalPreciousMobilePalette.current
    val isTappable = bars.size <= CHART_MAX_TAPPABLE_BARS
    val rightGutterDp = with(LocalDensity.current) { goalLabelResult.size.width.toDp() } + CHART_GOAL_LABEL_GAP_DP.dp
    Box(modifier = Modifier.fillMaxWidth().height(120.dp)) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = chartDescription }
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
                            palette = palette,
                        )
                        val slotWidth = plotWidth / bars.size
                        val widthRatio = when {
                            bars.size <= CHART_MAX_TAPPABLE_BARS -> CHART_BAR_WIDTH_RATIO_7D
                            bars.size <= CHART_30D_THRESHOLD -> CHART_BAR_WIDTH_RATIO_30D
                            else -> CHART_BAR_WIDTH_RATIO_90D
                        }
                        val barWidth = (slotWidth * widthRatio).coerceIn(minOf(CHART_MIN_BAR_SIZE_PX, slotWidth), slotWidth)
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
                                palette = palette,
                            )
                        }
                    }
                },
        )
        if (isTappable && bars.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxSize().padding(end = rightGutterDp)) {
                bars.forEach { point ->
                    val wornMillis = millisByDate[point.date] ?: 0L
                    val dateLabel = shortDate.format(point.date)
                    val description = when {
                        point.goalReached -> stringResource(
                            R.string.history_calendar_day_goal_reached,
                            dateLabel,
                            DurationFormat.formatCompact(wornMillis),
                        )
                        wornMillis > 0L -> stringResource(
                            R.string.history_calendar_day_worn,
                            dateLabel,
                            DurationFormat.formatCompact(wornMillis),
                        )
                        else -> stringResource(R.string.history_calendar_day_empty, dateLabel)
                    }
                    val isSelected = selectedDate == point.date
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics {
                                contentDescription = description
                                selected = isSelected
                            }
                            .clickable(role = Role.Button, onClick = { onBarTap(point.date) }),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawBarSlot(
    point: SnapshotDayBarPoint,
    hours: Float,
    scaleHours: Float,
    x: Float,
    barWidth: Float,
    plotBottom: Float,
    isDimmed: Boolean,
    palette: com.diabb.precioustracker.mobile.core.designsystem.PreciousMobilePalette,
) {
    val radius = CornerRadius(CHART_BAR_CORNER_RADIUS_PX, CHART_BAR_CORNER_RADIUS_PX)
    drawRoundRect(
        color = palette.track.copy(alpha = CHART_TRACK_ALPHA),
        topLeft = Offset(x, 0f),
        size = Size(barWidth, plotBottom),
        cornerRadius = radius,
    )
    if (hours > 0f) {
        val barHeight = (plotBottom * (hours / scaleHours)).coerceIn(CHART_MIN_BAR_SIZE_PX, plotBottom)
        val baseColor = when {
            point.goalReached -> palette.success
            point.isToday -> palette.primary
            else -> palette.error.copy(alpha = CHART_INCOMPLETE_BAR_ALPHA)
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
    palette: com.diabb.precioustracker.mobile.core.designsystem.PreciousMobilePalette,
) {
    drawLine(
        color = palette.onSurfaceMuted.copy(alpha = CHART_GOAL_LINE_ALPHA),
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
                    selectedDate == point.date -> LocalPreciousMobilePalette.current.onSurface
                    point.isToday -> LocalPreciousMobilePalette.current.primary
                    else -> LocalPreciousMobilePalette.current.onSurfaceMuted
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
            Text(shortDate.format(bars.first().date), style = MaterialTheme.typography.labelSmall, color = LocalPreciousMobilePalette.current.onSurfaceMuted)
            Text(
                shortDate.format(bars[bars.size / 2].date),
                style = MaterialTheme.typography.labelSmall,
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            )
            Text(shortDate.format(bars.last().date), style = MaterialTheme.typography.labelSmall, color = LocalPreciousMobilePalette.current.primary)
        }
    }
}

@Composable
private fun SelectedBarBanner(date: LocalDate, wornMillis: Long, shortDate: DateTimeFormatter, onOpen: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onOpen),
        shape = RoundedCornerShape(14.dp),
        color = LocalPreciousMobilePalette.current.surfaceHigh,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${shortDate.format(date)} · ${DurationFormat.formatCompact(wornMillis)}",
                style = MaterialTheme.typography.labelLarge,
                color = LocalPreciousMobilePalette.current.onSurface,
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = stringResource(R.string.history_day_detail_title),
                tint = LocalPreciousMobilePalette.current.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
