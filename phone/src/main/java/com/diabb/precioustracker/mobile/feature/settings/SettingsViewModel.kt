package com.diabb.precioustracker.mobile.feature.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.data.MobileThemeMode
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.ImportBackupResult
import com.diabb.precioustracker.mobile.core.datalayer.MigrationResult
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.update.ApkInspectionResult
import com.diabb.precioustracker.mobile.core.update.GitHubReleaseInfo
import com.diabb.precioustracker.mobile.core.update.ReleaseCheckResult
import com.diabb.precioustracker.mobile.core.update.ReleaseDownloadResult
import com.diabb.precioustracker.mobile.core.update.ReleaseUpdateClient
import com.diabb.precioustracker.mobile.core.update.StagedWatchApk
import com.diabb.precioustracker.mobile.core.update.WatchApkInspector
import com.diabb.precioustracker.mobile.core.update.WatchUpdateStatusHub
import com.diabb.precioustracker.shared.domain.DomainValidation
import com.diabb.precioustracker.shared.domain.StagedApkInfo
import com.diabb.precioustracker.shared.domain.WatchUpdateCheckResult
import com.diabb.precioustracker.shared.domain.WatchUpdateValidation
import com.diabb.precioustracker.shared.protocol.CommandStatus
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
    MIGRATION_FAILED,
    SWITCHED_TO_LOCAL,
    UPDATE_SENT,
    UPDATE_FAILED,
    UPDATE_CANCELLED,
    UPDATE_DISCONNECTED,
    RELEASE_CHECK_FAILED,
    RELEASE_NONE,
    RELEASE_DOWNLOAD_FAILED,
    RELEASE_DOWNLOAD_TOO_LARGE,
}

enum class ReleaseCheckError {
    NETWORK,
    NOT_FOUND,
    NO_ASSET,
    DOWNLOAD_FAILED,
    TOO_LARGE,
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
    val isCheckingRelease: Boolean = false,
    val latestRelease: GitHubReleaseInfo? = null,
    val releaseCheckError: ReleaseCheckError? = null,
    val releaseDownloadProgress: Float? = null,
)

@Immutable
data class SettingsUiState(
    val settings: SnapshotSettings = SnapshotSettings(),
    val hasSnapshot: Boolean = false,
    val connectionState: WatchConnectionState = WatchConnectionState.Disconnected,
    val isCompanionMode: Boolean = false,
    val nearbyWatchConnected: Boolean = false,
    val isBusy: Boolean = false,
    val themeMode: MobileThemeMode = MobileThemeMode.SYSTEM,
    val geekStatsEnabled: Boolean = false,
    val watchUpdate: WatchUpdateUiState = WatchUpdateUiState(),
) {
    val isConnected: Boolean
        get() = connectionState.isWritable
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: CompanionRepository,
    private val mobileModeStore: MobileModeStore,
    private val clock: Clock,
    private val apkInspector: WatchApkInspector,
    private val statusHub: WatchUpdateStatusHub,
    private val releaseClient: ReleaseUpdateClient,
) : ViewModel() {
    private val busyFlow = MutableStateFlow(false)
    private val watchUpdateFlow = MutableStateFlow(WatchUpdateUiState())
    private var stagedApk: StagedWatchApk? = null
    private var transferJob: Job? = null
    private var releaseDownloadJob: Job? = null
    private val feedbackChannel = Channel<SettingsFeedback>(Channel.BUFFERED)
    val feedbackEvents: Flow<SettingsFeedback> = feedbackChannel.receiveAsFlow()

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
        mobileModeStore.geekStatsEnabled,
    ) { theme, geek -> theme to geek }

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
            connectionState = connection,
            isCompanionMode = isCompanion,
            nearbyWatchConnected = nearbyWatch is WatchConnectionState.Connected,
            isBusy = busy,
        )
    }

    val uiState: StateFlow<SettingsUiState> = combine(baseStateFlow, watchUpdateFlow, localPrefsFlow) { base, update, (theme, geek) ->
        base.copy(
            watchUpdate = update,
            themeMode = theme,
            geekStatsEnabled = geek,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = SettingsUiState(
            themeMode = mobileModeStore.themeMode.value,
            geekStatsEnabled = mobileModeStore.geekStatsEnabled.value,
        ),
    )

    fun setThemeMode(mode: MobileThemeMode) {
        mobileModeStore.setThemeMode(mode)
    }

    fun setGeekStatsEnabled(enabled: Boolean) {
        mobileModeStore.setGeekStatsEnabled(enabled)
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

    fun checkLatestRelease() {
        if (watchUpdateFlow.value.isCheckingRelease || busyFlow.value) return
        viewModelScope.launch {
            watchUpdateFlow.update { it.copy(isCheckingRelease = true, releaseCheckError = null) }
            try {
                when (val result = releaseClient.fetchLatestRelease()) {
                    is ReleaseCheckResult.Available -> {
                        watchUpdateFlow.update {
                            it.copy(
                                isCheckingRelease = false,
                                latestRelease = result.release,
                                releaseCheckError = if (result.release.asset == null) ReleaseCheckError.NO_ASSET else null,
                            )
                        }
                    }
                    ReleaseCheckResult.NoReleaseFound -> {
                        watchUpdateFlow.update {
                            it.copy(isCheckingRelease = false, latestRelease = null, releaseCheckError = ReleaseCheckError.NOT_FOUND)
                        }
                        feedbackChannel.send(SettingsFeedback.RELEASE_NONE)
                    }
                    ReleaseCheckResult.NetworkError -> {
                        watchUpdateFlow.update {
                            it.copy(isCheckingRelease = false, releaseCheckError = ReleaseCheckError.NETWORK)
                        }
                        feedbackChannel.send(SettingsFeedback.RELEASE_CHECK_FAILED)
                    }
                }
            } finally {
                watchUpdateFlow.update { it.copy(isCheckingRelease = false) }
            }
        }
    }

    fun downloadLatestReleaseApk() {
        val asset = watchUpdateFlow.value.latestRelease?.asset ?: return
        if (busyFlow.value || releaseDownloadJob != null) return
        releaseDownloadJob = viewModelScope.launch {
            busyFlow.value = true
            watchUpdateFlow.update {
                it.copy(releaseDownloadProgress = 0f, releaseCheckError = null, validationError = null, transferCompleted = false)
            }
            try {
                val watchInfo = repository.fetchWatchInfo() ?: watchUpdateFlow.value.watchInfo
                if (watchInfo == null) {
                    feedbackChannel.send(SettingsFeedback.UPDATE_DISCONNECTED)
                    return@launch
                }
                watchUpdateFlow.update { it.copy(watchInfo = watchInfo) }
                when (val dl = releaseClient.downloadAsset(asset) { p -> watchUpdateFlow.update { it.copy(releaseDownloadProgress = p) } }) {
                    is ReleaseDownloadResult.Downloaded -> {
                        handleInspectionResult(apkInspector.inspectFile(dl.file, dl.fileSha256), watchInfo)
                    }
                    ReleaseDownloadResult.TooLarge -> {
                        watchUpdateFlow.update { it.copy(releaseCheckError = ReleaseCheckError.TOO_LARGE) }
                        feedbackChannel.send(SettingsFeedback.RELEASE_DOWNLOAD_TOO_LARGE)
                    }
                    ReleaseDownloadResult.Failed -> {
                        watchUpdateFlow.update { it.copy(releaseCheckError = ReleaseCheckError.DOWNLOAD_FAILED) }
                        feedbackChannel.send(SettingsFeedback.RELEASE_DOWNLOAD_FAILED)
                    }
                }
            } catch (error: CancellationException) {
                clearStagedUpdate()
                throw error
            } finally {
                watchUpdateFlow.update { it.copy(releaseDownloadProgress = null) }
                busyFlow.value = false
                releaseDownloadJob = null
            }
        }
    }

    fun cancelReleaseDownload() {
        releaseDownloadJob?.cancel()
    }

    fun cancelPendingWatchApk() {
        clearStagedUpdate()
        watchUpdateFlow.update { it.copy(pendingApk = null) }
    }

    override fun onCleared() {
        transferJob?.cancel()
        releaseDownloadJob?.cancel()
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
