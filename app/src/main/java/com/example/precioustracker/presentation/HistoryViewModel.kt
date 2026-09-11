package com.example.precioustracker.presentation

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.DailyTrackingSummary
import com.example.precioustracker.domain.GoalCalculator
import com.example.precioustracker.domain.TrackingCalculator
import com.example.precioustracker.domain.theme.ThemeStateHolder
import com.example.precioustracker.domain.time.TimeProvider
import com.example.precioustracker.domain.usecase.AddManualSessionUseCase
import com.example.precioustracker.domain.usecase.DeleteSessionUseCase
import com.example.precioustracker.export.CsvExporter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId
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
    private val csvExporter: CsvExporter,
    private val addManualSessionUseCase: AddManualSessionUseCase,
    private val deleteSessionUseCase: DeleteSessionUseCase,
    private val timeProvider: TimeProvider,
    themeStateHolder: ThemeStateHolder,
) : ViewModel() {

    private val tick = flow {
        while (true) {
            emit(timeProvider.now())
            delay(INACTIVE_TICK_SECONDS.seconds)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), timeProvider.now())

    val now: StateFlow<Instant> = tick
    val themeState: StateFlow<Int> = themeStateHolder.theme
    val goalHours: StateFlow<Int> = goalPreferences.goalHoursFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), GoalPreferences.DEFAULT_GOAL_HOURS)

    @OptIn(ExperimentalCoroutinesApi::class)
    val historyState: StateFlow<List<DailyTrackingSummary>> = combine(
        tick.map { it.atZone(ZoneId.systemDefault()).toLocalDate() }.distinctUntilChanged().flatMapLatest { today ->
            val start = today.minusDays(HISTORY_WINDOW_DAYS).atStartOfDay(ZoneId.systemDefault()).toInstant()
            val end = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
            repository.getSessionsOverlapping(start, end)
        },
        goalPreferences.goalHoursFlow,
        tick,
    ) { sessions, targetGoalHours, now ->
        val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
        val requestedStart = today.minusDays(HISTORY_WINDOW_DAYS)
        val gc = GoalCalculator(targetGoalHours)
        calculator.calculateDailySummaries(
            sessions = sessions, 
            goalCalculator = gc, 
            now = now,
            requestedStartDate = requestedStart,
        )
    }
    .flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), emptyList())

    val currentStreak: StateFlow<Int> = historyState
        .map { summaries ->
            summaries.sortedByDescending { it.date }
                .takeWhile { it.isGoalReached }
                .size
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), 0)

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch { deleteSessionUseCase(sessionId) }
    }

    suspend fun addManualSession(start: Instant, end: Instant): AddManualSessionUseCase.Result =
        addManualSessionUseCase(start, end)

    suspend fun exportDataToFile(context: Context): File? {
        val sessions = repository.getAllSessionsWithSegments().first()
        if (sessions.isEmpty()) return null
        return csvExporter.writeToCache(context, sessions, goalPreferences.getGoalHours(), timeProvider.now())
    }
}
