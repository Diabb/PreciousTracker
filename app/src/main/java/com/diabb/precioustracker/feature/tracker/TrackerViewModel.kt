package com.diabb.precioustracker.feature.tracker

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.core.data.SessionState
import com.diabb.precioustracker.core.data.SessionWithSegments
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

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
) : ViewModel() {

    private val manualTicks = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ticker: StateFlow<Instant> = merge(
        controller.activeSessionFlow
            .map { it?.session?.state == SessionState.ACTIVE }
            .distinctUntilChanged()
            .flatMapLatest { wearing -> if (wearing) periodicTicks() else flowOf(Unit) },
        manualTicks,
    ).map { timeSource.now() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(),
            initialValue = timeSource.now(),
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val todaySessions: Flow<List<SessionWithSegments>> = ticker
        .map { now ->
            val zone = timeSource.zoneId()
            now.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()
        }
        .distinctUntilChanged()
        .flatMapLatest { dayStart -> controller.todaySessionsFlow(dayStart) }

    val uiState: StateFlow<TrackerUiState> = combine(
        controller.activeSessionFlow,
        todaySessions,
        controller.settingsFlow,
        ticker,
    ) { active, today, settings, now ->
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
    }.flowOn(Dispatchers.Default)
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

    private fun periodicTicks(): Flow<Unit> = flow {
        emit(Unit)
        while (true) {
            delay(TICK_INTERVAL_MS)
            emit(Unit)
        }
    }

    companion object {
        internal const val TICK_INTERVAL_MS = 15_000L
        internal const val STOP_TIMEOUT_MS = 5_000L
    }
}
