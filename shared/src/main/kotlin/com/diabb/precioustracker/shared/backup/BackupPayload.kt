package com.diabb.precioustracker.shared.backup

import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import kotlinx.serialization.Serializable

@Serializable
data class BackupPayloadV1(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val settings: BackupSettings,
    val sessions: List<BackupSession>,
    val spermTests: List<BackupSpermTest>,
    val replaceSessionIds: List<Long> = emptyList(),
)

@Serializable
data class BackupSettings(
    val goalHours: Int,
    val goalNotifEnabled: Boolean,
    val pauseNotifEnabled: Boolean,
    val morningNotifEnabled: Boolean,
    val morningHour: Int,
    val morningMinute: Int,
    val eveningNotifEnabled: Boolean? = null,
    val eveningHour: Int? = null,
    val eveningMinute: Int? = null,
    val nextTestOverrideEpochMs: Long? = null,
)

@Serializable
data class BackupSession(val startedAtEpochMs: Long, val endedAtEpochMs: Long?, val isManual: Boolean, val segments: List<BackupSegment>)

@Serializable
data class BackupSegment(val startedAtEpochMs: Long, val endedAtEpochMs: Long?)

@Serializable
data class BackupSpermTest(
    val dateEpochMs: Long,
    val concentrationMillionPerMl: Double?,
    val mobilityPercent: Int?,
    val abstinenceDays: Int? = null,
    val note: String = "",
)

fun CompanionSnapshot.toBackupPayload(exportedAtEpochMs: Long): BackupPayloadV1 = BackupPayloadV1(
    schemaVersion = 1,
    exportedAtEpochMs = exportedAtEpochMs,
    settings = BackupSettings(
        goalHours = settings.goalHours,
        goalNotifEnabled = settings.goalNotifEnabled,
        pauseNotifEnabled = settings.pauseNotifEnabled,
        morningNotifEnabled = settings.morningNotifEnabled,
        morningHour = settings.morningHour,
        morningMinute = settings.morningMinute,
        eveningNotifEnabled = settings.eveningNotifEnabled,
        eveningHour = settings.eveningHour,
        eveningMinute = settings.eveningMinute,
        nextTestOverrideEpochMs = settings.nextTestOverrideEpochMs,
    ),
    sessions = sessions.map { session ->
        BackupSession(
            startedAtEpochMs = session.startedAtEpochMs,
            endedAtEpochMs = session.endedAtEpochMs,
            isManual = session.isManual,
            segments = session.segments.map { seg ->
                BackupSegment(
                    startedAtEpochMs = seg.startedAtEpochMs,
                    endedAtEpochMs = seg.endedAtEpochMs,
                )
            },
        )
    },
    spermTests = spermTests.map { test ->
        BackupSpermTest(
            dateEpochMs = test.dateEpochMs,
            concentrationMillionPerMl = test.concentrationMillionPerMl,
            mobilityPercent = test.mobilityPercent,
            abstinenceDays = test.abstinenceDays,
            note = test.note,
        )
    },
)
