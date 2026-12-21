package com.diabb.precioustracker.mobile.core.datalayer

import android.content.ContentResolver
import android.net.Uri
import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.di.IoDispatcher
import com.diabb.precioustracker.shared.backup.BackupPayloadV1
import com.diabb.precioustracker.shared.backup.toBackupPayload
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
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

@Singleton
class CompanionRepository @Inject constructor(
    private val watchBridge: WatchBridge,
    private val snapshotStore: LocalSnapshotStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    val snapshotFlow: StateFlow<CompanionSnapshot?> = snapshotStore.snapshotFlow
    val connectionStateFlow: StateFlow<WatchConnectionState> = watchBridge.connectionState
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = WatchConnectionState.Disconnected,
        )

    private val _isSyncingFlow = MutableStateFlow(false)
    val isSyncingFlow: StateFlow<Boolean> = _isSyncingFlow.asStateFlow()

    init {
        scope.launch {
            snapshotStore.load()
        }
    }

    suspend fun requestSync(): Boolean {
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

    suspend fun importBackupFromUri(contentResolver: ContentResolver, uri: Uri): ImportBackupResult = withContext(ioDispatcher) {
        if (connectionStateFlow.value !is WatchConnectionState.Connected) {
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
