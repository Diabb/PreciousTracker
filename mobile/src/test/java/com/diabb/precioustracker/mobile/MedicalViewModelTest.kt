package com.diabb.precioustracker.mobile

import app.cash.turbine.test
import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.WatchBridge
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.domain.LocalTrackingController
import com.diabb.precioustracker.mobile.feature.medical.MedicalViewModel
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.SnapshotConcentrationLevel
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class MedicalViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = UnconfinedTestDispatcher()
    private val fixedNow = Instant.parse("2026-12-20T12:00:00Z")

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `countdown, who classification, note clamping, and validation work`() = runTest {
        val bridge = FakeBridge(WatchConnectionState.Connected("w1", "Pixel Watch"))
        val store = LocalSnapshotStore.forTesting(
            File(tempFolder.root, LocalSnapshotStore.SNAPSHOT_FILE_NAME),
            testDispatcher,
        )
        val testDate = fixedNow.minusSeconds(30L * 86_400L).toEpochMilli()
        val priorStart = testDate - 5L * 86_400_000L
        val priorEnd = priorStart + 15L * 3_600_000L
        store.save(
            CompanionSnapshot(
                revisionEpochMs = fixedNow.toEpochMilli(),
                settings = SnapshotSettings(),
                sessions = listOf(
                    SnapshotSession(
                        id = 1L,
                        startedAtEpochMs = priorStart,
                        endedAtEpochMs = priorEnd,
                        state = SnapshotSessionState.COMPLETED,
                        isManual = false,
                        segments = listOf(SnapshotSegment(priorStart, priorEnd)),
                    ),
                ),
                spermTests = listOf(SnapshotSpermTest(1L, testDate, 0.3, 12, 3, "Baseline")),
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
        val viewModel = MedicalViewModel(repo, fixedClock, testDispatcher)

        viewModel.uiState.test {
            val state = awaitItem()
            assertEquals(60L, state.daysUntilNextTest)
            assertEquals(SnapshotConcentrationLevel.CONTRACEPTIVE, state.tests.single().level)
            val compliance = state.tests.single().compliance90d
            assertEquals(1, compliance?.trackedDays)
            assertEquals(100, compliance?.successRatePercent)
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.feedbackEvents.test {
            viewModel.addSpermTest(testDate, null, null, null, "no metric")
            assertEquals(CommandStatus.INVALID_RANGE, awaitItem())
            viewModel.addSpermTest(testDate, 1.0, 150, 3, "bad mob")
            assertEquals(CommandStatus.INVALID_RANGE, awaitItem())
            viewModel.addSpermTest(testDate, 1.0, 50, 45, "bad abst")
            assertEquals(CommandStatus.INVALID_RANGE, awaitItem())
            assertTrue(bridge.commands.isEmpty())

            val longNote = "x".repeat(1_200)
            viewModel.addSpermTest(testDate, 0.6, 20, 4, longNote)
            assertEquals(CommandStatus.OK, awaitItem())
            val sent = bridge.commands.last() as WatchCommand.AddSpermTest
            assertEquals(DomainConstants.MAX_NOTE_LENGTH, sent.note.length)

            viewModel.setNextTestOverride(fixedNow.plusSeconds(86_400L).toEpochMilli())
            assertEquals(CommandStatus.OK, awaitItem())
            viewModel.deleteSpermTest(1L)
            assertEquals(CommandStatus.OK, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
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
}
