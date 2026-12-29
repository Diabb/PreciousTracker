package com.diabb.precioustracker.surfaces.companion

import com.diabb.precioustracker.PreciousTestRule
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import com.diabb.precioustracker.shared.protocol.WearProtocol
import com.diabb.precioustracker.surfaces.update.WatchAppInfoProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class WatchCommandHandlerTest {
    @get:Rule
    val rule = PreciousTestRule(initialInstant = Instant.parse("2026-12-20T12:00:00Z"))

    private val expectedWatchInfo = WatchAppInfo(
        packageName = "com.diabb.precioustracker.debug",
        versionName = "2.5.0",
        versionCode = 250L,
        signingCertSha256 = "abc123",
        canRequestPackageInstalls = true,
    )

    private lateinit var handler: WatchCommandHandler

    @Before
    fun setUp() {
        handler = WatchCommandHandler(
            controller = rule.controller,
            companionSync = rule.companionSync,
            timeSource = rule.timeSource,
            appInfoProvider = object : WatchAppInfoProvider {
                override fun currentAppInfo(): WatchAppInfo = expectedWatchInfo
            },
        )
    }

    @Test
    fun `session lifecycle commands succeed and notify companion sync`() = runTest {
        assertEquals(CommandStatus.OK, send(WatchCommand.Start).status)
        assertEquals(CommandStatus.OK, send(WatchCommand.Pause).status)
        assertEquals(CommandStatus.OK, send(WatchCommand.Resume).status)
        assertEquals(CommandStatus.OK, send(WatchCommand.Finish).status)
        assertEquals(4, rule.companionSyncCalls)
        assertEquals(1, rule.controller.buildCompanionSnapshot().sessions.size)
    }

    @Test
    fun `resumeAt extends paused session atomically and rejects when not paused`() = runTest {
        val now = rule.timeSource.now()
        assertEquals(CommandStatus.INVALID_RANGE, send(WatchCommand.ResumeAt(now.minusSeconds(900L).toEpochMilli())).status)

        assertEquals(CommandStatus.OK, send(WatchCommand.Start).status)
        rule.timeSource.advanceHours(1)
        val pausedAt = rule.timeSource.now()
        assertEquals(CommandStatus.OK, send(WatchCommand.Pause).status)

        rule.timeSource.advanceMinutes(15)
        val requestedStart = rule.timeSource.now().minusSeconds(3_600L).toEpochMilli()
        assertEquals(CommandStatus.OK, send(WatchCommand.ResumeAt(requestedStart)).status)
        val snapshot = rule.controller.buildCompanionSnapshot()
        assertEquals(1, snapshot.sessions.size)
        assertEquals(2, snapshot.sessions.single().segments.size)
        assertEquals(pausedAt.toEpochMilli(), snapshot.sessions.single().segments.last().startedAtEpochMs)
    }

    @Test
    fun `manual session and remove wear time map validation results`() = runTest {
        val now = rule.timeSource.now()
        val start = now.minusSeconds(7_200L)
        val end = now.minusSeconds(3_600L)

        assertEquals(CommandStatus.INVALID_RANGE, send(WatchCommand.AddManualSession(end.toEpochMilli(), start.toEpochMilli())).status)
        assertEquals(CommandStatus.FUTURE_END, send(WatchCommand.AddManualSession(start.toEpochMilli(), now.plusSeconds(60L).toEpochMilli())).status)
        assertEquals(CommandStatus.OK, send(WatchCommand.AddManualSession(start.toEpochMilli(), end.toEpochMilli())).status)
        assertEquals(CommandStatus.OVERLAP, send(WatchCommand.AddManualSession(start.toEpochMilli(), end.toEpochMilli())).status)

        val nonOverlappingStart = start.minusSeconds(7_200L).toEpochMilli()
        val nonOverlappingEnd = start.minusSeconds(3_600L).toEpochMilli()
        assertEquals(CommandStatus.NO_OVERLAP, send(WatchCommand.RemoveWearTime(nonOverlappingStart, nonOverlappingEnd)).status)
        assertEquals(CommandStatus.OK, send(WatchCommand.RemoveWearTime(start.toEpochMilli(), end.toEpochMilli())).status)
        assertTrue(rule.controller.buildCompanionSnapshot().sessions.isEmpty())
    }

    @Test
    fun `sperm test trims note, validates range, and clear all wipes state`() = runTest {
        val nowMs = rule.timeSource.now().toEpochMilli()
        val longNote = "  " + "a".repeat(1_200) + "  "

        assertEquals(CommandStatus.INVALID_RANGE, send(WatchCommand.AddSpermTest(nowMs, null, null, null, "empty")).status)
        assertEquals(CommandStatus.INVALID_RANGE, send(WatchCommand.AddSpermTest(nowMs, 1.0, 120, 3, "bad mobility")).status)
        assertEquals(CommandStatus.OK, send(WatchCommand.AddSpermTest(nowMs, 0.5, 10, 3, longNote)).status)

        val snapshot = rule.controller.buildCompanionSnapshot()
        assertEquals(1, snapshot.spermTests.size)
        assertEquals(DomainConstants.MAX_NOTE_LENGTH, snapshot.spermTests.single().note.length)

        val testId = snapshot.spermTests.single().id
        assertEquals(CommandStatus.OK, send(WatchCommand.UpdateSpermTest(testId, nowMs, 0.2, 15, 4, "Updated")).status)
        assertEquals("Updated", rule.controller.buildCompanionSnapshot().spermTests.single().note)
        assertEquals(CommandStatus.INVALID_PAYLOAD, send(WatchCommand.UpdateSpermTest(9999L, nowMs, 0.2, 15, 4, "Missing")).status)

        assertEquals(CommandStatus.OK, send(WatchCommand.DeleteSpermTest(testId)).status)
        assertTrue(rule.controller.buildCompanionSnapshot().spermTests.isEmpty())

        assertEquals(CommandStatus.INVALID_RANGE, send(WatchCommand.UpdateSettings(SnapshotSettings(goalHours = 99))).status)
        assertEquals(CommandStatus.OK, send(WatchCommand.UpdateSettings(SnapshotSettings(goalHours = 16, morningNotifEnabled = true))).status)
        assertEquals(16, rule.controller.buildCompanionSnapshot().settings.goalHours)

        assertEquals(CommandStatus.INVALID_RANGE, send(WatchCommand.SetNextTestOverride(0L)).status)
        assertEquals(CommandStatus.INVALID_RANGE, send(WatchCommand.SetNextTestOverride(-1_000L)).status)
        assertEquals(null, rule.controller.buildCompanionSnapshot().settings.nextTestOverrideEpochMs)

        assertEquals(CommandStatus.OK, send(WatchCommand.SetNextTestOverride(nowMs + 86_400_000L)).status)
        assertEquals(nowMs + 86_400_000L, rule.controller.buildCompanionSnapshot().settings.nextTestOverrideEpochMs)

        assertEquals(CommandStatus.OK, send(WatchCommand.SetNextTestOverride(null)).status)
        assertEquals(null, rule.controller.buildCompanionSnapshot().settings.nextTestOverrideEpochMs)

        assertEquals(CommandStatus.OK, send(WatchCommand.SetNextTestOverride(nowMs + 86_400_000L)).status)
        assertEquals(CommandStatus.OK, send(WatchCommand.AddSpermTest(nowMs + 1_000L, 0.4, 20, 3, "clears override")).status)
        assertEquals(null, rule.controller.buildCompanionSnapshot().settings.nextTestOverrideEpochMs)

        assertEquals(CommandStatus.OK, send(WatchCommand.RequestSnapshot, nodeId = "phone-1").status)
        assertEquals(listOf("phone-1"), rule.pushedSnapshotNodeIds)

        assertEquals(CommandStatus.OK, send(WatchCommand.ClearAll).status)
        assertTrue(rule.controller.buildCompanionSnapshot().sessions.isEmpty())

        val infoResponse = send(WatchCommand.GetWatchInfo)
        assertEquals(CommandStatus.OK, infoResponse.status)
        assertEquals(expectedWatchInfo, infoResponse.watchInfo)
    }

    @Test
    fun `malformed json and unsupported protocol version are rejected`() = runTest {
        val malformed = handler.handleRequest("phone-1", "{bad".encodeToByteArray())
        assertEquals(CommandStatus.INVALID_PAYLOAD, decode(malformed).status)

        val unsupported = handler.handleRequest(
            "phone-1",
            """{"type":"com.diabb.precioustracker.shared.protocol.WatchCommand.Start","protocolVersion":99}""".encodeToByteArray(),
        )
        assertEquals(CommandStatus.UNSUPPORTED_VERSION, decode(unsupported).status)
    }

    private suspend fun send(command: WatchCommand, nodeId: String = "phone-1"): WatchResponse {
        val encoded = WearProtocol.JsonFormat.encodeToString(WatchCommand.serializer(), command).encodeToByteArray()
        return decode(handler.handleRequest(nodeId, encoded))
    }

    private fun decode(bytes: ByteArray): WatchResponse = WearProtocol.JsonFormat.decodeFromString(WatchResponse.serializer(), bytes.decodeToString())
}
