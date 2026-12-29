package com.diabb.precioustracker.mobile.core.datalayer

import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.di.IoDispatcher
import com.diabb.precioustracker.mobile.core.reminders.ReminderScheduler
import com.diabb.precioustracker.mobile.core.update.WatchUpdateStatusHub
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.GzipCodec
import com.diabb.precioustracker.shared.protocol.WatchUpdateStatusPayload
import com.diabb.precioustracker.shared.protocol.WearProtocol
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.MessageEvent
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
class MobileWearableListenerService : WearableListenerService() {
    @Inject
    lateinit var snapshotStore: LocalSnapshotStore

    @Inject
    lateinit var modeStore: MobileModeStore

    @Inject
    lateinit var reminderScheduler: ReminderScheduler

    @Inject
    lateinit var watchUpdateStatusHub: WatchUpdateStatusHub

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    private val serviceJob = SupervisorJob()
    private val serviceScope by lazy { CoroutineScope(serviceJob + ioDispatcher) }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != WearProtocol.PATH_WATCH_UPDATE_STATUS || !hasPlayServices()) {
            return
        }
        serviceScope.launch {
            if (!isNearbyNode(messageEvent.sourceNodeId)) return@launch
            runCatching {
                WearProtocol.JsonFormat.decodeFromString(
                    WatchUpdateStatusPayload.serializer(),
                    messageEvent.data.decodeToString(),
                )
            }.onSuccess { payload ->
                watchUpdateStatusHub.emit(payload)
            }.onFailure { error ->
                Timber.w(error, "Failed to decode watch update status payload")
            }
        }
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (channel.path != WearProtocol.PATH_SNAPSHOT_CHANNEL || !hasPlayServices()) {
            return
        }
        serviceScope.launch {
            val channelClient = Wearable.getChannelClient(this@MobileWearableListenerService)
            try {
                withTimeout(CHANNEL_TIMEOUT_MS) {
                    if (!modeStore.isCompanionMode.value || !isNearbyNode(channel.nodeId)) return@withTimeout
                    val input = channelClient.getInputStream(channel).await()
                    val rawBytes = input.use { stream ->
                        GzipCodec.decompressBounded(stream, WearProtocol.MAX_TRANSFER_BYTES)
                    } ?: return@withTimeout
                    ingestSnapshotPayload(
                        rawBytes = rawBytes,
                        isCompanionMode = modeStore.isCompanionMode.value,
                        snapshotStore = snapshotStore,
                        reminderScheduler = reminderScheduler,
                    )
                }
            } catch (error: TimeoutCancellationException) {
                Timber.w(error, "Timed out receiving watch snapshot")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.w(error, "Failed to receive watch snapshot")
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

    companion object {
        private const val CHANNEL_TIMEOUT_MS = 30_000L

        internal suspend fun ingestSnapshotPayload(
            rawBytes: ByteArray,
            isCompanionMode: Boolean,
            snapshotStore: LocalSnapshotStore,
            reminderScheduler: ReminderScheduler,
        ): Boolean {
            if (!isCompanionMode) return false
            val snapshot = WearProtocol.JsonFormat.decodeFromString(
                CompanionSnapshot.serializer(),
                rawBytes.decodeToString(),
            )
            val saved = if (snapshot.protocolVersion == WearProtocol.PROTOCOL_VERSION) {
                snapshotStore.save(snapshot)
            } else {
                Timber.w("Ignoring snapshot with unsupported protocol version %d", snapshot.protocolVersion)
                false
            }
            if (saved) {
                reminderScheduler.sync(snapshot)
            }
            return saved
        }
    }
}
