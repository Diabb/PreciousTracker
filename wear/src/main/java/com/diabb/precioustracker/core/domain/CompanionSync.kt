package com.diabb.precioustracker.core.domain

interface CompanionSync {
    fun notifyStateChanged()

    suspend fun pushSnapshotToNode(nodeId: String)
}
