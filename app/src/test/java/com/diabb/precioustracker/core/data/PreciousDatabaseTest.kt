package com.diabb.precioustracker.core.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PreciousDatabaseTest {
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
}
