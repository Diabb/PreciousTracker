package com.diabb.precioustracker.shared

import com.diabb.precioustracker.shared.backup.BackupPayloadV1
import com.diabb.precioustracker.shared.backup.BackupSegment
import com.diabb.precioustracker.shared.backup.BackupSession
import com.diabb.precioustracker.shared.backup.BackupSettings
import com.diabb.precioustracker.shared.backup.BackupSpermTest
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DomainValidation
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
            WatchCommand.ResumeAt(1_700_000_000_000L),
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
            WatchCommand.GetWatchInfo,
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
            watchInfo = com.diabb.precioustracker.shared.protocol.WatchAppInfo(
                packageName = "com.diabb.precioustracker.debug",
                versionName = "2.5.0",
                versionCode = 250L,
                signingCertSha256 = "abcdef",
                canRequestPackageInstalls = true,
            ),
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

    @Test
    fun `domain validation rejects invalid inputs and sanitizes backup payload`() {
        assertFalse(DomainValidation.isValidSpermTest(1_000L, Double.NaN, 10, 3))
        assertFalse(DomainValidation.isValidSpermTest(1_000L, null, null, 3))
        assertFalse(DomainValidation.isValidSpermTest(1_000L, 1.0, 101, 3))
        assertFalse(DomainValidation.isValidSpermTest(1_000L, 1.0, 10, 0))
        assertTrue(DomainValidation.isValidSpermTest(1_000L, 0.5, 10, 3))

        assertFalse(DomainValidation.isValidSettings(SnapshotSettings(goalHours = 0)))
        assertFalse(DomainValidation.isValidSettings(SnapshotSettings(morningHour = 24)))
        assertFalse(DomainValidation.isValidSettings(SnapshotSettings(eveningMinute = 60)))
        assertTrue(DomainValidation.isValidSettings(SnapshotSettings(goalHours = 15, morningHour = 8, eveningHour = 21)))

        val exportedAt = 20_000L
        val payload = BackupPayloadV1(
            exportedAtEpochMs = exportedAt,
            settings = BackupSettings(
                goalHours = 99,
                goalNotifEnabled = true,
                pauseNotifEnabled = true,
                morningNotifEnabled = true,
                morningHour = 25,
                morningMinute = -1,
                eveningNotifEnabled = null,
                eveningHour = 23,
                eveningMinute = 99,
                nextTestOverrideEpochMs = -5L,
            ),
            sessions = listOf(
                BackupSession(1_000L, null, false, listOf(BackupSegment(1_000L, null))),
                BackupSession(5_000L, 15_000L, true, listOf(BackupSegment(5_000L, 15_000L))),
                BackupSession(30_000L, 40_000L, true, listOf(BackupSegment(30_000L, 36_000L), BackupSegment(35_000L, 40_000L))),
            ),
            spermTests = listOf(
                BackupSpermTest(1_000L, Double.NaN, 10, 3, "bad"),
                BackupSpermTest(2_000L, 0.4, 15, 4, "  " + "x".repeat(1_200) + "  "),
                BackupSpermTest(2_000L, 0.4, 15, 4, "duplicate"),
            ),
        )

        val sanitized = DomainValidation.sanitizeBackupPayloadToSnapshot(payload)
        assertEquals(DomainConstants.MAX_GOAL_HOURS, sanitized.settings.goalHours)
        assertEquals(DomainValidation.MAX_HOUR, sanitized.settings.morningHour)
        assertEquals(0, sanitized.settings.morningMinute)
        assertEquals(DomainValidation.MAX_MINUTE, sanitized.settings.eveningMinute)
        assertNull(sanitized.settings.nextTestOverrideEpochMs)
        assertEquals(1, sanitized.sessions.size)
        assertEquals(exportedAt, sanitized.sessions.single().endedAtEpochMs)
        assertEquals(SnapshotSessionState.COMPLETED, sanitized.sessions.single().state)
        assertEquals(1, sanitized.spermTests.size)
        assertEquals(DomainConstants.MAX_NOTE_LENGTH, sanitized.spermTests.single().note.length)
    }

    @Test
    fun `backup sanitization deduplicates sperm tests with mobility and trimmed sessions by effective start`() {
        val exportedAt = 100_000L
        val payload = BackupPayloadV1(
            exportedAtEpochMs = exportedAt,
            settings = BackupSettings(15, true, true, false, 8, 0),
            sessions = listOf(
                // First session has declared start 10_000L, effective segment start 20_000L (simulates trimmed start)
                BackupSession(10_000L, 40_000L, true, listOf(BackupSegment(20_000L, 40_000L))),
                // Second session uses the effective start 20_000L directly -> must be deduplicated
                BackupSession(20_000L, 40_000L, true, listOf(BackupSegment(20_000L, 40_000L))),
            ),
            spermTests = listOf(
                BackupSpermTest(5_000L, 1.0, 20, 3, "a"),
                BackupSpermTest(5_000L, 1.0, 35, 3, "b"),
                BackupSpermTest(5_000L, 1.0, 20, 3, "dup"),
            ),
        )

        val sanitized = DomainValidation.sanitizeBackupPayloadToSnapshot(payload)
        assertEquals(1, sanitized.sessions.size)
        assertEquals(20_000L, sanitized.sessions.single().startedAtEpochMs)
        assertEquals(2, sanitized.spermTests.size)
    }
}
