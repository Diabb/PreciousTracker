package com.diabb.precioustracker.mobile.core.datalayer

import android.content.Context
import android.os.PowerManager
import com.diabb.precioustracker.mobile.core.di.IoDispatcher
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.GzipCodec
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import com.diabb.precioustracker.shared.protocol.WearProtocol
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import timber.log.Timber
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

private const val APK_STREAM_BUFFER_BYTES = 16 * 1024
private const val PERCENT_SCALE = 100
private const val WAKE_LOCK_MARGIN_MS = 10_000L
private const val APK_WAKE_LOCK_TAG = "precious:watch_apk_tx"

@Singleton
class DataLayerWatchBridge @Inject constructor(@ApplicationContext private val context: Context, @IoDispatcher private val ioDispatcher: CoroutineDispatcher) :
    WatchBridge {
    override val connectionState: Flow<WatchConnectionState> = callbackFlow {
        if (!hasPlayServices()) {
            trySend(WatchConnectionState.PlayServicesUnavailable)
            awaitClose {}
            return@callbackFlow
        }

        val capabilityClient = Wearable.getCapabilityClient(context)
        val listener = CapabilityClient.OnCapabilityChangedListener { _ ->
            launch { trySend(resolveConnectionState()) }
        }
        capabilityClient.addListener(listener, WearProtocol.CAPABILITY_WATCH)
        trySend(resolveConnectionState())
        awaitClose { capabilityClient.removeListener(listener) }
    }

    override suspend fun refreshConnectionState(): WatchConnectionState = withContext(ioDispatcher) {
        if (!hasPlayServices()) {
            WatchConnectionState.PlayServicesUnavailable
        } else {
            resolveConnectionState()
        }
    }

    override suspend fun sendCommand(nodeId: String, command: WatchCommand): WatchResponse = withContext(ioDispatcher) {
        if (!hasPlayServices()) {
            return@withContext WatchResponse(status = CommandStatus.ERROR)
        }
        val payload = WearProtocol.JsonFormat
            .encodeToString(WatchCommand.serializer(), command)
            .encodeToByteArray()

        try {
            withTimeout(WearProtocol.COMMAND_TIMEOUT_MS) {
                val rawReply = Wearable.getMessageClient(context)
                    .sendRequest(nodeId, WearProtocol.PATH_COMMAND, payload)
                    .await()
                WearProtocol.JsonFormat.decodeFromString(WatchResponse.serializer(), rawReply.decodeToString())
            }
        } catch (error: TimeoutCancellationException) {
            Timber.w(error, "RPC command %s timed out", command::class.simpleName)
            WatchResponse(status = CommandStatus.ERROR)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Timber.w(error, "RPC command %s failed", command::class.simpleName)
            WatchResponse(status = CommandStatus.ERROR)
        }
    }

    override suspend fun sendBackupImport(nodeId: String, rawJsonBytes: ByteArray): Boolean = withContext(ioDispatcher) {
        if (!hasPlayServices() || rawJsonBytes.size > WearProtocol.MAX_TRANSFER_BYTES) {
            return@withContext false
        }
        val compressed = GzipCodec.compress(rawJsonBytes)
        if (compressed.size > WearProtocol.MAX_TRANSFER_BYTES) {
            return@withContext false
        }

        val channelClient = Wearable.getChannelClient(context)
        try {
            withTimeout(WearProtocol.CHANNEL_TIMEOUT_MS) {
                val channel = channelClient.openChannel(nodeId, WearProtocol.PATH_BACKUP_IMPORT_CHANNEL).await()
                try {
                    val output = channelClient.getOutputStream(channel).await()
                    output.use { stream ->
                        stream.write(compressed)
                        stream.flush()
                    }
                    true
                } finally {
                    withContext(NonCancellable) {
                        closeChannelQuietly(channelClient, channel)
                    }
                }
            }
        } catch (error: TimeoutCancellationException) {
            Timber.w(error, "Backup import channel timed out")
            false
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Timber.w(error, "Failed to stream backup import")
            false
        }
    }

    override suspend fun sendWatchApk(nodeId: String, apkFile: File, onProgress: (Float) -> Unit): Boolean = withContext(ioDispatcher) {
        val totalBytes = apkFile.length()
        if (!hasPlayServices() || !apkFile.exists()) return@withContext false
        if (totalBytes <= 0L || totalBytes > WearProtocol.MAX_APK_TRANSFER_BYTES) return@withContext false
        val channelClient = Wearable.getChannelClient(context)
        val sentBytes = AtomicLong(0L)
        val wakeLock = acquireApkWakeLock()
        try {
            Timber.i("Starting watch APK transfer: %d bytes to %s", totalBytes, nodeId)
            withTimeout(WearProtocol.APK_TRANSFER_TIMEOUT_MS) {
                streamApkOverChannel(channelClient, nodeId, apkFile, totalBytes, sentBytes, onProgress)
            }
        } catch (error: TimeoutCancellationException) {
            Timber.w(error, "Watch APK channel timed out at %d/%d bytes", sentBytes.get(), totalBytes)
            false
        } catch (error: CancellationException) {
            Timber.i("Watch APK transfer cancelled at %d/%d bytes", sentBytes.get(), totalBytes)
            throw error
        } catch (error: Exception) {
            Timber.w(error, "Failed to stream watch APK at %d/%d bytes", sentBytes.get(), totalBytes)
            false
        } finally {
            releaseWakeLockQuietly(wakeLock)
        }
    }

    private suspend fun streamApkOverChannel(
        channelClient: ChannelClient,
        nodeId: String,
        apkFile: File,
        totalBytes: Long,
        sentBytes: AtomicLong,
        onProgress: (Float) -> Unit,
    ): Boolean = kotlinx.coroutines.coroutineScope {
        val channel = channelClient.openChannel(nodeId, WearProtocol.PATH_WATCH_APK_CHANNEL).await()
        val transferCompleted = AtomicBoolean(false)
        // A suspended child watcher fires immediately on cancel/timeout to unblock stalled write/flush/close calls.
        val closeOnCancel = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                if (!transferCompleted.get()) {
                    channelClient.close(channel)
                }
            }
        }
        try {
            val output = channelClient.getOutputStream(channel).await()
            writeApkStream(apkFile, output, totalBytes, sentBytes, onProgress)
            // Leave channel open on success so GMS finishes draining buffered bytes to the watch before EOF closes it.
            transferCompleted.set(true)
            Timber.i("Watch APK stream finished: %d/%d bytes", sentBytes.get(), totalBytes)
            true
        } finally {
            closeOnCancel.cancel()
            if (!transferCompleted.get()) {
                withContext(NonCancellable) {
                    closeChannelQuietly(channelClient, channel)
                }
            }
        }
    }

    private suspend fun writeApkStream(
        apkFile: File,
        output: java.io.OutputStream,
        totalBytes: Long,
        sentBytes: AtomicLong,
        onProgress: (Float) -> Unit,
    ) {
        val buffer = ByteArray(APK_STREAM_BUFFER_BYTES)
        var sent = 0L
        var lastPercent = -1
        apkFile.inputStream().use { input ->
            output.use { stream ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read == -1) break
                    stream.write(buffer, 0, read)
                    sent += read
                    sentBytes.set(sent)
                    val progress = (sent.toFloat() / totalBytes).coerceIn(0f, 1f)
                    val percent = (progress * PERCENT_SCALE).toInt()
                    if (percent != lastPercent) {
                        lastPercent = percent
                        onProgress(progress)
                    }
                }
                stream.flush()
            }
        }
    }

    private fun acquireApkWakeLock(): PowerManager.WakeLock? = runCatching {
        val powerManager = context.getSystemService(PowerManager::class.java) ?: return null
        powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, APK_WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            acquire(WearProtocol.APK_TRANSFER_TIMEOUT_MS + WAKE_LOCK_MARGIN_MS)
        }
    }.onFailure { error ->
        Timber.d(error, "Unable to acquire APK transfer WakeLock")
    }.getOrNull()

    private fun releaseWakeLockQuietly(wakeLock: PowerManager.WakeLock?) {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock.release()
            }
        }.onFailure { error ->
            Timber.d(error, "Ignoring WakeLock release failure")
        }
    }

    private suspend fun closeChannelQuietly(channelClient: ChannelClient, channel: ChannelClient.Channel) {
        try {
            channelClient.close(channel).await()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Timber.d(error, "Ignoring channel close failure")
        }
    }

    private suspend fun resolveConnectionState(): WatchConnectionState = try {
        val capabilityClient = Wearable.getCapabilityClient(context)
        val reachable = capabilityClient
            .getCapability(WearProtocol.CAPABILITY_WATCH, CapabilityClient.FILTER_REACHABLE)
            .await()
        // ADR-07: require direct nearby transport only; cloud-backed DataClient is intentionally excluded.
        val nearby = reachable.nodes.firstOrNull { it.isNearby }
        when {
            nearby != null -> WatchConnectionState.Connected(
                nodeId = nearby.id,
                displayName = nearby.displayName,
            )
            else -> {
                val installed = capabilityClient
                    .getCapability(WearProtocol.CAPABILITY_WATCH, CapabilityClient.FILTER_ALL)
                    .await()
                if (installed.nodes.isEmpty()) {
                    WatchConnectionState.WatchAppNotInstalled
                } else {
                    WatchConnectionState.Disconnected
                }
            }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Timber.w(error, "Failed to resolve watch connection state")
        WatchConnectionState.Disconnected
    }

    private fun hasPlayServices(): Boolean = GoogleApiAvailability.getInstance()
        .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
}
