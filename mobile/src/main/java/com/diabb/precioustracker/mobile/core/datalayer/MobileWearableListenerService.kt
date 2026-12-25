package com.diabb.precioustracker.mobile.core.datalayer

import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.di.IoDispatcher
import com.diabb.precioustracker.mobile.core.reminders.ReminderScheduler
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.GzipCodec
import com.diabb.precioustracker.shared.protocol.WearProtocol
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class MobileWearableListenerService : WearableListenerService() {
    @Inject
    lateinit var snapshotStore: LocalSnapshotStore

    @Inject
    lateinit var reminderScheduler: ReminderScheduler

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    private val serviceJob = SupervisorJob()
    private val serviceScope by lazy { CoroutineScope(serviceJob + ioDispatcher) }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (channel.path != WearProtocol.PATH_SNAPSHOT_CHANNEL || !hasPlayServices()) {
            return
        }
        serviceScope.launch {
            val channelClient = Wearable.getChannelClient(this@MobileWearableListenerService)
            try {
                withTimeout(CHANNEL_TIMEOUT_MS) {
                    if (!isNearbyNode(channel.nodeId)) return@withTimeout
                    val input = channelClient.getInputStream(channel).await()
                    val rawBytes = input.use { stream ->
                        GzipCodec.decompressBounded(stream, WearProtocol.MAX_TRANSFER_BYTES)
                    } ?: return@withTimeout
                    val snapshot = WearProtocol.JsonFormat.decodeFromString(
                        CompanionSnapshot.serializer(),
                        rawBytes.decodeToString(),
                    )
                    if (snapshot.protocolVersion != WearProtocol.PROTOCOL_VERSION) {
                        Timber.w("Ignoring snapshot with unsupported protocol version %d", snapshot.protocolVersion)
                        return@withTimeout
                    }
                    snapshotStore.save(snapshot)
                    reminderScheduler.sync(snapshot)
                }
            } catch (error: Exception) {
                Timber.w(error, "Failed to receive watch snapshot")
            } finally {
                runCatching { channelClient.close(channel).await() }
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
    }
}
