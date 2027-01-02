package com.diabb.precioustracker.mobile.feature.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.data.MobileThemeMode
import com.diabb.precioustracker.mobile.core.data.PersistentNotifConfig
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.ImportBackupResult
import com.diabb.precioustracker.mobile.core.datalayer.MigrationConflictResolution
import com.diabb.precioustracker.mobile.core.datalayer.MigrationResult
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.reminders.ReminderScheduler
import com.diabb.precioustracker.mobile.core.update.ApkInspectionResult
import com.diabb.precioustracker.mobile.core.update.StagedWatchApk
import com.diabb.precioustracker.mobile.core.update.WatchApkInspector
import com.diabb.precioustracker.mobile.core.update.WatchUpdateStatusHub
import com.diabb.precioustracker.shared.domain.DomainValidation
import com.diabb.precioustracker.shared.domain.StagedApkInfo
import com.diabb.precioustracker.shared.domain.WatchUpdateCheckResult
import com.diabb.precioustracker.shared.domain.WatchUpdateValidation
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.SessionConflict
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchUpdateStage
import com.diabb.precioustracker.shared.protocol.WatchUpdateStatusPayload
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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
    MIGRATION_WATCH_ACTIVE_SESSION,
    MIGRATION_FAILED,
    SWITCHED_TO_LOCAL,
    UPDATE_SENT,
    UPDATE_FAILED,
    UPDATE_CANCELLED,
    UPDATE_DISCONNECTED,
}

@Immutable
data class WatchUpdateUiState(
    val watchInfo: WatchAppInfo? = null,
    val pendingApk: StagedApkInfo? = null,
    val validationError: WatchUpdateCheckResult? = null,
    val transferProgress: Float? = null,
    val transferBytesSent: Long = 0L,
    val transferTotalBytes: Long = 0L,
    val transferCompleted: Boolean = false,
    val watchAckStatus: WatchUpdateStatusPayload? = null,
)

@Immutable
data class SettingsUiState(
    val settings: SnapshotSettings = SnapshotSettings(),
    val hasSnapshot: Boolean = false,
    val hasOpenSession: Boolean = false,
    val connectionState: WatchConnectionState = WatchConnectionState.Disconnected,
    val isCompanionMode: Boolean = false,
    val nearbyWatchConnected: Boolean = false,
    val isBusy: Boolean = false,
    val themeMode: MobileThemeMode = MobileThemeMode.SYSTEM,
    val oledBlackEnabled: Boolean = false,
    val geekStatsEnabled: Boolean = false,
    val persistentNotifConfig: PersistentNotifConfig = PersistentNotifConfig(),
    val watchUpdate: WatchUpdateUiState = WatchUpdateUiState(),
) {
    val isConnected: Boolean
        get() = connectionState.isWritable
}

private data class LocalPrefs(
    val themeMode: MobileThemeMode,
    val oledBlackEnabled: Boolean,
    val geekStatsEnabled: Boolean,
    val persistentNotifConfig: PersistentNotifConfig,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: CompanionRepository,
    private val mobileModeStore: MobileModeStore,
    private val reminderScheduler: ReminderScheduler,
    private val clock: Clock,
    private val apkInspector: WatchApkInspector,
    private val statusHub: WatchUpdateStatusHub,
) : ViewModel() {
    private val busyFlow = MutableStateFlow(false)
    private val watchUpdateFlow = MutableStateFlow(WatchUpdateUiState())
    private var stagedApk: StagedWatchApk? = null
    private var transferJob: Job? = null
    private val feedbackChannel = Channel<SettingsFeedback>(Channel.BUFFERED)
    val feedbackEvents: Flow<SettingsFeedback> = feedbackChannel.receiveAsFlow()
    val pendingMigrationConflicts: StateFlow<List<SessionConflict>> = repository.pendingMigrationConflictsFlow
    val zoneId: java.time.ZoneId
        get() = clock.zone

    init {
        viewModelScope.launch {
            statusHub.latestStatus.collect { ack ->
                if (ack != null) {
                    watchUpdateFlow.update { it.copy(watchAckStatus = ack) }
                    if (ack.stage == WatchUpdateStage.INSTALL_SUCCESS) {
                        val refreshed = repository.fetchWatchInfo()
                        if (refreshed != null) {
                            watchUpdateFlow.update { it.copy(watchInfo = refreshed) }
                        }
                    }
                }
            }
        }
    }

    private val localPrefsFlow = combine(
        mobileModeStore.themeMode,
        mobileModeStore.oledBlackEnabled,
        mobileModeStore.geekStatsEnabled,
        mobileModeStore.persistentNotifConfig,
    ) { theme, oled, geek, persistentNotifConfig -> LocalPrefs(theme, oled, geek, persistentNotifConfig) }

    private val baseStateFlow = combine(
        repository.snapshotFlow,
        repository.connectionStateFlow,
        repository.isCompanionModeFlow,
        repository.nearbyWatchFlow,
        busyFlow,
    ) { snapshot, connection, isCompanion, nearbyWatch, busy ->
        SettingsUiState(
            settings = snapshot?.settings ?: SnapshotSettings(),
            hasSnapshot = snapshot != null,
            hasOpenSession = snapshot?.sessions?.any { it.state != SnapshotSessionState.COMPLETED } == true,
            connectionState = connection,
            isCompanionMode = isCompanion,
            nearbyWatchConnected = nearbyWatch is WatchConnectionState.Connected,
            isBusy = busy,
        )
    }

    val uiState: StateFlow<SettingsUiState> = combine(baseStateFlow, watchUpdateFlow, localPrefsFlow) { base, update, prefs ->
        base.copy(
            watchUpdate = update,
            themeMode = prefs.themeMode,
            oledBlackEnabled = prefs.oledBlackEnabled,
            geekStatsEnabled = prefs.geekStatsEnabled,
            persistentNotifConfig = prefs.persistentNotifConfig,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = SettingsUiState(
            themeMode = mobileModeStore.themeMode.value,
            oledBlackEnabled = mobileModeStore.oledBlackEnabled.value,
            geekStatsEnabled = mobileModeStore.geekStatsEnabled.value,
            persistentNotifConfig = mobileModeStore.persistentNotifConfig.value,
        ),
    )

    fun setThemeMode(mode: MobileThemeMode) {
        mobileModeStore.setThemeMode(mode)
    }

    fun setOledBlackEnabled(enabled: Boolean) {
        mobileModeStore.setOledBlackEnabled(enabled)
    }

    fun setGeekStatsEnabled(enabled: Boolean) {
        mobileModeStore.setGeekStatsEnabled(enabled)
    }

    fun updatePersistentNotifConfig(config: PersistentNotifConfig) {
        mobileModeStore.setPersistentNotifConfig(config)
        reminderScheduler.sync(repository.snapshotFlow.value)
    }

    fun updateSettings(settings: SnapshotSettings) {
        if (!DomainValidation.isValidSettings(settings)) {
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

    fun dismissMigrationConflicts() {
        repository.dismissMigrationConflicts()
    }

    fun migrateToWatch(resolution: MigrationConflictResolution = MigrationConflictResolution.PROMPT) {
        runBusy {
            val result = repository.migrateToWatch(clock.millis(), resolution)
            val feedback = when (result) {
                MigrationResult.SUCCESS -> SettingsFeedback.MIGRATION_OK
                MigrationResult.ACTIVE_SESSION_RUNNING -> SettingsFeedback.MIGRATION_ACTIVE_SESSION
                MigrationResult.WATCH_ACTIVE_SESSION -> SettingsFeedback.MIGRATION_WATCH_ACTIVE_SESSION
                MigrationResult.WATCH_OVERLAP_CONFLICTS -> return@runBusy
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

    fun refreshWatchInfo() {
        runBusy {
            val info = repository.fetchWatchInfo()
            if (info == null) {
                feedbackChannel.send(SettingsFeedback.UPDATE_DISCONNECTED)
            } else {
                watchUpdateFlow.update { it.copy(watchInfo = info, validationError = null) }
            }
        }
    }

    fun inspectWatchApk(contentResolver: ContentResolver, uri: Uri) {
        runBusy {
            val watchInfo = repository.fetchWatchInfo() ?: watchUpdateFlow.value.watchInfo
            if (watchInfo == null) {
                feedbackChannel.send(SettingsFeedback.UPDATE_DISCONNECTED)
                return@runBusy
            }
            watchUpdateFlow.update {
                it.copy(watchInfo = watchInfo, validationError = null, transferCompleted = false, watchAckStatus = null)
            }
            statusHub.clear()
            handleInspectionResult(apkInspector.stageAndInspect(contentResolver, uri), watchInfo)
        }
    }

    private fun handleInspectionResult(inspection: ApkInspectionResult, watchInfo: WatchAppInfo) {
        when (inspection) {
            ApkInspectionResult.TooLarge -> {
                clearStagedUpdate()
                watchUpdateFlow.update { it.copy(validationError = WatchUpdateCheckResult.TooLarge, pendingApk = null) }
            }
            ApkInspectionResult.Invalid -> {
                clearStagedUpdate()
                watchUpdateFlow.update { it.copy(validationError = WatchUpdateCheckResult.InvalidApk, pendingApk = null) }
            }
            is ApkInspectionResult.Valid -> {
                val check = WatchUpdateValidation.validate(inspection.staged.info, watchInfo)
                if (check == WatchUpdateCheckResult.Ready) {
                    stagedApk = inspection.staged
                    watchUpdateFlow.update { it.copy(pendingApk = inspection.staged.info, validationError = null) }
                } else {
                    clearStagedUpdate()
                    watchUpdateFlow.update { it.copy(pendingApk = null, validationError = check) }
                }
            }
        }
    }

    fun confirmSendWatchApk() {
        val staged = stagedApk ?: return
        if (busyFlow.value) return
        val totalBytes = staged.info.sizeBytes
        transferJob = viewModelScope.launch {
            busyFlow.value = true
            statusHub.clear()
            watchUpdateFlow.update {
                it.copy(
                    pendingApk = null,
                    transferProgress = 0f,
                    transferBytesSent = 0L,
                    transferTotalBytes = totalBytes,
                    transferCompleted = false,
                    validationError = null,
                    watchAckStatus = null,
                )
            }
            try {
                val sent = repository.sendWatchApk(staged.file) { progress ->
                    val sentBytes = (progress.coerceIn(0f, 1f) * totalBytes).toLong()
                    watchUpdateFlow.update {
                        it.copy(
                            transferProgress = progress,
                            transferBytesSent = sentBytes,
                            transferTotalBytes = totalBytes,
                        )
                    }
                }
                watchUpdateFlow.update {
                    it.copy(transferProgress = null, transferBytesSent = 0L, transferTotalBytes = 0L, transferCompleted = sent)
                }
                feedbackChannel.send(if (sent) SettingsFeedback.UPDATE_SENT else SettingsFeedback.UPDATE_FAILED)
            } catch (error: CancellationException) {
                watchUpdateFlow.update {
                    it.copy(transferProgress = null, transferBytesSent = 0L, transferTotalBytes = 0L, transferCompleted = false)
                }
                feedbackChannel.send(SettingsFeedback.UPDATE_CANCELLED)
                throw error
            } finally {
                clearStagedUpdate()
                watchUpdateFlow.update { it.copy(transferProgress = null, transferBytesSent = 0L, transferTotalBytes = 0L) }
                busyFlow.value = false
                transferJob = null
            }
        }
    }

    fun cancelWatchApkTransfer() {
        transferJob?.cancel()
    }

    fun cancelPendingWatchApk() {
        clearStagedUpdate()
        watchUpdateFlow.update { it.copy(pendingApk = null) }
    }

    override fun onCleared() {
        transferJob?.cancel()
        clearStagedUpdate()
    }

    private fun clearStagedUpdate() {
        stagedApk = null
        apkInspector.clearStaged()
    }

    private fun runBusy(block: suspend () -> Unit) {
        if (busyFlow.value) return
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
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
