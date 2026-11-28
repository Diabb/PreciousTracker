package com.diabb.precioustracker.export

import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.SessionWithSegments
import com.diabb.precioustracker.data.SpermTestResult
import com.diabb.precioustracker.data.TrackingSegment
import com.diabb.precioustracker.data.TrackingSession
import com.diabb.precioustracker.domain.TrackingCalculator
import com.diabb.precioustracker.domain.time.FakeTimeProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class CsvImporterTest {

    private val importer = CsvImporter()

    @Test
    fun parseRoundTripsCsvExporterWithDailyAndSpermTests() {
        val zone = ZoneOffset.UTC
        val now = Instant.parse("2026-11-28T14:00:00Z")
        val exporter = CsvExporter(TrackingCalculator(), FakeTimeProvider(now, zone))

        val day1Start = Instant.parse("2026-11-26T06:00:00Z")
        val day1End = Instant.parse("2026-11-26T21:30:00Z")
        val day2Start = Instant.parse("2026-11-27T07:00:00Z")
        val day2End = Instant.parse("2026-11-27T22:15:00Z")

        val sessions = listOf(
            SessionWithSegments(
                session = TrackingSession(id = 1, startedAt = day1Start, endedAt = day1End, status = SessionStatus.COMPLETED),
                segments = listOf(TrackingSegment(id = 1, sessionId = 1, startedAt = day1Start, endedAt = day1End)),
            ),
            SessionWithSegments(
                session = TrackingSession(id = 2, startedAt = day2Start, endedAt = day2End, status = SessionStatus.COMPLETED),
                segments = listOf(TrackingSegment(id = 2, sessionId = 2, startedAt = day2Start, endedAt = day2End)),
            ),
        )
        val spermTests = listOf(
            SpermTestResult(
                id = 1,
                date = LocalDate.of(2026, 11, 15).atStartOfDay(zone).toInstant(),
                concentrationMillionPerMl = 0.4,
                mobilityPercent = 5,
                note = "=note, \"quoted\"",
                createdAt = Instant.parse("2026-11-15T10:00:00Z"),
            ),
        )

        val csv = exporter.exportDailyReport(sessions, goalHours = 15, now = now, spermTests = spermTests, zoneId = zone)
        val parsed = importer.parse(csv)

        assertEquals(15, parsed.goalHours)
        assertEquals(2, parsed.dailyEntries.size)
        assertEquals(LocalDate.of(2026, 11, 27), parsed.dailyEntries[0].date)
        assertEquals(54900L, parsed.dailyEntries[0].totalSeconds)
        assertEquals(LocalDate.of(2026, 11, 26), parsed.dailyEntries[1].date)
        assertEquals(55800L, parsed.dailyEntries[1].totalSeconds)

        assertEquals(1, parsed.spermTests.size)
        val test = parsed.spermTests[0]
        assertEquals(LocalDate.of(2026, 11, 15), test.date)
        assertEquals(0.4, test.concentrationMillionPerMl!!, 0.0001)
        assertEquals(5, test.mobilityPercent)
        assertEquals("=note, \"quoted\"", test.note)
        assertEquals(Instant.parse("2026-11-15T10:00:00Z"), test.createdAt)
    }

    @Test
    fun parseSkipsZeroSecondDaysAndHandlesBom() {
        val csv = "\uFEFF" + """
            metadata,report_type,daily_summaries
            metadata,export_date,2026-11-28
            metadata,daily_goal_hours,15

            date,total_duration_formatted,total_seconds,goal_reached_percent,is_goal_reached
            2026-11-28,04h02,14534,26%,false
            2026-10-17,00h00,0,0%,false
            2026-10-11,23h59,86398,100%,true
        """.trimIndent()

        val parsed = importer.parse(csv)

        assertEquals(15, parsed.goalHours)
        assertEquals(2, parsed.dailyEntries.size)
        assertEquals(14534L, parsed.dailyEntries[0].totalSeconds)
        assertEquals(86398L, parsed.dailyEntries[1].totalSeconds)
        assertTrue(parsed.spermTests.isEmpty())
    }

    @Test
    fun parseReturnsEmptyReportOnGarbageInput() {
        val parsed = importer.parse("not,a,valid,csv\nfoo,bar,baz")

        assertNull(parsed.goalHours)
        assertTrue(parsed.dailyEntries.isEmpty())
        assertTrue(parsed.spermTests.isEmpty())
    }

    @Test
    fun findLatestCsvInDirectoriesPicksNewestNonEmptyAcrossDirs() {
        val root = java.nio.file.Files.createTempDirectory("csv_import_test").toFile()
        try {
            val exportsDir = java.io.File(root, "exports").apply { mkdirs() }
            val older = java.io.File(exportsDir, "old.csv").apply {
                writeText("date,total_duration_formatted,total_seconds\n")
                setLastModified(1_000L)
            }
            val newerInRoot = java.io.File(root, "backup.csv").apply {
                writeText("date,total_duration_formatted,total_seconds\n")
                setLastModified(2_000L)
            }
            java.io.File(root, "empty.csv").apply {
                writeText("")
                setLastModified(3_000L)
            }

            val found = importer.findLatestCsvInDirectories(listOf(exportsDir, root))
            assertEquals(newerInRoot.absolutePath, found?.absolutePath)
            assertTrue(older.exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
