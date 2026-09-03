package com.example.precioustracker.presentation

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
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * ViewModel gérant l'état de l'écran des réglages.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: android.content.Context,
    private val goalPreferences: GoalPreferences,
    private val clearAllDataUseCase: ClearAllDataUseCase,
    private val exportDataUseCase: ExportDataUseCase,
    private val refreshSchedulingUseCase: RefreshSchedulingUseCase,
    private val themeStateHolder: ThemeStateHolder,
) : ViewModel() {

    private val _settingsState = MutableStateFlow(
        SettingsUiState(
            goalHours = goalPreferences.getGoalHours(),
            isGoalNotifEnabled = goalPreferences.isGoalNotificationEnabled(),
            isReminderNotifEnabled = goalPreferences.isReminderNotificationEnabled(),
            isStartReminderEnabled = goalPreferences.isStartReminderEnabled(),
            startReminderHour = goalPreferences.getStartReminderHour(),
            startReminderMinute = goalPreferences.getStartReminderMinute(),
            isEndOfDayReminderEnabled = goalPreferences.isEndOfDayReminderEnabled(),
            isGoalTrackingActive = goalPreferences.isGoalTrackingActive()
        )
    )
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    val themeState: StateFlow<Int> = themeStateHolder.theme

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

    fun setStartReminderEnabled(enabled: Boolean) {
        goalPreferences.setStartReminderEnabled(enabled)
        _settingsState.update { it.copy(isStartReminderEnabled = enabled) }
        StartReminderScheduler(context).schedule()
    }

    fun setStartReminderTime(hour: Int, minute: Int) {
        goalPreferences.setStartReminderTime(hour, minute)
        _settingsState.update { it.copy(startReminderHour = hour, startReminderMinute = minute) }
        StartReminderScheduler(context).schedule()
    }

    fun setEndOfDayReminderEnabled(enabled: Boolean) {
        goalPreferences.setEndOfDayReminderEnabled(enabled)
        _settingsState.update { it.copy(isEndOfDayReminderEnabled = enabled) }
        EndOfDayReminderScheduler(context).schedule()
    }

    fun setGoalTrackingActive(active: Boolean) {
        goalPreferences.setGoalTrackingActive(active)
        _settingsState.update { it.copy(isGoalTrackingActive = active) }
        StartReminderScheduler(context).schedule()
        EndOfDayReminderScheduler(context).schedule()
        viewModelScope.launch { refreshSchedulingUseCase() }
    }

    fun toggleTheme() {
        themeStateHolder.toggleTheme()
    }

    suspend fun exportDataToFile(context: android.content.Context): File? {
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
