package com.diabb.precioustracker.mobile.feature.tracker

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.designsystem.ConnectionBanner
import com.diabb.precioustracker.mobile.core.designsystem.MobileContentMaxWidth
import com.diabb.precioustracker.mobile.core.designsystem.MobileGoalForgedEffectOverlay
import com.diabb.precioustracker.mobile.core.designsystem.MobileOneRingIndicator
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.core.designsystem.PreciousTonalTile
import com.diabb.precioustracker.mobile.core.designsystem.mobilePauseBreathing
import com.diabb.precioustracker.mobile.core.designsystem.rememberMobilePauseBreathingPhase
import com.diabb.precioustracker.mobile.core.designsystem.rememberMobileReducedMotion
import com.diabb.precioustracker.mobile.feature.common.commandMessageRes
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

private const val FULL_DAY_HOURS = 24
private const val LOW_PAUSE_THRESHOLD = 0.25f
private const val MAX_INCOMPLETE_PERCENT = 99

@Composable
fun TrackerRoute(
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onOpenMedical: () -> Unit = {},
    viewModel: TrackerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val latestIsCompanion by rememberUpdatedState(state.connectionState != WatchConnectionState.AutonomousLocal)

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.refresh()
    }

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            val msgRes = commandMessageRes(status, latestIsCompanion)
            snackbarHostState.showSnackbar(resources.getString(msgRes))
        }
    }

    TrackerScreen(
        state = state,
        onRefresh = viewModel::onRefresh,
        onStart = viewModel::onStart,
        onPause = viewModel::onPause,
        onResume = viewModel::onResume,
        onFinish = viewModel::onFinish,
        onOpenMedical = onOpenMedical,
    )
}

@Composable
fun TrackerScreen(
    state: TrackerUiState,
    onRefresh: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenMedical: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberMobileReducedMotion()
    val is24Hour = DateFormat.is24HourFormat(context)
    val zone = state.zoneId
    val now = if (state.nowEpochMs > 0L) Instant.ofEpochMilli(state.nowEpochMs) else Instant.now()
    val lastSyncLabel = state.lastSyncEpochMs?.let {
        DurationFormat.formatTimeOfDay(Instant.ofEpochMilli(it), zone, is24Hour)
    }
    var showFinishConfirm by rememberSaveable { mutableStateOf(false) }
    val goalForgedTrigger = rememberGoalForgedTrigger(
        hasSnapshot = state.hasSnapshot,
        isGoalReached = state.isGoalReached,
    )
    val showBanner = state.connectionState !is WatchConnectionState.Connected &&
        state.connectionState != WatchConnectionState.AutonomousLocal

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .widthIn(max = MobileContentMaxWidth)
                .fillMaxSize()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TrackerHeaderRow(
                    isConnected = state.connectionState is WatchConnectionState.Connected,
                    isSyncing = state.isSyncing,
                    lastSyncLabel = lastSyncLabel,
                    onRefresh = onRefresh,
                )
                if (showBanner) {
                    ConnectionBanner(
                        connectionState = state.connectionState,
                        isSyncing = state.isSyncing,
                        lastSyncLabel = lastSyncLabel,
                        onRefreshClick = onRefresh,
                    )
                }
                TrackerHeroSection(
                    state = state,
                    is24Hour = is24Hour,
                    now = now,
                    zone = zone,
                    goalForgedTrigger = goalForgedTrigger,
                    reducedMotion = reducedMotion,
                )
                TrackerKpiGrid(
                    state = state,
                    is24Hour = is24Hour,
                    now = now,
                    zone = zone,
                    onOpenMedical = onOpenMedical,
                )
                if (state.hasSnapshot) {
                    val catchUpRemaining = state.catchUp48hRemainingMillis
                    val catchUpCombined = state.catchUp48hCombinedMillis
                    val catchUpTarget = state.catchUp48hTargetMillis
                    if (catchUpRemaining != null && catchUpCombined != null && catchUpTarget != null) {
                        TrackerCatchUpCard(
                            combinedMillis = catchUpCombined,
                            targetMillis = catchUpTarget,
                            remainingMillis = catchUpRemaining,
                        )
                    }
                }
                if (!state.hasSnapshot) {
                    val emptyRes = if (state.connectionState == WatchConnectionState.AutonomousLocal) {
                        R.string.tracker_no_data_local
                    } else {
                        R.string.tracker_no_data
                    }
                    Text(
                        text = stringResource(emptyRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PreciousMobileColors.OnSurfaceMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
            TrackerControlsRow(
                state = state,
                onStart = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onStart()
                },
                onPause = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onPause()
                },
                onResume = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onResume()
                },
                onFinish = { showFinishConfirm = true },
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }

    if (showFinishConfirm) {
        TrackerFinishConfirmDialog(
            onDismiss = { showFinishConfirm = false },
            onConfirm = {
                showFinishConfirm = false
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onFinish()
            },
        )
    }
}

@Composable
private fun rememberGoalForgedTrigger(hasSnapshot: Boolean, isGoalReached: Boolean): Int {
    val haptic = LocalHapticFeedback.current
    var previousGoalReached by rememberSaveable { mutableStateOf<Boolean?>(if (hasSnapshot) isGoalReached else null) }
    var goalForgedTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(hasSnapshot, isGoalReached) {
        if (!hasSnapshot) {
            previousGoalReached = null
        } else {
            if (previousGoalReached == false && isGoalReached) {
                goalForgedTrigger += 1
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            }
            previousGoalReached = isGoalReached
        }
    }
    return goalForgedTrigger
}

@Composable
private fun TrackerHeaderRow(isConnected: Boolean, isSyncing: Boolean, lastSyncLabel: String?, onRefresh: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_precious),
            contentDescription = null,
            tint = PreciousMobileColors.Primary,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = PreciousMobileColors.OnSurface,
            modifier = Modifier.weight(1f),
        )
        if (isConnected) {
            ConnectedHeaderStatus(
                isSyncing = isSyncing,
                lastSyncLabel = lastSyncLabel,
                onRefresh = onRefresh,
            )
        }
    }
}

@Composable
private fun TrackerFinishConfirmDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tracker_finish_confirm_title)) },
        text = { Text(stringResource(R.string.tracker_finish_confirm_desc)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.action_confirm), color = PreciousMobileColors.Error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun ConnectedHeaderStatus(isSyncing: Boolean, lastSyncLabel: String?, onRefresh: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = PreciousMobileColors.SurfaceHigh,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(modifier = Modifier.size(8.dp).background(PreciousMobileColors.Success, RoundedCornerShape(4.dp)))
            if (lastSyncLabel != null) {
                Text(
                    text = lastSyncLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = PreciousMobileColors.OnSurfaceMuted,
                    maxLines = 1,
                )
            }
            if (isSyncing) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = PreciousMobileColors.Primary)
                }
            } else {
                IconButton(onClick = onRefresh, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = stringResource(R.string.action_refresh),
                        tint = PreciousMobileColors.Primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackerHeroSection(state: TrackerUiState, is24Hour: Boolean, now: Instant, zone: ZoneId, goalForgedTrigger: Int, reducedMotion: Boolean) {
    val (accent, pillBg) = when {
        state.isOvertime24h -> PreciousMobileColors.Error to PreciousMobileColors.CrimsonContainer
        state.isGoalReached -> PreciousMobileColors.Success to PreciousMobileColors.SageContainer
        state.status == SnapshotWearStatus.WEARING -> PreciousMobileColors.Primary to PreciousMobileColors.AmberContainer
        else -> PreciousMobileColors.OnSurfaceMuted to PreciousMobileColors.SurfaceHigh
    }
    val statusText = when (state.status) {
        SnapshotWearStatus.IDLE -> stringResource(R.string.tracker_status_idle)
        SnapshotWearStatus.WEARING -> stringResource(R.string.tracker_status_wearing)
        SnapshotWearStatus.PAUSED -> stringResource(R.string.tracker_status_paused)
    }

    val goalMillis = state.goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
    val rawPercent = ((state.wornMillis.toFloat() / goalMillis) * 100f).roundToInt()
    val percent = if (!state.isGoalReached) {
        rawPercent.coerceIn(0, MAX_INCOMPLETE_PERCENT)
    } else {
        rawPercent.coerceAtLeast(0)
    }
    val remainingMillis = (goalMillis - state.wornMillis).coerceAtLeast(0L)
    val pausePhase = rememberMobilePauseBreathingPhase(
        isPaused = state.status == SnapshotWearStatus.PAUSED,
        reducedMotion = reducedMotion,
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(modifier = Modifier.size(276.dp), contentAlignment = Alignment.Center) {
            MobileOneRingIndicator(
                progress = state.progress,
                status = state.status,
                isGoalReached = state.isGoalReached,
                isOvertime24h = state.isOvertime24h,
                modifier = Modifier.fillMaxSize(),
                ringModifier = Modifier.mobilePauseBreathing(pausePhase),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        modifier = Modifier
                            .background(pillBg, RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                    Text(
                        text = DurationFormat.formatClock(state.wornMillis),
                        style = MaterialTheme.typography.displayMedium,
                        color = PreciousMobileColors.OnSurface,
                    )
                    Text(
                        text = stringResource(R.string.tracker_goal_label, state.goalHours),
                        style = MaterialTheme.typography.bodySmall,
                        color = PreciousMobileColors.OnSurfaceMuted,
                    )
                    val progressLine = if (state.isGoalReached) {
                        stringResource(R.string.tracker_progress_done, percent)
                    } else {
                        stringResource(R.string.tracker_progress_remaining, percent, DurationFormat.formatCompact(remainingMillis))
                    }
                    Text(
                        text = progressLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.isGoalReached) PreciousMobileColors.Success else PreciousMobileColors.Primary,
                    )
                }
            }
            MobileGoalForgedEffectOverlay(
                triggerKey = goalForgedTrigger,
                reducedMotion = reducedMotion,
            )
        }
        TrackerStatusFootnote(state = state, is24Hour = is24Hour, now = now, zone = zone)
    }
}

@Composable
private fun TrackerStatusFootnote(state: TrackerUiState, is24Hour: Boolean, now: Instant, zone: ZoneId) {
    when {
        state.isOvertime24h -> Surface(shape = RoundedCornerShape(999.dp), color = PreciousMobileColors.CrimsonContainer) {
            Text(
                text = stringResource(R.string.tracker_overtime_warning),
                style = MaterialTheme.typography.labelMedium,
                color = PreciousMobileColors.Error,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
        state.isGoalReached -> Surface(shape = RoundedCornerShape(999.dp), color = PreciousMobileColors.SageContainer) {
            Text(
                text = stringResource(R.string.tracker_goal_reached),
                style = MaterialTheme.typography.labelMedium,
                color = PreciousMobileColors.Success,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
        state.estimatedGoalEndEpochMs != null -> {
            val estimate = DurationFormat.formatEstimatedEnd(
                estimatedGoalEnd = Instant.ofEpochMilli(state.estimatedGoalEndEpochMs),
                now = now,
                zoneId = zone,
                is24Hour = is24Hour,
            )
            val label = if (estimate.isNextDay) {
                stringResource(R.string.tracker_estimated_end_tomorrow, estimate.formattedTime)
            } else {
                stringResource(R.string.tracker_estimated_end, estimate.formattedTime)
            }
            Surface(shape = RoundedCornerShape(999.dp), color = PreciousMobileColors.SurfaceHigh) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = PreciousMobileColors.OnSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun TrackerControlsRow(
    state: TrackerUiState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = state.isConnected && !state.isCommandInFlight
    val shape = RoundedCornerShape(999.dp)
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        when (state.status) {
            SnapshotWearStatus.IDLE -> {
                Button(onClick = onStart, enabled = enabled, shape = shape, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_start), style = MaterialTheme.typography.titleSmall)
                }
            }
            SnapshotWearStatus.WEARING -> {
                Button(onClick = onPause, enabled = enabled, shape = shape, modifier = Modifier.weight(1f).height(54.dp)) {
                    Icon(painterResource(R.drawable.ic_pause), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_pause), style = MaterialTheme.typography.titleSmall)
                }
                FinishButton(enabled = enabled, shape = shape, onClick = onFinish, modifier = Modifier.weight(1f).height(54.dp))
            }
            SnapshotWearStatus.PAUSED -> {
                Button(onClick = onResume, enabled = enabled, shape = shape, modifier = Modifier.weight(1f).height(54.dp)) {
                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_resume), style = MaterialTheme.typography.titleSmall)
                }
                FinishButton(enabled = enabled, shape = shape, onClick = onFinish, modifier = Modifier.weight(1f).height(54.dp))
            }
        }
    }
}

@Composable
private fun FinishButton(enabled: Boolean, shape: RoundedCornerShape, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = PreciousMobileColors.SurfaceHighest,
            contentColor = PreciousMobileColors.OnSurface,
            disabledContainerColor = PreciousMobileColors.SurfaceHigh.copy(alpha = 0.45f),
            disabledContentColor = PreciousMobileColors.OnSurfaceMuted.copy(alpha = 0.45f),
        ),
    ) {
        Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.action_finish), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun TrackerKpiGrid(state: TrackerUiState, is24Hour: Boolean, now: Instant, zone: ZoneId, onOpenMedical: () -> Unit) {
    val goalMillis = state.goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
    val remainingMillis = (goalMillis - state.wornMillis).coerceAtLeast(0L)
    val maxPauseMillis = (FULL_DAY_HOURS - state.goalHours).coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
    val pauseRatio = if (state.hasSnapshot) (state.remainingPauseMillis.toFloat() / maxPauseMillis).coerceIn(0f, 1f) else 0f
    val pauseColor = when {
        !state.hasSnapshot -> PreciousMobileColors.OnSurfaceMuted
        state.remainingPauseMillis == 0L || pauseRatio < LOW_PAUSE_THRESHOLD -> PreciousMobileColors.Error
        state.status == SnapshotWearStatus.PAUSED -> PreciousMobileColors.Primary
        else -> PreciousMobileColors.Success
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PreciousTonalTile(modifier = Modifier.weight(1f).fillMaxHeight()) {
                KpiTileHeader(
                    iconRes = R.drawable.ic_clock,
                    tint = if (state.hasSnapshot) PreciousMobileColors.Primary else PreciousMobileColors.OnSurfaceMuted,
                    label = stringResource(R.string.tracker_remaining_label),
                )
                Text(
                    text = when {
                        !state.hasSnapshot -> "-"
                        state.isGoalReached -> stringResource(R.string.tracker_remaining_done_short)
                        else -> DurationFormat.formatCompact(remainingMillis)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = when {
                        !state.hasSnapshot -> PreciousMobileColors.OnSurfaceMuted
                        state.isGoalReached -> PreciousMobileColors.Success
                        else -> PreciousMobileColors.OnSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PreciousTonalTile(modifier = Modifier.weight(1f).fillMaxHeight()) {
                KpiTileHeader(iconRes = R.drawable.ic_pause, tint = pauseColor, label = stringResource(R.string.tracker_pause_budget_label))
                Text(
                    text = if (state.hasSnapshot) DurationFormat.formatCompact(state.remainingPauseMillis) else "-",
                    style = MaterialTheme.typography.titleLarge,
                    color = when {
                        !state.hasSnapshot -> PreciousMobileColors.OnSurfaceMuted
                        state.remainingPauseMillis == 0L -> PreciousMobileColors.Error
                        else -> PreciousMobileColors.OnSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(modifier = Modifier.fillMaxWidth().height(4.dp).background(PreciousMobileColors.Track, RoundedCornerShape(2.dp))) {
                    if (state.hasSnapshot && pauseRatio > 0f) {
                        Box(modifier = Modifier.fillMaxWidth(pauseRatio).height(4.dp).background(pauseColor, RoundedCornerShape(2.dp)))
                    }
                }
                if (state.hasSnapshot && state.status == SnapshotWearStatus.PAUSED && state.remainingPauseMillis > 0L) {
                    val deadline = now.plusMillis(state.remainingPauseMillis)
                    Text(
                        text = DurationFormat.formatTimeOfDay(deadline, zone, is24Hour),
                        style = MaterialTheme.typography.labelSmall,
                        color = PreciousMobileColors.Primary,
                        maxLines = 1,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PreciousTonalTile(modifier = Modifier.weight(1f).fillMaxHeight()) {
                KpiTileHeader(iconRes = R.drawable.ic_flame, tint = PreciousMobileColors.Primary, label = stringResource(R.string.tracker_streak_label))
                Text(
                    text = pluralStringResource(R.plurals.days_count, state.streakDays, state.streakDays),
                    style = MaterialTheme.typography.titleLarge,
                    color = PreciousMobileColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PreciousTonalTile(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button, onClick = onOpenMedical),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_science),
                        contentDescription = null,
                        tint = PreciousMobileColors.Success,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(R.string.tracker_next_test_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = PreciousMobileColors.OnSurfaceMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = PreciousMobileColors.OnSurfaceMuted,
                        modifier = Modifier.size(15.dp),
                    )
                }
                val nextLabel = when (val days = state.daysUntilNextTest) {
                    null -> stringResource(R.string.tracker_next_test_none)
                    0L -> stringResource(R.string.medical_countdown_due)
                    else -> if (days < 0L) {
                        stringResource(R.string.medical_countdown_overdue, -days)
                    } else {
                        stringResource(R.string.medical_countdown_remaining, days)
                    }
                }
                Text(
                    text = nextLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (state.daysUntilNextTest == null) PreciousMobileColors.OnSurfaceMuted else PreciousMobileColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun KpiTileHeader(iconRes: Int, tint: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(painterResource(iconRes), contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = PreciousMobileColors.OnSurfaceMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TrackerCatchUpCard(combinedMillis: Long, targetMillis: Long, remainingMillis: Long) {
    PreciousCard(containerColor = PreciousMobileColors.SurfaceHigh) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(R.drawable.ic_clock), contentDescription = null, tint = PreciousMobileColors.Primary, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.tracker_catchup_title), style = MaterialTheme.typography.labelLarge, color = PreciousMobileColors.Primary)
        }
        Text(
            text = stringResource(
                R.string.tracker_catchup_body,
                DurationFormat.formatClock(combinedMillis),
                DurationFormat.formatClock(targetMillis),
                DurationFormat.formatClock(remainingMillis),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = PreciousMobileColors.OnSurface,
        )
    }
}

@Preview
@Preview(name = "Large Font", fontScale = 1.3f)
@Composable
private fun TrackerScreenPreview() {
    PreciousMobileTheme {
        TrackerScreen(
            state = TrackerUiState(
                connectionState = WatchConnectionState.Connected("w1", "Pixel Watch"),
                hasSnapshot = true,
                lastSyncEpochMs = 1_766_220_000_000L,
                status = SnapshotWearStatus.WEARING,
                wornMillis = 10L * 3_600_000L,
                goalHours = 15,
                progress = 0.66f,
                streakDays = 5,
                daysUntilNextTest = 32L,
            ),
            onRefresh = {},
            onStart = {},
            onPause = {},
            onResume = {},
            onFinish = {},
        )
    }
}
