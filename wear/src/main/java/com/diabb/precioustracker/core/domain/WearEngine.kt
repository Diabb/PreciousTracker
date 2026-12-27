package com.diabb.precioustracker.core.domain

import com.diabb.precioustracker.core.data.SessionState
import com.diabb.precioustracker.core.data.SessionWithSegments
import com.diabb.precioustracker.core.data.WearSegmentEntity
import com.diabb.precioustracker.core.data.WearSessionEntity
import com.diabb.precioustracker.shared.domain.ContraceptionPhase
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.SnapshotAnalytics
import com.diabb.precioustracker.shared.domain.SnapshotConcentrationLevel
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.domain.WearTimeRemoval
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class SessionRemovalMutation(val updatedSession: WearSessionEntity, val replacementSegments: List<WearSegmentEntity>)

data class WearTimeRemovalPlan(val sessionIdsToDelete: List<Long>, val sessionsToUpdate: List<SessionRemovalMutation>, val activeSessionDeleted: Boolean) {
    val hasChanges: Boolean
        get() = sessionIdsToDelete.isNotEmpty() || sessionsToUpdate.isNotEmpty()
}

object WearEngine {
    const val MILLIS_PER_HOUR = DomainConstants.MILLIS_PER_HOUR
    const val OVERTIME_THRESHOLD_HOURS = DomainConstants.OVERTIME_THRESHOLD_HOURS
    const val SPERM_CYCLE_DAYS = DomainConstants.SPERM_CYCLE_DAYS
    const val SPERM_CONTRACEPTIVE_THRESHOLD = DomainConstants.SPERM_CONTRACEPTIVE_THRESHOLD
    const val SPERM_NORMAL_THRESHOLD = DomainConstants.SPERM_NORMAL_THRESHOLD
    private const val CHART_DAYS = 7

    fun computeActiveProgress(
        activeSession: SessionWithSegments?,
        allSessions: List<SessionWithSegments>,
        goalHours: Int,
        now: Instant,
        zone: ZoneId,
    ): ActiveWearProgress {
        val snapshotSessions = buildList {
            if (activeSession != null) {
                add(activeSession.toSnapshotSession())
                allSessions.forEach { entry ->
                    if (entry.session.id != activeSession.session.id) {
                        add(entry.toSnapshotSession())
                    }
                }
            } else {
                // activeSessionFlow and todaySessionsFlow can emit one frame out of sync on finish;
                // coerce rows to COMPLETED so status stays IDLE without dropping that session's wornMillis.
                allSessions.forEach { entry ->
                    add(entry.toSnapshotSession().copy(state = SnapshotSessionState.COMPLETED))
                }
            }
        }
        val snapshot = CompanionSnapshot(
            revisionEpochMs = now.toEpochMilli(),
            settings = SnapshotSettings(goalHours = goalHours),
            sessions = snapshotSessions,
            spermTests = emptyList(),
        )
        val result = SnapshotAnalytics.computeActiveProgress(snapshot, now, zone)
        return ActiveWearProgress(
            status = result.status.toWearStatus(),
            wornMillis = result.wornMillis,
            goalHours = result.goalHours,
            progress = result.progress,
            isGoalReached = result.isGoalReached,
            isOvertime24h = result.isOvertime24h,
            estimatedGoalEnd = result.estimatedGoalEnd,
            pausedSince = result.pausedSince,
            activeSessionId = result.activeSessionId,
            continuousSince = result.continuousSince,
        )
    }

    fun computeDailySummaries(sessions: List<SessionWithSegments>, goalHours: Int, now: Instant, zone: ZoneId): ImmutableList<DaySummary> {
        val snapshot = CompanionSnapshot(
            revisionEpochMs = now.toEpochMilli(),
            settings = SnapshotSettings(goalHours = goalHours),
            sessions = sessions.map { it.toSnapshotSession() },
            spermTests = emptyList(),
        )
        return SnapshotAnalytics.computeDailySummaries(snapshot, now, zone)
            .map { day ->
                DaySummary(
                    date = day.date,
                    totalMillis = day.totalMillis,
                    goalReached = day.goalReached,
                    sessions = day.sessions.map { session ->
                        SessionSummary(
                            sessionId = session.sessionId,
                            totalMillis = session.totalMillis,
                            isManual = session.isManual,
                            segments = session.segments.map { seg ->
                                SegmentSummary(startedAt = seg.startedAt, endedAt = seg.endedAt)
                            }.toImmutableList(),
                        )
                    }.toImmutableList(),
                )
            }.toImmutableList()
    }

    fun computeStreak(dailySummaries: List<DaySummary>, today: LocalDate): Int =
        SnapshotAnalytics.computeStreak(dailySummaries.map { it.toSnapshotDaySummary() }, today)

    fun computeLast7Days(dailySummaries: List<DaySummary>, goalHours: Int, today: LocalDate): ImmutableList<DayBarPoint> = SnapshotAnalytics.computeDayBars(
        dailySummaries = dailySummaries.map { it.toSnapshotDaySummary() },
        goalHours = goalHours,
        today = today,
        days = CHART_DAYS,
    ).map { bar ->
        DayBarPoint(
            date = bar.date,
            progress = bar.progress,
            goalReached = bar.goalReached,
            isToday = bar.isToday,
            rawRatio = bar.rawRatio,
        )
    }.toImmutableList()

    fun hasOverlap(start: Instant, end: Instant, existingSessions: List<SessionWithSegments>, now: Instant): Boolean = SnapshotAnalytics.hasOverlap(
        startEpochMs = start.toEpochMilli(),
        endEpochMs = end.toEpochMilli(),
        sessions = existingSessions.map { it.toSnapshotSession() },
        nowEpochMs = now.toEpochMilli(),
    )

    fun computeOverlapMillis(segments: List<SegmentSummary>, rangeStart: Instant, rangeEnd: Instant, now: Instant): Long = WearTimeRemoval.computeOverlapMillis(
        segments = segments.map { SnapshotSegment(it.startedAt.toEpochMilli(), it.endedAt?.toEpochMilli()) },
        rangeStartMs = rangeStart.toEpochMilli(),
        rangeEndMs = rangeEnd.toEpochMilli(),
        nowMs = now.toEpochMilli(),
    )

    fun planWearTimeRemoval(sessions: List<SessionWithSegments>, removeStart: Instant, removeEnd: Instant, now: Instant): WearTimeRemovalPlan {
        val sessionsById = sessions.associate { it.session.id to it.session }
        val plan = WearTimeRemoval.planWearTimeRemoval(
            sessions = sessions.map { it.toSnapshotSession() },
            removeStartMs = removeStart.toEpochMilli(),
            removeEndMs = removeEnd.toEpochMilli(),
            nowMs = now.toEpochMilli(),
        )
        return WearTimeRemovalPlan(
            sessionIdsToDelete = plan.sessionIdsToDelete,
            sessionsToUpdate = plan.sessionsToUpdate.mapNotNull { mutation ->
                val original = sessionsById[mutation.updatedSession.id] ?: return@mapNotNull null
                val updatedState = when (mutation.updatedSession.state) {
                    SnapshotSessionState.ACTIVE -> SessionState.ACTIVE
                    SnapshotSessionState.PAUSED -> SessionState.PAUSED
                    SnapshotSessionState.COMPLETED -> SessionState.COMPLETED
                }
                val updatedSession = original.copy(
                    startedAt = Instant.ofEpochMilli(mutation.updatedSession.startedAtEpochMs),
                    endedAt = mutation.updatedSession.endedAtEpochMs?.let(Instant::ofEpochMilli),
                    state = updatedState,
                )
                val replacementSegments = mutation.replacementSegments.map { seg ->
                    WearSegmentEntity(
                        sessionId = original.id,
                        startedAt = Instant.ofEpochMilli(seg.startedAtEpochMs),
                        endedAt = seg.endedAtEpochMs?.let(Instant::ofEpochMilli),
                    )
                }
                SessionRemovalMutation(updatedSession = updatedSession, replacementSegments = replacementSegments)
            },
            activeSessionDeleted = plan.activeSessionDeleted,
        )
    }

    fun computeNextTestDate(tests: List<SpermTest>, override: Instant?): Instant? = SnapshotAnalytics.computeNextTestDate(
        tests = tests.map { it.toSnapshotSpermTest() },
        overrideEpochMs = override?.toEpochMilli(),
    )

    fun classifyConcentration(concentrationMillionPerMl: Double?): SpermConcentrationLevel? =
        SnapshotAnalytics.classifyConcentration(concentrationMillionPerMl)?.toWearLevel()

    fun computeContraceptionPhase(tests: List<SpermTest>): ContraceptionPhase =
        SnapshotAnalytics.computeContraceptionPhase(tests.map { it.toSnapshotSpermTest() })

    fun daysUntil(target: Instant?, now: Instant, zone: ZoneId): Long? = SnapshotAnalytics.daysUntil(target, now, zone)

    private fun SessionWithSegments.toSnapshotSession(): SnapshotSession = SnapshotSession(
        id = session.id,
        startedAtEpochMs = session.startedAt.toEpochMilli(),
        endedAtEpochMs = session.endedAt?.toEpochMilli(),
        state = when (session.state) {
            SessionState.ACTIVE -> SnapshotSessionState.ACTIVE
            SessionState.PAUSED -> SnapshotSessionState.PAUSED
            SessionState.COMPLETED -> SnapshotSessionState.COMPLETED
        },
        isManual = session.isManual,
        segments = segments.map { seg ->
            SnapshotSegment(
                startedAtEpochMs = seg.startedAt.toEpochMilli(),
                endedAtEpochMs = seg.endedAt?.toEpochMilli(),
            )
        },
    )

    private fun SpermTest.toSnapshotSpermTest(): SnapshotSpermTest = SnapshotSpermTest(
        id = id,
        dateEpochMs = date.toEpochMilli(),
        concentrationMillionPerMl = concentrationMillionPerMl,
        mobilityPercent = mobilityPercent,
        abstinenceDays = abstinenceDays,
        note = note,
    )

    private fun DaySummary.toSnapshotDaySummary(): SnapshotDaySummary = SnapshotDaySummary(
        date = date,
        totalMillis = totalMillis,
        goalReached = goalReached,
    )

    private fun SnapshotWearStatus.toWearStatus(): WearStatus = when (this) {
        SnapshotWearStatus.IDLE -> WearStatus.IDLE
        SnapshotWearStatus.WEARING -> WearStatus.WEARING
        SnapshotWearStatus.PAUSED -> WearStatus.PAUSED
    }

    private fun SnapshotConcentrationLevel.toWearLevel(): SpermConcentrationLevel = when (this) {
        SnapshotConcentrationLevel.CONTRACEPTIVE -> SpermConcentrationLevel.CONTRACEPTIVE
        SnapshotConcentrationLevel.INTERMEDIATE -> SpermConcentrationLevel.INTERMEDIATE
        SnapshotConcentrationLevel.NORMAL -> SpermConcentrationLevel.NORMAL
    }
}
