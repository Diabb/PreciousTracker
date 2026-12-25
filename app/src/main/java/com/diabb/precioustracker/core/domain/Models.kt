package com.diabb.precioustracker.core.domain

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.LocalDate

enum class WearStatus {
    IDLE,
    WEARING,
    PAUSED,
}

@Immutable
data class AppSettings(
    val goalHours: Int = 15,
    val goalNotifEnabled: Boolean = true,
    val pauseNotifEnabled: Boolean = true,
    val morningNotifEnabled: Boolean = false,
    val morningHour: Int = 8,
    val morningMinute: Int = 0,
    val eveningNotifEnabled: Boolean = false,
    val eveningHour: Int = 21,
    val eveningMinute: Int = 0,
    val nextTestOverride: Instant? = null,
)

@Immutable
data class ActiveWearProgress(
    val status: WearStatus = WearStatus.IDLE,
    val wornMillis: Long = 0L,
    val goalHours: Int = 15,
    val progress: Float = 0f,
    val isGoalReached: Boolean = false,
    val isOvertime24h: Boolean = false,
    val estimatedGoalEnd: Instant? = null,
    val pausedSince: Instant? = null,
    val activeSessionId: Long? = null,
    val continuousSince: Instant? = null,
)

@Immutable
data class SegmentSummary(val startedAt: Instant, val endedAt: Instant?)

@Immutable
data class SessionSummary(val sessionId: Long, val totalMillis: Long, val isManual: Boolean, val segments: ImmutableList<SegmentSummary> = persistentListOf())

@Immutable
data class DaySummary(val date: LocalDate, val totalMillis: Long, val goalReached: Boolean, val sessions: ImmutableList<SessionSummary> = persistentListOf())

@Immutable
data class DayBarPoint(val date: LocalDate, val progress: Float, val goalReached: Boolean, val isToday: Boolean, val rawRatio: Float = progress)

enum class SpermConcentrationLevel {
    CONTRACEPTIVE,
    INTERMEDIATE,
    NORMAL,
}

@Immutable
data class SpermTest(
    val id: Long,
    val date: Instant,
    val concentrationMillionPerMl: Double?,
    val mobilityPercent: Int?,
    val abstinenceDays: Int? = null,
    val note: String = "",
)

sealed interface ManualSessionResult {
    data object Success : ManualSessionResult
    data object InvalidRange : ManualSessionResult
    data object FutureEnd : ManualSessionResult
    data object Overlap : ManualSessionResult
}

sealed interface RemoveWearTimeResult {
    data object Success : RemoveWearTimeResult
    data object InvalidRange : RemoveWearTimeResult
    data object FutureEnd : RemoveWearTimeResult
    data object NoOverlap : RemoveWearTimeResult
}
