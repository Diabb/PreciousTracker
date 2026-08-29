package com.example.trackerano.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

enum class SessionStatus {
    IDLE,
    TRACKING,
    PAUSED,
    COMPLETED
}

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
    val createdAt: Instant = Instant.now(),
    val updatedAt: Instant = Instant.now()
)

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
