package dev.koda.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubReleaseParserTest {

    @Test
    fun isNewerVersion_comparesSemanticTagsProperly() {
        assertTrue(GitHubReleaseParser.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(GitHubReleaseParser.isNewerVersion("1.2.0", "1.1.9"))
        assertTrue(GitHubReleaseParser.isNewerVersion("v2.0.0-beta1", "1.9.9"))
        assertFalse(GitHubReleaseParser.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(GitHubReleaseParser.isNewerVersion("v0.9.5", "1.0.0"))
    }

    @Test
    fun parseLatestRelease_extractsApkAssetAndMetadata() {
        val raw = """
            {
              "tag_name": "v1.1.0",
              "name": "Koda 1.1.0",
              "body": "Added equalizer and updates.",
              "html_url": "https://github.com/thedreamty/koda/releases/tag/v1.1.0",
              "assets": [
                {"name": "checksums.txt", "browser_download_url": "https://github.com/thedreamty/koda/releases/download/v1.1.0/checksums.txt", "size": 120},
                {"name": "koda-1.1.0.apk", "browser_download_url": "https://objects.githubusercontent.com/koda-1.1.0.apk", "size": 27000000}
              ]
            }
        """.trimIndent()
        val info = GitHubReleaseParser.parseLatestRelease(raw)
        assertNotNull(info)
        assertEquals("v1.1.0", info?.versionTag)
        assertEquals("Koda 1.1.0", info?.title)
        assertEquals("https://objects.githubusercontent.com/koda-1.1.0.apk", info?.apkDownloadUrl)
        assertEquals(27_000_000L, info?.apkSizeBytes)
    }

    @Test
    fun parseLatestRelease_rejectsUntrustedUrls() {
        val raw = """
            {
              "tag_name": "v1.2.0",
              "name": "Bad",
              "html_url": "javascript:alert(1)",
              "assets": [
                {"name": "evil.apk", "browser_download_url": "https://github.com.evil.com/evil.apk", "size": 1000}
              ]
            }
        """.trimIndent()
        val info = GitHubReleaseParser.parseLatestRelease(raw)
        assertNotNull(info)
        assertEquals(AppUpdateRepository.RELEASES_URL, info?.releaseUrl)
        assertNull(info?.apkDownloadUrl)
    }

    @Test
    fun isTrustedGitHubUrl_validatesStrictly() {
        assertTrue(GitHubReleaseParser.isTrustedGitHubUrl("https://github.com/thedreamty/koda/releases"))
        assertTrue(GitHubReleaseParser.isTrustedGitHubUrl("https://objects.githubusercontent.com/release/app.apk"))
        assertFalse(GitHubReleaseParser.isTrustedGitHubUrl("http://github.com/thedreamty/koda/releases"))
        assertFalse(GitHubReleaseParser.isTrustedGitHubUrl("https://github.com.evil.com/app.apk"))
        assertFalse(GitHubReleaseParser.isTrustedGitHubUrl("https://evilgithub.com/app.apk"))
        assertFalse(GitHubReleaseParser.isTrustedGitHubUrl("file:///sdcard/app.apk"))
        assertFalse(GitHubReleaseParser.isTrustedGitHubUrl("javascript:alert(1)"))
    }

    @Test
    fun sanitizeVersionTag_preventsPathTraversal() {
        assertEquals("v1.0.0", GitHubReleaseParser.sanitizeVersionTag("v1.0.0"))
        val sanitized = GitHubReleaseParser.sanitizeVersionTag("../../evil/v1.0")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("/"))
        assertFalse(sanitized.contains("\\"))
        assertEquals("latest", GitHubReleaseParser.sanitizeVersionTag("..."))
    }

    @Test
    fun parseLatestRelease_selectsMatchingAbiApkWhenMultipleExist() {
        val raw = """
            {
              "tag_name": "v1.1.1",
              "name": "Koda 1.1.1",
              "html_url": "https://github.com/thedreamty/koda/releases/tag/v1.1.1",
              "assets": [
                {"name": "koda-v1.1.1-universal.apk", "browser_download_url": "https://github.com/thedreamty/koda/releases/download/v1.1.1/koda-v1.1.1-universal.apk", "size": 70000000},
                {"name": "koda-v1.1.1-arm64-v8a.apk", "browser_download_url": "https://github.com/thedreamty/koda/releases/download/v1.1.1/koda-v1.1.1-arm64-v8a.apk", "size": 24000000},
                {"name": "koda-v1.1.1-armeabi-v7a.apk", "browser_download_url": "https://github.com/thedreamty/koda/releases/download/v1.1.1/koda-v1.1.1-armeabi-v7a.apk", "size": 21000000}
              ]
            }
        """.trimIndent()
        val arm64 = GitHubReleaseParser.parseLatestRelease(raw, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals(
            "https://github.com/thedreamty/koda/releases/download/v1.1.1/koda-v1.1.1-arm64-v8a.apk",
            arm64?.apkDownloadUrl
        )
        assertEquals(24_000_000L, arm64?.apkSizeBytes)

        val arm32 = GitHubReleaseParser.parseLatestRelease(raw, listOf("armeabi-v7a"))
        assertEquals(
            "https://github.com/thedreamty/koda/releases/download/v1.1.1/koda-v1.1.1-armeabi-v7a.apk",
            arm32?.apkDownloadUrl
        )
        assertEquals(21_000_000L, arm32?.apkSizeBytes)
    }

    @Test
    fun parseLatestRelease_fallsBackToUniversalWhenAbiNotProvided() {
        val raw = """
            {
              "tag_name": "v1.1.1",
              "name": "Koda 1.1.1",
              "html_url": "https://github.com/thedreamty/koda/releases/tag/v1.1.1",
              "assets": [
                {"name": "koda-v1.1.1-arm64-v8a.apk", "browser_download_url": "https://github.com/thedreamty/koda/releases/download/v1.1.1/koda-v1.1.1-arm64-v8a.apk", "size": 24000000},
                {"name": "koda-v1.1.1-universal.apk", "browser_download_url": "https://github.com/thedreamty/koda/releases/download/v1.1.1/koda-v1.1.1-universal.apk", "size": 70000000}
              ]
            }
        """.trimIndent()
        val info = GitHubReleaseParser.parseLatestRelease(raw, listOf("x86_64"))
        assertEquals(
            "https://github.com/thedreamty/koda/releases/download/v1.1.1/koda-v1.1.1-universal.apk",
            info?.apkDownloadUrl
        )
        assertEquals(70_000_000L, info?.apkSizeBytes)
    }

    @Test
    fun parseLatestRelease_returnsNullOnMissingTag() {
        assertNull(GitHubReleaseParser.parseLatestRelease("""{"name":"no tag"}"""))
    }
}
