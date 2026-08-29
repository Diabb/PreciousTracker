package com.example.trackerano.export

import android.content.Context
import com.example.trackerano.data.SessionWithSegments
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

class CsvExporter @Inject constructor() {
    fun exportSessions(sessions: List<SessionWithSegments>): String {
        val csv = StringBuilder("SessionId,SessionStart,SessionEnd,SegmentStart,SegmentEnd\n")
        sessions.forEach { s ->
            s.segments.forEach { seg ->
                csv.append("${s.session.id},${s.session.startedAt},${s.session.endedAt ?: ""},${seg.startedAt},${seg.endedAt ?: ""}\n")
            }
        }
        return csv.toString()
    }

    fun writeToCache(context: Context, sessions: List<SessionWithSegments>): File {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }

        // Purge des exports de plus de 24h
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        exportsDir.listFiles()?.forEach { f ->
            if (f.lastModified() < cutoff) f.delete()
        }

        val csv = exportSessions(sessions)
        val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
            .withZone(ZoneId.systemDefault())
            .format(Instant.now())
        val file = File(exportsDir, "trackerano_export_$timestamp.csv")
        file.writeText(csv)
        return file
    }
}
