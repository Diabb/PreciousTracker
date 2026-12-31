package com.diabb.precioustracker.core.backup

import android.content.ContentResolver
import android.content.Context
import android.content.ContextWrapper
import com.diabb.precioustracker.FakeTimeSource
import com.diabb.precioustracker.PreciousTestRule
import com.diabb.precioustracker.core.data.PreciousDatabase
import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.data.SessionState
import com.diabb.precioustracker.core.domain.TrackingController
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BackupManagerTest {
    @get:Rule
    val harness = PreciousTestRule(prefsFileName = "backup_prefs.preferences_pb")

    private val context: Context get() = harness.context
    private val db: PreciousDatabase get() = harness.db
    private val prefs: PreferencesStore get() = harness.prefs
    private val timeSource: FakeTimeSource get() = harness.timeSource
    private val controller: TrackingController get() = harness.controller
    private val dispatcher: TestDispatcher get() = harness.dispatcher
    private lateinit var backupManager: BackupManager

    @Before
    fun setUp() {
        backupManager = BackupManager.forTesting(
            context = context,
            database = db,
            sessionDao = db.sessionDao(),
            spermTestDao = db.spermTestDao(),
            preferences = prefs,
            timeSource = timeSource,
            controller = controller,
            ioDispatcher = dispatcher,
        )
    }

    @After
    fun tearDown() {
        File(context.getExternalFilesDir(null), "exports").deleteRecursively()
    }

    @Test
    fun `json export and restore preserves sessions tests settings and is idempotent`() = runTest {
        controller.setGoalHours(16)
        controller.start()
        timeSource.advanceHours(3)
        controller.pause()
        timeSource.advanceHours(1)
        controller.resume()
        timeSource.advanceHours(4)
        controller.finish()
        controller.addSpermTest(
            date = Instant.parse("2026-10-01T12:00:00Z"),
            concentrationMillionPerMl = 0.7,
            mobilityPercent = 15,
            note = "fasting morning sample",
        )

        val exported = backupManager.exportJsonBackup()
        assertTrue(exported is BackupOutcome.Exported)
        val fileName = (exported as BackupOutcome.Exported).fileName
        val savedJson = File(File(context.getExternalFilesDir(null), "exports"), fileName).readText()

        controller.clearAll()
        controller.setGoalHours(12)
        assertTrue(db.sessionDao().getAllSessions().isEmpty())

        val restored = backupManager.importJsonContent(savedJson)
        assertEquals(BackupOutcome.Restored(sessionsImported = 1, spermTestsImported = 1), restored)
        assertEquals(16, prefs.getSettings().goalHours)
        assertEquals(2, db.sessionDao().getAllSessions().single().segments.size)
        assertEquals("fasting morning sample", db.spermTestDao().getAll().single().note)

        // Second import is idempotent
        assertEquals(BackupOutcome.AlreadyUpToDate, backupManager.importJsonContent(savedJson))
    }

    @Test
    fun `json import skips overlapping sessions and out of range sperm tests`() = runTest {
        controller.start() // 2026-11-28T09:00:00Z
        timeSource.advanceHours(4) // 13:00:00Z
        controller.finish()

        val existingStart = Instant.parse("2026-11-28T10:00:00Z").toEpochMilli()
        val existingEnd = Instant.parse("2026-11-28T12:00:00Z").toEpochMilli()
        val validStart = Instant.parse("2026-11-27T10:00:00Z").toEpochMilli()
        val validEnd = Instant.parse("2026-11-27T14:00:00Z").toEpochMilli()

        val payload = BackupPayloadV1(
            exportedAtEpochMs = timeSource.now().toEpochMilli(),
            settings = BackupSettings(
                goalHours = 99,
                goalNotifEnabled = true,
                pauseNotifEnabled = true,
                morningNotifEnabled = false,
                morningHour = 25,
                morningMinute = 90,
            ),
            sessions = listOf(
                BackupSession(
                    startedAtEpochMs = existingStart,
                    endedAtEpochMs = existingEnd,
                    isManual = true,
                    segments = listOf(BackupSegment(existingStart, existingEnd)),
                ),
                BackupSession(
                    startedAtEpochMs = validStart,
                    endedAtEpochMs = validEnd,
                    isManual = true,
                    segments = listOf(BackupSegment(validStart, validEnd)),
                ),
            ),
            spermTests = listOf(
                BackupSpermTest(
                    dateEpochMs = Instant.parse("2026-10-01T12:00:00Z").toEpochMilli(),
                    concentrationMillionPerMl = -1.0,
                    mobilityPercent = 20,
                    note = "ignored",
                ),
                BackupSpermTest(
                    dateEpochMs = Instant.parse("2026-10-02T12:00:00Z").toEpochMilli(),
                    concentrationMillionPerMl = 1.2,
                    mobilityPercent = 150,
                    note = "ignored",
                ),
                BackupSpermTest(
                    dateEpochMs = Instant.parse("2026-10-03T12:00:00Z").toEpochMilli(),
                    concentrationMillionPerMl = 1.2,
                    mobilityPercent = 35,
                    note = "  kept note  ",
                ),
            ),
        )

        val outcome = backupManager.importJsonContent(Json.encodeToString(payload))
        assertEquals(BackupOutcome.Restored(sessionsImported = 1, spermTestsImported = 1), outcome)
        assertEquals(24, prefs.getSettings().goalHours)
        assertEquals(23, prefs.getSettings().morningHour)
        assertEquals(59, prefs.getSettings().morningMinute)
        assertEquals("kept note", db.spermTestDao().getAll().single().note)
    }

    @Test
    fun `json import truncates overly long sperm test notes`() = runTest {
        val payload = BackupPayloadV1(
            exportedAtEpochMs = timeSource.now().toEpochMilli(),
            settings = BackupSettings(
                goalHours = 15,
                goalNotifEnabled = true,
                pauseNotifEnabled = true,
                morningNotifEnabled = false,
                morningHour = 8,
                morningMinute = 0,
            ),
            sessions = emptyList(),
            spermTests = listOf(
                BackupSpermTest(
                    dateEpochMs = Instant.parse("2026-10-05T12:00:00Z").toEpochMilli(),
                    concentrationMillionPerMl = 2.0,
                    mobilityPercent = 40,
                    note = "n".repeat(5_000),
                ),
            ),
        )

        val outcome = backupManager.importJsonContent(Json.encodeToString(payload))
        assertEquals(BackupOutcome.Restored(sessionsImported = 0, spermTestsImported = 1), outcome)
        assertEquals(1_000, db.spermTestDao().getAll().single().note.length)
    }

    @Test
    fun `json import applying only settings returns SettingsApplied then AlreadyUpToDate`() = runTest {
        val payload = BackupPayloadV1(
            exportedAtEpochMs = timeSource.now().toEpochMilli(),
            settings = BackupSettings(
                goalHours = 18,
                goalNotifEnabled = false,
                pauseNotifEnabled = true,
                morningNotifEnabled = true,
                morningHour = 6,
                morningMinute = 30,
            ),
            sessions = emptyList(),
            spermTests = emptyList(),
        )

        assertEquals(BackupOutcome.SettingsApplied, backupManager.importJsonContent(Json.encodeToString(payload)))
        assertEquals(18, prefs.getSettings().goalHours)
        assertFalse(prefs.getSettings().goalNotifEnabled)
        assertTrue(prefs.getSettings().morningNotifEnabled)
        assertEquals(6, prefs.getSettings().morningHour)
        assertEquals(30, prefs.getSettings().morningMinute)

        assertEquals(BackupOutcome.AlreadyUpToDate, backupManager.importJsonContent(Json.encodeToString(payload)))
    }

    @Test
    fun `json export prunes local exports to 5 most recent files`() = runTest {
        controller.start()
        timeSource.advanceHours(1)
        controller.finish()

        repeat(7) {
            timeSource.advanceHours(1)
            val result = backupManager.exportJsonBackup()
            assertTrue(result is BackupOutcome.Exported)
        }

        val exportDir = File(context.getExternalFilesDir(null), "exports")
        val jsonFiles = exportDir.listFiles { f -> f.name.startsWith("precious_backup_") && f.name.endsWith(".json") }
        assertEquals(5, jsonFiles?.size)
    }

    @Test
    fun `export returns WriteFailed when storage locations are unavailable`() = runTest {
        controller.start()
        timeSource.advanceHours(1)
        controller.finish()

        val blockingFile = harness.newTempFile("not_a_dir")
        val failingResolver = mockk<ContentResolver>(relaxed = true) {
            every { insert(any(), any()) } returns null
        }
        val failingContext = object : ContextWrapper(context) {
            override fun getContentResolver(): ContentResolver = failingResolver
            override fun getExternalFilesDir(type: String?): File = blockingFile
        }
        val failingManager = BackupManager.forTesting(
            context = failingContext,
            database = db,
            sessionDao = db.sessionDao(),
            spermTestDao = db.spermTestDao(),
            preferences = prefs,
            timeSource = timeSource,
            controller = controller,
            ioDispatcher = dispatcher,
        )

        assertEquals(BackupOutcome.WriteFailed, failingManager.exportJsonBackup())
    }

    @Test
    fun `restoreLatestJsonBackup skips blank files and picks latest valid file`() = runTest {
        val exportDir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
        val payload = BackupPayloadV1(
            exportedAtEpochMs = timeSource.now().toEpochMilli(),
            settings = BackupSettings(
                goalHours = 14,
                goalNotifEnabled = true,
                pauseNotifEnabled = false,
                morningNotifEnabled = true,
                morningHour = 7,
                morningMinute = 45,
            ),
            sessions = emptyList(),
            spermTests = listOf(
                BackupSpermTest(
                    dateEpochMs = Instant.parse("2026-10-10T12:00:00Z").toEpochMilli(),
                    concentrationMillionPerMl = 0.8,
                    mobilityPercent = 25,
                ),
            ),
        )
        val validFile = File(exportDir, "precious_backup_20261128_090000.json").apply {
            writeText(Json.encodeToString(payload))
            setLastModified(1_000_000L)
        }
        File(exportDir, "precious_backup_20261128_100000.json").apply {
            writeText("   ")
            setLastModified(2_000_000L)
        }
        assertTrue(validFile.exists())

        val outcome = backupManager.restoreLatestJsonBackup()
        assertEquals(BackupOutcome.Restored(sessionsImported = 0, spermTestsImported = 1), outcome)
        assertEquals(14, prefs.getSettings().goalHours)
    }

    @Test
    fun `restoreLatestJsonBackup ignores files exceeding maxImportBytes`() = runTest {
        val exportDir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
        File(exportDir, "precious_backup_20261128_120000.json").writeText("x".repeat(512))

        val boundedManager = BackupManager.forTesting(
            context = context,
            database = db,
            sessionDao = db.sessionDao(),
            spermTestDao = db.spermTestDao(),
            preferences = prefs,
            timeSource = timeSource,
            controller = controller,
            ioDispatcher = dispatcher,
            maxImportBytes = 128,
        )

        assertEquals(BackupOutcome.NoFileFound, boundedManager.restoreLatestJsonBackup())
        assertEquals(BackupOutcome.InvalidFile, boundedManager.importJsonContent("x".repeat(3 * 1024 * 1024)))
    }

    @Test
    fun `invalid json returns InvalidFile`() = runTest {
        assertEquals(BackupOutcome.InvalidFile, backupManager.importJsonContent("{not valid json"))
    }

    @Test
    fun `json export and import preserve abstinenceDays and evening reminder settings`() = runTest {
        prefs.setEveningNotifEnabled(true)
        prefs.setEveningReminderTime(21, 45)
        controller.addSpermTest(
            date = Instant.parse("2026-10-12T12:00:00Z"),
            concentrationMillionPerMl = 0.3,
            mobilityPercent = 5,
            abstinenceDays = 7,
            note = "clinic",
        )

        val exported = backupManager.exportJsonBackup()
        assertTrue(exported is BackupOutcome.Exported)

        controller.clearAll()
        prefs.setEveningNotifEnabled(false)
        prefs.setEveningReminderTime(20, 0)

        val restored = backupManager.restoreLatestJsonBackup()
        assertEquals(BackupOutcome.Restored(sessionsImported = 0, spermTestsImported = 1), restored)
        val restoredTest = db.spermTestDao().getAll().single()
        assertEquals(7, restoredTest.abstinenceDays)
        assertEquals("clinic", restoredTest.note)
        val restoredSettings = prefs.getSettings()
        assertTrue(restoredSettings.eveningNotifEnabled)
        assertEquals(21, restoredSettings.eveningHour)
        assertEquals(45, restoredSettings.eveningMinute)
    }

    @Test
    fun `legacy json without abstinenceDays or evening fields restores with defaults`() = runTest {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAtEpochMs": 1764324000000,
              "settings": {
                "goalHours": 16,
                "goalNotifEnabled": true,
                "pauseNotifEnabled": true,
                "morningNotifEnabled": false,
                "morningHour": 8,
                "morningMinute": 0
              },
              "sessions": [],
              "spermTests": [
                {
                  "dateEpochMs": 1760270400000,
                  "concentrationMillionPerMl": 0.9,
                  "mobilityPercent": 15
                }
              ]
            }
        """.trimIndent()

        val outcome = backupManager.importJsonContent(legacyJson)
        assertEquals(BackupOutcome.Restored(sessionsImported = 0, spermTestsImported = 1), outcome)
        val test = db.spermTestDao().getAll().single()
        assertEquals(null, test.abstinenceDays)
        assertFalse(prefs.getSettings().eveningNotifEnabled)
        assertEquals(21, prefs.getSettings().eveningHour)
    }

    @Test
    fun `legacy backup with different settings applies present fields and preserves local evening settings`() = runTest {
        prefs.setGoalHours(15)
        prefs.setMorningNotifEnabled(true)
        prefs.setMorningReminderTime(7, 30)
        prefs.setEveningNotifEnabled(true)
        prefs.setEveningReminderTime(22, 15)

        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAtEpochMs": 1764324000000,
              "settings": {
                "goalHours": 18,
                "goalNotifEnabled": false,
                "pauseNotifEnabled": false,
                "morningNotifEnabled": false,
                "morningHour": 9,
                "morningMinute": 5
              },
              "sessions": [],
              "spermTests": []
            }
        """.trimIndent()

        assertEquals(BackupOutcome.SettingsApplied, backupManager.importJsonContent(legacyJson))
        val updated = prefs.getSettings()
        assertEquals(18, updated.goalHours)
        assertFalse(updated.goalNotifEnabled)
        assertFalse(updated.pauseNotifEnabled)
        assertFalse(updated.morningNotifEnabled)
        assertEquals(9, updated.morningHour)
        assertEquals(5, updated.morningMinute)
        // Omitted v2.1 fields must not overwrite user's configured evening reminder
        assertTrue(updated.eveningNotifEnabled)
        assertEquals(22, updated.eveningHour)
        assertEquals(15, updated.eveningMinute)

        // Second import of the same legacy backup is idempotent
        assertEquals(BackupOutcome.AlreadyUpToDate, backupManager.importJsonContent(legacyJson))
    }

    @Test
    fun `modern backup with explicit evening settings overrides local evening settings`() = runTest {
        prefs.setEveningNotifEnabled(true)
        prefs.setEveningReminderTime(22, 15)

        val modernJson = """
            {
              "schemaVersion": 1,
              "exportedAtEpochMs": 1764324000000,
              "settings": {
                "goalHours": 15,
                "goalNotifEnabled": true,
                "pauseNotifEnabled": true,
                "morningNotifEnabled": false,
                "morningHour": 8,
                "morningMinute": 0,
                "eveningNotifEnabled": false,
                "eveningHour": 20,
                "eveningMinute": 30
              },
              "sessions": [],
              "spermTests": []
            }
        """.trimIndent()

        assertEquals(BackupOutcome.SettingsApplied, backupManager.importJsonContent(modernJson))
        val updated = prefs.getSettings()
        assertFalse(updated.eveningNotifEnabled)
        assertEquals(20, updated.eveningHour)
        assertEquals(30, updated.eveningMinute)
        assertEquals(BackupOutcome.AlreadyUpToDate, backupManager.importJsonContent(modernJson))
    }

    @Test
    fun `session completed after clock rollback exports and re-imports cleanly`() = runTest {
        timeSource.current = Instant.parse("2026-11-28T08:00:00Z")
        controller.start()
        timeSource.current = Instant.parse("2026-11-28T10:00:00Z")
        controller.pause()
        timeSource.current = Instant.parse("2026-11-28T09:00:00Z") // clock rollback
        controller.resume()
        timeSource.current = Instant.parse("2026-11-28T09:30:00Z")
        controller.finish()

        val exported = backupManager.exportJsonBackup()
        assertTrue(exported is BackupOutcome.Exported)
        val fileName = (exported as BackupOutcome.Exported).fileName
        val savedJson = File(File(context.getExternalFilesDir(null), "exports"), fileName).readText()

        controller.clearAll()
        val restored = backupManager.importJsonContent(savedJson)
        assertEquals(BackupOutcome.Restored(sessionsImported = 1, spermTestsImported = 0), restored)
        val restoredSession = db.sessionDao().getAllSessions().single()
        assertEquals(Instant.parse("2026-11-28T08:00:00Z"), restoredSession.session.startedAt)
        assertEquals(Instant.parse("2026-11-28T10:00:00Z"), restoredSession.session.endedAt)
    }

    @Test
    fun `json export during active session preserves worn hours up to export timestamp on restore`() = runTest {
        timeSource.current = Instant.parse("2026-11-28T08:00:00Z")
        controller.start()
        timeSource.advanceHours(3) // 11:00
        controller.pause()
        timeSource.advanceHours(1) // 12:00
        controller.resume()
        timeSource.advanceHours(4) // 16:00 — still ACTIVE during export

        val exported = backupManager.exportJsonBackup()
        assertTrue(exported is BackupOutcome.Exported)
        val fileName = (exported as BackupOutcome.Exported).fileName
        val savedJson = File(File(context.getExternalFilesDir(null), "exports"), fileName).readText()

        controller.clearAll()
        val restored = backupManager.importJsonContent(savedJson)
        assertEquals(BackupOutcome.Restored(sessionsImported = 1, spermTestsImported = 0), restored)

        val restoredSession = db.sessionDao().getAllSessions().single()
        assertEquals(2, restoredSession.segments.size)
        assertEquals(Instant.parse("2026-11-28T08:00:00Z"), restoredSession.session.startedAt)
        assertEquals(Instant.parse("2026-11-28T16:00:00Z"), restoredSession.session.endedAt)
        assertEquals(Instant.parse("2026-11-28T16:00:00Z"), restoredSession.segments.last().endedAt)
    }

    @Test
    fun `json import differentiates sperm tests by mobilityPercent and deduplicates trimmed session start`() = runTest {
        val baseMs = Instant.parse("2026-11-20T08:00:00Z").toEpochMilli()
        val payload = BackupPayloadV1(
            exportedAtEpochMs = timeSource.now().toEpochMilli(),
            settings = BackupSettings(15, true, true, false, 8, 0),
            sessions = listOf(
                BackupSession(baseMs, baseMs + 10_000_000L, true, listOf(BackupSegment(baseMs + 3_600_000L, baseMs + 10_000_000L))),
                BackupSession(baseMs + 3_600_000L, baseMs + 10_000_000L, true, listOf(BackupSegment(baseMs + 3_600_000L, baseMs + 10_000_000L))),
            ),
            spermTests = listOf(
                BackupSpermTest(baseMs, 1.2, 15, 3, "first"),
                BackupSpermTest(baseMs, 1.2, 30, 3, "second"),
                BackupSpermTest(baseMs, 1.2, 15, 3, "duplicate"),
            ),
        )

        val outcome = backupManager.importJsonContent(Json.encodeToString(payload))
        assertEquals(BackupOutcome.Restored(sessionsImported = 1, spermTestsImported = 2), outcome)
        assertEquals(1, db.sessionDao().getAllSessions().size)
        assertEquals(2, db.spermTestDao().getAll().size)
    }

    @Test
    fun `json import atomically replaces completed sessions listed in replaceSessionIds without deleting active session`() = runTest {
        val base = Instant.parse("2026-11-20T08:00:00Z")
        val completedId = db.sessionDao().insertCompletedSession(
            startedAt = base,
            endedAt = base.plusSeconds(4L * 3_600L),
            isManual = false,
            segments = listOf(base to base.plusSeconds(4L * 3_600L)),
        )
        val activeId = db.sessionDao().startNewSession(base.plusSeconds(10L * 3_600L))

        val payload = BackupPayloadV1(
            exportedAtEpochMs = timeSource.now().toEpochMilli(),
            settings = BackupSettings(15, true, true, false, 8, 0),
            sessions = listOf(
                BackupSession(
                    startedAtEpochMs = base.toEpochMilli(),
                    endedAtEpochMs = base.plusSeconds(2L * 3_600L).toEpochMilli(),
                    isManual = true,
                    segments = listOf(BackupSegment(base.toEpochMilli(), base.plusSeconds(2L * 3_600L).toEpochMilli())),
                ),
            ),
            spermTests = emptyList(),
            replaceSessionIds = listOf(completedId, activeId),
        )

        val outcome = backupManager.importJsonContent(Json.encodeToString(payload))
        assertEquals(BackupOutcome.Restored(sessionsImported = 1, spermTestsImported = 0), outcome)
        val remaining = db.sessionDao().getAllSessions()
        assertEquals(2, remaining.size)
        assertTrue(remaining.any { it.session.id == activeId && it.session.state == SessionState.ACTIVE })
        assertTrue(remaining.any { it.session.endedAt == base.plusSeconds(2L * 3_600L) })
        assertFalse(remaining.any { it.session.id == completedId })
    }
}
