package com.diabb.precioustracker.feature.tracker

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.core.data.SessionState
import com.diabb.precioustracker.core.data.SessionWithSegments
import com.diabb.precioustracker.core.di.DefaultDispatcher
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearEngine
import com.diabb.precioustracker.core.domain.WearStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@Immutable
data class TrackerUiState(
    val progress: ActiveWearProgress = ActiveWearProgress(),
    val now: Instant = Instant.EPOCH,
    val zoneId: ZoneId = ZoneId.systemDefault(),
)

sealed interface TrackerAction {
    data object TogglePrimary : TrackerAction
    data object FinishSession : TrackerAction
    data object TickNow : TrackerAction
}

@HiltViewModel
class TrackerViewModel @Inject constructor(
    private val controller: TrackingController,
    private val timeSource: TimeSource,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val manualTicks = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val tickEvents: Flow<Unit> = merge(
        controller.activeSessionFlow
            .map { it?.session?.state == SessionState.ACTIVE }
            .distinctUntilChanged()
            .flatMapLatest { wearing -> if (wearing) minuteAlignedTicks() else flowOf(Unit) },
        manualTicks,
    ).shareIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(),
        replay = 0,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val todaySessions: Flow<List<SessionWithSegments>> = combine(
        controller.activeSessionFlow,
        tickEvents.onStart { emit(Unit) },
    ) { active, _ ->
        val zone = timeSource.zoneId()
        val referenceInstant = active?.session?.startedAt ?: timeSource.now()
        referenceInstant.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()
    }
        .distinctUntilChanged()
        .flatMapLatest { dayStart -> controller.todaySessionsFlow(dayStart) }

    val uiState: StateFlow<TrackerUiState> = combine(
        controller.activeSessionFlow,
        todaySessions,
        controller.settingsFlow,
        tickEvents.onStart { emit(Unit) },
    ) { active, today, settings, _ ->
        val now = maxOf(
            timeSource.now(),
            active?.session?.startedAt ?: Instant.EPOCH,
        )
        val zone = timeSource.zoneId()
        TrackerUiState(
            progress = WearEngine.computeActiveProgress(
                activeSession = active,
                allSessions = today,
                goalHours = settings.goalHours,
                now = now,
                zone = zone,
            ),
            now = now,
            zoneId = zone,
        )
    }.distinctUntilChangedBy { it.toDisplayedMinuteKey() }
        .flowOn(defaultDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = TrackerUiState(now = timeSource.now(), zoneId = timeSource.zoneId()),
        )

    fun onAction(action: TrackerAction) {
        when (action) {
            TrackerAction.TogglePrimary -> viewModelScope.launch {
                controller.togglePrimaryAction()
                manualTicks.tryEmit(Unit)
            }

            TrackerAction.FinishSession -> viewModelScope.launch {
                controller.finish()
                manualTicks.tryEmit(Unit)
            }

            TrackerAction.TickNow -> {
                manualTicks.tryEmit(Unit)
            }
        }
    }

    private fun minuteAlignedTicks(): Flow<Unit> = flow {
        emit(Unit)
        while (true) {
            val nowMs = timeSource.now().toEpochMilli()
            val remainder = Math.floorMod(nowMs, TICK_INTERVAL_MS)
            val delayMs = if (remainder == 0L) TICK_INTERVAL_MS else TICK_INTERVAL_MS - remainder
            delay(delayMs.milliseconds)
            emit(Unit)
        }
    }

    private fun TrackerUiState.toDisplayedMinuteKey(): DisplayedMinuteKey = DisplayedMinuteKey(
        status = progress.status,
        activeSessionId = progress.activeSessionId,
        wornMinutes = progress.wornMillis / TICK_INTERVAL_MS,
        goalHours = progress.goalHours,
        isGoalReached = progress.isGoalReached,
        isOvertime24h = progress.isOvertime24h,
        estimatedGoalEndMinute = progress.estimatedGoalEnd?.epochSecond?.floorDiv(SECONDS_PER_MINUTE),
        nowEpochMinute = now.epochSecond.floorDiv(SECONDS_PER_MINUTE),
        zoneId = zoneId,
    )

    private data class DisplayedMinuteKey(
        val status: WearStatus,
        val activeSessionId: Long?,
        val wornMinutes: Long,
        val goalHours: Int,
        val isGoalReached: Boolean,
        val isOvertime24h: Boolean,
        val estimatedGoalEndMinute: Long?,
        val nowEpochMinute: Long,
        val zoneId: ZoneId,
    )

    companion object {
        internal const val TICK_INTERVAL_MS = 60_000L
        internal const val STOP_TIMEOUT_MS = 5_000L
        private const val SECONDS_PER_MINUTE = 60L
    }
}
