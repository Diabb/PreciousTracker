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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.lerp
import androidx.wear.compose.material3.*
import com.example.trackerano.R
import com.example.trackerano.presentation.theme.AppColors
import java.util.Locale

/**
 * Écran principal de l'application (Tableau de bord).
 * Affiche la progression actuelle via une jauge circulaire "Hero" et permet de
 * contrôler le suivi (Démarrer/Pause/Stop).
 * 
 * Optimisé pour Wear OS avec un support du retour haptique et des animations fluides.
 */
@Composable
fun TrackerScreen(viewModel: TrackingViewModel) {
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

    // Animation de l'anneau quand on track (subtile)
    val infiniteTransition = rememberInfiniteTransition(label = "tracking_animation")
    val ringAlpha by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_alpha"
    )

    ScreenScaffold {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            // L'anneau le long de la bordure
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
                modifier = Modifier.fillMaxSize().padding(top = 16.dp)
            ) {
                // 1. LE POURCENTAGE (Haut)
                Text(
                    text = "$percentage %",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold, // Plus affirmé (Expressive)
                        fontSize = 30.sp
                    ),
                    color = if (isGoalReached) AppColors.Success else MaterialTheme.colorScheme.primary // Plus de couleur
                )

                Spacer(modifier = Modifier.height(4.dp))

                // 2. LE TEMPS (Héros au centre)
                AnimatedContent(
                    targetState = durationText,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(300))
                    },
                    label = "duration_animation"
                ) { targetTime ->
                    Text(
                        text = targetTime,
                        style = MaterialTheme.typography.displayLarge.copy( // Utilisation de displayLarge (Expressive)
                            fontWeight = FontWeight.Black,
                            fontSize = 58.sp,
                            letterSpacing = (-1).sp // Plus serré pour le look moderne
                        ),
                        color = if (isGoalReached) AppColors.Success else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                }

                // 3. STATUT
                val statusText = when {
                    isGoalReached -> "MISSION ACCOMPLIE" // Texte plus épique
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

                Spacer(modifier = Modifier.height(14.dp))

                // 4. BOUTON UNIQUE AVEC LONG PRESS POUR STOP
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize() // Garantit la zone tactile de 48dp min
                        .size(72.dp)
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
                        modifier = Modifier.padding(top = 4.dp)
                    )
                } else {
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }
    }
}
