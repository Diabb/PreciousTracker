package com.diabb.precioustracker.mobile.feature.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.ImportBackupResult
import com.diabb.precioustracker.mobile.core.datalayer.MigrationResult
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchCommand
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

enum class SettingsFeedback {
    COMMAND_OK,
    COMMAND_INVALID,
    COMMAND_FAILED,
    EXPORT_SUCCESS,
    EXPORT_FAILED,
    IMPORT_SENT,
    IMPORT_INVALID,
    IMPORT_FAILED,
    CLEARED,
    MIGRATION_OK,
    MIGRATION_ACTIVE_SESSION,
    MIGRATION_FAILED,
    SWITCHED_TO_LOCAL,
}

@Immutable
data class SettingsUiState(
    val settings: SnapshotSettings = SnapshotSettings(),
    val hasSnapshot: Boolean = false,
    val connectionState: WatchConnectionState = WatchConnectionState.Disconnected,
    val isCompanionMode: Boolean = false,
    val nearbyWatchConnected: Boolean = false,
    val isBusy: Boolean = false,
) {
    val isConnected: Boolean
        get() = connectionState.isWritable
}

@HiltViewModel
class SettingsViewModel @Inject constructor(private val repository: CompanionRepository, private val clock: Clock) : ViewModel() {
    private val busyFlow = MutableStateFlow(false)
    private val feedbackChannel = Channel<SettingsFeedback>(Channel.BUFFERED)
    val feedbackEvents: Flow<SettingsFeedback> = feedbackChannel.receiveAsFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.snapshotFlow,
        repository.connectionStateFlow,
        repository.isCompanionModeFlow,
        repository.nearbyWatchFlow,
        busyFlow,
    ) { snapshot, connection, isCompanion, nearbyWatch, busy ->
        SettingsUiState(
            settings = snapshot?.settings ?: SnapshotSettings(),
            hasSnapshot = snapshot != null,
            connectionState = connection,
            isCompanionMode = isCompanion,
            nearbyWatchConnected = nearbyWatch is WatchConnectionState.Connected,
            isBusy = busy,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = SettingsUiState(),
    )

    fun updateSettings(settings: SnapshotSettings) {
        val validGoal = settings.goalHours in DomainConstants.MIN_GOAL_HOURS..DomainConstants.MAX_GOAL_HOURS
        val validMorning = settings.morningHour in 0..MAX_HOUR && settings.morningMinute in 0..MAX_MINUTE
        val validEvening = settings.eveningHour in 0..MAX_HOUR && settings.eveningMinute in 0..MAX_MINUTE
        if (!validGoal || !validMorning || !validEvening) {
            viewModelScope.launch { feedbackChannel.send(SettingsFeedback.COMMAND_INVALID) }
        } else {
            runBusy {
                val response = repository.sendCommand(WatchCommand.UpdateSettings(settings))
                val feedback = when (response.status) {
                    CommandStatus.OK -> SettingsFeedback.COMMAND_OK
                    CommandStatus.INVALID_RANGE -> SettingsFeedback.COMMAND_INVALID
                    else -> SettingsFeedback.COMMAND_FAILED
                }
                feedbackChannel.send(feedback)
            }
        }
    }

    fun exportBackup(contentResolver: ContentResolver, uri: Uri) {
        runBusy {
            val ok = repository.exportBackupToUri(contentResolver, uri, clock.millis())
            feedbackChannel.send(if (ok) SettingsFeedback.EXPORT_SUCCESS else SettingsFeedback.EXPORT_FAILED)
        }
    }

    fun importBackup(contentResolver: ContentResolver, uri: Uri) {
        runBusy {
            val result = repository.importBackupFromUri(contentResolver, uri)
            val feedback = when (result) {
                ImportBackupResult.SENT -> SettingsFeedback.IMPORT_SENT
                ImportBackupResult.INVALID_OR_TOO_LARGE -> SettingsFeedback.IMPORT_INVALID
                ImportBackupResult.DISCONNECTED,
                ImportBackupResult.FAILED,
                -> SettingsFeedback.IMPORT_FAILED
            }
            feedbackChannel.send(feedback)
        }
    }

    fun clearAll() {
        runBusy {
            val response = repository.sendCommand(WatchCommand.ClearAll)
            val feedback = if (response.status == CommandStatus.OK) {
                SettingsFeedback.CLEARED
            } else {
                SettingsFeedback.COMMAND_FAILED
            }
            feedbackChannel.send(feedback)
        }
    }

    fun migrateToWatch() {
        runBusy {
            val result = repository.migrateToWatch(clock.millis())
            val feedback = when (result) {
                MigrationResult.SUCCESS -> SettingsFeedback.MIGRATION_OK
                MigrationResult.ACTIVE_SESSION_RUNNING -> SettingsFeedback.MIGRATION_ACTIVE_SESSION
                MigrationResult.DISCONNECTED,
                MigrationResult.FAILED,
                -> SettingsFeedback.MIGRATION_FAILED
            }
            feedbackChannel.send(feedback)
        }
    }

    fun switchToAutonomousLocal() {
        repository.switchToAutonomousLocal()
        viewModelScope.launch { feedbackChannel.send(SettingsFeedback.SWITCHED_TO_LOCAL) }
    }

    private fun runBusy(block: suspend () -> Unit) {
        viewModelScope.launch {
            busyFlow.value = true
            try {
                block()
            } finally {
                busyFlow.value = false
            }
        }
    }

    companion object {
        private const val MAX_HOUR = 23
        private const val MAX_MINUTE = 59
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
