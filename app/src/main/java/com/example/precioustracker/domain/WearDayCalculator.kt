package com.example.precioustracker.domain

import com.example.precioustracker.data.TrackingSegment
import java.time.Instant
import javax.inject.Inject

/**
 * Encapsule la représentation d'une "Journée de port" (WearDay).
 */
data class WearDay(
    val startedAt: Instant,
    val effectiveWearMillis: Long,
    val goalDurationMillis: Long,
    val progress: Float,          // plafonné à 1.0
    val isGoalReached: Boolean,
    val isOngoing: Boolean,
    val estimatedEndAt: Instant?
)

/**
 * Source de vérité unique pour le calcul de la "Journée de port" (WearDay).
 *
 * Règle fondamentale :
 * - Minuit n'a aucune signification pour une WearDay.
 * - Seule une pause strictement supérieure à (24h - objectif actuel) provoque le démarrage d'une nouvelle WearDay.
 */
class WearDayCalculator @Inject constructor() {

    /**
     * [pauseThresholdMillis] provient de (24h - objectif actuel), objectif garanti
     * entre 1h et 24h par GoalPreferences — pas de revalidation ici.
     */
    fun calculateCurrentWearDay(
        segmentsChronological: List<TrackingSegment>,
        goalDurationMillis: Long,
        pauseThresholdMillis: Long,
        now: Instant
    ): WearDay? {
        if (segmentsChronological.isEmpty()) return null
        require(goalDurationMillis > 0) { "goalDurationMillis must be positive" }
        require(pauseThresholdMillis >= 0) { "pauseThresholdMillis must be non-negative" }

        val latest = segmentsChronological.last()

        latest.endedAt?.let { end ->
            val currentPause = (now.toEpochMilli() - end.toEpochMilli()).coerceAtLeast(0L)
            if (currentPause > pauseThresholdMillis) return null
        }

        val current = mutableListOf<TrackingSegment>()
        var newerSegmentStart: Instant? = null

        for (segment in segmentsChronological.asReversed()) {
            val end = segment.endedAt ?: now
            val previousStart = newerSegmentStart
            if (previousStart != null) {
                val pauseMillis = (previousStart.toEpochMilli() - end.toEpochMilli()).coerceAtLeast(0L)
                if (pauseMillis > pauseThresholdMillis) break
            }
            current.add(0, segment)
            newerSegmentStart = segment.startedAt
        }

        if (current.isEmpty()) return null

        val effectiveMillis = current.sumOf { segment ->
            val end = segment.endedAt ?: now
            (end.toEpochMilli() - segment.startedAt.toEpochMilli()).coerceAtLeast(0L)
        }

        val progress = (effectiveMillis.toDouble() / goalDurationMillis.toDouble())
            .coerceIn(0.0, 1.0).toFloat()

        val isOngoing = current.last().endedAt == null
        val remainingMillis = (goalDurationMillis - effectiveMillis).coerceAtLeast(0L)

        return WearDay(
            startedAt = current.first().startedAt,
            effectiveWearMillis = effectiveMillis,
            goalDurationMillis = goalDurationMillis,
            progress = progress,
            isGoalReached = effectiveMillis >= goalDurationMillis,
            isOngoing = isOngoing,
            estimatedEndAt = if (isOngoing) now.plusMillis(remainingMillis) else null
        )
    }
}
