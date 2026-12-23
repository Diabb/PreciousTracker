package com.diabb.precioustracker.mobile.core.datalayer

sealed interface WatchConnectionState {
    data object PlayServicesUnavailable : WatchConnectionState

    data object WatchAppNotInstalled : WatchConnectionState

    data object Disconnected : WatchConnectionState

    data object AutonomousLocal : WatchConnectionState

    data class Connected(val nodeId: String, val displayName: String) : WatchConnectionState

    val isWritable: Boolean
        get() = this is Connected || this is AutonomousLocal
}
