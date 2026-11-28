package com.diabb.precioustracker.core.backup

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.data.SpermTestDao
import com.diabb.precioustracker.core.data.SpermTestEntity
import com.diabb.precioustracker.core.data.WearSessionDao
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupPayloadV1(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val settings: BackupSettings,
    val sessions: List<BackupSession>,
    val spermTests: List<BackupSpermTest>,
)

@Serializable
data class BackupSettings(
    val goalHours: Int,
    val goalNotifEnabled: Boolean,
    val pauseNotifEnabled: Boolean,
    val morningNotifEnabled: Boolean,
    val morningHour: Int,
    val morningMinute: Int,
    val nextTestOverrideEpochMs: Long? = null,
)

@Serializable
data class BackupSession(
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long?,
    val isManual: Boolean,
    val segments: List<BackupSegment>,
)

@Serializable
data class BackupSegment(
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long?,
)

@Serializable
data class BackupSpermTest(
    val dateEpochMs: Long,
    val concentrationMillionPerMl: Double?,
    val mobilityPercent: Int?,
    val note: String = "",
)

sealed interface BackupOutcome {
    data class Exported(val fileName: String) : BackupOutcome
    data object NothingToExport : BackupOutcome
    data class Restored(val sessionsImported: Int, val spermTestsImported: Int) : BackupOutcome
    data object AlreadyUpToDate : BackupOutcome
    data object NoFileFound : BackupOutcome
    data object InvalidFile : BackupOutcome
}

@Singleton
class BackupManager private constructor(
    private val context: Context,
    private val sessionDao: WearSessionDao,
    private val spermTestDao: SpermTestDao,
    private val preferences: PreferencesStore,
    private val timeSource: TimeSource,
    private val controller: TrackingController,
    private val ioDispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        sessionDao: WearSessionDao,
        spermTestDao: SpermTestDao,
        preferences: PreferencesStore,
        timeSource: TimeSource,
        controller: TrackingController,
    ) : this(context, sessionDao, spermTestDao, preferences, timeSource, controller, Dispatchers.IO)

    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
    }

    suspend fun exportJsonBackup(): BackupOutcome = withContext(ioDispatcher) {
        val sessions = sessionDao.getAllSessions()
        val tests = spermTestDao.getAll()
        if (sessions.isEmpty() && tests.isEmpty()) return@withContext BackupOutcome.NothingToExport

        val now = timeSource.now()
        val settings = preferences.getSettings()
        val payload = BackupPayloadV1(
            exportedAtEpochMs = now.toEpochMilli(),
            settings = BackupSettings(
                goalHours = settings.goalHours,
                goalNotifEnabled = settings.goalNotifEnabled,
                pauseNotifEnabled = settings.pauseNotifEnabled,
                morningNotifEnabled = settings.morningNotifEnabled,
                morningHour = settings.morningHour,
                morningMinute = settings.morningMinute,
                nextTestOverrideEpochMs = settings.nextTestOverride?.toEpochMilli(),
            ),
            sessions = sessions.map { entry ->
                BackupSession(
                    startedAtEpochMs = entry.session.startedAt.toEpochMilli(),
                    endedAtEpochMs = entry.session.endedAt?.toEpochMilli(),
                    isManual = entry.session.isManual,
                    segments = entry.segments.map { seg ->
                        BackupSegment(
                            startedAtEpochMs = seg.startedAt.toEpochMilli(),
                            endedAtEpochMs = seg.endedAt?.toEpochMilli(),
                        )
                    },
                )
            },
            spermTests = tests.map { test ->
                BackupSpermTest(
                    dateEpochMs = test.date.toEpochMilli(),
                    concentrationMillionPerMl = test.concentrationMillionPerMl,
                    mobilityPercent = test.mobilityPercent,
                    note = test.note,
                )
            },
        )
        val encoded = json.encodeToString(payload)
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
            .format(now.atZone(timeSource.zoneId()))
        val fileName = "precious_backup_$stamp.json"
        saveTextToDocumentsAndAppDir(fileName, MIME_JSON, encoded)
        BackupOutcome.Exported(fileName)
    }

    suspend fun restoreLatestJsonBackup(): BackupOutcome = withContext(ioDispatcher) {
        val raw = readLatestTextFile(prefix = "precious_backup_", suffix = ".json")
            ?: return@withContext BackupOutcome.NoFileFound
        importJsonContent(raw)
    }

    suspend fun importJsonContent(rawJson: String): BackupOutcome = withContext(ioDispatcher) {
        val payload = runCatching { json.decodeFromString<BackupPayloadV1>(rawJson) }.getOrNull()
            ?: return@withContext BackupOutcome.InvalidFile
        if (payload.schemaVersion != 1) return@withContext BackupOutcome.InvalidFile

        preferences.applySettings(
            AppSettings(
                goalHours = payload.settings.goalHours,
                goalNotifEnabled = payload.settings.goalNotifEnabled,
                pauseNotifEnabled = payload.settings.pauseNotifEnabled,
                morningNotifEnabled = payload.settings.morningNotifEnabled,
                morningHour = payload.settings.morningHour,
                morningMinute = payload.settings.morningMinute,
                nextTestOverride = payload.settings.nextTestOverrideEpochMs?.let(Instant::ofEpochMilli),
            ),
        )

        val existingStartKeys = sessionDao.getAllSessions()
            .map { it.session.startedAt.toEpochMilli() }
            .toHashSet()
        var importedSessions = 0
        for (session in payload.sessions) {
            if (importBackupSession(session, existingStartKeys)) {
                importedSessions++
            }
        }

        val existingTestKeys = spermTestDao.getAll()
            .map { it.date.toEpochMilli() to it.concentrationMillionPerMl }
            .toHashSet()
        var importedTests = 0
        for (test in payload.spermTests) {
            val key = test.dateEpochMs to test.concentrationMillionPerMl
            if (key in existingTestKeys) continue
            spermTestDao.insert(
                SpermTestEntity(
                    date = Instant.ofEpochMilli(test.dateEpochMs),
                    concentrationMillionPerMl = test.concentrationMillionPerMl,
                    mobilityPercent = test.mobilityPercent,
                    note = test.note,
                ),
            )
            existingTestKeys.add(key)
            importedTests++
        }

        if (importedSessions == 0 && importedTests == 0) {
            BackupOutcome.AlreadyUpToDate
        } else {
            controller.syncAfterMutation()
            BackupOutcome.Restored(importedSessions, importedTests)
        }
    }

    suspend fun exportCsvReport(): BackupOutcome = withContext(ioDispatcher) {
        val sessions = sessionDao.getAllSessions()
        val tests = spermTestDao.getAll()
        if (sessions.isEmpty() && tests.isEmpty()) return@withContext BackupOutcome.NothingToExport

        val now = timeSource.now()
        val zone = timeSource.zoneId()
        val settings = preferences.getSettings()
        val days = WearEngine.computeDailySummaries(sessions, settings.goalHours, now, zone)
        val csv = buildCsv(days, settings.goalHours, tests, zone)

        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
            .format(now.atZone(zone))
        val fileName = "precious_daily_report_$stamp.csv"
        saveTextToDocumentsAndAppDir(fileName, MIME_CSV, csv)
        BackupOutcome.Exported(fileName)
    }

    suspend fun importLatestCsvReport(): BackupOutcome = withContext(ioDispatcher) {
        val raw = readLatestTextFile(prefix = "precious_", suffix = ".csv")
            ?: return@withContext BackupOutcome.NoFileFound
        importCsvContent(raw)
    }

    suspend fun importCsvContent(rawCsv: String): BackupOutcome = withContext(ioDispatcher) {
        val zone = timeSource.zoneId()
        val lines = rawCsv.removePrefix("\uFEFF").lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return@withContext BackupOutcome.InvalidFile

        val existingDates = WearEngine.computeDailySummaries(
            sessions = sessionDao.getAllSessions(),
            goalHours = preferences.getSettings().goalHours,
            now = timeSource.now(),
            zone = zone,
        ).map { it.date }.toHashSet()

        var importedDays = 0
        var importedTests = 0
        var section = CsvSection.DAYS

        for (line in lines) {
            val lower = line.lowercase(Locale.ROOT)
            when {
                lower.startsWith("date,") && lower.contains("concentration") -> section = CsvSection.SPERM
                lower.startsWith("date,") -> section = CsvSection.DAYS
                section == CsvSection.DAYS -> if (importCsvDayLine(line, existingDates, zone)) importedDays++
                section == CsvSection.SPERM -> if (importCsvSpermLine(line, zone)) importedTests++
            }
        }

        if (importedDays == 0 && importedTests == 0) {
            BackupOutcome.AlreadyUpToDate
        } else {
            controller.syncAfterMutation()
            BackupOutcome.Restored(importedDays, importedTests)
        }
    }

    private suspend fun importBackupSession(
        session: BackupSession,
        existingStartKeys: MutableSet<Long>,
    ): Boolean {
        if (session.startedAtEpochMs in existingStartKeys) return false
        val validSegments = session.segments.mapNotNull { seg ->
            val endMs = seg.endedAtEpochMs ?: session.endedAtEpochMs ?: return@mapNotNull null
            if (endMs <= seg.startedAtEpochMs) return@mapNotNull null
            Instant.ofEpochMilli(seg.startedAtEpochMs) to Instant.ofEpochMilli(endMs)
        }
        if (validSegments.isEmpty()) return false
        val start = validSegments.minOf { it.first }
        val end = validSegments.maxOf { it.second }
        sessionDao.insertCompletedSession(
            startedAt = start,
            endedAt = end,
            isManual = session.isManual,
            segments = validSegments,
        )
        existingStartKeys.add(session.startedAtEpochMs)
        return true
    }

    private suspend fun importCsvDayLine(
        line: String,
        existingDates: MutableSet<LocalDate>,
        zone: java.time.ZoneId,
    ): Boolean {
        val parsed = parseDayCsvRow(line) ?: return false
        if (parsed.first in existingDates) return false
        val start = parsed.first.atTime(LocalTime.of(IMPORT_START_HOUR, 0)).atZone(zone).toInstant()
        val end = start.plusSeconds(parsed.second * SECONDS_PER_MINUTE)
        sessionDao.insertCompletedSession(startedAt = start, endedAt = end, isManual = true)
        existingDates.add(parsed.first)
        return true
    }

    private suspend fun importCsvSpermLine(
        line: String,
        zone: java.time.ZoneId,
    ): Boolean {
        val parsed = parseSpermCsvRow(line, zone) ?: return false
        val parsedDate = parsed.date.atZone(zone).toLocalDate()
        val exists = spermTestDao.getAll().any {
            it.date.atZone(zone).toLocalDate() == parsedDate
        }
        if (!exists) {
            spermTestDao.insert(parsed)
        }
        return !exists
    }

    private fun buildCsv(
        days: List<com.diabb.precioustracker.core.domain.DaySummary>,
        goalHours: Int,
        tests: List<SpermTestEntity>,
        zone: java.time.ZoneId,
    ): String = buildString {
        appendLine("Date,Duration (min),Duration (h),Goal (h),Goal Reached")
        days.sortedBy { it.date }.forEach { day ->
            val minutes = day.totalMillis / MILLIS_PER_MINUTE
            val hoursStr = String.format(Locale.US, "%.2f", minutes / MINUTES_PER_HOUR_DOUBLE)
            val reached = if (day.goalReached) "YES" else "NO"
            appendLine("${day.date},$minutes,$hoursStr,$goalHours,$reached")
        }
        if (tests.isNotEmpty()) {
            appendLine()
            appendLine("Date,Concentration (M/mL),Mobility (%)")
            tests.sortedBy { it.date }.forEach { test ->
                val date = test.date.atZone(zone).toLocalDate()
                val conc = test.concentrationMillionPerMl?.let { String.format(Locale.US, "%.2f", it) } ?: ""
                val mob = test.mobilityPercent?.toString() ?: ""
                appendLine("$date,$conc,$mob")
            }
        }
    }

    private fun parseDayCsvRow(line: String): Pair<LocalDate, Long>? {
        val parts = line.split(",")
        val date = parts.getOrNull(0)?.trim()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val minutes = parts.getOrNull(1)?.trim()?.toLongOrNull()?.takeIf { it > 0L }
        return if (date != null && minutes != null) date to minutes else null
    }

    private fun parseSpermCsvRow(line: String, zone: java.time.ZoneId): SpermTestEntity? {
        val parts = line.split(",")
        val date = parts.takeIf { it.size >= MIN_SPERM_CSV_COLUMNS }
            ?.get(0)?.trim()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val conc = parts.getOrNull(1)?.trim()?.toDoubleOrNull()
        val mob = parts.getOrNull(2)?.trim()?.toIntOrNull()
        return if (date != null && (conc != null || mob != null)) {
            SpermTestEntity(
                date = date.atTime(LocalTime.NOON).atZone(zone).toInstant(),
                concentrationMillionPerMl = conc,
                mobilityPercent = mob,
            )
        } else {
            null
        }
    }

    private fun saveTextToDocumentsAndAppDir(fileName: String, mimeType: String, content: String) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/$BACKUP_FOLDER")
        }
        runCatching {
            val uri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
            }
        }.onFailure { Timber.w(it, "MediaStore backup write failed; falling back to app external files") }

        runCatching {
            val dir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
            File(dir, fileName).writeText(content, Charsets.UTF_8)
        }.onFailure { Timber.w(it, "Local export copy failed") }
    }

    private fun readLatestTextFile(prefix: String, suffix: String): String? {
        val mediaContent = readLatestFromMediaStore(prefix, suffix)
        if (mediaContent != null) return mediaContent

        val candidates = listOfNotNull(
            context.getExternalFilesDir(null)?.let { File(it, "exports") },
            context.getExternalFilesDir(null),
        )
        val latest = candidates
            .flatMap { dir -> dir.listFiles()?.toList().orEmpty() }
            .filter { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(suffix) }
            .maxByOrNull { it.lastModified() }
            ?: return null
        return runCatching { latest.readText(Charsets.UTF_8) }.getOrNull()
    }

    private fun readLatestFromMediaStore(prefix: String, suffix: String): String? = runCatching {
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("$prefix%$suffix")
        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        context.contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val id = cursor.getLong(idCol)
            val uri = android.content.ContentUris.withAppendedId(collection, id)
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }
    }.onFailure { Timber.w(it, "MediaStore query failed") }.getOrNull()

    private enum class CsvSection { DAYS, SPERM }

    companion object {
        private const val BACKUP_FOLDER = "PreciousTracker"
        private const val MIME_JSON = "application/json"
        private const val MIME_CSV = "text/csv"
        private const val IMPORT_START_HOUR = 8
        private const val MIN_SPERM_CSV_COLUMNS = 3
        private const val SECONDS_PER_MINUTE = 60L
        private const val MILLIS_PER_MINUTE = 60_000L
        private const val MINUTES_PER_HOUR_DOUBLE = 60.0

        fun forTesting(
            context: Context,
            sessionDao: WearSessionDao,
            spermTestDao: SpermTestDao,
            preferences: PreferencesStore,
            timeSource: TimeSource,
            controller: TrackingController,
            ioDispatcher: CoroutineDispatcher,
        ): BackupManager = BackupManager(
            context = context,
            sessionDao = sessionDao,
            spermTestDao = spermTestDao,
            preferences = preferences,
            timeSource = timeSource,
            controller = controller,
            ioDispatcher = ioDispatcher,
        )
    }
}
