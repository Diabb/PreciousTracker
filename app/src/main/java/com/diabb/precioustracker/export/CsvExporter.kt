package com.diabb.precioustracker.export

import android.content.Context
import com.diabb.precioustracker.data.SessionWithSegments
import com.diabb.precioustracker.data.SpermTestResult
import com.diabb.precioustracker.domain.GoalCalculator
import com.diabb.precioustracker.domain.TrackingCalculator
import com.diabb.precioustracker.domain.time.TimeProvider
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/**
 * Service d'export de données au format CSV respectant la norme RFC 4180 avec entête BOM UTF-8 (\uFEFF)
 * pour la compatibilité Excel Windows et incluant une protection contre les injections de formules (CSV/Formula Injection).
 */
class CsvExporter @Inject constructor(
    private val calculator: TrackingCalculator,
    private val timeProvider: TimeProvider,
) {
    companion object {
        private const val CRLF = "\r\n"
        private const val UTF8_BOM = "\uFEFF"
        private const val MAX_CACHE_FILES = 4 // Limite à 4 anciens + 1 nouveau = 5 fichiers max
    }

    fun exportDailyReport(
        sessions: List<SessionWithSegments>,
        goalHours: Int,
        now: Instant,
        spermTests: List<SpermTestResult> = emptyList(),
        zoneId: ZoneId = timeProvider.zoneId(),
    ): String {
        val csv = StringBuilder(UTF8_BOM)
        val gc = GoalCalculator(goalHours)

        if (sessions.isNotEmpty()) {
            // 1. Découpage par jour calendaire
            val summaries = calculator.calculateDailySummaries(
                sessions = sessions,
                goalCalculator = gc,
                zoneId = zoneId,
                now = now,
                requestedStartDate = sessions.minOf { it.session.startedAt }.atZone(zoneId).toLocalDate(),
            )

            // Metadata
            csv.append(escapeCsvField("metadata")).append(",")
                .append(escapeCsvField("report_type")).append(",")
                .append(escapeCsvField("daily_summaries")).append(CRLF)
            csv.append(escapeCsvField("metadata")).append(",")
                .append(escapeCsvField("export_date")).append(",")
                .append(escapeCsvField(DateTimeFormatter.ISO_LOCAL_DATE.withZone(zoneId).format(now))).append(CRLF)
            csv.append(escapeCsvField("metadata")).append(",")
                .append(escapeCsvField("daily_goal_hours")).append(",")
                .append(escapeCsvField(goalHours)).append(CRLF).append(CRLF)

            // Headers
            csv.append(escapeCsvField("date")).append(",")
                .append(escapeCsvField("total_duration_formatted")).append(",")
                .append(escapeCsvField("total_seconds")).append(",")
                .append(escapeCsvField("goal_reached_percent")).append(",")
                .append(escapeCsvField("is_goal_reached")).append(CRLF)

            summaries.forEach { s ->
                val hours = s.totalMillis / 3600000
                val minutes = (s.totalMillis / 60000) % 60
                val durationFmt = String.format(Locale.US, "%02dh%02d", hours, minutes)
                val progressPercent = (s.progress * 100).toInt()

                csv.append(escapeCsvField(s.date)).append(",")
                    .append(escapeCsvField(durationFmt)).append(",")
                    .append(escapeCsvField(s.totalMillis / 1000)).append(",")
                    .append(escapeCsvField("$progressPercent%")).append(",")
                    .append(escapeCsvField(s.isGoalReached)).append(CRLF)
            }
        } else {
            csv.append(escapeCsvField("metadata")).append(",")
                .append(escapeCsvField("report_type")).append(",")
                .append(escapeCsvField("daily_summaries")).append(CRLF)
            csv.append(escapeCsvField("metadata")).append(",")
                .append(escapeCsvField("export_date")).append(",")
                .append(escapeCsvField(DateTimeFormatter.ISO_LOCAL_DATE.withZone(zoneId).format(now))).append(CRLF)
            csv.append(escapeCsvField("metadata")).append(",")
                .append(escapeCsvField("daily_goal_hours")).append(",")
                .append(escapeCsvField(goalHours)).append(CRLF).append(CRLF)
            csv.append(escapeCsvField("date")).append(",")
                .append(escapeCsvField("total_duration_formatted")).append(",")
                .append(escapeCsvField("total_seconds")).append(",")
                .append(escapeCsvField("goal_reached_percent")).append(",")
                .append(escapeCsvField("is_goal_reached")).append(CRLF)
        }

        // Section Sperm Tests
        csv.append(exportSpermTestsSection(spermTests, zoneId))

        return csv.toString()
    }

    private fun exportSpermTestsSection(
        spermTests: List<SpermTestResult>,
        zoneId: ZoneId,
    ): String {
        val csv = StringBuilder()
        csv.append(CRLF)
        csv.append(escapeCsvField("metadata")).append(",")
            .append(escapeCsvField("section")).append(",")
            .append(escapeCsvField("sperm_tests")).append(CRLF).append(CRLF)

        csv.append(escapeCsvField("test_date")).append(",")
            .append(escapeCsvField("concentration_million_per_ml")).append(",")
            .append(escapeCsvField("mobility_percent")).append(",")
            .append(escapeCsvField("note")).append(",")
            .append(escapeCsvField("created_at")).append(CRLF)

        val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE.withZone(zoneId)
        val dateTimeFormatter = DateTimeFormatter.ISO_INSTANT.withZone(zoneId)

        spermTests.sortedBy { it.date }.forEach { test ->
            csv.append(escapeCsvField(dateFormatter.format(test.date))).append(",")
                .append(escapeCsvField(test.concentrationMillionPerMl)).append(",")
                .append(escapeCsvField(test.mobilityPercent)).append(",")
                .append(escapeCsvField(test.note)).append(",")
                .append(escapeCsvField(dateTimeFormatter.format(test.createdAt))).append(CRLF)
        }
        return csv.toString()
    }

    fun writeToCache(
        context: Context,
        sessions: List<SessionWithSegments>,
        goalHours: Int,
        now: Instant,
        spermTests: List<SpermTestResult> = emptyList(),
        zoneId: ZoneId = timeProvider.zoneId(),
    ): File {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val cutoff = now.toEpochMilli() - 24 * 60 * 60 * 1000L

        // Limite du cache : suppression des fichiers de plus de 24h ou au-delà des MAX_CACHE_FILES
        val existingFiles = exportsDir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
        existingFiles.forEachIndexed { index, f ->
            if (f.lastModified() < cutoff || index >= MAX_CACHE_FILES) {
                f.delete()
            }
        }

        val csv = exportDailyReport(sessions, goalHours, now, spermTests, zoneId)
        val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(zoneId).format(now)
        val file = File(exportsDir, "precious_daily_report_$timestamp.csv")
        file.writeText(csv, Charsets.UTF_8)
        return file
    }

    fun writeToExternal(
        context: Context,
        sessions: List<SessionWithSegments>,
        goalHours: Int,
        now: Instant,
        spermTests: List<SpermTestResult> = emptyList(),
        zoneId: ZoneId = timeProvider.zoneId(),
    ): File {
        val exportsDir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
        val csv = exportDailyReport(sessions, goalHours, now, spermTests, zoneId)
        val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(zoneId).format(now)
        val file = File(exportsDir, "precious_daily_report_$timestamp.csv")
        file.writeText(csv, Charsets.UTF_8)
        return file
    }

    /**
     * Échappe un champ CSV selon la norme RFC 4180 et prévient l'injection de formules (Formula Injection).
     */
    fun escapeCsvField(value: Any?): String {
        val str = value?.toString() ?: ""
        // Protection contre l'injection de formules (OWASP CSV Injection)
        val sanitized = if (str.isNotEmpty() && str[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$str"
        } else {
            str
        }
        val escapedQuotes = sanitized.replace("\"", "\"\"")
        val needsQuoting = escapedQuotes.contains(",") || escapedQuotes.contains("\n") ||
            escapedQuotes.contains("\"") || escapedQuotes.contains("\r")
        return if (needsQuoting) {
            "\"$escapedQuotes\""
        } else {
            escapedQuotes
        }
    }
}
