package com.application.multiflix

import com.application.multiflix.i18n.AppLanguage
import com.application.multiflix.i18n.AppStrings
import com.application.multiflix.i18n.localizeSourceCountLabel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CountTextTest {
    @After
    fun tearDown() {
        AppStrings.language = AppLanguage.PT
    }

    @Test
    fun translatesNumericMovieAndSeriesCountsInEnglish() {
        AppStrings.language = AppLanguage.EN
        assertEquals("128 movies", localizeSourceCountLabel("128 filmes"))
        assertEquals("1 movie", localizeSourceCountLabel("1 filme"))
        assertEquals("12 series", localizeSourceCountLabel("12 séries"))
        assertEquals("3 titles", localizeSourceCountLabel("3 títulos"))
    }

    @Test
    fun keepsPortugueseAndUnknownLabels() {
        AppStrings.language = AppLanguage.PT
        assertEquals("128 filmes", localizeSourceCountLabel("128 filmes"))
        AppStrings.language = AppLanguage.EN
        assertEquals("Coleção especial", localizeSourceCountLabel("Coleção especial"))
        assertNull(localizeSourceCountLabel(null))
    }
}
