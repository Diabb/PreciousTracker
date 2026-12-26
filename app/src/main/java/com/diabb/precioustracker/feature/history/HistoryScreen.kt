package com.diabb.precioustracker.feature.history

import android.text.format.DateFormat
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.CompactButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.RevealValue
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwipeToReveal
import androidx.wear.compose.material3.SwipeToRevealDefaults
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.material3.rememberRevealState
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.LocalPreciousColors
import com.diabb.precioustracker.core.designsystem.PreciousDialogConfirmButton
import com.diabb.precioustracker.core.designsystem.PreciousDialogDismissButton
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.DayBarPoint
import com.diabb.precioustracker.core.domain.DaySummary
import com.diabb.precioustracker.core.domain.SegmentSummary
import com.diabb.precioustracker.core.domain.SessionSummary
import com.diabb.precioustracker.core.domain.WearEngine
import com.diabb.precioustracker.feature.HistoryTestTags
import com.diabb.precioustracker.shared.domain.DurationFormat
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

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

@Composable
private fun MonthSummaryRow(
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
private fun HistoryShowMoreButton(onClick: () -> Unit, transformation: SurfaceTransformation, modifier: Modifier = Modifier) {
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
private fun StreakBadge(streak: Int, modifier: Modifier = Modifier) {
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
                .height(56.dp)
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
private fun DaySummaryRow(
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
fun DayDetailRoute(dateIso: String, onRemoveWearTime: () -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    var today by remember { mutableStateOf(viewModel.currentDate()) }
    var zoneId by remember { mutableStateOf(viewModel.currentZoneId()) }
    val targetDate = remember(dateIso, today) { runCatching { LocalDate.parse(dateIso) }.getOrDefault(today) }
    val daySummary by remember(viewModel, targetDate) {
        viewModel.observeDaySummary(targetDate)
    }.collectAsStateWithLifecycle(initialValue = null)

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        today = viewModel.currentDate()
        zoneId = viewModel.currentZoneId()
        viewModel.onAction(HistoryAction.Refresh)
    }

    DayDetailScreen(
        date = targetDate,
        today = today,
        zoneId = zoneId,
        daySummary = daySummary,
        onRemoveWearTime = onRemoveWearTime,
        onDeleteSession = { sessionId -> viewModel.onAction(HistoryAction.DeleteSession(sessionId)) },
    )
}

@Composable
fun DayDetailScreen(
    date: LocalDate,
    today: LocalDate,
    zoneId: ZoneId,
    daySummary: DaySummary?,
    onRemoveWearTime: () -> Unit,
    onDeleteSession: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    var sessionPendingDelete by remember { mutableStateOf<Long?>(null) }
    var dismissRevealCounter by remember { mutableIntStateOf(0) }
    val extended = LocalPreciousColors.current
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val locale = LocalConfiguration.current.locales[0]

    if (sessionPendingDelete != null) {
        DeleteSessionConfirmDialog(
            onConfirm = {
                val target = sessionPendingDelete
                sessionPendingDelete = null
                target?.let(onDeleteSession)
            },
            onDismiss = {
                sessionPendingDelete = null
                dismissRevealCounter++
            },
        )
    }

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
            item(key = "detail_header", contentType = "header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = formatDayLabel(date, today),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (daySummary == null) {
                item(key = "detail_empty", contentType = "empty") {
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                    )
                }
            } else {
                item(key = "detail_total", contentType = "total") {
                    val totalHours = DurationFormat.hoursOf(daySummary.totalMillis)
                    val totalMinutes = DurationFormat.minutesOf(daySummary.totalMillis)
                    val totalA11y = stringResource(
                        if (daySummary.goalReached) {
                            R.string.a11y_total_goal_reached
                        } else {
                            R.string.a11y_total_goal_not_reached
                        },
                        pluralStringResource(R.plurals.a11y_duration_hours, totalHours, totalHours),
                        pluralStringResource(R.plurals.a11y_duration_minutes, totalMinutes, totalMinutes),
                    )
                    Text(
                        text = DurationFormat.formatClock(daySummary.totalMillis),
                        style = MaterialTheme.typography.displayMedium,
                        color = if (daySummary.goalReached) extended.sage else MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = totalA11y },
                    )
                }

                item(key = "detail_remove_time", contentType = "action") {
                    CompactButton(
                        onClick = onRemoveWearTime,
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_remove),
                                contentDescription = null,
                                modifier = Modifier.size(CompactButtonDefaults.ExtraSmallIconSize),
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.history_remove_time),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier
                            .testTag(HistoryTestTags.REMOVE_TIME_BUTTON)
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CompactButtonDefaults.minimumVerticalListContentPadding),
                    )
                }

                items(
                    items = daySummary.sessions,
                    key = { it.sessionId },
                    contentType = { "session_card" },
                ) { session ->
                    SessionCard(
                        session = session,
                        dayDate = date,
                        zoneId = zoneId,
                        is24Hour = is24Hour,
                        locale = locale,
                        isListScrolling = { columnState.isScrollInProgress },
                        dismissRevealCounter = dismissRevealCounter,
                        onDeleteClick = { sessionPendingDelete = session.sessionId },
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                    )
                }
            }
        }
    }
}

@Composable
private fun DeleteSessionConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.history_delete_session_title),
                textAlign = TextAlign.Center,
            )
        },
        confirmButton = {
            PreciousDialogConfirmButton(
                onClick = onConfirm,
                contentDescription = stringResource(R.string.action_delete),
                destructive = true,
            )
        },
        dismissButton = {
            PreciousDialogDismissButton(onClick = onDismiss)
        },
    )
}

@Composable
private fun SessionCard(
    session: SessionSummary,
    dayDate: LocalDate,
    zoneId: ZoneId,
    is24Hour: Boolean,
    locale: Locale,
    isListScrolling: () -> Boolean,
    dismissRevealCounter: Int,
    onDeleteClick: () -> Unit,
    transformation: SurfaceTransformation,
    modifier: Modifier = Modifier,
) {
    val revealState = rememberRevealState()
    val scope = rememberCoroutineScope()
    val deleteLabel = stringResource(R.string.action_delete)

    LaunchedEffect(revealState) {
        snapshotFlow(isListScrolling).collect { scrolling ->
            if (scrolling && revealState.currentValue != RevealValue.Covered) {
                revealState.animateTo(RevealValue.Covered)
            }
        }
    }
    LaunchedEffect(dismissRevealCounter) {
        if (dismissRevealCounter > 0 && revealState.currentValue != RevealValue.Covered) {
            revealState.animateTo(RevealValue.Covered)
        }
    }

    SwipeToReveal(
        revealState = revealState,
        primaryAction = {
            PrimaryActionButton(
                onClick = onDeleteClick,
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = deleteLabel,
                    )
                },
                text = { Text(text = deleteLabel) },
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
                modifier = Modifier.height(SwipeToRevealDefaults.LargeActionButtonHeight),
            )
        },
        onSwipePrimaryAction = onDeleteClick,
        modifier = modifier,
    ) {
        Card(
            onClick = {
                if (revealState.currentValue != RevealValue.Covered) {
                    scope.launch { revealState.animateTo(RevealValue.Covered) }
                }
            },
            transformation = transformation,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(deleteLabel) {
                            onDeleteClick()
                            true
                        },
                    )
                },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = DurationFormat.formatClock(session.totalMillis),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                session.segments.forEach { seg ->
                    val startText = DurationFormat.formatTimeOfDay(seg.startedAt, zoneId, is24Hour, locale)
                    val endInstant = seg.endedAt
                    val endText = if (endInstant == null) {
                        stringResource(R.string.history_segment_ongoing)
                    } else {
                        val dayDelta = ChronoUnit.DAYS.between(dayDate, endInstant.atZone(zoneId).toLocalDate())
                        val formattedEnd = DurationFormat.formatTimeOfDay(endInstant, zoneId, is24Hour, locale)
                        if (dayDelta > 0L) {
                            stringResource(R.string.history_segment_end_next_days, formattedEnd, dayDelta)
                        } else {
                            formattedEnd
                        }
                    }
                    Text(
                        text = "$startText – $endText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (session.isManual) {
                    Text(
                        text = stringResource(R.string.history_session_manual_tag),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun formatDayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.history_today)
    today.minusDays(1) -> stringResource(R.string.history_yesterday)
    else -> {
        val pattern = stringResource(R.string.history_date_pattern)
        val locale = LocalConfiguration.current.locales[0]
        val formatter = remember(pattern, locale) { DateTimeFormatter.ofPattern(pattern, locale) }
        date.format(formatter)
    }
}

@WearPreviewDevices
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

@WearPreviewDevices
@Composable
private fun DayDetailScreenPreview() {
    val today = LocalDate.of(2026, 11, 28)
    PreciousTheme {
        DayDetailScreen(
            date = today,
            today = today,
            zoneId = ZoneId.of("UTC"),
            daySummary = DaySummary(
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
            onRemoveWearTime = {},
            onDeleteSession = {},
        )
    }
}
