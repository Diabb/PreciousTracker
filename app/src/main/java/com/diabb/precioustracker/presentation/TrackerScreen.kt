package com.diabb.precioustracker.presentation

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import com.diabb.precioustracker.presentation.theme.Motion
import com.diabb.precioustracker.presentation.theme.rememberReducedMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonColors
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.diabb.precioustracker.R
import com.diabb.precioustracker.domain.DurationFormatter
import com.diabb.precioustracker.presentation.theme.LocalSuccessColors
import java.time.Instant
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
    val scrollState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }

    val durationText by remember(uiState.sessionWearDurationMillis) {
        derivedStateOf { DurationFormatter.formatHoursMinutes(uiState.sessionWearDurationMillis) }
    }

    val estimatedEnd = uiState.estimatedEndAt
    val nextDayFormat = stringResource(R.string.tracker_next_day_suffix)
    val estimatedEndTimeText by remember(estimatedEnd, uiState.now, nextDayFormat) {
        derivedStateOf { estimatedEnd.formatEstimatedEndTime(uiState.now, nextDayFormat) }
    }

    val successColor = LocalSuccessColors.current.success
    val reduceMotion = rememberReducedMotion()
    val noAnim = isAmbient || reduceMotion

    val animatedProgress by animateFloatAsState(
        targetValue = uiState.progress,
        animationSpec = if (noAnim) snap() else Motion.gentleSpring,
        label = "progress",
    )

    val ringAlpha by animateFloatAsState(
        targetValue = if (isAmbient) 0.3f else if (uiState.isTracking) 1.0f else 0.4f,
        animationSpec = if (noAnim) snap() else Motion.defaultSpring,
        label = "ring_alpha",
    )

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    ScreenScaffold(scrollState = scrollState) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            TrackerProgressRing(
                progress = animatedProgress,
                isAmbient = isAmbient,
                isGoalReached = uiState.isGoalReached,
                ringAlpha = ringAlpha,
                successColor = successColor,
            )

            ScalingLazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize().focusRequester(focusRequester),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                autoCentering = AutoCenteringParams(itemIndex = 1),
                userScrollEnabled = !isAmbient,
            ) {
                item { Spacer(modifier = Modifier.height(24.dp)) }

                item {
                    TrackerHeroHeader(
                        uiState = uiState,
                        durationText = durationText,
                        estimatedEndTimeText = estimatedEndTimeText,
                        successColor = successColor,
                        isAmbient = isAmbient,
                        noAnim = noAnim,
                    )
                }

                if (!isAmbient) {
                    if (uiState.isSessionTooLong) {
                        item {
                            AnimatedVisibility(
                                visible = uiState.isSessionTooLong,
                                enter = fadeIn(animationSpec = if (noAnim) snap() else Motion.defaultSpring),
                                exit = fadeOut(animationSpec = if (noAnim) snap() else Motion.defaultSpring),
                            ) {
                                TrackerSessionTooLongCard()
                            }
                        }
                    }

                    item {
                        TrackerActionButtons(
                            uiState = uiState,
                            viewModel = viewModel,
                            noAnim = noAnim,
                        )
                    }

                    item {
                        TrackerNavigationRow(
                            onNavigateToHistory = onNavigateToHistory,
                            onNavigateToSettings = onNavigateToSettings,
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun TrackerProgressRing(
    progress: Float,
    isAmbient: Boolean,
    isGoalReached: Boolean,
    ringAlpha: Float,
    successColor: Color,
) {
    CircularProgressIndicator(
        progress = { progress },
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
            trackColor = if (isAmbient) Color.Transparent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
        ),
    )
}

@Composable
private fun TrackerHeroHeader(
    uiState: TrackingUiState,
    durationText: String,
    estimatedEndTimeText: String?,
    successColor: Color,
    isAmbient: Boolean,
    noAnim: Boolean,
) {
    val isGoalReached = uiState.isGoalReached
    val progressPercentage = (uiState.progress * 100).toInt()
    val statusText = when {
        isGoalReached -> stringResource(R.string.tracker_goal_reached)
        uiState.isPaused -> stringResource(R.string.tracker_status_paused)
        uiState.isTracking -> stringResource(R.string.tracker_status_active)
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
            },
    ) {
        AnimatedContent(
            targetState = durationText,
            transitionSpec = {
                if (noAnim) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn(Motion.defaultSpring) togetherWith fadeOut(Motion.defaultSpring)
                }
            },
            label = "time_anim",
        ) { targetTime ->
            Text(
                text = targetTime,
                style = MaterialTheme.typography.displayLarge,
                color = if (isAmbient) {
                    MaterialTheme.colorScheme.onSurface
                } else if (isGoalReached) {
                    successColor
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
            )
        }

        if (!isAmbient) {
            AnimatedContent(
                targetState = statusText,
                transitionSpec = {
                    if (noAnim) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        fadeIn(Motion.defaultSpring) togetherWith fadeOut(Motion.defaultSpring)
                    }
                },
                label = "status_anim",
            ) { targetStatus ->
                Text(
                    text = targetStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isGoalReached) successColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                )
            }
            estimatedEndTimeText?.let { endText ->
                Text(
                    text = stringResource(R.string.tracker_estimated_end, endText),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun TrackerSessionTooLongCard() {
    val a11yTooLong = stringResource(R.string.a11y_session_too_long)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .padding(vertical = 4.dp)
            .semantics { contentDescription = a11yTooLong },
        contentPadding = PaddingValues(8.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.tracker_session_too_long_title),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onErrorContainer,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.tracker_session_too_long_desc),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun TrackerActionButtons(
    uiState: TrackingUiState,
    viewModel: TrackerViewModel,
    noAnim: Boolean,
) {
    val haptic = LocalHapticFeedback.current
    val stopLabel = stringResource(R.string.tracker_action_stop)

    val actionState = when {
        uiState.isTracking -> "tracking"
        uiState.isPaused -> "paused"
        else -> "idle"
    }

    AnimatedContent(
        targetState = actionState,
        transitionSpec = {
            if (noAnim) {
                fadeIn(snap()) togetherWith fadeOut(snap())
            } else {
                fadeIn(Motion.defaultSpring) togetherWith fadeOut(Motion.defaultSpring)
            }
        },
        label = "action_buttons_anim",
    ) { state ->
        Column(
            modifier = Modifier.fillMaxWidth(0.9f).padding(top = 2.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (state) {
                "tracking" -> {
                    TrackerActionButton(
                        label = stringResource(R.string.tracker_action_pause),
                        iconRes = R.drawable.ic_pause,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.pauseTracking()
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        customActions = listOf(
                            CustomAccessibilityAction(stopLabel) {
                                viewModel.stopTracking()
                                true
                            },
                        ),
                    )
                }
                "paused" -> {
                    TrackerActionButton(
                        label = stringResource(R.string.tracker_action_resume),
                        iconRes = R.drawable.ic_play,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.resumeTracking()
                        },
                    )
                    TrackerActionButton(
                        label = stringResource(R.string.tracker_action_stop),
                        iconRes = R.drawable.ic_stop,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.stopTracking()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    )
                }
                else -> {
                    TrackerActionButton(
                        label = stringResource(R.string.tracker_action_start),
                        iconRes = R.drawable.ic_play,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.startTracking()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackerActionButton(
    label: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    customActions: List<CustomAccessibilityAction> = emptyList(),
) {
    Button(
        onClick = onClick,
        icon = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        },
        colors = colors,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                role = Role.Button
                if (customActions.isNotEmpty()) {
                    this.customActions = customActions
                }
            },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun TrackerNavigationRow(
    onNavigateToHistory: () -> Unit,
    onNavigateToSettings: () -> Unit,
) {
    val a11yNavHistory = stringResource(R.string.a11y_nav_history)
    val a11yNavSettings = stringResource(R.string.a11y_nav_settings)

    Row(
        modifier = Modifier.fillMaxWidth(0.9f).padding(top = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompactButton(
            onClick = onNavigateToHistory,
            modifier = Modifier.padding(end = 4.dp).semantics { contentDescription = a11yNavHistory },
        ) {
            Icon(
                imageVector = Icons.Default.History,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
        CompactButton(
            onClick = onNavigateToSettings,
            modifier = Modifier.padding(start = 4.dp).semantics { contentDescription = a11yNavSettings },
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun Instant?.formatEstimatedEndTime(now: Instant, nextDayFormat: String): String? =
    this?.let { end ->
        val zone = ZoneId.systemDefault()
        val endZoned = end.atZone(zone)
        val nowZoned = now.atZone(zone)
        val timeStr = String.format(Locale.getDefault(), "%02d:%02d", endZoned.hour, endZoned.minute)
        if (endZoned.toLocalDate() != nowZoned.toLocalDate()) {
            String.format(Locale.getDefault(), nextDayFormat, timeStr)
        } else {
            timeStr
        }
    }
