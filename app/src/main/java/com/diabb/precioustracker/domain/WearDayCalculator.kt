package com.diabb.precioustracker.domain

import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.SessionWithSegments
import com.diabb.precioustracker.data.TrackingSegment
import com.diabb.precioustracker.data.TrackingSession
import java.time.Instant
import javax.inject.Inject

/**
 * Encapsule la représentation d'une "Journée de port" (WearDay).
 *
 * @property startedAt Instant de début du tout premier segment de la journée de port.
 * @property effectiveWearMillis Durée cumulée de port effectif (hors pauses) en millisecondes.
 * @property goalDurationMillis Objectif visé pour cette journée de port en millisecondes.
 * @property progress Ratio de progression entre 0.0 et 1.0f.
 * @property isGoalReached Indique si la durée effective a atteint ou dépassé l'objectif.
 * @property isOngoing Indique si un segment de port est actuellement ouvert (TRACKING).
 * @property estimatedEndAt Instant estimé d'atteinte de l'objectif (null si en pause ou objectif atteint).
 */
data class WearDay(
    val startedAt: Instant,
    val effectiveWearMillis: Long,
    val goalDurationMillis: Long,
    val progress: Float,
    val isGoalReached: Boolean,
    val isOngoing: Boolean,
    val estimatedEndAt: Instant?,
)

/**
 * Source de vérité unique pour le calcul de la "Journée de port" (WearDay).
 *
 * Comportement d'objectif atteint :
 * - Le WearDay est clôturé **logiquement** (le prochain segment ouvre un nouveau cycle).
 * - La session Room **reste TRACKING** (ne passe pas à COMPLETED) pour permettre
 *   la conservation de la durée réelle au-delà de l'objectif (ex. 16h portés pour 15h d'objectif).
 * - Un STOP explicite clôture le WearDay ET la session.
 * - Ce comportement (option A) est intentionnel et testé.
 */
class WearDayCalculator @Inject constructor() {

    fun calculateCurrentWearDayFromSessions(
        sessionsChronological: List<SessionWithSegments>,
        goalDurationMillis: Long,
        pauseThresholdMillis: Long,
        now: Instant,
    ): WearDay? {
        if (sessionsChronological.isEmpty()) return null
        require(goalDurationMillis > 0) { "goalDurationMillis must be positive" }
        require(pauseThresholdMillis >= 0) { "pauseThresholdMillis must be non-negative" }

        val allSegmentsWithStatus = extractSegmentsWithStatus(sessionsChronological)
        if (allSegmentsWithStatus.isEmpty()) return null

        val (lastCycle, lastCycleEffectiveMillis) = partitionIntoCycles(
            allSegmentsWithStatus = allSegmentsWithStatus,
            goalDurationMillis = goalDurationMillis,
            pauseThresholdMillis = pauseThresholdMillis,
            now = now,
        )

        return buildWearDay(
            lastCycle = lastCycle,
            rawEffectiveMillis = lastCycleEffectiveMillis,
            goalDurationMillis = goalDurationMillis,
            pauseThresholdMillis = pauseThresholdMillis,
            now = now,
        )
    }

    fun calculateCurrentWearDay(
        segmentsChronological: List<TrackingSegment>,
        goalDurationMillis: Long,
        pauseThresholdMillis: Long,
        now: Instant,
    ): WearDay? {
        val dummySessions = segmentsChronological.map { seg ->
            SessionWithSegments(
                session = TrackingSession(
                    id = seg.sessionId,
                    startedAt = seg.startedAt,
                    endedAt = seg.endedAt,
                    status = if (seg.endedAt == null) SessionStatus.TRACKING else SessionStatus.PAUSED,
                ),
                segments = listOf(seg),
            )
        }
        return calculateCurrentWearDayFromSessions(dummySessions, goalDurationMillis, pauseThresholdMillis, now)
    }

    private fun extractSegmentsWithStatus(sessions: List<SessionWithSegments>): List<SegmentWithStatus> {
        val list = mutableListOf<SegmentWithStatus>()
        for (sessionWithSegs in sessions) {
            val status = sessionWithSegs.session.status
            val isManual = sessionWithSegs.session.isManual
            val sortedSegments = sessionWithSegs.segments.sortedBy { it.startedAt }
            for (seg in sortedSegments) {
                list.add(SegmentWithStatus(seg, status, isManual))
            }
        }
        return list.sortedWith(
            compareBy<SegmentWithStatus> { it.segment.startedAt }
                .thenBy { it.segment.id },
        )
    }

    /**
     * Partitionne la liste chronologique des segments en cycles de port (WearDay).
     * Seul un vrai STOP explicite clôture un cycle. Une session saisie manuellement
     * (backfill) s'accumule avec le suivi en cours dans le même WearDay.
     */
    private fun partitionIntoCycles(
        allSegmentsWithStatus: List<SegmentWithStatus>,
        goalDurationMillis: Long,
        pauseThresholdMillis: Long,
        now: Instant,
    ): Pair<List<SegmentWithStatus>, Long> {
        val lastIndex = allSegmentsWithStatus.lastIndex
        val cycles = mutableListOf<MutableList<SegmentWithStatus>>()
        var cycleEffectiveMillis = 0L
        var cycleGoalReached = false

        for (i in allSegmentsWithStatus.indices) {
            val item = allSegmentsWithStatus[i]
            val segment = item.segment
            val isLatestSegment = (i == lastIndex)

            val effectiveEndedAt = segment.endedAt ?: if (isLatestSegment) now else segment.startedAt
            val segmentDuration = (effectiveEndedAt.toEpochMilli() - segment.startedAt.toEpochMilli()).coerceAtLeast(0L)

            val previousItem = if (i > 0) allSegmentsWithStatus[i - 1] else null
            val previousSessionCompleted = previousItem?.let { prev ->
                prev.segment.sessionId != segment.sessionId && prev.status == SessionStatus.COMPLETED && prev.isManual.not()
            } ?: false

            val startsNewCycle = when {
                cycles.isEmpty() -> true
                previousSessionCompleted -> true
                cycleGoalReached -> true
                else -> {
                    val lastSegmentInCycle = cycles.last().last().segment
                    val lastIsLatest = (i - 1 == lastIndex)
                    val lastSegmentEffectiveEnd = lastSegmentInCycle.endedAt ?: if (lastIsLatest) now else lastSegmentInCycle.startedAt
                    val pauseMillis = (segment.startedAt.toEpochMilli() - lastSegmentEffectiveEnd.toEpochMilli())
                        .coerceAtLeast(0L)
                    pauseMillis > pauseThresholdMillis
                }
            }

            if (startsNewCycle) {
                cycles.add(mutableListOf(item))
                cycleEffectiveMillis = segmentDuration
            } else {
                cycles.last().add(item)
                cycleEffectiveMillis += segmentDuration
            }
            cycleGoalReached = cycleEffectiveMillis >= goalDurationMillis
        }

        return Pair(cycles.last(), cycleEffectiveMillis)
    }

    private fun buildWearDay(
        lastCycle: List<SegmentWithStatus>,
        rawEffectiveMillis: Long,
        goalDurationMillis: Long,
        pauseThresholdMillis: Long,
        now: Instant,
    ): WearDay? {
        val lastSegment = lastCycle.last().segment
        val lastCycleStatus = lastCycle.last().status
        val lastCycleEffectiveMillis = rawEffectiveMillis
        val lastCycleGoalReached = rawEffectiveMillis >= goalDurationMillis

        if (lastCycleStatus == SessionStatus.PAUSED && !lastCycleGoalReached) {
            lastSegment.endedAt?.let { end ->
                val currentPause = (now.toEpochMilli() - end.toEpochMilli()).coerceAtLeast(0L)
                if (currentPause > pauseThresholdMillis) return null
            }
        }

        // Un cycle terminé (STOP) sous l'objectif expire : on ne l'affiche pas indéfiniment.
        if (lastCycleStatus == SessionStatus.COMPLETED && !lastCycleGoalReached) {
            lastSegment.endedAt?.let { end ->
                val sinceStop = (now.toEpochMilli() - end.toEpochMilli()).coerceAtLeast(0L)
                if (sinceStop > pauseThresholdMillis) return null
            }
        }

        val progress = (rawEffectiveMillis.toDouble() / goalDurationMillis.toDouble())
            .coerceIn(0.0, 1.0).toFloat()
        val isOngoing = lastSegment.endedAt == null && lastCycleStatus == SessionStatus.TRACKING
        val remainingMillis = (goalDurationMillis - rawEffectiveMillis).coerceAtLeast(0L)

        return WearDay(
            startedAt = lastCycle.first().segment.startedAt,
            effectiveWearMillis = lastCycleEffectiveMillis,
            goalDurationMillis = goalDurationMillis,
            progress = progress,
            isGoalReached = lastCycleGoalReached,
            isOngoing = isOngoing,
            estimatedEndAt = if (isOngoing && !lastCycleGoalReached) now.plusMillis(remainingMillis) else null,
        )
    }

    private data class SegmentWithStatus(
        val segment: TrackingSegment,
        val status: SessionStatus,
        val isManual: Boolean,
    )
}
