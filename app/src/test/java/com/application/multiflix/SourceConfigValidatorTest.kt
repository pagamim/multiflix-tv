package com.application.multiflix

import com.application.multiflix.data.source.ConfigValidationException
import com.application.multiflix.data.source.JsonCodec
import com.application.multiflix.data.source.SourceConfigValidator
import com.application.multiflix.domain.model.SourceBundle
import com.application.multiflix.domain.model.SourceConfig
import com.application.multiflix.domain.model.defaultSourceBundle
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceConfigValidatorTest {

    private fun assertConfigError(expectedPart: String? = null, block: () -> Unit): ConfigValidationException {
        val error = assertThrows(ConfigValidationException::class.java) { block() }
        if (expectedPart != null) {
            assertTrue(
                "Expected message to contain '$expectedPart', got '${error.message}'",
                error.message.orEmpty().contains(expectedPart, ignoreCase = true)
            )
        }
        return error
    }

    @Test
    fun defaultSourceIsCurrentDomainAndOldDomainIsLegacy() {
        assertEquals("https://www.pobreflix.mba/", com.application.multiflix.domain.model.SourceConfig.DEFAULT_BASE_URL)
        assertTrue(com.application.multiflix.domain.model.SourceConfig.LEGACY_BASE_URLS.contains("https://www.pobreflix.here/"))
        assertFalse(com.application.multiflix.domain.model.SourceConfig.LEGACY_BASE_URLS.contains("https://www.pobreflix.mba/"))
    }

    @Test
    fun baseUrlIsNormalizedToHttpsWithTrailingSlash() {
        assertEquals("https://www.pobreflix.here/", SourceConfigValidator.normalizeBaseUrl("https://www.pobreflix.here"))
        assertEquals("https://www.pobreflix.here/", SourceConfigValidator.normalizeBaseUrl("  https://WWW.POBREFLIX.HERE  "))
        assertEquals("https://www.pobreflix.here/", SourceConfigValidator.normalizeBaseUrl("https://www.pobreflix.here:443/"))
        assertEquals("https://www.pobreflix.here/series/", SourceConfigValidator.normalizeBaseUrl("https://www.pobreflix.here/series"))
        assertEquals("https://www.pobreflix.here:8443/", SourceConfigValidator.normalizeBaseUrl("https://www.pobreflix.here:8443"))
    }

    @Test
    fun productionUrlsMustBeHttpsPublicDomainNames() {
        assertConfigError("HTTPS") { SourceConfigValidator.normalizeBaseUrl("http://www.pobreflix.here/") }
        assertConfigError("IP") { SourceConfigValidator.normalizeBaseUrl("https://1.2.3.4/") }
        assertConfigError("domínio") { SourceConfigValidator.normalizeBaseUrl("https://localhost/") }
        assertConfigError("domínio") { SourceConfigValidator.normalizeBaseUrl("https://caixa.local/") }
        assertConfigError("domínio") { SourceConfigValidator.normalizeBaseUrl("https://servidor.internal/") }
        assertConfigError("domínio") { SourceConfigValidator.normalizeBaseUrl("https://intranet/") }
        assertConfigError("usuário") { SourceConfigValidator.normalizeBaseUrl("https://user:pass@www.pobreflix.here/") }
        assertConfigError("consulta") { SourceConfigValidator.normalizeBaseUrl("https://www.pobreflix.here/?a=1") }
        assertConfigError("fragmento") { SourceConfigValidator.normalizeBaseUrl("https://www.pobreflix.here/#topo") }
        assertConfigError() { SourceConfigValidator.normalizeBaseUrl("") }
        assertConfigError() { SourceConfigValidator.normalizeBaseUrl("não é uma url") }
    }

    @Test
    fun localHostsAreAllowedOnlyWithTheTestingFlag() {
        assertEquals(
            "http://localhost:8080/",
            SourceConfigValidator.normalizeBaseUrl("http://localhost:8080", allowLocalHosts = true)
        )
        val bundle = SourceBundle(
            activeSource = "local",
            sources = listOf(SourceConfig(id = "local", name = "Local", baseUrl = "http://127.0.0.1:8080/"))
        )
        assertTrue(SourceConfigValidator.validate(bundle, allowLocalHosts = true).isEmpty())
        val errors = SourceConfigValidator.validate(SourceConfigValidator.normalize(bundle, allowLocalHosts = true))
            .filter { it.isNotBlank() }
        // Production validation rejects the normalized local configuration.
        assertTrue(errors.isNotEmpty())
    }

    @Test
    fun remoteUrlValidationRequiresHttpsAndNoCredentials() {
        val valid = "https://config.example.com/pobreflix.json?version=1"
        assertEquals(valid, SourceConfigValidator.validateRemoteUrl(valid))
        assertConfigError("HTTPS") { SourceConfigValidator.validateRemoteUrl("http://config.example.com/pobreflix.json") }
        assertConfigError("usuário") { SourceConfigValidator.validateRemoteUrl("https://user:pass@config.example.com/a.json") }
        assertConfigError("fragmento") { SourceConfigValidator.validateRemoteUrl("https://config.example.com/a.json#x") }
        assertConfigError() { SourceConfigValidator.validateRemoteUrl("") }
        assertConfigError() { SourceConfigValidator.validateRemoteUrl("https://127.0.0.1/a.json") }
        assertEquals(
            "http://localhost:9000/manifest.json",
            SourceConfigValidator.validateRemoteUrl("http://localhost:9000/manifest.json", allowLocalHosts = true)
        )
    }

    @Test
    fun defaultBundleIsValid() {
        assertTrue(SourceConfigValidator.validate(defaultSourceBundle()).isEmpty())
        val normalized = SourceConfigValidator.normalize(defaultSourceBundle())
        assertEquals("principal", normalized.activeSource)
        assertEquals("https://www.pobreflix.mba/", normalized.sources.single().baseUrl)
    }

    @Test
    fun bundleValidationReportsStructuralErrors() {
        val valid = SourceConfig(id = "principal", name = "MultiFlix", baseUrl = "https://www.pobreflix.here/")

        assertTrue(SourceConfigValidator.validate(SourceBundle(activeSource = "principal", sources = emptyList())).isNotEmpty())
        assertTrue(
            SourceConfigValidator.validate(SourceBundle(activeSource = "principal", sources = listOf(valid.copy(id = "P"))))
                .any { it.contains("id inválido") }
        )
        assertTrue(
            SourceConfigValidator.validate(
                SourceBundle(activeSource = "principal", sources = listOf(valid, valid.copy(name = "Outro")))
            ).any { it.contains("id duplicado") }
        )
        assertTrue(
            SourceConfigValidator.validate(SourceBundle(activeSource = "ausente", sources = listOf(valid)))
                .any { it.contains("não existe") }
        )
        assertTrue(
            SourceConfigValidator.validate(
                SourceBundle(activeSource = "principal", sources = listOf(valid.copy(enabled = false)))
            ).any { it.contains("habilitada") }
        )
        assertTrue(
            SourceConfigValidator.validate(
                SourceBundle(activeSource = "principal", sources = listOf(valid.copy(baseUrl = "http://www.pobreflix.here/")))
            ).any { it.contains("HTTPS") }
        )
        assertTrue(
            SourceConfigValidator.validate(
                SourceBundle(activeSource = "principal", sources = listOf(valid.copy(requestTimeoutSeconds = 4)))
            ).any { it.contains("timeout") }
        )
        assertTrue(
            SourceConfigValidator.validate(
                SourceBundle(activeSource = "principal", sources = listOf(valid.copy(cacheDurationMinutes = 0)))
            ).any { it.contains("cache") }
        )
        assertTrue(
            SourceConfigValidator.validate(
                SourceBundle(activeSource = "principal", sources = listOf(valid.copy(identityMarkers = emptyList())))
            ).any { it.contains("identidade") }
        )
        assertTrue(
            SourceConfigValidator.validate(
                SourceBundle(configVersion = 2, activeSource = "principal", sources = listOf(valid))
            ).any { it.contains("Versão") }
        )
    }

    @Test
    fun bundleValidationEnforcesAlternateAndSourceLimits() {
        val primary = SourceConfig(id = "principal", name = "MultiFlix", baseUrl = "https://www.pobreflix.here/")
        val duplicatePrimary = primary.copy(alternateBaseUrls = listOf("https://www.pobreflix.here"))
        assertTrue(
            SourceConfigValidator.validate(SourceBundle(activeSource = "principal", sources = listOf(duplicatePrimary)))
                .any { it.contains("repete a principal") }
        )
        val duplicateAlternates = primary.copy(
            alternateBaseUrls = listOf("https://alt.example/", "https://alt.example")
        )
        assertTrue(
            SourceConfigValidator.validate(SourceBundle(activeSource = "principal", sources = listOf(duplicateAlternates)))
                .any { it.contains("duplicada") }
        )
        val tooManyAlternates = primary.copy(
            alternateBaseUrls = (1..SourceConfigValidator.MAX_ALTERNATES + 1).map { "https://alt$it.example/" }
        )
        assertTrue(
            SourceConfigValidator.validate(SourceBundle(activeSource = "principal", sources = listOf(tooManyAlternates)))
                .any { it.contains("limite") }
        )
        val tooManySources = (1..SourceConfigValidator.MAX_SOURCES + 1).map { index ->
            SourceConfig(id = "fonte-$index", name = "Fonte $index", baseUrl = "https://f$index.example/", priority = index)
        }
        assertTrue(
            SourceConfigValidator.validate(SourceBundle(activeSource = "fonte-1", sources = tooManySources))
                .any { it.contains("Limite") }
        )
    }

    @Test
    fun jsonImportValidatesRequiredFieldsAndNormalizes() {
        val raw = """
            {
              "configVersion": 1,
              "activeSource": "principal",
              "sources": [
                {
                  "id": "principal",
                  "name": "MultiFlix",
                  "baseUrl": "https://www.pobreflix.here",
                  "alternateBaseUrls": ["https://espelho.example"],
                  "priority": 5
                }
              ]
            }
        """.trimIndent()
        val imported = SourceConfigValidator.decodeAndValidateJson(raw)
        assertEquals(1, imported.configVersion)
        assertEquals("principal", imported.activeSource)
        assertEquals("https://www.pobreflix.here/", imported.sources.single().baseUrl)
        assertEquals(listOf("https://espelho.example/"), imported.sources.single().alternateBaseUrls)
        assertEquals(0, imported.sources.single().priority)
        assertTrue(imported.updatedAt.isNotBlank())
    }

    @Test
    fun jsonImportRejectsMalformedAndIncompleteDocuments() {
        assertConfigError("sources") {
            SourceConfigValidator.decodeAndValidateJson("""{"configVersion":1,"activeSource":"principal"}""")
        }
        assertConfigError("objeto") { SourceConfigValidator.decodeAndValidateJson("[]") }
        assertConfigError() { SourceConfigValidator.decodeAndValidateJson("{ isto não é json") }
        assertConfigError("campos ausentes") {
            SourceConfigValidator.decodeAndValidateJson(
                """{"configVersion":1,"activeSource":"principal","sources":[{"id":"principal","baseUrl":"https://www.pobreflix.here/"}]}"""
            )
        }
        assertConfigError("Versão") {
            SourceConfigValidator.decodeAndValidateJson(
                """{"configVersion":2,"activeSource":"principal","sources":[{"id":"principal","name":"MultiFlix","baseUrl":"https://www.pobreflix.here/"}]}"""
            )
        }
        assertConfigError("HTTPS") {
            SourceConfigValidator.decodeAndValidateJson(
                """{"configVersion":1,"activeSource":"principal","sources":[{"id":"principal","name":"MultiFlix","baseUrl":"http://www.pobreflix.here/"}]}"""
            )
        }
        assertConfigError("grande demais") {
            SourceConfigValidator.decodeAndValidateJson("{\"x\":\"" + "a".repeat(SourceConfigValidator.MAX_JSON_BYTES) + "\"}")
        }
    }

    @Test
    fun exportedJsonCanBeImportedAgain() {
        val bundle = SourceBundle(
            activeSource = "principal",
            sources = listOf(
                SourceConfig(
                    id = "principal",
                    name = "MultiFlix",
                    baseUrl = "https://www.pobreflix.here/",
                    alternateBaseUrls = listOf("https://espelho.example/")
                )
            )
        )
        val exported = JsonCodec.pretty.encodeToString(bundle)
        val imported = SourceConfigValidator.decodeAndValidateJson(exported)
        assertEquals(bundle.activeSource, imported.activeSource)
        assertEquals(bundle.sources.single().baseUrl, imported.sources.single().baseUrl)
        assertEquals(bundle.sources.single().alternateBaseUrls, imported.sources.single().alternateBaseUrls)
        assertFalse(imported.updatedAt.isBlank())
    }
}
