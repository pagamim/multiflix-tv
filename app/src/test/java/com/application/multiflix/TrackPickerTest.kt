package com.application.multiflix

import com.application.multiflix.playback.EmbedExtraAction
import com.application.multiflix.playback.EmbedTrack
import com.application.multiflix.playback.EmbedTracks
import com.application.multiflix.playback.SEEK_FINE_STEP_SECONDS
import com.application.multiflix.playback.trackPickerOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackPickerTest {

    @Test
    fun subtitlePickerListsTracksAndOffRow() {
        val tracks = EmbedTracks(
            text = listOf(
                EmbedTrack(index = 1, label = "Portuguese", active = false),
                EmbedTrack(index = 2, label = "Romanian", active = true)
            ),
            audio = listOf(EmbedTrack(index = 0, label = "English", active = true))
        )
        val options = trackPickerOptions(EmbedExtraAction.TEXT, tracks, "Desligado")
        assertEquals(listOf("Portuguese", "Romanian", "Desligado"), options.map { it.label })
        assertEquals(listOf(1, 2, -1), options.map { it.trackIndex })
        assertEquals(listOf(false, true, false), options.map { it.active })
        assertFalse(options[0].off)
        assertFalse(options[1].off)
        assertTrue(options[2].off)
    }

    @Test
    fun subtitlePickerMarksOffActiveWhenNoTrackIsShowing() {
        val tracks = EmbedTracks(
            text = listOf(EmbedTrack(index = 0, label = "The.Trust.srt", active = false))
        )
        val options = trackPickerOptions(EmbedExtraAction.TEXT, tracks, "Off")
        assertEquals(listOf("The.Trust.srt", "Off"), options.map { it.label })
        assertEquals(listOf(false, true), options.map { it.active })
        assertEquals(-1, options.last().trackIndex)
    }

    @Test
    fun audioPickerListsOnlyRealAudioTracks() {
        val tracks = EmbedTracks(
            text = listOf(EmbedTrack(index = 1, label = "Portuguese", active = true)),
            audio = listOf(
                EmbedTrack(index = 0, label = "English", active = false),
                EmbedTrack(index = 1, label = "Portuguese", active = true)
            )
        )
        val options = trackPickerOptions(EmbedExtraAction.AUDIO, tracks, "Off")
        assertEquals(listOf("English", "Portuguese"), options.map { it.label })
        assertEquals(listOf(0, 1), options.map { it.trackIndex })
        assertEquals(listOf(false, true), options.map { it.active })
        assertTrue(options.none { it.off })
    }

    @Test
    fun holdSeekUsesOneSecondSteps() {
        assertEquals(1, SEEK_FINE_STEP_SECONDS)
    }
}
