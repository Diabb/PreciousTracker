package com.diabb.precioustracker.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Interface d'accès aux données (DAO) pour la base de données Room.
 * Gère les sessions de suivi et les segments temporels associés.
 */
@Dao
abstract class TrackingDao {
    // Sessions
    @Transaction
    @Query("SELECT * FROM tracking_sessions ORDER BY startedAt DESC")
    abstract fun getAllSessionsWithSegments(): Flow<List<SessionWithSegments>>

    @Query("SELECT * FROM tracking_sessions ORDER BY startedAt DESC")
    abstract fun getAllSessions(): Flow<List<TrackingSession>>

    @Query("SELECT * FROM tracking_sessions WHERE startedAt >= :start AND startedAt < :end ORDER BY startedAt ASC")
    abstract fun getSessionsBetween(start: Instant, end: Instant): Flow<List<TrackingSession>>

    @Query("SELECT * FROM tracking_sessions WHERE status IN ('TRACKING', 'PAUSED') ORDER BY updatedAt DESC LIMIT 1")
    abstract fun getActiveSessionFlow(): Flow<TrackingSession?>

    @Transaction
    @Query("SELECT * FROM tracking_sessions WHERE status IN ('TRACKING', 'PAUSED') ORDER BY updatedAt DESC LIMIT 1")
    abstract fun getActiveSessionWithSegmentsFlow(): Flow<SessionWithSegments?>

    @Query("SELECT * FROM tracking_sessions WHERE status IN ('TRACKING', 'PAUSED') ORDER BY updatedAt DESC LIMIT 1")
    abstract suspend fun getActiveSession(): TrackingSession?

    @Query("SELECT * FROM tracking_sessions WHERE id = :sessionId")
    abstract suspend fun getSessionById(sessionId: Long): TrackingSession?

    @Insert
    abstract suspend fun insertSession(session: TrackingSession): Long

    @Update
    abstract suspend fun updateSession(session: TrackingSession)

    @Query("DELETE FROM tracking_sessions WHERE id = :sessionId")
    abstract suspend fun deleteSessionById(sessionId: Long)

    @Delete
    abstract suspend fun deleteSession(session: TrackingSession)

    // Segments
    @Query("SELECT * FROM tracking_segments WHERE sessionId = :sessionId ORDER BY startedAt ASC")
    abstract fun getSegmentsForSession(sessionId: Long): Flow<List<TrackingSegment>>

    @Query(
        """
        SELECT * FROM tracking_segments 
        WHERE endedAt IS NULL OR endedAt >= :since 
        ORDER BY startedAt ASC
        """,
    )
    abstract fun getRecentSegmentsChronological(since: Instant): Flow<List<TrackingSegment>>

    @Transaction
    @Query(
        """
        SELECT * FROM tracking_sessions 
        WHERE endedAt IS NULL OR endedAt >= :since 
        ORDER BY startedAt ASC
        """,
    )
    abstract fun getRecentSessionsWithSegments(since: Instant): Flow<List<SessionWithSegments>>

    @Insert
    abstract suspend fun insertSegment(segment: TrackingSegment): Long

    @Update
    abstract suspend fun updateSegment(segment: TrackingSegment)

    @Query("SELECT * FROM tracking_segments WHERE sessionId = :sessionId AND endedAt IS NULL LIMIT 1")
    abstract suspend fun getActiveSegment(sessionId: Long): TrackingSegment?

    @Transaction
    @Query(
        """
        SELECT * FROM tracking_sessions 
        WHERE startedAt < :end 
        AND (endedAt IS NULL OR endedAt >= :start) 
        ORDER BY startedAt ASC
        """,
    )
    abstract fun getSessionsWithSegmentsOverlapping(start: Instant, end: Instant): Flow<List<SessionWithSegments>>

    @Transaction
    @Query("SELECT * FROM tracking_sessions WHERE id = :sessionId")
    abstract fun getSessionWithSegments(sessionId: Long): Flow<SessionWithSegments>

    @Query("DELETE FROM tracking_sessions")
    abstract suspend fun deleteAllSessions()

    @Query("DELETE FROM tracking_segments")
    abstract suspend fun deleteAllSegments()

    @Query("SELECT * FROM tracking_sessions WHERE status IN ('TRACKING', 'PAUSED')")
    abstract suspend fun getAllActiveSessions(): List<TrackingSession>

    // Transactional Operations

    /**
     * Démarre une nouvelle session, ou retourne l'ID d'une session active existante.
     *
     * Comportement idempotent (garde-fou contre les doubles sessions actives, renforcé
     * par l'index unique `ON tracking_sessions ((1))`) :
     * - Si une session TRACKING existe → retourne son ID sans rien faire.
     * - Si une session PAUSED existe → la reprend automatiquement et retourne son ID.
     *   (Branche défensive, jamais atteinte via ToggleTrackingUseCase qui route
     *   PAUSED vers resumeSessionTransaction ; conservée comme filet de sécurité.)
     * - Sinon → crée une nouvelle session TRACKING avec un premier segment.
     *
     * Pour reprendre explicitement une session PAUSED, préférer [resumeSessionTransaction].
     */
    @Transaction
    open suspend fun startSessionTransaction(now: Instant): Long {
        val activeSessions = getAllActiveSessions()
        
        if (activeSessions.size == 1) {
            val session = activeSessions[0]
            if (session.status == SessionStatus.PAUSED) {
                // Si la session est en pause, on la reprend automatiquement
                resumeSessionTransaction(session.id, now)
            }
            return session.id
        }
        
        // Clôture défensive de toute autre session active résiduelle
        for (session in activeSessions) {
            stopSessionTransaction(session.id, now)
        }
        
        val sessionId = insertSession(
            TrackingSession(
                startedAt = now,
                status = SessionStatus.TRACKING,
                createdAt = now,
                updatedAt = now,
            ),
        )
        insertSegment(TrackingSegment(sessionId = sessionId, startedAt = now))
        return sessionId
    }

    @Transaction
    open suspend fun pauseSessionTransaction(sessionId: Long, now: Instant) {
        getActiveSegment(sessionId)?.let { activeSegment ->
            updateSegment(activeSegment.copy(endedAt = now))
        }
        val session = getSessionById(sessionId)
        if (session != null && session.status == SessionStatus.TRACKING) {
            updateSession(session.copy(status = SessionStatus.PAUSED, updatedAt = now))
        }
    }

    @Transaction
    open suspend fun resumeSessionTransaction(sessionId: Long, now: Instant) {
        val session = getSessionById(sessionId)
        if (session != null && session.status == SessionStatus.PAUSED) {
            insertSegment(TrackingSegment(sessionId = sessionId, startedAt = now))
            updateSession(session.copy(status = SessionStatus.TRACKING, updatedAt = now))
        }
    }

    @Transaction
    open suspend fun stopSessionTransaction(sessionId: Long, now: Instant) {
        getActiveSegment(sessionId)?.let { activeSegment ->
            updateSegment(activeSegment.copy(endedAt = now))
        }
        val session = getSessionById(sessionId)
        if (session != null && session.status != SessionStatus.COMPLETED) {
            updateSession(session.copy(status = SessionStatus.COMPLETED, endedAt = now, updatedAt = now))
        }
    }

    /**
     * Insère une session manuelle complète avec son segment unique.
     * La session est marquée `isManual = true` afin que le calculateur de WearDay ne
     * la traite pas comme une fin de journée (seul un vrai STOP explicite clôture un cycle).
     */
    @Transaction
    open suspend fun insertManualSessionTransaction(start: Instant, end: Instant, now: Instant): Long {
        val sessionId = insertSession(
            TrackingSession(
                startedAt = start,
                endedAt = end,
                status = SessionStatus.COMPLETED,
                createdAt = now,
                updatedAt = now,
                isManual = true,
            ),
        )
        insertSegment(TrackingSegment(sessionId = sessionId, startedAt = start, endedAt = end))
        return sessionId
    }
}

/**
 * Modèle relationnel immuable regroupant une session et tous ses segments.
 * Utilisé pour calculer la durée totale de port effective sur une période donnée.
 */
data class SessionWithSegments(
    @Embedded val session: TrackingSession,
    @Relation(
        parentColumn = "id",
        entityColumn = "sessionId",
    )
    val segments: List<TrackingSegment>,
)
