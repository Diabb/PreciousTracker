package com.diabb.precioustracker.core.domain

import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.data.SessionState
import com.diabb.precioustracker.core.data.SessionWithSegments
import com.diabb.precioustracker.core.data.SpermTestDao
import com.diabb.precioustracker.core.data.SpermTestEntity
import com.diabb.precioustracker.core.data.WearSessionDao
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import com.diabb.precioustracker.shared.protocol.WearProtocol
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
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
    private val companionSync: CompanionSync,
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

    fun hasSessionsBeforeFlow(before: Instant): Flow<Boolean> = sessionDao.observeHasSessionsBefore(before)

    fun sessionsOverlappingFlow(start: Instant, end: Instant): Flow<List<SessionWithSegments>> = sessionDao.observeSessionsOverlapping(start, end)

    suspend fun start() = withContext(NonCancellable) {
        sessionDao.startNewSession(timeSource.now())
        syncAfterMutation()
    }

    suspend fun pause() = withContext(NonCancellable) {
        if (sessionDao.pauseActiveSession(timeSource.now())) {
            syncAfterMutation()
        }
    }

    suspend fun resume() = withContext(NonCancellable) {
        if (sessionDao.resumePausedSession(timeSource.now())) {
            syncAfterMutation()
        }
    }

    suspend fun resumeAt(start: Instant): Boolean = withContext(NonCancellable) {
        val resumed = sessionDao.resumePausedSession(now = timeSource.now(), requestedStart = start)
        if (resumed) {
            syncAfterMutation()
        }
        resumed
    }

    suspend fun finish() = withContext(NonCancellable) {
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
                withContext(NonCancellable) {
                    sessionDao.insertCompletedSession(startedAt = start, endedAt = end, isManual = true)
                    syncAfterMutation()
                }
                ManualSessionResult.Success
            }
        }
        return result
    }

    suspend fun removeWearTime(start: Instant, end: Instant, targetDate: LocalDate? = null): RemoveWearTimeResult {
        val now = timeSource.now()
        val result = when {
            !end.isAfter(start) -> RemoveWearTimeResult.InvalidRange
            end.isAfter(now) -> RemoveWearTimeResult.FutureEnd
            else -> applyRemovalForRange(start = start, end = end, now = now, targetDate = targetDate)
        }
        return result
    }

    suspend fun hasOverlappingWear(start: Instant, end: Instant, targetDate: LocalDate? = null): Boolean {
        if (!end.isAfter(start)) return false
        val now = timeSource.now()
        val zone = timeSource.zoneId()
        val overlapping = sessionDao.getSessionsOverlapping(start, end)
        val candidates = if (targetDate == null) {
            overlapping
        } else {
            overlapping.filter { it.session.startedAt.atZone(zone).toLocalDate() == targetDate }
        }
        return WearEngine.hasOverlap(start = start, end = end, existingSessions = candidates, now = now)
    }

    private suspend fun applyRemovalForRange(start: Instant, end: Instant, now: Instant, targetDate: LocalDate?): RemoveWearTimeResult {
        val zone = timeSource.zoneId()
        val overlapping = sessionDao.getSessionsOverlapping(start, end)
        val candidates = if (targetDate == null) {
            overlapping
        } else {
            overlapping.filter { it.session.startedAt.atZone(zone).toLocalDate() == targetDate }
        }
        val plan = WearEngine.planWearTimeRemoval(
            sessions = candidates,
            removeStart = start,
            removeEnd = end,
            now = now,
        )
        if (!plan.hasChanges) return RemoveWearTimeResult.NoOverlap

        withContext(NonCancellable) {
            sessionDao.applyWearTimeRemoval(
                sessionIdsToDelete = plan.sessionIdsToDelete,
                sessionsToUpdate = plan.sessionsToUpdate.map { it.updatedSession to it.replacementSegments },
            )
            if (plan.activeSessionDeleted) {
                reminders.dismissActiveAlerts()
            }
            syncAfterMutation()
        }
        return RemoveWearTimeResult.Success
    }

    suspend fun deleteSession(sessionId: Long) = withContext(NonCancellable) {
        val wasActive = sessionDao.getActiveSession()?.session?.id == sessionId
        sessionDao.deleteSession(sessionId)
        if (wasActive) {
            reminders.dismissActiveAlerts()
        }
        syncAfterMutation()
    }

    suspend fun addSpermTest(date: Instant, concentrationMillionPerMl: Double?, mobilityPercent: Int?, abstinenceDays: Int? = null, note: String = "") =
        withContext(NonCancellable) {
            spermTestDao.insert(
                SpermTestEntity(
                    date = date,
                    concentrationMillionPerMl = concentrationMillionPerMl,
                    mobilityPercent = mobilityPercent,
                    abstinenceDays = abstinenceDays?.coerceIn(MIN_ABSTINENCE_DAYS, MAX_ABSTINENCE_DAYS),
                    note = note,
                ),
            )
            companionSync.notifyStateChanged()
        }

    suspend fun updateSpermTest(
        id: Long,
        date: Instant,
        concentrationMillionPerMl: Double?,
        mobilityPercent: Int?,
        abstinenceDays: Int? = null,
        note: String = "",
    ): Boolean = withContext(NonCancellable) {
        val updated = spermTestDao.update(
            id = id,
            date = date,
            conc = concentrationMillionPerMl,
            mob = mobilityPercent,
            abst = abstinenceDays?.coerceIn(MIN_ABSTINENCE_DAYS, MAX_ABSTINENCE_DAYS),
            note = note,
        ) > 0
        if (updated) {
            companionSync.notifyStateChanged()
        }
        updated
    }

    suspend fun deleteSpermTest(id: Long) = withContext(NonCancellable) {
        spermTestDao.deleteById(id)
        companionSync.notifyStateChanged()
    }

    suspend fun setGoalHours(hours: Int) = withContext(NonCancellable) {
        preferences.setGoalHours(hours)
        syncAfterMutation()
    }

    suspend fun setGoalNotifEnabled(enabled: Boolean) = withContext(NonCancellable) {
        preferences.setGoalNotifEnabled(enabled)
        syncRemindersOnly()
        companionSync.notifyStateChanged()
    }

    suspend fun setPauseNotifEnabled(enabled: Boolean) = withContext(NonCancellable) {
        preferences.setPauseNotifEnabled(enabled)
        syncRemindersOnly()
        companionSync.notifyStateChanged()
    }

    suspend fun setMorningNotifEnabled(enabled: Boolean) = withContext(NonCancellable) {
        preferences.setMorningNotifEnabled(enabled)
        syncRemindersOnly()
        companionSync.notifyStateChanged()
    }

    suspend fun setMorningReminderTime(hour: Int, minute: Int) = withContext(NonCancellable) {
        preferences.setMorningReminderTime(hour, minute)
        syncRemindersOnly()
        companionSync.notifyStateChanged()
    }

    suspend fun setEveningNotifEnabled(enabled: Boolean) = withContext(NonCancellable) {
        preferences.setEveningNotifEnabled(enabled)
        syncRemindersOnly()
        companionSync.notifyStateChanged()
    }

    suspend fun setEveningReminderTime(hour: Int, minute: Int) = withContext(NonCancellable) {
        preferences.setEveningReminderTime(hour, minute)
        syncRemindersOnly()
        companionSync.notifyStateChanged()
    }

    suspend fun setNextTestOverride(date: Instant?) = withContext(NonCancellable) {
        preferences.setNextTestOverride(date)
        companionSync.notifyStateChanged()
    }

    suspend fun applySettings(settings: AppSettings) = withContext(NonCancellable) {
        preferences.applySettings(settings)
        syncAfterMutation()
    }

    suspend fun clearAll() = withContext(NonCancellable) {
        sessionDao.deleteAllSessions()
        spermTestDao.deleteAll()
        preferences.clearOverrides()
        reminders.cancelAll()
        reminders.dismissActiveAlerts()
        // Re-schedule recurring morning/evening reminders if still enabled in preferences.
        syncRemindersOnly()
        surfaceSync.requestRefresh()
        companionSync.notifyStateChanged()
    }

    suspend fun resyncAfterSystemChange() {
        reminders.invalidateSchedules()
        syncAfterMutation()
    }

    suspend fun resyncAfterDailyReminder() {
        reminders.invalidateSchedules()
        syncRemindersOnly(minDailyLeadSeconds = DAILY_RESCHEDULE_LEAD_SECONDS)
    }

    suspend fun syncAfterMutation() {
        syncRemindersOnly()
        surfaceSync.requestRefresh()
        companionSync.notifyStateChanged()
    }

    suspend fun hasOpenSession(): Boolean = sessionDao.getActiveSession() != null

    suspend fun buildCompanionSnapshot(): CompanionSnapshot {
        val settings = preferences.getSettings()
        val sessions = sessionDao.getAllSessions()
        val tests = spermTestDao.getAll()
        return CompanionSnapshot(
            protocolVersion = WearProtocol.PROTOCOL_VERSION,
            revisionEpochMs = timeSource.now().toEpochMilli(),
            settings = SnapshotSettings(
                goalHours = settings.goalHours,
                goalNotifEnabled = settings.goalNotifEnabled,
                pauseNotifEnabled = settings.pauseNotifEnabled,
                morningNotifEnabled = settings.morningNotifEnabled,
                morningHour = settings.morningHour,
                morningMinute = settings.morningMinute,
                eveningNotifEnabled = settings.eveningNotifEnabled,
                eveningHour = settings.eveningHour,
                eveningMinute = settings.eveningMinute,
                nextTestOverrideEpochMs = settings.nextTestOverride?.toEpochMilli(),
            ),
            sessions = sessions.map { entry ->
                SnapshotSession(
                    id = entry.session.id,
                    startedAtEpochMs = entry.session.startedAt.toEpochMilli(),
                    endedAtEpochMs = entry.session.endedAt?.toEpochMilli(),
                    state = when (entry.session.state) {
                        SessionState.ACTIVE -> SnapshotSessionState.ACTIVE
                        SessionState.PAUSED -> SnapshotSessionState.PAUSED
                        SessionState.COMPLETED -> SnapshotSessionState.COMPLETED
                    },
                    isManual = entry.session.isManual,
                    segments = entry.segments.map { seg ->
                        SnapshotSegment(
                            startedAtEpochMs = seg.startedAt.toEpochMilli(),
                            endedAtEpochMs = seg.endedAt?.toEpochMilli(),
                        )
                    },
                )
            },
            spermTests = tests.map { test ->
                SnapshotSpermTest(
                    id = test.id,
                    dateEpochMs = test.date.toEpochMilli(),
                    concentrationMillionPerMl = test.concentrationMillionPerMl,
                    mobilityPercent = test.mobilityPercent,
                    abstinenceDays = test.abstinenceDays,
                    note = test.note,
                )
            },
        )
    }

    suspend fun syncRemindersOnly(minDailyLeadSeconds: Long = 0L) {
        val settings = preferences.getSettings()
        val progress = computeSnapshot(settings)
        reminders.syncSchedules(progress, settings, minDailyLeadSeconds = minDailyLeadSeconds)
    }

    suspend fun currentProgressSnapshot(): ActiveWearProgress = computeSnapshot(preferences.getSettings())

    private suspend fun computeSnapshot(settings: AppSettings): ActiveWearProgress {
        val now = timeSource.now()
        val zone = timeSource.zoneId()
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
        const val MIN_ABSTINENCE_DAYS = DomainConstants.MIN_ABSTINENCE_DAYS
        const val MAX_ABSTINENCE_DAYS = DomainConstants.MAX_ABSTINENCE_DAYS
        internal const val DAILY_RESCHEDULE_LEAD_SECONDS = 120L
    }
}
