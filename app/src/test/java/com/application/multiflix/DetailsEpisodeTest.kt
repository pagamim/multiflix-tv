package com.application.multiflix

import com.application.multiflix.ui.details.parseEpisodeRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailsEpisodeTest {

    @Test
    fun episodeLabelOrPathGivesSeasonAndEpisode() {
        assertEquals(
            6 to 10,
            parseEpisodeRef("episodios/emily-em-paris-temporada-6-episodio-10/", "T6 E10")
        )
        assertEquals(
            1 to 2,
            parseEpisodeRef("episodios/foo-temporada-1-episodio-2/", null)
        )
        assertNull(parseEpisodeRef("series/foo/", null))
    }
}
