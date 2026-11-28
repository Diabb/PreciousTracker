package com.diabb.precioustracker.core.backup

import com.diabb.precioustracker.core.data.SpermTestEntity
import com.diabb.precioustracker.core.domain.DaySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class CsvCodecTest {
    @Test
    fun `encode prepends utf8 bom and omits sperm test note column`() {
        val csv = CsvCodec.encode(
            days = listOf(
                DaySummary(
                    date = LocalDate.of(2026, 11, 28),
                    totalMillis = 900 * 60_000L,
                    goalReached = true,
                ),
            ),
            goalHours = 15,
            tests = listOf(
                SpermTestEntity(
                    date = Instant.parse("2026-11-20T12:00:00Z"),
                    concentrationMillionPerMl = 0.5,
                    mobilityPercent = 15,
                    note = "Should not appear",
                ),
            ),
            zone = ZoneOffset.UTC,
        )

        assertTrue(csv.startsWith("\uFEFF"))
        assertFalse(csv.contains("Note"))
        assertFalse(csv.contains("Should not appear"))
        assertTrue(csv.contains("Date,Concentration (M/mL),Mobility (%)"))
        assertTrue(csv.contains("2026-11-20,0.50,15"))
    }

    @Test
    fun `escapeField neutralizes formula prefixes and quotes delimiters`() {
        assertEquals("'=SUM(A1)", CsvCodec.escapeField("=SUM(A1)"))
        assertEquals("'+1+1", CsvCodec.escapeField("+1+1"))
        assertEquals("'-cmd", CsvCodec.escapeField("-cmd"))
        assertEquals("'@user", CsvCodec.escapeField("@user"))
        assertEquals("\"hello, \"\"world\"\"\"", CsvCodec.escapeField("hello, \"world\""))
    }

    @Test
    fun `parse supports semicolon separator and french decimal comma`() {
        val raw = """
            Date;Duration (min);Duration (h);Goal (h);Goal Reached
            2026-11-26;900;15,00;15;YES

            Date;Concentration (M/mL);Mobility (%)
            2026-10-15;0,50;10
        """.trimIndent()

        val parsed = CsvCodec.parse(raw, ZoneOffset.UTC)
        assertTrue(parsed.recognizedHeader)
        assertEquals(listOf(LocalDate.of(2026, 11, 26) to 900L), parsed.days)
        assertEquals(1, parsed.spermTests.size)
        assertEquals(0.5, parsed.spermTests.single().concentrationMillionPerMl!!, 0.001)
        assertEquals(10, parsed.spermTests.single().mobilityPercent)
        assertEquals("", parsed.spermTests.single().note)
    }

    @Test
    fun `parse handles quoted fields with commas`() {
        val row = CsvCodec.parseRow("2026-10-15,\"0,75\",20")
        assertEquals(listOf("2026-10-15", "0,75", "20"), row)
    }

    @Test
    fun `parse returns unrecognized for arbitrary text`() {
        val parsed = CsvCodec.parse("hello world\nnot a backup", ZoneOffset.UTC)
        assertFalse(parsed.recognizedHeader)
        assertTrue(parsed.days.isEmpty())
        assertTrue(parsed.spermTests.isEmpty())
    }
}
