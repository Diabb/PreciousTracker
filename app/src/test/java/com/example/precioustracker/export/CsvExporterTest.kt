package com.example.precioustracker.export

import com.example.precioustracker.domain.TrackingCalculator
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class CsvExporterTest {

    private lateinit var exporter: CsvExporter

    @Before
    fun setUp() {
        exporter = CsvExporter(TrackingCalculator())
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
    fun `escapeCsvField handles normal numbers and strings safely`() {
        assertEquals("2026-08-25", exporter.escapeCsvField("2026-08-25"))
        assertEquals("15", exporter.escapeCsvField(15))
        assertEquals("true", exporter.escapeCsvField(true))
    }
}
