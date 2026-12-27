package com.diabb.precioustracker.mobile.feature.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.diabb.precioustracker.mobile.core.designsystem.renderMobileOneRingBitmap
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class WidgetUiStateTest {
    private val zone = ZoneOffset.UTC

    @Test
    fun `null snapshot returns empty idle state`() {
        val state = buildWidgetUiState(
            snapshot = null,
            now = Instant.parse("2026-12-27T12:00:00Z"),
            zone = zone,
            is24Hour = true,
        )
        assertFalse(state.hasSnapshot)
        assertEquals(SnapshotWearStatus.IDLE, state.status)
        assertEquals(0, state.percent)
    }

    @Test
    fun `active wearing session computes progress, remaining time, and estimated end`() {
        val start = Instant.parse("2026-12-27T08:00:00Z")
        val now = Instant.parse("2026-12-27T18:00:00Z")
        val snapshot = CompanionSnapshot(
            revisionEpochMs = now.toEpochMilli(),
            settings = SnapshotSettings(goalHours = 15),
            sessions = listOf(
                SnapshotSession(
                    id = 1L,
                    state = SnapshotSessionState.ACTIVE,
                    startedAtEpochMs = start.toEpochMilli(),
                    endedAtEpochMs = null,
                    isManual = false,
                    segments = listOf(SnapshotSegment(startedAtEpochMs = start.toEpochMilli(), endedAtEpochMs = null)),
                ),
            ),
            spermTests = emptyList(),
        )
        val state = buildWidgetUiState(snapshot, now, zone, is24Hour = true)
        assertTrue(state.hasSnapshot)
        assertEquals(SnapshotWearStatus.WEARING, state.status)
        assertEquals(10L * 3_600_000L, state.wornMillis)
        assertEquals(5L * 3_600_000L, state.remainingMillis)
        assertEquals(67, state.percent)
        assertFalse(state.isGoalReached)
        assertNotNull(state.estimatedEndTime)
    }

    @Test
    fun `goal reached session reports zero remaining and goal reached flag`() {
        val start = Instant.parse("2026-12-27T02:00:00Z")
        val now = Instant.parse("2026-12-27T18:00:00Z")
        val snapshot = CompanionSnapshot(
            revisionEpochMs = now.toEpochMilli(),
            settings = SnapshotSettings(goalHours = 15),
            sessions = listOf(
                SnapshotSession(
                    id = 1L,
                    state = SnapshotSessionState.ACTIVE,
                    startedAtEpochMs = start.toEpochMilli(),
                    endedAtEpochMs = null,
                    isManual = false,
                    segments = listOf(SnapshotSegment(startedAtEpochMs = start.toEpochMilli(), endedAtEpochMs = null)),
                ),
            ),
            spermTests = emptyList(),
        )
        val state = buildWidgetUiState(snapshot, now, zone, is24Hour = true)
        assertTrue(state.isGoalReached)
        assertEquals(0L, state.remainingMillis)
        assertTrue(state.percent >= 100)
    }

    @Test
    fun `renderMobileOneRingBitmap produces valid bitmap with requested dimensions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bitmap = renderMobileOneRingBitmap(
            context = context,
            sizePx = 180,
            progress = 0.72f,
            status = SnapshotWearStatus.WEARING,
            isGoalReached = false,
            isOvertime24h = false,
        )
        assertEquals(180, bitmap.width)
        assertEquals(180, bitmap.height)
    }
}
