package com.example.precioustracker.presentation

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.data.TrackingSession
import com.example.precioustracker.domain.DailyTrackingSummary
import com.example.precioustracker.domain.GetTodayProgressUseCase
import com.example.precioustracker.domain.GoalCalculator
import com.example.precioustracker.domain.TrackingCalculator
import com.example.precioustracker.domain.time.TimeProvider
import com.example.precioustracker.domain.usecase.*
import com.example.precioustracker.export.CsvExporter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/**
 * ViewModel central pilotant l'état de l'interface utilisateur.
 * Gère la réactivité temporelle, l'historique glissant et la coordination des Use Cases.
 */
@HiltViewModel
class TrackingViewModel @Inject constructor(
    private val repository: TrackingRepository,
    private val startTrackingUseCase: StartTrackingUseCase,
    private val pauseTrackingUseCase: PauseTrackingUseCase,
    private val resumeTrackingUseCase: ResumeTrackingUseCase,
    private val stopTrackingUseCase: StopTrackingUseCase,
    private val clearAllDataUseCase: ClearAllDataUseCase,
    private val addManualSessionUseCase: AddManualSessionUseCase,
    private val refreshSchedulingUseCase: RefreshSchedulingUseCase,
    getTodayProgressUseCase: GetTodayProgressUseCase,
    private val goalPreferences: GoalPreferences,
    private val csvExporter: CsvExporter,
    private val calculator: TrackingCalculator,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    // --- Flux de Statut ---
    
    private val trackingStatus = repository.getActiveSessionFlow()
        .map { it?.status == SessionStatus.TRACKING }
        .distinctUntilChanged()

    private val _isScreenVisible = MutableStateFlow(value = true)

    /**
     * Source d'impulsions temporelles intelligente.
     * Tique chaque seconde si actif et visible, sinon ralentit à 30s pour économiser la batterie.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val tick = combine(trackingStatus, _isScreenVisible) { isTracking, isVisible ->
        isTracking && isVisible
    }.flatMapLatest { active ->
        flow {
            while (true) {
                emit(timeProvider.now())
                delay(if (active) 1.seconds else 30.seconds)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), timeProvider.now())

    fun setScreenVisible(visible: Boolean) {
        _isScreenVisible.value = visible
    }

    // --- État de l'Interface de Suivi ---

    private val _themeState = MutableStateFlow(goalPreferences.getTheme())
    val themeState: StateFlow<Int> = _themeState.asStateFlow()

    /**
     * État UI réactif combinant la progression calculée et les préférences.
     */
    val uiState: StateFlow<TrackingUiState> = getTodayProgressUseCase.observe(tick)
        .combine(_themeState) { progress, theme ->
            val isSessionTooLong = progress.activeSession?.let {
                progress.activeSessionDurationMillis >= (24 * 60 * 60 * 1000L)
            } ?: false

            TrackingUiState(
                totalDurationMillis = progress.totalMillis,
                activeSession = progress.activeSession,
                isTracking = progress.activeSession?.status == SessionStatus.TRACKING,
                isPaused = progress.activeSession?.status == SessionStatus.PAUSED,
                progress = progress.progress,
                isSessionTooLong = isSessionTooLong,
                isGoalReached = progress.isGoalReached,
                theme = theme,
                now = progress.now
            )
        }
        .catch { e -> 
            android.util.Log.e("TrackingViewModel", "Error in uiState flow", e)
            emit(TrackingUiState())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TrackingUiState())

    // --- Historique Glissant (30 Jours) ---

    /**
     * Historique pré-calculé. Ne se met à jour que si les données changent ou si la journée change.
     * Utilise une fenêtre calendaire locale pour gérer les changements d'heure (DST).
     */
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
            val gc = GoalCalculator(goalPreferences.getGoalHours())
            calculator.calculateDailySummaries(sessions, gc)
        }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Réglages ---

    private val _settingsState = MutableStateFlow(
        SettingsUiState(
            goalHours = goalPreferences.getGoalHours(),
            isGoalNotifEnabled = goalPreferences.isGoalNotificationEnabled(),
            isReminderNotifEnabled = goalPreferences.isReminderNotificationEnabled()
        )
    )
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    // --- Actions (Délégation aux Use Cases) ---

    fun startTracking() {
        viewModelScope.launch { startTrackingUseCase() }
    }

    fun pauseTracking() {
        viewModelScope.launch {
            uiState.value.activeSession?.let { pauseTrackingUseCase(it.id) }
        }
    }

    fun resumeTracking() {
        viewModelScope.launch {
            uiState.value.activeSession?.let { resumeTrackingUseCase(it.id) }
        }
    }

    fun stopTracking() {
        viewModelScope.launch {
            uiState.value.activeSession?.let { stopTrackingUseCase(it.id) }
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch { repository.deleteSession(sessionId) }
    }

    suspend fun addManualSession(start: Instant, end: Instant): AddManualSessionUseCase.Result =
        addManualSessionUseCase(start, end)

    fun clearAllData() {
        viewModelScope.launch { clearAllDataUseCase() }
    }

    // --- Utilitaires ---

    suspend fun exportDataToFile(context: android.content.Context): java.io.File? {
        val sessions = repository.getAllSessionsWithSegments().first()
        if (sessions.isEmpty()) return null
        return csvExporter.writeToCache(context, sessions, goalPreferences.getGoalHours())
    }

    fun setGoalHours(hours: Int) {
        goalPreferences.setGoalHours(hours)
        _settingsState.update { it.copy(goalHours = hours) }
        viewModelScope.launch { refreshSchedulingUseCase() }
    }

    fun setGoalNotifEnabled(enabled: Boolean) {
        goalPreferences.setGoalNotificationEnabled(enabled)
        _settingsState.update { it.copy(isGoalNotifEnabled = enabled) }
        viewModelScope.launch { refreshSchedulingUseCase() }
    }
    
    fun setReminderNotifEnabled(enabled: Boolean) {
        goalPreferences.setReminderNotificationEnabled(enabled)
        _settingsState.update { it.copy(isReminderNotifEnabled = enabled) }
        viewModelScope.launch { refreshSchedulingUseCase() }
    }

    fun toggleTheme() {
        val nextTheme = if (goalPreferences.getTheme() == GoalPreferences.THEME_DARK) GoalPreferences.THEME_LIGHT else GoalPreferences.THEME_DARK
        goalPreferences.setTheme(nextTheme)
        _themeState.value = nextTheme
    }
}

/**
 * Modèle de données immuable représentant l'état global de l'UI de suivi.
 */
@Immutable
data class TrackingUiState(
    val totalDurationMillis: Long = 0,
    val activeSession: TrackingSession? = null,
    val isTracking: Boolean = false,
    val isPaused: Boolean = false,
    val progress: Float = 0f,
    val isSessionTooLong: Boolean = false,
    val isGoalReached: Boolean = false,
    val theme: Int = GoalPreferences.THEME_DARK,
    val now: Instant = Instant.now(),
)

@Immutable
data class SettingsUiState(
    val goalHours: Int = 15,
    val isGoalNotifEnabled: Boolean = true,
    val isReminderNotifEnabled: Boolean = true,
)
