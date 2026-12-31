package com.diabb.precioustracker.mobile.core.domain

import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.shared.domain.DomainValidation
import com.diabb.precioustracker.shared.domain.SnapshotAnalytics
import com.diabb.precioustracker.shared.domain.WearTimeRemoval
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalTrackingController @Inject constructor(private val snapshotStore: LocalSnapshotStore, private val clock: Clock) {
    suspend fun execute(command: WatchCommand): WatchResponse = withContext(NonCancellable) {
        val nowMs = clock.millis()
        val default = { emptySnapshot(nowMs) }
        val status = snapshotStore.mutate(default) { current ->
            applyCommand(current, command, nowMs)
        }
        WatchResponse(status = status, revisionEpochMs = nowMs)
    }

    private fun applyCommand(current: CompanionSnapshot, command: WatchCommand, nowMs: Long): Pair<CompanionSnapshot?, CommandStatus> = when (command) {
        WatchCommand.RequestSnapshot -> null to CommandStatus.OK
        WatchCommand.Start -> startSession(current, nowMs)
        WatchCommand.Pause -> pauseSession(current, nowMs)
        WatchCommand.Resume -> resumeSession(current, nowMs)
        is WatchCommand.ResumeAt -> resumeSession(current, nowMs, requestedStartMs = command.startEpochMs, requirePaused = true)
        WatchCommand.Finish -> finishSession(current, nowMs)
        WatchCommand.ClearAll -> current.copy(
            revisionEpochMs = nowMs,
            settings = current.settings.copy(nextTestOverrideEpochMs = null),
            sessions = emptyList(),
            spermTests = emptyList(),
        ) to CommandStatus.OK
        is WatchCommand.AddManualSession -> addManualSession(current, command.startEpochMs, command.endEpochMs, nowMs)
        is WatchCommand.RemoveWearTime -> removeWearTime(current, command.startEpochMs, command.endEpochMs, command.targetDateEpochDay, nowMs)
        is WatchCommand.DeleteSession -> deleteSession(current, command.sessionId, nowMs)
        is WatchCommand.AddSpermTest -> addSpermTest(current, command, nowMs)
        is WatchCommand.UpdateSpermTest -> updateSpermTest(current, command, nowMs)
        is WatchCommand.DeleteSpermTest -> deleteSpermTest(current, command.id, nowMs)
        is WatchCommand.UpdateSettings -> updateSettings(current, command.settings, nowMs)
        is WatchCommand.SetNextTestOverride -> {
            val epochMs = command.epochMs
            if (epochMs != null && epochMs <= 0L) {
                null to CommandStatus.INVALID_RANGE
            } else {
                current.copy(
                    revisionEpochMs = nowMs,
                    settings = current.settings.copy(nextTestOverrideEpochMs = epochMs),
                ) to CommandStatus.OK
            }
        }
        WatchCommand.GetWatchInfo,
        is WatchCommand.CheckMigrationConflicts,
        -> null to CommandStatus.ERROR
    }

    private fun startSession(current: CompanionSnapshot, nowMs: Long): Pair<CompanionSnapshot?, CommandStatus> {
        val hasOpen = current.sessions.any { it.state != SnapshotSessionState.COMPLETED }
        if (hasOpen) return null to CommandStatus.OK
        val nextId = (current.sessions.maxOfOrNull { it.id } ?: 0L) + 1L
        val session = SnapshotSession(
            id = nextId,
            startedAtEpochMs = nowMs,
            endedAtEpochMs = null,
            state = SnapshotSessionState.ACTIVE,
            isManual = false,
            segments = listOf(SnapshotSegment(startedAtEpochMs = nowMs, endedAtEpochMs = null)),
        )
        return current.copy(revisionEpochMs = nowMs, sessions = current.sessions + session) to CommandStatus.OK
    }

    private fun pauseSession(current: CompanionSnapshot, nowMs: Long): Pair<CompanionSnapshot?, CommandStatus> {
        val updated = current.sessions.map { session ->
            if (session.state != SnapshotSessionState.ACTIVE) {
                session
            } else {
                val closedSegments = session.segments.map { seg ->
                    if (seg.endedAtEpochMs == null) seg.copy(endedAtEpochMs = nowMs.coerceAtLeast(seg.startedAtEpochMs)) else seg
                }
                session.copy(state = SnapshotSessionState.PAUSED, segments = closedSegments)
            }
        }
        return current.copy(revisionEpochMs = nowMs, sessions = updated) to CommandStatus.OK
    }

    private fun resumeSession(
        current: CompanionSnapshot,
        nowMs: Long,
        requestedStartMs: Long = nowMs,
        requirePaused: Boolean = false,
    ): Pair<CompanionSnapshot?, CommandStatus> {
        if (requirePaused && current.sessions.none { it.state == SnapshotSessionState.PAUSED }) {
            return null to CommandStatus.INVALID_RANGE
        }
        val updated = current.sessions.map { session ->
            if (session.state != SnapshotSessionState.PAUSED) {
                session
            } else {
                val latestTimestamp = session.segments.fold(session.startedAtEpochMs) { acc, seg ->
                    maxOf(acc, seg.endedAtEpochMs ?: seg.startedAtEpochMs)
                }
                val upperBound = maxOf(latestTimestamp, nowMs)
                val effectiveStart = requestedStartMs.coerceIn(latestTimestamp, upperBound)
                val newSeg = SnapshotSegment(startedAtEpochMs = effectiveStart, endedAtEpochMs = null)
                session.copy(state = SnapshotSessionState.ACTIVE, segments = session.segments + newSeg)
            }
        }
        return current.copy(revisionEpochMs = nowMs, sessions = updated) to CommandStatus.OK
    }

    private fun finishSession(current: CompanionSnapshot, nowMs: Long): Pair<CompanionSnapshot?, CommandStatus> {
        val updated = current.sessions.map { session ->
            if (session.state == SnapshotSessionState.COMPLETED) {
                session
            } else {
                val closedSegments = session.segments.map { seg ->
                    if (seg.endedAtEpochMs == null) seg.copy(endedAtEpochMs = nowMs.coerceAtLeast(seg.startedAtEpochMs)) else seg
                }
                val latestTimestamp = closedSegments.fold(session.startedAtEpochMs) { acc, seg ->
                    maxOf(acc, seg.endedAtEpochMs ?: seg.startedAtEpochMs)
                }
                session.copy(
                    state = SnapshotSessionState.COMPLETED,
                    endedAtEpochMs = maxOf(nowMs, latestTimestamp),
                    segments = closedSegments,
                )
            }
        }
        return current.copy(revisionEpochMs = nowMs, sessions = updated) to CommandStatus.OK
    }

    private fun addManualSession(current: CompanionSnapshot, startMs: Long, endMs: Long, nowMs: Long): Pair<CompanionSnapshot?, CommandStatus> {
        val error = when {
            endMs <= startMs -> CommandStatus.INVALID_RANGE
            endMs > nowMs -> CommandStatus.FUTURE_END
            SnapshotAnalytics.hasOverlap(startMs, endMs, current.sessions, nowMs) -> CommandStatus.OVERLAP
            else -> null
        }
        if (error != null) return null to error
        val nextId = (current.sessions.maxOfOrNull { it.id } ?: 0L) + 1L
        val session = SnapshotSession(
            id = nextId,
            startedAtEpochMs = startMs,
            endedAtEpochMs = endMs,
            state = SnapshotSessionState.COMPLETED,
            isManual = true,
            segments = listOf(SnapshotSegment(startedAtEpochMs = startMs, endedAtEpochMs = endMs)),
        )
        return current.copy(revisionEpochMs = nowMs, sessions = current.sessions + session) to CommandStatus.OK
    }

    private fun removeWearTime(
        current: CompanionSnapshot,
        startMs: Long,
        endMs: Long,
        targetDateEpochDay: Long?,
        nowMs: Long,
    ): Pair<CompanionSnapshot?, CommandStatus> {
        val error = when {
            endMs <= startMs -> CommandStatus.INVALID_RANGE
            endMs > nowMs -> CommandStatus.FUTURE_END
            else -> null
        }
        if (error != null) return null to error
        val zone = clock.zone
        val candidates = if (targetDateEpochDay == null) {
            current.sessions
        } else {
            current.sessions.filter { session ->
                Instant.ofEpochMilli(session.startedAtEpochMs).atZone(zone).toLocalDate().toEpochDay() == targetDateEpochDay
            }
        }
        val plan = WearTimeRemoval.planWearTimeRemoval(candidates, startMs, endMs, nowMs)
        if (!plan.hasChanges) return null to CommandStatus.NO_OVERLAP
        val deleteIds = plan.sessionIdsToDelete.toHashSet()
        val replacements = plan.sessionsToUpdate.associate { it.updatedSession.id to it.updatedSession }
        val updated = current.sessions
            .filterNot { it.id in deleteIds }
            .map { replacements[it.id] ?: it }
        return current.copy(revisionEpochMs = nowMs, sessions = updated) to CommandStatus.OK
    }

    private fun deleteSession(current: CompanionSnapshot, sessionId: Long, nowMs: Long): Pair<CompanionSnapshot?, CommandStatus> = current.copy(
        revisionEpochMs = nowMs,
        sessions = current.sessions.filterNot { it.id == sessionId },
    ) to CommandStatus.OK

    private fun addSpermTest(current: CompanionSnapshot, command: WatchCommand.AddSpermTest, nowMs: Long): Pair<CompanionSnapshot?, CommandStatus> {
        if (!DomainValidation.isValidSpermTest(command.dateEpochMs, command.concentrationMillionPerMl, command.mobilityPercent, command.abstinenceDays)) {
            return null to CommandStatus.INVALID_RANGE
        }
        val nextId = (current.spermTests.maxOfOrNull { it.id } ?: 0L) + 1L
        val test = SnapshotSpermTest(
            id = nextId,
            dateEpochMs = command.dateEpochMs,
            concentrationMillionPerMl = command.concentrationMillionPerMl,
            mobilityPercent = command.mobilityPercent,
            abstinenceDays = command.abstinenceDays,
            note = DomainValidation.sanitizeNote(command.note),
        )
        return current.copy(
            revisionEpochMs = nowMs,
            settings = current.settings.copy(nextTestOverrideEpochMs = null),
            spermTests = current.spermTests + test,
        ) to CommandStatus.OK
    }

    private fun updateSpermTest(current: CompanionSnapshot, command: WatchCommand.UpdateSpermTest, nowMs: Long): Pair<CompanionSnapshot?, CommandStatus> =
        when {
            command.id <= 0L || current.spermTests.none { it.id == command.id } -> null to CommandStatus.INVALID_PAYLOAD
            !DomainValidation.isValidSpermTest(command.dateEpochMs, command.concentrationMillionPerMl, command.mobilityPercent, command.abstinenceDays) ->
                null to CommandStatus.INVALID_RANGE
            else -> {
                val updated = SnapshotSpermTest(
                    id = command.id,
                    dateEpochMs = command.dateEpochMs,
                    concentrationMillionPerMl = command.concentrationMillionPerMl,
                    mobilityPercent = command.mobilityPercent,
                    abstinenceDays = command.abstinenceDays,
                    note = DomainValidation.sanitizeNote(command.note),
                )
                current.copy(
                    revisionEpochMs = nowMs,
                    spermTests = current.spermTests.map { if (it.id == command.id) updated else it },
                ) to CommandStatus.OK
            }
        }

    private fun deleteSpermTest(current: CompanionSnapshot, id: Long, nowMs: Long): Pair<CompanionSnapshot?, CommandStatus> = current.copy(
        revisionEpochMs = nowMs,
        spermTests = current.spermTests.filterNot { it.id == id },
    ) to CommandStatus.OK

    private fun updateSettings(current: CompanionSnapshot, settings: SnapshotSettings, nowMs: Long): Pair<CompanionSnapshot?, CommandStatus> {
        if (!DomainValidation.isValidSettings(settings)) {
            return null to CommandStatus.INVALID_RANGE
        }
        return current.copy(revisionEpochMs = nowMs, settings = settings) to CommandStatus.OK
    }

    companion object {
        fun emptySnapshot(nowMs: Long): CompanionSnapshot = CompanionSnapshot(
            revisionEpochMs = nowMs,
            settings = SnapshotSettings(),
            sessions = emptyList(),
            spermTests = emptyList(),
        )
    }
}
