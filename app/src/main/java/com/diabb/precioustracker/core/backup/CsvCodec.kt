package com.diabb.precioustracker.core.backup

import com.diabb.precioustracker.core.data.SpermTestEntity
import com.diabb.precioustracker.core.domain.DaySummary
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

internal data class ParsedCsvData(
    val recognizedHeader: Boolean,
    val days: List<Pair<LocalDate, Long>>,
    val spermTests: List<SpermTestEntity>,
)

internal object CsvCodec {
    private const val UTF8_BOM = "\uFEFF"
    private const val MINUTES_PER_HOUR_DOUBLE = 60.0
    private const val MILLIS_PER_MINUTE = 60_000L
    private const val MAX_DAY_MINUTES = 1_440L
    private const val MAX_CONCENTRATION = 500.0
    private const val MAX_MOBILITY = 100
    private const val MIN_SPERM_CSV_COLUMNS = 3
    private val FORMULA_PREFIXES = setOf('=', '+', '-', '@', '\t', '\r')

    private enum class CsvSection { DAYS, SPERM }

    fun encode(
        days: List<DaySummary>,
        goalHours: Int,
        tests: List<SpermTestEntity>,
        zone: ZoneId,
    ): String = buildString {
        append(UTF8_BOM)
        appendLine("Date,Duration (min),Duration (h),Goal (h),Goal Reached")
        days.sortedBy { it.date }.forEach { day ->
            val minutes = day.totalMillis / MILLIS_PER_MINUTE
            val hoursStr = String.format(Locale.US, "%.2f", minutes / MINUTES_PER_HOUR_DOUBLE)
            val reached = if (day.goalReached) "YES" else "NO"
            appendLine(
                listOf(
                    day.date.toString(),
                    minutes.toString(),
                    hoursStr,
                    goalHours.toString(),
                    reached,
                ).joinToString(",") { escapeField(it) },
            )
        }
        if (tests.isNotEmpty()) {
            appendLine()
            appendLine("Date,Concentration (M/mL),Mobility (%)")
            tests.sortedBy { it.date }.forEach { test ->
                val date = test.date.atZone(zone).toLocalDate().toString()
                val conc = test.concentrationMillionPerMl
                    ?.let { String.format(Locale.US, "%.2f", it) }
                    .orEmpty()
                val mob = test.mobilityPercent?.toString().orEmpty()
                appendLine(listOf(date, conc, mob).joinToString(",") { escapeField(it) })
            }
        }
    }

    fun parse(rawCsv: String, zone: ZoneId): ParsedCsvData {
        val lines = rawCsv.removePrefix(UTF8_BOM)
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) {
            return ParsedCsvData(recognizedHeader = false, days = emptyList(), spermTests = emptyList())
        }

        val days = mutableListOf<Pair<LocalDate, Long>>()
        val tests = mutableListOf<SpermTestEntity>()
        var recognizedHeader = false
        var section = CsvSection.DAYS

        for (line in lines) {
            val fields = parseRow(line)
            val first = fields.getOrNull(0)?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val second = fields.getOrNull(1)?.trim()?.lowercase(Locale.ROOT).orEmpty()
            when {
                first == "date" && second.contains("concentration") -> {
                    recognizedHeader = true
                    section = CsvSection.SPERM
                }
                first == "date" -> {
                    recognizedHeader = true
                    section = CsvSection.DAYS
                }
                section == CsvSection.DAYS -> parseDayFields(fields)?.let(days::add)
                else -> parseSpermFields(fields, zone)?.let(tests::add)
            }
        }

        return ParsedCsvData(
            recognizedHeader = recognizedHeader,
            days = days,
            spermTests = tests,
        )
    }

    internal fun escapeField(raw: String): String {
        val trimmedLeading = raw.trimStart()
        val safe = if (trimmedLeading.isNotEmpty() && trimmedLeading.first() in FORMULA_PREFIXES) {
            "'$raw"
        } else {
            raw
        }
        val needsQuotes = safe.any { it == ',' || it == ';' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }

    internal fun parseRow(line: String): List<String> {
        val delimiter = detectDelimiter(line)
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (inQuotes) {
                if (ch == '"' && i + 1 < line.length && line[i + 1] == '"') {
                    current.append('"')
                    i++
                } else if (ch == '"') {
                    inQuotes = false
                } else {
                    current.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        result.add(current.toString().trim())
                        current.setLength(0)
                    }
                    else -> current.append(ch)
                }
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    private fun detectDelimiter(line: String): Char {
        var inQuotes = false
        var hasSemicolon = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (!inQuotes && ch == ';') {
                hasSemicolon = true
                break
            }
            i++
        }
        return if (hasSemicolon) ';' else ','
    }

    private fun parseDayFields(fields: List<String>): Pair<LocalDate, Long>? {
        val date = fields.getOrNull(0)?.trim()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val minutes = fields.getOrNull(1)?.trim()?.toLongOrNull()?.takeIf { it in 1L..MAX_DAY_MINUTES }
        return if (date != null && minutes != null) date to minutes else null
    }

    private fun parseSpermFields(fields: List<String>, zone: ZoneId): SpermTestEntity? {
        if (fields.size < MIN_SPERM_CSV_COLUMNS) return null
        val date = fields[0].trim().let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val concRaw = fields[1].trim()
        val mobRaw = fields[2].trim()
        val conc = parseDecimalOrNull(concRaw)
        val mob = mobRaw.toIntOrNull()
        val concValid = concRaw.isEmpty() || (conc != null && conc in 0.0..MAX_CONCENTRATION)
        val mobValid = mobRaw.isEmpty() || (mob != null && mob in 0..MAX_MOBILITY)
        val hasMetric = conc != null || mob != null
        return if (concValid && mobValid && hasMetric) {
            SpermTestEntity(
                date = date.atTime(LocalTime.NOON).atZone(zone).toInstant(),
                concentrationMillionPerMl = conc,
                mobilityPercent = mob,
                note = "",
            )
        } else {
            null
        }
    }

    private fun parseDecimalOrNull(raw: String): Double? {
        if (raw.isEmpty()) return null
        return raw.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
    }
}
