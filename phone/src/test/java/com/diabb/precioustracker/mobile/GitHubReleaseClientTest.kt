package com.diabb.precioustracker.mobile

import com.diabb.precioustracker.mobile.core.update.GitHubReleaseClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubReleaseClientTest {
    @Test
    fun `parseReleaseJson prefers wear apk asset and rejects non-https or untrusted hosts`() {
        val json = """
            {
              "tag_name": "v2.7.0",
              "html_url": "https://github.com/Diabb/PreciousTracker/releases/tag/v2.7.0",
              "assets": [
                {
                  "name": "precioustracker-phone-2.7.0.apk",
                  "browser_download_url": "https://github.com/Diabb/PreciousTracker/releases/download/v2.7.0/precioustracker-phone-2.7.0.apk",
                  "size": 10000000
                },
                {
                  "name": "precioustracker-wear-2.7.0.apk",
                  "browser_download_url": "https://github.com/Diabb/PreciousTracker/releases/download/v2.7.0/precioustracker-wear-2.7.0.apk",
                  "size": 12000000
                },
                {
                  "name": "evil-wear.apk",
                  "browser_download_url": "http://example.com/evil-wear.apk",
                  "size": 1234
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubReleaseClient.parseReleaseJson(json)
        assertNotNull(parsed)
        assertEquals("v2.7.0", parsed?.tagName)
        assertEquals("precioustracker-wear-2.7.0.apk", parsed?.asset?.name)
        assertEquals(12_000_000L, parsed?.asset?.sizeBytes)
    }

    @Test
    fun `parseReleaseJson handles missing tag and untrusted asset urls`() {
        assertNull(GitHubReleaseClient.parseReleaseJson("""{"assets": []}"""))
        val noValidAsset = GitHubReleaseClient.parseReleaseJson(
            """
            {
              "tag_name": "v2.7.0",
              "html_url": "https://github.com/Diabb/PreciousTracker/releases/tag/v2.7.0",
              "assets": [
                {
                  "name": "wear.apk",
                  "browser_download_url": "https://evil.example.org/wear.apk",
                  "size": 1000
                }
              ]
            }
            """.trimIndent(),
        )
        assertNotNull(noValidAsset)
        assertNull(noValidAsset?.asset)
    }

    @Test
    fun `isAllowedDownloadUrl enforces https and github hosts`() {
        assertTrue(GitHubReleaseClient.isAllowedDownloadUrl("https://github.com/Diabb/PreciousTracker/releases/download/v2.7.0/a.apk"))
        assertTrue(GitHubReleaseClient.isAllowedDownloadUrl("https://objects.githubusercontent.com/some/path"))
        assertFalse(GitHubReleaseClient.isAllowedDownloadUrl("http://github.com/Diabb/PreciousTracker/releases/download/v2.7.0/a.apk"))
        assertFalse(GitHubReleaseClient.isAllowedDownloadUrl("https://attacker.com/a.apk"))
        assertFalse(GitHubReleaseClient.isAllowedDownloadUrl("not-a-url"))
    }
}
