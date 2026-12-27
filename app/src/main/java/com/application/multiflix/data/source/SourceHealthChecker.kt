package com.application.multiflix.data.source

import com.application.multiflix.i18n.l
import com.application.multiflix.core.network.APP_USER_AGENT
import com.application.multiflix.core.network.readLimitedText
import com.application.multiflix.domain.model.HealthStatus
import com.application.multiflix.domain.model.SourceHealth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * Source health checker with explicit states. A check makes one request per redirect hop
 * (max 3, same-host/www only), never retries aggressively, never disables TLS validation,
 * and never follows a redirect to an unrelated domain.
 */
class SourceHealthChecker(
    private val client: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
    private val allowHttpForTesting: Boolean = false
) {
    suspend fun check(
        baseUrl: String,
        timeoutSeconds: Int = 15,
        identityMarkers: List<String> = listOf("pobreflix"),
        pagePath: String = ""
    ): SourceHealth = withContext(Dispatchers.IO) {
        performCheck(baseUrl, timeoutSeconds.coerceIn(5, 60), identityMarkers, pagePath)
    }

    private fun performCheck(
        baseUrl: String,
        timeoutSeconds: Int,
        identityMarkers: List<String>,
        pagePath: String
    ): SourceHealth {
        val started = clock()
        fun finish(
            ok: Boolean,
            status: HealthStatus,
            message: String,
            code: Int? = null,
            finalUrl: String? = null
        ) = SourceHealth(
            url = baseUrl,
            ok = ok,
            status = status,
            message = message,
            httpCode = code,
            finalUrl = finalUrl,
            checkedAt = started,
            elapsedMs = clock() - started
        )

        val normalized = try {
            SourceConfigValidator.normalizeBaseUrl(baseUrl, allowLocalHosts = allowHttpForTesting)
        } catch (e: ConfigValidationException) {
            return finish(false, HealthStatus.INVALID_URL, e.message ?: l("URL inválida.", "Invalid URL."))
        }
        val startText = if (pagePath.isBlank()) normalized else normalized.trimEnd('/') + "/" + pagePath.trimStart('/')
        var current: HttpUrl = startText.toHttpUrlOrNull()
            ?: return finish(false, HealthStatus.INVALID_URL, l("URL inválida.", "Invalid URL."))
        val derived = client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .build()
        val markers = identityMarkers.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            .ifEmpty { listOf("pobreflix") }
        var redirects = 0

        while (true) {
            val request = Request.Builder()
                .url(current)
                .header("User-Agent", APP_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5")
                .header("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.6")
                .get()
                .build()
            val response = try {
                derived.newCall(request).execute()
            } catch (e: UnknownHostException) {
                return finish(false, HealthStatus.DNS_ERROR, l("DNS não encontrado para ${current.host}.", "DNS not found for ${current.host}."))
            } catch (e: SocketTimeoutException) {
                return finish(false, HealthStatus.TIMEOUT, l("Tempo esgotado ao conectar à fonte.", "Timed out while connecting to the source."))
            } catch (e: InterruptedIOException) {
                return finish(false, HealthStatus.TIMEOUT, l("Tempo esgotado ao conectar à fonte.", "Timed out while connecting to the source."))
            } catch (e: SSLException) {
                return finish(false, HealthStatus.TLS_ERROR, l("Certificado TLS inválido ou conexão segura recusada.", "Invalid TLS certificate or secure connection refused."))
            } catch (e: ConnectException) {
                return finish(false, HealthStatus.UNREACHABLE, l("Não foi possível conectar ao endereço.", "Could not connect to the address."))
            } catch (e: IOException) {
                return finish(false, HealthStatus.UNREACHABLE, l("Falha de rede: ${e.message ?: "erro desconhecido"}.", "Network failure: ${e.message ?: "unknown error"}."))
            }

            response.use { res ->
                val code = res.code
                when {
                    code in 200..299 -> {
                        val body = try {
                            res.body?.let { readLimitedText(it, 600_000) }.orEmpty()
                        } catch (e: IOException) {
                            return finish(false, HealthStatus.UNREACHABLE, l("Resposta inválida: ${e.message}", "Invalid response: ${e.message}"), code)
                        }
                        val doc = runCatching { Jsoup.parse(body) }.getOrNull()
                        val title = doc?.title().orEmpty().lowercase()
                        val ogSite = doc?.selectFirst("meta[property=og:site_name]")?.attr("content").orEmpty().lowercase()
                        val identityText = "$title $ogSite"
                        if (markers.none { identityText.contains(it) }) {
                            return finish(
                                false,
                                HealthStatus.UNEXPECTED_CONTENT,
                                l("A página respondeu, mas não parece ser a fonte configurada (identidade não confirmada).", "The page responded, but it does not look like the configured source (identity not confirmed)."),
                                code,
                                current.toString()
                            )
                        }
                        return finish(true, HealthStatus.AVAILABLE, l("Fonte disponível.", "Source available."), code, current.toString())
                    }
                    code in 300..399 -> {
                        val location = res.header("Location")
                        if (location.isNullOrBlank()) {
                            return finish(false, HealthStatus.HTTP_ERROR, l("Redirecionamento sem destino (HTTP $code).", "Redirect with no destination (HTTP $code)."), code)
                        }
                        redirects += 1
                        if (redirects > 3) {
                            return finish(false, HealthStatus.UNEXPECTED_REDIRECT, l("Muitos redirecionamentos.", "Too many redirects."), code)
                        }
                        val next = current.resolve(location)
                        if (next == null) {
                            return finish(false, HealthStatus.UNEXPECTED_REDIRECT, l("Redirecionamento inválido.", "Invalid redirect."), code)
                        }
                        val secure = next.scheme == "https" || (allowHttpForTesting && next.scheme == "http")
                        val sameHost = next.host.equals(current.host, ignoreCase = true) ||
                            next.host.removePrefix("www.").equals(current.host.removePrefix("www."), ignoreCase = true)
                        if (!secure || !sameHost || next.port != current.port) {
                            return finish(
                                false,
                                HealthStatus.UNEXPECTED_REDIRECT,
                                l("Redirecionamento inesperado para ${next.host}.", "Unexpected redirect to ${next.host}."),
                                code,
                                next.toString()
                            )
                        }
                        current = next
                    }
                    code == 403 -> return finish(false, HealthStatus.FORBIDDEN, l("A fonte recusou o acesso (HTTP 403).", "The source refused access (HTTP 403)."), code)
                    code == 404 -> return finish(false, HealthStatus.NOT_FOUND, l("Endereço não encontrado na fonte (HTTP 404).", "Address not found on the source (HTTP 404)."), code)
                    code == 429 -> return finish(false, HealthStatus.RATE_LIMITED, l("Limite de solicitações atingido (HTTP 429).", "Request limit reached (HTTP 429)."), code)
                    code in 500..599 -> return finish(false, HealthStatus.SERVER_ERROR, l("Erro no servidor da fonte (HTTP $code).", "Source server error (HTTP $code)."), code)
                    else -> return finish(false, HealthStatus.HTTP_ERROR, l("Resposta inesperada da fonte (HTTP $code).", "Unexpected response from the source (HTTP $code)."), code)
                }
            }
        }
    }
}
