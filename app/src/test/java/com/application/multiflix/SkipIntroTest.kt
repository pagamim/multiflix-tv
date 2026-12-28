package com.application.multiflix

import com.application.multiflix.core.database.IntroSegmentEntity
import com.application.multiflix.playback.buildManualIntroSegment
import com.application.multiflix.playback.buildIntroContentKey
import com.application.multiflix.playback.introSkipTargetMs
import com.application.multiflix.playback.isIntroSegmentActive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipIntroTest {

    @Test
    fun buildsMovieAndEpisodeContentKeys() {
        assertEquals(
            "filmes/the-trust/",
            buildIntroContentKey("filmes/the-trust/", "page", null, null)
        )
        assertEquals(
            "page::series",
            buildIntroContentKey(null, "page::series", null, null)
        )
        assertEquals(
            "series/episode:S2E3",
            buildIntroContentKey("series/episode", "page", 2, 3)
        )
        assertEquals(
            "series/episode",
            buildIntroContentKey("series/episode", "page", 2, null)
        )
        assertEquals(
            "series/episode",
            buildIntroContentKey("series/episode", "page", null, 3)
        )
    }

    @Test
    fun activeWindowHonorsStartAndEndMarginsAndMinimumLength() {
        val segment = IntroSegmentEntity(
            contentKey = "k",
            startSeconds = 10.0,
            endSeconds = 40.0,
            source = "manual",
            updatedAt = 1L
        )
        assertFalse(isIntroSegmentActive(segment, 9.99))
        assertTrue(isIntroSegmentActive(segment, 10.0))
        assertTrue(isIntroSegmentActive(segment, 39.49))
        assertFalse(isIntroSegmentActive(segment, 39.5))
        assertFalse(isIntroSegmentActive(null, 20.0))
        assertFalse(
            isIntroSegmentActive(
                IntroSegmentEntity("k", 10.0, 11.0, "manual", 1L),
                10.2
            )
        )
    }

    @Test
    fun manualMarkOrdersPointsAndRejectsShortOrInvalidSegments() {
        val now = 1234L
        val segment = buildManualIntroSegment("k", 40.0, 10.0, now)
        assertNotNull(segment)
        assertEquals(10.0, segment!!.startSeconds, 0.0)
        assertEquals(40.0, segment.endSeconds, 0.0)
        assertEquals("manual", segment.source)
        assertEquals(now, segment.updatedAt)
        assertNull(buildManualIntroSegment("k", 10.0, 11.9, now))
        assertNull(buildManualIntroSegment("k", null, 10.0, now))
        assertNull(buildManualIntroSegment("k", 10.0, -1.0, now))
        assertNull(buildManualIntroSegment("k", -2.0, 10.0, now))
    }

    @Test
    fun skipTargetUsesSegmentEndAndRejectsInvalidRange() {
        val segment = IntroSegmentEntity("k", 10.0, 40.4, "manual", 1L)
        assertEquals(40_400L, introSkipTargetMs(segment))
        assertNull(introSkipTargetMs(segment.copy(endSeconds = 10.0)))
        assertNull(introSkipTargetMs(segment.copy(endSeconds = 5.0)))
    }
}
