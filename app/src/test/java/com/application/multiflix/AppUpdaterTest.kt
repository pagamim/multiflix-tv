package com.application.multiflix

import com.application.multiflix.update.parseLatestRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun latestReleasePicksHighestApkAssetAndDigest() {
        val raw = """
            {
              "tag_name": "v1.2.0",
              "name": "MultiFlix TV 1.2.0",
              "draft": false,
              "assets": [
                {"name": "multiflix-tv-10200.apk", "browser_download_url": "https://github.com/pagamim/multiflix-tv/releases/download/v1.2.0/multiflix-tv-10200.apk", "size": 4000000, "digest": "sha256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"},
                {"name": "notes.txt", "browser_download_url": "https://github.com/pagamim/multiflix-tv/releases/download/v1.2.0/notes.txt", "size": 10},
                {"name": "multiflix-tv-10100.apk", "browser_download_url": "https://github.com/pagamim/multiflix-tv/releases/download/v1.1.0/multiflix-tv-10100.apk", "size": 3900000}
              ]
            }
        """.trimIndent()
        val release = parseLatestRelease(raw)
        assertEquals(10200, release?.versionCode)
        assertEquals("1.2.0", release?.versionName)
        assertEquals("https://github.com/pagamim/multiflix-tv/releases/download/v1.2.0/multiflix-tv-10200.apk", release?.apkUrl)
        assertEquals("a".repeat(64), release?.sha256)
        assertEquals(4_000_000L, release?.apkSize)
    }

    @Test
    fun releaseWithoutDigestOrApkIsHandled() {
        val noDigest = """
            {"tag_name":"v1.1.0","assets":[{"name":"multiflix-tv-10100.apk","browser_download_url":"https://example.com/multiflix-tv-10100.apk","size":100}]}
        """.trimIndent()
        val release = parseLatestRelease(noDigest)
        assertEquals(10100, release?.versionCode)
        assertNull(release?.sha256)

        assertNull(parseLatestRelease("""{"tag_name":"v1.1.0","assets":[]}"""))
        assertNull(parseLatestRelease("""{"tag_name":"v1.1.0","draft":true,"assets":[{"name":"multiflix-tv-10100.apk","browser_download_url":"https://example.com/a.apk"}]}"""))
        assertNull(parseLatestRelease("""{"tag_name":"v1.1.0","assets":[{"name":"multiflix-tv-10100.apk","browser_download_url":"http://example.com/a.apk"}]}"""))
        assertNull(parseLatestRelease("not json"))
    }


    @Test
    fun fixedApkAssetTakesVersionFromReleaseTag() {
        val raw = """
            {
              "tag_name": "v1.2.7",
              "name": "MultiFlix 1.2.7",
              "draft": false,
              "prerelease": false,
              "assets": [
                {"name": "multiflix-tv.apk", "browser_download_url": "https://github.com/pagamim/multiflix-tv/releases/download/v1.2.7/multiflix-tv.apk", "size": 4100000, "digest": "sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"}
              ]
            }
        """.trimIndent()
        val release = parseLatestRelease(raw)
        assertEquals(10207, release?.versionCode)
        assertEquals("1.2.7", release?.versionName)
        assertEquals("https://github.com/pagamim/multiflix-tv/releases/download/v1.2.7/multiflix-tv.apk", release?.apkUrl)
        assertEquals("b".repeat(64), release?.sha256)
        assertEquals(4_100_000L, release?.apkSize)
    }

    @Test
    fun fixedAssetWithoutTagVersionOrPrereleaseIsIgnored() {
        assertNull(
            parseLatestRelease(
                """{"tag_name":"nightly","assets":[{"name":"multiflix-tv.apk","browser_download_url":"https://example.com/multiflix-tv.apk"}]}"""
            )
        )
        assertNull(
            parseLatestRelease(
                """{"tag_name":"v1.2.7","prerelease":true,"assets":[{"name":"multiflix-tv.apk","browser_download_url":"https://example.com/multiflix-tv.apk"}]}"""
            )
        )
    }
}
