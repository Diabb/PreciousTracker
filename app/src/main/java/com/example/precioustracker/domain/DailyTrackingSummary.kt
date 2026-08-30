package com.example.precioustracker.domain

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.LocalDate

/**
 * Représente le résumé du suivi pour une journée précise.
 * Utilisé par l'historique pour garantir une cohérence parfaite avec le calcul temps réel.
 */
@Immutable
data class DailyTrackingSummary(
    val date: LocalDate,
    val totalMillis: Long,
    val progress: Float,
    val isGoalReached: Boolean,
    val sessions: List<SessionDaySummary> = emptyList(),
)

@Immutable
data class SessionDaySummary(
    val sessionId: Long,
    val totalMillis: Long,
    val segments: List<SegmentDaySummary>
)

@Immutable
data class SegmentDaySummary(
    val startedAt: Instant,
    val endedAt: Instant? = null
)
