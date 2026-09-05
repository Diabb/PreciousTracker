package com.example.precioustracker.presentation

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.domain.theme.ThemeStateHolder
import com.example.precioustracker.domain.usecase.ClearAllDataUseCase
import com.example.precioustracker.domain.usecase.ExportDataUseCase
import com.example.precioustracker.domain.usecase.RefreshSchedulingUseCase
import com.example.precioustracker.notifications.EndOfDayReminderScheduler
import com.example.precioustracker.notifications.StartReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * ViewModel gérant l'état de l'écran des réglages.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val goalPreferences: GoalPreferences,
    private val clearAllDataUseCase: ClearAllDataUseCase,
    private val exportDataUseCase: ExportDataUseCase,
    private val refreshSchedulingUseCase: RefreshSchedulingUseCase,
    private val themeStateHolder: ThemeStateHolder,
    private val startReminderScheduler: StartReminderScheduler,
    private val endOfDayReminderScheduler: EndOfDayReminderScheduler,
) : ViewModel() {

    private val _settingsState = MutableStateFlow(SettingsUiState())
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    val themeState: StateFlow<Int> = themeStateHolder.theme

    init {
        viewModelScope.launch {
            _settingsState.value = SettingsUiState(
                goalHours = goalPreferences.getGoalHours(),
                isGoalNotifEnabled = goalPreferences.isGoalNotificationEnabled(),
                isReminderNotifEnabled = goalPreferences.isReminderNotificationEnabled(),
                isStartReminderEnabled = goalPreferences.isStartReminderEnabled(),
                startReminderHour = goalPreferences.getStartReminderHour(),
                startReminderMinute = goalPreferences.getStartReminderMinute(),
                isEndOfDayReminderEnabled = goalPreferences.isEndOfDayReminderEnabled(),
                isGoalTrackingActive = goalPreferences.isGoalTrackingActive()
            )
        }
    }

    fun setGoalHours(hours: Int) {
        _settingsState.update { it.copy(goalHours = hours) }
        viewModelScope.launch {
            goalPreferences.setGoalHours(hours)
            refreshSchedulingUseCase()
        }
    }

    fun setGoalNotifEnabled(enabled: Boolean) {
        _settingsState.update { it.copy(isGoalNotifEnabled = enabled) }
        viewModelScope.launch {
            goalPreferences.setGoalNotificationEnabled(enabled)
            refreshSchedulingUseCase()
        }
    }
    
    fun setReminderNotifEnabled(enabled: Boolean) {
        _settingsState.update { it.copy(isReminderNotifEnabled = enabled) }
        viewModelScope.launch {
            goalPreferences.setReminderNotificationEnabled(enabled)
            refreshSchedulingUseCase()
        }
    }

    fun setStartReminderEnabled(enabled: Boolean) {
        _settingsState.update { it.copy(isStartReminderEnabled = enabled) }
        viewModelScope.launch {
            goalPreferences.setStartReminderEnabled(enabled)
            startReminderScheduler.schedule()
        }
    }

    fun setStartReminderTime(hour: Int, minute: Int) {
        _settingsState.update { it.copy(startReminderHour = hour, startReminderMinute = minute) }
        viewModelScope.launch {
            goalPreferences.setStartReminderTime(hour, minute)
            startReminderScheduler.schedule()
        }
    }

    fun setEndOfDayReminderEnabled(enabled: Boolean) {
        _settingsState.update { it.copy(isEndOfDayReminderEnabled = enabled) }
        viewModelScope.launch {
            goalPreferences.setEndOfDayReminderEnabled(enabled)
            endOfDayReminderScheduler.schedule()
        }
    }

    fun setGoalTrackingActive(active: Boolean) {
        _settingsState.update { it.copy(isGoalTrackingActive = active) }
        viewModelScope.launch {
            goalPreferences.setGoalTrackingActive(active)
            startReminderScheduler.schedule()
            endOfDayReminderScheduler.schedule()
            refreshSchedulingUseCase()
        }
    }

    fun toggleTheme() {
        viewModelScope.launch {
            themeStateHolder.toggleTheme()
        }
    }

    suspend fun exportDataToFile(context: Context): File? {
        return exportDataUseCase(context)
    }

    fun clearAllData() {
        viewModelScope.launch { clearAllDataUseCase() }
    }
}

@Immutable
data class SettingsUiState(
    val goalHours: Int = 15,
    val isGoalNotifEnabled: Boolean = true,
    val isReminderNotifEnabled: Boolean = true,
    val isStartReminderEnabled: Boolean = false,
    val startReminderHour: Int = 8,
    val startReminderMinute: Int = 0,
    val isEndOfDayReminderEnabled: Boolean = false,
    val isGoalTrackingActive: Boolean = true
)
