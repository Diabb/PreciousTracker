package com.diabb.precioustracker.mobile.feature.tracker

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.shared.domain.SnapshotAnalytics
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.WatchCommand
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

@Immutable
data class TrackerUiState(
    val connectionState: WatchConnectionState = WatchConnectionState.Disconnected,
    val isSyncing: Boolean = false,
    val hasSnapshot: Boolean = false,
    val lastSyncEpochMs: Long? = null,
    val status: SnapshotWearStatus = SnapshotWearStatus.IDLE,
    val wornMillis: Long = 0L,
    val goalHours: Int = 15,
    val progress: Float = 0f,
    val isGoalReached: Boolean = false,
    val isOvertime24h: Boolean = false,
    val estimatedGoalEndEpochMs: Long? = null,
    val streakDays: Int = 0,
    val daysUntilNextTest: Long? = null,
    val remainingPauseMillis: Long = 0L,
    val catchUp48hCombinedMillis: Long? = null,
    val catchUp48hTargetMillis: Long? = null,
    val catchUp48hRemainingMillis: Long? = null,
    val isCommandInFlight: Boolean = false,
) {
    val isConnected: Boolean
        get() = connectionState is WatchConnectionState.Connected
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TrackerViewModel @Inject constructor(private val repository: CompanionRepository, private val clock: Clock) : ViewModel() {
    private val commandInFlight = MutableStateFlow(false)
    private val feedbackChannel = Channel<CommandStatus>(Channel.BUFFERED)
    val feedbackEvents: Flow<CommandStatus> = feedbackChannel.receiveAsFlow()

    private val ticker: Flow<Unit> = repository.snapshotFlow.flatMapLatest { snapshot ->
        val hasActive = snapshot?.sessions?.any { it.state != SnapshotSessionState.COMPLETED } == true
        flow {
            while (true) {
                emit(Unit)
                if (!hasActive) break
                delay(TICK_INTERVAL_MS)
            }
        }
    }

    val uiState: StateFlow<TrackerUiState> = combine(
        repository.snapshotFlow,
        repository.connectionStateFlow,
        repository.isSyncingFlow,
        commandInFlight,
        ticker,
    ) { snapshot, connection, syncing, inFlight, _ ->
        buildState(
            snapshot = snapshot,
            connection = connection,
            syncing = syncing,
            inFlight = inFlight,
            now = Instant.now(clock),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = TrackerUiState(),
    )

    fun onRefresh() {
        viewModelScope.launch {
            val ok = repository.requestSync()
            if (!ok) {
                feedbackChannel.send(CommandStatus.ERROR)
            }
        }
    }

    fun onStart() = dispatchCommand(WatchCommand.Start)

    fun onPause() = dispatchCommand(WatchCommand.Pause)

    fun onResume() = dispatchCommand(WatchCommand.Resume)

    fun onFinish() = dispatchCommand(WatchCommand.Finish)

    private fun dispatchCommand(command: WatchCommand) {
        viewModelScope.launch {
            commandInFlight.value = true
            try {
                val response = repository.sendCommand(command)
                feedbackChannel.send(response.status)
            } finally {
                commandInFlight.value = false
            }
        }
    }

    private fun buildState(snapshot: CompanionSnapshot?, connection: WatchConnectionState, syncing: Boolean, inFlight: Boolean, now: Instant): TrackerUiState {
        if (snapshot == null) {
            return TrackerUiState(
                connectionState = connection,
                isSyncing = syncing,
                isCommandInFlight = inFlight,
            )
        }
        val zone = clock.zone
        val active = SnapshotAnalytics.computeActiveProgress(snapshot, now, zone)
        val summaries = SnapshotAnalytics.computeDailySummaries(snapshot, now, zone)
        val today = now.atZone(zone).toLocalDate()
        val streak = SnapshotAnalytics.computeStreak(summaries, today)
        val catchUp = SnapshotAnalytics.computeCatchUp48h(summaries, active.goalHours, today)
        val nextTest = SnapshotAnalytics.computeNextTestDate(snapshot.spermTests, snapshot.settings.nextTestOverrideEpochMs)
        val daysUntil = SnapshotAnalytics.daysUntil(nextTest, now, zone)
        return TrackerUiState(
            connectionState = connection,
            isSyncing = syncing,
            hasSnapshot = true,
            lastSyncEpochMs = snapshot.revisionEpochMs,
            status = active.status,
            wornMillis = active.wornMillis,
            goalHours = active.goalHours,
            progress = active.progress,
            isGoalReached = active.isGoalReached,
            isOvertime24h = active.isOvertime24h,
            estimatedGoalEndEpochMs = active.estimatedGoalEnd?.toEpochMilli(),
            streakDays = streak,
            daysUntilNextTest = daysUntil,
            remainingPauseMillis = active.remainingPauseMillis,
            catchUp48hCombinedMillis = catchUp?.combined48hMillis,
            catchUp48hTargetMillis = catchUp?.target48hMillis,
            catchUp48hRemainingMillis = catchUp?.remainingTodayMillis,
            isCommandInFlight = inFlight,
        )
    }

    companion object {
        private const val TICK_INTERVAL_MS = 1_000L
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
