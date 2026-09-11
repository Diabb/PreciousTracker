package com.example.precioustracker.export

import com.example.precioustracker.domain.TrackingCalculator
import com.example.precioustracker.domain.time.FakeTimeProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class CsvExporterTest {

    private lateinit var exporter: CsvExporter
    private lateinit var fakeTimeProvider: FakeTimeProvider

    @Before
    fun setUp() {
        fakeTimeProvider = FakeTimeProvider(Instant.parse("2026-08-25T12:00:00Z"), ZoneId.of("UTC"))
        exporter = CsvExporter(TrackingCalculator(), fakeTimeProvider)
    }

    @Test
    fun `exportDailyReport prepends UTF-8 BOM byte order mark`() {
        val csv = exporter.exportDailyReport(emptyList(), 15, fakeTimeProvider.now())
        assertTrue(csv.startsWith("\uFEFF"))
    }

    @Test
    fun `escapeCsvField wraps comma and quote containing strings in double quotes according to RFC 4180`() {
        val input = "Hello, \"World\""
        val escaped = exporter.escapeCsvField(input)
        assertEquals("\"Hello, \"\"World\"\"\"", escaped)
    }

    @Test
    fun `escapeCsvField neutralizes formula injection triggers`() {
        val formulaInput = "=1+1"
        val escaped = exporter.escapeCsvField(formulaInput)
        assertEquals("'=1+1", escaped)
    }

    @Test
    fun `exportDailyReport uses ZoneId from TimeProvider by default`() {
        val csv = exporter.exportDailyReport(emptyList(), 15, fakeTimeProvider.now())
        assertTrue(csv.contains("export_date,2026-08-25"))
    }
}
