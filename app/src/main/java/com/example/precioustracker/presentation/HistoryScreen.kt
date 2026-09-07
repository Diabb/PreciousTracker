package com.example.precioustracker.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.example.precioustracker.R
import com.example.precioustracker.domain.DurationFormatter
import com.example.precioustracker.presentation.theme.AppColors
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Écran principal de l'historique : Liste des 30 derniers jours.
 */
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    isAmbient: Boolean,
    onNavigateToDetail: (java.time.LocalDate) -> Unit,
    onAddManual: () -> Unit,
) {
    val history by viewModel.historyState.collectAsState()
    val themeMode by viewModel.themeState.collectAsState()
    val now by viewModel.now.collectAsState()
    val goalHours by viewModel.goalHours.collectAsState()
    val currentStreak by viewModel.currentStreak.collectAsState()
    val isDark = themeMode == com.example.precioustracker.data.GoalPreferences.THEME_DARK
    val successColor = if (isDark) AppColors.Success else AppColors.LightSuccess
    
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
        onAddManual = onAddManual
    )
}

/**
 * Écran de détail : Visualisation des sessions et segments pour un jour précis.
 */
@Composable
fun HistoryDetailScreen(
    viewModel: HistoryViewModel,
    isAmbient: Boolean,
    dateString: String,
) {
    val history by viewModel.historyState.collectAsState()
    val now by viewModel.now.collectAsState()
    val date = remember(dateString) { java.time.LocalDate.parse(dateString) }
    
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
    history: List<com.example.precioustracker.domain.DailyTrackingSummary>,
    dateFormatter: DateTimeFormatter,
    successColor: androidx.compose.ui.graphics.Color,
    now: java.time.Instant,
    goalHours: Int,
    currentStreak: Int,
    isAmbient: Boolean,
    onDateSelected: (java.time.LocalDate) -> Unit,
    onAddManual: () -> Unit,
) {
    val scrollState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }
    val today = remember(now) { now.atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
    val yesterday = remember(today) { today.minusDays(1) }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    ScreenScaffold(scrollState = scrollState) { padding ->
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            ScalingLazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize().padding(padding).focusRequester(focusRequester),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                userScrollEnabled = !isAmbient
            ) {
            item {
                ListHeader {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.history_title), 
                            style = MaterialTheme.typography.labelMedium, 
                            color = if (isAmbient) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                        )
                        
                        if (!isAmbient) {
                            IconButton(
                                onClick = onAddManual,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = stringResource(R.string.a11y_add_manual),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.history_streak, currentStreak),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    )
                }
            }

            if (history.isEmpty()) {
                item {
                    Text(stringResource(R.string.history_no_data), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 20.dp))
                }
            }

            items(history, key = { it.date }) { summary ->
                val totalMillis = if (summary.date == today) {
                    summary.sessions.sumOf { session ->
                        session.segments.sumOf { seg -> (seg.endedAt ?: now).toEpochMilli() - seg.startedAt.toEpochMilli() }
                    }
                } else {
                    summary.totalMillis
                }

                val totalMinutes = totalMillis / 60000
                val dateText = when (summary.date) {
                    today -> stringResource(R.string.history_today)
                    yesterday -> stringResource(R.string.history_yesterday)
                    else -> summary.date.format(dateFormatter).uppercase()
                }
                
                val a11ySummary = stringResource(R.string.a11y_wear_time, (totalMinutes / 60).toInt(), (totalMinutes % 60).toInt())
                val progress = if (summary.date == today) {
                    (totalMillis.toFloat() / (goalHours * 3600000f)).coerceIn(0f, 1.0f)
                } else {
                    summary.progress
                }

                val a11yProgress = stringResource(R.string.a11y_progress_percentage, (progress * 100).toInt())

                Card(
                    onClick = { if (!isAmbient) onDateSelected(summary.date) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).semantics(mergeDescendants = true) { contentDescription = "$dateText. $a11ySummary" },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = dateText, 
                            style = MaterialTheme.typography.labelSmall, 
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = DurationFormatter.formatHoursMinutes(totalMillis), 
                            style = MaterialTheme.typography.titleLarge, 
                            color = if (isAmbient) {
                                MaterialTheme.colorScheme.onSurface
                            } else if (summary.isGoalReached) {
                                successColor
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        
                        Box(modifier = Modifier.size(24.dp).padding(top = 4.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxSize().semantics { contentDescription = a11yProgress },
                                strokeWidth = if (isAmbient) 1.dp else 3.dp,
                                colors = ProgressIndicatorDefaults.colors(
                                    indicatorColor = if (isAmbient) {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                    } else if (summary.isGoalReached) {
                                        successColor
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }, 
                                    trackColor = if (isAmbient) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                                )
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}
}

@Composable
private fun HistoryDetailContent(
    dateText: String,
    summary: com.example.precioustracker.domain.DailyTrackingSummary?,
    now: java.time.Instant,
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
                userScrollEnabled = !isAmbient
            ) {
            item {
                ListHeader {
                    Text(
                        text = dateText, 
                        color = if (isAmbient) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary, 
                        textAlign = TextAlign.Center, 
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            val sessions = summary?.sessions ?: emptyList()

            items(sessions, key = { it.sessionId }) { sessionSummary ->
                val hasActiveSegment = sessionSummary.segments.any { it.endedAt == null }
                val totalMillis = if (hasActiveSegment) {
                    sessionSummary.segments.sumOf { seg -> (seg.endedAt ?: now).toEpochMilli() - seg.startedAt.toEpochMilli() }
                } else sessionSummary.totalMillis

                var showConfirmDelete by remember { mutableStateOf(value = false) }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = DurationFormatter.formatVerbose(totalMillis), 
                            style = MaterialTheme.typography.labelMedium, 
                            color = if (isAmbient) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary, 
                            textAlign = TextAlign.Center
                        )
                        
                        sessionSummary.segments.forEach { segment ->
                            val start = timeFormatter.format(segment.startedAt.atZone(java.time.ZoneId.systemDefault()))
                            val end = timeFormatter.format((segment.endedAt ?: now).atZone(java.time.ZoneId.systemDefault()))
                            Text(
                                text = "• $start - $end", 
                                style = MaterialTheme.typography.labelSmall, 
                                textAlign = TextAlign.Center,
                                color = if (isAmbient) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (!isAmbient) {
                            if (!showConfirmDelete) {
                                Button(
                                    onClick = { showConfirmDelete = true },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    modifier = Modifier.padding(top = 4.dp).height(48.dp).fillMaxWidth(0.8f),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)
                                ) {
                                    Text(
                                        text = stringResource(R.string.history_delete_button),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    Button(
                                        onClick = { onDeleteSession(sessionSummary.sessionId); showConfirmDelete = false }, 
                                        modifier = Modifier.size(48.dp), 
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                                    ) {
                                        Icon(imageVector = Icons.Default.Check, contentDescription = stringResource(R.string.history_confirm_yes), modifier = Modifier.size(24.dp))
                                    }
                                    Button(
                                        onClick = { showConfirmDelete = false }, 
                                        modifier = Modifier.size(48.dp), 
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurface)
                                    ) {
                                        Icon(imageVector = Icons.Default.Close, contentDescription = stringResource(R.string.history_confirm_no), modifier = Modifier.size(24.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}
}
