package com.diabb.precioustracker.mobile.feature.tracker

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.designsystem.ConnectionBanner
import com.diabb.precioustracker.mobile.core.designsystem.MobileOneRingIndicator
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.protocol.CommandStatus
import java.time.Instant
import java.time.ZoneId

@Composable
fun TrackerRoute(viewModel: TrackerViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            val msgRes = when (status) {
                CommandStatus.OK -> R.string.msg_command_ok
                CommandStatus.OVERLAP -> R.string.msg_command_overlap
                CommandStatus.NO_OVERLAP -> R.string.msg_command_no_overlap
                CommandStatus.INVALID_RANGE -> R.string.msg_command_invalid_range
                CommandStatus.FUTURE_END -> R.string.msg_command_future_end
                else -> R.string.msg_command_failed
            }
            snackbarHostState.showSnackbar(resources.getString(msgRes))
        }
    }

    TrackerScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onRefresh = viewModel::onRefresh,
        onStart = viewModel::onStart,
        onPause = viewModel::onPause,
        onResume = viewModel::onResume,
        onFinish = viewModel::onFinish,
    )
}

@Composable
fun TrackerScreen(
    state: TrackerUiState,
    snackbarHostState: SnackbarHostState,
    onRefresh: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val zone = ZoneId.systemDefault()
    val lastSyncLabel = state.lastSyncEpochMs?.let {
        DurationFormat.formatTimeOfDay(Instant.ofEpochMilli(it), zone, is24Hour)
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_precious),
                        contentDescription = null,
                        tint = PreciousMobileColors.Primary,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PreciousMobileColors.OnSurface,
                    )
                }
            }
            item {
                ConnectionBanner(
                    connectionState = state.connectionState,
                    isSyncing = state.isSyncing,
                    lastSyncLabel = lastSyncLabel,
                    onRefreshClick = onRefresh,
                )
            }
            item {
                TrackerHeroSection(state = state, is24Hour = is24Hour, zone = zone)
            }
            item {
                TrackerControlsRow(state, onStart, onPause, onResume, onFinish)
            }
            if (state.hasSnapshot) {
                val catchUpRemaining = state.catchUp48hRemainingMillis
                val catchUpCombined = state.catchUp48hCombinedMillis
                val catchUpTarget = state.catchUp48hTargetMillis
                if (catchUpRemaining != null && catchUpCombined != null && catchUpTarget != null) {
                    item {
                        TrackerCatchUpCard(
                            combinedMillis = catchUpCombined,
                            targetMillis = catchUpTarget,
                            remainingMillis = catchUpRemaining,
                        )
                    }
                }
            }
            item {
                TrackerSummaryCards(state = state)
            }
            if (state.hasSnapshot) {
                item {
                    TrackerPauseMarginCard(status = state.status, remainingPauseMillis = state.remainingPauseMillis)
                }
            }
            if (!state.hasSnapshot) {
                item {
                    Text(
                        text = stringResource(R.string.tracker_no_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PreciousMobileColors.OnSurfaceMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun TrackerHeroSection(state: TrackerUiState, is24Hour: Boolean, zone: ZoneId) {
    val (accent, pillBg) = when {
        state.isOvertime24h -> PreciousMobileColors.Error to PreciousMobileColors.CrimsonContainer
        state.isGoalReached -> PreciousMobileColors.Success to PreciousMobileColors.SageContainer
        state.status == SnapshotWearStatus.WEARING -> PreciousMobileColors.Primary to PreciousMobileColors.AmberContainer
        else -> PreciousMobileColors.OnSurfaceMuted to PreciousMobileColors.SurfaceElevated
    }
    val statusText = when (state.status) {
        SnapshotWearStatus.IDLE -> stringResource(R.string.tracker_status_idle)
        SnapshotWearStatus.WEARING -> stringResource(R.string.tracker_status_wearing)
        SnapshotWearStatus.PAUSED -> stringResource(R.string.tracker_status_paused)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        MobileOneRingIndicator(
            progress = state.progress,
            status = state.status,
            isGoalReached = state.isGoalReached,
            isOvertime24h = state.isOvertime24h,
            modifier = Modifier.size(268.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = PreciousMobileColors.OnSurface,
                )
                Text(
                    text = stringResource(R.string.tracker_goal_label, state.goalHours),
                    style = MaterialTheme.typography.bodySmall,
                    color = PreciousMobileColors.OnSurfaceMuted,
                )
            }
        }
        TrackerStatusFootnote(state = state, is24Hour = is24Hour, zone = zone)
    }
}

@Composable
private fun TrackerStatusFootnote(state: TrackerUiState, is24Hour: Boolean, zone: ZoneId) {
    when {
        state.isOvertime24h -> Text(
            text = stringResource(R.string.tracker_overtime_warning),
            style = MaterialTheme.typography.labelLarge,
            color = PreciousMobileColors.Error,
        )
        state.isGoalReached -> Text(
            text = stringResource(R.string.tracker_goal_reached),
            style = MaterialTheme.typography.labelLarge,
            color = PreciousMobileColors.Success,
        )
        state.estimatedGoalEndEpochMs != null -> {
            val estimate = DurationFormat.formatEstimatedEnd(
                estimatedGoalEnd = Instant.ofEpochMilli(state.estimatedGoalEndEpochMs),
                now = Instant.now(),
                zoneId = zone,
                is24Hour = is24Hour,
            )
            val label = if (estimate.isNextDay) {
                stringResource(R.string.tracker_estimated_end_tomorrow, estimate.formattedTime)
            } else {
                stringResource(R.string.tracker_estimated_end, estimate.formattedTime)
            }
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = PreciousMobileColors.OnSurfaceMuted)
        }
    }
}

@Composable
private fun TrackerControlsRow(state: TrackerUiState, onStart: () -> Unit, onPause: () -> Unit, onResume: () -> Unit, onFinish: () -> Unit) {
    val enabled = state.isConnected && !state.isCommandInFlight
    val shape = RoundedCornerShape(16.dp)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        when (state.status) {
            SnapshotWearStatus.IDLE -> {
                Button(onClick = onStart, enabled = enabled, shape = shape, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_start), style = MaterialTheme.typography.titleSmall)
                }
            }
            SnapshotWearStatus.WEARING -> {
                Button(onClick = onPause, enabled = enabled, shape = shape, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(painterResource(R.drawable.ic_pause), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_pause), style = MaterialTheme.typography.titleSmall)
                }
                FinishButton(enabled = enabled, shape = shape, onClick = onFinish, modifier = Modifier.weight(1f).height(52.dp))
            }
            SnapshotWearStatus.PAUSED -> {
                Button(onClick = onResume, enabled = enabled, shape = shape, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_resume), style = MaterialTheme.typography.titleSmall)
                }
                FinishButton(enabled = enabled, shape = shape, onClick = onFinish, modifier = Modifier.weight(1f).height(52.dp))
            }
        }
    }
}

@Composable
private fun FinishButton(enabled: Boolean, shape: RoundedCornerShape, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val error = PreciousMobileColors.Error
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        modifier = modifier,
        border = BorderStroke(1.dp, error.copy(alpha = if (enabled) 0.7f else 0.25f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = PreciousMobileColors.CrimsonContainer.copy(alpha = 0.45f),
            contentColor = error,
            disabledContainerColor = PreciousMobileColors.CrimsonContainer.copy(alpha = 0.15f),
            disabledContentColor = error.copy(alpha = 0.38f),
        ),
    ) {
        Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.action_finish), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun TrackerSummaryCards(state: TrackerUiState) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PreciousCard(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.ic_flame), contentDescription = null, tint = PreciousMobileColors.Primary, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.tracker_streak_label), style = MaterialTheme.typography.labelMedium, color = PreciousMobileColors.OnSurfaceMuted)
            }
            Text(
                text = pluralStringResource(R.plurals.days_count, state.streakDays, state.streakDays),
                style = MaterialTheme.typography.titleLarge,
                color = PreciousMobileColors.Primary,
            )
        }
        PreciousCard(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.ic_science), contentDescription = null, tint = PreciousMobileColors.Success, modifier = Modifier.size(16.dp))
                Text(
                    text = stringResource(R.string.tracker_next_test_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = PreciousMobileColors.OnSurfaceMuted,
                )
            }
            val nextLabel = when (val days = state.daysUntilNextTest) {
                null -> "-"
                0L -> stringResource(R.string.medical_countdown_due)
                else -> if (days < 0L) {
                    stringResource(R.string.medical_countdown_overdue, -days)
                } else {
                    stringResource(R.string.medical_countdown_remaining, days)
                }
            }
            Text(text = nextLabel, style = MaterialTheme.typography.titleMedium, color = PreciousMobileColors.OnSurface)
        }
    }
}

@Composable
private fun TrackerCatchUpCard(combinedMillis: Long, targetMillis: Long, remainingMillis: Long) {
    PreciousCard {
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
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = PreciousMobileColors.OnSurface,
        )
    }
}

@Composable
private fun TrackerPauseMarginCard(status: SnapshotWearStatus, remainingPauseMillis: Long) {
    val valueColor = when {
        remainingPauseMillis == 0L -> PreciousMobileColors.Error
        status == SnapshotWearStatus.PAUSED -> PreciousMobileColors.Primary
        else -> PreciousMobileColors.OnSurface
    }
    PreciousCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_pause),
                    contentDescription = null,
                    tint = PreciousMobileColors.OnSurfaceMuted,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.tracker_pause_budget_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = PreciousMobileColors.OnSurfaceMuted,
                )
            }
            Text(
                text = DurationFormat.formatClock(remainingPauseMillis),
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = valueColor,
            )
        }
    }
}

@Preview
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
            snackbarHostState = remember { SnackbarHostState() },
            onRefresh = {},
            onStart = {},
            onPause = {},
            onResume = {},
            onFinish = {},
        )
    }
}
