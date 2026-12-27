package com.application.multiflix.data.source

import com.application.multiflix.i18n.l
import com.application.multiflix.core.network.APP_USER_AGENT
import com.application.multiflix.core.network.readLimitedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Fetches an optional, separately hosted JSON manifest. HTTPS only, bounded size, at most
 * two redirects, no credentials, no cookies, and no JavaScript. Validation happens in
 * SourceRepository before the manifest can replace the active configuration.
 */
class RemoteConfigFetcher(
    private val client: OkHttpClient,
    private val allowHttpForTesting: Boolean = false
) {
    suspend fun fetch(url: String): String = withContext(Dispatchers.IO) {
        performFetch(url)
    }

    private fun performFetch(url: String): String {
        var current: HttpUrl = try {
            SourceConfigValidator.validateRemoteUrl(url, allowLocalHosts = allowHttpForTesting).toHttpUrlOrNull()
                ?: throw RemoteConfigException(l("URL remota inválida.", "Invalid remote URL."))
        } catch (e: ConfigValidationException) {
            throw RemoteConfigException(e.message ?: l("URL remota inválida.", "Invalid remote URL."))
        }
        val derived = client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
        var redirects = 0
        while (true) {
            val request = Request.Builder()
                .url(current)
                .header("User-Agent", APP_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()
            val response = try {
                derived.newCall(request).execute()
            } catch (e: IOException) {
                throw RemoteConfigException(l("Falha ao buscar a configuração remota: ${e.message ?: "erro de rede"}.", "Failed to fetch remote configuration: ${e.message ?: "network error"}."), e)
            }
            var redirectTo: HttpUrl? = null
            response.use { res ->
                when {
                    res.code in 300..399 -> {
                        val location = res.header("Location")
                            ?: throw RemoteConfigException(l("Redirecionamento remoto sem destino.", "Remote redirect with no destination."))
                        redirects += 1
                        if (redirects > 2) throw RemoteConfigException(l("Muitos redirecionamentos na configuração remota.", "Too many redirects in the remote configuration."))
                        val next = current.resolve(location)
                            ?: throw RemoteConfigException(l("Redirecionamento remoto inválido.", "Invalid remote redirect."))
                        val validated = try {
                            SourceConfigValidator.validateRemoteUrl(next.toString(), allowLocalHosts = allowHttpForTesting)
                        } catch (e: ConfigValidationException) {
                            throw RemoteConfigException(l("Redirecionamento remoto recusado: ${e.message}", "Remote redirect refused: ${e.message}"))
                        }
                        redirectTo = validated.toHttpUrlOrNull()
                    }
                    res.code != 200 -> throw RemoteConfigException(l("A configuração remota respondeu HTTP ${res.code}.", "The remote configuration returned HTTP ${res.code}."))
                    else -> {
                        val body = res.body ?: throw RemoteConfigException(l("Resposta remota vazia.", "Empty remote response."))
                        return try {
                            readLimitedText(body, SourceConfigValidator.MAX_JSON_BYTES)
                        } catch (e: IOException) {
                            throw RemoteConfigException(l("Configuração remota inválida: ${e.message}", "Invalid remote configuration: ${e.message}"))
                        }
                    }
                }
            }
            current = redirectTo ?: throw RemoteConfigException(l("Redirecionamento remoto inválido.", "Invalid remote redirect."))
        }
    }
}
