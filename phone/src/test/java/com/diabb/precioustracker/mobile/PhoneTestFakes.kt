package com.diabb.precioustracker.mobile

import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.WatchBridge
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.domain.LocalTrackingController
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.time.Clock

class FakeWatchBridge(state: WatchConnectionState, private val watchInfo: WatchAppInfo? = null) : WatchBridge {
    val stateFlow = MutableStateFlow(state)
    val commands = mutableListOf<WatchCommand>()
    var apkTransfers = 0

    override val connectionState: Flow<WatchConnectionState> = stateFlow

    override suspend fun refreshConnectionState(): WatchConnectionState = stateFlow.value

    override suspend fun sendCommand(nodeId: String, command: WatchCommand): WatchResponse {
        commands.add(command)
        return if (command is WatchCommand.GetWatchInfo) {
            WatchResponse(status = CommandStatus.OK, watchInfo = watchInfo)
        } else {
            WatchResponse(status = CommandStatus.OK)
        }
    }

    override suspend fun sendBackupImport(nodeId: String, rawJsonBytes: ByteArray): Boolean = true

    override suspend fun sendWatchApk(nodeId: String, apkFile: File, onProgress: (Float) -> Unit): Boolean {
        apkTransfers++
        onProgress(1f)
        return true
    }
}

fun testCompanionRepository(
    bridge: WatchBridge,
    store: LocalSnapshotStore,
    clock: Clock,
    modeStore: MobileModeStore,
    ioDispatcher: CoroutineDispatcher,
): CompanionRepository = CompanionRepository(
    bridge,
    store,
    LocalTrackingController(store, clock),
    modeStore,
    FakeReminderScheduler(),
    ioDispatcher,
)
