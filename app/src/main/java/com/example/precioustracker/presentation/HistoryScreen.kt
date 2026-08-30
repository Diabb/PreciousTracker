package com.example.precioustracker.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.*
import com.example.precioustracker.R
import com.example.precioustracker.presentation.theme.AppColors
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Écran principal de l'historique : Liste des 30 derniers jours.
 */
@Composable
fun HistoryScreen(
    viewModel: TrackingViewModel,
    onNavigateToDetail: (java.time.LocalDate) -> Unit,
    onNavigateToAddManual: () -> Unit,
) {
    val history by viewModel.historyState.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val isDark = uiState.theme == com.example.precioustracker.data.GoalPreferences.THEME_DARK
    val successColor = if (isDark) AppColors.Success else AppColors.LightSuccess
    
    val datePattern = stringResource(R.string.history_date_pattern)
    val dateFormatter = remember(datePattern) { DateTimeFormatter.ofPattern(datePattern, Locale.getDefault()) }

    HistoryListContent(
        history = history,
        dateFormatter = dateFormatter,
        successColor = successColor,
        now = uiState.now,
        onDateSelected = onNavigateToDetail,
        onAddManual = onNavigateToAddManual
    )
}

/**
 * Écran de détail : Visualisation des sessions et segments pour un jour précis.
 */
@Composable
fun HistoryDetailScreen(
    viewModel: TrackingViewModel,
    dateString: String,
) {
    val history by viewModel.historyState.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val date = remember(dateString) { java.time.LocalDate.parse(dateString) }
    
    val datePattern = stringResource(R.string.history_date_pattern)
    val dateFormatter = remember(datePattern) { DateTimeFormatter.ofPattern(datePattern, Locale.getDefault()) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }

    val dailySummary = history.find { it.date == date }
    
    HistoryDetailContent(
        dateText = date.format(dateFormatter),
        summary = dailySummary,
        now = uiState.now,
        timeFormatter = timeFormatter,
        onDeleteSession = viewModel::deleteSession,
    )
}

@Composable
private fun HistoryListContent(
    history: List<com.example.precioustracker.domain.DailyTrackingSummary>,
    dateFormatter: DateTimeFormatter,
    successColor: androidx.compose.ui.graphics.Color,
    now: java.time.Instant,
    onDateSelected: (java.time.LocalDate) -> Unit,
    onAddManual: () -> Unit,
) {
    val scrollState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }
    val today = remember(now) { now.atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
    val yesterday = remember(today) { today.minusDays(1) }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScalingLazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize().focusRequester(focusRequester),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            color = MaterialTheme.colorScheme.primary
                        )
                        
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

            if (history.isEmpty()) {
                item {
                    Text(stringResource(R.string.history_no_data), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 20.dp))
                }
            }

            items(history, key = { it.date }) { summary ->
                // Recalcul dynamique pour le jour actuel si une session est active
                val totalMillis = if (summary.date == today) {
                    summary.sessions.sumOf { session ->
                        session.segments.sumOf { seg -> (seg.endedAt ?: now).toEpochMilli() - seg.startedAt.toEpochMilli() }
                    }
                } else {
                    summary.totalMillis
                }

                val hours = totalMillis / (1000 * 60 * 60)
                val minutes = (totalMillis / (1000 * 60)) % 60
                val dateText = when (summary.date) {
                    today -> stringResource(R.string.history_today)
                    yesterday -> stringResource(R.string.history_yesterday)
                    else -> summary.date.format(dateFormatter).uppercase()
                }
                
                val a11ySummary = stringResource(R.string.a11y_wear_time, hours.toInt(), minutes.toInt())
                val progress = if (summary.date == today) {
                    (totalMillis.toFloat() / (com.example.precioustracker.data.GoalPreferences.DEFAULT_GOAL_HOURS * 3600000f)).coerceIn(0f, 1.2f)
                } else summary.progress

                val a11yProgress = stringResource(R.string.a11y_progress_percentage, (progress * 100).toInt())

                Card(
                    onClick = { onDateSelected(summary.date) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).semantics(mergeDescendants = true) { contentDescription = "$dateText. $a11ySummary" },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = dateText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = stringResource(R.string.history_total_duration_format, hours.toInt(), minutes.toInt()), style = MaterialTheme.typography.titleLarge, color = if (summary.isGoalReached) successColor else MaterialTheme.colorScheme.primary)
                        
                        Box(modifier = Modifier.size(24.dp).padding(top = 4.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxSize().semantics { contentDescription = a11yProgress },
                                strokeWidth = 3.dp,
                                colors = ProgressIndicatorDefaults.colors(indicatorColor = if (summary.isGoalReached) successColor else MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f))
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun HistoryDetailContent(
    dateText: String,
    summary: com.example.precioustracker.domain.DailyTrackingSummary?,
    now: java.time.Instant,
    timeFormatter: DateTimeFormatter,
    onDeleteSession: (Long) -> Unit,
) {
    val scrollState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScalingLazyColumn(state = scrollState, modifier = Modifier.fillMaxSize().focusRequester(focusRequester), horizontalAlignment = Alignment.CenterHorizontally) {
            item {
                ListHeader {
                    Text(dateText, color = MaterialTheme.colorScheme.secondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }

            val sessions = summary?.sessions ?: emptyList()

            items(sessions, key = { it.sessionId }) { sessionSummary ->
                val hasActiveSegment = sessionSummary.segments.any { it.endedAt == null }
                val totalMillis = if (hasActiveSegment) {
                    sessionSummary.segments.sumOf { seg -> (seg.endedAt ?: now).toEpochMilli() - seg.startedAt.toEpochMilli() }
                } else sessionSummary.totalMillis

                val sHours = totalMillis / (1000 * 60 * 60)
                val sMinutes = (totalMillis / (1000 * 60)) % 60
                var showConfirmDelete by remember { mutableStateOf(value = false) }

                Card(onClick = { }, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = stringResource(R.string.history_session_duration_format, sHours, sMinutes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                        
                        sessionSummary.segments.forEach { segment ->
                            val start = timeFormatter.format(segment.startedAt.atZone(java.time.ZoneId.systemDefault()))
                            val end = timeFormatter.format((segment.endedAt ?: now).atZone(java.time.ZoneId.systemDefault()))
                            Text(text = "• $start - $end", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        }

                        if (!showConfirmDelete) {
                            Button(onClick = { showConfirmDelete = true }, modifier = Modifier.padding(top = 4.dp).height(32.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)) {
                                Text(stringResource(R.string.history_delete_button), style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                                Button(onClick = { onDeleteSession(sessionSummary.sessionId); showConfirmDelete = false }, modifier = Modifier.size(40.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) {
                                    Icon(imageVector = Icons.Default.Check, contentDescription = stringResource(R.string.history_confirm_yes), modifier = Modifier.size(24.dp))
                                }
                                Button(onClick = { showConfirmDelete = false }, modifier = Modifier.size(40.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurface)) {
                                    Icon(imageVector = Icons.Default.Close, contentDescription = stringResource(R.string.history_confirm_no), modifier = Modifier.size(24.dp))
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
