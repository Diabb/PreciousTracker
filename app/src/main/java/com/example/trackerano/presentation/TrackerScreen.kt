package com.example.trackerano.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.wear.compose.material3.*
import com.example.trackerano.R
import com.example.trackerano.presentation.theme.AppColors
import java.util.Locale

/**
 * Écran principal de l'application (Tableau de bord).
 */
@Composable
fun TrackerScreen(
    viewModel: TrackingViewModel,
    onNavigateToHistory: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val haptic = LocalHapticFeedback.current
    
    val durationText by remember {
        derivedStateOf {
            val hours = uiState.totalDurationMillis / (1000 * 60 * 60)
            val minutes = (uiState.totalDurationMillis / (1000 * 60)) % 60
            String.format(Locale.getDefault(), "%02d:%02d", hours, minutes)
        }
    }
    
    val percentage by remember {
        derivedStateOf { (uiState.progress * 100).toInt() }
    }
    
    val isGoalReached = uiState.isGoalReached
    val isTracking = uiState.isTracking
    val isPaused = uiState.isPaused

    val animatedProgress by animateFloatAsState(
        targetValue = uiState.progress,
        animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
        label = "progress"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "tracking_animation")
    val ringAlpha by if (isTracking) {
        infiniteTransition.animateFloat(
            initialValue = 0.6f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1500, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ring_alpha"
        )
    } else {
        remember { mutableStateOf(1.0f) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier.fillMaxSize().padding(2.dp),
            startAngle = 135f,
            endAngle = 135f,
            strokeWidth = 8.dp,
            colors = ProgressIndicatorDefaults.colors(
                indicatorColor = when {
                    isGoalReached -> AppColors.Success
                    isTracking -> MaterialTheme.colorScheme.primary.copy(alpha = ringAlpha)
                    else -> MaterialTheme.colorScheme.primary
                },
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
            )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            // Boutons de navigation 48dp (Standard Accessibilité)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onNavigateToHistory,
                    modifier = Modifier.size(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Icon(Icons.Default.History, contentDescription = "Historique", modifier = Modifier.size(26.dp))
                }
                
                Button(
                    onClick = onNavigateToSettings,
                    modifier = Modifier.size(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Icon(Icons.Default.Settings, contentDescription = "Réglages", modifier = Modifier.size(26.dp))
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "$percentage %",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 26.sp
                ),
                color = if (isGoalReached) AppColors.Success else MaterialTheme.colorScheme.primary
            )

            AnimatedContent(
                targetState = durationText,
                transitionSpec = {
                    fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(300))
                },
                label = "duration_animation"
            ) { targetTime ->
                Text(
                    text = targetTime,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontWeight = FontWeight.Black,
                        fontSize = 54.sp,
                        letterSpacing = (-1).sp
                    ),
                    color = if (isGoalReached) AppColors.Success else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }

            val statusText = when {
                isGoalReached -> "MISSION ACCOMPLIE"
                isPaused -> "EN PAUSE"
                isTracking -> "SUIVI ACTIF"
                else -> "PRÊT"
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
                color = when {
                    isGoalReached -> AppColors.Success
                    isTracking -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Bouton central 80dp pour un confort maximal
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(80.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.toggleTracking()
                            },
                            onLongPress = {
                                if (isTracking || isPaused) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.stopTracking()
                                }
                            }
                        )
                    }
                    .background(
                        color = when {
                            isGoalReached -> AppColors.Success.copy(alpha = 0.2f)
                            isPaused -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        },
                        shape = CircleShape
                    )
            ) {
                if (isGoalReached) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Objectif atteint",
                        modifier = Modifier.size(36.dp),
                        tint = AppColors.Success
                    )
                } else {
                    Icon(
                        painter = painterResource(id = if (isTracking) R.drawable.ic_pause else R.drawable.ic_play),
                        contentDescription = if (isTracking) "Pause" else "Démarrer",
                        modifier = Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            
            if (isTracking || isPaused) {
                Text(
                    "Maintenir pour arrêter",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(top = 4.dp),
                    fontSize = 10.sp
                )
            }
        }
    }
}
