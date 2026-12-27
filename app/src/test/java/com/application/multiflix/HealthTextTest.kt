package com.application.multiflix

import com.application.multiflix.i18n.AppLanguage
import com.application.multiflix.i18n.AppStrings
import com.application.multiflix.i18n.localizeHealthMessage
import com.application.multiflix.i18n.localizeLastStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class HealthTextTest {
    @Before
    fun setUp() {
        AppStrings.language = AppLanguage.EN
    }

    @After
    fun tearDown() {
        AppStrings.language = AppLanguage.PT
    }

    @Test
    fun storedPortugueseHealthMessagesRenderInEnglish() {
        assertEquals("Source available.", localizeHealthMessage("Fonte disponível."))
        assertEquals("DNS not found for www.example.com.", localizeHealthMessage("DNS não encontrado para www.example.com."))
        assertEquals("Source server error (HTTP 503).", localizeHealthMessage("Erro no servidor da fonte (HTTP 503)."))
        assertEquals("Timed out while connecting to the source.", localizeHealthMessage("Tempo esgotado ao conectar à fonte."))
    }

    @Test
    fun storedEnglishHealthMessagesRenderBackInPortuguese() {
        AppStrings.language = AppLanguage.PT
        assertEquals("Fonte disponível.", localizeHealthMessage("Source available."))
        assertEquals(
            "DNS não encontrado para www.example.com.",
            localizeHealthMessage("DNS not found for www.example.com.")
        )
        assertEquals(
            "Erro no servidor da fonte (HTTP 503).",
            localizeHealthMessage("Source server error (HTTP 503).")
        )
    }

    @Test
    fun lastStatusPrefixAndErrorPrefixAreLocalized() {
        assertEquals(
            "UNREACHABLE: Could not connect to the address.",
            localizeLastStatus("UNREACHABLE: Não foi possível conectar ao endereço.")
        )
        assertEquals("ERROR: Could not access the source", localizeLastStatus("ERRO: Falha ao acessar a fonte"))
        assertEquals("OK", localizeLastStatus("OK"))
        AppStrings.language = AppLanguage.PT
        assertEquals(
            "TIMEOUT: Tempo esgotado ao conectar à fonte.",
            localizeLastStatus("TIMEOUT: Timed out while connecting to the source.")
        )
        assertEquals("ERRO: Falha ao acessar a fonte", localizeLastStatus("ERROR: Could not access the source"))
    }

    @Test
    fun unknownTextIsUnchanged() {
        assertEquals("HTTP 418 custom", localizeHealthMessage("HTTP 418 custom"))
        assertEquals("NETWORK: HTTP 418 custom", localizeLastStatus("NETWORK: HTTP 418 custom"))
    }
}
