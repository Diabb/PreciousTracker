package com.diabb.precioustracker.presentation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import com.diabb.precioustracker.presentation.theme.Motion
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.diabb.precioustracker.R
import com.diabb.precioustracker.domain.DailyTrackingSummary
import com.diabb.precioustracker.domain.DurationFormatter
import com.diabb.precioustracker.domain.SegmentDaySummary
import com.diabb.precioustracker.domain.SessionDaySummary
import com.diabb.precioustracker.presentation.theme.LocalSuccessColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Écran principal de l'historique : Liste des 30 derniers jours.
 */
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    isAmbient: Boolean,
    onNavigateToDetail: (LocalDate) -> Unit,
    onAddManual: () -> Unit,
) {
    val history by viewModel.historyState.collectAsState()
    val now by viewModel.now.collectAsState()
    val goalHours by viewModel.goalHours.collectAsState()
    val currentStreak by viewModel.currentStreak.collectAsState()
    val successColor = LocalSuccessColors.current.success

    val datePattern = stringResource(R.string.history_date_pattern)
    val dateFormatter = remember(datePattern) { DateTimeFormatter.ofPattern(datePattern, Locale.getDefault()) }

    HistoryListContent(
        history = history,
        dateFormatter = dateFormatter,
        successColor = successColor,
        now = now,
        goalHours = goalHours,
        currentStreak = currentStreak,
        isAmbient = isAmbient,
        onDateSelected = onNavigateToDetail,
        onAddManual = onAddManual,
    )
}

/**
 * Écran de détail d'un jour donné de l'historique.
 */
@Composable
fun HistoryDetailScreen(
    viewModel: HistoryViewModel,
    isAmbient: Boolean,
    dateString: String,
) {
    val history by viewModel.historyState.collectAsState()
    val now by viewModel.now.collectAsState()
    val date = remember(dateString) { LocalDate.parse(dateString) }

    val datePattern = stringResource(R.string.history_date_pattern)
    val dateFormatter = remember(datePattern) { DateTimeFormatter.ofPattern(datePattern, Locale.getDefault()) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }

    val dailySummary = history.find { it.date == date }

    HistoryDetailContent(
        dateText = date.format(dateFormatter),
        summary = dailySummary,
        now = now,
        timeFormatter = timeFormatter,
        isAmbient = isAmbient,
        onDeleteSession = viewModel::deleteSession,
    )
}

@Composable
private fun HistoryListContent(
    history: List<DailyTrackingSummary>,
    dateFormatter: DateTimeFormatter,
    successColor: Color,
    now: Instant,
    goalHours: Int,
    currentStreak: Int,
    isAmbient: Boolean,
    onDateSelected: (LocalDate) -> Unit,
    onAddManual: () -> Unit,
) {
    val scrollState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }
    val today = remember(now) { now.atZone(ZoneId.systemDefault()).toLocalDate() }
    val yesterday = remember(today) { today.minusDays(1) }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    ScreenScaffold(scrollState = scrollState) { padding ->
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            ScalingLazyColumn(
                state = scrollState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .focusRequester(focusRequester),
                horizontalAlignment = Alignment.CenterHorizontally,
                userScrollEnabled = !isAmbient,
            ) {
                item {
                    ListHeader {
                        Text(
                            text = stringResource(R.string.history_title),
                            color = if (isAmbient) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (currentStreak > 0) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            modifier = Modifier
                                .fillMaxWidth(0.9f)
                                .padding(vertical = 2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = if (isAmbient) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.history_streak, currentStreak),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAmbient) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                if (history.isEmpty()) {
                    item {
                        Crossfade(
                            targetState = history.isEmpty(),
                            animationSpec = if (isAmbient) snap() else Motion.defaultSpring,
                            label = "history_empty_crossfade",
                        ) { isEmpty ->
                            if (isEmpty) {
                                Text(
                                    text = stringResource(R.string.history_no_data),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                )
                            }
                        }
                    }
                } else {
                    items(history, key = { it.date.toString() }) { summary ->
                        HistoryDayRow(
                            summary = summary,
                            goalHours = goalHours,
                            isToday = summary.date == today,
                            isYesterday = summary.date == yesterday,
                            dateFormatter = dateFormatter,
                            successColor = successColor,
                            isAmbient = isAmbient,
                            onClick = { onDateSelected(summary.date) },
                        )
                    }
                }

                if (!isAmbient) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        val a11yAdd = stringResource(R.string.a11y_add_manual)
                        CompactButton(
                            onClick = onAddManual,
                            colors = ButtonDefaults.filledTonalButtonColors(),
                            modifier = Modifier.padding(bottom = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = a11yAdd,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryDayRow(
    summary: DailyTrackingSummary,
    goalHours: Int,
    isToday: Boolean,
    isYesterday: Boolean,
    dateFormatter: DateTimeFormatter,
    successColor: Color,
    isAmbient: Boolean,
    onClick: () -> Unit,
) {
    val isGoalReached = summary.totalMillis >= (goalHours * 3600 * 1000L)
    val displayDate = when {
        isToday -> stringResource(R.string.history_today)
        isYesterday -> stringResource(R.string.history_yesterday)
        else -> summary.date.format(dateFormatter)
    }
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isAmbient) {
                MaterialTheme.colorScheme.surfaceContainer
            } else if (isGoalReached) {
                successColor.copy(alpha = 0.2f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ),
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .padding(vertical = 2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isGoalReached) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = if (isAmbient) MaterialTheme.colorScheme.onSurface else successColor,
                        modifier = Modifier.size(16.dp).padding(end = 4.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp).padding(end = 4.dp),
                    )
                }
                Text(
                    text = displayDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                )
            }
            Text(
                text = DurationFormatter.formatHoursMinutes(summary.totalMillis),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isAmbient) {
                    MaterialTheme.colorScheme.onSurface
                } else if (isGoalReached) {
                    successColor
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun HistoryDetailContent(
    dateText: String,
    summary: DailyTrackingSummary?,
    now: Instant,
    timeFormatter: DateTimeFormatter,
    isAmbient: Boolean,
    onDeleteSession: (Long) -> Unit,
) {
    val scrollState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    ScreenScaffold(scrollState = scrollState) { padding ->
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            ScalingLazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize().padding(padding).focusRequester(focusRequester),
                horizontalAlignment = Alignment.CenterHorizontally,
                userScrollEnabled = !isAmbient,
            ) {
                item {
                    ListHeader {
                        Text(
                            text = dateText,
                            color = if (isAmbient) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                val sessions = summary?.sessions ?: emptyList()

                items(sessions, key = { it.sessionId }) { sessionSummary ->
                    HistorySessionCard(
                        sessionSummary = sessionSummary,
                        now = now,
                        timeFormatter = timeFormatter,
                        isAmbient = isAmbient,
                        onDeleteSession = onDeleteSession,
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionDayTimeline(
    segments: List<SegmentDaySummary>,
    now: Instant,
) {
    val zone = ZoneId.systemDefault()
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth(0.85f)
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)),
    ) {
        val totalWidth = maxWidth
        segments.forEach { seg ->
            val segStart = seg.startedAt.atZone(zone)
            val segEnd = (seg.endedAt ?: now).atZone(zone)
            val startFrac = ((segStart.hour * 3600 + segStart.minute * 60 + segStart.second) / 86400f).coerceIn(0f, 1f)
            val endFrac = ((segEnd.hour * 3600 + segEnd.minute * 60 + segEnd.second) / 86400f).coerceIn(0f, 1f)
            val widthFrac = (endFrac - startFrac).coerceAtLeast(0.02f)

            val leftPadding = totalWidth * startFrac
            val barWidth = totalWidth * widthFrac

            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(start = leftPadding)
                    .width(barWidth)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
private fun HistorySessionCard(
    sessionSummary: SessionDaySummary,
    now: Instant,
    timeFormatter: DateTimeFormatter,
    isAmbient: Boolean,
    onDeleteSession: (Long) -> Unit,
) {
    val hasActiveSegment = sessionSummary.segments.any { it.endedAt == null }
    val totalMillis = if (hasActiveSegment) {
        sessionSummary.segments.sumOf { seg -> (seg.endedAt ?: now).toEpochMilli() - seg.startedAt.toEpochMilli() }
    } else {
        sessionSummary.totalMillis
    }
    var showConfirmDelete by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = DurationFormatter.formatVerbose(totalMillis),
                style = MaterialTheme.typography.labelMedium,
                color = if (isAmbient) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(4.dp))
            SessionDayTimeline(segments = sessionSummary.segments, now = now)
            Spacer(modifier = Modifier.height(4.dp))

            sessionSummary.segments.forEach { segment ->
                val start = timeFormatter.format(segment.startedAt.atZone(ZoneId.systemDefault()))
                val end = timeFormatter.format((segment.endedAt ?: now).atZone(ZoneId.systemDefault()))
                Text(
                    text = "• $start - $end",
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    color = if (isAmbient) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            }

            if (!isAmbient) {
                if (showConfirmDelete) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompactButton(
                            onClick = {
                                onDeleteSession(sessionSummary.sessionId)
                                showConfirmDelete = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        ) {
                            Text(
                                text = stringResource(R.string.history_confirm_yes),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        CompactButton(
                            onClick = { showConfirmDelete = false },
                            colors = ButtonDefaults.filledTonalButtonColors(),
                        ) {
                            Text(
                                text = stringResource(R.string.history_confirm_no),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                } else {
                    CompactButton(
                        onClick = { showConfirmDelete = true },
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.history_delete_button),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}
