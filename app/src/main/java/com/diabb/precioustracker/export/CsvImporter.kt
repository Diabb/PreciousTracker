package com.diabb.precioustracker.export

import android.content.Context
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject

/**
 * Résultat du parsing d'un fichier CSV exporté par [CsvExporter].
 */
data class ParsedCsvReport(
    val goalHours: Int? = null,
    val dailyEntries: List<ImportedDailyEntry> = emptyList(),
    val spermTests: List<ImportedSpermTest> = emptyList(),
)

data class ImportedDailyEntry(
    val date: LocalDate,
    val totalSeconds: Long,
)

data class ImportedSpermTest(
    val date: LocalDate,
    val concentrationMillionPerMl: Double?,
    val mobilityPercent: Int?,
    val note: String,
    val createdAt: Instant?,
)

/**
 * Service d'importation des rapports CSV générés par [CsvExporter].
 * Supporte le BOM UTF-8, les champs RFC 4180 entre guillemets et les deux sections
 * (résumés quotidiens + spermogrammes).
 */
class CsvImporter @Inject constructor() {

    companion object {
        private const val UTF8_BOM = '\uFEFF'
        private const val MIN_GOAL_HOURS = 1
        private const val MAX_GOAL_HOURS = 24
        private const val METADATA_COLUMNS = 3
        private const val DAILY_MIN_COLUMNS = 3
        private const val SPERM_MIN_COLUMNS = 3
        private const val SPERM_NOTE_INDEX = 3
        private const val SPERM_CREATED_AT_INDEX = 4
        private const val FORMULA_PREFIX_CHARS = "=+-@\t\r"
    }

    private enum class Section {
        NONE,
        DAILY_SUMMARIES,
        SPERM_TESTS,
    }

    /**
     * Retourne le fichier `.csv` non vide le plus récent dans `files/exports/` ou `files/` de l'application.
     * Chercher aussi dans `files/` évite les soucis de droits lorsque le dossier `exports/` est créé via `adb`.
     */
    fun findLatestCsvFile(context: Context): File? {
        val baseDir = context.getExternalFilesDir(null) ?: return null
        return findLatestCsvInDirectories(
            listOf(File(baseDir, "exports"), baseDir),
        )
    }

    internal fun findLatestCsvInDirectories(directories: List<File>): File? {
        return directories
            .asSequence()
            .filter { it.exists() && it.isDirectory }
            .flatMap { dir -> dir.listFiles()?.asSequence() ?: emptySequence() }
            .filter { it.isFile && it.extension.equals("csv", ignoreCase = true) && it.length() > 0L }
            .maxByOrNull { it.lastModified() }
    }

    fun parse(rawContent: String): ParsedCsvReport {
        val content = rawContent.removePrefix(UTF8_BOM.toString())
        val rows = parseCsvRows(content)

        var goalHours: Int? = null
        var section = Section.NONE
        val dailyByDate = linkedMapOf<LocalDate, Long>()
        val spermTests = mutableListOf<ImportedSpermTest>()

        for (fields in rows.filterNot { row -> row.all { it.isBlank() } }) {
            val first = fields[0].trim()
            when {
                first.equals("metadata", ignoreCase = true) && fields.size >= METADATA_COLUMNS -> {
                    val key = fields[1].trim()
                    val value = fields[2].trim()
                    if (key.equals("daily_goal_hours", ignoreCase = true)) {
                        value.toIntOrNull()?.takeIf { it in MIN_GOAL_HOURS..MAX_GOAL_HOURS }?.let {
                            goalHours = it
                        }
                    }
                }
                first.equals("date", ignoreCase = true) -> section = Section.DAILY_SUMMARIES
                first.equals("test_date", ignoreCase = true) -> section = Section.SPERM_TESTS
                section == Section.DAILY_SUMMARIES -> parseDailyRow(fields)?.let { entry ->
                    dailyByDate[entry.date] = entry.totalSeconds
                }
                section == Section.SPERM_TESTS -> parseSpermTestRow(fields)?.let { spermTests.add(it) }
            }
        }

        val dailyEntries = dailyByDate.entries.map { (date, seconds) ->
            ImportedDailyEntry(date = date, totalSeconds = seconds)
        }
        return ParsedCsvReport(
            goalHours = goalHours,
            dailyEntries = dailyEntries,
            spermTests = spermTests,
        )
    }

    private fun parseDailyRow(fields: List<String>): ImportedDailyEntry? {
        if (fields.size < DAILY_MIN_COLUMNS) return null
        val date = parseLocalDateOrNull(fields[0].trim())
        val seconds = fields[2].trim().toLongOrNull()
        return if (date != null && seconds != null && seconds > 0L) {
            ImportedDailyEntry(date = date, totalSeconds = seconds)
        } else {
            null
        }
    }

    private fun parseSpermTestRow(fields: List<String>): ImportedSpermTest? {
        if (fields.size < SPERM_MIN_COLUMNS) return null
        val date = parseLocalDateOrNull(fields[0].trim()) ?: return null
        val concentration = fields[1].trim().takeIf { it.isNotEmpty() }?.replace(',', '.')?.toDoubleOrNull()
        val mobility = fields[2].trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
        val rawNote = fields.getOrNull(SPERM_NOTE_INDEX)?.let(::unsanitizeFormulaPrefix) ?: ""
        val createdAt = fields.getOrNull(SPERM_CREATED_AT_INDEX)?.trim()?.takeIf { it.isNotEmpty() }?.let {
            parseInstantOrNull(it)
        }
        return ImportedSpermTest(
            date = date,
            concentrationMillionPerMl = concentration,
            mobilityPercent = mobility,
            note = rawNote,
            createdAt = createdAt,
        )
    }

    private fun unsanitizeFormulaPrefix(value: String): String {
        return if (value.length >= 2 && value[0] == '\'' && value[1] in FORMULA_PREFIX_CHARS) {
            value.substring(1)
        } else {
            value
        }
    }

    private fun parseLocalDateOrNull(value: String): LocalDate? = try {
        LocalDate.parse(value)
    } catch (_: DateTimeParseException) {
        null
    }

    private fun parseInstantOrNull(value: String): Instant? = try {
        Instant.parse(value)
    } catch (_: DateTimeParseException) {
        null
    }

    /**
     * Parseur RFC 4180 gérant les guillemets doublés et les retours à la ligne dans les champs cités.
     */
    private fun parseCsvRows(content: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < content.length) {
            val ch = content[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < content.length && content[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.clear()
                    }
                    '\r' -> {
                        if (i + 1 < content.length && content[i + 1] == '\n') {
                            i++
                        }
                        currentRow.add(field.toString())
                        field.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow)
        }
        return rows
    }
}
