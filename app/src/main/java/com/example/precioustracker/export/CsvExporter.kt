package com.example.precioustracker.export

import android.content.Context
import com.example.precioustracker.data.SessionWithSegments
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

class CsvExporter @Inject constructor() {
    fun exportSessions(
        sessions: List<SessionWithSegments>,
        goalHours: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val now = Instant.now()
        val csv = StringBuilder()
        
        // Metadata / Header "Data-Safe"
        csv.append("metadata,schema_version,2\n")
        csv.append("metadata,export_date,${DateTimeFormatter.ISO_LOCAL_DATE.withZone(zoneId).format(now)}\n")
        csv.append("metadata,timezone,${zoneId.id}\n")
        csv.append("metadata,daily_goal_hours,$goalHours\n")
        csv.append("\n") // Spacer
        
        // Column Headers
        csv.append("session_id,session_status,session_start,session_end,segment_start,segment_end,duration_seconds\n")
        
        sessions.forEach { s ->
            s.segments.forEach { seg ->
                val start = seg.startedAt
                val end = seg.endedAt ?: now
                val durationSec = (end.toEpochMilli() - start.toEpochMilli()) / 1000
                
                csv.append("${s.session.id},")
                csv.append("${s.session.status},")
                csv.append("${s.session.startedAt},")
                csv.append("${s.session.endedAt ?: ""},")
                csv.append("$start,")
                csv.append("${seg.endedAt ?: ""},")
                csv.append("$durationSec\n")
            }
        }
        return csv.toString()
    }

    fun writeToCache(context: Context, sessions: List<SessionWithSegments>, goalHours: Int): File {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }

        // Purge des exports de plus de 24h
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        exportsDir.listFiles()?.forEach { f ->
            if (f.lastModified() < cutoff) f.delete()
        }

        val csv = exportSessions(sessions, goalHours)
        val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
            .withZone(ZoneId.systemDefault())
            .format(Instant.now())
        val file = File(exportsDir, "precious_export_$timestamp.csv")
        file.writeText(csv)
        return file
    }
}
