package com.diabb.precioustracker.core.domain

import com.diabb.precioustracker.core.data.SessionState
import com.diabb.precioustracker.core.data.SessionWithSegments
import com.diabb.precioustracker.core.data.WearSegmentEntity
import com.diabb.precioustracker.core.data.WearSessionEntity
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class SessionRemovalMutation(val updatedSession: WearSessionEntity, val replacementSegments: List<WearSegmentEntity>)

data class WearTimeRemovalPlan(val sessionIdsToDelete: List<Long>, val sessionsToUpdate: List<SessionRemovalMutation>, val activeSessionDeleted: Boolean) {
    val hasChanges: Boolean
        get() = sessionIdsToDelete.isNotEmpty() || sessionsToUpdate.isNotEmpty()
}

object WearEngine {
    const val MILLIS_PER_HOUR = 3_600_000L
    const val OVERTIME_THRESHOLD_HOURS = 24L
    const val SPERM_CYCLE_DAYS = 90L
    const val SPERM_CONTRACEPTIVE_THRESHOLD = 1.0
    const val SPERM_NORMAL_THRESHOLD = 15.0
    private const val CHART_DAYS = 7

    fun computeActiveProgress(
        activeSession: SessionWithSegments?,
        allSessions: List<SessionWithSegments>,
        goalHours: Int,
        now: Instant,
        zone: ZoneId,
    ): ActiveWearProgress {
        val goalMillis = goalHours.coerceAtLeast(1) * MILLIS_PER_HOUR
        val referenceDate = (activeSession?.session?.startedAt ?: now).atZone(zone).toLocalDate()
        val sessionsForCalculation = if (activeSession != null && allSessions.none { it.session.id == activeSession.session.id }) {
            allSessions + activeSession
        } else {
            allSessions
        }
        val wornMillis = sumMillisForStartDate(sessionsForCalculation, referenceDate, now, zone)
        val progress = (wornMillis.toFloat() / goalMillis).coerceIn(0f, 1f)
        val isGoalReached = wornMillis >= goalMillis

        if (activeSession == null) {
            return ActiveWearProgress(
                status = WearStatus.IDLE,
                wornMillis = wornMillis,
                goalHours = goalHours,
                progress = progress,
                isGoalReached = isGoalReached,
            )
        }

        val status = when (activeSession.session.state) {
            SessionState.ACTIVE -> WearStatus.WEARING
            SessionState.PAUSED -> WearStatus.PAUSED
            SessionState.COMPLETED -> WearStatus.IDLE
        }

        val continuousSince = activeSession.segments
            .filter { it.endedAt == null }
            .maxOfOrNull { it.startedAt }
            ?: activeSession.session.startedAt
        val elapsedContinuousWear = (now.toEpochMilli() - continuousSince.toEpochMilli()).coerceAtLeast(0L)
        val isOvertime24h = status == WearStatus.WEARING && elapsedContinuousWear > OVERTIME_THRESHOLD_HOURS * MILLIS_PER_HOUR
        val estimatedGoalEnd = if (status == WearStatus.WEARING && !isGoalReached) {
            now.plusMillis((goalMillis - wornMillis).coerceAtLeast(0L))
        } else {
            null
        }
        val pausedSince = if (status == WearStatus.PAUSED) {
            activeSession.segments.mapNotNull { it.endedAt }.maxOrNull() ?: activeSession.session.startedAt
        } else {
            null
        }

        return ActiveWearProgress(
            status = status,
            wornMillis = wornMillis,
            goalHours = goalHours,
            progress = progress,
            isGoalReached = isGoalReached,
            isOvertime24h = isOvertime24h,
            estimatedGoalEnd = estimatedGoalEnd,
            pausedSince = pausedSince,
            activeSessionId = activeSession.session.id,
            continuousSince = if (status == WearStatus.WEARING) continuousSince else null,
        )
    }

    fun computeDailySummaries(sessions: List<SessionWithSegments>, goalHours: Int, now: Instant, zone: ZoneId): ImmutableList<DaySummary> {
        val goalMillis = goalHours.coerceAtLeast(1) * MILLIS_PER_HOUR
        val buckets = linkedMapOf<LocalDate, MutableMap<Long, MutableList<SegmentSummary>>>()
        val manualFlags = mutableMapOf<Long, Boolean>()

        for (entry in sessions) {
            manualFlags[entry.session.id] = entry.session.isManual
            val date = entry.session.startedAt.atZone(zone).toLocalDate()
            for (seg in entry.segments) {
                val segStart = seg.startedAt
                val segEnd = (seg.endedAt ?: now).coerceAtLeast(segStart)
                if (segEnd == segStart && seg.endedAt != null) continue
                val sessionMap = buckets.getOrPut(date) { linkedMapOf() }
                val list = sessionMap.getOrPut(entry.session.id) { mutableListOf() }
                list.add(
                    SegmentSummary(
                        startedAt = segStart,
                        endedAt = seg.endedAt,
                    ),
                )
            }
        }

        return buckets.entries
            .sortedByDescending { it.key }
            .map { (date, sessionMap) ->
                val sessionSummaries = sessionMap.entries.map { (sessionId, segs) ->
                    val ordered = segs.sortedBy { it.startedAt }
                    val total = ordered.sumOf { s ->
                        ((s.endedAt ?: now).toEpochMilli() - s.startedAt.toEpochMilli()).coerceAtLeast(0L)
                    }
                    SessionSummary(
                        sessionId = sessionId,
                        totalMillis = total,
                        isManual = manualFlags[sessionId] ?: false,
                        segments = ordered.toImmutableList(),
                    )
                }.sortedByDescending { it.segments.firstOrNull()?.startedAt ?: Instant.EPOCH }

                val dayTotal = sessionSummaries.sumOf { it.totalMillis }
                DaySummary(
                    date = date,
                    totalMillis = dayTotal,
                    goalReached = dayTotal >= goalMillis,
                    sessions = sessionSummaries.toImmutableList(),
                )
            }
            .toImmutableList()
    }

    fun computeStreak(dailySummaries: List<DaySummary>, today: LocalDate): Int {
        val metDates = dailySummaries.asSequence()
            .filter { it.goalReached }
            .map { it.date }
            .toHashSet()
        var cursor = if (today in metDates) today else today.minusDays(1)
        var streak = 0
        while (cursor in metDates) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun computeLast7Days(dailySummaries: List<DaySummary>, goalHours: Int, today: LocalDate): ImmutableList<DayBarPoint> {
        val goalMillis = (goalHours.coerceAtLeast(1) * MILLIS_PER_HOUR).toFloat()
        val byDate = dailySummaries.associateBy { it.date }
        return (CHART_DAYS - 1 downTo 0).map { daysAgo ->
            val date = today.minusDays(daysAgo.toLong())
            val summary = byDate[date]
            val millis = summary?.totalMillis ?: 0L
            DayBarPoint(
                date = date,
                progress = (millis / goalMillis).coerceIn(0f, 1f),
                goalReached = summary?.goalReached ?: false,
                isToday = daysAgo == 0,
            )
        }.toImmutableList()
    }

    fun hasOverlap(start: Instant, end: Instant, existingSessions: List<SessionWithSegments>, now: Instant): Boolean = existingSessions.any { entry ->
        entry.segments.any { seg ->
            val segEnd = (seg.endedAt ?: now).coerceAtLeast(seg.startedAt)
            start < segEnd && end > seg.startedAt
        }
    }

    fun computeOverlapMillis(segments: List<SegmentSummary>, rangeStart: Instant, rangeEnd: Instant, now: Instant): Long {
        if (!rangeEnd.isAfter(rangeStart)) return 0L
        return segments.sumOf { seg ->
            val segEnd = (seg.endedAt ?: now).coerceAtLeast(seg.startedAt)
            val overlapStart = maxOf(rangeStart, seg.startedAt)
            val overlapEnd = minOf(rangeEnd, segEnd)
            (overlapEnd.toEpochMilli() - overlapStart.toEpochMilli()).coerceAtLeast(0L)
        }
    }

    fun planWearTimeRemoval(sessions: List<SessionWithSegments>, removeStart: Instant, removeEnd: Instant, now: Instant): WearTimeRemovalPlan {
        if (!removeEnd.isAfter(removeStart)) {
            return WearTimeRemovalPlan(emptyList(), emptyList(), activeSessionDeleted = false)
        }
        val toDelete = mutableListOf<Long>()
        val toUpdate = mutableListOf<SessionRemovalMutation>()
        var activeSessionDeleted = false

        for (entry in sessions) {
            val (changed, remaining) = subtractIntervalFromSegments(
                sessionId = entry.session.id,
                segments = entry.segments,
                removeStart = removeStart,
                removeEnd = removeEnd,
                now = now,
            )
            if (!changed) continue

            if (remaining.isEmpty()) {
                toDelete.add(entry.session.id)
                if (entry.session.state != SessionState.COMPLETED) {
                    activeSessionDeleted = true
                }
            } else {
                toUpdate.add(buildSessionRemovalMutation(entry.session, remaining))
            }
        }

        return WearTimeRemovalPlan(
            sessionIdsToDelete = toDelete,
            sessionsToUpdate = toUpdate,
            activeSessionDeleted = activeSessionDeleted,
        )
    }

    private fun subtractIntervalFromSegments(
        sessionId: Long,
        segments: List<WearSegmentEntity>,
        removeStart: Instant,
        removeEnd: Instant,
        now: Instant,
    ): Pair<Boolean, List<WearSegmentEntity>> {
        var changed = false
        val remaining = mutableListOf<WearSegmentEntity>()
        for (seg in segments.sortedBy { it.startedAt }) {
            val segStart = seg.startedAt
            val segEnd = (seg.endedAt ?: now).coerceAtLeast(segStart)
            if (removeEnd <= segStart || removeStart >= segEnd) {
                remaining.add(WearSegmentEntity(sessionId = sessionId, startedAt = segStart, endedAt = seg.endedAt))
            } else {
                changed = true
                if (removeStart.isAfter(segStart)) {
                    remaining.add(WearSegmentEntity(sessionId = sessionId, startedAt = segStart, endedAt = removeStart))
                }
                if (removeEnd.isBefore(segEnd)) {
                    remaining.add(WearSegmentEntity(sessionId = sessionId, startedAt = removeEnd, endedAt = seg.endedAt))
                }
            }
        }
        return changed to remaining
    }

    // Trimming an ACTIVE session up to `now` closes its open segment; keep the earlier segments and
    // transition to PAUSED so the user can resume instead of losing the session.
    private fun buildSessionRemovalMutation(session: WearSessionEntity, remaining: List<WearSegmentEntity>): SessionRemovalMutation {
        val hasOpenSegment = remaining.any { it.endedAt == null }
        val newState = when (session.state) {
            SessionState.COMPLETED -> SessionState.COMPLETED
            SessionState.PAUSED -> SessionState.PAUSED
            SessionState.ACTIVE -> if (hasOpenSegment) SessionState.ACTIVE else SessionState.PAUSED
        }
        val newStartedAt = remaining.first().startedAt
        val newEndedAt = if (newState == SessionState.COMPLETED) remaining.last().endedAt else null
        return SessionRemovalMutation(
            updatedSession = session.copy(
                startedAt = newStartedAt,
                endedAt = newEndedAt,
                state = newState,
            ),
            replacementSegments = remaining,
        )
    }

    fun computeNextTestDate(tests: List<SpermTest>, override: Instant?): Instant? {
        if (override != null) return override
        val latest = tests.maxByOrNull { it.date } ?: return null
        return latest.date.plus(SPERM_CYCLE_DAYS, ChronoUnit.DAYS)
    }

    fun classifyConcentration(concentrationMillionPerMl: Double?): SpermConcentrationLevel? = when {
        concentrationMillionPerMl == null -> null
        concentrationMillionPerMl < SPERM_CONTRACEPTIVE_THRESHOLD -> SpermConcentrationLevel.CONTRACEPTIVE
        concentrationMillionPerMl <= SPERM_NORMAL_THRESHOLD -> SpermConcentrationLevel.INTERMEDIATE
        else -> SpermConcentrationLevel.NORMAL
    }

    fun daysUntil(target: Instant?, now: Instant, zone: ZoneId): Long? {
        if (target == null) return null
        val today = now.atZone(zone).toLocalDate()
        val targetDate = target.atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(today, targetDate)
    }

    private fun sumMillisForStartDate(sessions: List<SessionWithSegments>, startDate: LocalDate, now: Instant, zone: ZoneId): Long = sessions.sumOf { entry ->
        if (entry.session.startedAt.atZone(zone).toLocalDate() != startDate) {
            0L
        } else {
            entry.segments.sumOf { seg ->
                val segEnd = (seg.endedAt ?: now).coerceAtLeast(seg.startedAt)
                (segEnd.toEpochMilli() - seg.startedAt.toEpochMilli()).coerceAtLeast(0L)
            }
        }
    }
}
