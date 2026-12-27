package com.application.multiflix

import com.application.multiflix.i18n.AppLanguage
import com.application.multiflix.i18n.AppStrings
import com.application.multiflix.i18n.l
import org.junit.Assert.assertEquals
import org.junit.Test

class StringsTest {

    @Test
    fun languageHelpersFollowTheSelectedLanguage() {
        AppStrings.updateLanguage(AppLanguage.PT)
        assertEquals(AppLanguage.PT, AppStrings.current())
        assertEquals("pt", l("pt", "en"))

        AppStrings.updateLanguage(AppLanguage.EN)
        assertEquals(AppLanguage.EN, AppStrings.current())
        assertEquals("en", l("pt", "en"))

        AppStrings.updateLanguage(AppLanguage.PT)
        assertEquals("pt", l("pt", "en"))
    }

    @Test
    fun ensureInitializedKeepsTheCurrentLanguage() {
        AppStrings.updateLanguage(AppLanguage.EN)
        AppStrings.ensureInitialized()
        assertEquals(AppLanguage.EN, AppStrings.current())
        assertEquals("en", l("pt", "en"))
        AppStrings.updateLanguage(AppLanguage.PT)
        AppStrings.ensureInitialized()
        assertEquals(AppLanguage.PT, AppStrings.current())
    }
}
