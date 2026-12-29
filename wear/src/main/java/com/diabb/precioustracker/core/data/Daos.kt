package com.diabb.precioustracker.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface WearSessionDao {
    @Transaction
    @Query("SELECT * FROM wear_sessions WHERE state IN ('ACTIVE', 'PAUSED') ORDER BY startedAt DESC LIMIT 1")
    fun observeActiveSession(): Flow<SessionWithSegments?>

    @Transaction
    @Query("SELECT * FROM wear_sessions WHERE state IN ('ACTIVE', 'PAUSED') ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActiveSession(): SessionWithSegments?

    @Transaction
    @Query("SELECT * FROM wear_sessions ORDER BY startedAt DESC")
    fun observeAllSessions(): Flow<List<SessionWithSegments>>

    @Transaction
    @Query("SELECT * FROM wear_sessions ORDER BY startedAt DESC")
    suspend fun getAllSessions(): List<SessionWithSegments>

    @Transaction
    @Query("SELECT * FROM wear_sessions WHERE endedAt IS NULL OR endedAt > :since ORDER BY startedAt DESC")
    fun observeSessionsEndingAfter(since: Instant): Flow<List<SessionWithSegments>>

    @Transaction
    @Query("SELECT * FROM wear_sessions WHERE endedAt IS NULL OR endedAt > :since ORDER BY startedAt DESC")
    suspend fun getSessionsEndingAfter(since: Instant): List<SessionWithSegments>

    @Query("SELECT EXISTS(SELECT 1 FROM wear_sessions WHERE endedAt IS NOT NULL AND endedAt <= :before)")
    fun observeHasSessionsBefore(before: Instant): Flow<Boolean>

    @Transaction
    @Query(
        "SELECT * FROM wear_sessions " +
            "WHERE startedAt < :end AND (endedAt IS NULL OR endedAt > :start) " +
            "ORDER BY startedAt DESC",
    )
    fun observeSessionsOverlapping(start: Instant, end: Instant): Flow<List<SessionWithSegments>>

    @Transaction
    @Query(
        "SELECT * FROM wear_sessions " +
            "WHERE startedAt < :end AND (endedAt IS NULL OR endedAt > :start) " +
            "ORDER BY startedAt DESC",
    )
    suspend fun getSessionsOverlapping(start: Instant, end: Instant): List<SessionWithSegments>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(session: WearSessionEntity): Long

    @Update
    suspend fun updateSession(session: WearSessionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSegment(segment: WearSegmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSegments(segments: List<WearSegmentEntity>)

    @Update
    suspend fun updateSegment(segment: WearSegmentEntity)

    @Query("SELECT * FROM wear_segments WHERE sessionId = :sessionId AND endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun getOpenSegment(sessionId: Long): WearSegmentEntity?

    @Query("DELETE FROM wear_segments WHERE sessionId = :sessionId")
    suspend fun deleteSegmentsForSession(sessionId: Long)

    @Query("DELETE FROM wear_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("DELETE FROM wear_sessions")
    suspend fun deleteAllSessions()

    @Transaction
    suspend fun startNewSession(now: Instant): Long {
        val existing = getActiveSession()
        if (existing != null) return existing.session.id
        val sessionId = insertSession(
            WearSessionEntity(
                startedAt = now,
                state = SessionState.ACTIVE,
                isManual = false,
            ),
        )
        insertSegment(
            WearSegmentEntity(
                sessionId = sessionId,
                startedAt = now,
            ),
        )
        return sessionId
    }

    @Transaction
    suspend fun pauseActiveSession(now: Instant): Boolean {
        val current = getActiveSession() ?: return false
        if (current.session.state != SessionState.ACTIVE) return false
        // Clamp against backward NTP/manual clock shifts to avoid negative durations or inverted segments.
        getOpenSegment(current.session.id)?.let { open ->
            updateSegment(open.copy(endedAt = now.coerceAtLeast(open.startedAt)))
        }
        updateSession(current.session.copy(state = SessionState.PAUSED))
        return true
    }

    @Transaction
    suspend fun resumePausedSession(now: Instant, requestedStart: Instant = now): Boolean {
        val current = getActiveSession() ?: return false
        if (current.session.state != SessionState.PAUSED) return false
        val latestTimestamp = current.segments
            .fold(current.session.startedAt) { acc, seg ->
                acc.coerceAtLeast(seg.endedAt ?: seg.startedAt)
            }
        val upperBound = maxOf(latestTimestamp, now)
        val effectiveStart = requestedStart.coerceIn(latestTimestamp, upperBound)
        insertSegment(
            WearSegmentEntity(
                sessionId = current.session.id,
                startedAt = effectiveStart,
            ),
        )
        updateSession(current.session.copy(state = SessionState.ACTIVE))
        return true
    }

    @Transaction
    suspend fun completeActiveSession(now: Instant): Boolean {
        val current = getActiveSession() ?: return false
        val closedOpenEnd = getOpenSegment(current.session.id)?.let { open ->
            val clampedEnd = now.coerceAtLeast(open.startedAt)
            updateSegment(open.copy(endedAt = clampedEnd))
            clampedEnd
        }
        val latestTimestamp = current.segments
            .fold(current.session.startedAt) { acc, seg ->
                acc.coerceAtLeast(seg.endedAt ?: seg.startedAt)
            }
        val sessionEnd = maxOf(
            now,
            latestTimestamp,
            closedOpenEnd ?: current.session.startedAt,
        )
        updateSession(
            current.session.copy(
                state = SessionState.COMPLETED,
                endedAt = sessionEnd,
            ),
        )
        return true
    }

    @Transaction
    suspend fun insertCompletedSession(
        startedAt: Instant,
        endedAt: Instant,
        isManual: Boolean,
        segments: List<Pair<Instant, Instant>> = listOf(startedAt to endedAt),
    ): Long {
        val sessionId = insertSession(
            WearSessionEntity(
                startedAt = startedAt,
                endedAt = endedAt,
                state = SessionState.COMPLETED,
                isManual = isManual,
            ),
        )
        val entities = segments.map { (segStart, segEnd) ->
            WearSegmentEntity(
                sessionId = sessionId,
                startedAt = segStart,
                endedAt = segEnd,
            )
        }
        insertSegments(entities)
        return sessionId
    }

    @Transaction
    suspend fun applyWearTimeRemoval(sessionIdsToDelete: List<Long>, sessionsToUpdate: List<Pair<WearSessionEntity, List<WearSegmentEntity>>>) {
        for (sessionId in sessionIdsToDelete) {
            deleteSession(sessionId)
        }
        for ((updatedSession, segments) in sessionsToUpdate) {
            updateSession(updatedSession)
            deleteSegmentsForSession(updatedSession.id)
            insertSegments(segments)
        }
    }
}

@Dao
interface SpermTestDao {
    @Query("SELECT * FROM sperm_tests ORDER BY date DESC")
    fun observeAll(): Flow<List<SpermTestEntity>>

    @Query("SELECT * FROM sperm_tests ORDER BY date DESC")
    suspend fun getAll(): List<SpermTestEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(test: SpermTestEntity): Long

    @Query(
        "UPDATE sperm_tests SET date = :date, concentrationMillionPerMl = :conc, " +
            "mobilityPercent = :mob, abstinenceDays = :abst, note = :note WHERE id = :id",
    )
    suspend fun update(id: Long, date: Instant, conc: Double?, mob: Int?, abst: Int?, note: String): Int

    @Query("DELETE FROM sperm_tests WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM sperm_tests")
    suspend fun deleteAll()
}
