package com.example.precioustracker.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.example.precioustracker.R
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.domain.DurationFormatter
import com.example.precioustracker.presentation.theme.AppColors
import java.time.ZoneId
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
    val durationText by remember(uiState.sessionWearDurationMillis) {
        derivedStateOf { DurationFormatter.formatHoursMinutes(uiState.sessionWearDurationMillis) }
    }
    
    val estimatedEnd = uiState.estimatedEndAt
    val estimatedEndTimeText by remember(estimatedEnd, uiState.now) {
        derivedStateOf {
            estimatedEnd?.let { end ->
                val zone = ZoneId.systemDefault()
                val endZoned = end.atZone(zone)
                val nowZoned = uiState.now.atZone(zone)
                val timeStr = String.format(Locale.getDefault(), "%02d:%02d", endZoned.hour, endZoned.minute)
                if (endZoned.toLocalDate() != nowZoned.toLocalDate()) {
                    "$timeStr (+1j)"
                } else {
                    timeStr
                }
            }
        }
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
                    
                    val totalMinutes = uiState.sessionWearDurationMillis / 60000
                    val a11yWearTime = stringResource(R.string.a11y_wear_time, (totalMinutes / 60).toInt(), (totalMinutes % 60).toInt())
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
                                    fontSize = 52.sp,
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
                            estimatedEndTimeText?.let { endText ->
                                Text(
                                    text = stringResource(R.string.tracker_estimated_end, endText),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                if (!isAmbient) {
                    // Alerte Sécurité (Session Trop Longue)
                if (uiState.isSessionTooLong) {
                    item {
                        val a11yTooLong = stringResource(R.string.a11y_session_too_long)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier
                                .fillMaxWidth(0.9f)
                                .padding(vertical = 4.dp)
                                .semantics { contentDescription = a11yTooLong },
                            contentPadding = PaddingValues(8.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.tracker_session_too_long_title),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.tracker_session_too_long_desc),
                                    style = MaterialTheme.typography.labelSmall,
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
                                        },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_pause),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                ) {
                                    Text(
                                        text = stringResource(R.string.tracker_action_pause),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            } else if (isPaused) {
                                Button(
                                    onClick = { viewModel.resumeTracking() },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_play),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { role = Role.Button }
                                ) {
                                    Text(
                                        text = stringResource(R.string.tracker_action_resume),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                Button(
                                    onClick = { viewModel.stopTracking() },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_stop),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { role = Role.Button }
                                ) {
                                    Text(
                                        text = stringResource(R.string.tracker_action_stop),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            } else if (!isGoalReached) {
                                Button(
                                    onClick = { viewModel.startTracking() },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_play),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { role = Role.Button }
                                ) {
                                    Text(
                                        text = stringResource(R.string.tracker_action_start),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    // Navigation Secondaire
                    item {
                        Button(
                            onClick = onNavigateToHistory,
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(),
                            modifier = Modifier.fillMaxWidth(0.9f).padding(top = 8.dp).semantics { contentDescription = a11yNavHistory }
                        ) {
                            Text(
                                text = stringResource(R.string.tracker_nav_history),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    item {
                        Button(
                            onClick = onNavigateToSettings,
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(),
                            modifier = Modifier.fillMaxWidth(0.9f).semantics { contentDescription = a11yNavSettings }
                        ) {
                            Text(
                                text = stringResource(R.string.tracker_nav_settings),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }
}
