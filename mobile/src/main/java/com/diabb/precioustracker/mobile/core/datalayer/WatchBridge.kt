package com.diabb.precioustracker.mobile.core.datalayer

import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import kotlinx.coroutines.flow.Flow
import java.io.File

interface WatchBridge {
    val connectionState: Flow<WatchConnectionState>

    suspend fun refreshConnectionState(): WatchConnectionState

    suspend fun sendCommand(nodeId: String, command: WatchCommand): WatchResponse

    suspend fun sendBackupImport(nodeId: String, rawJsonBytes: ByteArray): Boolean

    suspend fun sendWatchApk(nodeId: String, apkFile: File, onProgress: (Float) -> Unit): Boolean = false
}
