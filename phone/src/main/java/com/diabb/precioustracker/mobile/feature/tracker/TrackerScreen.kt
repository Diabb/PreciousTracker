package com.diabb.precioustracker.mobile.feature.tracker

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.datalayer.MigrationConflictResolution
import com.diabb.precioustracker.mobile.core.datalayer.MigrationResult
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.designsystem.ConnectionBanner
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.MobileContentMaxWidth
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.core.designsystem.rememberMobileReducedMotion
import com.diabb.precioustracker.mobile.feature.common.MigrateToWatchConfirmDialog
import com.diabb.precioustracker.mobile.feature.common.MigrationConflictsDialog
import com.diabb.precioustracker.mobile.feature.common.SwitchToLocalConfirmDialog
import com.diabb.precioustracker.mobile.feature.common.commandMessageRes
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.protocol.CommandStatus
import kotlinx.coroutines.launch
import java.time.Instant

internal const val FULL_DAY_HOURS = 24
internal const val MAX_INCOMPLETE_PERCENT = 99

@Composable
fun TrackerRoute(
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onOpenMedical: () -> Unit = {},
    viewModel: TrackerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingConflicts by viewModel.pendingMigrationConflicts.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val latestIsCompanion by rememberUpdatedState(state.connectionState != WatchConnectionState.AutonomousLocal)

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.refresh()
    }

    LaunchedEffect(viewModel) {
        viewModel.feedbackEvents.collect { status ->
            // Visual state and haptic feedback already confirm OK actions without covering controls for 4s.
            if (status == CommandStatus.OK) return@collect
            val msgRes = commandMessageRes(status, latestIsCompanion)
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(resources.getString(msgRes))
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.migrationEvents.collect { result ->
            val msgRes = when (result) {
                MigrationResult.SUCCESS -> R.string.msg_migration_ok
                MigrationResult.ACTIVE_SESSION_RUNNING -> R.string.msg_migration_active_session
                MigrationResult.WATCH_ACTIVE_SESSION -> R.string.msg_migration_watch_active_session
                MigrationResult.WATCH_OVERLAP_CONFLICTS -> return@collect
                MigrationResult.DISCONNECTED,
                MigrationResult.FAILED,
                -> R.string.msg_migration_failed
            }
            snackbarHostState.currentSnackbarData?.dismiss()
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
        onRetroactiveResume = viewModel::onRetroactiveResume,
        onOpenMedical = onOpenMedical,
        onSwitchToLocal = {
            viewModel.onSwitchToAutonomousLocal()
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(resources.getString(R.string.msg_switched_to_local))
            }
        },
        onMigrateToWatch = { viewModel.onMigrateToWatch(MigrationConflictResolution.PROMPT) },
    )

    if (pendingConflicts.isNotEmpty()) {
        MigrationConflictsDialog(
            conflicts = pendingConflicts,
            zoneId = state.zoneId,
            onDismiss = viewModel::onDismissMigrationConflicts,
            onKeepWatch = { viewModel.onMigrateToWatch(MigrationConflictResolution.KEEP_WATCH) },
            onUsePhone = { viewModel.onMigrateToWatch(MigrationConflictResolution.REPLACE_WITH_PHONE) },
            isBusy = state.isCommandInFlight || state.isSyncing,
        )
    }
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
    onRetroactiveResume: (Int) -> Unit = {},
    onOpenMedical: () -> Unit = {},
    onSwitchToLocal: () -> Unit = {},
    onMigrateToWatch: () -> Unit = {},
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
    var activeDialog by rememberSaveable { mutableStateOf<TrackerDialog?>(null) }
    val goalForgedTrigger = rememberGoalForgedTrigger(
        hasSnapshot = state.hasSnapshot,
        isGoalReached = state.isGoalReached,
    )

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
                TrackerConnectionBanners(
                    state = state,
                    lastSyncLabel = lastSyncLabel,
                    onRefresh = onRefresh,
                    onSwitchLocalClick = { activeDialog = TrackerDialog.SWITCH_LOCAL },
                    onTransferClick = { activeDialog = TrackerDialog.MIGRATE },
                )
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
                TrackerSecondarySection(state = state)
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
                onFinish = { activeDialog = TrackerDialog.FINISH },
                modifier = Modifier.padding(bottom = 8.dp),
            )
            if (state.hasSnapshot && state.status == SnapshotWearStatus.PAUSED && !state.isGoalReached) {
                RetroactiveResumeBar(
                    enabled = state.isConnected && !state.isCommandInFlight,
                    onSelectMinutes = { minutes ->
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onRetroactiveResume(minutes)
                    },
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }
    }

    activeDialog?.let { currentDialog ->
        TrackerActionDialog(
            dialog = currentDialog,
            hasOpenSession = state.hasSnapshot && state.status != SnapshotWearStatus.IDLE,
            onDismiss = { activeDialog = null },
            onConfirm = {
                activeDialog = null
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                when (currentDialog) {
                    TrackerDialog.FINISH -> onFinish()
                    TrackerDialog.SWITCH_LOCAL -> onSwitchToLocal()
                    TrackerDialog.MIGRATE -> onMigrateToWatch()
                }
            },
        )
    }
}

private enum class TrackerDialog {
    FINISH,
    SWITCH_LOCAL,
    MIGRATE,
}

@Composable
private fun TrackerConnectionBanners(
    state: TrackerUiState,
    lastSyncLabel: String?,
    onRefresh: () -> Unit,
    onSwitchLocalClick: () -> Unit,
    onTransferClick: () -> Unit,
) {
    val showBanner = state.connectionState !is WatchConnectionState.Connected &&
        state.connectionState != WatchConnectionState.AutonomousLocal
    val showWatchReturnBanner = state.connectionState == WatchConnectionState.AutonomousLocal &&
        state.nearbyWatchConnected
    if (showBanner) {
        ConnectionBanner(
            connectionState = state.connectionState,
            isSyncing = state.isSyncing,
            lastSyncLabel = lastSyncLabel,
            onRefreshClick = onRefresh,
        )
        if (state.connectionState == WatchConnectionState.Disconnected) {
            OfflinePhoneFallbackCard(onContinueClick = onSwitchLocalClick)
        }
    } else if (showWatchReturnBanner) {
        WatchReturnBannerCard(
            enabled = !state.isCommandInFlight && !state.isSyncing,
            onTransferClick = onTransferClick,
        )
    }
}

@Composable
private fun TrackerSecondarySection(state: TrackerUiState) {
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
    } else {
        val emptyRes = if (state.connectionState == WatchConnectionState.AutonomousLocal) {
            R.string.tracker_no_data_local
        } else {
            R.string.tracker_no_data
        }
        Text(
            text = stringResource(emptyRes),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun TrackerActionDialog(dialog: TrackerDialog, hasOpenSession: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    when (dialog) {
        TrackerDialog.FINISH -> TrackerFinishConfirmDialog(onDismiss = onDismiss, onConfirm = onConfirm)
        TrackerDialog.SWITCH_LOCAL -> SwitchToLocalConfirmDialog(hasOpenSession = hasOpenSession, onDismiss = onDismiss, onConfirm = onConfirm)
        TrackerDialog.MIGRATE -> MigrateToWatchConfirmDialog(hasOpenSession = hasOpenSession, onDismiss = onDismiss, onConfirm = onConfirm)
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
            tint = LocalPreciousMobilePalette.current.primary,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = LocalPreciousMobilePalette.current.onSurface,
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
                Text(stringResource(R.string.action_confirm), color = LocalPreciousMobilePalette.current.error)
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
        color = LocalPreciousMobilePalette.current.surfaceHigh,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(modifier = Modifier.size(8.dp).background(LocalPreciousMobilePalette.current.success, RoundedCornerShape(4.dp)))
            if (lastSyncLabel != null) {
                Text(
                    text = lastSyncLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                    maxLines = 1,
                )
            }
            if (isSyncing) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalPreciousMobilePalette.current.primary)
                }
            } else {
                IconButton(onClick = onRefresh, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = stringResource(R.string.action_refresh),
                        tint = LocalPreciousMobilePalette.current.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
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
