package com.diabb.precioustracker.core.domain

import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.data.SessionState
import com.diabb.precioustracker.core.data.SpermTestDao
import com.diabb.precioustracker.core.data.SpermTestEntity
import com.diabb.precioustracker.core.data.WearSessionDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TrackingController @Inject constructor(
    private val sessionDao: WearSessionDao,
    private val spermTestDao: SpermTestDao,
    private val preferences: PreferencesStore,
    private val timeSource: TimeSource,
    private val reminders: ReminderCoordinator,
    private val surfaceSync: SurfaceSync,
) {
    val activeSessionFlow = sessionDao.observeActiveSession()
    val allSessionsFlow = sessionDao.observeAllSessions()
    val settingsFlow = preferences.settingsFlow
    val spermTestsFlow: Flow<List<SpermTest>> = spermTestDao.observeAll().map { entities ->
        entities.map { entity ->
            SpermTest(
                id = entity.id,
                date = entity.date,
                concentrationMillionPerMl = entity.concentrationMillionPerMl,
                mobilityPercent = entity.mobilityPercent,
                note = entity.note,
            )
        }
    }

    suspend fun start() {
        sessionDao.startNewSession(timeSource.now())
        syncAfterMutation()
    }

    suspend fun pause() {
        if (sessionDao.pauseActiveSession(timeSource.now())) {
            syncAfterMutation()
        }
    }

    suspend fun resume() {
        if (sessionDao.resumePausedSession(timeSource.now())) {
            syncAfterMutation()
        }
    }

    suspend fun finish() {
        if (sessionDao.completeActiveSession(timeSource.now())) {
            syncAfterMutation()
        }
    }

    suspend fun togglePrimaryAction() {
        val active = sessionDao.getActiveSession()
        when (active?.session?.state) {
            null, SessionState.COMPLETED -> start()
            SessionState.ACTIVE -> pause()
            SessionState.PAUSED -> resume()
        }
    }

    suspend fun addManualSession(start: Instant, end: Instant): ManualSessionResult {
        val now = timeSource.now()
        val result = when {
            !end.isAfter(start) -> ManualSessionResult.InvalidRange
            end.isAfter(now) -> ManualSessionResult.FutureEnd
            WearEngine.hasOverlap(start, end, sessionDao.getAllSessions(), now) -> ManualSessionResult.Overlap
            else -> {
                sessionDao.insertCompletedSession(startedAt = start, endedAt = end, isManual = true)
                syncAfterMutation()
                ManualSessionResult.Success
            }
        }
        return result
    }

    suspend fun deleteSession(sessionId: Long) {
        sessionDao.deleteSession(sessionId)
        reminders.dismissActiveAlerts()
        syncAfterMutation()
    }

    suspend fun addSpermTest(
        date: Instant,
        concentrationMillionPerMl: Double?,
        mobilityPercent: Int?,
        note: String = "",
    ) {
        spermTestDao.insert(
            SpermTestEntity(
                date = date,
                concentrationMillionPerMl = concentrationMillionPerMl,
                mobilityPercent = mobilityPercent,
                note = note,
            ),
        )
    }

    suspend fun deleteSpermTest(id: Long) {
        spermTestDao.deleteById(id)
    }

    suspend fun setGoalHours(hours: Int) {
        preferences.setGoalHours(hours)
        syncAfterMutation()
    }

    suspend fun setGoalNotifEnabled(enabled: Boolean) {
        preferences.setGoalNotifEnabled(enabled)
        syncAfterMutation()
    }

    suspend fun setPauseNotifEnabled(enabled: Boolean) {
        preferences.setPauseNotifEnabled(enabled)
        syncAfterMutation()
    }

    suspend fun setMorningNotifEnabled(enabled: Boolean) {
        preferences.setMorningNotifEnabled(enabled)
        syncAfterMutation()
    }

    suspend fun setMorningReminderTime(hour: Int, minute: Int) {
        preferences.setMorningReminderTime(hour, minute)
        syncAfterMutation()
    }

    suspend fun setNextTestOverride(date: Instant?) {
        preferences.setNextTestOverride(date)
    }

    suspend fun clearAll() {
        sessionDao.deleteAllSessions()
        spermTestDao.deleteAll()
        preferences.clearOverrides()
        reminders.cancelAll()
        reminders.dismissActiveAlerts()
        surfaceSync.requestRefresh()
    }

    suspend fun syncAfterMutation() {
        val settings = preferences.getSettings()
        val active = sessionDao.getActiveSession()
        val all = sessionDao.getAllSessions()
        val progress = WearEngine.computeActiveProgress(
            activeSession = active,
            allSessions = all,
            goalHours = settings.goalHours,
            now = timeSource.now(),
            zone = timeSource.zoneId(),
        )
        reminders.syncSchedules(progress, settings)
        surfaceSync.requestRefresh()
    }

    suspend fun currentProgressSnapshot(): ActiveWearProgress {
        val settings = preferences.getSettings()
        return WearEngine.computeActiveProgress(
            activeSession = sessionDao.getActiveSession(),
            allSessions = sessionDao.getAllSessions(),
            goalHours = settings.goalHours,
            now = timeSource.now(),
            zone = timeSource.zoneId(),
        )
    }
}
