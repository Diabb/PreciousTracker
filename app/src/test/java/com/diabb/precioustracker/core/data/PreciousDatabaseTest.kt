package com.diabb.precioustracker.core.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PreciousDatabaseTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: PreciousDatabase
    private lateinit var dao: WearSessionDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = PreciousDatabase.createInMemory(context)
        dao = db.sessionDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `start pause resume complete lifecycle persists accurate segments`() = runTest {
        val t0 = Instant.parse("2026-11-28T07:00:00Z")
        val t1 = Instant.parse("2026-11-28T11:00:00Z")
        val t2 = Instant.parse("2026-11-28T12:00:00Z")
        val t3 = Instant.parse("2026-11-28T22:00:00Z")

        val id = dao.startNewSession(t0)
        assertTrue(dao.pauseActiveSession(t1))
        assertEquals(SessionState.PAUSED, dao.getActiveSession()?.session?.state)

        assertTrue(dao.resumePausedSession(t2))
        assertEquals(SessionState.ACTIVE, dao.getActiveSession()?.session?.state)

        assertTrue(dao.completeActiveSession(t3))
        assertNull(dao.getActiveSession())

        val all = dao.getAllSessions()
        assertEquals(1, all.size)
        assertEquals(id, all[0].session.id)
        assertEquals(SessionState.COMPLETED, all[0].session.state)
        assertEquals(2, all[0].segments.size)
        assertEquals(t1, all[0].segments[0].endedAt)
        assertEquals(t3, all[0].segments[1].endedAt)
    }

    @Test
    fun `clock rollback during pause resume and finish keeps segments non-overlapping and session end monotonic`() = runTest {
        val tStart = Instant.parse("2026-11-28T08:00:00Z")
        val tPause = Instant.parse("2026-11-28T10:00:00Z")
        val tRolledBackResume = Instant.parse("2026-11-28T09:00:00Z")
        val tRolledBackFinish = Instant.parse("2026-11-28T09:30:00Z")

        dao.startNewSession(tStart)
        assertTrue(dao.pauseActiveSession(tPause))
        assertTrue(dao.resumePausedSession(tRolledBackResume))
        assertTrue(dao.completeActiveSession(tRolledBackFinish))

        val completed = dao.getAllSessions().single()
        assertEquals(SessionState.COMPLETED, completed.session.state)
        assertEquals(tPause, completed.session.endedAt)
        assertEquals(2, completed.segments.size)
        assertEquals(tStart, completed.segments[0].startedAt)
        assertEquals(tPause, completed.segments[0].endedAt)
        assertEquals(tPause, completed.segments[1].startedAt)
        assertEquals(tPause, completed.segments[1].endedAt)
    }

    @Test
    fun `clock rollback when finishing a paused session keeps session end at latest segment end`() = runTest {
        val tStart = Instant.parse("2026-11-28T08:00:00Z")
        val tPause = Instant.parse("2026-11-28T10:00:00Z")
        val tRolledBackFinish = Instant.parse("2026-11-28T09:00:00Z")

        dao.startNewSession(tStart)
        assertTrue(dao.pauseActiveSession(tPause))
        assertTrue(dao.completeActiveSession(tRolledBackFinish))

        val completed = dao.getAllSessions().single()
        assertEquals(tPause, completed.session.endedAt)
    }

    @Test(expected = SQLiteConstraintException::class)
    fun `partial unique index forbids two concurrent non-completed sessions`() = runTest {
        val now = Instant.parse("2026-11-28T07:00:00Z")
        dao.insertSession(WearSessionEntity(state = SessionState.ACTIVE, startedAt = now))
        dao.insertSession(WearSessionEntity(state = SessionState.PAUSED, startedAt = now.plusSeconds(60)))
    }

    @Test
    fun `deleting session cascades its segments`() = runTest {
        val start = Instant.parse("2026-11-28T08:00:00Z")
        val end = Instant.parse("2026-11-28T12:00:00Z")
        val id = dao.insertCompletedSession(start, end, isManual = true)
        assertNotNull(dao.getAllSessions().firstOrNull { it.session.id == id })

        dao.deleteSession(id)
        assertTrue(dao.getAllSessions().isEmpty())
    }

    @Test
    fun `getSessionsEndingAfter excludes prior completed sessions and keeps active or cross-midnight ones`() = runTest {
        val dayStart = Instant.parse("2026-11-28T00:00:00Z")
        dao.insertCompletedSession(
            startedAt = Instant.parse("2026-11-26T08:00:00Z"),
            endedAt = Instant.parse("2026-11-26T23:00:00Z"),
            isManual = true,
        )
        val crossMidnightId = dao.insertCompletedSession(
            startedAt = Instant.parse("2026-11-27T20:00:00Z"),
            endedAt = Instant.parse("2026-11-28T02:00:00Z"),
            isManual = true,
        )
        val activeOldStartId = dao.startNewSession(Instant.parse("2026-11-27T23:00:00Z"))

        val matchingIds = dao.getSessionsEndingAfter(dayStart).map { it.session.id }.toSet()
        assertEquals(setOf(crossMidnightId, activeOldStartId), matchingIds)
    }

    @Test
    fun `getSessionsOverlapping returns only candidates intersecting window`() = runTest {
        dao.insertCompletedSession(
            startedAt = Instant.parse("2026-11-28T06:00:00Z"),
            endedAt = Instant.parse("2026-11-28T08:00:00Z"),
            isManual = true,
        )
        val overlappingId = dao.insertCompletedSession(
            startedAt = Instant.parse("2026-11-28T09:00:00Z"),
            endedAt = Instant.parse("2026-11-28T12:00:00Z"),
            isManual = true,
        )
        dao.insertCompletedSession(
            startedAt = Instant.parse("2026-11-28T13:00:00Z"),
            endedAt = Instant.parse("2026-11-28T15:00:00Z"),
            isManual = true,
        )

        val hits = dao.getSessionsOverlapping(
            start = Instant.parse("2026-11-28T08:00:00Z"),
            end = Instant.parse("2026-11-28T13:00:00Z"),
        )
        assertEquals(listOf(overlappingId), hits.map { it.session.id })
    }

    @Test
    fun `migration 1 to 2 adds nullable abstinenceDays while preserving existing sperm tests`() = runTest {
        val dbFile = File(tempFolder.newFolder(), "migration_1_2.db")
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).apply {
            execSQL(
                "CREATE TABLE IF NOT EXISTS `wear_sessions` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`startedAt` INTEGER NOT NULL, `endedAt` INTEGER, " +
                    "`state` TEXT NOT NULL, `isManual` INTEGER NOT NULL)",
            )
            execSQL("CREATE INDEX IF NOT EXISTS `index_wear_sessions_startedAt` ON `wear_sessions` (`startedAt`)")
            execSQL("CREATE INDEX IF NOT EXISTS `index_wear_sessions_state` ON `wear_sessions` (`state`)")
            execSQL(
                "CREATE TABLE IF NOT EXISTS `wear_segments` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`sessionId` INTEGER NOT NULL, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER, " +
                    "FOREIGN KEY(`sessionId`) REFERENCES `wear_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            execSQL("CREATE INDEX IF NOT EXISTS `index_wear_segments_sessionId` ON `wear_segments` (`sessionId`)")
            execSQL("CREATE INDEX IF NOT EXISTS `index_wear_segments_startedAt` ON `wear_segments` (`startedAt`)")
            execSQL(
                "CREATE TABLE IF NOT EXISTS `sperm_tests` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` INTEGER NOT NULL, " +
                    "`concentrationMillionPerMl` REAL, `mobilityPercent` INTEGER, `note` TEXT NOT NULL)",
            )
            execSQL("CREATE INDEX IF NOT EXISTS `index_sperm_tests_date` ON `sperm_tests` (`date`)")
            execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '2135baaf1f684a5760e4b717bfa18e75')")
            execSQL(
                "INSERT INTO sperm_tests (id, date, concentrationMillionPerMl, mobilityPercent, note) " +
                    "VALUES (1, 1764288000000, 0.5, 10, 'control')",
            )
            version = 1
            close()
        }

        val context = ApplicationProvider.getApplicationContext<Context>()
        val migratedDb = Room.databaseBuilder(context, PreciousDatabase::class.java, dbFile.absolutePath)
            .addMigrations(PreciousDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val migratedTests = migratedDb.spermTestDao().getAll()
            assertEquals(1, migratedTests.size)
            assertEquals(0.5, migratedTests[0].concentrationMillionPerMl!!, 0.001)
            assertEquals(10, migratedTests[0].mobilityPercent)
            assertNull(migratedTests[0].abstinenceDays)
            assertEquals("control", migratedTests[0].note)

            migratedDb.spermTestDao().insert(
                SpermTestEntity(
                    date = Instant.parse("2026-12-01T12:00:00Z"),
                    concentrationMillionPerMl = 0.0,
                    mobilityPercent = 0,
                    abstinenceDays = 7,
                    note = "second",
                ),
            )
            val updated = migratedDb.spermTestDao().getAll()
            assertEquals(2, updated.size)
            assertEquals(7, updated.first { it.note == "second" }.abstinenceDays)
        } finally {
            migratedDb.close()
        }
    }
}
