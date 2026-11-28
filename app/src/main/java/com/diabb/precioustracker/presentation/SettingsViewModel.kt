package com.diabb.precioustracker.presentation

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.domain.usecase.ClearAllDataUseCase
import com.diabb.precioustracker.domain.usecase.ExportDataUseCase
import com.diabb.precioustracker.domain.usecase.ImportDataUseCase
import com.diabb.precioustracker.domain.usecase.ImportResult
import com.diabb.precioustracker.domain.usecase.RefreshSchedulingUseCase
import com.diabb.precioustracker.notifications.StartReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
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
    private val goalPreferences: GoalPreferences,
    private val clearAllDataUseCase: ClearAllDataUseCase,
    private val exportDataUseCase: ExportDataUseCase,
    private val importDataUseCase: ImportDataUseCase,
    private val refreshSchedulingUseCase: RefreshSchedulingUseCase,
    private val startReminderScheduler: StartReminderScheduler,
    private val updateManager: UpdateManager,
) : ViewModel() {

    private val _settingsState = MutableStateFlow(SettingsUiState())
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    init {
        viewModelScope.launch {
            _settingsState.value = SettingsUiState(
                goalHours = goalPreferences.getGoalHours(),
                isGoalNotifEnabled = goalPreferences.isGoalNotificationEnabled(),
                isReminderNotifEnabled = goalPreferences.isReminderNotificationEnabled(),
                isStartReminderEnabled = goalPreferences.isStartReminderEnabled(),
                startReminderHour = goalPreferences.getStartReminderHour(),
                startReminderMinute = goalPreferences.getStartReminderMinute(),
            )
        }
    }

    fun setGoalHours(hours: Int) {
        _settingsState.update { it.copy(goalHours = hours) }
        viewModelScope.launch {
            goalPreferences.setGoalHours(hours)
            refreshSchedulingUseCase()
            updateManager.requestAllUpdates()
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

    suspend fun exportDataToFile(context: Context): File? {
        return exportDataUseCase(context)
    }

    suspend fun importDataFromFile(context: Context): ImportResult {
        val result = importDataUseCase(context)
        if (result is ImportResult.Success && result.goalHoursUpdated != null) {
            _settingsState.update { it.copy(goalHours = result.goalHoursUpdated) }
        }
        return result
    }

    fun clearAllData() {
        viewModelScope.launch { clearAllDataUseCase() }
    }
}

@Immutable
data class SettingsUiState(
    val goalHours: Int = GoalPreferences.DEFAULT_GOAL_HOURS,
    val isGoalNotifEnabled: Boolean = true,
    val isReminderNotifEnabled: Boolean = true,
    val isStartReminderEnabled: Boolean = false,
    val startReminderHour: Int = GoalPreferences.DEFAULT_START_REMINDER_HOUR,
    val startReminderMinute: Int = GoalPreferences.DEFAULT_START_REMINDER_MINUTE,
)
