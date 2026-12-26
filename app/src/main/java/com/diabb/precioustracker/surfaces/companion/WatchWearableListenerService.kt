package com.diabb.precioustracker.surfaces.companion

import com.diabb.precioustracker.core.backup.BackupManager
import com.diabb.precioustracker.core.di.IoDispatcher
import com.diabb.precioustracker.core.domain.CompanionSync
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.GzipCodec
import com.diabb.precioustracker.shared.protocol.WatchResponse
import com.diabb.precioustracker.shared.protocol.WearProtocol
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class WatchWearableListenerService : WearableListenerService() {
    @Inject
    lateinit var commandHandler: WatchCommandHandler

    @Inject
    lateinit var backupManager: BackupManager

    @Inject
    lateinit var companionSync: CompanionSync

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    private val serviceJob = SupervisorJob()
    private val serviceScope by lazy { CoroutineScope(serviceJob + ioDispatcher) }

    override fun onRequest(nodeId: String, path: String, data: ByteArray): Task<ByteArray> {
        val tcs = TaskCompletionSource<ByteArray>()
        if (path != WearProtocol.PATH_COMMAND || !hasPlayServices()) {
            tcs.trySetResult(encodeErrorResponse())
            return tcs.task
        }
        serviceScope.launch {
            val result = runCatching {
                withTimeout(WearProtocol.COMMAND_TIMEOUT_MS) {
                    if (!isNearbyNode(nodeId)) {
                        encodeErrorResponse()
                    } else {
                        commandHandler.handleRequest(nodeId, data)
                    }
                }
            }.onFailure { error ->
                Timber.w(error, "Failed to handle companion request on %s", path)
            }.getOrDefault(encodeErrorResponse())
            tcs.trySetResult(result)
        }
        return tcs.task
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (channel.path != WearProtocol.PATH_BACKUP_IMPORT_CHANNEL || !hasPlayServices()) {
            return
        }
        serviceScope.launch {
            val channelClient = Wearable.getChannelClient(this@WatchWearableListenerService)
            try {
                withTimeout(CHANNEL_TIMEOUT_MS) {
                    if (!isNearbyNode(channel.nodeId)) return@withTimeout
                    val input = channelClient.getInputStream(channel).await()
                    val rawBytes = input.use { stream ->
                        GzipCodec.decompressBounded(stream, WearProtocol.MAX_TRANSFER_BYTES)
                    } ?: return@withTimeout
                    backupManager.importJsonContent(rawBytes.decodeToString())
                    companionSync.pushSnapshotToNode(channel.nodeId)
                }
            } catch (error: TimeoutCancellationException) {
                Timber.w(error, "Timed out processing backup import channel")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.w(error, "Failed to process backup import channel")
            } finally {
                withContext(NonCancellable) {
                    runCatching { channelClient.close(channel).await() }
                }
            }
        }
    }

    override fun onDestroy() {
        serviceJob.cancel()
        super.onDestroy()
    }

    private suspend fun isNearbyNode(nodeId: String): Boolean = runCatching {
        Wearable.getNodeClient(this).connectedNodes.await().any { it.id == nodeId && it.isNearby }
    }.getOrDefault(false)

    private fun hasPlayServices(): Boolean = GoogleApiAvailability.getInstance()
        .isGooglePlayServicesAvailable(this) == ConnectionResult.SUCCESS

    private fun encodeErrorResponse(): ByteArray = WearProtocol.JsonFormat
        .encodeToString(WatchResponse.serializer(), WatchResponse(status = CommandStatus.ERROR))
        .encodeToByteArray()

    companion object {
        private const val CHANNEL_TIMEOUT_MS = 30_000L
    }
}
