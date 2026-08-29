package com.example.trackerano.domain

import com.example.trackerano.data.SessionWithSegments
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

class TrackingCalculator @Inject constructor() {
    /**
     * Calcule la durée totale de port comprise strictement entre [windowStart] et [windowEnd].
     * Si un segment dépasse ces bornes, il est tronqué pour le calcul.
     */
    fun calculateDurationInWindow(
        sessions: List<SessionWithSegments>,
        windowStart: Instant,
        windowEnd: Instant,
        now: Instant = Instant.now()
    ): Long {
        var totalMillis = 0L
        
        for (sessionWithSegments in sessions) {
            for (segment in sessionWithSegments.segments) {
                val segmentStart = segment.startedAt
                val segmentEnd = segment.endedAt ?: now
                
                // Calcul de l'intersection entre le segment et la fenêtre de temps
                val effectiveStart = if (segmentStart.isAfter(windowStart)) segmentStart else windowStart
                val effectiveEnd = if (segmentEnd.isBefore(windowEnd)) segmentEnd else windowEnd
                
                if (effectiveStart.isBefore(effectiveEnd)) {
                    totalMillis += (effectiveEnd.toEpochMilli() - effectiveStart.toEpochMilli())
                }
            }
        }
        return totalMillis
    }

    /**
     * Transforme une liste de sessions brutes en résumés quotidiens cohérents.
     * Cette méthode règle le bug du "passage à minuit" en découpant correctement
     * les segments qui chevauchent plusieurs jours.
     */
    fun calculateDailySummaries(
        sessions: List<SessionWithSegments>,
        goalCalculator: GoalCalculator,
        zoneId: ZoneId = ZoneId.systemDefault(),
        now: Instant = Instant.now()
    ): List<DailyTrackingSummary> {
        if (sessions.isEmpty()) return emptyList()

        // Déterminer la plage de dates à traiter
        val firstSessionStart = sessions.minOf { it.session.startedAt }
        val startDate = firstSessionStart.atZone(zoneId).toLocalDate()
        val endDate = now.atZone(zoneId).toLocalDate()

        val summaries = mutableListOf<DailyTrackingSummary>()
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

                    // Calcul de l'intersection entre le segment et la fenêtre de temps (le jour)
                    val effectiveStart = if (segmentStart.isAfter(startOfDay)) segmentStart else startOfDay
                    val effectiveEnd = if (segmentEnd.isBefore(endOfDay)) segmentEnd else endOfDay

                    if (effectiveStart.isBefore(effectiveEnd)) {
                        val duration = effectiveEnd.toEpochMilli() - effectiveStart.toEpochMilli()
                        sessionTotalMillis += duration
                        sessionSegments.add(SegmentDaySummary(effectiveStart, effectiveEnd))
                    }
                }

                if (sessionTotalMillis > 0) {
                    dailyTotalMillis += sessionTotalMillis
                    dailySessions.add(SessionDaySummary(
                        sessionId = sessionWithSegments.session.id,
                        totalMillis = sessionTotalMillis,
                        segments = sessionSegments
                    ))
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
