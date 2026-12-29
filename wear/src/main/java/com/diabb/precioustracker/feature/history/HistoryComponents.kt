package com.diabb.precioustracker.feature.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.LocalPreciousColors
import com.diabb.precioustracker.core.domain.DayBarPoint
import com.diabb.precioustracker.core.domain.DaySummary
import com.diabb.precioustracker.shared.domain.DurationFormat
import kotlinx.collections.immutable.ImmutableList
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private const val BAR_MIN_FRACTION = 0.08f
private const val GOAL_HEADROOM_FACTOR = 1.25f
private const val BAR_CORNER_RADIUS_DP = 4f
private const val BAR_SLOT_RATIO = 0.54f
private const val DASH_INTERVAL = 6f
private const val EMPTY_BAR_ALPHA = 0.35f
private const val FULL_CIRCLE_DEGREES = 360f
private const val PROGRESS_RING_START_ANGLE = -90f
private const val PROGRESS_RING_TRACK_ALPHA = 0.28f

@Composable
internal fun MonthSummaryRow(
    monthTitle: String,
    goalMetDays: Int,
    totalDays: Int,
    isExpanded: Boolean,
    onClick: () -> Unit,
    transformation: SurfaceTransformation,
    modifier: Modifier = Modifier,
) {
    val expandedState = stringResource(if (isExpanded) R.string.a11y_month_expanded else R.string.a11y_month_collapsed)
    FilledTonalButton(
        onClick = onClick,
        transformation = transformation,
        modifier = modifier.semantics { stateDescription = expandedState },
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = if (isExpanded) 90f else 0f },
            )
        },
        secondaryLabel = {
            Text(
                text = stringResource(R.string.history_month_summary, goalMetDays, totalDays),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    ) {
        Text(
            text = monthTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun HistoryShowMoreButton(onClick: () -> Unit, transformation: SurfaceTransformation, modifier: Modifier = Modifier) {
    CompactButton(
        onClick = onClick,
        label = {
            Text(
                text = stringResource(R.string.history_show_older_months),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        transformation = transformation,
        modifier = modifier,
    )
}

@Composable
internal fun StreakBadge(streak: Int, modifier: Modifier = Modifier) {
    val extended = LocalPreciousColors.current
    Row(
        modifier = modifier.padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_flame),
            contentDescription = null,
            tint = extended.sage,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = pluralStringResource(R.plurals.history_streak_days, streak, streak),
            style = MaterialTheme.typography.labelMedium,
            color = extended.sage,
            maxLines = 1,
        )
    }
}

@Composable
fun WeeklyBarsChart(points: ImmutableList<DayBarPoint>, modifier: Modifier = Modifier) {
    val extended = LocalPreciousColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val trackColor = extended.dialTrack
    val sageColor = extended.sage
    val outlineColor = MaterialTheme.colorScheme.outline
    val locale = LocalConfiguration.current.locales[0]
    val windowLabel = pluralStringResource(
        R.plurals.history_window_days,
        points.size,
        points.size,
    )
    val reachedCount = remember(points) { points.count { it.goalReached } }
    val chartSummary = pluralStringResource(
        R.plurals.a11y_weekly_chart_summary,
        reachedCount,
        windowLabel,
        reachedCount,
        points.size,
    )

    Column(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = chartSummary
        },
    ) {
        Text(
            text = windowLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
        )
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(52.dp)
                .drawWithCache {
                    val corner = CornerRadius(BAR_CORNER_RADIUS_DP.dp.toPx(), BAR_CORNER_RADIUS_DP.dp.toPx())
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(DASH_INTERVAL, DASH_INTERVAL))
                    val strokePx = 1.dp.toPx()

                    onDrawBehind {
                        val count = points.size.coerceAtLeast(1)
                        val slotWidth = size.width / count
                        val barWidth = slotWidth * BAR_SLOT_RATIO
                        val scale = maxOf(GOAL_HEADROOM_FACTOR, points.maxOfOrNull { it.rawRatio } ?: 1f)
                        val goalY = size.height * (1f - 1f / scale)

                        // Reserve headroom above the dashed goal line so overtime bars visibly cross it.
                        drawLine(
                            color = outlineColor,
                            start = Offset(0f, goalY),
                            end = Offset(size.width, goalY),
                            strokeWidth = strokePx,
                            pathEffect = dashEffect,
                        )

                        for (index in points.indices) {
                            val point = points[index]
                            val left = (index * slotWidth) + ((slotWidth - barWidth) / 2f)
                            val heightFraction = if (point.rawRatio > 0f) {
                                (point.rawRatio / scale).coerceIn(BAR_MIN_FRACTION, 1f)
                            } else {
                                BAR_MIN_FRACTION
                            }
                            val barHeight = size.height * heightFraction
                            val top = size.height - barHeight
                            val barColor = when {
                                point.goalReached -> sageColor
                                point.rawRatio > 0f && point.isToday -> primaryColor
                                point.rawRatio > 0f -> errorColor
                                else -> trackColor.copy(alpha = EMPTY_BAR_ALPHA)
                            }
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(left, top),
                                size = Size(barWidth, barHeight),
                                cornerRadius = corner,
                            )
                        }
                    }
                },
        )

        Spacer(modifier = Modifier.height(4.dp))

        val dayInitials = remember(points, locale) {
            points.map { point ->
                point.date.dayOfWeek
                    .getDisplayName(TextStyle.NARROW, locale)
                    .uppercase(locale)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            points.forEachIndexed { index, point ->
                val textColor = if (point.isToday) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = dayInitials[index],
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = point.date.dayOfMonth.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = if (point.isToday) 1f else 0.72f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DaySummaryRow(
    day: DaySummary,
    progress: Float,
    dateLabel: String,
    onClick: () -> Unit,
    transformation: SurfaceTransformation,
    modifier: Modifier = Modifier,
) {
    val extended = LocalPreciousColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = PROGRESS_RING_TRACK_ALPHA)
    val durationLabel = DurationFormat.formatClock(day.totalMillis)
    val hours = DurationFormat.hoursOf(day.totalMillis)
    val minutes = DurationFormat.minutesOf(day.totalMillis)
    val dayA11y = stringResource(
        if (day.goalReached) {
            R.string.a11y_day_summary_goal_reached
        } else {
            R.string.a11y_day_summary_goal_not_reached
        },
        dateLabel,
        pluralStringResource(R.plurals.a11y_duration_hours, hours, hours),
        pluralStringResource(R.plurals.a11y_duration_minutes, minutes, minutes),
    )

    FilledTonalButton(
        onClick = onClick,
        transformation = transformation,
        modifier = modifier.semantics { contentDescription = dayA11y },
        icon = {
            if (day.goalReached) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = extended.sage,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Canvas(modifier = Modifier.size(18.dp)) {
                    val strokePx = 2.dp.toPx()
                    val diameter = size.minDimension - strokePx
                    val topLeft = Offset(strokePx / 2f, strokePx / 2f)
                    val arcSize = Size(diameter, diameter)
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = FULL_CIRCLE_DEGREES,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                    if (progress > 0f) {
                        drawArc(
                            color = primaryColor,
                            startAngle = PROGRESS_RING_START_ANGLE,
                            sweepAngle = FULL_CIRCLE_DEGREES * progress.coerceIn(0f, 1f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )
                    }
                }
            }
        },
        secondaryLabel = {
            Text(
                text = dateLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics {},
            )
        },
    ) {
        Text(
            text = durationLabel,
            style = MaterialTheme.typography.titleMedium,
            color = if (day.goalReached) extended.sage else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
internal fun formatDayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.history_today)
    today.minusDays(1) -> stringResource(R.string.history_yesterday)
    else -> {
        val pattern = stringResource(R.string.history_date_pattern)
        val locale = LocalConfiguration.current.locales[0]
        val formatter = remember(pattern, locale) { DateTimeFormatter.ofPattern(pattern, locale) }
        date.format(formatter)
    }
}
