package com.application.multiflix

import com.application.multiflix.update.AppUpdater
import com.application.multiflix.update.LOCALIZED_NOTES_MARKER
import com.application.multiflix.update.defaultReleasesApiUrl
import com.application.multiflix.update.parseLatestDevRelease
import com.application.multiflix.update.parseLatestRelease
import com.application.multiflix.update.parseReleaseNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun releaseNotesComeFromBodyBulletsAndIgnoreHeadingsAndSignature() {
        val raw = """
            {
              "tag_name": "v1.2.9",
              "body": "### Added\n- **Mandatory update popup:** checks every hour.\n  It waits until playback ends.\n- Horizontal menu focus wraps around.\n\n### Fixed\n- Small fix.\n\nAPK assinado da versão 1.2.9 (versionCode 10209). SHA-256: abc.",
              "assets": [
                {"name": "multiflix-tv.apk", "browser_download_url": "https://github.com/pagamim/multiflix-tv/releases/download/v1.2.9/multiflix-tv.apk", "size": 4100000}
              ]
            }
        """.trimIndent()
        val release = parseLatestRelease(raw)
        assertEquals(10209, release?.versionCode)
        val notes = release!!.notes.map { it.en }
        assertEquals(3, notes.size)
        assertEquals("Mandatory update popup: checks every hour. It waits until playback ends.", notes[0])
        assertEquals("Horizontal menu focus wraps around.", notes[1])
        assertEquals("Small fix.", notes[2])
        assertTrue(release.notes.all { it.pt == it.en })
        assertEquals(listOf("Plain note."), parseReleaseNotes("Plain note.").map { it.en })
        assertTrue(parseReleaseNotes("APK assinado da versão 1.2.9.").isEmpty())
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

    @Test
    fun localizedNotesAreCutWithPlainStringOpsAndNeverThrow() {
        // The hidden MF_NOTES_JSON block is read with plain string operations, not a regex:
        // Android's ICU engine rejected a bare closing brace in the old pattern and crashed the
        // app / update check on the TV while the JVM tests passed. Keep the pattern-free contract.
        val body = """
            ### Corrigido
            - Nota em português.

            <!-- MF_NOTES_JSON
            {"pt":["Nota com {chaves} no texto.","Segunda nota."],"en":["Note with {braces} in the text.","Second note."]}
            -->
        """.trimIndent()
        val notes = parseReleaseNotes(body)
        assertEquals(2, notes.size)
        assertEquals("Nota com {chaves} no texto.", notes[0].pt)
        assertEquals("Note with {braces} in the text.", notes[0].en)
        assertEquals("MF_NOTES_JSON", LOCALIZED_NOTES_MARKER)
        // Any malformed or partial body must return a list, never throw.
        assertTrue(parseReleaseNotes("<!-- MF_NOTES_JSON {\"pt\":[\"a\"\n- fallback nota").isNotEmpty())
        assertTrue(parseReleaseNotes("").isEmpty())
        assertTrue(parseReleaseNotes("<!-- MF_NOTES_JSON -->").isEmpty())
    }

    @Test
    fun localizedReleaseNotesKeepBothLanguagesAndHideJsonBlock() {
        val body = """
            ### Corrigido
            - Nota em português.

            <!-- MF_NOTES_JSON
            {"pt":["Nota em português.","Segunda nota."],"en":["Portuguese note.","Second note."]}
            -->
        """.trimIndent()
        val notes = parseReleaseNotes(body)
        assertEquals(2, notes.size)
        assertEquals("Nota em português.", notes[0].pt)
        assertEquals("Portuguese note.", notes[0].en)
        assertEquals("Segunda nota.", notes[1].pt)
        assertEquals("Second note.", notes[1].en)
        // Old-style bodies without the JSON block keep their existing behavior.
        val plain = parseReleaseNotes("- One note.\n- APK assinado da versão 1.2.9.")
        assertEquals(listOf("One note."), plain.map { it.en })
    }

    @Test
    fun devReleaseListPicksNewestPrereleaseAndIgnoresProduction() {
        val raw = """
            [
              {
                "tag_name": "dev-100099",
                "name": "MultiFlix Dev 1.3.0-dev.99",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {"name": "multiflix-dev.apk", "browser_download_url": "https://github.com/pagamim/multiflix-tv/releases/download/dev-100099/multiflix-dev.apk", "size": 5000000}
                ]
              },
              {
                "tag_name": "dev-100047",
                "name": "MultiFlix Dev 1.3.0-dev.47",
                "draft": false,
                "prerelease": true,
                "body": "- Dev build 1.3.0-dev.47 (100047) from branch dev.\n- APK assinado da versão dev 1.3.0-dev.47 (versionCode 100047). SHA-256: abc.",
                "assets": [
                  {"name": "multiflix-dev.apk", "browser_download_url": "https://github.com/pagamim/multiflix-tv/releases/download/dev-100047/multiflix-dev.apk", "size": 5000000, "digest": "sha256:CCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCC"}
                ]
              },
              {
                "tag_name": "dev-100046",
                "name": "MultiFlix Dev 1.3.0-dev.46",
                "draft": false,
                "prerelease": true,
                "assets": [
                  {"name": "multiflix-dev.apk", "browser_download_url": "https://github.com/pagamim/multiflix-tv/releases/download/dev-100046/multiflix-dev.apk", "size": 4990000}
                ]
              },
              {
                "tag_name": "v1.2.10",
                "name": "MultiFlix 1.2.10",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {"name": "multiflix-tv.apk", "browser_download_url": "https://github.com/pagamim/multiflix-tv/releases/download/v1.2.10/multiflix-tv.apk", "size": 4147820}
                ]
              }
            ]
        """.trimIndent()
        val release = parseLatestDevRelease(raw)
        assertEquals(100047, release?.versionCode)
        assertEquals("1.3.0-dev.47", release?.versionName)
        assertEquals(
            "https://github.com/pagamim/multiflix-tv/releases/download/dev-100047/multiflix-dev.apk",
            release?.apkUrl
        )
        assertEquals("c".repeat(64), release?.sha256)
        assertEquals(5_000_000L, release?.apkSize)
        assertEquals(listOf("Dev build 1.3.0-dev.47 (100047) from branch dev."), release?.notes?.map { it.en })
    }

    @Test
    fun devReleaseRequiresPrereleaseTagAndFixedDevAsset() {
        val draftOnly = """
            [{"tag_name":"dev-100047","name":"MultiFlix Dev 1.3.0-dev.47","draft":true,"prerelease":true,
              "assets":[{"name":"multiflix-dev.apk","browser_download_url":"https://example.com/multiflix-dev.apk"}]}]
        """.trimIndent()
        assertNull(parseLatestDevRelease(draftOnly))

        val wrongAsset = """
            [{"tag_name":"dev-100047","name":"MultiFlix Dev 1.3.0-dev.47","prerelease":true,
              "assets":[{"name":"multiflix-tv.apk","browser_download_url":"https://example.com/multiflix-tv.apk"}]}]
        """.trimIndent()
        assertNull(parseLatestDevRelease(wrongAsset))

        val httpAsset = """
            [{"tag_name":"dev-100047","name":"MultiFlix Dev 1.3.0-dev.47","prerelease":true,
              "assets":[{"name":"multiflix-dev.apk","browser_download_url":"http://example.com/multiflix-dev.apk"}]}]
        """.trimIndent()
        assertNull(parseLatestDevRelease(httpAsset))

        val productionOnly = """
            [{"tag_name":"v1.2.10","name":"MultiFlix 1.2.10","prerelease":false,
              "assets":[{"name":"multiflix-dev.apk","browser_download_url":"https://example.com/multiflix-dev.apk"}]}]
        """.trimIndent()
        assertNull(parseLatestDevRelease(productionOnly))
        assertNull(parseLatestDevRelease("not json"))
    }

    @Test
    fun devAndProductionUpdatersUseSeparateReleaseEndpoints() {
        assertEquals(AppUpdater.RELEASES_API_URL, defaultReleasesApiUrl(false))
        assertEquals(AppUpdater.DEV_RELEASES_API_URL, defaultReleasesApiUrl(true))
        assertTrue(AppUpdater.RELEASES_API_URL.endsWith("/releases/latest"))
        assertTrue(AppUpdater.DEV_RELEASES_API_URL.contains("/releases?per_page="))
    }
}
