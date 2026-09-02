package com.example.precioustracker.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    viewModel: TrackerViewModel,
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
    val progressPercentage = (uiState.progress * 100).toInt()
    val isDark = uiState.theme == GoalPreferences.THEME_DARK
    val successColor = if (isDark) AppColors.Success else AppColors.LightSuccess

    // Animations fluides pour le progrès et l'état
    val animatedProgress by animateFloatAsState(
        targetValue = uiState.progress,
        animationSpec = if (isAmbient) snap() else tween(durationMillis = 1500, easing = FastOutSlowInEasing),
        label = "progress",
    )

    val ringAlpha by animateFloatAsState(
        targetValue = if (isAmbient) 0.3f else if (isTracking) 1.0f else 0.4f,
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
            // --- Arrière-plan : L'Anneau de Progression (Simplifié en mode Ambiant) ---
            CircularProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxSize().padding(all = 2.dp),
                strokeWidth = if (isAmbient) 2.dp else 4.dp,
                colors = ProgressIndicatorDefaults.colors(
                    indicatorColor = if (isAmbient) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = ringAlpha)
                    } else if (isGoalReached) {
                        successColor
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = ringAlpha)
                    },
                    trackColor = if (isAmbient) Color.Transparent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                )
            )

            // --- Premier Plan : Informations et Contrôles ---
            ScalingLazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize().focusRequester(focusRequester),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                autoCentering = AutoCenteringParams(itemIndex = 1),
                userScrollEnabled = !isAmbient
            ) {
                item { Spacer(modifier = Modifier.height(24.dp)) }

                // Informations Hero (Temps & Progrès)
                item {
                    val statusText = when {
                        isGoalReached -> stringResource(R.string.tracker_goal_reached)
                        isPaused -> stringResource(R.string.tracker_status_paused)
                        isTracking -> stringResource(R.string.tracker_status_active)
                        else -> stringResource(R.string.tracker_status_ready)
                    }
                    
                    val a11yWearTime = stringResource(R.string.a11y_wear_time, hours.toInt(), minutes.toInt())
                    val a11yProgress = stringResource(R.string.a11y_progress_percentage, progressPercentage)

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .semantics(mergeDescendants = true) {
                                contentDescription = "$a11yProgress. $a11yWearTime. $statusText"
                            }
                    ) {
                        Text(
                            text = "$progressPercentage %",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isAmbient) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else if (isGoalReached) {
                                successColor
                            } else {
                                MaterialTheme.colorScheme.secondary
                            }
                        )
                        
                        AnimatedContent(targetState = durationText, label = "time_anim") { targetTime ->
                            Text(
                                text = targetTime,
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = 60.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = (-1).sp
                                ),
                                color = if (isAmbient) {
                                    MaterialTheme.colorScheme.onSurface
                                } else if (isGoalReached) {
                                    successColor
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                textAlign = TextAlign.Center
                            )
                        }

                        if (!isAmbient) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isGoalReached) successColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (!isAmbient) {
                    // Alerte Sécurité (Session Trop Longue)
                if (uiState.isSessionTooLong) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier.fillMaxWidth(0.9f).padding(vertical = 4.dp),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.tracker_session_too_long_title),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                    // Boutons d'Action Principaux
                    item {
                        val stopLabel = stringResource(R.string.tracker_action_stop)
                        Column(
                            modifier = Modifier.fillMaxWidth(0.9f).padding(top = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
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
                                    Box(modifier = Modifier.fillMaxWidth().align(Alignment.CenterVertically)) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_pause), 
                                            contentDescription = null, 
                                            modifier = Modifier.size(24.dp).align(Alignment.CenterStart)
                                        )
                                        Text(
                                            text = stringResource(R.string.tracker_action_pause),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .align(Alignment.Center),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else if (isPaused) {
                                Button(
                                    onClick = { viewModel.resumeTracking() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { role = Role.Button }
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth().align(Alignment.CenterVertically)) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_play), 
                                            contentDescription = null, 
                                            modifier = Modifier.size(24.dp).align(Alignment.CenterStart)
                                        )
                                        Text(
                                            text = stringResource(R.string.tracker_action_resume),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .align(Alignment.Center),
                                            textAlign = TextAlign.Center
                                        )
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
                                    Box(modifier = Modifier.fillMaxWidth().align(Alignment.CenterVertically)) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_stop), 
                                            contentDescription = null, 
                                            modifier = Modifier.size(24.dp).align(Alignment.CenterStart)
                                        )
                                        Text(
                                            text = stringResource(R.string.tracker_action_stop),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .align(Alignment.Center),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else if (!isGoalReached) {
                                Button(
                                    onClick = { viewModel.startTracking() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { role = Role.Button }
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth().align(Alignment.CenterVertically)) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_play), 
                                            contentDescription = null, 
                                            modifier = Modifier.size(24.dp).align(Alignment.CenterStart)
                                        )
                                        Text(
                                            text = stringResource(R.string.tracker_action_start),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .align(Alignment.Center),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Navigation Secondaire
                    item {
                        Button(onClick = onNavigateToHistory, colors = ButtonDefaults.filledTonalButtonColors(), modifier = Modifier.fillMaxWidth(0.9f).padding(top = 8.dp).semantics { contentDescription = a11yNavHistory }) {
                            Box(modifier = Modifier.fillMaxWidth().align(Alignment.CenterVertically)) {
                                Icon(
                                    imageVector = Icons.Default.History, 
                                    contentDescription = null, 
                                    modifier = Modifier.size(24.dp).align(Alignment.CenterStart)
                                )
                                Text(
                                    text = stringResource(R.string.tracker_nav_history),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.Center),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    item {
                        Button(onClick = onNavigateToSettings, colors = ButtonDefaults.filledTonalButtonColors(), modifier = Modifier.fillMaxWidth(0.9f).semantics { contentDescription = a11yNavSettings }) {
                            Box(modifier = Modifier.fillMaxWidth().align(Alignment.CenterVertically)) {
                                Icon(
                                    imageVector = Icons.Default.Settings, 
                                    contentDescription = null, 
                                    modifier = Modifier.size(24.dp).align(Alignment.CenterStart)
                                )
                                Text(
                                    text = stringResource(R.string.tracker_nav_settings),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.Center),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }
}
