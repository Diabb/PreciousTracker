package com.example.trackerano.presentation

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.trackerano.data.GoalPreferences
import com.example.trackerano.data.SessionStatus
import com.example.trackerano.data.TrackingRepository
import com.example.trackerano.data.TrackingSession
import com.example.trackerano.domain.DailyTrackingSummary
import com.example.trackerano.domain.GetTodayProgressUseCase
import com.example.trackerano.domain.GoalCalculator
import com.example.trackerano.domain.TrackingCalculator
import com.example.trackerano.domain.TrackingEngine
import com.example.trackerano.export.CsvExporter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.time.Duration.Companion.seconds

class TrackingViewModel(
    private val repository: TrackingRepository,
    private val engine: TrackingEngine,
    getTodayProgressUseCase: GetTodayProgressUseCase,
    private val goalPreferences: GoalPreferences,
    private val csvExporter: CsvExporter = CsvExporter(),
    private val calculator: TrackingCalculator = TrackingCalculator()
) : ViewModel() {

    private val trackingStatus = repository.getActiveSessionFlow()
        .map { it?.status == SessionStatus.TRACKING }
        .distinctUntilChanged()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val tick = trackingStatus.flatMapLatest { isTracking ->
        flow {
            while (true) {
                emit(Instant.now())
                delay(if (isTracking) 1.seconds else 30.seconds)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Instant.now())

    // Flux unique et partagé pour la progression (Phase 2)
    val uiState: StateFlow<TrackingUiState> = getTodayProgressUseCase.observe(tick)
        .map { progress ->
            val isSessionTooLong = progress.activeSession?.let {
                (progress.activeSessionDurationMillis >= 24 * 60 * 60 * 1000L)
            } ?: false

            TrackingUiState(
                totalDurationMillis = progress.totalMillis,
                activeSession = progress.activeSession,
                isTracking = progress.activeSession?.status == SessionStatus.TRACKING,
                isPaused = progress.activeSession?.status == SessionStatus.PAUSED,
                progress = progress.progress,
                isSessionTooLong = isSessionTooLong,
                isGoalReached = progress.isGoalReached
            )
        }
        .catch { e -> 
            android.util.Log.e("TrackingViewModel", "Error in uiState flow", e)
            emit(TrackingUiState()) // Fallback state on error
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            TrackingUiState()
        )

    init {
        // Logique de notification (sécurité)
        viewModelScope.launch {
            uiState
                .map { it.isTracking }
                .distinctUntilChanged()
                .collect { tracking ->
                    try {
                        if (tracking) {
                            engine.scheduler?.scheduleGoalCheck()
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("TrackingViewModel", "Error scheduling goal check", e)
                    }
                }
        }
    }

    fun toggleTracking() {
        viewModelScope.launch {
            val currentState = uiState.value
            val activeSession = currentState.activeSession

            if (activeSession == null) {
                engine.start()
            } else if (activeSession.status == SessionStatus.TRACKING) {
                engine.pause(activeSession.id)
            } else if (activeSession.status == SessionStatus.PAUSED) {
                engine.resume(activeSession.id)
            }
        }
    }

    fun stopTracking() {
        viewModelScope.launch {
            uiState.value.activeSession?.let { engine.stop(it.id) }
        }
    }

    /**
     * Fournit les résumés quotidiens pour l'historique.
     * Utilise le moteur de calcul centralisé (Phase 1).
     */
    fun getDailyHistory(): Flow<List<DailyTrackingSummary>> {
        return repository.getAllSessionsWithSegments().map { sessions ->
            val gc = GoalCalculator(goalPreferences.getGoalHours())
            calculator.calculateDailySummaries(sessions, gc)
        }
    }

    fun getSummaryForDate(date: java.time.LocalDate): Flow<DailyTrackingSummary?> {
        return getDailyHistory().map { history ->
            history.find { it.date == date }
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            engine.clearAll()
        }
    }

    suspend fun exportDataToFile(context: android.content.Context): java.io.File? {
        val sessions = repository.getAllSessionsWithSegments().first()
        if (sessions.isEmpty()) return null
        return csvExporter.writeToCache(context, sessions)
    }

    fun getGoalHours() = goalPreferences.getGoalHours()
    
    fun setGoalHours(hours: Int) {
        goalPreferences.setGoalHours(hours)
    }

    fun isGoalNotifEnabled() = goalPreferences.isGoalNotificationEnabled()
    fun setGoalNotifEnabled(enabled: Boolean) = goalPreferences.setGoalNotificationEnabled(enabled)
    
    fun isReminderNotifEnabled() = goalPreferences.isReminderNotificationEnabled()
    fun setReminderNotifEnabled(enabled: Boolean) = goalPreferences.setReminderNotificationEnabled(enabled)
}

@Immutable
data class TrackingUiState(
    val totalDurationMillis: Long = 0,
    val activeSession: TrackingSession? = null,
    val isTracking: Boolean = false,
    val isPaused: Boolean = false,
    val progress: Float = 0f,
    val isSessionTooLong: Boolean = false,
    val isGoalReached: Boolean = false
)
