package com.diabb.precioustracker.mobile.feature.tracker

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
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
import com.diabb.precioustracker.mobile.core.designsystem.PreciousHeroRing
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
                TrackerControlsRow(
                    state = state,
                    onStart = onStart,
                    onPause = onPause,
                    onResume = onResume,
                    onFinish = onFinish,
                )
            }
            item {
                TrackerSummaryCards(state = state)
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
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun TrackerHeroSection(state: TrackerUiState, is24Hour: Boolean, zone: ZoneId) {
    val ringColor = when {
        state.isOvertime24h -> PreciousMobileColors.Error
        state.isGoalReached -> PreciousMobileColors.Success
        else -> PreciousMobileColors.Primary
    }
    val statusText = when (state.status) {
        SnapshotWearStatus.IDLE -> stringResource(R.string.tracker_status_idle)
        SnapshotWearStatus.WEARING -> stringResource(R.string.tracker_status_wearing)
        SnapshotWearStatus.PAUSED -> stringResource(R.string.tracker_status_paused)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(vertical = 8.dp),
    ) {
        PreciousHeroRing(
            progress = state.progress,
            ringColor = ringColor,
            modifier = Modifier.size(220.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelLarge,
                    color = ringColor,
                )
                Text(
                    text = DurationFormat.formatClock(state.wornMillis),
                    style = MaterialTheme.typography.displaySmall,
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
        if (state.isOvertime24h) {
            Text(
                text = stringResource(R.string.tracker_overtime_warning),
                style = MaterialTheme.typography.labelLarge,
                color = PreciousMobileColors.Error,
            )
        } else if (state.isGoalReached) {
            Text(
                text = stringResource(R.string.tracker_goal_reached),
                style = MaterialTheme.typography.labelLarge,
                color = PreciousMobileColors.Success,
            )
        } else if (state.estimatedGoalEndEpochMs != null) {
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
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = PreciousMobileColors.OnSurfaceMuted,
            )
        }
    }
}

@Composable
private fun TrackerControlsRow(state: TrackerUiState, onStart: () -> Unit, onPause: () -> Unit, onResume: () -> Unit, onFinish: () -> Unit) {
    val enabled = state.isConnected && !state.isCommandInFlight
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (state.status) {
            SnapshotWearStatus.IDLE -> {
                Button(
                    onClick = onStart,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.action_start))
                }
            }
            SnapshotWearStatus.WEARING -> {
                Button(
                    onClick = onPause,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.action_pause))
                }
                OutlinedButton(
                    onClick = onFinish,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PreciousMobileColors.OnSurface),
                ) {
                    Text(text = stringResource(R.string.action_finish))
                }
            }
            SnapshotWearStatus.PAUSED -> {
                Button(
                    onClick = onResume,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.action_resume))
                }
                OutlinedButton(
                    onClick = onFinish,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PreciousMobileColors.OnSurface),
                ) {
                    Text(text = stringResource(R.string.action_finish))
                }
            }
        }
    }
}

@Composable
private fun TrackerSummaryCards(state: TrackerUiState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            color = PreciousMobileColors.Surface,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.tracker_streak_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = PreciousMobileColors.OnSurfaceMuted,
                )
                Text(
                    text = pluralStringResource(R.plurals.days_count, state.streakDays, state.streakDays),
                    style = MaterialTheme.typography.titleLarge,
                    color = PreciousMobileColors.Primary,
                )
            }
        }
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            color = PreciousMobileColors.Surface,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.tracker_next_test_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = PreciousMobileColors.OnSurfaceMuted,
                )
                val nextLabel = when (val days = state.daysUntilNextTest) {
                    null -> "-"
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
                    color = PreciousMobileColors.OnSurface,
                )
            }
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
