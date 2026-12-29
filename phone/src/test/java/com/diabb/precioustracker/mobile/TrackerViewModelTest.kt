package com.diabb.precioustracker.mobile

import app.cash.turbine.test
import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.feature.tracker.TrackerViewModel
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchCommand
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class TrackerViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val testDispatcher get() = mainDispatcherRule.testDispatcher
    private val fixedNow = Instant.parse("2026-12-20T18:00:00Z")

    @Test
    fun `ui state reflects live wearing progress and remote commands emit feedback`() = runTest {
        val bridge = FakeWatchBridge(WatchConnectionState.Connected("w1", "Pixel Watch"))
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME), testDispatcher)
        val startedAt = fixedNow.minusSeconds(10 * 3_600L).toEpochMilli()
        store.save(
            CompanionSnapshot(
                revisionEpochMs = fixedNow.toEpochMilli(),
                settings = SnapshotSettings(goalHours = 15),
                sessions = listOf(
                    SnapshotSession(
                        id = 1L,
                        startedAtEpochMs = startedAt,
                        endedAtEpochMs = null,
                        state = SnapshotSessionState.ACTIVE,
                        isManual = false,
                        segments = listOf(SnapshotSegment(startedAt, null)),
                    ),
                ),
                spermTests = emptyList(),
            ),
        )

        val fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC)
        val repo = testCompanionRepository(bridge, store, fixedClock, MobileModeStore.forTesting(true), testDispatcher)
        val viewModel = TrackerViewModel(repo, fixedClock, testDispatcher)

        viewModel.uiState.test {
            val state = awaitItem()
            assertTrue(state.isConnected)
            assertEquals(SnapshotWearStatus.WEARING, state.status)
            assertEquals(10L * 3_600_000L, state.wornMillis)
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.feedbackEvents.test {
            viewModel.onPause()
            assertEquals(CommandStatus.OK, awaitItem())
            assertEquals(WatchCommand.Pause, bridge.commands.last())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onRetroactiveResume adds session segment and resumes when minutes positive`() = runTest {
        val bridge = FakeWatchBridge(WatchConnectionState.Connected("w1", "Pixel Watch"))
        val store = LocalSnapshotStore.forTesting(File(tempFolder.root, "retro_snapshot.json"), testDispatcher)
        val fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC)
        val repo = testCompanionRepository(bridge, store, fixedClock, MobileModeStore.forTesting(true), testDispatcher)
        val viewModel = TrackerViewModel(repo, fixedClock, testDispatcher)

        viewModel.feedbackEvents.test {
            viewModel.onRetroactiveResume(0)
            assertTrue(bridge.commands.isEmpty())

            viewModel.onRetroactiveResume(30)
            assertEquals(CommandStatus.OK, awaitItem())
            val expectedStart = fixedNow.minusSeconds(30 * 60L).toEpochMilli()
            assertEquals(
                listOf(
                    WatchCommand.AddManualSession(expectedStart, fixedNow.toEpochMilli()),
                    WatchCommand.Resume,
                ),
                bridge.commands,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }
}
