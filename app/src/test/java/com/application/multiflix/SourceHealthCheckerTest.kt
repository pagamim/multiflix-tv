package com.application.multiflix

import com.application.multiflix.data.source.SourceHealthChecker
import com.application.multiflix.domain.model.HealthStatus
import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class SourceHealthCheckerTest {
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

    private fun checker() = SourceHealthChecker(client, allowHttpForTesting = true)

    private fun baseUrl() = server.url("/").toString()

    private fun html(title: String = "Pobreflix", extraHead: String = ""): MockResponse =
        MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "text/html; charset=UTF-8")
            .setBody("<html><head><title>$title</title>$extraHead</head><body>ok</body></html>")

    @Test
    fun availablePageReportsIdentityAndSendsAppUserAgent() = runBlocking {
        server.enqueue(html())
        val result = checker().check(baseUrl(), timeoutSeconds = 5)

        assertTrue(result.ok)
        assertEquals(HealthStatus.AVAILABLE, result.status)
        assertEquals(200, result.httpCode)
        assertEquals("Fonte disponível.", result.message)
        assertEquals(baseUrl(), result.finalUrl)

        val request = server.takeRequest(1, TimeUnit.SECONDS)
        assertNotNull(request)
        assertTrue(request!!.getHeader("User-Agent").orEmpty().contains("MultiFlixTV"))
        assertEquals("/", request.path)
    }

    @Test
    fun identityMarkerCanComeFromOpenGraphSiteName() = runBlocking {
        server.enqueue(
            html(
                title = "Início",
                extraHead = "<meta property=\"og:site_name\" content=\"Pobreflix Oficial\">"
            )
        )
        val result = checker().check(baseUrl(), timeoutSeconds = 5)
        assertTrue(result.ok)
        assertEquals(HealthStatus.AVAILABLE, result.status)
    }

    @Test
    fun differentSiteIsReportedAsUnexpectedContent() = runBlocking {
        server.enqueue(html(title = "Outro Site Qualquer"))
        val result = checker().check(baseUrl(), timeoutSeconds = 5)

        assertFalse(result.ok)
        assertEquals(HealthStatus.UNEXPECTED_CONTENT, result.status)
        assertEquals(200, result.httpCode)
        assertTrue(result.message.contains("identidade", ignoreCase = true))
    }

    @Test
    fun httpFailuresMapToDistinctStates() = runBlocking {
        val codes = listOf(403, 404, 429, 500, 418)
        codes.forEach { code ->
            server.enqueue(MockResponse().setResponseCode(code).setBody("erro"))
        }
        val checker = checker()
        val base = baseUrl()
        val statuses = codes.map { checker.check(base, timeoutSeconds = 5).status }

        assertEquals(
            listOf(
                HealthStatus.FORBIDDEN,
                HealthStatus.NOT_FOUND,
                HealthStatus.RATE_LIMITED,
                HealthStatus.SERVER_ERROR,
                HealthStatus.HTTP_ERROR
            ),
            statuses
        )
    }

    @Test
    fun sameHostRedirectIsFollowedAndReported() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(301).addHeader("Location", "/home"))
        server.enqueue(html())
        val result = checker().check(baseUrl(), timeoutSeconds = 5)

        assertTrue(result.ok)
        assertEquals(HealthStatus.AVAILABLE, result.status)
        assertTrue(result.finalUrl.orEmpty().endsWith("/home"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun redirectToAnotherDomainIsFollowedAndVerified() = runBlocking {
        val other = MockWebServer()
        other.start()
        try {
            other.enqueue(html())
            val target = other.url("/").toString().replace("localhost", "novo.example")
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", target))
            val result = checkerWithDns().check(baseUrl(), timeoutSeconds = 5)

            assertTrue(result.ok)
            assertEquals(HealthStatus.AVAILABLE, result.status)
            assertTrue(result.finalUrl.orEmpty().contains("novo.example"))
            assertEquals(2, server.requestCount + other.requestCount)
        } finally {
            other.shutdown()
        }
    }

    @Test
    fun redirectToAnotherDomainWithoutSourceIdentityIsUnexpectedContent() = runBlocking {
        val other = MockWebServer()
        other.start()
        try {
            other.enqueue(html(title = "Outro Site Qualquer"))
            val target = other.url("/").toString().replace("localhost", "novo.example")
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", target))
            val result = checkerWithDns().check(baseUrl(), timeoutSeconds = 5)

            assertFalse(result.ok)
            assertEquals(HealthStatus.UNEXPECTED_CONTENT, result.status)
            assertEquals(2, server.requestCount + other.requestCount)
        } finally {
            other.shutdown()
        }
    }

    private fun checkerWithDns(): SourceHealthChecker {
        val dns = object : Dns {
            override fun lookup(hostname: String) = listOf(java.net.InetAddress.getByName("127.0.0.1"))
        }
        val redirectClient = OkHttpClient.Builder().dns(dns).build()
        return SourceHealthChecker(redirectClient, allowHttpForTesting = true)
    }

    @Test
    fun redirectChainsLongerThanThreeAreRejected() = runBlocking {
        listOf("/1", "/2", "/3", "/4").forEach { location ->
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", location))
        }
        val result = checker().check(baseUrl(), timeoutSeconds = 5)

        assertFalse(result.ok)
        assertEquals(HealthStatus.UNEXPECTED_REDIRECT, result.status)
        assertEquals(4, server.requestCount)
    }

    @Test
    fun dnsFailureIsReportedAsDnsError() = runBlocking {
        val dns = object : Dns {
            override fun lookup(hostname: String) = throw UnknownHostException("simulado")
        }
        val dnsClient = OkHttpClient.Builder()
            .dns(dns)
            .build()
        val result = SourceHealthChecker(dnsClient).check("https://fonte.invalida/", timeoutSeconds = 5)

        assertFalse(result.ok)
        assertEquals(HealthStatus.DNS_ERROR, result.status)
        assertTrue(result.message.contains("DNS"))
    }

    @Test
    fun productionCheckerRejectsPlainHttpAsInvalidUrl() = runBlocking {
        val result = SourceHealthChecker(client).check("http://exemplo.com/", timeoutSeconds = 5)
        assertFalse(result.ok)
        assertEquals(HealthStatus.INVALID_URL, result.status)
    }
}
