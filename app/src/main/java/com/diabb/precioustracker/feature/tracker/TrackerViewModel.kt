package com.diabb.precioustracker.feature.tracker

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearEngine
import com.diabb.precioustracker.core.domain.WearStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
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

    private val ticker = MutableStateFlow(timeSource.now())

    val uiState: StateFlow<TrackerUiState> = combine(
        controller.activeSessionFlow,
        controller.allSessionsFlow,
        controller.settingsFlow,
        ticker,
    ) { active, all, settings, now ->
        val zone = timeSource.zoneId()
        TrackerUiState(
            progress = WearEngine.computeActiveProgress(
                activeSession = active,
                allSessions = all,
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

    init {
        viewModelScope.launch {
            while (isActive) {
                delay(TICK_INTERVAL_MS)
                if (uiState.value.progress.status == WearStatus.WEARING) {
                    ticker.value = timeSource.now()
                }
            }
        }
    }

    fun onAction(action: TrackerAction) {
        when (action) {
            TrackerAction.TogglePrimary -> viewModelScope.launch {
                controller.togglePrimaryAction()
                ticker.value = timeSource.now()
            }

            TrackerAction.FinishSession -> viewModelScope.launch {
                controller.finish()
                ticker.value = timeSource.now()
            }

            TrackerAction.TickNow -> {
                ticker.value = timeSource.now()
            }
        }
    }

    companion object {
        private const val TICK_INTERVAL_MS = 15_000L
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
