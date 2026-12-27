package com.diabb.precioustracker.core.domain

interface ReminderCoordinator {
    suspend fun syncSchedules(progress: ActiveWearProgress, settings: AppSettings, minDailyLeadSeconds: Long = 0L)

    fun invalidateSchedules() = Unit

    fun cancelAll()

    fun dismissActiveAlerts() = Unit
}
