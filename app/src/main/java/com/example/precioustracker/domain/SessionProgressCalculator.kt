package com.example.precioustracker.domain

import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.SessionWithSegments
import com.example.precioustracker.data.TrackingSession
import java.time.Instant
import javax.inject.Inject

/**
 * Calculateur métier dédié à la progression d'une session de suivi active.
 *
 * Principes fondamentaux :
 * - L'objectif (goalDurationMillis) appartient à la SESSION et est capturé au moment du START.
 * - La durée effective de port est la somme réelle des segments de port (ne fait JAMAIS `now - startedAt`).
 * - Le passage de minuit ne réinitialise JAMAIS la progression d'une session active.
 */
class SessionProgressCalculator @Inject constructor() {

    data class SessionProgress(
        val activeSession: TrackingSession? = null,
        val effectiveWearDurationMillis: Long = 0L,
        val goalDurationMillis: Long = 15 * 3600 * 1000L,
        val progress: Float = 0f,          // plafonné à 1.0
        val isGoalReached: Boolean = false,
        val remainingMillis: Long = 0L,    // 0 si objectif atteint
        val plannedEndAt: Instant? = null, // startedAt + goalDurationMillis, stable toute la session
        val estimatedEndAt: Instant? = null, // null si PAUSED
        val now: Instant = Instant.now()
    )

    fun calculate(session: SessionWithSegments, now: Instant): SessionProgress {
        val effectiveMillis = session.segments.sumOf { segment ->
            val end = segment.endedAt ?: if (session.session.status == SessionStatus.TRACKING) now else segment.startedAt
            (end.toEpochMilli() - segment.startedAt.toEpochMilli()).coerceAtLeast(0)
        }
        val goalMillis = session.session.goalDurationMillis
        val progress = if (goalMillis > 0L) (effectiveMillis.toFloat() / goalMillis).coerceAtMost(1.0f) else 0f
        val remaining = (goalMillis - effectiveMillis).coerceAtLeast(0L)
        val plannedEndAt = session.session.startedAt.plusMillis(goalMillis)
        val estimatedEndAt = if (session.session.status == SessionStatus.TRACKING && remaining > 0L) {
            now.plusMillis(remaining)
        } else null  // PAUSED : pas d'estimation, la progression n'avance pas

        return SessionProgress(
            activeSession = session.session,
            effectiveWearDurationMillis = effectiveMillis,
            goalDurationMillis = goalMillis,
            progress = progress,
            isGoalReached = effectiveMillis >= goalMillis,
            remainingMillis = remaining,
            plannedEndAt = plannedEndAt,
            estimatedEndAt = estimatedEndAt,
            now = now
        )
    }

    /**
     * Calcule la durée effective cumulée portée au sein de la session.
     */
    fun calculateEffectiveWearDuration(sessionWithSegments: SessionWithSegments, now: Instant): Long {
        val status = sessionWithSegments.session.status
        return sessionWithSegments.segments.sumOf { seg ->
            val end = seg.endedAt ?: if (status == SessionStatus.TRACKING) now else seg.startedAt
            val dur = end.toEpochMilli() - seg.startedAt.toEpochMilli()
            dur.coerceAtLeast(0L)
        }
    }

    /**
     * Calcule le ratio de progression (entre 0.0 et 1.0 pour l'affichage).
     */
    fun calculateProgressRatio(effectiveWearDurationMillis: Long, goalDurationMillis: Long): Float {
        if (goalDurationMillis <= 0L) return 0f
        return (effectiveWearDurationMillis.toFloat() / goalDurationMillis).coerceIn(0f, 1.0f)
    }

    /**
     * Calcule l'heure de fin prévue stable (`startedAt + goalDurationMillis`).
     */
    fun calculatePlannedEndAt(startedAt: Instant, goalDurationMillis: Long): Instant {
        return startedAt.plusMillis(goalDurationMillis)
    }

    /**
     * Calcule l'estimation réelle de fin de port.
     */
    fun calculateEstimatedEndAt(now: Instant, remainingWearDurationMillis: Long, isTracking: Boolean): Instant? {
        if (isTracking && remainingWearDurationMillis > 0L) {
            return now.plusMillis(remainingWearDurationMillis)
        }
        return null
    }
}
