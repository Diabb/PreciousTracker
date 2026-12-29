package com.diabb.precioustracker.surfaces.companion

import com.diabb.precioustracker.core.backup.BackupManager
import com.diabb.precioustracker.core.di.IoDispatcher
import com.diabb.precioustracker.core.domain.CompanionSync
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.GzipCodec
import com.diabb.precioustracker.shared.protocol.WatchResponse
import com.diabb.precioustracker.shared.protocol.WearProtocol
import com.diabb.precioustracker.surfaces.update.WatchUpdateManager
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
    lateinit var watchUpdateManager: WatchUpdateManager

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
            val result = try {
                withTimeout(WearProtocol.COMMAND_TIMEOUT_MS) {
                    if (!isNearbyNode(nodeId)) {
                        encodeErrorResponse()
                    } else {
                        commandHandler.handleRequest(nodeId, data)
                    }
                }
            } catch (error: TimeoutCancellationException) {
                Timber.w(error, "Timed out handling companion request on %s", path)
                encodeErrorResponse()
            } catch (error: CancellationException) {
                tcs.trySetException(error)
                throw error
            } catch (error: Exception) {
                Timber.w(error, "Failed to handle companion request on %s", path)
                encodeErrorResponse()
            }
            tcs.trySetResult(result)
        }
        return tcs.task
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (!hasPlayServices()) return
        when (channel.path) {
            WearProtocol.PATH_BACKUP_IMPORT_CHANNEL -> handleBackupChannel(channel)
            WearProtocol.PATH_WATCH_APK_CHANNEL -> handleWatchApkChannel(channel)
        }
    }

    private fun handleBackupChannel(channel: ChannelClient.Channel) {
        serviceScope.launch {
            val channelClient = Wearable.getChannelClient(this@WatchWearableListenerService)
            try {
                withTimeout(WearProtocol.CHANNEL_TIMEOUT_MS) {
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
                    closeChannelQuietly(channelClient, channel)
                }
            }
        }
    }

    private fun handleWatchApkChannel(channel: ChannelClient.Channel) {
        serviceScope.launch {
            val channelClient = Wearable.getChannelClient(this@WatchWearableListenerService)
            try {
                withTimeout(WearProtocol.APK_TRANSFER_TIMEOUT_MS) {
                    if (!isNearbyNode(channel.nodeId)) return@withTimeout
                    val input = channelClient.getInputStream(channel).await()
                    val outcome = input.use { stream ->
                        watchUpdateManager.receiveApkStreamDetailed(stream)
                    }
                    Timber.i("Watch APK update channel result: %s", outcome.result)
                    val stage = if (outcome.result == com.diabb.precioustracker.shared.domain.WatchUpdateCheckResult.Ready) {
                        com.diabb.precioustracker.shared.protocol.WatchUpdateStage.RECEIVED_READY
                    } else {
                        com.diabb.precioustracker.shared.protocol.WatchUpdateStage.VALIDATION_FAILED
                    }
                    val payload = com.diabb.precioustracker.shared.protocol.WatchUpdateStatusPayload(
                        stage = stage,
                        detail = outcome.result::class.simpleName,
                        versionName = outcome.stagedInfo?.versionName,
                        versionCode = outcome.stagedInfo?.versionCode,
                    )
                    runCatching {
                        Wearable.getMessageClient(this@WatchWearableListenerService)
                            .sendMessage(
                                channel.nodeId,
                                WearProtocol.PATH_WATCH_UPDATE_STATUS,
                                watchUpdateManager.encodeStatusPayload(payload),
                            )
                            .await()
                    }.onFailure { error ->
                        Timber.d(error, "Failed to send APK receipt ack to node %s", channel.nodeId)
                    }
                }
            } catch (error: TimeoutCancellationException) {
                Timber.w(error, "Timed out receiving watch APK channel")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.w(error, "Failed to receive watch APK channel")
            } finally {
                withContext(NonCancellable) {
                    closeChannelQuietly(channelClient, channel)
                }
            }
        }
    }

    override fun onDestroy() {
        serviceJob.cancel()
        super.onDestroy()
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

    private suspend fun isNearbyNode(nodeId: String): Boolean = try {
        Wearable.getNodeClient(this).connectedNodes.await().any { it.id == nodeId && it.isNearby }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Timber.w(error, "Failed to verify nearby node")
        false
    }

    private fun hasPlayServices(): Boolean = GoogleApiAvailability.getInstance()
        .isGooglePlayServicesAvailable(this) == ConnectionResult.SUCCESS

    private fun encodeErrorResponse(): ByteArray = WearProtocol.JsonFormat
        .encodeToString(WatchResponse.serializer(), WatchResponse(status = CommandStatus.ERROR))
        .encodeToByteArray()
}
