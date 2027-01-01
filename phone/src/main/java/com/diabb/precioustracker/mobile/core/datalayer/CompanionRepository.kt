package com.diabb.precioustracker.mobile.core.datalayer

import android.content.ContentResolver
import android.net.Uri
import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.di.IoDispatcher
import com.diabb.precioustracker.mobile.core.domain.LocalTrackingController
import com.diabb.precioustracker.mobile.core.reminders.ReminderScheduler
import com.diabb.precioustracker.shared.backup.BackupPayloadV1
import com.diabb.precioustracker.shared.backup.toBackupPayload
import com.diabb.precioustracker.shared.domain.DomainValidation
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SessionConflict
import com.diabb.precioustracker.shared.protocol.SessionRange
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import com.diabb.precioustracker.shared.protocol.WearProtocol
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class ImportBackupResult {
    SENT,
    INVALID_OR_TOO_LARGE,
    DISCONNECTED,
    FAILED,
}

enum class MigrationConflictResolution {
    PROMPT,
    KEEP_WATCH,
    REPLACE_WITH_PHONE,
}

enum class MigrationResult {
    SUCCESS,
    ACTIVE_SESSION_RUNNING,
    WATCH_ACTIVE_SESSION,
    WATCH_OVERLAP_CONFLICTS,
    DISCONNECTED,
    FAILED,
}

@Singleton
class CompanionRepository @Inject constructor(
    private val watchBridge: WatchBridge,
    private val snapshotStore: LocalSnapshotStore,
    private val localController: LocalTrackingController,
    private val modeStore: MobileModeStore,
    private val reminderScheduler: ReminderScheduler,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    val snapshotFlow: StateFlow<CompanionSnapshot?> = snapshotStore.snapshotFlow
    val isLoadedFlow: StateFlow<Boolean> = snapshotStore.isLoadedFlow
    val isCompanionModeFlow: StateFlow<Boolean> = modeStore.isCompanionMode
    val nearbyWatchFlow: StateFlow<WatchConnectionState> = watchBridge.connectionState
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = WatchConnectionState.Disconnected,
        )
    val connectionStateFlow: StateFlow<WatchConnectionState> = combine(
        modeStore.isCompanionMode,
        nearbyWatchFlow,
    ) { isCompanion, watchState ->
        if (isCompanion) watchState else WatchConnectionState.AutonomousLocal
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = if (modeStore.isCompanionMode.value) WatchConnectionState.Disconnected else WatchConnectionState.AutonomousLocal,
    )

    private val _isSyncingFlow = MutableStateFlow(false)
    val isSyncingFlow: StateFlow<Boolean> = _isSyncingFlow.asStateFlow()
    private val _pendingMigrationConflictsFlow = MutableStateFlow<List<SessionConflict>>(emptyList())
    val pendingMigrationConflictsFlow: StateFlow<List<SessionConflict>> = _pendingMigrationConflictsFlow.asStateFlow()

    fun dismissMigrationConflicts() {
        _pendingMigrationConflictsFlow.value = emptyList()
    }

    init {
        scope.launch {
            snapshotStore.load()
        }
    }

    suspend fun ensureSnapshotLoaded() {
        if (snapshotFlow.value == null) {
            snapshotStore.load()
        }
    }

    suspend fun requestSync(): Boolean {
        if (!modeStore.isCompanionMode.value) {
            if (snapshotFlow.value == null) {
                snapshotStore.load()
            }
            return true
        }
        val state = watchBridge.refreshConnectionState()
        val node = state as? WatchConnectionState.Connected ?: return false
        _isSyncingFlow.value = true
        return try {
            val response = watchBridge.sendCommand(node.nodeId, WatchCommand.RequestSnapshot)
            response.status == CommandStatus.OK
        } finally {
            _isSyncingFlow.value = false
        }
    }

    suspend fun sendCommand(command: WatchCommand): WatchResponse {
        if (!modeStore.isCompanionMode.value) {
            val response = localController.execute(command)
            reminderScheduler.sync(snapshotFlow.value)
            return response
        }
        val connected = connectionStateFlow.value as? WatchConnectionState.Connected
            ?: return WatchResponse(status = CommandStatus.ERROR)
        _isSyncingFlow.value = true
        return try {
            val response = watchBridge.sendCommand(connected.nodeId, command)
            if (command is WatchCommand.ClearAll && response.status == CommandStatus.OK) {
                snapshotStore.clear()
                reminderScheduler.cancelAll()
            }
            response
        } finally {
            _isSyncingFlow.value = false
        }
    }

    fun switchToAutonomousLocal() {
        _pendingMigrationConflictsFlow.value = emptyList()
        modeStore.setCompanionMode(false)
        reminderScheduler.sync(snapshotFlow.value)
    }

    suspend fun sendBackupImport(rawJsonBytes: ByteArray): Boolean {
        val connected = connectionStateFlow.value as? WatchConnectionState.Connected ?: return false
        _isSyncingFlow.value = true
        return try {
            watchBridge.sendBackupImport(connected.nodeId, rawJsonBytes)
        } finally {
            _isSyncingFlow.value = false
        }
    }

    suspend fun fetchWatchInfo(): WatchAppInfo? {
        val node = nearbyWatchFlow.value as? WatchConnectionState.Connected ?: return null
        val response = watchBridge.sendCommand(node.nodeId, WatchCommand.GetWatchInfo)
        return if (response.status == CommandStatus.OK) response.watchInfo else null
    }

    suspend fun sendWatchApk(apkFile: File, onProgress: (Float) -> Unit): Boolean {
        val node = nearbyWatchFlow.value as? WatchConnectionState.Connected ?: return false
        _isSyncingFlow.value = true
        return try {
            watchBridge.sendWatchApk(node.nodeId, apkFile, onProgress)
        } finally {
            _isSyncingFlow.value = false
        }
    }

    suspend fun exportBackupToUri(contentResolver: ContentResolver, uri: Uri, exportedAtEpochMs: Long): Boolean = withContext(ioDispatcher) {
        val snapshot = snapshotFlow.value ?: return@withContext false
        val encoded = WearProtocol.JsonFormat
            .encodeToString(BackupPayloadV1.serializer(), snapshot.toBackupPayload(exportedAtEpochMs))
            .encodeToByteArray()
        runCatching {
            val output = contentResolver.openOutputStream(uri) ?: return@runCatching false
            output.use { stream ->
                stream.write(encoded)
                stream.flush()
            }
            true
        }.getOrDefault(false)
    }

    suspend fun migrateToWatch(nowEpochMs: Long, conflictResolution: MigrationConflictResolution = MigrationConflictResolution.PROMPT): MigrationResult {
        val node = nearbyWatchFlow.value as? WatchConnectionState.Connected
            ?: return MigrationResult.DISCONNECTED
        val current = snapshotFlow.value
        if (current?.sessions?.any { it.state != SnapshotSessionState.COMPLETED } == true) {
            return MigrationResult.ACTIVE_SESSION_RUNNING
        }
        _isSyncingFlow.value = true
        return try {
            val precheck = if (current?.sessions?.isNotEmpty() == true) {
                prepareWatchMigration(node.nodeId, current, conflictResolution)
            } else {
                null
            }
            precheck ?: sendMigrationAndActivateCompanion(node.nodeId, current, nowEpochMs, conflictResolution)
        } finally {
            _isSyncingFlow.value = false
        }
    }

    private suspend fun prepareWatchMigration(nodeId: String, current: CompanionSnapshot, conflictResolution: MigrationConflictResolution): MigrationResult? {
        val infoResponse = watchBridge.sendCommand(nodeId, WatchCommand.GetWatchInfo)
        if (infoResponse.status == CommandStatus.OK && infoResponse.watchInfo?.hasOpenSession == true) {
            return MigrationResult.WATCH_ACTIVE_SESSION
        }
        return when (conflictResolution) {
            MigrationConflictResolution.PROMPT -> checkWatchConflicts(nodeId, current)
            MigrationConflictResolution.REPLACE_WITH_PHONE,
            MigrationConflictResolution.KEEP_WATCH,
            -> null
        }
    }

    private suspend fun checkWatchConflicts(nodeId: String, current: CompanionSnapshot): MigrationResult? {
        val ranges = current.sessions.mapNotNull { session ->
            val endMs = session.endedAtEpochMs ?: return@mapNotNull null
            if (endMs > session.startedAtEpochMs) SessionRange(session.startedAtEpochMs, endMs, session.segments) else null
        }
        if (ranges.isEmpty()) return null
        val conflictResponse = watchBridge.sendCommand(nodeId, WatchCommand.CheckMigrationConflicts(ranges))
        val hasConflicts = conflictResponse.status == CommandStatus.OK && conflictResponse.conflicts.isNotEmpty()
        if (hasConflicts) {
            _pendingMigrationConflictsFlow.value = conflictResponse.conflicts
        }
        return if (hasConflicts) MigrationResult.WATCH_OVERLAP_CONFLICTS else null
    }

    private suspend fun sendMigrationAndActivateCompanion(
        nodeId: String,
        current: CompanionSnapshot?,
        nowEpochMs: Long,
        conflictResolution: MigrationConflictResolution,
    ): MigrationResult {
        val replaceIds = if (conflictResolution == MigrationConflictResolution.REPLACE_WITH_PHONE) {
            _pendingMigrationConflictsFlow.value.map { it.watchSessionId }.distinct()
        } else {
            emptyList()
        }
        val hasLocalRecords = current != null && (current.sessions.isNotEmpty() || current.spermTests.isNotEmpty())
        val sent = if (current == null || (!hasLocalRecords && replaceIds.isEmpty())) {
            true
        } else {
            val payload = current.toBackupPayload(nowEpochMs).copy(replaceSessionIds = replaceIds)
            val encoded = WearProtocol.JsonFormat
                .encodeToString(BackupPayloadV1.serializer(), payload)
                .encodeToByteArray()
            watchBridge.sendBackupImport(nodeId, encoded)
        }
        if (!sent) return MigrationResult.FAILED
        _pendingMigrationConflictsFlow.value = emptyList()
        modeStore.setCompanionMode(true)
        reminderScheduler.sync(snapshotFlow.value)
        watchBridge.sendCommand(nodeId, WatchCommand.RequestSnapshot)
        return MigrationResult.SUCCESS
    }

    suspend fun importBackupFromUri(contentResolver: ContentResolver, uri: Uri): ImportBackupResult = withContext(ioDispatcher) {
        val isCompanion = modeStore.isCompanionMode.value
        if (isCompanion && connectionStateFlow.value !is WatchConnectionState.Connected) {
            return@withContext ImportBackupResult.DISCONNECTED
        }
        val rawBytes = readBoundedBytes(contentResolver, uri, WearProtocol.MAX_TRANSFER_BYTES)
            ?: return@withContext ImportBackupResult.INVALID_OR_TOO_LARGE
        val payload = runCatching {
            WearProtocol.JsonFormat.decodeFromString(BackupPayloadV1.serializer(), rawBytes.decodeToString())
        }.getOrNull()
        if (payload == null || payload.schemaVersion != 1) {
            return@withContext ImportBackupResult.INVALID_OR_TOO_LARGE
        }
        if (!isCompanion) {
            val fallbackSettings = snapshotFlow.value?.settings ?: SnapshotSettings()
            val snapshot = DomainValidation.sanitizeBackupPayloadToSnapshot(payload, fallbackSettings = fallbackSettings)
            val ok = snapshotStore.save(snapshot)
            if (ok) reminderScheduler.sync(snapshot)
            return@withContext if (ok) ImportBackupResult.SENT else ImportBackupResult.FAILED
        }
        if (sendBackupImport(rawBytes)) ImportBackupResult.SENT else ImportBackupResult.FAILED
    }

    private fun readBoundedBytes(contentResolver: ContentResolver, uri: Uri, maxBytes: Int): ByteArray? = runCatching {
        val input = contentResolver.openInputStream(uri) ?: return null
        input.use { stream ->
            val buffer = ByteArray(IO_BUFFER_SIZE)
            val output = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) return null
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        }
    }.getOrNull()

    companion object {
        private const val IO_BUFFER_SIZE = 8 * 1024
    }
}
