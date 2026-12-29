package com.diabb.precioustracker.mobile

import app.cash.turbine.test
import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.WatchBridge
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.domain.LocalTrackingController
import com.diabb.precioustracker.mobile.feature.history.HistoryViewModel
import com.diabb.precioustracker.mobile.feature.history.computeProjectedDayTotalMillis
import com.diabb.precioustracker.shared.domain.SnapshotSegmentSummary
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = UnconfinedTestDispatcher()
    private val fixedNow = Instant.parse("2026-12-20T18:00:00Z")

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `window toggle, overlap pre-validation, and session commands work`() = runTest {
        val bridge = FakeBridge(WatchConnectionState.Connected("w1", "Pixel Watch"))
        val store = LocalSnapshotStore.forTesting(
            File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME),
            testDispatcher,
        )
        val segStart = fixedNow.minusSeconds(6 * 3_600L).toEpochMilli()
        val segEnd = fixedNow.minusSeconds(2 * 3_600L).toEpochMilli()
        store.save(
            CompanionSnapshot(
                revisionEpochMs = fixedNow.toEpochMilli(),
                settings = SnapshotSettings(goalHours = 15),
                sessions = listOf(
                    SnapshotSession(
                        id = 10L,
                        startedAtEpochMs = segStart,
                        endedAtEpochMs = segEnd,
                        state = SnapshotSessionState.COMPLETED,
                        isManual = true,
                        segments = listOf(SnapshotSegment(segStart, segEnd)),
                    ),
                ),
                spermTests = emptyList(),
            ),
        )

        val fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC)
        val repo = CompanionRepository(
            bridge,
            store,
            LocalTrackingController(store, fixedClock),
            MobileModeStore.forTesting(true),
            FakeReminderScheduler(),
            testDispatcher,
        )
        val viewModel = HistoryViewModel(repo, com.diabb.precioustracker.mobile.core.data.MobileModeStore.forTesting(false), fixedClock, testDispatcher)

        viewModel.uiState.test {
            val initial = awaitItem()
            assertEquals(7, initial.bars.size)
            assertEquals(1, initial.monthlyComparison.size)
            assertEquals(1, initial.wearProfile?.analyzedDays)
            viewModel.setWindowDays(30)
            assertEquals(30, awaitItem().bars.size)
            viewModel.setWindowDays(90)
            assertEquals(90, awaitItem().bars.size)
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.feedbackEvents.test {
            viewModel.addManualSession(segStart, segEnd)
            assertEquals(CommandStatus.OVERLAP, awaitItem())
            assertTrue(bridge.commands.isEmpty())

            viewModel.addManualSession(segStart, fixedNow.plusSeconds(60L).toEpochMilli())
            assertEquals(CommandStatus.FUTURE_END, awaitItem())
            assertTrue(bridge.commands.isEmpty())

            val validStart = fixedNow.minusSeconds(10 * 3_600L).toEpochMilli()
            val validEnd = fixedNow.minusSeconds(8 * 3_600L).toEpochMilli()
            viewModel.addManualSession(validStart, validEnd)
            assertEquals(CommandStatus.OK, awaitItem())
            assertEquals(WatchCommand.AddManualSession(validStart, validEnd), bridge.commands.last())

            viewModel.deleteSession(10L)
            assertEquals(CommandStatus.OK, awaitItem())
            assertEquals(WatchCommand.DeleteSession(10L), bridge.commands.last())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `computeProjectedDayTotalMillis counts full cross-midnight add and only selected-day removal`() {
        val currentTotalMs = 4L * 3_600_000L
        val addStartMs = Instant.parse("2026-12-20T22:00:00Z").toEpochMilli()
        val addEndMs = Instant.parse("2026-12-21T02:00:00Z").toEpochMilli()
        val ownDaySegments = listOf(
            SnapshotSegmentSummary(
                Instant.parse("2026-12-20T08:00:00Z"),
                Instant.parse("2026-12-20T12:00:00Z"),
            ),
        )
        assertEquals(
            8L * 3_600_000L,
            computeProjectedDayTotalMillis(currentTotalMs, addStartMs, addEndMs, isRemoval = false, ownDaySegments, addEndMs),
        )

        // Removing a segment that started on the previous day must not reduce today's session-bucketed total.
        val removeStartMs = Instant.parse("2026-12-20T00:00:00Z").toEpochMilli()
        val removeEndMs = Instant.parse("2026-12-20T02:00:00Z").toEpochMilli()
        assertEquals(
            currentTotalMs,
            computeProjectedDayTotalMillis(currentTotalMs, removeStartMs, removeEndMs, isRemoval = true, ownDaySegments, addEndMs),
        )

        // Removing inside today's segments subtracts the overlapping duration.
        val ownRemoveStartMs = Instant.parse("2026-12-20T09:00:00Z").toEpochMilli()
        val ownRemoveEndMs = Instant.parse("2026-12-20T10:30:00Z").toEpochMilli()
        assertEquals(
            2_500L * 3_600L,
            computeProjectedDayTotalMillis(currentTotalMs, ownRemoveStartMs, ownRemoveEndMs, isRemoval = true, ownDaySegments, addEndMs),
        )
    }

    private class FakeBridge(state: WatchConnectionState) : WatchBridge {
        val stateFlow = MutableStateFlow(state)
        val commands = mutableListOf<WatchCommand>()

        override val connectionState: Flow<WatchConnectionState> = stateFlow

        override suspend fun refreshConnectionState(): WatchConnectionState = stateFlow.value

        override suspend fun sendCommand(nodeId: String, command: WatchCommand): WatchResponse {
            commands.add(command)
            return WatchResponse(status = CommandStatus.OK)
        }

        override suspend fun sendBackupImport(nodeId: String, rawJsonBytes: ByteArray): Boolean = true
    }

    @Test
    fun `refresh updates today and nowEpochMs after clock advances past midnight`() = runTest {
        val initial = Instant.parse("2026-12-20T23:55:00Z")
        val advanced = Instant.parse("2026-12-21T00:05:00Z")
        val mutableClock = MutableClock(initial, ZoneOffset.UTC)
        val bridge = FakeBridge(WatchConnectionState.AutonomousLocal)
        val store = LocalSnapshotStore.forTesting(
            File(tempFolder.root, "refresh_snapshot.json"),
            testDispatcher,
        )
        val repo = CompanionRepository(
            bridge,
            store,
            LocalTrackingController(store, mutableClock),
            MobileModeStore.forTesting(false),
            FakeReminderScheduler(),
            testDispatcher,
        )
        val viewModel = HistoryViewModel(repo, com.diabb.precioustracker.mobile.core.data.MobileModeStore.forTesting(false), mutableClock, testDispatcher)

        viewModel.uiState.test {
            val first = awaitItem()
            assertEquals(LocalDate.of(2026, 12, 20), first.today)
            assertEquals(initial.toEpochMilli(), first.nowEpochMs)

            mutableClock.current = advanced
            viewModel.refresh()

            val updated = awaitItem()
            assertEquals(LocalDate.of(2026, 12, 21), updated.today)
            assertEquals(advanced.toEpochMilli(), updated.nowEpochMs)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `geekStatsEnabled lazily computes telemetry only when enabled`() = runTest {
        val bridge = FakeBridge(WatchConnectionState.AutonomousLocal)
        val store = LocalSnapshotStore.forTesting(
            File(tempFolder.root, "geek_snapshot.json"),
            testDispatcher,
        )
        val segStart = fixedNow.minusSeconds(6 * 3_600L).toEpochMilli()
        val segEnd = fixedNow.minusSeconds(2 * 3_600L).toEpochMilli()
        store.save(
            CompanionSnapshot(
                revisionEpochMs = fixedNow.toEpochMilli(),
                settings = SnapshotSettings(goalHours = 15),
                sessions = listOf(
                    SnapshotSession(
                        id = 1L,
                        startedAtEpochMs = segStart,
                        endedAtEpochMs = segEnd,
                        state = SnapshotSessionState.COMPLETED,
                        isManual = true,
                        segments = listOf(SnapshotSegment(segStart, segEnd)),
                    ),
                ),
                spermTests = emptyList(),
            ),
        )
        val fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC)
        val modeStore = MobileModeStore.forTesting(false)
        val repo = CompanionRepository(
            bridge,
            store,
            LocalTrackingController(store, fixedClock),
            modeStore,
            FakeReminderScheduler(),
            testDispatcher,
        )
        val viewModel = HistoryViewModel(repo, modeStore, fixedClock, testDispatcher)

        viewModel.uiState.test {
            val clean = awaitItem()
            assertFalse(clean.geekStatsEnabled)
            assertNull(clean.telemetry)

            modeStore.setGeekStatsEnabled(true)
            val geek = awaitItem()
            assertTrue(geek.geekStatsEnabled)
            assertNotNull(geek.telemetry)
            assertEquals(1, geek.telemetry?.analyzedDays)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private class MutableClock(var current: Instant, private val zone: ZoneId) : Clock() {
        override fun getZone(): ZoneId = zone

        override fun withZone(zone: ZoneId): Clock = MutableClock(current, zone)

        override fun instant(): Instant = current
    }
}
