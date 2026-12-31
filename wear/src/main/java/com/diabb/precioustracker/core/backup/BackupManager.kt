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
import com.diabb.precioustracker.shared.backup.toBackupPayload
import com.diabb.precioustracker.shared.domain.DomainValidation
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

typealias BackupPayloadV1 = com.diabb.precioustracker.shared.backup.BackupPayloadV1
typealias BackupSettings = com.diabb.precioustracker.shared.backup.BackupSettings
typealias BackupSession = com.diabb.precioustracker.shared.backup.BackupSession
typealias BackupSegment = com.diabb.precioustracker.shared.backup.BackupSegment
typealias BackupSpermTest = com.diabb.precioustracker.shared.backup.BackupSpermTest

sealed interface BackupOutcome {
    data class Exported(val fileName: String) : BackupOutcome
    data object NothingToExport : BackupOutcome
    data object WriteFailed : BackupOutcome
    data class Restored(val sessionsImported: Int, val spermTestsImported: Int) : BackupOutcome
    data object AlreadyUpToDate : BackupOutcome
    data object SettingsApplied : BackupOutcome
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
        val snapshot = controller.buildCompanionSnapshot()
        if (snapshot.sessions.isEmpty() && snapshot.spermTests.isEmpty()) return@withContext BackupOutcome.NothingToExport

        val now = timeSource.now()
        val payload = snapshot.toBackupPayload(exportedAtEpochMs = now.toEpochMilli())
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
        var importedSessions = 0
        var importedTests = 0
        var replacedSessions = 0

        database.withTransaction {
            val existingSessions = sessionDao.getAllSessions().toMutableList()
            replacedSessions = removeReplacedCompletedSessions(payload.replaceSessionIds, existingSessions)
            val existingStartKeys = existingSessions
                .map { it.session.startedAt.toEpochMilli() }
                .toHashSet()
            for (session in payload.sessions) {
                if (importBackupSession(session, payload.exportedAtEpochMs, existingStartKeys, existingSessions, now)) {
                    importedSessions++
                }
            }

            val existingTestKeys = spermTestDao.getAll()
                .map { Triple(it.date.toEpochMilli(), it.concentrationMillionPerMl, it.mobilityPercent) }
                .toHashSet()
            for (test in payload.spermTests) {
                val entity = validateBackupSpermTest(test)
                val key = entity?.let { Triple(test.dateEpochMs, it.concentrationMillionPerMl, it.mobilityPercent) }
                if (entity != null && key != null && key !in existingTestKeys) {
                    spermTestDao.insert(entity)
                    existingTestKeys.add(key)
                    importedTests++
                }
            }
        }

        val previousSettings = preferences.getSettings()
        val sanitizedSettings = payload.settings.toSanitizedAppSettings(previousSettings)
        val settingsChanged = previousSettings != sanitizedSettings
        if (settingsChanged) {
            preferences.applySettings(sanitizedSettings)
        }

        when {
            importedSessions > 0 || importedTests > 0 || replacedSessions > 0 -> {
                controller.syncAfterMutation()
                BackupOutcome.Restored(importedSessions, importedTests)
            }
            settingsChanged -> {
                controller.syncAfterMutation()
                BackupOutcome.SettingsApplied
            }
            else -> BackupOutcome.AlreadyUpToDate
        }
    }

    private suspend fun removeReplacedCompletedSessions(replaceSessionIds: List<Long>, existingSessions: MutableList<SessionWithSegments>): Int {
        if (replaceSessionIds.isEmpty()) return 0
        val idsToReplace = replaceSessionIds.toHashSet()
        var removed = 0
        val iterator = existingSessions.iterator()
        while (iterator.hasNext()) {
            val existing = iterator.next()
            if (existing.session.id in idsToReplace && existing.session.state == SessionState.COMPLETED) {
                sessionDao.deleteSession(existing.session.id)
                iterator.remove()
                removed++
            }
        }
        return removed
    }

    private fun BackupSettings.toSanitizedAppSettings(fallback: AppSettings): AppSettings {
        val sanitized = DomainValidation.sanitizeBackupSettings(
            backup = this,
            fallback = SnapshotSettings(
                goalHours = fallback.goalHours,
                goalNotifEnabled = fallback.goalNotifEnabled,
                pauseNotifEnabled = fallback.pauseNotifEnabled,
                morningNotifEnabled = fallback.morningNotifEnabled,
                morningHour = fallback.morningHour,
                morningMinute = fallback.morningMinute,
                eveningNotifEnabled = fallback.eveningNotifEnabled,
                eveningHour = fallback.eveningHour,
                eveningMinute = fallback.eveningMinute,
                nextTestOverrideEpochMs = fallback.nextTestOverride?.toEpochMilli(),
            ),
        )
        return AppSettings(
            goalHours = sanitized.goalHours,
            goalNotifEnabled = sanitized.goalNotifEnabled,
            pauseNotifEnabled = sanitized.pauseNotifEnabled,
            morningNotifEnabled = sanitized.morningNotifEnabled,
            morningHour = sanitized.morningHour,
            morningMinute = sanitized.morningMinute,
            eveningNotifEnabled = sanitized.eveningNotifEnabled,
            eveningHour = sanitized.eveningHour,
            eveningMinute = sanitized.eveningMinute,
            nextTestOverride = sanitized.nextTestOverrideEpochMs?.let(Instant::ofEpochMilli),
        )
    }

    private fun validateBackupSpermTest(test: BackupSpermTest): SpermTestEntity? = if (
        DomainValidation.isValidSpermTest(
            dateEpochMs = test.dateEpochMs,
            concentrationMillionPerMl = test.concentrationMillionPerMl,
            mobilityPercent = test.mobilityPercent,
            abstinenceDays = test.abstinenceDays,
        )
    ) {
        SpermTestEntity(
            date = Instant.ofEpochMilli(test.dateEpochMs),
            concentrationMillionPerMl = test.concentrationMillionPerMl,
            mobilityPercent = test.mobilityPercent,
            abstinenceDays = test.abstinenceDays,
            note = DomainValidation.sanitizeNote(test.note),
        )
    } else {
        null
    }

    private suspend fun importBackupSession(
        session: BackupSession,
        exportedAtEpochMs: Long,
        existingStartKeys: MutableSet<Long>,
        existingSessions: MutableList<SessionWithSegments>,
        now: Instant,
    ): Boolean {
        val validSegments = if (session.startedAtEpochMs > 0L && session.startedAtEpochMs !in existingStartKeys) {
            validateSegments(session, exportedAtEpochMs)
        } else {
            null
        }
        val start = validSegments?.minOf { it.first }
        val end = validSegments?.maxOf { it.second }
        if (validSegments == null || start == null || end == null) return false
        if (start.toEpochMilli() in existingStartKeys) return false

        val inserted = if (!WearEngine.hasOverlap(start, end, existingSessions, now)) {
            val sessionId = sessionDao.insertCompletedSession(
                startedAt = start,
                endedAt = end,
                isManual = session.isManual,
                segments = validSegments,
            )
            existingStartKeys.add(session.startedAtEpochMs)
            existingStartKeys.add(start.toEpochMilli())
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

    private fun validateSegments(session: BackupSession, exportedAtEpochMs: Long): List<Pair<Instant, Instant>>? =
        DomainValidation.validateBackupSegments(session, exportedAtEpochMs)?.mapNotNull { seg ->
            val endMs = seg.endedAtEpochMs ?: return@mapNotNull null
            Instant.ofEpochMilli(seg.startedAtEpochMs) to Instant.ofEpochMilli(endMs)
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
        private const val MIME_JSON = "application/json"
        private const val MAX_IMPORT_CHARS = BackupFileStore.DEFAULT_MAX_IMPORT_BYTES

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
