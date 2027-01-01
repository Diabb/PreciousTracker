package com.diabb.precioustracker.feature.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.core.data.SessionWithSegments
import com.diabb.precioustracker.core.di.DefaultDispatcher
import com.diabb.precioustracker.core.domain.DayBarPoint
import com.diabb.precioustracker.core.domain.DaySummary
import com.diabb.precioustracker.core.domain.ManualSessionResult
import com.diabb.precioustracker.core.domain.RemoveWearTimeResult
import com.diabb.precioustracker.core.domain.SegmentSummary
import com.diabb.precioustracker.core.domain.SessionSummary
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

@Immutable
data class HistoryMonthGroup(val yearMonth: YearMonth, val days: ImmutableList<DaySummary>, val goalMetDays: Int)

@Immutable
data class HistoryUiState(
    val days: ImmutableList<DaySummary> = persistentListOf(),
    val olderMonths: ImmutableList<HistoryMonthGroup> = persistentListOf(),
    val last7Days: ImmutableList<DayBarPoint> = persistentListOf(),
    val streak: Int = 0,
    val goalHours: Int = 15,
    val hasOlderHistory: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    val zoneId: ZoneId = ZoneId.systemDefault(),
)

sealed interface HistoryAction {
    data class DeleteSession(val sessionId: Long) : HistoryAction
    data class AddManualSession(val date: LocalDate, val startTime: LocalTime, val endTime: LocalTime) : HistoryAction
    data class RemoveWearTime(val date: LocalDate, val startTime: LocalTime, val endTime: LocalTime) : HistoryAction
    data object LoadMore : HistoryAction
    data object Refresh : HistoryAction
}

sealed interface ManualSessionEvent {
    data object Saved : ManualSessionEvent
    data class Error(val result: ManualSessionResult) : ManualSessionEvent
}

sealed interface RemoveWearTimeEvent {
    data object Saved : RemoveWearTimeEvent
    data class Error(val result: RemoveWearTimeResult) : RemoveWearTimeEvent
}

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val controller: TrackingController,
    private val timeSource: TimeSource,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val _events = Channel<ManualSessionEvent>(Channel.BUFFERED)
    val events: Flow<ManualSessionEvent> = _events.receiveAsFlow()

    private val _removeEvents = Channel<RemoveWearTimeEvent>(Channel.BUFFERED)
    val removeEvents: Flow<RemoveWearTimeEvent> = _removeEvents.receiveAsFlow()

    private val refreshTicks = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val windowDays = MutableStateFlow<Int?>(INITIAL_HISTORY_WINDOW_DAYS)

    private val windowCutoffFlow: Flow<Instant?> = combine(
        windowDays,
        refreshTicks.onStart { emit(Unit) },
    ) { days, _ ->
        val zone = timeSource.zoneId()
        val today = timeSource.now().atZone(zone).toLocalDate()
        days?.let { today.minusDays(it.toLong()).atStartOfDay(zone).toInstant() }
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val windowedHistory: Flow<Pair<List<SessionWithSegments>, Boolean>> = windowCutoffFlow
        .flatMapLatest { since ->
            if (since == null) {
                controller.allSessionsFlow.map { it to false }
            } else {
                combine(
                    controller.sessionsEndingAfterFlow(since),
                    controller.hasSessionsBeforeFlow(since),
                ) { sessions, hasOlder -> sessions to hasOlder }
            }
        }

    val uiState: StateFlow<HistoryUiState> = combine(
        windowedHistory,
        controller.settingsFlow,
        refreshTicks.onStart { emit(Unit) },
    ) { history, settings, _ ->
        val (sessions, hasOlderInDb) = history
        val now = timeSource.now()
        val zone = timeSource.zoneId()
        val today = now.atZone(zone).toLocalDate()
        val summaries = WearEngine.computeDailySummaries(
            sessions = sessions,
            goalHours = settings.goalHours,
            now = now,
            zone = zone,
        )
        val streak = WearEngine.computeStreak(summaries, today)
        val currentWindow = windowDays.value
        if (currentWindow != null && streak >= currentWindow - WINDOW_SAFETY_MARGIN_DAYS) {
            windowDays.value = nextWindowDays(currentWindow)
        }
        val recentCutoff = today.minusDays(RECENT_DAYS_COUNT - 1L)
        val recentDays = summaries.filter { !it.date.isBefore(recentCutoff) }.toImmutableList()
        val olderMonths = summaries
            .filter { it.date.isBefore(recentCutoff) }
            .groupBy { YearMonth.from(it.date) }
            .map { (yearMonth, monthDays) ->
                HistoryMonthGroup(
                    yearMonth = yearMonth,
                    days = monthDays.toImmutableList(),
                    goalMetDays = monthDays.count { it.goalReached },
                )
            }
            .toImmutableList()
        HistoryUiState(
            days = recentDays,
            olderMonths = olderMonths,
            last7Days = WearEngine.computeLast7Days(summaries, settings.goalHours, today),
            streak = streak,
            goalHours = settings.goalHours,
            hasOlderHistory = hasOlderInDb,
            today = today,
            zoneId = zone,
        )
    }.flowOn(defaultDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = HistoryUiState(
                today = timeSource.now().atZone(timeSource.zoneId()).toLocalDate(),
                zoneId = timeSource.zoneId(),
            ),
        )

    val goalHours: StateFlow<Int> = controller.settingsFlow
        .map { it.goalHours }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DEFAULT_GOAL_HOURS,
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDaySummary(date: LocalDate): Flow<DaySummary?> = refreshTicks
        .onStart { emit(Unit) }
        .map { timeSource.zoneId() }
        .distinctUntilChanged()
        .flatMapLatest { zone ->
            val dayStart = date.atStartOfDay(zone).toInstant()
            val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
            combine(
                controller.sessionsOverlappingFlow(dayStart, dayEnd),
                controller.settingsFlow,
                refreshTicks.onStart { emit(Unit) },
            ) { sessions, settings, _ ->
                val now = timeSource.now()
                WearEngine.computeDailySummaries(
                    sessions = sessions,
                    goalHours = settings.goalHours,
                    now = now,
                    zone = zone,
                ).firstOrNull { it.date == date }
            }
        }.flowOn(defaultDispatcher)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePreviousDayCarryoverSessions(date: LocalDate): Flow<ImmutableList<SessionSummary>> = refreshTicks
        .onStart { emit(Unit) }
        .map { timeSource.zoneId() }
        .distinctUntilChanged()
        .flatMapLatest { zone ->
            val dayStart = date.atStartOfDay(zone).toInstant()
            val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
            combine(
                controller.sessionsOverlappingFlow(dayStart, dayEnd),
                controller.settingsFlow,
                refreshTicks.onStart { emit(Unit) },
            ) { sessions, settings, _ ->
                val now = timeSource.now()
                val earlierSessions = sessions.filter {
                    it.session.startedAt.atZone(zone).toLocalDate().isBefore(date)
                }
                WearEngine.computeDailySummaries(
                    sessions = earlierSessions,
                    goalHours = settings.goalHours,
                    now = now,
                    zone = zone,
                )
                    .flatMap { it.sessions }
                    .filter { summary ->
                        summary.segments.any { seg ->
                            val segEnd = seg.endedAt ?: now
                            seg.startedAt.isBefore(dayEnd) && segEnd.isAfter(dayStart)
                        }
                    }
                    .toImmutableList()
            }
        }.flowOn(defaultDispatcher)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeSegmentsAroundDate(date: LocalDate): Flow<ImmutableList<SegmentSummary>> = refreshTicks
        .onStart { emit(Unit) }
        .map { timeSource.zoneId() }
        .distinctUntilChanged()
        .flatMapLatest { zone ->
            val windowStart = date.minusDays(1).atStartOfDay(zone).toInstant()
            val windowEnd = date.plusDays(2).atStartOfDay(zone).toInstant()
            controller.sessionsOverlappingFlow(windowStart, windowEnd).map { sessions ->
                sessions
                    .flatMap { entry ->
                        entry.segments.map { seg -> SegmentSummary(seg.startedAt, seg.endedAt) }
                    }
                    .sortedBy { it.startedAt }
                    .toImmutableList()
            }
        }.flowOn(defaultDispatcher)

    fun currentNow(): Instant = timeSource.now()

    fun currentDate(): LocalDate = timeSource.now().atZone(timeSource.zoneId()).toLocalDate()

    fun currentZoneId(): ZoneId = timeSource.zoneId()

    fun onAction(action: HistoryAction) {
        when (action) {
            HistoryAction.Refresh -> {
                refreshTicks.tryEmit(Unit)
            }
            HistoryAction.LoadMore -> {
                windowDays.value = windowDays.value?.let(::nextWindowDays)
            }
            is HistoryAction.DeleteSession -> viewModelScope.launch {
                controller.deleteSession(action.sessionId)
            }
            is HistoryAction.AddManualSession -> viewModelScope.launch {
                val resolved = resolveAddTimeRange(
                    selectedDate = action.date,
                    startTime = action.startTime,
                    endTime = action.endTime,
                    now = timeSource.now(),
                    zone = timeSource.zoneId(),
                )
                val result = if (resolved == null) {
                    ManualSessionResult.InvalidRange
                } else {
                    controller.addManualSession(resolved.startInstant, resolved.endInstant)
                }
                if (result == ManualSessionResult.Success) {
                    _events.send(ManualSessionEvent.Saved)
                } else {
                    _events.send(ManualSessionEvent.Error(result))
                }
            }
            is HistoryAction.RemoveWearTime -> viewModelScope.launch {
                val result = performWearTimeRemoval(action)
                if (result == RemoveWearTimeResult.Success) {
                    _removeEvents.send(RemoveWearTimeEvent.Saved)
                } else {
                    _removeEvents.send(RemoveWearTimeEvent.Error(result))
                }
            }
        }
    }

    private suspend fun performWearTimeRemoval(action: HistoryAction.RemoveWearTime): RemoveWearTimeResult {
        val zone = timeSource.zoneId()
        val now = timeSource.now()
        return when (val resolved = resolveRemoveTimeRanges(action.date, action.startTime, action.endTime, now, zone)) {
            ResolvedRemoveRange.InvalidRange -> RemoveWearTimeResult.InvalidRange
            ResolvedRemoveRange.FutureEnd -> RemoveWearTimeResult.FutureEnd
            is ResolvedRemoveRange.Candidates -> applyRemovalCandidates(action.date, resolved, now)
        }
    }

    private suspend fun applyRemovalCandidates(targetDate: LocalDate, resolved: ResolvedRemoveRange.Candidates, now: Instant): RemoveWearTimeResult {
        val primary = controller.removeWearTime(
            start = resolved.primaryStart,
            end = resolved.primaryEnd,
            targetDate = targetDate,
        )
        if (primary != RemoveWearTimeResult.NoOverlap) return primary
        val nextStart = resolved.nextDayStart
        val nextEnd = resolved.nextDayEnd
        val nextDayResult = when {
            nextStart == null || nextEnd == null -> null
            !resolved.nextDayEndInFuture -> controller.removeWearTime(
                start = nextStart,
                end = nextEnd,
                targetDate = targetDate,
            )
            nextStart.isBefore(now) && controller.hasOverlappingWear(nextStart, now, targetDate = targetDate) ->
                RemoveWearTimeResult.FutureEnd
            else -> null
        }
        if (nextDayResult != null && nextDayResult != RemoveWearTimeResult.NoOverlap) return nextDayResult
        return controller.removeWearTime(
            start = resolved.primaryStart,
            end = resolved.primaryEnd,
            targetDate = targetDate.minusDays(1),
        )
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L
        private const val DEFAULT_GOAL_HOURS = 15
        private const val RECENT_DAYS_COUNT = 7
        internal const val INITIAL_HISTORY_WINDOW_DAYS = 60
        private const val MEDIUM_HISTORY_WINDOW_DAYS = 180
        private const val LONG_HISTORY_WINDOW_DAYS = 365
        private const val WINDOW_SAFETY_MARGIN_DAYS = 2

        internal fun nextWindowDays(current: Int): Int? = when {
            current < MEDIUM_HISTORY_WINDOW_DAYS -> MEDIUM_HISTORY_WINDOW_DAYS
            current < LONG_HISTORY_WINDOW_DAYS -> LONG_HISTORY_WINDOW_DAYS
            else -> null
        }
    }
}
