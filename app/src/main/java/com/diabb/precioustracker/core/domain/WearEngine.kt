package com.diabb.precioustracker.core.domain

import com.diabb.precioustracker.core.data.SessionState
import com.diabb.precioustracker.core.data.SessionWithSegments
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object WearEngine {
    const val MILLIS_PER_HOUR = 3_600_000L
    const val OVERTIME_THRESHOLD_HOURS = 24L
    const val SPERM_CYCLE_DAYS = 90L
    private const val CHART_DAYS = 7

    fun computeActiveProgress(
        activeSession: SessionWithSegments?,
        allSessions: List<SessionWithSegments>,
        goalHours: Int,
        now: Instant,
        zone: ZoneId,
    ): ActiveWearProgress {
        val goalMillis = goalHours.coerceAtLeast(1) * MILLIS_PER_HOUR
        if (activeSession == null) {
            val today = now.atZone(zone).toLocalDate()
            val todayMillis = sumMillisOnDate(allSessions, today, now, zone)
            val progress = (todayMillis.toFloat() / goalMillis).coerceIn(0f, 1f)
            return ActiveWearProgress(
                status = WearStatus.IDLE,
                wornMillis = todayMillis,
                goalHours = goalHours,
                progress = progress,
                isGoalReached = todayMillis >= goalMillis,
            )
        }

        val status = when (activeSession.session.state) {
            SessionState.ACTIVE -> WearStatus.WEARING
            SessionState.PAUSED -> WearStatus.PAUSED
            SessionState.COMPLETED -> WearStatus.IDLE
        }

        val activeMillis = activeSession.segments.sumOf { seg ->
            val end = (seg.endedAt ?: now).coerceAtLeast(seg.startedAt)
            end.toEpochMilli() - seg.startedAt.toEpochMilli()
        }
        val activeStartDate = activeSession.session.startedAt.atZone(zone).toLocalDate()
        val otherCompletedSameDay = allSessions
            .filter { it.session.id != activeSession.session.id && it.session.state == SessionState.COMPLETED }
            .let { sumMillisOnDate(it, activeStartDate, now, zone) }

        val wornMillis = activeMillis + otherCompletedSameDay
        val progress = (wornMillis.toFloat() / goalMillis).coerceIn(0f, 1f)
        val isGoalReached = wornMillis >= goalMillis
        val elapsedSinceStart = (now.toEpochMilli() - activeSession.session.startedAt.toEpochMilli()).coerceAtLeast(0L)
        val isOvertime24h = status == WearStatus.WEARING && elapsedSinceStart > OVERTIME_THRESHOLD_HOURS * MILLIS_PER_HOUR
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
        )
    }

    fun computeDailySummaries(
        sessions: List<SessionWithSegments>,
        goalHours: Int,
        now: Instant,
        zone: ZoneId,
    ): ImmutableList<DaySummary> {
        val goalMillis = goalHours.coerceAtLeast(1) * MILLIS_PER_HOUR
        val buckets = linkedMapOf<LocalDate, MutableMap<Long, MutableList<SegmentSummary>>>()
        val manualFlags = mutableMapOf<Long, Boolean>()

        for (entry in sessions) {
            manualFlags[entry.session.id] = entry.session.isManual
            for (seg in entry.segments) {
                val segStart = seg.startedAt
                val segEnd = (seg.endedAt ?: now).coerceAtLeast(segStart)
                if (segEnd == segStart && seg.endedAt != null) continue
                splitAcrossDays(segStart, segEnd, zone).forEach { (date, clippedStart, clippedEnd) ->
                    val isOpenTail = seg.endedAt == null && clippedEnd == segEnd
                    val sessionMap = buckets.getOrPut(date) { linkedMapOf() }
                    val list = sessionMap.getOrPut(entry.session.id) { mutableListOf() }
                    list.add(
                        SegmentSummary(
                            startedAt = clippedStart,
                            endedAt = if (isOpenTail) null else clippedEnd,
                        ),
                    )
                }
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

    fun computeStreak(
        dailySummaries: List<DaySummary>,
        today: LocalDate,
    ): Int {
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

    fun computeLast7Days(
        dailySummaries: List<DaySummary>,
        goalHours: Int,
        today: LocalDate,
    ): ImmutableList<DayBarPoint> {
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

    fun hasOverlap(
        start: Instant,
        end: Instant,
        existingSessions: List<SessionWithSegments>,
        now: Instant,
    ): Boolean = existingSessions.any { entry ->
        entry.segments.any { seg ->
            val segEnd = (seg.endedAt ?: now).coerceAtLeast(seg.startedAt)
            start < segEnd && end > seg.startedAt
        }
    }

    fun computeNextTestDate(
        tests: List<SpermTest>,
        override: Instant?,
    ): Instant? {
        if (override != null) return override
        val latest = tests.maxByOrNull { it.date } ?: return null
        return latest.date.plus(SPERM_CYCLE_DAYS, ChronoUnit.DAYS)
    }

    fun daysUntil(target: Instant?, now: Instant, zone: ZoneId): Long? {
        if (target == null) return null
        val today = now.atZone(zone).toLocalDate()
        val targetDate = target.atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(today, targetDate)
    }

    private fun sumMillisOnDate(
        sessions: List<SessionWithSegments>,
        date: LocalDate,
        now: Instant,
        zone: ZoneId,
    ): Long {
        val dayStart = date.atStartOfDay(zone).toInstant()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
        return sessions.sumOf { entry ->
            entry.segments.sumOf { seg ->
                val segEnd = (seg.endedAt ?: now).coerceAtLeast(seg.startedAt)
                val overlapStart = maxOf(seg.startedAt, dayStart)
                val overlapEnd = minOf(segEnd, dayEnd)
                if (overlapEnd > overlapStart) {
                    overlapEnd.toEpochMilli() - overlapStart.toEpochMilli()
                } else {
                    0L
                }
            }
        }
    }

    private data class DaySlice(
        val date: LocalDate,
        val start: Instant,
        val end: Instant,
    )

    private fun splitAcrossDays(
        start: Instant,
        end: Instant,
        zone: ZoneId,
    ): List<DaySlice> {
        val slices = mutableListOf<DaySlice>()
        var cursor = start
        var date = start.atZone(zone).toLocalDate()
        while (cursor < end || slices.isEmpty()) {
            val nextMidnight = date.plusDays(1).atStartOfDay(zone).toInstant()
            val sliceEnd = if (end < nextMidnight) end else nextMidnight
            slices.add(DaySlice(date = date, start = cursor, end = sliceEnd))
            if (sliceEnd >= end) break
            cursor = sliceEnd
            date = date.plusDays(1)
        }
        return slices
    }
}
