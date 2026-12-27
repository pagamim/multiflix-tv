package com.application.multiflix

import com.application.multiflix.data.source.RemoteConfigException
import com.application.multiflix.data.source.RemoteConfigFetcher
import com.application.multiflix.data.source.SourceConfigValidator
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class RemoteConfigFetcherTest {
    private lateinit var server: MockWebServer
    private val client = OkHttpClient.Builder().build()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun fetcher() = RemoteConfigFetcher(client, allowHttpForTesting = true)

    private fun jsonResponse(body: String) = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    @Test
    fun fetchesJsonAndSendsExpectedHeadersInTestMode() = runBlocking {
        server.enqueue(jsonResponse("""{"configVersion":1}"""))
        val body = fetcher().fetch(server.url("/manifest.json").toString())

        assertEquals("""{"configVersion":1}""", body)
        val request = server.takeRequest(1, TimeUnit.SECONDS)
        assertTrue(request!!.getHeader("User-Agent").orEmpty().contains("MultiFlixTV"))
        assertEquals("application/json", request.getHeader("Accept"))
        assertEquals("/manifest.json", request.path)
    }

    @Test
    fun productionFetcherRejectsPlainHttp() {
        val error = assertThrows(RemoteConfigException::class.java) {
            runBlocking { RemoteConfigFetcher(client).fetch("http://config.example.com/pobreflix.json") }
        }
        assertTrue(error.message.orEmpty().contains("HTTPS"))
    }

    @Test
    fun nonSuccessStatusIsRejected() {
        server.enqueue(MockResponse().setResponseCode(404).setBody("não encontrado"))
        val error = assertThrows(RemoteConfigException::class.java) {
            runBlocking { fetcher().fetch(server.url("/manifest.json").toString()) }
        }
        assertTrue(error.message.orEmpty().contains("HTTP 404"))
    }

    @Test
    fun sameHostRedirectIsFollowed() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/final.json"))
        server.enqueue(jsonResponse("""{"ok":true}"""))
        val body = fetcher().fetch(server.url("/start.json").toString())

        assertEquals("""{"ok":true}""", body)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun redirectWithoutLocationIsRejected() {
        server.enqueue(MockResponse().setResponseCode(302))
        val error = assertThrows(RemoteConfigException::class.java) {
            runBlocking { fetcher().fetch(server.url("/start.json").toString()) }
        }
        assertTrue(error.message.orEmpty().contains("sem destino"))
    }

    @Test
    fun moreThanTwoRedirectsAreRejected() {
        listOf("/1", "/2", "/3").forEach { location ->
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", location))
        }
        val error = assertThrows(RemoteConfigException::class.java) {
            runBlocking { fetcher().fetch(server.url("/start.json").toString()) }
        }
        assertTrue(error.message.orEmpty().contains("redirecionamentos"))
        assertEquals(3, server.requestCount)
    }

    @Test
    fun oversizedManifestIsRejected() {
        server.enqueue(jsonResponse("a".repeat(SourceConfigValidator.MAX_JSON_BYTES + 2048)))
        val error = assertThrows(RemoteConfigException::class.java) {
            runBlocking { fetcher().fetch(server.url("/manifest.json").toString()) }
        }
        assertTrue(error.message.orEmpty().isNotBlank())
    }
}
