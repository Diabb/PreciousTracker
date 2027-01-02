package com.diabb.precioustracker.shared.domain

import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SessionConflict
import com.diabb.precioustracker.shared.protocol.SessionRange
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

enum class SnapshotWearStatus {
    IDLE,
    WEARING,
    PAUSED,
}

enum class ContraceptionPhase {
    INITIATION,
    PENDING_CONFIRMATION,
    CONFIRMED,
}

data class CatchUp48hInfo(val yesterdayWornMillis: Long, val combined48hMillis: Long, val target48hMillis: Long, val remainingTodayMillis: Long)

data class SnapshotActiveProgress(
    val status: SnapshotWearStatus = SnapshotWearStatus.IDLE,
    val wornMillis: Long = 0L,
    val goalHours: Int = 15,
    val progress: Float = 0f,
    val isGoalReached: Boolean = false,
    val isOvertime24h: Boolean = false,
    val estimatedGoalEnd: Instant? = null,
    val pausedSince: Instant? = null,
    val activeSessionId: Long? = null,
    val continuousSince: Instant? = null,
    val remainingPauseMillis: Long = 0L,
)

data class SnapshotSegmentSummary(val startedAt: Instant, val endedAt: Instant?)

data class SnapshotSessionSummary(val sessionId: Long, val totalMillis: Long, val isManual: Boolean, val segments: List<SnapshotSegmentSummary> = emptyList())

data class SnapshotDaySummary(val date: LocalDate, val totalMillis: Long, val goalReached: Boolean, val sessions: List<SnapshotSessionSummary> = emptyList())

data class SnapshotDayBarPoint(val date: LocalDate, val progress: Float, val goalReached: Boolean, val isToday: Boolean, val rawRatio: Float = progress)

enum class SnapshotConcentrationLevel {
    CONTRACEPTIVE,
    INTERMEDIATE,
    NORMAL,
}

data class HistoryWindowStats(
    val streakDays: Int,
    val averageDailyMillis: Long,
    val goalMetDays: Int,
    val totalDays: Int,
    val bestStreakDays: Int = 0,
    val totalWornMillis: Long = 0L,
    val activeDays: Int = 0,
    val averageActiveDayMillis: Long = 0L,
    val successRatePercent: Int = 0,
    val evaluatedDays: Int = activeDays,
    val bestDayMillis: Long = 0L,
    val bestDayEpochDay: Long? = null,
    val allTimeTotalMillis: Long = 0L,
    val allTimeDaysCount: Int = 0,
    val averageDeltaMillis: Long = 0L,
)

object SnapshotAnalytics {
    fun computeActiveProgress(snapshot: CompanionSnapshot, now: Instant, zone: ZoneId): SnapshotActiveProgress {
        val goalHours = snapshot.settings.goalHours
        val goalMillis = goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
        val activeSession = snapshot.sessions.firstOrNull { it.state != SnapshotSessionState.COMPLETED }
        val referenceEpochMs = activeSession?.startedAtEpochMs ?: now.toEpochMilli()
        val referenceDate = Instant.ofEpochMilli(referenceEpochMs).atZone(zone).toLocalDate()
        val wornMillis = sumMillisForStartDate(snapshot.sessions, referenceDate, now.toEpochMilli(), zone)
        val progress = (wornMillis.toFloat() / goalMillis).coerceIn(0f, 1f)
        val isGoalReached = wornMillis >= goalMillis
        val nowMs = now.toEpochMilli()
        val maxPauseMillis = (24 - goalHours).coerceAtLeast(0) * DomainConstants.MILLIS_PER_HOUR
        val remainingPauseMillis = (maxPauseMillis - sumOffTimeSinceMidnight(snapshot.sessions, nowMs, zone)).coerceAtLeast(0L)

        if (activeSession == null) {
            return SnapshotActiveProgress(
                status = SnapshotWearStatus.IDLE,
                wornMillis = wornMillis,
                goalHours = goalHours,
                progress = progress,
                isGoalReached = isGoalReached,
                remainingPauseMillis = remainingPauseMillis,
            )
        }

        val status = when (activeSession.state) {
            SnapshotSessionState.ACTIVE -> SnapshotWearStatus.WEARING
            SnapshotSessionState.PAUSED -> SnapshotWearStatus.PAUSED
            SnapshotSessionState.COMPLETED -> SnapshotWearStatus.IDLE
        }

        val continuousSinceMs = activeSession.segments
            .filter { it.endedAtEpochMs == null }
            .maxOfOrNull { it.startedAtEpochMs }
            ?: activeSession.startedAtEpochMs
        val elapsedContinuousWear = (now.toEpochMilli() - continuousSinceMs).coerceAtLeast(0L)
        val isOvertime24h = status == SnapshotWearStatus.WEARING &&
            elapsedContinuousWear > DomainConstants.OVERTIME_THRESHOLD_HOURS * DomainConstants.MILLIS_PER_HOUR
        val estimatedGoalEnd = if (status == SnapshotWearStatus.WEARING && !isGoalReached) {
            now.plusMillis((goalMillis - wornMillis).coerceAtLeast(0L))
        } else {
            null
        }
        val pausedSince = if (status == SnapshotWearStatus.PAUSED) {
            val pausedMs = activeSession.segments.mapNotNull { it.endedAtEpochMs }.maxOrNull()
                ?: activeSession.startedAtEpochMs
            Instant.ofEpochMilli(pausedMs)
        } else {
            null
        }

        return SnapshotActiveProgress(
            status = status,
            wornMillis = wornMillis,
            goalHours = goalHours,
            progress = progress,
            isGoalReached = isGoalReached,
            isOvertime24h = isOvertime24h,
            estimatedGoalEnd = estimatedGoalEnd,
            pausedSince = pausedSince,
            activeSessionId = activeSession.id,
            continuousSince = if (status == SnapshotWearStatus.WEARING) Instant.ofEpochMilli(continuousSinceMs) else null,
            remainingPauseMillis = remainingPauseMillis,
        )
    }

    fun computeDailySummaries(snapshot: CompanionSnapshot, now: Instant, zone: ZoneId): List<SnapshotDaySummary> {
        val goalMillis = snapshot.settings.goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
        val nowMs = now.toEpochMilli()
        val buckets = linkedMapOf<LocalDate, MutableMap<Long, MutableList<SnapshotSegmentSummary>>>()
        val manualFlags = mutableMapOf<Long, Boolean>()

        for (session in snapshot.sessions) {
            manualFlags[session.id] = session.isManual
            // Thermal contraception tracks one daily wear cycle, so overnight sessions belong to their start date.
            val date = Instant.ofEpochMilli(session.startedAtEpochMs).atZone(zone).toLocalDate()
            for (seg in session.segments) {
                val segEndMs = (seg.endedAtEpochMs ?: nowMs).coerceAtLeast(seg.startedAtEpochMs)
                if (segEndMs == seg.startedAtEpochMs && seg.endedAtEpochMs != null) continue
                val sessionMap = buckets.getOrPut(date) { linkedMapOf() }
                val list = sessionMap.getOrPut(session.id) { mutableListOf() }
                list.add(
                    SnapshotSegmentSummary(
                        startedAt = Instant.ofEpochMilli(seg.startedAtEpochMs),
                        endedAt = seg.endedAtEpochMs?.let(Instant::ofEpochMilli),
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
                    SnapshotSessionSummary(
                        sessionId = sessionId,
                        totalMillis = total,
                        isManual = manualFlags[sessionId] ?: false,
                        segments = ordered,
                    )
                }.sortedByDescending { it.segments.firstOrNull()?.startedAt ?: Instant.EPOCH }

                val dayTotal = sessionSummaries.sumOf { it.totalMillis }
                SnapshotDaySummary(
                    date = date,
                    totalMillis = dayTotal,
                    goalReached = dayTotal >= goalMillis,
                    sessions = sessionSummaries,
                )
            }
    }

    fun computeStreak(dailySummaries: List<SnapshotDaySummary>, today: LocalDate): Int {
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

    fun computeDayBars(dailySummaries: List<SnapshotDaySummary>, goalHours: Int, today: LocalDate, days: Int): List<SnapshotDayBarPoint> {
        if (days <= 0) return emptyList()
        val goalMillis = (goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR).toFloat()
        val byDate = dailySummaries.associateBy { it.date }
        return (days - 1 downTo 0).map { daysAgo ->
            val date = today.minusDays(daysAgo.toLong())
            val summary = byDate[date]
            val millis = summary?.totalMillis ?: 0L
            val rawRatio = (millis / goalMillis).coerceAtLeast(0f)
            SnapshotDayBarPoint(
                date = date,
                progress = rawRatio.coerceIn(0f, 1f),
                goalReached = summary?.goalReached ?: false,
                isToday = daysAgo == 0,
                rawRatio = rawRatio,
            )
        }
    }

    fun computeBestStreak(dailySummaries: List<SnapshotDaySummary>): Int {
        val metDates = dailySummaries.asSequence()
            .filter { it.goalReached }
            .map { it.date }
            .distinct()
            .sorted()
            .toList()
        var best = 0
        var current = 0
        var prev: LocalDate? = null
        for (date in metDates) {
            current = if (prev != null && date == prev.plusDays(1)) current + 1 else 1
            if (current > best) best = current
            prev = date
        }
        return best
    }

    fun computeWindowStats(dailySummaries: List<SnapshotDaySummary>, today: LocalDate, days: Int, goalHours: Int = 15): HistoryWindowStats {
        val streak = computeStreak(dailySummaries, today)
        val bestStreak = computeBestStreak(dailySummaries)
        val allTimeTotalMillis = dailySummaries.sumOf { it.totalMillis }
        val allTimeDaysCount = dailySummaries.count { it.totalMillis > 0L }
        if (days <= 0) {
            return HistoryWindowStats(
                streakDays = streak,
                averageDailyMillis = 0L,
                goalMetDays = 0,
                totalDays = 0,
                bestStreakDays = bestStreak,
                allTimeTotalMillis = allTimeTotalMillis,
                allTimeDaysCount = allTimeDaysCount,
            )
        }
        val windowStart = today.minusDays((days - 1).toLong())
        val inWindow = dailySummaries.filter { !it.date.isBefore(windowStart) && !it.date.isAfter(today) }
        val totalMillis = inWindow.sumOf { it.totalMillis }
        val goalMetDays = inWindow.count { it.goalReached }
        val activeDays = inWindow.count { it.totalMillis > 0L }
        // Exclude today while still incomplete so an in-progress day does not skew averages, success rate, or delta.
        val evaluated = inWindow.filter { it.totalMillis > 0L && (!it.date.isEqual(today) || it.goalReached) }
        val evaluatedDays = evaluated.size
        val evaluatedTotalMillis = evaluated.sumOf { it.totalMillis }
        val averageActiveDayMillis = if (evaluatedDays > 0) evaluatedTotalMillis / evaluatedDays else 0L
        val todayIncomplete = inWindow.none { it.date.isEqual(today) && it.goalReached }
        val averageDaysDenominator = if (todayIncomplete) days - 1 else days
        val averageDailyMillis = if (averageDaysDenominator > 0) evaluatedTotalMillis / averageDaysDenominator else 0L
        val successRatePercent = if (evaluatedDays > 0) {
            ((goalMetDays * 100f) / evaluatedDays).roundToInt().coerceIn(0, 100)
        } else {
            0
        }
        val goalMillis = goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
        val averageDeltaMillis = if (evaluatedDays > 0) {
            evaluated.sumOf { it.totalMillis - goalMillis } / evaluatedDays
        } else {
            0L
        }
        val bestDay = inWindow.filter { it.totalMillis > 0L }.maxByOrNull { it.totalMillis }
        return HistoryWindowStats(
            streakDays = streak,
            averageDailyMillis = averageDailyMillis,
            goalMetDays = goalMetDays,
            totalDays = days,
            bestStreakDays = bestStreak,
            totalWornMillis = totalMillis,
            activeDays = activeDays,
            averageActiveDayMillis = averageActiveDayMillis,
            successRatePercent = successRatePercent,
            evaluatedDays = evaluatedDays,
            bestDayMillis = bestDay?.totalMillis ?: 0L,
            bestDayEpochDay = bestDay?.date?.toEpochDay(),
            allTimeTotalMillis = allTimeTotalMillis,
            allTimeDaysCount = allTimeDaysCount,
            averageDeltaMillis = averageDeltaMillis,
        )
    }

    fun hasOverlap(startEpochMs: Long, endEpochMs: Long, sessions: List<SnapshotSession>, nowEpochMs: Long): Boolean = sessions.any { session ->
        session.segments.any { seg ->
            val segEndMs = (seg.endedAtEpochMs ?: nowEpochMs).coerceAtLeast(seg.startedAtEpochMs)
            startEpochMs < segEndMs && endEpochMs > seg.startedAtEpochMs
        }
    }

    fun findMigrationConflicts(phoneSessions: List<SessionRange>, watchSessions: List<SnapshotSession>, nowEpochMs: Long): List<SessionConflict> {
        val conflicts = mutableListOf<SessionConflict>()
        for (phone in phoneSessions) {
            if (phone.endEpochMs <= phone.startEpochMs) continue
            for (watch in watchSessions) {
                val watchEndMs = (watch.endedAtEpochMs ?: nowEpochMs).coerceAtLeast(watch.startedAtEpochMs)
                val isExactDuplicate = phone.startEpochMs == watch.startedAtEpochMs &&
                    phone.endEpochMs == watchEndMs &&
                    (phone.segments.isEmpty() || segmentsMatch(phone.segments, watch.segments, nowEpochMs))
                if (isExactDuplicate) continue
                val sameStart = phone.startEpochMs == watch.startedAtEpochMs
                val segmentOverlaps = watch.segments.any { seg ->
                    val segEndMs = (seg.endedAtEpochMs ?: nowEpochMs).coerceAtLeast(seg.startedAtEpochMs)
                    phone.startEpochMs < segEndMs && phone.endEpochMs > seg.startedAtEpochMs
                }
                if (sameStart || segmentOverlaps) {
                    conflicts.add(
                        SessionConflict(
                            phoneStartEpochMs = phone.startEpochMs,
                            phoneEndEpochMs = phone.endEpochMs,
                            watchStartEpochMs = watch.startedAtEpochMs,
                            watchEndEpochMs = watchEndMs,
                            watchSessionId = watch.id,
                        ),
                    )
                }
            }
        }
        return conflicts.sortedBy { it.phoneStartEpochMs }
    }

    private fun segmentsMatch(phoneSegments: List<SnapshotSegment>, watchSegments: List<SnapshotSegment>, nowEpochMs: Long): Boolean {
        if (phoneSegments.size != watchSegments.size) return false
        val normalizedPhone = phoneSegments.map { it.startedAtEpochMs to (it.endedAtEpochMs ?: nowEpochMs) }.sortedBy { it.first }
        val normalizedWatch = watchSegments.map { it.startedAtEpochMs to (it.endedAtEpochMs ?: nowEpochMs) }.sortedBy { it.first }
        return normalizedPhone == normalizedWatch
    }

    fun computeNextTestDate(tests: List<SnapshotSpermTest>, overrideEpochMs: Long?): Instant? {
        if (overrideEpochMs != null) return Instant.ofEpochMilli(overrideEpochMs)
        val latest = tests.maxByOrNull { it.dateEpochMs } ?: return null
        return Instant.ofEpochMilli(latest.dateEpochMs).plus(DomainConstants.SPERM_CYCLE_DAYS, ChronoUnit.DAYS)
    }

    fun classifyConcentration(concentrationMillionPerMl: Double?): SnapshotConcentrationLevel? = when {
        concentrationMillionPerMl == null -> null
        concentrationMillionPerMl < DomainConstants.SPERM_CONTRACEPTIVE_THRESHOLD -> SnapshotConcentrationLevel.CONTRACEPTIVE
        concentrationMillionPerMl <= DomainConstants.SPERM_NORMAL_THRESHOLD -> SnapshotConcentrationLevel.INTERMEDIATE
        else -> SnapshotConcentrationLevel.NORMAL
    }

    fun computeContraceptionPhase(tests: List<SnapshotSpermTest>): ContraceptionPhase {
        val ordered = tests
            .filter { it.concentrationMillionPerMl != null }
            .sortedWith(compareByDescending<SnapshotSpermTest> { it.dateEpochMs }.thenByDescending { it.id })
        val consecutiveUnderThreshold = ordered.takeWhile {
            classifyConcentration(it.concentrationMillionPerMl) == SnapshotConcentrationLevel.CONTRACEPTIVE
        }.count()
        // WHO / thermal contraception protocol requires two consecutive results below 1 M/mL to confirm.
        return when {
            consecutiveUnderThreshold >= 2 -> ContraceptionPhase.CONFIRMED
            consecutiveUnderThreshold == 1 -> ContraceptionPhase.PENDING_CONFIRMATION
            else -> ContraceptionPhase.INITIATION
        }
    }

    fun computeCatchUp48h(dailySummaries: List<SnapshotDaySummary>, goalHours: Int, today: LocalDate): CatchUp48hInfo? {
        val goalMillis = goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
        val byDate = dailySummaries.associateBy { it.date }
        val yesterdayMillis = byDate[today.minusDays(1)]?.totalMillis ?: 0L
        val todayMillis = byDate[today]?.totalMillis ?: 0L
        val target48hMillis = goalMillis * 2L
        val combined48hMillis = yesterdayMillis + todayMillis
        val remainingTodayMillis = (target48hMillis - combined48hMillis).coerceAtLeast(0L)
        // Require prior history so first-day users do not see a synthetic 48h deficit.
        val hasPriorHistory = dailySummaries.any { it.date.isBefore(today) }
        return if (hasPriorHistory && yesterdayMillis < goalMillis && remainingTodayMillis > 0L) {
            CatchUp48hInfo(yesterdayMillis, combined48hMillis, target48hMillis, remainingTodayMillis)
        } else {
            null
        }
    }

    fun daysUntil(target: Instant?, now: Instant, zone: ZoneId): Long? {
        if (target == null) return null
        val today = now.atZone(zone).toLocalDate()
        val targetDate = target.atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(today, targetDate)
    }

    private fun sumMillisForStartDate(sessions: List<SnapshotSession>, startDate: LocalDate, nowMs: Long, zone: ZoneId): Long = sessions.sumOf { session ->
        if (Instant.ofEpochMilli(session.startedAtEpochMs).atZone(zone).toLocalDate() != startDate) {
            0L
        } else {
            session.segments.sumOf { seg ->
                val segEndMs = (seg.endedAtEpochMs ?: nowMs).coerceAtLeast(seg.startedAtEpochMs)
                (segEndMs - seg.startedAtEpochMs).coerceAtLeast(0L)
            }
        }
    }

    private fun sumOffTimeSinceMidnight(sessions: List<SnapshotSession>, nowMs: Long, zone: ZoneId): Long {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val dayStartMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        if (nowMs <= dayStartMs) return 0L
        // Merge clipped worn intervals inside [dayStartMs, nowMs] so overnight and multi-segment wear count accurately.
        val clipped = sessions
            .flatMap { it.segments }
            .mapNotNull { seg ->
                val segEndMs = (seg.endedAtEpochMs ?: nowMs).coerceAtLeast(seg.startedAtEpochMs)
                val start = maxOf(seg.startedAtEpochMs, dayStartMs)
                val end = minOf(segEndMs, nowMs)
                if (end > start) start to end else null
            }
            .sortedBy { it.first }
        var wornTodayMs = 0L
        var mergedStart = -1L
        var mergedEnd = -1L
        for ((start, end) in clipped) {
            if (mergedEnd < 0L) {
                mergedStart = start
                mergedEnd = end
            } else if (start <= mergedEnd) {
                mergedEnd = maxOf(mergedEnd, end)
            } else {
                wornTodayMs += mergedEnd - mergedStart
                mergedStart = start
                mergedEnd = end
            }
        }
        if (mergedEnd >= 0L) {
            wornTodayMs += mergedEnd - mergedStart
        }
        return ((nowMs - dayStartMs) - wornTodayMs).coerceAtLeast(0L)
    }
}
