package com.diabb.precioustracker.shared

import com.diabb.precioustracker.shared.design.TengwarVectorInscriptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ProjectInvariantsTest {
    private val repoRoot: File by lazy {
        val current = File(".").canonicalFile
        if (File(current, "wear/src/main/AndroidManifest.xml").exists()) {
            current
        } else {
            current.parentFile ?: current
        }
    }

    @Test
    fun manifestsEnforceOfflinePrivacyAndStandaloneInvariants() {
        val wearManifest = File(repoRoot, "wear/src/main/AndroidManifest.xml")
        val mobileManifest = File(repoRoot, "phone/src/main/AndroidManifest.xml")
        assertTrue("Wear manifest missing at $wearManifest", wearManifest.exists())
        assertTrue("Mobile manifest missing at $mobileManifest", mobileManifest.exists())

        listOf(wearManifest, mobileManifest).forEach { manifest ->
            val content = manifest.readText()
            assertFalse(
                "${manifest.path} must never declare android.permission.INTERNET",
                content.contains("android.permission.INTERNET"),
            )
            assertTrue(
                "${manifest.path} must set android:allowBackup=\"false\"",
                content.contains("""android:allowBackup="false""""),
            )
        }

        val wearContent = wearManifest.readText()
        assertTrue(
            "Wear manifest must declare com.google.android.wearable.standalone=true",
            wearContent.contains("""android:name="com.google.android.wearable.standalone"""") &&
                wearContent.contains("""android:value="true""""),
        )
    }

    @Test
    fun wearStringsHaveStrictEnFrParityAndZeroEmojis() {
        assertStringParityAndNoEmojis("wear/src/main/res")
    }

    @Test
    fun mobileStringsHaveStrictEnFrParityAndZeroEmojis() {
        assertStringParityAndNoEmojis("phone/src/main/res")
    }

    @Test
    fun tengwarVectorInscriptionsHaveValidGlyphIndicesAndSvgPaths() {
        val glyphs = TengwarVectorInscriptions.GLYPH_PATHS
        assertTrue("Expected non-empty glyph table", glyphs.isNotEmpty())
        assertTrue(TengwarVectorInscriptions.UPEM > 0f)
        glyphs.forEachIndexed { index, path ->
            assertTrue("Glyph $index must be non-blank SVG path", path.isNotBlank() && path.startsWith("M"))
        }

        listOf(
            TengwarVectorInscriptions.ONE_RING,
            TengwarVectorInscriptions.RANGE_DIAL_DOUBLED,
        ).forEach { inscription ->
            assertTrue("Inscription totalWidth must be positive", inscription.totalWidth > 0)
            assertTrue("Inscription clusters must not be empty", inscription.clusters.isNotEmpty())
            assertEquals(inscription.totalWidth, inscription.clusters.sumOf { it.advance })
            inscription.clusters.forEach { cluster ->
                assertTrue("Cluster advance must be positive", cluster.advance > 0)
                cluster.glyphs.forEach { placement ->
                    assertTrue(
                        "Glyph index ${placement.glyphIndex} out of bounds (size=${glyphs.size})",
                        placement.glyphIndex in glyphs.indices,
                    )
                }
            }
        }
    }

    private fun assertStringParityAndNoEmojis(resRelativePath: String) {
        val enFile = File(repoRoot, "$resRelativePath/values/strings.xml")
        val frFile = File(repoRoot, "$resRelativePath/values-fr/strings.xml")
        assertTrue("Missing $enFile", enFile.exists())
        assertTrue("Missing $frFile", frFile.exists())

        val enStrings = parseEntries(enFile, "string")
        val frStrings = parseEntries(frFile, "string")
        assertEquals(
            "String key mismatch in $resRelativePath (EN-only=${enStrings.keys - frStrings.keys}, FR-only=${frStrings.keys - enStrings.keys})",
            enStrings.keys,
            frStrings.keys,
        )

        val enPlurals = parsePlurals(enFile)
        val frPlurals = parsePlurals(frFile)
        assertEquals(
            "Plurals key mismatch in $resRelativePath (EN-only=${enPlurals.keys - frPlurals.keys}, FR-only=${frPlurals.keys - enPlurals.keys})",
            enPlurals.keys,
            frPlurals.keys,
        )

        (enStrings.values + frStrings.values + enPlurals.values.flatten() + frPlurals.values.flatten()).forEach { text ->
            assertFalse("Emoji found in $resRelativePath strings: '$text'", containsEmoji(text))
        }
    }

    private fun parseEntries(file: File, tag: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName(tag)
        val result = linkedMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as Element
            result[element.getAttribute("name")] = element.textContent
        }
        return result
    }

    private fun parsePlurals(file: File): Map<String, List<String>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("plurals")
        val result = linkedMapOf<String, List<String>>()
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as Element
            val items = element.getElementsByTagName("item")
            val texts = (0 until items.length).map { items.item(it).textContent }
            result[element.getAttribute("name")] = texts
        }
        return result
    }

    private fun containsEmoji(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val codePoint = text.codePointAt(i)
            val isEmoji = codePoint in 0x1F300..0x1FAFF ||
                codePoint in 0x2600..0x27BF ||
                codePoint == 0xFE0F ||
                codePoint == 0x200D
            if (isEmoji) return true
            i += Character.charCount(codePoint)
        }
        return false
    }
}
