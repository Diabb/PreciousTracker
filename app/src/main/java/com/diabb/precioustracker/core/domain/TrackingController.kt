package com.diabb.precioustracker.core.domain

import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.data.SessionState
import com.diabb.precioustracker.core.data.SessionWithSegments
import com.diabb.precioustracker.core.data.SpermTestDao
import com.diabb.precioustracker.core.data.SpermTestEntity
import com.diabb.precioustracker.core.data.WearSessionDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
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
                abstinenceDays = entity.abstinenceDays,
                note = entity.note,
            )
        }
    }

    fun todaySessionsFlow(dayStart: Instant): Flow<List<SessionWithSegments>> = sessionDao.observeSessionsEndingAfter(dayStart)

    fun sessionsEndingAfterFlow(since: Instant): Flow<List<SessionWithSegments>> = sessionDao.observeSessionsEndingAfter(since)

    fun sessionsOverlappingFlow(start: Instant, end: Instant): Flow<List<SessionWithSegments>> = sessionDao.observeSessionsOverlapping(start, end)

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
            reminders.dismissActiveAlerts()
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
            WearEngine.hasOverlap(
                start = start,
                end = end,
                existingSessions = sessionDao.getSessionsOverlapping(start, end),
                now = now,
            ) -> ManualSessionResult.Overlap
            else -> {
                sessionDao.insertCompletedSession(startedAt = start, endedAt = end, isManual = true)
                syncAfterMutation()
                ManualSessionResult.Success
            }
        }
        return result
    }

    suspend fun deleteSession(sessionId: Long) {
        val wasActive = sessionDao.getActiveSession()?.session?.id == sessionId
        sessionDao.deleteSession(sessionId)
        if (wasActive) {
            reminders.dismissActiveAlerts()
        }
        syncAfterMutation()
    }

    suspend fun addSpermTest(date: Instant, concentrationMillionPerMl: Double?, mobilityPercent: Int?, abstinenceDays: Int? = null, note: String = "") {
        spermTestDao.insert(
            SpermTestEntity(
                date = date,
                concentrationMillionPerMl = concentrationMillionPerMl,
                mobilityPercent = mobilityPercent,
                abstinenceDays = abstinenceDays?.coerceIn(MIN_ABSTINENCE_DAYS, MAX_ABSTINENCE_DAYS),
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

    suspend fun setEveningNotifEnabled(enabled: Boolean) {
        preferences.setEveningNotifEnabled(enabled)
        syncAfterMutation()
    }

    suspend fun setEveningReminderTime(hour: Int, minute: Int) {
        preferences.setEveningReminderTime(hour, minute)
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

    suspend fun resyncAfterSystemChange() {
        reminders.invalidateSchedules()
        syncAfterMutation()
    }

    suspend fun syncAfterMutation() {
        val now = timeSource.now()
        val zone = timeSource.zoneId()
        val settings = preferences.getSettings()
        val active = sessionDao.getActiveSession()
        val referenceInstant = active?.session?.startedAt ?: now
        val todaySessions = sessionDao.getSessionsEndingAfter(startOfLocalDay(referenceInstant, zone))
        val progress = WearEngine.computeActiveProgress(
            activeSession = active,
            allSessions = todaySessions,
            goalHours = settings.goalHours,
            now = now,
            zone = zone,
        )
        reminders.syncSchedules(progress, settings)
        surfaceSync.requestRefresh()
    }

    suspend fun currentProgressSnapshot(): ActiveWearProgress {
        val now = timeSource.now()
        val zone = timeSource.zoneId()
        val settings = preferences.getSettings()
        val active = sessionDao.getActiveSession()
        val referenceInstant = active?.session?.startedAt ?: now
        return WearEngine.computeActiveProgress(
            activeSession = active,
            allSessions = sessionDao.getSessionsEndingAfter(startOfLocalDay(referenceInstant, zone)),
            goalHours = settings.goalHours,
            now = now,
            zone = zone,
        )
    }

    private fun startOfLocalDay(now: Instant, zone: ZoneId): Instant = now.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()

    companion object {
        const val MIN_ABSTINENCE_DAYS = 1
        const val MAX_ABSTINENCE_DAYS = 30
    }
}
