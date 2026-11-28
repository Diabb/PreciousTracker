package com.diabb.precioustracker.core.domain

interface ReminderCoordinator {
    suspend fun syncSchedules(progress: ActiveWearProgress, settings: AppSettings)

    fun invalidateSchedules() = Unit

    fun cancelAll()

    fun dismissActiveAlerts() = Unit
}
