package com.diabb.precioustracker.mobile.core.data

import android.content.Context
import com.diabb.precioustracker.mobile.core.di.IoDispatcher
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.WearProtocol
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalSnapshotStore private constructor(private val file: File, private val ioDispatcher: CoroutineDispatcher) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        file = File(context.filesDir, SNAPSHOT_FILE_NAME),
        ioDispatcher = ioDispatcher,
    )

    private val mutex = Mutex()
    private val _isLoadedFlow = MutableStateFlow(false)
    val isLoadedFlow: StateFlow<Boolean> = _isLoadedFlow.asStateFlow()
    private val _snapshotFlow = MutableStateFlow<CompanionSnapshot?>(null)
    val snapshotFlow: StateFlow<CompanionSnapshot?> = _snapshotFlow.asStateFlow()

    suspend fun load(): CompanionSnapshot? = withContext(ioDispatcher) {
        mutex.withLock {
            loadFromDiskLocked()
        }
    }

    suspend fun save(snapshot: CompanionSnapshot): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            writeAtomic(snapshot)
        }
    }

    suspend fun <R> mutate(defaultSnapshot: () -> CompanionSnapshot, transform: (CompanionSnapshot) -> Pair<CompanionSnapshot?, R>): R =
        withContext(ioDispatcher) {
            mutex.withLock {
                if (!_isLoadedFlow.value) {
                    loadFromDiskLocked()
                }
                val current = _snapshotFlow.value ?: defaultSnapshot()
                val (updated, result) = transform(current)
                if (updated != null) {
                    writeAtomic(updated)
                }
                result
            }
        }

    private fun loadFromDiskLocked(): CompanionSnapshot? {
        val loaded = runCatching {
            if (!file.isFile || file.length() == 0L || file.length() > WearProtocol.MAX_TRANSFER_BYTES) {
                null
            } else {
                val raw = file.readText(Charsets.UTF_8)
                val decoded = WearProtocol.JsonFormat.decodeFromString(CompanionSnapshot.serializer(), raw)
                decoded.takeIf { it.protocolVersion == WearProtocol.PROTOCOL_VERSION }
            }
        }.onFailure { error ->
            Timber.w(error, "Failed to read cached companion snapshot")
        }.getOrNull()
        _snapshotFlow.value = loaded
        _isLoadedFlow.value = true
        return loaded
    }

    private fun writeAtomic(snapshot: CompanionSnapshot): Boolean {
        val encoded = WearProtocol.JsonFormat.encodeToString(CompanionSnapshot.serializer(), snapshot)
        val tmpFile = File(file.parentFile, "${file.name}.tmp")
        val ok = runCatching {
            file.parentFile?.mkdirs()
            FileOutputStream(tmpFile).use { output ->
                output.write(encoded.encodeToByteArray())
                output.flush()
                output.fd.sync()
            }
            if (tmpFile.renameTo(file)) {
                true
            } else {
                // Fallback for non-POSIX filesystems (e.g., Windows JVM unit tests) where renameTo fails over an existing target.
                (!file.exists() || file.delete()) && tmpFile.renameTo(file)
            }
        }.onFailure { error ->
            Timber.w(error, "Failed to write cached companion snapshot")
            tmpFile.delete()
        }.getOrDefault(false)
        if (ok) {
            _snapshotFlow.value = snapshot
            _isLoadedFlow.value = true
        }
        return ok
    }

    suspend fun clear() = withContext(ioDispatcher) {
        mutex.withLock {
            runCatching {
                if (file.exists()) {
                    file.delete()
                }
            }
            _snapshotFlow.value = null
            _isLoadedFlow.value = true
        }
    }

    companion object {
        const val SNAPSHOT_FILE_NAME = "companion_state_v1.json"

        fun forTesting(file: File, ioDispatcher: CoroutineDispatcher): LocalSnapshotStore = LocalSnapshotStore(
            file = file,
            ioDispatcher = ioDispatcher,
        )
    }
}
