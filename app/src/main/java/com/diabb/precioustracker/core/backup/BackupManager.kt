package com.diabb.precioustracker.core.backup

import android.content.Context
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
    data class Cleared(val backupsDeleted: Boolean = false) : BackupOutcome
}

@Singleton
class BackupManager private constructor(
    private val fileStore: BackupFileStore,
    private val database: PreciousDatabase,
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
        database: PreciousDatabase,
        sessionDao: WearSessionDao,
        spermTestDao: SpermTestDao,
        preferences: PreferencesStore,
        timeSource: TimeSource,
        controller: TrackingController,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        fileStore = BackupFileStore(context),
        database = database,
        sessionDao = sessionDao,
        spermTestDao = spermTestDao,
        preferences = preferences,
        timeSource = timeSource,
        controller = controller,
        ioDispatcher = ioDispatcher,
    )

    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
    }

    suspend fun deleteAllExportFiles() = withContext(ioDispatcher) {
        fileStore.deleteAllExportFiles()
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
        val saved = fileStore.saveText(
            fileName = fileName,
            mimeType = MIME_JSON,
            content = encoded,
            prefix = JSON_BACKUP_PREFIX,
            suffix = JSON_SUFFIX,
        )
        if (saved) BackupOutcome.Exported(fileName) else BackupOutcome.WriteFailed
    }

    suspend fun restoreLatestJsonBackup(): BackupOutcome = withContext(ioDispatcher) {
        val raw = fileStore.readLatestText(prefix = JSON_BACKUP_PREFIX, suffix = JSON_SUFFIX)
            ?: return@withContext BackupOutcome.NoFileFound
        importJsonContent(raw)
    }

    suspend fun importJsonContent(rawJson: String): BackupOutcome = withContext(ioDispatcher) {
        if (rawJson.length > MAX_IMPORT_CHARS) return@withContext BackupOutcome.InvalidFile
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
        val saved = fileStore.saveText(
            fileName = fileName,
            mimeType = MIME_CSV,
            content = csv,
            prefix = CSV_DISCOVERY_PREFIX,
            suffix = CSV_SUFFIX,
        )
        if (saved) BackupOutcome.Exported(fileName) else BackupOutcome.WriteFailed
    }

    suspend fun importLatestCsvReport(): BackupOutcome = withContext(ioDispatcher) {
        val raw = fileStore.readLatestText(prefix = CSV_DISCOVERY_PREFIX, suffix = CSV_SUFFIX)
            ?: return@withContext BackupOutcome.NoFileFound
        importCsvContent(raw)
    }

    suspend fun importCsvContent(rawCsv: String): BackupOutcome = withContext(ioDispatcher) {
        if (rawCsv.length > MAX_IMPORT_CHARS) return@withContext BackupOutcome.InvalidFile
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

    companion object {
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
        private const val MAX_IMPORT_CHARS = BackupFileStore.DEFAULT_MAX_IMPORT_BYTES
        private const val SECONDS_PER_MINUTE = 60L

        fun forTesting(
            context: Context,
            database: PreciousDatabase,
            sessionDao: WearSessionDao,
            spermTestDao: SpermTestDao,
            preferences: PreferencesStore,
            timeSource: TimeSource,
            controller: TrackingController,
            ioDispatcher: CoroutineDispatcher,
            maxImportBytes: Int = BackupFileStore.DEFAULT_MAX_IMPORT_BYTES,
        ): BackupManager = BackupManager(
            fileStore = BackupFileStore(context, maxImportBytes = maxImportBytes),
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
