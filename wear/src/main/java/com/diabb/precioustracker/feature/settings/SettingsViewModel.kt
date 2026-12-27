package com.diabb.precioustracker.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.core.backup.BackupManager
import com.diabb.precioustracker.core.backup.BackupOutcome
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.TrackingController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@Immutable
data class SettingsUiState(val settings: AppSettings = AppSettings(), val isBusy: Boolean = false)

sealed interface SettingsAction {
    data class SetGoalHours(val hours: Int) : SettingsAction
    data class SetGoalNotif(val enabled: Boolean) : SettingsAction
    data class SetPauseNotif(val enabled: Boolean) : SettingsAction
    data class SetMorningNotif(val enabled: Boolean) : SettingsAction
    data class SetMorningTime(val hour: Int, val minute: Int) : SettingsAction
    data class SetEveningNotif(val enabled: Boolean) : SettingsAction
    data class SetEveningTime(val hour: Int, val minute: Int) : SettingsAction
    data object ExportJson : SettingsAction
    data object RestoreJson : SettingsAction
    data class ClearAll(val deleteBackups: Boolean = false) : SettingsAction
}

@HiltViewModel
class SettingsViewModel @Inject constructor(private val controller: TrackingController, private val backupManager: BackupManager) : ViewModel() {
    private val busyFlow = MutableStateFlow(false)
    private val _feedback = Channel<BackupOutcome>(Channel.BUFFERED)
    val feedback: Flow<BackupOutcome> = _feedback.receiveAsFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        controller.settingsFlow,
        busyFlow,
    ) { settings, isBusy ->
        SettingsUiState(
            settings = settings,
            isBusy = isBusy,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = SettingsUiState(),
    )

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SetGoalHours -> viewModelScope.launch {
                controller.setGoalHours(action.hours)
            }
            is SettingsAction.SetGoalNotif -> viewModelScope.launch {
                controller.setGoalNotifEnabled(action.enabled)
            }
            is SettingsAction.SetPauseNotif -> viewModelScope.launch {
                controller.setPauseNotifEnabled(action.enabled)
            }
            is SettingsAction.SetMorningNotif -> viewModelScope.launch {
                controller.setMorningNotifEnabled(action.enabled)
            }
            is SettingsAction.SetMorningTime -> viewModelScope.launch {
                controller.setMorningReminderTime(action.hour, action.minute)
            }
            is SettingsAction.SetEveningNotif -> viewModelScope.launch {
                controller.setEveningNotifEnabled(action.enabled)
            }
            is SettingsAction.SetEveningTime -> viewModelScope.launch {
                controller.setEveningReminderTime(action.hour, action.minute)
            }
            SettingsAction.ExportJson -> runBackupAction { backupManager.exportJsonBackup() }
            SettingsAction.RestoreJson -> runBackupAction { backupManager.restoreLatestJsonBackup() }
            is SettingsAction.ClearAll -> runBackupAction {
                withContext(NonCancellable) {
                    controller.clearAll()
                    if (action.deleteBackups) {
                        backupManager.deleteAllExportFiles()
                    }
                    BackupOutcome.Cleared(backupsDeleted = action.deleteBackups)
                }
            }
        }
    }

    private fun runBackupAction(block: suspend () -> BackupOutcome) {
        if (busyFlow.value) return
        viewModelScope.launch {
            busyFlow.value = true
            try {
                _feedback.send(block())
            } finally {
                busyFlow.value = false
            }
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
