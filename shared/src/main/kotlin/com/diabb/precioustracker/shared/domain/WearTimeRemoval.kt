package com.diabb.precioustracker.shared.domain

import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState

data class SnapshotSessionMutation(val updatedSession: SnapshotSession, val replacementSegments: List<SnapshotSegment>)

data class SnapshotRemovalPlan(val sessionIdsToDelete: List<Long>, val sessionsToUpdate: List<SnapshotSessionMutation>, val activeSessionDeleted: Boolean) {
    val hasChanges: Boolean
        get() = sessionIdsToDelete.isNotEmpty() || sessionsToUpdate.isNotEmpty()
}

object WearTimeRemoval {
    fun computeOverlapMillis(segments: List<SnapshotSegment>, rangeStartMs: Long, rangeEndMs: Long, nowMs: Long): Long {
        if (rangeEndMs <= rangeStartMs) return 0L
        return segments.sumOf { seg ->
            val segEndMs = (seg.endedAtEpochMs ?: nowMs).coerceAtLeast(seg.startedAtEpochMs)
            val overlapStart = maxOf(rangeStartMs, seg.startedAtEpochMs)
            val overlapEnd = minOf(rangeEndMs, segEndMs)
            (overlapEnd - overlapStart).coerceAtLeast(0L)
        }
    }

    fun planWearTimeRemoval(sessions: List<SnapshotSession>, removeStartMs: Long, removeEndMs: Long, nowMs: Long): SnapshotRemovalPlan {
        if (removeEndMs <= removeStartMs) {
            return SnapshotRemovalPlan(emptyList(), emptyList(), activeSessionDeleted = false)
        }
        val toDelete = mutableListOf<Long>()
        val toUpdate = mutableListOf<SnapshotSessionMutation>()
        var activeSessionDeleted = false

        for (session in sessions) {
            val (changed, remaining) = subtractInterval(session.segments, removeStartMs, removeEndMs, nowMs)
            if (!changed) continue

            if (remaining.isEmpty()) {
                toDelete.add(session.id)
                if (session.state != SnapshotSessionState.COMPLETED) {
                    activeSessionDeleted = true
                }
            } else {
                toUpdate.add(buildMutation(session, remaining))
            }
        }

        return SnapshotRemovalPlan(
            sessionIdsToDelete = toDelete,
            sessionsToUpdate = toUpdate,
            activeSessionDeleted = activeSessionDeleted,
        )
    }

    private fun subtractInterval(segments: List<SnapshotSegment>, removeStartMs: Long, removeEndMs: Long, nowMs: Long): Pair<Boolean, List<SnapshotSegment>> {
        var changed = false
        val remaining = mutableListOf<SnapshotSegment>()
        for (seg in segments.sortedBy { it.startedAtEpochMs }) {
            val segStart = seg.startedAtEpochMs
            val segEnd = (seg.endedAtEpochMs ?: nowMs).coerceAtLeast(segStart)
            if (removeEndMs <= segStart || removeStartMs >= segEnd) {
                remaining.add(SnapshotSegment(startedAtEpochMs = segStart, endedAtEpochMs = seg.endedAtEpochMs))
            } else {
                changed = true
                if (removeStartMs > segStart) {
                    remaining.add(SnapshotSegment(startedAtEpochMs = segStart, endedAtEpochMs = removeStartMs))
                }
                if (removeEndMs < segEnd) {
                    remaining.add(SnapshotSegment(startedAtEpochMs = removeEndMs, endedAtEpochMs = seg.endedAtEpochMs))
                }
            }
        }
        return changed to remaining
    }

    // Trimming an ACTIVE session up to `now` closes its open segment; keep earlier segments and
    // transition to PAUSED so the user can resume instead of losing the session.
    private fun buildMutation(session: SnapshotSession, remaining: List<SnapshotSegment>): SnapshotSessionMutation {
        val hasOpenSegment = remaining.any { it.endedAtEpochMs == null }
        val newState = when (session.state) {
            SnapshotSessionState.COMPLETED -> SnapshotSessionState.COMPLETED
            SnapshotSessionState.PAUSED -> SnapshotSessionState.PAUSED
            SnapshotSessionState.ACTIVE -> if (hasOpenSegment) SnapshotSessionState.ACTIVE else SnapshotSessionState.PAUSED
        }
        val newStartedAt = remaining.first().startedAtEpochMs
        val newEndedAt = if (newState == SnapshotSessionState.COMPLETED) remaining.last().endedAtEpochMs else null
        return SnapshotSessionMutation(
            updatedSession = session.copy(
                startedAtEpochMs = newStartedAt,
                endedAtEpochMs = newEndedAt,
                state = newState,
                segments = remaining,
            ),
            replacementSegments = remaining,
        )
    }
}
