package com.diabb.precioustracker.surfaces.companion

import android.content.Context
import com.diabb.precioustracker.core.di.IoDispatcher
import com.diabb.precioustracker.core.domain.CompanionSync
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.GzipCodec
import com.diabb.precioustracker.shared.protocol.WearProtocol
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

@OptIn(FlowPreview::class)
@Singleton
class WearCompanionSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val controllerProvider: Provider<TrackingController>,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : CompanionSync {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val triggers = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    init {
        scope.launch {
            triggers
                .debounce(PUSH_DEBOUNCE_MS)
                .collectLatest { pushSnapshotToNearbyCompanions() }
        }
    }

    override fun notifyStateChanged() {
        triggers.tryEmit(Unit)
    }

    override suspend fun pushSnapshotToNode(nodeId: String) {
        if (!hasPlayServices()) return
        val nearbyNodes = findNearbyCompanionNodes()
        if (nearbyNodes.none { it == nodeId }) return
        sendSnapshotToNodes(listOf(nodeId))
    }

    private suspend fun pushSnapshotToNearbyCompanions() {
        if (!hasPlayServices()) return
        val nearbyNodeIds = findNearbyCompanionNodes()
        if (nearbyNodeIds.isEmpty()) return
        sendSnapshotToNodes(nearbyNodeIds)
    }

    private suspend fun findNearbyCompanionNodes(): List<String> = runCatching {
        val capability = Wearable.getCapabilityClient(context)
            .getCapability(WearProtocol.CAPABILITY_COMPANION, CapabilityClient.FILTER_REACHABLE)
            .await()
        capability.nodes.filter { it.isNearby }.map { it.id }
    }.onFailure { error ->
        Timber.w(error, "Unable to query companion capability")
    }.getOrDefault(emptyList())

    private suspend fun sendSnapshotToNodes(nodeIds: List<String>) {
        val payload = runCatching {
            val snapshot = controllerProvider.get().buildCompanionSnapshot()
            val encoded = WearProtocol.JsonFormat.encodeToString(CompanionSnapshot.serializer(), snapshot)
            GzipCodec.compress(encoded.encodeToByteArray())
        }.onFailure { error ->
            Timber.w(error, "Unable to encode companion snapshot")
        }.getOrNull() ?: return

        if (payload.size > WearProtocol.MAX_TRANSFER_BYTES) {
            Timber.w("Companion snapshot exceeds transfer limit (%d bytes)", payload.size)
            return
        }

        val channelClient = Wearable.getChannelClient(context)
        for (nodeId in nodeIds) {
            val channel = runCatching {
                channelClient.openChannel(nodeId, WearProtocol.PATH_SNAPSHOT_CHANNEL).await()
            }.onFailure { error ->
                Timber.w(error, "Failed to open snapshot channel to %s", nodeId)
            }.getOrNull() ?: continue

            try {
                val output = channelClient.getOutputStream(channel).await()
                output.use { stream ->
                    stream.write(payload)
                    stream.flush()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.w(error, "Failed to send snapshot payload to %s", nodeId)
            } finally {
                withContext(NonCancellable) {
                    runCatching { channelClient.close(channel).await() }
                }
            }
        }
    }

    private fun hasPlayServices(): Boolean = GoogleApiAvailability.getInstance()
        .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    companion object {
        private const val PUSH_DEBOUNCE_MS = 400L
    }
}
