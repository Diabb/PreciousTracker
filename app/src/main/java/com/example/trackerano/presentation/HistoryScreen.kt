package com.example.trackerano.presentation

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.*
import androidx.wear.compose.foundation.rememberSwipeToDismissBoxState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import com.example.trackerano.presentation.theme.AppColors
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Écran d'historique affichant les résumés quotidiens du suivi.
 * Propose deux vues :
 * 1. Une liste chronologique des jours (ScalingLazyColumn).
 * 2. Un détail par jour affichant chaque session et permettant leur suppression.
 * 
 * Supporte le défilement rotatif (couronne de la montre).
 */
@Composable
fun HistoryScreen(viewModel: TrackingViewModel) {
    val history by viewModel.historyState.collectAsState()
    var selectedDate by remember { mutableStateOf<java.time.LocalDate?>(null) }
    
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }

    val swipeState = rememberSwipeToDismissBoxState()

    SwipeToDismissBox(
        state = swipeState,
        onDismissed = {
            if (selectedDate != null) {
                selectedDate = null
            }
        }
    ) { isBackground ->
        val screenDate = if (isBackground) null else selectedDate

        if (screenDate == null) {
            // VUE LISTE (Jours)
            val scrollState = rememberScalingLazyListState()
            val focusRequester = remember { FocusRequester() }
            val coroutineScope = rememberCoroutineScope()
            
            val today = remember { java.time.LocalDate.now() }
            val yesterday = remember { today.minusDays(1) }

            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
            }

            ScreenScaffold(scrollState = scrollState) { padding ->
                ScalingLazyColumn(
                    state = scrollState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .focusRequester(focusRequester)
                        .onRotaryScrollEvent {
                            coroutineScope.launch {
                                scrollState.scrollBy(it.verticalScrollPixels)
                            }
                            true
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        ListHeader {
                            Text(
                                "HISTORIQUE", 
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                    }

                    if (history.isEmpty()) {
                        item {
                            Text(
                                "Aucune donnée", 
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 20.dp)
                            )
                        }
                    }

                    items(history, key = { it.date }) { summary ->
                        val hours = summary.totalMillis / (1000 * 60 * 60)
                        val minutes = (summary.totalMillis / (1000 * 60)) % 60
                        
                        val dateText = when (summary.date) {
                            today -> "AUJOURD'HUI"
                            yesterday -> "HIER"
                            else -> summary.date.format(dateFormatter).uppercase()
                        }
                        
                        Card(
                            onClick = { selectedDate = summary.date },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = dateText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = String.format(Locale.getDefault(), "%02dh%02d", hours, minutes),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (summary.isGoalReached) AppColors.Success else MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                
                                Box(
                                    modifier = Modifier.size(36.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        progress = { summary.progress },
                                        modifier = Modifier.fillMaxSize(),
                                        strokeWidth = 4.dp,
                                        colors = ProgressIndicatorDefaults.colors(
                                            indicatorColor = if (summary.isGoalReached) AppColors.Success else MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                                        )
                                    )
                                    if (summary.isGoalReached) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = AppColors.Success
                                        )
                                    }
                                }
                                
                                Text(
                                    text = "${(summary.progress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        } else {
            // VUE DÉTAIL
            val dailySummary = history.find { it.date == screenDate }
            val scrollState = rememberScalingLazyListState()
            val focusRequester = remember { FocusRequester() }
            val coroutineScope = rememberCoroutineScope()
            
            val today = remember { java.time.LocalDate.now() }
            val yesterday = remember { today.minusDays(1) }

            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
            }

            ScreenScaffold(scrollState = scrollState) { padding ->
                ScalingLazyColumn(
                    state = scrollState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .focusRequester(focusRequester)
                        .onRotaryScrollEvent {
                            coroutineScope.launch {
                                scrollState.scrollBy(it.verticalScrollPixels)
                            }
                            true
                        },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    item {
                        ListHeader {
                            Text(
                                screenDate.format(dateFormatter), 
                                color = MaterialTheme.colorScheme.secondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    val sessions = dailySummary?.sessions ?: emptyList()

                    items(sessions, key = { it.sessionId }) { sessionSummary ->
                        val totalSessionMillis = sessionSummary.totalMillis
                        val sHours = totalSessionMillis / (1000 * 60 * 60)
                        val sMinutes = (totalSessionMillis / (1000 * 60)) % 60
                        
                        var showConfirmDelete by remember { mutableStateOf(false) }

                        Card(
                            onClick = { },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Session de ${sHours}h ${sMinutes}m",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center
                                )
                                
                                sessionSummary.segments.forEach { segment ->
                                    val start = timeFormatter.format(segment.startedAt.atZone(java.time.ZoneId.systemDefault()))
                                    val end = timeFormatter.format(segment.endedAt.atZone(java.time.ZoneId.systemDefault()))
                                    Text(
                                        text = "• $start - $end",
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                if (!showConfirmDelete) {
                                    Button(
                                        onClick = { showConfirmDelete = true },
                                        modifier = Modifier.padding(top = 4.dp).height(32.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                                    ) {
                                        Text("Supprimer", style = MaterialTheme.typography.labelSmall)
                                    }
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        Button(
                                            onClick = { viewModel.deleteSession(sessionSummary.sessionId); showConfirmDelete = false },
                                            modifier = Modifier.size(32.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                        ) { Text("OUI") }
                                        Button(
                                            onClick = { showConfirmDelete = false },
                                            modifier = Modifier.size(32.dp)
                                        ) { Text("NON") }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}
