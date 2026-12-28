package com.application.multiflix

import com.application.multiflix.core.datastore.SourcePreferences
import com.application.multiflix.data.repository.DefaultSourceRepository
import com.application.multiflix.data.source.ConfigValidationException
import com.application.multiflix.data.source.JsonCodec
import com.application.multiflix.data.source.RemoteConfigFetcher
import com.application.multiflix.data.source.SourceHealthChecker
import com.application.multiflix.domain.model.HealthStatus
import com.application.multiflix.domain.model.RemoteConfigState
import com.application.multiflix.domain.model.SourceBundle
import com.application.multiflix.domain.model.SourceConfig
import com.application.multiflix.domain.model.SourceHealth
import com.application.multiflix.domain.model.defaultSourceBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultSourceRepositoryTest {
    private class InMemorySourcePreferences : SourcePreferences {
        private val bundleFlow = MutableStateFlow(defaultSourceBundle())
        private val previousFlow = MutableStateFlow<SourceBundle?>(null)
        private val healthFlow = MutableStateFlow<Map<String, SourceHealth>>(emptyMap())
        private val remoteFlow = MutableStateFlow(RemoteConfigState())
        private var currentJson: String? = null
        private var previousJson: String? = null

        override val sourceBundle: Flow<SourceBundle> = bundleFlow
        override val previousBundle: Flow<SourceBundle?> = previousFlow
        override val healthResults: Flow<Map<String, SourceHealth>> = healthFlow
        override val remoteState: Flow<RemoteConfigState> = remoteFlow

        override suspend fun currentSourceBundleJson(): String? = currentJson
        override suspend fun previousSourceBundleJson(): String? = previousJson

        override suspend fun saveSourceBundleJson(json: String) {
            currentJson = json
            bundleFlow.value = JsonCodec.json.decodeFromString(json)
        }

        override suspend fun savePreviousBundleJson(json: String?) {
            previousJson = json
            previousFlow.value = json?.let { JsonCodec.json.decodeFromString<SourceBundle>(it) }
        }

        override suspend fun saveHealthResults(results: Map<String, SourceHealth>) {
            healthFlow.value = results
        }

        override suspend fun saveRemoteUrl(url: String?) {
            remoteFlow.value = remoteFlow.value.copy(url = url.orEmpty())
        }

        override suspend fun saveRemoteFetchState(lastFetch: String?, lastError: String?) {
            remoteFlow.value = remoteFlow.value.copy(lastFetch = lastFetch, lastError = lastError)
        }
    }

    /**
     * Builds real health checker and remote fetcher on top of an OkHttp interceptor, so
     * these tests exercise production validation (HTTPS, public domains) without the network.
     */
    private class Env {
        var now = 1_700_000_000_000L
        var remoteStatus = 200
        var remoteBody = ""
        var healthCode: (String) -> Int = { 200 }
        val prefs = InMemorySourcePreferences()
        val scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())

        private val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                if (request.url.host == "config.example") {
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(remoteStatus)
                        .message("remoto")
                        .body(remoteBody.toResponseBody("application/json".toMediaType()))
                        .build()
                } else {
                    val code = healthCode(request.url.host)
                    val body = if (code == 200) {
                        "<html><head><title>Pobreflix</title></head><body>ok</body></html>"
                    } else {
                        "erro $code"
                    }
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("fonte")
                        .body(body.toResponseBody("text/html".toMediaType()))
                        .build()
                }
            }
            .build()

        val repo = DefaultSourceRepository(
            prefs = prefs,
            healthChecker = SourceHealthChecker(client, clock = { now }),
            remoteConfigFetcher = RemoteConfigFetcher(client),
            scope = scope,
            clock = { now }
        )

        fun close() {
            scope.cancel()
        }
    }

    private suspend fun configError(block: suspend () -> Unit): ConfigValidationException {
        try {
            block()
        } catch (e: ConfigValidationException) {
            return e
        }
        throw AssertionError("Expected ConfigValidationException")
    }

    private suspend fun remoteError(block: suspend () -> Unit): Exception {
        try {
            block()
        } catch (e: AssertionError) {
            throw e
        } catch (e: Exception) {
            return e
        }
        throw AssertionError("Expected a remote error")
    }

    @Test
    fun profilesAndAlternatesCanBeManaged() = runBlocking {
        val env = Env()
        try {
            env.repo.addProfile("Reserva", "https://reserva.example")
            assertEquals(2, env.repo.bundle.value.sources.size)
            val reserva = env.repo.bundle.value.sources.first { it.id == "reserva" }
            assertEquals("https://reserva.example/", reserva.baseUrl)
            assertEquals("principal", env.repo.bundle.value.activeSource)

            env.repo.activateProfile("reserva")
            assertEquals("reserva", env.repo.bundle.value.activeSource)
            assertEquals("reserva", env.repo.activeProfile()?.id)
            assertTrue(env.repo.hasPrevious.value)

            env.repo.addAlternate("reserva", "https://alt1.example")
            env.repo.addAlternate("reserva", "https://alt2.example")
            assertEquals(
                listOf("https://alt1.example/", "https://alt2.example/"),
                env.repo.activeProfile()?.alternateBaseUrls
            )

            env.repo.moveAlternate("reserva", "https://alt2.example/", -1)
            assertEquals(
                listOf("https://alt2.example/", "https://alt1.example/"),
                env.repo.activeProfile()?.alternateBaseUrls
            )

            env.repo.promoteAlternate("reserva", "https://alt1.example/")
            val promoted = env.repo.activeProfile()!!
            assertEquals("https://alt1.example/", promoted.baseUrl)
            assertTrue(promoted.alternateBaseUrls.contains("https://reserva.example/"))
            assertTrue(promoted.alternateBaseUrls.contains("https://alt2.example/"))

            env.repo.removeAlternate("reserva", "https://alt2.example/")
            assertFalse(env.repo.activeProfile()!!.alternateBaseUrls.contains("https://alt2.example/"))

            val duplicatePrimary = configError { env.repo.addAlternate("reserva", "https://alt1.example/") }
            assertTrue(duplicatePrimary.message.orEmpty().contains("principal"))
            val insecure = configError { env.repo.addAlternate("reserva", "http://inseguro.example/") }
            assertTrue(insecure.message.orEmpty().contains("HTTPS"))

            val exported = env.repo.exportJson()
            assertTrue(exported.contains("reserva"))
            assertTrue(exported.contains("https://alt1.example/"))
            val roundTrip = com.application.multiflix.data.source.SourceConfigValidator.decodeAndValidateJson(exported)
            assertEquals("reserva", roundTrip.activeSource)
            assertEquals("https://alt1.example/", roundTrip.sources.first { it.id == "reserva" }.baseUrl)
        } finally {
            env.close()
        }
    }

    @Test
    fun primaryUrlValidationAndAlternatePreservation() = runBlocking {
        val env = Env()
        try {
            val insecure = configError { env.repo.setPrimaryUrl("principal", "http://inseguro.example/") }
            assertTrue(insecure.message.orEmpty().contains("HTTPS"))
            assertEquals("https://www.pobreflix.mba/", env.repo.activeProfile()!!.baseUrl)

            env.repo.setPrimaryUrl("principal", "https://novo.example/")
            val profile = env.repo.activeProfile()!!
            assertEquals("https://novo.example/", profile.baseUrl)
            assertTrue(profile.alternateBaseUrls.contains("https://www.pobreflix.mba/"))
            assertTrue(env.repo.hasPrevious.value)
        } finally {
            env.close()
        }
    }

    @Test
    fun testProfileRecordsPerUrlHealthAndProfileStatus() = runBlocking {
        val env = Env()
        try {
            env.healthCode = { host -> if (host == "quebrado.example") 404 else 200 }
            env.repo.addAlternate("principal", "https://quebrado.example")

            val results = env.repo.testProfile("principal")
            assertEquals(2, results.size)

            val primary = results.getValue("https://www.pobreflix.mba/")
            assertTrue(primary.ok)
            assertEquals(HealthStatus.AVAILABLE, primary.status)
            assertEquals(200, primary.httpCode)

            val broken = results.getValue("https://quebrado.example/")
            assertFalse(broken.ok)
            assertEquals(HealthStatus.NOT_FOUND, broken.status)
            assertEquals(404, broken.httpCode)

            assertEquals(HealthStatus.NOT_FOUND, env.repo.healthByUrl.value["https://quebrado.example/"]?.status)
            val profile = env.repo.activeProfile()!!
            assertEquals("OK", profile.lastKnownStatus)
            assertNotNull(profile.lastSuccessfulCheck)

            env.healthCode = { 500 }
            val failing = env.repo.testProfile("principal")
            assertFalse(failing.getValue("https://www.pobreflix.mba/").ok)
            assertTrue(env.repo.activeProfile()!!.lastKnownStatus.orEmpty().startsWith("SERVER_ERROR"))
        } finally {
            env.close()
        }
    }

    @Test
    fun revertRestoresThePreviousValidConfiguration() = runBlocking {
        val env = Env()
        try {
            env.repo.setPrimaryUrl("principal", "https://novo.example/")
            assertEquals("https://novo.example/", env.repo.activeProfile()!!.baseUrl)
            assertTrue(env.repo.hasPrevious.value)

            env.repo.revertToPrevious()
            val reverted = env.repo.activeProfile()!!
            assertEquals("https://www.pobreflix.mba/", reverted.baseUrl)
            assertTrue(reverted.alternateBaseUrls.isEmpty())
            assertTrue(env.repo.hasPrevious.value)
        } finally {
            env.close()
        }
    }

    @Test
    fun deletingProfilesKeepsAnActiveProfileAndAtLeastOne() = runBlocking {
        val env = Env()
        try {
            env.repo.addProfile("Reserva", "https://reserva.example")
            env.repo.activateProfile("reserva")
            env.repo.deleteProfile("reserva")

            assertEquals("principal", env.repo.bundle.value.activeSource)
            assertEquals(1, env.repo.bundle.value.sources.size)
            assertEquals("principal", env.repo.activeProfile()?.id)

            val error = configError { env.repo.deleteProfile("principal") }
            assertTrue(error.message.orEmpty().contains("pelo menos um"))
        } finally {
            env.close()
        }
    }

    @Test
    fun remoteConfigAppliesValidManifestAndKeepsLastGoodOnFailure() = runBlocking {
        val env = Env()
        try {
            val remoteBundle = SourceBundle(
                configVersion = 1,
                activeSource = "principal",
                sources = listOf(SourceConfig(id = "principal", name = "MultiFlix", baseUrl = "https://remoto.example/"))
            )
            env.remoteBody = JsonCodec.pretty.encodeToString(remoteBundle)
            env.remoteStatus = 200

            env.repo.setRemoteConfigUrl("https://config.example/manifest.json")
            assertEquals("https://config.example/manifest.json", env.repo.remoteState.value.url)
            val insecure = configError { env.repo.setRemoteConfigUrl("http://config.example/manifest.json") }
            assertTrue(insecure.message.orEmpty().contains("HTTPS"))
            assertEquals("https://config.example/manifest.json", env.repo.remoteState.value.url)

            env.repo.refreshRemoteConfig()
            assertEquals("https://remoto.example/", env.repo.activeProfile()!!.baseUrl)
            assertNotNull(env.repo.remoteState.value.lastFetch)
            assertNull(env.repo.remoteState.value.lastError)

            // Server failure: keep the last good configuration and record the error.
            env.remoteStatus = 503
            val networkFailure = remoteError { env.repo.refreshRemoteConfig() }
            assertTrue(networkFailure.message.orEmpty().contains("HTTP 503"))
            assertEquals("https://remoto.example/", env.repo.activeProfile()!!.baseUrl)
            assertNotNull(env.repo.remoteState.value.lastError)

            // Invalid manifest: keep the last good configuration and record the error.
            env.remoteStatus = 200
            env.remoteBody = """{"configVersion":1,"activeSource":"principal","sources":[]}"""
            val invalid = remoteError { env.repo.refreshRemoteConfig() }
            assertTrue(invalid is ConfigValidationException)
            assertEquals("https://remoto.example/", env.repo.activeProfile()!!.baseUrl)
            assertNotNull(env.repo.remoteState.value.lastError)

            env.repo.setRemoteConfigUrl(null)
            assertEquals("", env.repo.remoteState.value.url)
        } finally {
            env.close()
        }
    }

    @Test
    fun connectionFailureAndSuccessUpdateHealthState() = runBlocking {
        val env = Env()
        try {
            env.repo.recordConnectionFailure("principal", "https://www.pobreflix.mba/", "falha de teste")
            val failed = env.repo.healthByUrl.value.getValue("https://www.pobreflix.mba/")
            assertFalse(failed.ok)
            assertEquals("falha de teste", failed.message)
            assertTrue(env.repo.activeProfile()!!.lastKnownStatus.orEmpty().contains("ERRO"))

            env.repo.recordConnectionSuccess("principal", "https://www.pobreflix.mba/")
            val ok = env.repo.healthByUrl.value.getValue("https://www.pobreflix.mba/")
            assertTrue(ok.ok)
            assertEquals(HealthStatus.AVAILABLE, ok.status)
            assertEquals("OK", env.repo.activeProfile()!!.lastKnownStatus)
        } finally {
            env.close()
        }
    }

    @Test
    fun autoMigrationAdoptsNewBaseUrlAndKeepsOldAsAlternate() = runBlocking {
        val env = Env()
        try {
            val oldBase = com.application.multiflix.domain.model.SourceConfig.DEFAULT_BASE_URL
            env.repo.autoMigrateBaseUrl("principal", "https://novo-dominio.example/")
            val profile = env.repo.activeProfile()!!
            assertEquals("https://novo-dominio.example/", profile.baseUrl)
            assertTrue(profile.alternateBaseUrls.contains(oldBase))
            assertFalse(env.repo.hasPrevious.value)

            // Invalid or unchanged URLs are ignored silently.
            env.repo.autoMigrateBaseUrl("principal", "not a url")
            env.repo.autoMigrateBaseUrl("missing-profile", "https://outro.example/")
            assertEquals("https://novo-dominio.example/", env.repo.activeProfile()!!.baseUrl)
        } finally {
            env.close()
        }
    }
}
