package com.example.precioustracker.presentation

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.data.TrackingSession
import com.example.precioustracker.domain.theme.ThemeStateHolder
import com.example.precioustracker.domain.time.TimeProvider
import com.example.precioustracker.domain.usecase.GetActiveWearDayProgressUseCase
import com.example.precioustracker.domain.usecase.PauseTrackingUseCase
import com.example.precioustracker.domain.usecase.ResumeTrackingUseCase
import com.example.precioustracker.domain.usecase.StartTrackingUseCase
import com.example.precioustracker.domain.usecase.StopTrackingUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Instant
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

private const val INACTIVE_TICK_SECONDS = 30L
private const val SUBSCRIPTION_TIMEOUT_MS = 5000L
private const val DEFAULT_GOAL_HOURS = 15L
private const val SESSION_TOO_LONG_HOURS = 24L
private const val MILLIS_PER_SECOND = 1000L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3600L

/**
 * ViewModel gérant l'état de l'écran principal de suivi (Tracker).
 */
@HiltViewModel
class TrackerViewModel @Inject constructor(
    private val repository: TrackingRepository,
    private val startTrackingUseCase: StartTrackingUseCase,
    private val pauseTrackingUseCase: PauseTrackingUseCase,
    private val resumeTrackingUseCase: ResumeTrackingUseCase,
    private val stopTrackingUseCase: StopTrackingUseCase,
    getActiveWearDayProgressUseCase: GetActiveWearDayProgressUseCase,
    themeStateHolder: ThemeStateHolder,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private val trackingStatus = repository.getActiveSessionFlow()
        .map { it?.status == SessionStatus.TRACKING }
        .distinctUntilChanged()

    private val _isScreenVisible = MutableStateFlow(value = true)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val tick = combine(trackingStatus, _isScreenVisible) { isTracking, isVisible ->
        isTracking && isVisible
    }.flatMapLatest { active ->
        flow {
            while (true) {
                emit(timeProvider.now())
                delay(if (active) 1.seconds else INACTIVE_TICK_SECONDS.seconds)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), timeProvider.now())

    fun setScreenVisible(visible: Boolean) {
        _isScreenVisible.value = visible
    }

    val uiState: StateFlow<TrackingUiState> = combine(
        getActiveWearDayProgressUseCase.observe(tick),
        repository.getActiveSessionFlow(),
        themeStateHolder.theme,
    ) { wearDay, activeSession, theme ->
        val isTracking = activeSession?.status == SessionStatus.TRACKING
        val isPaused = activeSession?.status == SessionStatus.PAUSED
        val effectiveWear = wearDay?.effectiveWearMillis ?: 0L
        val goalDuration = wearDay?.goalDurationMillis ?: (DEFAULT_GOAL_HOURS * SECONDS_PER_HOUR * MILLIS_PER_SECOND)
        val progress = wearDay?.progress ?: 0f
        val isGoalReached = wearDay?.isGoalReached ?: false
        val isSessionTooLong = effectiveWear >= (SESSION_TOO_LONG_HOURS * SECONDS_PER_MINUTE * SECONDS_PER_HOUR * MILLIS_PER_SECOND)
        val estimatedEndAt = wearDay?.estimatedEndAt

        TrackingUiState(
            sessionWearDurationMillis = effectiveWear,
            sessionGoalDurationMillis = goalDuration,
            activeSession = activeSession,
            isTracking = isTracking,
            isPaused = isPaused,
            progress = progress,
            isSessionTooLong = isSessionTooLong,
            isGoalReached = isGoalReached,
            theme = theme,
            now = timeProvider.now(),
            estimatedEndAt = estimatedEndAt,
            wearDayStartedAt = wearDay?.startedAt,
        )
    }
    .catch { e -> 
        Timber.e(e, "Error in uiState flow")
        emit(TrackingUiState())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), TrackingUiState())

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
}

@Immutable
data class TrackingUiState(
    val sessionWearDurationMillis: Long = 0,
    val sessionGoalDurationMillis: Long = DEFAULT_GOAL_HOURS * SECONDS_PER_HOUR * MILLIS_PER_SECOND,
    val activeSession: TrackingSession? = null,
    val isTracking: Boolean = false,
    val isPaused: Boolean = false,
    val progress: Float = 0f,
    val isSessionTooLong: Boolean = false,
    val isGoalReached: Boolean = false,
    val theme: Int = GoalPreferences.THEME_DARK,
    val now: Instant = Instant.now(),
    val estimatedEndAt: Instant? = null,
    val wearDayStartedAt: Instant? = null,
)
