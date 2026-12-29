package com.application.multiflix

import com.application.multiflix.i18n.AppLanguage
import com.application.multiflix.i18n.AppStrings
import com.application.multiflix.i18n.localizeTrackLabel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayLabelsTest {
    @After
    fun restoreDefaultLanguage() {
        AppStrings.updateLanguage(AppLanguage.PT)
    }

    @Test
    fun portugueseUiTranslatesEnglishProviderTrackLabels() {
        AppStrings.updateLanguage(AppLanguage.PT)
        assertEquals("Português", localizeTrackLabel("Portuguese"))
        assertEquals("Inglês", localizeTrackLabel("English"))
        assertEquals("Romeno", localizeTrackLabel("Romanian"))
        assertEquals("Português (Brasil)", localizeTrackLabel("Portuguese (Brazil)"))
        assertEquals("Dublado", localizeTrackLabel("Dubbed"))
        assertEquals("Canal 1", localizeTrackLabel("Channel 1"))
        assertEquals("The.Trust.srt", localizeTrackLabel("The.Trust.srt"))
    }

    @Test
    fun englishUiTranslatesPortugueseProviderLabels() {
        AppStrings.updateLanguage(AppLanguage.EN)
        assertEquals("Portuguese", localizeTrackLabel("Português"))
        assertEquals("English", localizeTrackLabel("Inglês"))
        assertEquals("Portuguese (Brazil)", localizeTrackLabel("Português (Brasil)"))
        assertEquals("Dubbed", localizeTrackLabel("Dublado"))
        assertEquals("Subbed", localizeTrackLabel("Legendado"))
        assertEquals("Channel 2", localizeTrackLabel("Canal 2"))
        assertEquals("Portuguese", localizeTrackLabel("Portuguese"))
    }

    @Test
    fun sameLabelUsesLanguageSeparateCache() {
        AppStrings.updateLanguage(AppLanguage.PT)
        assertEquals("Português", localizeTrackLabel("Portuguese"))
        AppStrings.updateLanguage(AppLanguage.EN)
        assertEquals("English", localizeTrackLabel("Inglês"))
        assertEquals("Portuguese", localizeTrackLabel("Portuguese"))
        assertEquals("Portuguese", localizeTrackLabel("Português"))
    }
}
