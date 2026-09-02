package com.example.precioustracker.export

import android.content.Context
import com.example.precioustracker.data.SessionWithSegments
import com.example.precioustracker.domain.GoalCalculator
import com.example.precioustracker.domain.TrackingCalculator
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

class CsvExporter @Inject constructor(
    private val calculator: TrackingCalculator
) {
    fun exportDailyReport(
        sessions: List<SessionWithSegments>,
        goalHours: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val now = Instant.now()
        val csv = StringBuilder()
        val gc = GoalCalculator(goalHours)
        
        // 1. Découpage par jour calendaire pour cohérence parfaite avec l'UI (Biais Point 1)
        val summaries = calculator.calculateDailySummaries(
            sessions = sessions,
            goalCalculator = gc,
            zoneId = zoneId,
            now = now,
            requestedStartDate = sessions.minOf { it.session.startedAt }.atZone(zoneId).toLocalDate()
        )

        // Metadata
        csv.append("metadata,report_type,daily_summaries\n")
        csv.append("metadata,export_date,${DateTimeFormatter.ISO_LOCAL_DATE.withZone(zoneId).format(now)}\n")
        csv.append("metadata,daily_goal_hours,$goalHours\n\n")
        
        // Headers
        csv.append("date,total_duration_formatted,total_seconds,goal_reached_percent,is_goal_reached\n")
        
        summaries.forEach { s ->
            val hours = s.totalMillis / 3600000
            val minutes = (s.totalMillis / 60000) % 60
            val durationFmt = String.format(java.util.Locale.US, "%02dh%02d", hours, minutes)
            val progressPercent = (s.progress * 100).toInt()
            
            csv.append("${s.date},")
            csv.append("$durationFmt,")
            csv.append("${s.totalMillis / 1000},")
            csv.append("$progressPercent%,")
            csv.append("${s.isGoalReached}\n")
        }
        
        return csv.toString()
    }

    fun writeToCache(context: Context, sessions: List<SessionWithSegments>, goalHours: Int): File {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        exportsDir.listFiles()?.forEach { f -> if (f.lastModified() < cutoff) f.delete() }

        val csv = exportDailyReport(sessions, goalHours)
        val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneId.systemDefault()).format(Instant.now())
        val file = File(exportsDir, "precious_daily_report_$timestamp.csv")
        file.writeText(csv)
        return file
    }
}
