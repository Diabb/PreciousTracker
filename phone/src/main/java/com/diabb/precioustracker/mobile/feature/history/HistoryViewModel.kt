package com.diabb.precioustracker.mobile.feature.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.di.DefaultDispatcher
import com.diabb.precioustracker.shared.domain.AdvancedAnalytics
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.HistoryTelemetryAnalytics
import com.diabb.precioustracker.shared.domain.HistoryTelemetryStats
import com.diabb.precioustracker.shared.domain.HistoryWindowStats
import com.diabb.precioustracker.shared.domain.MonthlyStatsPoint
import com.diabb.precioustracker.shared.domain.SnapshotAnalytics
import com.diabb.precioustracker.shared.domain.SnapshotDayBarPoint
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.WearProfileStats
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.WatchCommand
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@Immutable
data class HistoryUiState(
    val windowDays: Int = 7,
    val bars: ImmutableList<SnapshotDayBarPoint> = persistentListOf(),
    val dailySummaries: ImmutableList<SnapshotDaySummary> = persistentListOf(),
    val stats: HistoryWindowStats = HistoryWindowStats(0, 0L, 0, 7),
    val monthlyComparison: ImmutableList<MonthlyStatsPoint> = persistentListOf(),
    val wearProfile: WearProfileStats? = null,
    val telemetry: HistoryTelemetryStats? = null,
    val geekStatsEnabled: Boolean = false,
    val goalHours: Int = 15,
    val isConnected: Boolean = false,
    val isCompanionMode: Boolean = false,
    val isBusy: Boolean = false,
    val isLoaded: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val nowEpochMs: Long = 0L,
    val zoneId: ZoneId = ZoneId.systemDefault(),
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: CompanionRepository,
    private val mobileModeStore: MobileModeStore,
    private val clock: Clock,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val windowDaysFlow = MutableStateFlow(WINDOW_7_DAYS)
    private val busyFlow = MutableStateFlow(false)
    private val refreshTicks = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val feedbackChannel = Channel<CommandStatus>(Channel.BUFFERED)
    val feedbackEvents: Flow<CommandStatus> = feedbackChannel.receiveAsFlow()

    val uiState: StateFlow<HistoryUiState> = combine(
        combine(repository.snapshotFlow, repository.isLoadedFlow, ::Pair),
        repository.connectionStateFlow,
        repository.isCompanionModeFlow,
        combine(windowDaysFlow, refreshTicks.onStart { emit(Unit) }, mobileModeStore.geekStatsEnabled) { days, _, geek -> days to geek },
        busyFlow,
    ) { (snapshot, isLoaded), connection, isCompanionMode, (windowDays, geekEnabled), busy ->
        buildState(snapshot, isLoaded, connection, isCompanionMode, windowDays, geekEnabled, busy)
    }
        .flowOn(defaultDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = HistoryUiState(
                isLoaded = repository.isLoadedFlow.value,
                today = currentDate(),
                nowEpochMs = clock.millis(),
                zoneId = clock.zone,
                geekStatsEnabled = mobileModeStore.geekStatsEnabled.value,
            ),
        )

    fun refresh() {
        refreshTicks.tryEmit(Unit)
    }

    fun currentNow(): Instant = Instant.now(clock)

    fun currentDate(): LocalDate = Instant.now(clock).atZone(clock.zone).toLocalDate()

    fun setWindowDays(days: Int) {
        windowDaysFlow.value = when (days) {
            WINDOW_90_DAYS -> WINDOW_90_DAYS
            WINDOW_30_DAYS -> WINDOW_30_DAYS
            else -> WINDOW_7_DAYS
        }
    }

    fun daySummaryFor(epochDay: Long): SnapshotDaySummary? = uiState.value.dailySummaries.firstOrNull { it.date.toEpochDay() == epochDay }

    fun hasLocalOverlap(startEpochMs: Long, endEpochMs: Long): Boolean {
        val snapshot = repository.snapshotFlow.value ?: return false
        return SnapshotAnalytics.hasOverlap(startEpochMs, endEpochMs, snapshot.sessions, clock.millis())
    }

    fun addManualSession(startEpochMs: Long, endEpochMs: Long, onSaved: () -> Unit = {}) {
        val nowMs = clock.millis()
        val preError = when {
            endEpochMs <= startEpochMs -> CommandStatus.INVALID_RANGE
            endEpochMs > nowMs -> CommandStatus.FUTURE_END
            hasLocalOverlap(startEpochMs, endEpochMs) -> CommandStatus.OVERLAP
            else -> null
        }
        if (preError != null) {
            viewModelScope.launch { feedbackChannel.send(preError) }
        } else {
            sendMutation(WatchCommand.AddManualSession(startEpochMs, endEpochMs), onSaved)
        }
    }

    fun removeWearTime(startEpochMs: Long, endEpochMs: Long, targetDateEpochDay: Long?, onSaved: () -> Unit = {}) {
        val nowMs = clock.millis()
        val preError = when {
            endEpochMs <= startEpochMs -> CommandStatus.INVALID_RANGE
            endEpochMs > nowMs -> CommandStatus.FUTURE_END
            else -> null
        }
        if (preError != null) {
            viewModelScope.launch { feedbackChannel.send(preError) }
        } else {
            sendMutation(WatchCommand.RemoveWearTime(startEpochMs, endEpochMs, targetDateEpochDay), onSaved)
        }
    }

    fun deleteSession(sessionId: Long) {
        sendMutation(WatchCommand.DeleteSession(sessionId))
    }

    private fun sendMutation(command: WatchCommand, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            busyFlow.value = true
            try {
                val response = repository.sendCommand(command)
                feedbackChannel.send(response.status)
                if (response.status == CommandStatus.OK) {
                    onSaved()
                }
            } finally {
                busyFlow.value = false
            }
        }
    }

    private fun buildState(
        snapshot: CompanionSnapshot?,
        isLoaded: Boolean,
        connection: WatchConnectionState,
        isCompanionMode: Boolean,
        windowDays: Int,
        geekEnabled: Boolean,
        busy: Boolean,
    ): HistoryUiState {
        val now = Instant.now(clock)
        val zone = clock.zone
        val today = now.atZone(zone).toLocalDate()
        val isConnected = connection.isWritable
        if (snapshot == null) {
            return HistoryUiState(
                windowDays = windowDays,
                stats = HistoryWindowStats(0, 0L, 0, windowDays),
                geekStatsEnabled = geekEnabled,
                isConnected = isConnected,
                isCompanionMode = isCompanionMode,
                isBusy = busy,
                isLoaded = isLoaded,
                today = today,
                nowEpochMs = now.toEpochMilli(),
                zoneId = zone,
            )
        }
        val summaries = SnapshotAnalytics.computeDailySummaries(snapshot, now, zone)
        val bars = SnapshotAnalytics.computeDayBars(summaries, snapshot.settings.goalHours, today, windowDays)
        val stats = SnapshotAnalytics.computeWindowStats(summaries, today, windowDays, snapshot.settings.goalHours)
        val monthlyComparison = AdvancedAnalytics.computeMonthlyComparison(summaries, today).toImmutableList()
        val wearProfile = AdvancedAnalytics.computeWearProfile(summaries, today, zone, WINDOW_90_DAYS).takeIf { it.analyzedDays > 0 }
        val telemetry = if (geekEnabled) {
            HistoryTelemetryAnalytics.compute(summaries, today, zone, snapshot.settings.goalHours)
        } else {
            null
        }
        return HistoryUiState(
            windowDays = windowDays,
            bars = bars.toImmutableList(),
            dailySummaries = summaries.toImmutableList(),
            stats = stats,
            monthlyComparison = monthlyComparison,
            wearProfile = wearProfile,
            telemetry = telemetry,
            geekStatsEnabled = geekEnabled,
            goalHours = snapshot.settings.goalHours,
            isConnected = isConnected,
            isCompanionMode = isCompanionMode,
            isBusy = busy,
            isLoaded = isLoaded,
            today = today,
            nowEpochMs = now.toEpochMilli(),
            zoneId = zone,
        )
    }

    companion object {
        const val WINDOW_7_DAYS = 7
        const val WINDOW_30_DAYS = 30
        const val WINDOW_90_DAYS = DomainConstants.WINDOW_90_DAYS
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
