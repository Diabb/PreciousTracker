package com.diabb.precioustracker.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.DailyTrackingSummary
import com.diabb.precioustracker.domain.GoalCalculator
import com.diabb.precioustracker.domain.TrackingCalculator
import com.diabb.precioustracker.domain.time.TimeProvider
import com.diabb.precioustracker.domain.usecase.AddManualSessionUseCase
import com.diabb.precioustracker.domain.usecase.DeleteSessionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

private const val INACTIVE_TICK_SECONDS = 30L
private const val HISTORY_WINDOW_DAYS = 29L
private const val SUBSCRIPTION_TIMEOUT_MS = 5000L

/**
 * ViewModel gérant l'état de l'écran d'historique.
 */
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: TrackingRepository,
    private val calculator: TrackingCalculator,
    private val goalPreferences: GoalPreferences,
    private val addManualSessionUseCase: AddManualSessionUseCase,
    private val deleteSessionUseCase: DeleteSessionUseCase,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private val tick = flow {
        while (true) {
            emit(timeProvider.now())
            delay(INACTIVE_TICK_SECONDS.seconds)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), timeProvider.now())

    val now: StateFlow<Instant> = tick
    val goalHours: StateFlow<Int> = goalPreferences.goalHoursFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), GoalPreferences.DEFAULT_GOAL_HOURS)

    @OptIn(ExperimentalCoroutinesApi::class)
    val historyState: StateFlow<List<DailyTrackingSummary>> = combine(
        tick.map { it.atZone(timeProvider.zoneId()).toLocalDate() }.distinctUntilChanged().flatMapLatest { today ->
            val zone = timeProvider.zoneId()
            val start = today.minusDays(HISTORY_WINDOW_DAYS).atStartOfDay(zone).toInstant()
            val end = today.plusDays(1).atStartOfDay(zone).toInstant()
            repository.getSessionsOverlapping(start, end)
        },
        goalPreferences.goalHoursFlow,
        tick,
    ) { sessions, targetGoalHours, now ->
        val zone = timeProvider.zoneId()
        val today = now.atZone(zone).toLocalDate()
        val requestedStart = today.minusDays(HISTORY_WINDOW_DAYS)
        val gc = GoalCalculator(targetGoalHours)
        calculator.calculateDailySummaries(
            sessions = sessions,
            goalCalculator = gc,
            zoneId = zone,
            now = now,
            requestedStartDate = requestedStart,
        )
    }
    .flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), emptyList())

    val currentStreak: StateFlow<Int> = combine(historyState, now) { summaries, currentInstant ->
        val today = currentInstant.atZone(timeProvider.zoneId()).toLocalDate()
        // Le jour en cours ne compte dans la série que s'il est déjà atteint :
        // un port en cours (ex. démarré à 6h, objectif pas encore atteint) ne doit pas
        // remettre la série à 0 le matin.
        summaries.sortedByDescending { it.date }
            .dropWhile { it.date == today && !it.isGoalReached }
            .takeWhile { it.isGoalReached }
            .size
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), 0)

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch { deleteSessionUseCase(sessionId) }
    }

    suspend fun addManualSession(start: Instant, end: Instant): AddManualSessionUseCase.Result =
        addManualSessionUseCase(start, end)
}
