package com.diabb.precioustracker.feature.tracker

import android.text.format.DateFormat
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.AmbientMode
import androidx.wear.compose.foundation.AmbientTickEffect
import androidx.wear.compose.foundation.LocalAmbientModeManager
import androidx.wear.compose.foundation.rememberAmbientModeManager
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.onehandedgesture.LocalOneHandedGestureEnabled
import androidx.wear.compose.material3.onehandedgesture.OneHandedGestureAction
import androidx.wear.compose.material3.onehandedgesture.OneHandedGestureClickIndicator
import androidx.wear.compose.material3.onehandedgesture.OneHandedGestureClickIndicatorState
import androidx.wear.compose.material3.onehandedgesture.oneHandedGesture
import androidx.wear.compose.material3.onehandedgesture.rememberOneHandedGestureConfiguration
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.EmberGoalBurstOverlay
import com.diabb.precioustracker.core.designsystem.GoalReachedFlashOverlay
import com.diabb.precioustracker.core.designsystem.LocalPreciousColors
import com.diabb.precioustracker.core.designsystem.OneRingProgressIndicator
import com.diabb.precioustracker.core.designsystem.PreciousDialogConfirmButton
import com.diabb.precioustracker.core.designsystem.PreciousDialogDismissButton
import com.diabb.precioustracker.core.designsystem.PreciousMotion
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.designsystem.rememberIgnitionProgress
import com.diabb.precioustracker.core.designsystem.rememberPauseBreathing
import com.diabb.precioustracker.core.designsystem.rememberReducedMotion
import com.diabb.precioustracker.surfaces.notifications.GlanceableCardHelper
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.DurationFormat
import com.diabb.precioustracker.core.domain.WearStatus
import com.diabb.precioustracker.feature.TrackerTestTags
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

private const val COMPACT_SCREEN_DP = 210
private const val AMBIENT_CLOCK_ALPHA = 0.72f
private const val AMBIENT_SUBTITLE_ALPHA = 0.55f
private const val FINISH_BG_ALPHA = 0.14f
private const val FINISH_BORDER_ALPHA = 0.42f
private const val SECONDS_PER_MINUTE = 60L
private const val AMBIENT_SHIFT_STEP_DP = 2
private const val DEEP_NIGHT_START_HOUR = 22
private const val DEEP_NIGHT_END_HOUR = 6
private val AMBIENT_BURN_IN_OFFSETS_DP: List<Pair<Int, Int>> = listOf(
    0 to 0,
    AMBIENT_SHIFT_STEP_DP to 0,
    AMBIENT_SHIFT_STEP_DP to AMBIENT_SHIFT_STEP_DP,
    0 to AMBIENT_SHIFT_STEP_DP,
    -AMBIENT_SHIFT_STEP_DP to AMBIENT_SHIFT_STEP_DP,
    -AMBIENT_SHIFT_STEP_DP to 0,
    -AMBIENT_SHIFT_STEP_DP to -AMBIENT_SHIFT_STEP_DP,
    0 to -AMBIENT_SHIFT_STEP_DP,
)

@Immutable
private data class TrackerSubtitleState(val text: String, val asPill: Boolean, val color: Color)

@Composable
fun TrackerRoute(viewModel: TrackerViewModel = hiltViewModel(), glanceableHelper: GlanceableCardHelper? = null) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ambientManager = if (LocalActivity.current != null) {
        rememberAmbientModeManager()
    } else {
        LocalAmbientModeManager.current
    }
    val isAmbient = ambientManager?.currentAmbientMode is AmbientMode.Ambient

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.onAction(TrackerAction.TickNow)
    }

    ambientManager?.AmbientTickEffect {
        viewModel.onAction(TrackerAction.TickNow)
    }

    LaunchedEffect(uiState.progress.status, uiState.progress.isGoalReached) {
        if (!isAmbient) {
            glanceableHelper?.showGlanceableCard(uiState.progress)
        }
    }

    TrackerScreen(
        uiState = uiState,
        isAmbient = isAmbient,
        onAction = viewModel::onAction,
    )
}

@Composable
fun TrackerScreen(uiState: TrackerUiState, isAmbient: Boolean, onAction: (TrackerAction) -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    var showFinishDialog by remember { mutableStateOf(false) }
    val progress = uiState.progress

    val previousGoalReached = remember { mutableStateOf(progress.isGoalReached) }
    var goalBurstActive by remember { mutableStateOf(false) }
    var goalFlashActive by remember { mutableStateOf(false) }

    if (progress.isGoalReached && !previousGoalReached.value && !isAmbient) {
        goalBurstActive = true
        goalFlashActive = true
        previousGoalReached.value = true
        PreciousMotion.performGoalReachedHaptic(
            context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator,
        )
    } else if (!progress.isGoalReached) {
        previousGoalReached.value = false
    }

    val isDeepNight = run {
        val localTime = uiState.now.atZone(uiState.zoneId).toLocalTime()
        localTime.hour >= DEEP_NIGHT_START_HOUR || localTime.hour < DEEP_NIGHT_END_HOUR
    }
    val ambientShiftEnabled = isAmbient && !isDeepNight

    val reducedMotion = rememberReducedMotion()
    val breathingModifier = rememberPauseBreathing(progress.status, isAmbient, reducedMotion)
    val ignitionProgress = rememberIgnitionProgress(progress.status, isAmbient, reducedMotion)

    if (showFinishDialog && !isAmbient) {
        AlertDialog(
            visible = true,
            onDismissRequest = { showFinishDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.tracker_finish_confirm_title),
                    textAlign = TextAlign.Center,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.tracker_finish_confirm_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            },
            confirmButton = {
                PreciousDialogConfirmButton(
                    onClick = {
                        showFinishDialog = false
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onAction(TrackerAction.FinishSession)
                    },
                    contentDescription = stringResource(R.string.a11y_confirm_finish),
                )
            },
            dismissButton = {
                PreciousDialogDismissButton(
                    onClick = { showFinishDialog = false },
                )
            },
        )
    }

    val isCompact = LocalConfiguration.current.screenWidthDp < COMPACT_SCREEN_DP
    val centerTopPadding = when {
        isAmbient -> 0.dp
        isCompact -> 22.dp
        else -> 28.dp
    }
    val centerBottomPadding = when {
        isAmbient -> 0.dp
        isCompact -> 50.dp
        else -> 56.dp
    }

    val (ambientShiftX, ambientShiftY) = if (ambientShiftEnabled) {
        val minuteBucket = (uiState.now.epochSecond / SECONDS_PER_MINUTE).mod(AMBIENT_BURN_IN_OFFSETS_DP.size)
        AMBIENT_BURN_IN_OFFSETS_DP[minuteBucket]
    } else {
        0 to 0
    }

    ScreenScaffold(
        modifier = modifier,
        timeText = {},
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            OneRingProgressIndicator(
                progress = progress.progress,
                isAmbient = isAmbient,
                status = progress.status,
                isGoalReached = progress.isGoalReached,
                isOvertime24h = progress.isOvertime24h,
                modifier = breathingModifier.then(Modifier.offset {
                    IntOffset(ambientShiftX.dp.roundToPx(), ambientShiftY.dp.roundToPx())
                }),
            )

            if (!isAmbient) {
                GoalReachedFlashOverlay(visible = goalFlashActive)
                EmberGoalBurstOverlay(visible = goalBurstActive)
            }

            TrackerCenterContent(
                uiState = uiState,
                isAmbient = isAmbient,
                isCompact = isCompact,
                onRequestFinish = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    showFinishDialog = true
                },
                modifier = Modifier
                    .offset {
                        IntOffset(ambientShiftX.dp.roundToPx(), ambientShiftY.dp.roundToPx())
                    }
                    .padding(
                        top = centerTopPadding,
                        bottom = centerBottomPadding,
                    ),
            )

            if (!isAmbient) {
                Box(
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    TrackerPrimaryEdgeButton(
                        status = progress.status,
                        onToggle = {
                            val feedback = if (progress.status == WearStatus.WEARING) {
                                HapticFeedbackType.ToggleOff
                            } else {
                                HapticFeedbackType.ToggleOn
                            }
                            haptic.performHapticFeedback(feedback)
                            onAction(TrackerAction.TogglePrimary)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackerCenterContent(uiState: TrackerUiState, isAmbient: Boolean, isCompact: Boolean, onRequestFinish: () -> Unit, modifier: Modifier = Modifier) {
    val progress = uiState.progress
    val extended = LocalPreciousColors.current
    val clockText = DurationFormat.formatClock(progress.wornMillis)
    val a11yClock = stringResource(
        R.string.a11y_wear_duration,
        DurationFormat.hoursOf(progress.wornMillis),
        DurationFormat.minutesOf(progress.wornMillis),
    )

    val clockColor = if (isAmbient) {
        MaterialTheme.colorScheme.onBackground.copy(alpha = AMBIENT_CLOCK_ALPHA)
    } else {
        MaterialTheme.colorScheme.onBackground
    }

    val showEstimatedEndPill = !isAmbient &&
        progress.status == WearStatus.WEARING &&
        !progress.isGoalReached &&
        !progress.isOvertime24h &&
        progress.estimatedGoalEnd != null

    val subtitle = resolveTrackerSubtitle(progress, uiState.now, uiState.zoneId)
    val subtitleColor = when {
        isAmbient -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = AMBIENT_SUBTITLE_ALPHA)
        progress.isOvertime24h -> MaterialTheme.colorScheme.error
        progress.isGoalReached -> MaterialTheme.colorScheme.primary
        progress.status == WearStatus.PAUSED -> extended.ochre
        showEstimatedEndPill -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val centerHorizontalPadding = if (isCompact) 32.dp else 38.dp

    Column(
        modifier = modifier.padding(horizontal = centerHorizontalPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = clockText,
            style = if (isCompact) {
                MaterialTheme.typography.displayMedium
            } else {
                MaterialTheme.typography.displayLarge
            },
            color = clockColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .testTag(TrackerTestTags.CLOCK_TEXT)
                .semantics { contentDescription = a11yClock },
        )

        Spacer(modifier = Modifier.height(if (showEstimatedEndPill && !isCompact) 4.dp else 2.dp))

        val reducedMotion = rememberReducedMotion()
        AnimatedContent(
            targetState = TrackerSubtitleState(subtitle, showEstimatedEndPill, subtitleColor),
            transitionSpec = {
                if (isAmbient || reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(PreciousMotion.STATE_FADE_MS)) togetherWith
                        fadeOut(tween(PreciousMotion.STATE_FADE_MS))
                }
            },
            label = "tracker_subtitle",
        ) { state ->
            if (state.asPill) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(999.dp),
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_clock),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = state.text,
                        style = MaterialTheme.typography.labelMedium,
                        color = state.color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag(TrackerTestTags.SUBTITLE_TEXT),
                    )
                }
            } else {
                Text(
                    text = state.text,
                    style = MaterialTheme.typography.labelMedium,
                    color = state.color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag(TrackerTestTags.SUBTITLE_TEXT),
                )
            }
        }

        if (!isAmbient && progress.status != WearStatus.IDLE) {
            if (!isCompact) {
                Spacer(modifier = Modifier.height(2.dp))
            }
            TrackerFinishButton(
                onClick = onRequestFinish,
            )
        }
    }
}

@Composable
private fun TrackerFinishButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.error
    val a11yFinish = stringResource(R.string.a11y_finish_session)

    CompactButton(
        onClick = onClick,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = accent.copy(alpha = FINISH_BG_ALPHA),
            contentColor = accent,
            iconColor = accent,
        ),
        border = BorderStroke(1.dp, accent.copy(alpha = FINISH_BORDER_ALPHA)),
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_stop),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
        },
        label = {
            Text(
                text = stringResource(R.string.tracker_action_finish),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier
            .testTag(TrackerTestTags.FINISH_BUTTON)
            .semantics { contentDescription = a11yFinish },
    )
}

@Composable
private fun TrackerPrimaryEdgeButton(status: WearStatus, onToggle: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val gestureConfig = rememberOneHandedGestureConfiguration(
        action = OneHandedGestureAction.Primary,
        gestureId = "tracker_primary_toggle",
    )
    val indicatorState = remember { OneHandedGestureClickIndicatorState() }
    val scope = rememberCoroutineScope()
    var hasShownHint by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        hasShownHint = false
    }

    val label = when (status) {
        WearStatus.IDLE -> stringResource(R.string.tracker_action_start)
        WearStatus.WEARING -> stringResource(R.string.tracker_action_pause)
        WearStatus.PAUSED -> stringResource(R.string.tracker_action_resume)
    }
    val gestureLabel = when (status) {
        WearStatus.IDLE -> stringResource(R.string.tracker_gesture_start)
        WearStatus.WEARING -> stringResource(R.string.tracker_gesture_pause)
        WearStatus.PAUSED -> stringResource(R.string.tracker_gesture_resume)
    }
    val iconRes = if (status == WearStatus.WEARING) R.drawable.ic_pause else R.drawable.ic_play

    val buttonColors = if (status == WearStatus.WEARING) {
        ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
    } else {
        ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        )
    }

    CompositionLocalProvider(LocalOneHandedGestureEnabled provides true) {
        EdgeButton(
            onClick = onToggle,
            buttonSize = EdgeButtonSize.Small,
            colors = buttonColors,
            interactionSource = interactionSource,
            modifier = Modifier
                .testTag(TrackerTestTags.PRIMARY_BUTTON)
                .oneHandedGesture(
                    gestureConfiguration = gestureConfig,
                    interactionSource = interactionSource,
                    onGestureLabel = gestureLabel,
                    onGestureAvailable = {
                        if (!hasShownHint) {
                            hasShownHint = true
                            scope.launch { indicatorState.showIndicator() }
                        }
                    },
                    onGesture = onToggle,
                ),
        ) {
            OneHandedGestureClickIndicator(
                gestureConfiguration = gestureConfig,
                state = indicatorState,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun resolveTrackerSubtitle(progress: ActiveWearProgress, now: Instant, zoneId: ZoneId): String = when {
    progress.isOvertime24h -> stringResource(R.string.tracker_overtime_alert)
    progress.isGoalReached -> stringResource(R.string.tracker_goal_reached_subtitle)
    progress.status == WearStatus.PAUSED -> stringResource(R.string.tracker_paused_subtitle)
    progress.status == WearStatus.WEARING && progress.estimatedGoalEnd != null -> {
        val context = LocalContext.current
        val locale = LocalConfiguration.current.locales[0]
        val estimatedEnd = DurationFormat.formatEstimatedEnd(
            estimatedGoalEnd = progress.estimatedGoalEnd,
            now = now,
            zoneId = zoneId,
            is24Hour = DateFormat.is24HourFormat(context),
            locale = locale,
        )
        if (estimatedEnd.isNextDay) {
            stringResource(R.string.tracker_estimated_end_tomorrow, estimatedEnd.formattedTime)
        } else {
            stringResource(R.string.tracker_estimated_end, estimatedEnd.formattedTime)
        }
    }
    else -> stringResource(R.string.tracker_ready_subtitle, progress.goalHours)
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
private fun TrackerScreenWearingPreview() {
    val now = Instant.parse("2026-11-28T14:36:00Z")
    PreciousTheme {
        TrackerScreen(
            uiState = TrackerUiState(
                progress = ActiveWearProgress(
                    status = WearStatus.WEARING,
                    wornMillis = (8 * 60 + 42) * 60_000L,
                    goalHours = 15,
                    progress = 8.7f / 15f,
                    estimatedGoalEnd = now.plusSeconds(6 * 3600 + 18 * 60),
                ),
                now = now,
                zoneId = ZoneId.of("UTC"),
            ),
            isAmbient = false,
            onAction = {},
        )
    }
}

@WearPreviewDevices
@Composable
private fun TrackerScreenGoalReachedPreview() {
    val now = Instant.parse("2026-11-28T21:10:00Z")
    PreciousTheme {
        TrackerScreen(
            uiState = TrackerUiState(
                progress = ActiveWearProgress(
                    status = WearStatus.WEARING,
                    wornMillis = (15 * 60 + 4) * 60_000L,
                    goalHours = 15,
                    progress = 1f,
                    isGoalReached = true,
                ),
                now = now,
                zoneId = ZoneId.of("UTC"),
            ),
            isAmbient = false,
            onAction = {},
        )
    }
}

@WearPreviewDevices
@Composable
private fun TrackerScreenAmbientPreview() {
    val now = Instant.parse("2026-11-28T14:36:00Z")
    PreciousTheme {
        TrackerScreen(
            uiState = TrackerUiState(
                progress = ActiveWearProgress(
                    status = WearStatus.WEARING,
                    wornMillis = (8 * 60 + 42) * 60_000L,
                    goalHours = 15,
                    progress = 8.7f / 15f,
                ),
                now = now,
                zoneId = ZoneId.of("UTC"),
            ),
            isAmbient = true,
            onAction = {},
        )
    }
}
