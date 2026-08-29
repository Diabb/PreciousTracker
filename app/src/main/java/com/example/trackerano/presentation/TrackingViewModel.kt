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
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/**
 * ViewModel central gérant l'état de l'interface utilisateur.
 * Utilise Dagger Hilt pour l'injection de dépendances et expose un [uiState] réactif.
 */
@HiltViewModel
class TrackingViewModel @Inject constructor(
    private val repository: TrackingRepository,
    private val engine: TrackingEngine,
    getTodayProgressUseCase: GetTodayProgressUseCase,
    private val goalPreferences: GoalPreferences,
    private val csvExporter: CsvExporter,
    private val calculator: TrackingCalculator
) : ViewModel() {

    private val trackingStatus = repository.getActiveSessionFlow()
        .map { it?.status == SessionStatus.TRACKING }
        .distinctUntilChanged()

    /**
     * Source d'impulsions temporelles.
     * Émet l'instant actuel toutes les secondes si le suivi est actif, sinon toutes les 30 secondes.
     */
    private val _isScreenVisible = MutableStateFlow(true)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val tick = combine(trackingStatus, _isScreenVisible) { isTracking, isVisible ->
        isTracking && isVisible
    }.flatMapLatest { active ->
        flow {
            while (true) {
                emit(Instant.now())
                delay(if (active) 1.seconds else 30.seconds)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Instant.now())

    fun setScreenVisible(visible: Boolean) {
        _isScreenVisible.value = visible
    }

    /**
     * État unique et complet de l'interface, exposé sous forme de StateFlow.
     * Les composants Compose observent ce flux pour se mettre à jour.
     */
    private val _themeState = MutableStateFlow(goalPreferences.getTheme())
    val themeState: StateFlow<Int> = _themeState.asStateFlow()

    val uiState: StateFlow<TrackingUiState> = getTodayProgressUseCase.observe(tick)
        .combine(_themeState) { progress, theme ->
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
                isGoalReached = progress.isGoalReached,
                theme = theme
            )
        }
        .catch { e -> 
            android.util.Log.e("TrackingViewModel", "Error in uiState flow", e)
            emit(TrackingUiState())
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            TrackingUiState()
        )

    /**
     * État de l'historique pré-calculé pour éviter les lags lors de la navigation.
     */
    val historyState: StateFlow<List<DailyTrackingSummary>> = repository.getAllSessionsWithSegments()
        .map { sessions ->
            val gc = GoalCalculator(goalPreferences.getGoalHours())
            calculator.calculateDailySummaries(sessions, gc)
        }
        .flowOn(kotlinx.coroutines.Dispatchers.Default) // Calcul lourd en arrière-plan
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )

    /**
     * État des réglages pour un accès instantané sans lecture SharedPreferences bloquante.
     */
    private val _settingsState = MutableStateFlow(
        SettingsUiState(
            goalHours = goalPreferences.getGoalHours(),
            isGoalNotifEnabled = goalPreferences.isGoalNotificationEnabled(),
            isReminderNotifEnabled = goalPreferences.isReminderNotificationEnabled()
        )
    )
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    init {
        // ...
    }

    /**
     * Alterne entre Démarrer, Pause et Reprendre en fonction de l'état actuel.
     */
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

    /**
     * Arrête définitivement la session de suivi active.
     */
    fun stopTracking() {
        viewModelScope.launch {
            uiState.value.activeSession?.let { engine.stop(it.id) }
        }
    }

    /**
     * Fournit la liste des résumés quotidiens pour l'affichage de l'historique.
     * Les sessions sont regroupées par date locale.
     */
    fun getDailyHistory(): Flow<List<DailyTrackingSummary>> {
        return repository.getAllSessionsWithSegments().map { sessions ->
            val gc = GoalCalculator(goalPreferences.getGoalHours())
            calculator.calculateDailySummaries(sessions, gc)
        }
    }

    /**
     * Récupère le détail d'une journée spécifique.
     */
    fun getSummaryForDate(date: java.time.LocalDate): Flow<DailyTrackingSummary?> {
        return getDailyHistory().map { history ->
            history.find { it.date == date }
        }
    }

    /**
     * Supprime une session spécifique via son ID.
     */
    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
        }
    }

    /**
     * Réinitialise toutes les données de l'application (Sessions, Segments et Cache).
     */
    fun clearAllData() {
        viewModelScope.launch {
            engine.clearAll()
        }
    }

    /**
     * Exporte les données du repository vers un fichier CSV stocké dans le cache.
     * @return Le fichier généré ou null si aucune donnée n'est disponible.
     */
    suspend fun exportDataToFile(context: android.content.Context): java.io.File? {
        val sessions = repository.getAllSessionsWithSegments().first()
        if (sessions.isEmpty()) return null
        return csvExporter.writeToCache(context, sessions)
    }

    // --- Gestion des Préférences d'Objectif ---

    fun getGoalHours() = goalPreferences.getGoalHours()
    
    fun setGoalHours(hours: Int) {
        goalPreferences.setGoalHours(hours)
        _settingsState.update { it.copy(goalHours = hours) }
    }

    fun setGoalNotifEnabled(enabled: Boolean) {
        goalPreferences.setGoalNotificationEnabled(enabled)
        _settingsState.update { it.copy(isGoalNotifEnabled = enabled) }
    }
    
    fun setReminderNotifEnabled(enabled: Boolean) {
        goalPreferences.setReminderNotificationEnabled(enabled)
        _settingsState.update { it.copy(isReminderNotifEnabled = enabled) }
    }

    fun toggleTheme() {
        val nextTheme = if (goalPreferences.getTheme() == GoalPreferences.THEME_DARK) {
            GoalPreferences.THEME_LIGHT
        } else {
            GoalPreferences.THEME_DARK
        }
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
    val theme: Int = GoalPreferences.THEME_DARK
)

@Immutable
data class SettingsUiState(
    val goalHours: Int = 15,
    val isGoalNotifEnabled: Boolean = true,
    val isReminderNotifEnabled: Boolean = true
)
