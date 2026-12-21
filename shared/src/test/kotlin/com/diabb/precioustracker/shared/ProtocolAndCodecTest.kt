package com.diabb.precioustracker.shared

import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.GzipCodec
import com.diabb.precioustracker.shared.protocol.SnapshotSegment
import com.diabb.precioustracker.shared.protocol.SnapshotSession
import com.diabb.precioustracker.shared.protocol.SnapshotSessionState
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import com.diabb.precioustracker.shared.protocol.WearProtocol
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream

class ProtocolAndCodecTest {
    @Test
    fun `snapshot serialization round trip preserves all fields`() {
        val snapshot = CompanionSnapshot(
            protocolVersion = WearProtocol.PROTOCOL_VERSION,
            revisionEpochMs = 1_700_000_000_000L,
            settings = SnapshotSettings(
                goalHours = 15,
                goalNotifEnabled = true,
                pauseNotifEnabled = false,
                morningNotifEnabled = true,
                morningHour = 7,
                morningMinute = 30,
                eveningNotifEnabled = true,
                eveningHour = 21,
                eveningMinute = 15,
                nextTestOverrideEpochMs = 1_710_000_000_000L,
            ),
            sessions = listOf(
                SnapshotSession(
                    id = 42L,
                    startedAtEpochMs = 1_699_990_000_000L,
                    endedAtEpochMs = null,
                    state = SnapshotSessionState.ACTIVE,
                    isManual = false,
                    segments = listOf(SnapshotSegment(1_699_990_000_000L, null)),
                ),
            ),
            spermTests = listOf(
                SnapshotSpermTest(
                    id = 1L,
                    dateEpochMs = 1_699_000_000_000L,
                    concentrationMillionPerMl = 0.4,
                    mobilityPercent = 12,
                    abstinenceDays = 3,
                    note = "Lab check",
                ),
            ),
        )

        val encoded = WearProtocol.JsonFormat.encodeToString(CompanionSnapshot.serializer(), snapshot)
        val decoded = WearProtocol.JsonFormat.decodeFromString(CompanionSnapshot.serializer(), encoded)
        assertEquals(snapshot, decoded)
    }

    @Test
    fun `all watch commands and response round trip cleanly`() {
        val commands = listOf<WatchCommand>(
            WatchCommand.Start,
            WatchCommand.Pause,
            WatchCommand.Resume,
            WatchCommand.Finish,
            WatchCommand.RequestSnapshot,
            WatchCommand.ClearAll,
            WatchCommand.AddManualSession(100L, 200L),
            WatchCommand.RemoveWearTime(110L, 150L, targetDateEpochDay = 19_000L),
            WatchCommand.DeleteSession(7L),
            WatchCommand.AddSpermTest(1_700_000_000_000L, 0.8, 20, 4, "Note"),
            WatchCommand.DeleteSpermTest(3L),
            WatchCommand.UpdateSettings(SnapshotSettings(goalHours = 16)),
            WatchCommand.SetNextTestOverride(1_720_000_000_000L),
        )

        commands.forEach { cmd ->
            val encoded = WearProtocol.JsonFormat.encodeToString(WatchCommand.serializer(), cmd)
            val decoded = WearProtocol.JsonFormat.decodeFromString(WatchCommand.serializer(), encoded)
            assertEquals(cmd, decoded)
        }

        val response = WatchResponse(
            status = CommandStatus.OK,
            revisionEpochMs = 123L,
            importedSessions = 4,
            importedTests = 1,
            settingsApplied = true,
        )
        val encodedResponse = WearProtocol.JsonFormat.encodeToString(WatchResponse.serializer(), response)
        val decodedResponse = WearProtocol.JsonFormat.decodeFromString(WatchResponse.serializer(), encodedResponse)
        assertEquals(response, decodedResponse)
    }

    @Test
    fun `gzip codec round trips and rejects oversized or malformed streams`() {
        val payload = "precious-tracker-snapshot".repeat(200).encodeToByteArray()
        val compressed = GzipCodec.compress(payload)
        val decompressed = GzipCodec.decompressBounded(ByteArrayInputStream(compressed), maxBytes = 10_000)
        assertArrayEquals(payload, decompressed)

        val rejected = GzipCodec.decompressBounded(ByteArrayInputStream(compressed), maxBytes = payload.size - 1)
        assertNull(rejected)

        val malformed = GzipCodec.decompressBounded(ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)), maxBytes = 1024)
        assertNull(malformed)
    }
}
