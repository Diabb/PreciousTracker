package com.example.precioustracker.domain

import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.SessionWithSegments
import com.example.precioustracker.data.TrackingSegment
import com.example.precioustracker.data.TrackingSession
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
 * Règles fondamentales :
 * - Minuit n'a aucune signification pour une WearDay.
 * - Une pause (PAUSED) strictement supérieure à (24h - objectif actuel) démarre une nouvelle WearDay,
 *   TANT QUE l'objectif n'est pas encore atteint.
 * - Dès que l'objectif est atteint OU que la session est arrêtée manuellement (COMPLETED), la WearDay est
 *   définitivement clôturée : le prochain START démarrera TOUJOURS une nouvelle WearDay.
 * - Un WearDay clôturé reste affiché indéfiniment jusqu'au prochain START (il ne redevient jamais null
 *   simplement parce que du temps a passé).
 * - Le retour à null est réservé au cas où une session PAUSED (objectif non atteint) voit sa pause dépasser le seuil.
 */
class WearDayCalculator @Inject constructor() {

    /**
     * Calcule la [WearDay] active en partitionnant les sessions et segments en cycles successifs.
     *
     * @param sessionsChronological Liste de [SessionWithSegments] triées du plus ancien au plus récent.
     * @param goalDurationMillis Objectif visé en millisecondes.
     * @param pauseThresholdMillis Seuil de pause maximal (24h - objectif) en millisecondes.
     * @param now Instant actuel de référence.
     * @return La [WearDay] du dernier cycle, ou null si aucun segment, ou si une session en pause
     *         (objectif non atteint) dépasse le seuil de pause.
     */
    fun calculateCurrentWearDayFromSessions(
        sessionsChronological: List<SessionWithSegments>,
        goalDurationMillis: Long,
        pauseThresholdMillis: Long,
        now: Instant,
    ): WearDay? {
        if (sessionsChronological.isEmpty()) return null
        require(goalDurationMillis > 0) { "goalDurationMillis must be positive" }
        require(pauseThresholdMillis >= 0) { "pauseThresholdMillis must be non-negative" }

        // Extraction de tous les segments avec le statut de leur session parente
        val allSegmentsWithStatus = mutableListOf<SegmentWithStatus>()
        for (sessionWithSegs in sessionsChronological) {
            val status = sessionWithSegs.session.status
            val sortedSegments = sessionWithSegs.segments.sortedBy { it.startedAt }
            for (seg in sortedSegments) {
                allSegmentsWithStatus.add(SegmentWithStatus(seg, status))
            }
        }

        if (allSegmentsWithStatus.isEmpty()) return null

        val lastIndex = allSegmentsWithStatus.lastIndex

        // Partitionnement chronologique en cycles successifs
        val cycles = mutableListOf<MutableList<SegmentWithStatus>>()
        var cycleEffectiveMillis = 0L
        var cycleGoalReached = false

        for (i in allSegmentsWithStatus.indices) {
            val item = allSegmentsWithStatus[i]
            val segment = item.segment
            val isLatestSegment = (i == lastIndex)

            // Gestion défensive des segments ouverts : seul le dernier segment peut utiliser 'now'.
            // Pour un segment intermédiaire avec endedAt == null (anomalie), on utilise segment.startedAt
            val effectiveEndedAt = segment.endedAt ?: if (isLatestSegment) now else segment.startedAt
            val segmentDuration = (effectiveEndedAt.toEpochMilli() - segment.startedAt.toEpochMilli()).coerceAtLeast(0L)

            val previousItem = if (i > 0) allSegmentsWithStatus[i - 1] else null
            val previousSessionCompleted = previousItem?.status == SessionStatus.COMPLETED

            val startsNewCycle = when {
                cycles.isEmpty() -> true
                previousSessionCompleted -> true // La session précédente a été arrêtée manuellement (COMPLETED) => nouveau cycle!
                cycleGoalReached -> true // L'objectif du cycle précédent a été atteint => nouveau cycle!
                else -> {
                    val lastSegmentInCycle = cycles.last().last().segment
                    val lastIndexInAll = allSegmentsWithStatus.indexOfFirst { it.segment == lastSegmentInCycle }
                    val lastIsLatest = (lastIndexInAll == lastIndex)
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

        val lastCycle = cycles.last()
        val lastSegment = lastCycle.last().segment
        val lastCycleStatus = lastCycle.last().status
        val lastCycleEffectiveMillis = minOf(cycleEffectiveMillis, goalDurationMillis)
        val lastCycleGoalReached = cycleEffectiveMillis >= goalDurationMillis

        // Si la session est en PAUSE (non clôturée) et que l'objectif n'est PAS atteint :
        // Si la pause en cours dépasse le seuil, le cycle expire (return null -> état au repos 0%).
        if (lastCycleStatus == SessionStatus.PAUSED && !lastCycleGoalReached) {
            lastSegment.endedAt?.let { end ->
                val currentPause = (now.toEpochMilli() - end.toEpochMilli()).coerceAtLeast(0L)
                if (currentPause > pauseThresholdMillis) return null
            }
        }

        val progress = (cycleEffectiveMillis.toDouble() / goalDurationMillis.toDouble())
            .coerceIn(0.0, 1.0).toFloat()
        val isOngoing = lastSegment.endedAt == null && lastCycleStatus == SessionStatus.TRACKING
        val remainingMillis = (goalDurationMillis - cycleEffectiveMillis).coerceAtLeast(0L)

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

    /**
     * Méthode de compatibilité à partir d'une simple liste de segments.
     */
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

    private data class SegmentWithStatus(
        val segment: TrackingSegment,
        val status: SessionStatus,
    )
}
