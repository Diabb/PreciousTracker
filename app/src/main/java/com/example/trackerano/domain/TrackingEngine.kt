package com.example.trackerano.domain

import com.example.trackerano.data.TrackingRepository
import com.example.trackerano.notifications.GoalScheduler
import java.time.Instant

class TrackingEngine(
    private val repository: TrackingRepository,
    val scheduler: GoalScheduler? = null,
    private val updateManager: UpdateManager? = null
) {
    suspend fun start() {
        repository.startNewSession(Instant.now())
        scheduler?.scheduleGoalCheck()
        scheduler?.cancelPauseReminder()
        updateManager?.requestAllUpdates()
    }

    suspend fun pause(sessionId: Long) {
        repository.pauseSession(sessionId, Instant.now())
        scheduler?.schedulePauseReminder()
        updateManager?.requestAllUpdates()
    }

    suspend fun resume(sessionId: Long) {
        repository.resumeSession(sessionId, Instant.now())
        scheduler?.scheduleGoalCheck()
        scheduler?.cancelPauseReminder()
        updateManager?.requestAllUpdates()
    }

    suspend fun stop(sessionId: Long) {
        repository.stopSession(sessionId, Instant.now())
        scheduler?.triggerOneOffCheck()
        scheduler?.cancelGoalCheck()
        scheduler?.cancelPauseReminder()
        updateManager?.requestAllUpdates()
    }

    suspend fun clearAll() {
        scheduler?.cancelGoalCheck()
        scheduler?.cancelPauseReminder()
        repository.clearAllData()
        updateManager?.requestAllUpdates()
    }
}
