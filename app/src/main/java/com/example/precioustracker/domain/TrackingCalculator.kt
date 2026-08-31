package com.example.precioustracker.domain

import com.example.precioustracker.data.SessionWithSegments
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/**
 * Calculateur métier pour transformer les sessions Room en données de temps réelles.
 * Gère le découpage temporel complexe pour l'historique et les résumés.
 */
class TrackingCalculator @Inject constructor() {
    
    /**
     * Calcule la durée totale de port comprise entre [windowStart] et [windowEnd].
     * Tronque les segments qui débordent de la fenêtre.
     */
    fun calculateDurationInWindow(
        sessions: List<SessionWithSegments>,
        windowStart: Instant,
        windowEnd: Instant,
        now: Instant = Instant.now(),
    ): Long {
        var totalMillis = 0L
        for (session in sessions) {
            for (segment in session.segments) {
                val start = if (segment.startedAt.isAfter(windowStart)) segment.startedAt else windowStart
                val end = if ((segment.endedAt ?: now).isBefore(windowEnd)) (segment.endedAt ?: now) else windowEnd
                
                if (start.isBefore(end)) {
                    totalMillis += (end.toEpochMilli() - start.toEpochMilli())
                }
            }
        }
        return totalMillis
    }

    /**
     * Génère une liste de résumés quotidiens (`DailyTrackingSummary`) à partir des sessions.
     * Cette méthode découpe les segments à cheval sur plusieurs jours (ex: 23h - 01h).
     * Le calcul est borné par [requestedStartDate] pour optimiser les performances.
     */
    fun calculateDailySummaries(
        sessions: List<SessionWithSegments>,
        goalCalculator: GoalCalculator,
        zoneId: ZoneId = ZoneId.systemDefault(),
        now: Instant,
        requestedStartDate: java.time.LocalDate
    ): List<DailyTrackingSummary> {
        if (sessions.isEmpty()) return emptyList()

        val summaries = mutableListOf<DailyTrackingSummary>()
        val minSessionDate = sessions.minOf { it.session.startedAt }.atZone(zoneId).toLocalDate()
        
        // On commence au maximum de la session la plus ancienne ou de la date demandée
        val startDate = if (requestedStartDate.isAfter(minSessionDate)) requestedStartDate else minSessionDate
        
        val endDate = now.atZone(zoneId).toLocalDate()

        var currentDate = startDate
        while (!currentDate.isAfter(endDate)) {
            val startOfDay = currentDate.atStartOfDay(zoneId).toInstant()
            val endOfDay = currentDate.plusDays(1).atStartOfDay(zoneId).toInstant()

            val dailySessions = mutableListOf<SessionDaySummary>()
            var dailyTotalMillis = 0L

            for (sessionWithSegments in sessions) {
                val sessionSegments = mutableListOf<SegmentDaySummary>()
                var sessionTotalMillis = 0L

                for (segment in sessionWithSegments.segments) {
                    val segmentStart = segment.startedAt
                    val segmentEnd = segment.endedAt ?: now

                    val effectiveStart = if (segmentStart.isAfter(startOfDay)) segmentStart else startOfDay
                    val effectiveEnd = if (segmentEnd.isBefore(endOfDay)) segmentEnd else endOfDay

                    if (effectiveStart.isBefore(effectiveEnd)) {
                        val duration = effectiveEnd.toEpochMilli() - effectiveStart.toEpochMilli()
                        sessionTotalMillis += duration
                        
                        // Si le segment original est en cours, on préserve cet état pour le ticker UI
                        val isOngoing = segment.endedAt == null && segmentEnd == now
                        sessionSegments.add(SegmentDaySummary(effectiveStart, if (isOngoing) null else effectiveEnd))
                    }
                }

                if (sessionTotalMillis > 0) {
                    dailyTotalMillis += sessionTotalMillis
                    dailySessions.add(SessionDaySummary(sessionWithSegments.session.id, sessionTotalMillis, sessionSegments))
                }
            }
            
            summaries.add(DailyTrackingSummary(
                date = currentDate,
                totalMillis = dailyTotalMillis,
                progress = goalCalculator.calculateProgress(dailyTotalMillis),
                isGoalReached = goalCalculator.isGoalReached(dailyTotalMillis),
                sessions = dailySessions
            ))
            currentDate = currentDate.plusDays(1)
        }

        return summaries.sortedByDescending { it.date }
    }
}
