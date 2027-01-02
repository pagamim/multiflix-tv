package com.application.multiflix

import com.application.multiflix.update.AppChangelog
import com.application.multiflix.update.ChangelogAction
import com.application.multiflix.update.changelogAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogTest {

    @Test
    fun currentReleaseHasSimpleNotesInBothLanguages() {
        val note = AppChangelog.noteFor(10203)
        assertNotNull(note)
        assertEquals("1.2.3", note!!.versionName)
        assertTrue(note.items.isNotEmpty())
        note.items.forEach { item ->
            assertTrue(item.pt.isNotBlank())
            assertTrue(item.en.isNotBlank())
        }
        assertTrue(AppChangelog.releases.none { it.versionCode < 10203 && it.items.isEmpty() })
        val hotfix = AppChangelog.noteFor(10204)
        assertNotNull(hotfix)
        assertEquals("1.2.4", hotfix!!.versionName)
        assertTrue(hotfix.items.isNotEmpty())
        hotfix.items.forEach { item ->
            assertTrue(item.pt.isNotBlank())
            assertTrue(item.en.isNotBlank())
        }
        val hotfix2 = AppChangelog.noteFor(10205)
        assertNotNull(hotfix2)
        assertEquals("1.2.5", hotfix2!!.versionName)
        assertTrue(hotfix2.items.isNotEmpty())
        hotfix2.items.forEach { item ->
            assertTrue(item.pt.isNotBlank())
            assertTrue(item.en.isNotBlank())
        }
        val current = AppChangelog.noteFor(10206)
        assertNotNull(current)
        assertEquals("1.2.6", current!!.versionName)
        assertTrue(current.items.isNotEmpty())
        current.items.forEach { item ->
            assertTrue(item.pt.isNotBlank())
            assertTrue(item.en.isNotBlank())
        }
        val previous = AppChangelog.noteFor(10207)
        assertNotNull(previous)
        assertEquals("1.2.7", previous!!.versionName)
        assertTrue(previous.items.isNotEmpty())
        previous.items.forEach { item ->
            assertTrue(item.pt.isNotBlank())
            assertTrue(item.en.isNotBlank())
        }
        val newest = AppChangelog.noteFor(10208)
        assertNotNull(newest)
        assertEquals("1.2.8", newest!!.versionName)
        assertTrue(newest.items.isNotEmpty())
        newest.items.forEach { item ->
            assertTrue(item.pt.isNotBlank())
            assertTrue(item.en.isNotBlank())
        }
        val latest = AppChangelog.noteFor(10210)
        assertNotNull(latest)
        assertEquals("1.2.10", latest!!.versionName)
        assertTrue(latest.items.isNotEmpty())
        latest.items.forEach { item ->
            assertTrue(item.pt.isNotBlank())
            assertTrue(item.en.isNotBlank())
        }
        val newestRelease = AppChangelog.noteFor(10212)
        assertNotNull(newestRelease)
        assertEquals("1.2.12", newestRelease!!.versionName)
        assertTrue(newestRelease.items.isNotEmpty())
        newestRelease.items.forEach { item ->
            assertTrue(item.pt.isNotBlank())
            assertTrue(item.en.isNotBlank())
        }
        val latestRelease = AppChangelog.noteFor(10213)
        assertNotNull(latestRelease)
        assertEquals("1.2.13", latestRelease!!.versionName)
        assertTrue(latestRelease.items.isNotEmpty())
        latestRelease.items.forEach { item ->
            assertTrue(item.pt.isNotBlank())
            assertTrue(item.en.isNotBlank())
        }
        val currentRelease = AppChangelog.noteFor(10214)
        assertNotNull(currentRelease)
        assertEquals("1.2.14", currentRelease!!.versionName)
        assertTrue(currentRelease.items.isNotEmpty())
        currentRelease.items.forEach { item ->
            assertTrue(item.pt.isNotBlank())
            assertTrue(item.en.isNotBlank())
        }
        val updateCheckFix = AppChangelog.noteFor(10215)
        assertNotNull(updateCheckFix)
        assertEquals("1.2.15", updateCheckFix!!.versionName)
        assertTrue(updateCheckFix.items.isNotEmpty())
        updateCheckFix.items.forEach { item ->
            assertTrue(item.pt.isNotBlank())
            assertTrue(item.en.isNotBlank())
        }
        val updaterHardening = AppChangelog.noteFor(10216)
        assertNotNull(updaterHardening)
        assertEquals("1.2.16", updaterHardening!!.versionName)
        assertTrue(updaterHardening.items.isNotEmpty())
        updaterHardening.items.forEach { item ->
            assertTrue(item.pt.isNotBlank())
            assertTrue(item.en.isNotBlank())
        }
    }

    @Test
    fun changelogActionDecidesWhenToShowNotes() {
        // Fresh install: only save the current version, no popup.
        assertEquals(ChangelogAction.SAVE_ONLY, changelogAction(0, 10203, 1_000L, 1_000L))
        // Existing install updated before the stored-version key existed: show once.
        assertEquals(ChangelogAction.SHOW, changelogAction(0, 10203, 1_000L, 2_000L))
        // Normal update from a stored older version: show.
        assertEquals(ChangelogAction.SHOW, changelogAction(10202, 10203, 1_000L, 2_000L))
        // Same version: nothing to do.
        assertEquals(ChangelogAction.NONE, changelogAction(10203, 10203, 1_000L, 2_000L))
        // Downgrade (test build or reinstall of an older APK): save, no popup.
        assertEquals(ChangelogAction.SAVE_ONLY, changelogAction(10203, 10202, 1_000L, 2_000L))
    }
}
