package com.diabb.precioustracker.shared.domain

import com.diabb.precioustracker.shared.backup.BackupPayloadV1
import com.diabb.precioustracker.shared.backup.BackupSession
import com.diabb.precioustracker.shared.backup.BackupSettings
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest

object DomainValidation {
    const val MAX_HOUR = 23
    const val MAX_MINUTE = 59

    fun sanitizeNote(note: String): String = note.trim().take(DomainConstants.MAX_NOTE_LENGTH)

    fun isValidSpermTest(dateEpochMs: Long, concentrationMillionPerMl: Double?, mobilityPercent: Int?, abstinenceDays: Int?): Boolean {
        val concValid = concentrationMillionPerMl == null ||
            (concentrationMillionPerMl.isFinite() && concentrationMillionPerMl in 0.0..DomainConstants.MAX_CONCENTRATION_MILLION_PER_ML)
        val mobValid = mobilityPercent == null || mobilityPercent in 0..DomainConstants.MAX_MOBILITY_PERCENT
        val abstValid = abstinenceDays == null || abstinenceDays in DomainConstants.MIN_ABSTINENCE_DAYS..DomainConstants.MAX_ABSTINENCE_DAYS
        return dateEpochMs > 0L && concValid && mobValid && abstValid && (concentrationMillionPerMl != null || mobilityPercent != null)
    }

    fun isValidSettings(settings: SnapshotSettings): Boolean {
        val validGoal = settings.goalHours in DomainConstants.MIN_GOAL_HOURS..DomainConstants.MAX_GOAL_HOURS
        val validMorning = settings.morningHour in 0..MAX_HOUR && settings.morningMinute in 0..MAX_MINUTE
        val validEvening = settings.eveningHour in 0..MAX_HOUR && settings.eveningMinute in 0..MAX_MINUTE
        return validGoal && validMorning && validEvening
    }

    fun sanitizeBackupSettings(backup: BackupSettings, fallback: SnapshotSettings = SnapshotSettings()): SnapshotSettings = SnapshotSettings(
        goalHours = backup.goalHours.coerceIn(DomainConstants.MIN_GOAL_HOURS, DomainConstants.MAX_GOAL_HOURS),
        goalNotifEnabled = backup.goalNotifEnabled,
        pauseNotifEnabled = backup.pauseNotifEnabled,
        morningNotifEnabled = backup.morningNotifEnabled,
        morningHour = backup.morningHour.coerceIn(0, MAX_HOUR),
        morningMinute = backup.morningMinute.coerceIn(0, MAX_MINUTE),
        eveningNotifEnabled = backup.eveningNotifEnabled ?: fallback.eveningNotifEnabled,
        eveningHour = (backup.eveningHour ?: fallback.eveningHour).coerceIn(0, MAX_HOUR),
        eveningMinute = (backup.eveningMinute ?: fallback.eveningMinute).coerceIn(0, MAX_MINUTE),
        nextTestOverrideEpochMs = backup.nextTestOverrideEpochMs?.takeIf { it > 0L },
    )

    fun validateBackupSegments(session: BackupSession, exportedAtEpochMs: Long): List<SnapshotSegment>? {
        val sorted = session.segments.mapNotNull { seg ->
            val endMs = seg.endedAtEpochMs
                ?: session.endedAtEpochMs
                ?: exportedAtEpochMs.takeIf { it > seg.startedAtEpochMs }
            if (seg.startedAtEpochMs <= 0L || endMs == null || endMs <= seg.startedAtEpochMs) {
                null
            } else {
                SnapshotSegment(startedAtEpochMs = seg.startedAtEpochMs, endedAtEpochMs = endMs)
            }
        }.sortedBy { it.startedAtEpochMs }

        if (sorted.isEmpty()) return null
        val hasInternalOverlap = sorted.zipWithNext().any { (prev, next) -> next.startedAtEpochMs < (prev.endedAtEpochMs ?: Long.MAX_VALUE) }
        return if (hasInternalOverlap) null else sorted
    }

    fun sanitizeBackupPayloadToSnapshot(
        payload: BackupPayloadV1,
        fallbackSettings: SnapshotSettings = SnapshotSettings(),
        nowEpochMs: Long = payload.exportedAtEpochMs,
    ): CompanionSnapshot {
        val acceptedSessions = mutableListOf<SnapshotSession>()
        val seenStartKeys = hashSetOf<Long>()
        var nextSessionId = 1L

        for (session in payload.sessions) {
            val validSegments = if (session.startedAtEpochMs > 0L && session.startedAtEpochMs !in seenStartKeys) {
                validateBackupSegments(session, payload.exportedAtEpochMs)
            } else {
                null
            }
            if (validSegments != null) {
                val start = validSegments.minOf { it.startedAtEpochMs }
                val end = validSegments.maxOf { it.endedAtEpochMs ?: start }
                if (start !in seenStartKeys && !SnapshotAnalytics.hasOverlap(start, end, acceptedSessions, nowEpochMs)) {
                    acceptedSessions.add(
                        SnapshotSession(
                            id = nextSessionId++,
                            startedAtEpochMs = start,
                            endedAtEpochMs = end,
                            state = SnapshotSessionState.COMPLETED,
                            isManual = session.isManual,
                            segments = validSegments,
                        ),
                    )
                    seenStartKeys.add(session.startedAtEpochMs)
                    seenStartKeys.add(start)
                }
            }
        }

        val acceptedTests = mutableListOf<SnapshotSpermTest>()
        val seenTestKeys = hashSetOf<Triple<Long, Double?, Int?>>()
        var nextTestId = 1L

        for (test in payload.spermTests) {
            val key = Triple(test.dateEpochMs, test.concentrationMillionPerMl, test.mobilityPercent)
            if (
                isValidSpermTest(test.dateEpochMs, test.concentrationMillionPerMl, test.mobilityPercent, test.abstinenceDays) &&
                seenTestKeys.add(key)
            ) {
                acceptedTests.add(
                    SnapshotSpermTest(
                        id = nextTestId++,
                        dateEpochMs = test.dateEpochMs,
                        concentrationMillionPerMl = test.concentrationMillionPerMl,
                        mobilityPercent = test.mobilityPercent,
                        abstinenceDays = test.abstinenceDays,
                        note = sanitizeNote(test.note),
                    ),
                )
            }
        }

        return CompanionSnapshot(
            revisionEpochMs = payload.exportedAtEpochMs.coerceAtLeast(1L),
            settings = sanitizeBackupSettings(payload.settings, fallbackSettings),
            sessions = acceptedSessions,
            spermTests = acceptedTests,
        )
    }
}
