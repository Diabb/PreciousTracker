package com.diabb.precioustracker.core.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.time.Instant

enum class SessionState {
    ACTIVE,
    PAUSED,
    COMPLETED,
}

@Entity(
    tableName = "wear_sessions",
    indices = [
        Index("startedAt"),
        Index("state"),
    ],
)
data class WearSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Instant,
    val endedAt: Instant? = null,
    val state: SessionState = SessionState.ACTIVE,
    val isManual: Boolean = false,
)

@Entity(
    tableName = "wear_segments",
    foreignKeys = [
        ForeignKey(
            entity = WearSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("sessionId"),
        Index("startedAt"),
    ],
)
data class WearSegmentEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val sessionId: Long, val startedAt: Instant, val endedAt: Instant? = null)

data class SessionWithSegments(
    @Embedded val session: WearSessionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "sessionId",
    )
    val segments: List<WearSegmentEntity>,
)

@Entity(
    tableName = "sperm_tests",
    indices = [Index("date")],
)
data class SpermTestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Instant,
    val concentrationMillionPerMl: Double?,
    val mobilityPercent: Int?,
    val abstinenceDays: Int? = null,
    val note: String = "",
)
