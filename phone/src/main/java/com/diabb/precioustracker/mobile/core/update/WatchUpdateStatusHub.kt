package com.diabb.precioustracker.mobile.core.update

import com.diabb.precioustracker.shared.protocol.WatchUpdateStatusPayload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WatchUpdateStatusHub @Inject constructor() {
    private val _latestStatus = MutableStateFlow<WatchUpdateStatusPayload?>(null)
    val latestStatus: StateFlow<WatchUpdateStatusPayload?> = _latestStatus.asStateFlow()

    fun emit(status: WatchUpdateStatusPayload) {
        _latestStatus.value = status
    }

    fun clear() {
        _latestStatus.value = null
    }
}
