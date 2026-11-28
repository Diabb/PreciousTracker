package com.diabb.precioustracker.feature.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.core.domain.DayBarPoint
import com.diabb.precioustracker.core.domain.DaySummary
import com.diabb.precioustracker.core.domain.ManualSessionResult
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

@Immutable
data class HistoryUiState(
    val days: ImmutableList<DaySummary> = persistentListOf(),
    val last7Days: ImmutableList<DayBarPoint> = persistentListOf(),
    val streak: Int = 0,
    val goalHours: Int = 15,
    val today: LocalDate = LocalDate.now(),
    val zoneId: ZoneId = ZoneId.systemDefault(),
)

sealed interface HistoryAction {
    data class DeleteSession(val sessionId: Long) : HistoryAction
    data class AddManualSession(
        val date: LocalDate,
        val startTime: LocalTime,
        val endTime: LocalTime,
    ) : HistoryAction
}

sealed interface ManualSessionEvent {
    data object Saved : ManualSessionEvent
    data class Error(val result: ManualSessionResult) : ManualSessionEvent
}

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val controller: TrackingController,
    private val timeSource: TimeSource,
) : ViewModel() {
    private val _events = Channel<ManualSessionEvent>(Channel.BUFFERED)
    val events: Flow<ManualSessionEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<HistoryUiState> = combine(
        controller.allSessionsFlow,
        controller.settingsFlow,
    ) { sessions, settings ->
        val now = timeSource.now()
        val zone = timeSource.zoneId()
        val today = now.atZone(zone).toLocalDate()
        val summaries = WearEngine.computeDailySummaries(
            sessions = sessions,
            goalHours = settings.goalHours,
            now = now,
            zone = zone,
        )
        HistoryUiState(
            days = summaries,
            last7Days = WearEngine.computeLast7Days(summaries, settings.goalHours, today),
            streak = WearEngine.computeStreak(summaries, today),
            goalHours = settings.goalHours,
            today = today,
            zoneId = zone,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = HistoryUiState(
                today = timeSource.now().atZone(timeSource.zoneId()).toLocalDate(),
                zoneId = timeSource.zoneId(),
            ),
        )

    fun onAction(action: HistoryAction) {
        when (action) {
            is HistoryAction.DeleteSession -> viewModelScope.launch {
                controller.deleteSession(action.sessionId)
            }
            is HistoryAction.AddManualSession -> viewModelScope.launch {
                val zone = timeSource.zoneId()
                val now = timeSource.now()
                val crossesMidnight = action.endTime.isBefore(action.startTime)
                var startDate = action.date
                var endDate = if (crossesMidnight) action.date.plusDays(1) else action.date
                var endInstant: Instant = endDate.atTime(action.endTime).atZone(zone).toInstant()
                if (crossesMidnight && endInstant.isAfter(now)) {
                    startDate = action.date.minusDays(1)
                    endDate = action.date
                    endInstant = endDate.atTime(action.endTime).atZone(zone).toInstant()
                }
                val startInstant: Instant = startDate.atTime(action.startTime).atZone(zone).toInstant()
                val result = controller.addManualSession(startInstant, endInstant)
                if (result == ManualSessionResult.Success) {
                    _events.send(ManualSessionEvent.Saved)
                } else {
                    _events.send(ManualSessionEvent.Error(result))
                }
            }
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
