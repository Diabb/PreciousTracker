package com.example.precioustracker.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

/**
 * États possibles d'une session de suivi.
 */
enum class SessionStatus {
    IDLE,      // Inactif
    TRACKING,  // En cours de port (suivi actif)
    PAUSED,    // Dispositif retiré (en pause)
    COMPLETED  // Session terminée
}

/**
 * Entité représentant une session globale de suivi.
 * Une session commence quand l'utilisateur met son dispositif pour la première fois de la journée
 * et peut être mise en pause/reprise plusieurs fois.
 */
@Entity(
    tableName = "tracking_sessions",
    indices = [
        Index("startedAt"),
        Index("status")
    ]
)
data class TrackingSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Instant,
    val endedAt: Instant? = null,
    val status: SessionStatus = SessionStatus.TRACKING,
    val goalDurationMillis: Long = 15 * 3600 * 1000L,
    val createdAt: Instant = Instant.now(),
    val updatedAt: Instant = Instant.now()
)

/**
 * Entité représentant un segment de temps de port effectif.
 * Chaque période entre un "Start/Resume" et un "Pause/Stop" crée un segment.
 */
@Entity(
    tableName = "tracking_segments",
    foreignKeys = [
        ForeignKey(
            entity = TrackingSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("sessionId"),
        Index("startedAt")
    ]
)
data class TrackingSegment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val startedAt: Instant,
    val endedAt: Instant? = null
)
