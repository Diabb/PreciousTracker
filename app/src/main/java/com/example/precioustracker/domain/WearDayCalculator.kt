package com.example.precioustracker.domain

import com.example.precioustracker.data.TrackingSegment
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
 * - Une pause strictement supérieure à (24h - objectif actuel) démarre une nouvelle WearDay,
 *   TANT QUE l'objectif n'est pas encore atteint.
 * - Dès que l'objectif est atteint, la WearDay est définitivement terminée : le prochain
 *   segment démarre TOUJOURS une nouvelle WearDay, quelle que soit la durée de la pause.
 *
 * IMPORTANT — ne pas confondre "WearDay terminé" avec "plus de WearDay actif" :
 * une fois l'objectif atteint, le dernier WearDay reste le dernier état connu et continue
 * d'être retourné (isGoalReached = true, isOngoing = false) indéfiniment, jusqu'à ce qu'un
 * nouveau segment démarre — il ne redevient JAMAIS null simplement parce que du temps a passé
 * sans nouveau segment. Le retour à null est réservé au cas où l'objectif n'est PAS atteint
 * et que la pause ouverte dépasse le seuil.
 */
class WearDayCalculator @Inject constructor() {

    /**
     * Calcule la [WearDay] active en partitionnant [segmentsChronological] en cycles successifs.
     *
     * @param segmentsChronological Tous les segments pertinents, du plus ancien au plus récent.
     * @param goalDurationMillis Objectif visé en millisecondes.
     * @param pauseThresholdMillis Seuil de pause maximal (24h - objectif) en millisecondes.
     * @param now Instant actuel de référence.
     * @return La [WearDay] du dernier cycle, ou null si aucun segment, ou si l'objectif du
     *         dernier cycle n'est pas atteint ET que la pause ouverte dépasse le seuil.
     */
    fun calculateCurrentWearDay(
        segmentsChronological: List<TrackingSegment>,
        goalDurationMillis: Long,
        pauseThresholdMillis: Long,
        now: Instant,
    ): WearDay? {
        if (segmentsChronological.isEmpty()) return null
        require(goalDurationMillis > 0) { "goalDurationMillis must be positive" }
        require(pauseThresholdMillis >= 0) { "pauseThresholdMillis must be non-negative" }

        val lastSegmentIndex = segmentsChronological.lastIndex

        // Partitionnement chronologique en cycles successifs
        val cycles = mutableListOf<MutableList<TrackingSegment>>()
        var cycleEffectiveMillis = 0L
        var cycleGoalReached = false

        for (i in segmentsChronological.indices) {
            val segment = segmentsChronological[i]
            val isLatestSegment = (i == lastSegmentIndex)

            // Gestion défensive des segments ouverts : seul le dernier segment peut utiliser 'now'.
            // Pour un segment intermédiaire avec endedAt == null (anomalie), on utilise segment.startedAt
            // afin d'éviter de créer une pause négative ou artificielle.
            val effectiveEndedAt = segment.endedAt ?: if (isLatestSegment) now else segment.startedAt
            val segmentDuration = (effectiveEndedAt.toEpochMilli() - segment.startedAt.toEpochMilli()).coerceAtLeast(0L)

            val startsNewCycle = when {
                cycles.isEmpty() -> true
                cycleGoalReached -> true // objectif du cycle précédent déjà atteint => nouveau cycle obligatoire
                else -> {
                    val lastSegmentInCycle = cycles.last().last()
                    val lastIndex = segmentsChronological.indexOf(lastSegmentInCycle)
                    val lastIsLatest = (lastIndex == lastSegmentIndex)
                    val lastSegmentEffectiveEnd = lastSegmentInCycle.endedAt ?: if (lastIsLatest) now else lastSegmentInCycle.startedAt
                    val pauseMillis = (segment.startedAt.toEpochMilli() - lastSegmentEffectiveEnd.toEpochMilli())
                        .coerceAtLeast(0L)
                    pauseMillis > pauseThresholdMillis
                }
            }

            if (startsNewCycle) {
                cycles.add(mutableListOf(segment))
                cycleEffectiveMillis = segmentDuration
            } else {
                cycles.last().add(segment)
                cycleEffectiveMillis += segmentDuration
            }
            cycleGoalReached = cycleEffectiveMillis >= goalDurationMillis
        }

        val lastCycle = cycles.last()
        val lastSegment = lastCycle.last()
        val lastCycleEffectiveMillis = cycleEffectiveMillis
        val lastCycleGoalReached = lastCycleEffectiveMillis >= goalDurationMillis

        // Si le dernier segment est fermé (endedAt != null), la pause est en cours (pas de port actif).
        // Si le temps écoulé depuis la fin du dernier segment dépasse 'pauseThresholdMillis',
        // le cycle d'hier/précédent est expiré et l'état actuel est au repos (0%, prêt à démarrer).
        lastSegment.endedAt?.let { end ->
            val currentPause = (now.toEpochMilli() - end.toEpochMilli()).coerceAtLeast(0L)
            if (currentPause > pauseThresholdMillis) return null
        }

        val progress = (lastCycleEffectiveMillis.toDouble() / goalDurationMillis.toDouble())
            .coerceIn(0.0, 1.0).toFloat()
        val isOngoing = lastSegment.endedAt == null
        val remainingMillis = (goalDurationMillis - lastCycleEffectiveMillis).coerceAtLeast(0L)

        return WearDay(
            startedAt = lastCycle.first().startedAt,
            effectiveWearMillis = lastCycleEffectiveMillis,
            goalDurationMillis = goalDurationMillis,
            progress = progress,
            isGoalReached = lastCycleGoalReached,
            isOngoing = isOngoing,
            estimatedEndAt = if (isOngoing && !lastCycleGoalReached) now.plusMillis(remainingMillis) else null,
        )
    }
}
