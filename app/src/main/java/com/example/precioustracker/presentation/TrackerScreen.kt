package com.example.precioustracker.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.*
import com.example.precioustracker.R
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.presentation.theme.AppColors
import java.util.Locale

/**
 * Écran principal : Tableau de bord de suivi quotidien.
 * Affiche l'anneau de progression héroïque et les contrôles de session.
 */
@Composable
fun TrackerScreen(
    viewModel: TrackingViewModel,
    isAmbient: Boolean,
    onNavigateToHistory: () -> Unit,
    onNavigateToSettings: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }
    
    // Formattage du temps
    val hours = uiState.totalDurationMillis / (1000 * 60 * 60)
    val minutes = (uiState.totalDurationMillis / (1000 * 60)) % 60
    val durationText by remember(uiState.totalDurationMillis) {
        derivedStateOf { String.format(Locale.getDefault(), "%02d:%02d", hours, minutes) }
    }
    
    val isGoalReached = uiState.isGoalReached
    val isTracking = uiState.isTracking
    val isPaused = uiState.isPaused
    val isDark = uiState.theme == GoalPreferences.THEME_DARK
    val successColor = if (isDark) AppColors.Success else AppColors.LightSuccess

    // Animations fluides pour le progrès et l'état
    val animatedProgress by animateFloatAsState(
        targetValue = uiState.progress,
        animationSpec = if (isAmbient) snap() else tween(durationMillis = 1500, easing = FastOutSlowInEasing),
        label = "progress"
    )

    val ringAlpha by animateFloatAsState(
        targetValue = if (isAmbient) 0.5f else if (isTracking) 1.0f else 0.4f,
        animationSpec = if (isAmbient) snap() else tween(600),
        label = "ring_alpha"
    )

    val a11yNavHistory = stringResource(R.string.a11y_nav_history)
    val a11yNavSettings = stringResource(R.string.a11y_nav_settings)

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    ScreenScaffold(scrollState = scrollState) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            // --- Arrière-plan : L'Anneau de Progression ---
            CircularProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxSize().padding(all = 2.dp),
                strokeWidth = 4.dp,
                colors = ProgressIndicatorDefaults.colors(
                    indicatorColor = if (isGoalReached) successColor else MaterialTheme.colorScheme.primary.copy(alpha = ringAlpha),
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                )
            )

            // --- Premier Plan : Informations et Contrôles ---
            ScalingLazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize().focusRequester(focusRequester),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                autoCentering = AutoCenteringParams(itemIndex = 1)
            ) {
                item { Spacer(modifier = Modifier.height(24.dp)) }

                // 1. LE HERO (Temps et Statut)
                item {
                    val statusText = when {
                        isGoalReached -> stringResource(R.string.tracker_goal_reached)
                        isPaused -> stringResource(R.string.tracker_status_paused)
                        isTracking -> stringResource(R.string.tracker_status_active)
                        else -> stringResource(R.string.tracker_status_ready)
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                            contentDescription = "${(uiState.progress * 100).toInt()} %. $durationText. $statusText"
                        }
                    ) {
                        AnimatedContent(targetState = durationText, label = "time_anim") { targetTime ->
                            Text(
                                text = targetTime,
                                style = MaterialTheme.typography.displayLarge,
                                color = if (isGoalReached) successColor else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }

                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isGoalReached) successColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Alerte Sécurité (Session Trop Longue)
                if (uiState.isSessionTooLong) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Text(
                                stringResource(R.string.tracker_session_too_long_title),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // 2. BOUTONS D'ACTION (Pill standard MD3)
                item {
                    val stopLabel = stringResource(R.string.tracker_action_stop)
                    Column(
                        modifier = Modifier.fillMaxWidth(0.9f).padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (isTracking) {
                            Button(
                                onClick = { 
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.pauseTracking() 
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics {
                                        role = Role.Button
                                        customActions = listOf(
                                            CustomAccessibilityAction(stopLabel) {
                                                viewModel.stopTracking()
                                                true
                                            }
                                        )
                                    }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(R.drawable.ic_pause), contentDescription = null, modifier = Modifier.size(24.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.tracker_action_pause))
                                }
                            }
                        } else if (isPaused) {
                            Button(
                                onClick = { viewModel.resumeTracking() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { role = Role.Button }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(24.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.tracker_action_resume))
                                }
                            }
                            Button(
                                onClick = { viewModel.stopTracking() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { role = Role.Button }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(24.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.tracker_action_stop))
                                }
                            }
                        } else if (!isGoalReached) {
                            Button(
                                onClick = { viewModel.startTracking() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { role = Role.Button }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(24.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.tracker_action_start))
                                }
                            }
                        }
                    }
                }

                // 3. NAVIGATION SECONDAIRE
                item {
                    Button(onClick = onNavigateToHistory, colors = ButtonDefaults.filledTonalButtonColors(), modifier = Modifier.fillMaxWidth(0.9f).padding(top = 12.dp).semantics { contentDescription = a11yNavHistory }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.tracker_nav_history))
                        }
                    }
                }

                item {
                    Button(onClick = onNavigateToSettings, colors = ButtonDefaults.filledTonalButtonColors(), modifier = Modifier.fillMaxWidth(0.9f).semantics { contentDescription = a11yNavSettings }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.tracker_nav_settings))
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(20.dp)) }
            }
        }
    }
}
