package com.diabb.precioustracker.mobile.core.datalayer

import android.content.ContentResolver
import android.net.Uri
import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.di.IoDispatcher
import com.diabb.precioustracker.mobile.core.domain.LocalTrackingController
import com.diabb.precioustracker.mobile.core.reminders.MobileReminderScheduler
import com.diabb.precioustracker.shared.backup.BackupPayloadV1
import com.diabb.precioustracker.shared.backup.toBackupPayload
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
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
import javax.inject.Inject
import javax.inject.Singleton

enum class ImportBackupResult {
    SENT,
    INVALID_OR_TOO_LARGE,
    DISCONNECTED,
    FAILED,
}

enum class MigrationResult {
    SUCCESS,
    ACTIVE_SESSION_RUNNING,
    DISCONNECTED,
    FAILED,
}

@Singleton
class CompanionRepository @Inject constructor(
    private val watchBridge: WatchBridge,
    private val snapshotStore: LocalSnapshotStore,
    private val localController: LocalTrackingController,
    private val modeStore: MobileModeStore,
    private val reminderScheduler: MobileReminderScheduler,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    val snapshotFlow: StateFlow<CompanionSnapshot?> = snapshotStore.snapshotFlow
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

    init {
        scope.launch {
            snapshotStore.load()
        }
    }

    suspend fun requestSync(): Boolean {
        if (!modeStore.isCompanionMode.value) {
            snapshotStore.load()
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
            reminderScheduler.sync(snapshotFlow.value, isCompanionMode = false)
            return response
        }
        val connected = connectionStateFlow.value as? WatchConnectionState.Connected
            ?: return WatchResponse(status = CommandStatus.ERROR)
        _isSyncingFlow.value = true
        return try {
            val response = watchBridge.sendCommand(connected.nodeId, command)
            if (command is WatchCommand.ClearAll && response.status == CommandStatus.OK) {
                snapshotStore.clear()
            }
            response
        } finally {
            _isSyncingFlow.value = false
        }
    }

    fun switchToAutonomousLocal() {
        modeStore.setCompanionMode(false)
        reminderScheduler.sync(snapshotFlow.value, isCompanionMode = false)
    }

    fun markCompanionMode() {
        modeStore.setCompanionMode(true)
        reminderScheduler.cancelAll()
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

    suspend fun migrateToWatch(nowEpochMs: Long): MigrationResult {
        val node = nearbyWatchFlow.value as? WatchConnectionState.Connected
            ?: return MigrationResult.DISCONNECTED
        val current = snapshotFlow.value
        if (current?.sessions?.any { it.state != SnapshotSessionState.COMPLETED } == true) {
            return MigrationResult.ACTIVE_SESSION_RUNNING
        }
        _isSyncingFlow.value = true
        return try {
            val sent = if (current == null || (current.sessions.isEmpty() && current.spermTests.isEmpty())) {
                true
            } else {
                val encoded = WearProtocol.JsonFormat
                    .encodeToString(BackupPayloadV1.serializer(), current.toBackupPayload(nowEpochMs))
                    .encodeToByteArray()
                watchBridge.sendBackupImport(node.nodeId, encoded)
            }
            if (!sent) {
                MigrationResult.FAILED
            } else {
                modeStore.setCompanionMode(true)
                reminderScheduler.cancelAll()
                watchBridge.sendCommand(node.nodeId, WatchCommand.RequestSnapshot)
                MigrationResult.SUCCESS
            }
        } finally {
            _isSyncingFlow.value = false
        }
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
            val snapshot = payload.toSnapshot()
            val ok = snapshotStore.save(snapshot)
            if (ok) reminderScheduler.sync(snapshot, isCompanionMode = false)
            return@withContext if (ok) ImportBackupResult.SENT else ImportBackupResult.FAILED
        }
        if (sendBackupImport(rawBytes)) ImportBackupResult.SENT else ImportBackupResult.FAILED
    }

    private fun BackupPayloadV1.toSnapshot(): CompanionSnapshot = CompanionSnapshot(
        revisionEpochMs = exportedAtEpochMs,
        settings = SnapshotSettings(
            goalHours = settings.goalHours,
            goalNotifEnabled = settings.goalNotifEnabled,
            pauseNotifEnabled = settings.pauseNotifEnabled,
            morningNotifEnabled = settings.morningNotifEnabled,
            morningHour = settings.morningHour,
            morningMinute = settings.morningMinute,
            eveningNotifEnabled = settings.eveningNotifEnabled ?: false,
            eveningHour = settings.eveningHour ?: 21,
            eveningMinute = settings.eveningMinute ?: 0,
            nextTestOverrideEpochMs = settings.nextTestOverrideEpochMs,
        ),
        sessions = sessions.mapIndexed { idx, s ->
            SnapshotSession(
                id = (idx + 1).toLong(),
                startedAtEpochMs = s.startedAtEpochMs,
                endedAtEpochMs = s.endedAtEpochMs,
                state = SnapshotSessionState.COMPLETED,
                isManual = s.isManual,
                segments = s.segments.map { SnapshotSegment(it.startedAtEpochMs, it.endedAtEpochMs) },
            )
        },
        spermTests = spermTests.mapIndexed { idx, t ->
            SnapshotSpermTest(
                id = (idx + 1).toLong(),
                dateEpochMs = t.dateEpochMs,
                concentrationMillionPerMl = t.concentrationMillionPerMl,
                mobilityPercent = t.mobilityPercent,
                abstinenceDays = t.abstinenceDays,
                note = t.note,
            )
        },
    )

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
