package com.application.multiflix

import com.application.multiflix.core.auth.ApiResult
import com.application.multiflix.core.support.SupportKind
import com.application.multiflix.core.support.SupportRepository
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SupportRepositoryTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun supportRequestPostsMessageAndEmail() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(201))
        val repo = SupportRepository(
            baseUrl = server.url("/").toString().trimEnd('/'),
            publishableKey = "test-key",
            httpClient = OkHttpClient()
        )
        val result = repo.submit(SupportKind.SUPPORT, "  Help me  ", " User@Example.com ", "1.3.0-dev")
        assertTrue(result is ApiResult.Ok)
        val request = server.takeRequest()
        assertEquals("/rest/v1/support_requests", request.path)
        assertEquals("POST", request.method)
        assertEquals("test-key", request.getHeader("apikey"))
        val body = request.body.readUtf8()
        assertTrue(body.contains("\"kind\":\"support\""))
        assertTrue(body.contains("\"message\":\"Help me\""))
        assertTrue(body.contains("\"contact_email\":\"user@example.com\""))
        assertTrue(body.contains("\"app_version\":\"1.3.0-dev\""))
    }

    @Test
    fun feedbackOmitsEmailAndReportsFailure() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        val repo = SupportRepository(
            baseUrl = server.url("/").toString().trimEnd('/'),
            publishableKey = "test-key",
            httpClient = OkHttpClient()
        )
        val result = repo.submit(SupportKind.FEEDBACK, "Great app", null)
        assertTrue(result is ApiResult.Err)
        val request = server.takeRequest()
        assertTrue(request.body.readUtf8().contains("\"contact_email\":null"))
    }
}
