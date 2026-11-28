package com.diabb.precioustracker.core.backup

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import androidx.room.withTransaction
import com.diabb.precioustracker.core.data.PreciousDatabase
import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.data.SessionState
import com.diabb.precioustracker.core.data.SessionWithSegments
import com.diabb.precioustracker.core.data.SpermTestDao
import com.diabb.precioustracker.core.data.SpermTestEntity
import com.diabb.precioustracker.core.data.WearSegmentEntity
import com.diabb.precioustracker.core.data.WearSessionDao
import com.diabb.precioustracker.core.data.WearSessionEntity
import com.diabb.precioustracker.core.di.IoDispatcher
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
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
    data object WriteFailed : BackupOutcome
    data class Restored(val sessionsImported: Int, val spermTestsImported: Int) : BackupOutcome
    data object AlreadyUpToDate : BackupOutcome
    data object NoFileFound : BackupOutcome
    data object InvalidFile : BackupOutcome
    data object Cleared : BackupOutcome
}

@Singleton
class BackupManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val database: PreciousDatabase,
    private val sessionDao: WearSessionDao,
    private val spermTestDao: SpermTestDao,
    private val preferences: PreferencesStore,
    private val timeSource: TimeSource,
    private val controller: TrackingController,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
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
                )
            },
        )
        val encoded = json.encodeToString(payload)
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
            .format(now.atZone(timeSource.zoneId()))
        val fileName = "$JSON_BACKUP_PREFIX$stamp$JSON_SUFFIX"
        val saved = saveTextToDocumentsAndAppDir(
            fileName = fileName,
            mimeType = MIME_JSON,
            content = encoded,
            prefix = JSON_BACKUP_PREFIX,
            suffix = JSON_SUFFIX,
        )
        if (saved) BackupOutcome.Exported(fileName) else BackupOutcome.WriteFailed
    }

    suspend fun restoreLatestJsonBackup(): BackupOutcome = withContext(ioDispatcher) {
        val raw = readLatestTextFile(prefix = JSON_BACKUP_PREFIX, suffix = JSON_SUFFIX)
            ?: return@withContext BackupOutcome.NoFileFound
        importJsonContent(raw)
    }

    suspend fun importJsonContent(rawJson: String): BackupOutcome = withContext(ioDispatcher) {
        val payload = runCatching { json.decodeFromString<BackupPayloadV1>(rawJson) }.getOrNull()
            ?: return@withContext BackupOutcome.InvalidFile
        if (payload.schemaVersion != 1) return@withContext BackupOutcome.InvalidFile

        val now = timeSource.now()
        val sanitizedSettings = payload.settings.toSanitizedAppSettings()
        var importedSessions = 0
        var importedTests = 0

        database.withTransaction {
            val existingSessions = sessionDao.getAllSessions().toMutableList()
            val existingStartKeys = existingSessions
                .map { it.session.startedAt.toEpochMilli() }
                .toHashSet()
            for (session in payload.sessions) {
                if (importBackupSession(session, existingStartKeys, existingSessions, now)) {
                    importedSessions++
                }
            }

            val existingTestKeys = spermTestDao.getAll()
                .map { it.date.toEpochMilli() to it.concentrationMillionPerMl }
                .toHashSet()
            for (test in payload.spermTests) {
                val entity = validateBackupSpermTest(test)
                val key = entity?.let { test.dateEpochMs to it.concentrationMillionPerMl }
                if (entity != null && key != null && key !in existingTestKeys) {
                    spermTestDao.insert(entity)
                    existingTestKeys.add(key)
                    importedTests++
                }
            }
        }

        val previousSettings = preferences.getSettings()
        val settingsChanged = previousSettings != sanitizedSettings
        if (settingsChanged) {
            preferences.applySettings(sanitizedSettings)
        }

        when {
            importedSessions > 0 || importedTests > 0 -> {
                controller.syncAfterMutation()
                BackupOutcome.Restored(importedSessions, importedTests)
            }
            settingsChanged -> {
                controller.syncAfterMutation()
                BackupOutcome.AlreadyUpToDate
            }
            else -> BackupOutcome.AlreadyUpToDate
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
        val csv = CsvCodec.encode(days, settings.goalHours, tests, zone)

        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
            .format(now.atZone(zone))
        val fileName = "$CSV_REPORT_PREFIX$stamp$CSV_SUFFIX"
        val saved = saveTextToDocumentsAndAppDir(
            fileName = fileName,
            mimeType = MIME_CSV,
            content = csv,
            prefix = CSV_DISCOVERY_PREFIX,
            suffix = CSV_SUFFIX,
        )
        if (saved) BackupOutcome.Exported(fileName) else BackupOutcome.WriteFailed
    }

    suspend fun importLatestCsvReport(): BackupOutcome = withContext(ioDispatcher) {
        val raw = readLatestTextFile(prefix = CSV_DISCOVERY_PREFIX, suffix = CSV_SUFFIX)
            ?: return@withContext BackupOutcome.NoFileFound
        importCsvContent(raw)
    }

    suspend fun importCsvContent(rawCsv: String): BackupOutcome = withContext(ioDispatcher) {
        val zone = timeSource.zoneId()
        val parsed = CsvCodec.parse(rawCsv, zone)
        val hasAnyParsedRow = parsed.days.isNotEmpty() || parsed.spermTests.isNotEmpty()
        if (!parsed.recognizedHeader && !hasAnyParsedRow) {
            return@withContext BackupOutcome.InvalidFile
        }

        val now = timeSource.now()
        val goalHours = preferences.getSettings().goalHours
        var importedDays = 0
        var importedTests = 0

        database.withTransaction {
            val existingSessions = sessionDao.getAllSessions().toMutableList()
            val existingDates = WearEngine.computeDailySummaries(
                sessions = existingSessions,
                goalHours = goalHours,
                now = now,
                zone = zone,
            ).map { it.date }.toHashSet()

            for ((date, minutes) in parsed.days) {
                if (importCsvDay(date, minutes, existingDates, existingSessions, now, zone)) {
                    importedDays++
                }
            }

            val existingTestDates = spermTestDao.getAll()
                .map { it.date.atZone(zone).toLocalDate() }
                .toHashSet()
            for (test in parsed.spermTests) {
                val testDate = test.date.atZone(zone).toLocalDate()
                if (testDate in existingTestDates) continue
                spermTestDao.insert(test)
                existingTestDates.add(testDate)
                importedTests++
            }
        }

        if (importedDays == 0 && importedTests == 0) {
            BackupOutcome.AlreadyUpToDate
        } else {
            controller.syncAfterMutation()
            BackupOutcome.Restored(importedDays, importedTests)
        }
    }

    private fun BackupSettings.toSanitizedAppSettings(): AppSettings = AppSettings(
        goalHours = goalHours.coerceIn(PreferencesStore.MIN_GOAL_HOURS, PreferencesStore.MAX_GOAL_HOURS),
        goalNotifEnabled = goalNotifEnabled,
        pauseNotifEnabled = pauseNotifEnabled,
        morningNotifEnabled = morningNotifEnabled,
        morningHour = morningHour.coerceIn(0, MAX_HOUR),
        morningMinute = morningMinute.coerceIn(0, MAX_MINUTE),
        nextTestOverride = nextTestOverrideEpochMs?.takeIf { it > 0L }?.let(Instant::ofEpochMilli),
    )

    private fun validateBackupSpermTest(test: BackupSpermTest): SpermTestEntity? {
        if (test.dateEpochMs <= 0L) return null
        val conc = test.concentrationMillionPerMl
        val mob = test.mobilityPercent
        val concValid = conc == null || (conc.isFinite() && conc in 0.0..MAX_CONCENTRATION)
        val mobValid = mob == null || mob in 0..MAX_MOBILITY
        val hasMetric = conc != null || mob != null
        return if (concValid && mobValid && hasMetric) {
            SpermTestEntity(
                date = Instant.ofEpochMilli(test.dateEpochMs),
                concentrationMillionPerMl = conc,
                mobilityPercent = mob,
                note = "",
            )
        } else {
            null
        }
    }

    private suspend fun importBackupSession(
        session: BackupSession,
        existingStartKeys: MutableSet<Long>,
        existingSessions: MutableList<SessionWithSegments>,
        now: Instant,
    ): Boolean {
        val validSegments = if (session.startedAtEpochMs > 0L && session.startedAtEpochMs !in existingStartKeys) {
            validateSegments(session)
        } else {
            null
        }
        val start = validSegments?.minOf { it.first }
        val end = validSegments?.maxOf { it.second }
        if (validSegments == null || start == null || end == null) return false

        val inserted = if (!WearEngine.hasOverlap(start, end, existingSessions, now)) {
            val sessionId = sessionDao.insertCompletedSession(
                startedAt = start,
                endedAt = end,
                isManual = session.isManual,
                segments = validSegments,
            )
            existingStartKeys.add(session.startedAtEpochMs)
            existingSessions.add(
                buildSessionWithSegments(
                    sessionId = sessionId,
                    start = start,
                    end = end,
                    isManual = session.isManual,
                    segments = validSegments,
                ),
            )
            true
        } else {
            false
        }
        return inserted
    }

    private fun validateSegments(session: BackupSession): List<Pair<Instant, Instant>>? {
        val sorted = session.segments.mapNotNull { seg ->
            val endMs = seg.endedAtEpochMs ?: session.endedAtEpochMs
            if (seg.startedAtEpochMs <= 0L || endMs == null || endMs <= seg.startedAtEpochMs) {
                null
            } else {
                Instant.ofEpochMilli(seg.startedAtEpochMs) to Instant.ofEpochMilli(endMs)
            }
        }.sortedBy { it.first }

        if (sorted.isEmpty()) return null
        val hasInternalOverlap = sorted.zipWithNext().any { (prev, next) -> next.first < prev.second }
        return if (hasInternalOverlap) null else sorted
    }

    private suspend fun importCsvDay(
        date: LocalDate,
        minutes: Long,
        existingDates: MutableSet<LocalDate>,
        existingSessions: MutableList<SessionWithSegments>,
        now: Instant,
        zone: ZoneId,
    ): Boolean {
        if (date in existingDates) return false
        val start = date.atTime(LocalTime.of(IMPORT_START_HOUR, 0)).atZone(zone).toInstant()
        val end = start.plusSeconds(minutes * SECONDS_PER_MINUTE)
        if (WearEngine.hasOverlap(start, end, existingSessions, now)) return false

        val sessionId = sessionDao.insertCompletedSession(startedAt = start, endedAt = end, isManual = true)
        existingDates.add(date)
        existingSessions.add(
            buildSessionWithSegments(
                sessionId = sessionId,
                start = start,
                end = end,
                isManual = true,
                segments = listOf(start to end),
            ),
        )
        return true
    }

    private fun buildSessionWithSegments(
        sessionId: Long,
        start: Instant,
        end: Instant,
        isManual: Boolean,
        segments: List<Pair<Instant, Instant>>,
    ): SessionWithSegments = SessionWithSegments(
        session = WearSessionEntity(
            id = sessionId,
            startedAt = start,
            endedAt = end,
            state = SessionState.COMPLETED,
            isManual = isManual,
        ),
        segments = segments.map { (segStart, segEnd) ->
            WearSegmentEntity(sessionId = sessionId, startedAt = segStart, endedAt = segEnd)
        },
    )

    private fun saveTextToDocumentsAndAppDir(
        fileName: String,
        mimeType: String,
        content: String,
        prefix: String,
        suffix: String,
    ): Boolean {
        val mediaSaved = saveToMediaStore(fileName, mimeType, content)
        val localSaved = saveToLocalExports(fileName, content, prefix, suffix)
        return mediaSaved || localSaved
    }

    private fun saveToMediaStore(fileName: String, mimeType: String, content: String): Boolean {
        val resolver = context.contentResolver
        val pendingValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/$BACKUP_FOLDER")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = runCatching {
            resolver.insert(MediaStore.Files.getContentUri("external"), pendingValues)
        }.onFailure { Timber.w(it, "MediaStore insert failed") }.getOrNull() ?: return false

        return runCatching {
            val stream = resolver.openOutputStream(uri) ?: error("Null output stream for $uri")
            stream.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val publishedValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, publishedValues, null, null)
            true
        }.onFailure { error ->
            Timber.w(error, "MediaStore backup write failed; falling back to app external files")
            runCatching { resolver.delete(uri, null, null) }
        }.getOrDefault(false)
    }

    private fun saveToLocalExports(
        fileName: String,
        content: String,
        prefix: String,
        suffix: String,
    ): Boolean = runCatching {
        val baseDir = context.getExternalFilesDir(null) ?: error("External files dir unavailable")
        val dir = File(baseDir, EXPORTS_DIR_NAME)
        check(dir.exists() || dir.mkdirs()) { "Unable to create exports directory" }
        check(dir.isDirectory) { "Exports path is not a directory" }
        File(dir, fileName).writeText(content, Charsets.UTF_8)
        pruneOldLocalExports(dir, prefix, suffix)
        true
    }.onFailure { Timber.w(it, "Local export copy failed") }.getOrDefault(false)

    private fun pruneOldLocalExports(dir: File, prefix: String, suffix: String) {
        dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(suffix) }
            ?.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
            ?.drop(MAX_LOCAL_EXPORTS)
            ?.forEach { old -> runCatching { old.delete() } }
    }

    private fun readLatestTextFile(prefix: String, suffix: String): String? {
        val mediaCandidate = readLatestFromMediaStore(prefix, suffix)
        val localCandidate = readLatestFromLocalExports(prefix, suffix)
        return listOfNotNull(mediaCandidate, localCandidate)
            .maxByOrNull { it.modifiedEpochMs }
            ?.content
    }

    private fun readLatestFromLocalExports(prefix: String, suffix: String): TextCandidate? {
        val candidates = listOfNotNull(
            context.getExternalFilesDir(null)?.let { File(it, EXPORTS_DIR_NAME) },
            context.getExternalFilesDir(null),
        )
        return candidates
            .flatMap { dir -> dir.listFiles()?.toList().orEmpty() }
            .filter { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(suffix) }
            .sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
            .firstNotNullOfOrNull { file ->
                runCatching { file.readText(Charsets.UTF_8) }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { TextCandidate(content = it, modifiedEpochMs = file.lastModified()) }
            }
    }

    private fun readLatestFromMediaStore(prefix: String, suffix: String): TextCandidate? = runCatching {
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        val selectionArgs = arrayOf("$prefix%$suffix")
        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC, ${MediaStore.MediaColumns._ID} DESC"
        var found: TextCandidate? = null
        context.contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            while (cursor.moveToNext() && found == null) {
                val id = cursor.getLong(idCol)
                val modifiedEpochMs = cursor.getLong(dateCol) * MILLIS_PER_SECOND
                val uri = ContentUris.withAppendedId(collection, id)
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
                if (!text.isNullOrBlank()) {
                    found = TextCandidate(content = text, modifiedEpochMs = modifiedEpochMs)
                }
            }
        }
        found
    }.onFailure { Timber.w(it, "MediaStore query failed") }.getOrNull()

    private data class TextCandidate(
        val content: String,
        val modifiedEpochMs: Long,
    )

    companion object {
        private const val BACKUP_FOLDER = "PreciousTracker"
        private const val EXPORTS_DIR_NAME = "exports"
        private const val JSON_BACKUP_PREFIX = "precious_backup_"
        private const val JSON_SUFFIX = ".json"
        private const val CSV_REPORT_PREFIX = "precious_daily_report_"
        private const val CSV_DISCOVERY_PREFIX = "precious_"
        private const val CSV_SUFFIX = ".csv"
        private const val MIME_JSON = "application/json"
        private const val MIME_CSV = "text/csv"
        private const val IMPORT_START_HOUR = 8
        private const val MAX_HOUR = 23
        private const val MAX_MINUTE = 59
        private const val MAX_CONCENTRATION = 500.0
        private const val MAX_MOBILITY = 100
        private const val MAX_LOCAL_EXPORTS = 5
        private const val SECONDS_PER_MINUTE = 60L
        private const val MILLIS_PER_SECOND = 1_000L

        fun forTesting(
            context: Context,
            database: PreciousDatabase,
            sessionDao: WearSessionDao,
            spermTestDao: SpermTestDao,
            preferences: PreferencesStore,
            timeSource: TimeSource,
            controller: TrackingController,
            ioDispatcher: CoroutineDispatcher,
        ): BackupManager = BackupManager(
            context = context,
            database = database,
            sessionDao = sessionDao,
            spermTestDao = spermTestDao,
            preferences = preferences,
            timeSource = timeSource,
            controller = controller,
            ioDispatcher = ioDispatcher,
        )
    }
}
