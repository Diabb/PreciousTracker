package com.diabb.precioustracker.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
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
@Config(sdk = [34], application = Application::class)
class TrackingDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: TrackingDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.trackingDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun startSessionTransaction_createsTrackingSessionWithFirstSegment() = runTest {
        val now = Instant.parse("2026-08-25T08:00:00Z")
        val sessionId = dao.startSessionTransaction(now)

        val session = dao.getSessionById(sessionId)
        assertNotNull(session)
        assertEquals(SessionStatus.TRACKING, session?.status)

        val activeSegment = dao.getActiveSegment(sessionId)
        assertNotNull(activeSegment)
        assertEquals(now, activeSegment?.startedAt)
        assertNull(activeSegment?.endedAt)
    }

    @Test
    fun startSessionTransaction_onExistingTracking_returnsSameSessionId() = runTest {
        val now = Instant.parse("2026-08-25T08:00:00Z")
        val firstId = dao.startSessionTransaction(now)
        val secondId = dao.startSessionTransaction(now.plusSeconds(60))

        assertEquals(firstId, secondId)
    }

    @Test
    fun pauseSessionTransaction_closesActiveSegmentAndSetsPaused() = runTest {
        val start = Instant.parse("2026-08-25T08:00:00Z")
        val sessionId = dao.startSessionTransaction(start)
        val pauseTime = Instant.parse("2026-08-25T12:00:00Z")

        dao.pauseSessionTransaction(sessionId, pauseTime)

        val session = dao.getSessionById(sessionId)
        assertEquals(SessionStatus.PAUSED, session?.status)
        val segment = dao.getActiveSegment(sessionId)
        assertNull(segment)
        val segments = dao.getSegmentsForSession(sessionId).first()
        assertEquals(1, segments.size)
        assertEquals(pauseTime, segments[0].endedAt)
    }

    @Test
    fun resumeSessionTransaction_createsNewSegmentAndSetsTracking() = runTest {
        val start = Instant.parse("2026-08-25T08:00:00Z")
        val sessionId = dao.startSessionTransaction(start)
        dao.pauseSessionTransaction(sessionId, Instant.parse("2026-08-25T12:00:00Z"))
        val resumeTime = Instant.parse("2026-08-25T14:00:00Z")

        dao.resumeSessionTransaction(sessionId, resumeTime)

        val session = dao.getSessionById(sessionId)
        assertEquals(SessionStatus.TRACKING, session?.status)
        val segments = dao.getSegmentsForSession(sessionId).first()
        assertEquals(2, segments.size)
        assertEquals(resumeTime, segments[1].startedAt)
        assertNull(segments[1].endedAt)
    }

    @Test
    fun stopSessionTransaction_closesSegmentAndSetsCompleted() = runTest {
        val start = Instant.parse("2026-08-25T08:00:00Z")
        val sessionId = dao.startSessionTransaction(start)
        val stopTime = Instant.parse("2026-08-25T18:00:00Z")

        dao.stopSessionTransaction(sessionId, stopTime)

        val session = dao.getSessionById(sessionId)
        assertEquals(SessionStatus.COMPLETED, session?.status)
        assertEquals(stopTime, session?.endedAt)
        assertNull(dao.getActiveSegment(sessionId))
    }

    @Test
    fun startSessionTransaction_onPausedSession_resumesAndReturnsSameId() = runTest {
        val start = Instant.parse("2026-08-25T08:00:00Z")
        val sessionId = dao.startSessionTransaction(start)
        dao.pauseSessionTransaction(sessionId, Instant.parse("2026-08-25T12:00:00Z"))
        val resumeTime = Instant.parse("2026-08-25T14:00:00Z")

        val returnedId = dao.startSessionTransaction(resumeTime)

        assertEquals(sessionId, returnedId)
        val session = dao.getSessionById(sessionId)
        assertEquals(SessionStatus.TRACKING, session?.status)
        val segments = dao.getSegmentsForSession(sessionId).first()
        assertEquals(2, segments.size)
    }

    @Test
    fun startSessionTransaction_truncatesManualSegmentStraddlingNow() = runTest {
        val manualStart = Instant.parse("2026-08-25T08:00:00Z")
        val manualEnd = Instant.parse("2026-08-25T09:00:00Z")
        val manualSessionId = dao.insertManualSessionTransaction(manualStart, manualEnd, manualStart)

        val liveStart = Instant.parse("2026-08-25T08:30:00Z")
        val sessionId = dao.startSessionTransaction(liveStart)

        val manualSegments = dao.getSegmentsForSession(manualSessionId).first()
        assertEquals(1, manualSegments.size)
        assertEquals(manualStart, manualSegments[0].startedAt)
        assertEquals(liveStart, manualSegments[0].endedAt)

        val activeSegment = dao.getActiveSegment(sessionId)
        assertNotNull(activeSegment)
        assertEquals(liveStart, activeSegment?.startedAt)
        assertNull(activeSegment?.endedAt)
    }

    @Test
    fun insertManualSessionTransaction_createsCompletedSessionWithOneSegment() = runTest {
        val start = Instant.parse("2026-08-25T08:00:00Z")
        val end = Instant.parse("2026-08-25T14:00:00Z")
        val now = Instant.parse("2026-08-25T15:00:00Z")

        val sessionId = dao.insertManualSessionTransaction(start, end, now)

        val session = dao.getSessionById(sessionId)
        assertNotNull(session)
        assertEquals(SessionStatus.COMPLETED, session?.status)
        assertEquals(start, session?.startedAt)
        assertEquals(end, session?.endedAt)
        val segments = dao.getSegmentsForSession(sessionId).first()
        assertEquals(1, segments.size)
        assertEquals(start, segments[0].startedAt)
        assertEquals(end, segments[0].endedAt)
    }

    @Test
    fun stopSessionTransaction_onCompletedSession_isNoOp() = runTest {
        val start = Instant.parse("2026-08-25T08:00:00Z")
        val sessionId = dao.startSessionTransaction(start)
        val stopTime = Instant.parse("2026-08-25T18:00:00Z")
        dao.stopSessionTransaction(sessionId, stopTime)

        dao.stopSessionTransaction(sessionId, stopTime.plusSeconds(3600))

        val session = dao.getSessionById(sessionId)
        assertEquals(SessionStatus.COMPLETED, session?.status)
        assertEquals(stopTime, session?.endedAt)
    }

    @Test
    fun deleteSessionById_removesSessionAndCascadesSegments() = runTest {
        val sessionId = dao.startSessionTransaction(Instant.parse("2026-08-25T08:00:00Z"))
        dao.pauseSessionTransaction(sessionId, Instant.parse("2026-08-25T12:00:00Z"))

        dao.deleteSessionById(sessionId)

        assertNull(dao.getSessionById(sessionId))
        assertTrue(dao.getSegmentsForSession(sessionId).first().isEmpty())
    }

    @Test
    fun getAllActiveSessions_returnsOnlyTrackingAndPaused() = runTest {
        dao.startSessionTransaction(Instant.parse("2026-08-25T08:00:00Z"))
        val active = dao.getAllActiveSessions()

        assertEquals(1, active.size)
        assertTrue(active[0].status == SessionStatus.TRACKING || active[0].status == SessionStatus.PAUSED)
    }

    @Test
    fun getSessionsWithSegmentsOverlapping_excludesAdjacentSessionEndingAtStart() = runTest {
        val start1 = Instant.parse("2026-08-25T08:00:00Z")
        val boundary = Instant.parse("2026-08-25T12:00:00Z")
        val end2 = Instant.parse("2026-08-25T16:00:00Z")
        dao.insertManualSessionTransaction(start1, boundary, boundary)

        val overlapping = dao.getSessionsWithSegmentsOverlapping(boundary, end2).first()

        assertTrue(overlapping.isEmpty())
    }
}
