package com.diabb.precioustracker.mobile.feature.tracker

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.MigrationConflictResolution
import com.diabb.precioustracker.mobile.core.datalayer.MigrationResult
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.di.DefaultDispatcher
import com.diabb.precioustracker.shared.domain.SnapshotAnalytics
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SessionConflict
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.WatchCommand
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@Immutable
data class TrackerUiState(
    val connectionState: WatchConnectionState = WatchConnectionState.Disconnected,
    val nearbyWatchConnected: Boolean = false,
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
    val nowEpochMs: Long = 0L,
    val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    val isConnected: Boolean
        get() = connectionState.isWritable
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TrackerViewModel @Inject constructor(
    private val repository: CompanionRepository,
    private val clock: Clock,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val commandInFlight = MutableStateFlow(false)
    private val refreshTicks = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val feedbackChannel = Channel<CommandStatus>(Channel.BUFFERED)
    val feedbackEvents: Flow<CommandStatus> = feedbackChannel.receiveAsFlow()
    private val migrationChannel = Channel<MigrationResult>(Channel.BUFFERED)
    val migrationEvents: Flow<MigrationResult> = migrationChannel.receiveAsFlow()
    val pendingMigrationConflicts: StateFlow<List<SessionConflict>> = repository.pendingMigrationConflictsFlow

    private val ticker: Flow<Unit> = combine(
        repository.snapshotFlow
            .map { snapshot -> snapshot?.sessions?.any { it.state == SnapshotSessionState.ACTIVE } == true }
            .distinctUntilChanged()
            .flatMapLatest { isWearing -> if (isWearing) minuteAlignedTicks() else flowOf(Unit) },
        refreshTicks.onStart { emit(Unit) },
    ) { _, _ -> }

    private val connectionAndNearbyFlow: Flow<Pair<WatchConnectionState, Boolean>> = combine(
        repository.connectionStateFlow,
        repository.nearbyWatchFlow,
    ) { connection, nearby ->
        connection to (nearby is WatchConnectionState.Connected)
    }

    val uiState: StateFlow<TrackerUiState> = combine(
        repository.snapshotFlow,
        connectionAndNearbyFlow,
        repository.isSyncingFlow,
        commandInFlight,
        ticker,
    ) { snapshot, (connection, nearbyConnected), syncing, inFlight, _ ->
        buildState(
            snapshot = snapshot,
            connection = connection,
            nearbyConnected = nearbyConnected,
            syncing = syncing,
            inFlight = inFlight,
            now = Instant.now(clock),
        )
    }
        .distinctUntilChanged()
        .flowOn(defaultDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = TrackerUiState(nowEpochMs = clock.millis(), zoneId = clock.zone),
        )

    fun refresh() {
        refreshTicks.tryEmit(Unit)
    }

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

    fun onRetroactiveResume(minutes: Int) {
        if (minutes <= 0) return
        val startMs = clock.millis() - (minutes * MILLIS_PER_MINUTE)
        dispatchCommand(WatchCommand.ResumeAt(startMs))
    }

    fun onSwitchToAutonomousLocal() {
        repository.switchToAutonomousLocal()
    }

    fun onDismissMigrationConflicts() {
        repository.dismissMigrationConflicts()
    }

    fun onMigrateToWatch(resolution: MigrationConflictResolution = MigrationConflictResolution.PROMPT) {
        if (commandInFlight.value) return
        viewModelScope.launch {
            commandInFlight.value = true
            try {
                val result = repository.migrateToWatch(clock.millis(), resolution)
                if (result != MigrationResult.WATCH_OVERLAP_CONFLICTS) {
                    migrationChannel.send(result)
                }
            } finally {
                commandInFlight.value = false
            }
        }
    }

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

    private fun minuteAlignedTicks(): Flow<Unit> = flow {
        emit(Unit)
        while (true) {
            val nowMs = clock.millis()
            val remainder = Math.floorMod(nowMs, TICK_INTERVAL_MS)
            val delayMs = if (remainder == 0L) TICK_INTERVAL_MS else TICK_INTERVAL_MS - remainder
            delay(delayMs.milliseconds)
            emit(Unit)
        }
    }

    private fun buildState(
        snapshot: CompanionSnapshot?,
        connection: WatchConnectionState,
        nearbyConnected: Boolean,
        syncing: Boolean,
        inFlight: Boolean,
        now: Instant,
    ): TrackerUiState {
        val zone = clock.zone
        if (snapshot == null) {
            return TrackerUiState(
                connectionState = connection,
                nearbyWatchConnected = nearbyConnected,
                isSyncing = syncing,
                isCommandInFlight = inFlight,
                nowEpochMs = now.toEpochMilli(),
                zoneId = zone,
            )
        }
        val active = SnapshotAnalytics.computeActiveProgress(snapshot, now, zone)
        val summaries = SnapshotAnalytics.computeDailySummaries(snapshot, now, zone)
        val today = now.atZone(zone).toLocalDate()
        val streak = SnapshotAnalytics.computeStreak(summaries, today)
        val catchUp = SnapshotAnalytics.computeCatchUp48h(summaries, active.goalHours, today)
        val nextTest = SnapshotAnalytics.computeNextTestDate(snapshot.spermTests, snapshot.settings.nextTestOverrideEpochMs)
        val daysUntil = SnapshotAnalytics.daysUntil(nextTest, now, zone)
        return TrackerUiState(
            connectionState = connection,
            nearbyWatchConnected = nearbyConnected,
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
            nowEpochMs = now.toEpochMilli(),
            zoneId = zone,
        )
    }

    companion object {
        internal const val TICK_INTERVAL_MS = 60_000L
        private const val MILLIS_PER_MINUTE = 60_000L
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
