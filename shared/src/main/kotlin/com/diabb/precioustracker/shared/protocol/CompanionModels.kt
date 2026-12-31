package com.diabb.precioustracker.shared.protocol

import kotlinx.serialization.Serializable

@Serializable
data class CompanionSnapshot(
    val protocolVersion: Int = WearProtocol.PROTOCOL_VERSION,
    val revisionEpochMs: Long,
    val settings: SnapshotSettings,
    val sessions: List<SnapshotSession>,
    val spermTests: List<SnapshotSpermTest>,
)

@Serializable
data class SnapshotSettings(
    val goalHours: Int = 15,
    val goalNotifEnabled: Boolean = true,
    val pauseNotifEnabled: Boolean = true,
    val morningNotifEnabled: Boolean = false,
    val morningHour: Int = 8,
    val morningMinute: Int = 0,
    val eveningNotifEnabled: Boolean = false,
    val eveningHour: Int = 21,
    val eveningMinute: Int = 0,
    val nextTestOverrideEpochMs: Long? = null,
)

@Serializable
enum class SnapshotSessionState {
    ACTIVE,
    PAUSED,
    COMPLETED,
}

@Serializable
data class SnapshotSegment(val startedAtEpochMs: Long, val endedAtEpochMs: Long?)

@Serializable
data class SnapshotSession(
    val id: Long,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long?,
    val state: SnapshotSessionState,
    val isManual: Boolean,
    val segments: List<SnapshotSegment>,
)

@Serializable
data class SnapshotSpermTest(
    val id: Long,
    val dateEpochMs: Long,
    val concentrationMillionPerMl: Double?,
    val mobilityPercent: Int?,
    val abstinenceDays: Int? = null,
    val note: String = "",
)

@Serializable
sealed interface WatchCommand {
    @Serializable
    data object Start : WatchCommand

    @Serializable
    data object Pause : WatchCommand

    @Serializable
    data object Resume : WatchCommand

    @Serializable
    data class ResumeAt(val startEpochMs: Long) : WatchCommand

    @Serializable
    data object Finish : WatchCommand

    @Serializable
    data object RequestSnapshot : WatchCommand

    @Serializable
    data object ClearAll : WatchCommand

    @Serializable
    data class AddManualSession(val startEpochMs: Long, val endEpochMs: Long) : WatchCommand

    @Serializable
    data class RemoveWearTime(val startEpochMs: Long, val endEpochMs: Long, val targetDateEpochDay: Long? = null) : WatchCommand

    @Serializable
    data class DeleteSession(val sessionId: Long) : WatchCommand

    @Serializable
    data class AddSpermTest(
        val dateEpochMs: Long,
        val concentrationMillionPerMl: Double?,
        val mobilityPercent: Int?,
        val abstinenceDays: Int?,
        val note: String = "",
    ) : WatchCommand

    @Serializable
    data class UpdateSpermTest(
        val id: Long,
        val dateEpochMs: Long,
        val concentrationMillionPerMl: Double?,
        val mobilityPercent: Int?,
        val abstinenceDays: Int?,
        val note: String = "",
    ) : WatchCommand

    @Serializable
    data class DeleteSpermTest(val id: Long) : WatchCommand

    @Serializable
    data class UpdateSettings(val settings: SnapshotSettings) : WatchCommand

    @Serializable
    data class SetNextTestOverride(val epochMs: Long?) : WatchCommand

    @Serializable
    data object GetWatchInfo : WatchCommand

    @Serializable
    data class CheckMigrationConflicts(val sessions: List<SessionRange>) : WatchCommand
}

@Serializable
data class SessionRange(val startEpochMs: Long, val endEpochMs: Long, val segments: List<SnapshotSegment> = emptyList())

@Serializable
data class SessionConflict(
    val phoneStartEpochMs: Long,
    val phoneEndEpochMs: Long,
    val watchStartEpochMs: Long,
    val watchEndEpochMs: Long,
    val watchSessionId: Long,
)

@Serializable
data class WatchAppInfo(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val signingCertSha256: String,
    val canRequestPackageInstalls: Boolean,
    val hasOpenSession: Boolean = false,
)

@Serializable
enum class WatchUpdateStage {
    RECEIVED_READY,
    VALIDATION_FAILED,
    INSTALL_SUCCESS,
    INSTALL_FAILED,
    INSTALL_CANCELLED,
}

@Serializable
data class WatchUpdateStatusPayload(
    val stage: WatchUpdateStage,
    val detail: String? = null,
    val versionName: String? = null,
    val versionCode: Long? = null,
    val installStatusCode: Int? = null,
)

@Serializable
enum class CommandStatus {
    OK,
    INVALID_RANGE,
    FUTURE_END,
    OVERLAP,
    NO_OVERLAP,
    INVALID_PAYLOAD,
    ALREADY_UP_TO_DATE,
    UNSUPPORTED_VERSION,
    ERROR,
}

@Serializable
data class WatchResponse(
    val status: CommandStatus,
    val revisionEpochMs: Long? = null,
    val importedSessions: Int = 0,
    val importedTests: Int = 0,
    val settingsApplied: Boolean = false,
    val watchInfo: WatchAppInfo? = null,
    val conflicts: List<SessionConflict> = emptyList(),
)
