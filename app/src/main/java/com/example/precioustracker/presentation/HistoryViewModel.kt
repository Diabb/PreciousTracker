package com.example.precioustracker.presentation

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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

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

    /**
     * Tick lent (30s) pour détecter le changement de jour dans l'historique.
     */
    private val tick = flow {
        while (true) {
            emit(timeProvider.now())
            delay(30.seconds)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), timeProvider.now())

    val now: StateFlow<Instant> = tick
    val themeState: StateFlow<Int> = themeStateHolder.theme
    val goalHours: StateFlow<Int> = goalPreferences.getGoalHoursFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), goalPreferences.getGoalHours())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val historyState: StateFlow<List<DailyTrackingSummary>> = tick
        .map { it.atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
        .distinctUntilChanged()
        .flatMapLatest { today ->
            val start = today.minusDays(29).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()
            val end = today.plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()
            repository.getSessionsOverlapping(start, end)
        }
        .map { sessions ->
            val now = timeProvider.now()
            val today = now.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            val requestedStart = today.minusDays(29)
            val gc = GoalCalculator(goalPreferences.getGoalHours())
            calculator.calculateDailySummaries(
                sessions = sessions, 
                goalCalculator = gc, 
                now = now,
                requestedStartDate = requestedStart
            )
        }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentStreak: StateFlow<Int> = historyState
        .map { summaries ->
            summaries.sortedByDescending { it.date }
                .takeWhile { it.isGoalReached }
                .size
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch { deleteSessionUseCase(sessionId) }
    }

    suspend fun addManualSession(start: Instant, end: Instant): AddManualSessionUseCase.Result =
        addManualSessionUseCase(start, end)

    suspend fun exportDataToFile(context: android.content.Context): java.io.File? {
        val sessions = repository.getAllSessionsWithSegments().first()
        if (sessions.isEmpty()) return null
        return csvExporter.writeToCache(context, sessions, goalPreferences.getGoalHours(), timeProvider.now())
    }
}
