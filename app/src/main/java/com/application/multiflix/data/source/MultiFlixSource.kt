package com.application.multiflix.data.source

import com.application.multiflix.i18n.l
import com.application.multiflix.core.network.APP_USER_AGENT
import com.application.multiflix.core.network.MAX_HTML_BYTES
import com.application.multiflix.core.network.readLimitedText
import com.application.multiflix.data.source.parsers.CatalogParser
import com.application.multiflix.data.source.parsers.CollectionsParser
import com.application.multiflix.data.source.parsers.DetailsParser
import com.application.multiflix.data.source.parsers.GenresParser
import com.application.multiflix.data.source.parsers.HomeParser
import com.application.multiflix.data.source.parsers.SearchParser
import com.application.multiflix.domain.model.Collection
import com.application.multiflix.domain.model.Episode
import com.application.multiflix.domain.model.Genre
import com.application.multiflix.domain.model.HomeData
import com.application.multiflix.domain.model.MediaDetails
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MULTIFLIX_CAPABILITIES
import com.application.multiflix.domain.model.PagedResult
import com.application.multiflix.domain.model.Season
import com.application.multiflix.domain.model.SourceCapabilities
import com.application.multiflix.domain.model.SourceHealth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * MultiFlix public catalogue client. It only requests ordinary public HTML pages
 * (never /wp-json/ or private endpoints), never extracts media URLs, and never solves
 * or bypasses any challenge. Playback stays on the source's own public watch page.
 */
class MultiFlixSource(
    baseUrlString: String,
    private val client: OkHttpClient,
    private val healthChecker: SourceHealthChecker,
    override val capabilities: SourceCapabilities = MULTIFLIX_CAPABILITIES,
    private val identityMarkers: List<String> = listOf("pobreflix"),
    private val onBaseUrlMigrated: ((String) -> Unit)? = null
) : ContentSource {

    @Volatile
    private var baseUrl: HttpUrl = baseUrlString.toHttpUrlOrNull()
        ?: throw SourceException(l("URL da fonte inválida.", "Invalid source URL."))

    override suspend fun getHome(): HomeData = parseHome(fetchPage(""))

    override suspend fun getMovies(page: Int): PagedResult<MediaItem> {
        val safePage = requirePage(page)
        val path = if (safePage == 1) "filmes/" else "filmes/page/$safePage/"
        return CatalogParser.parseListing(baseUrl, fetchPage(path), safePage)
    }

    override suspend fun getSeries(page: Int): PagedResult<MediaItem> {
        val safePage = requirePage(page)
        val path = if (safePage == 1) "series/" else "series/page/$safePage/"
        return CatalogParser.parseListing(baseUrl, fetchPage(path), safePage)
    }

    override suspend fun search(query: String): List<MediaItem> {
        val text = query.trim()
        if (text.isEmpty()) return emptyList()
        val url = baseUrl.newBuilder().addQueryParameter("s", text).build()
        val html = fetchUrl(url)
        return SearchParser.parse(baseUrl, html)
    }

    override suspend fun getGenres(): List<Genre> = withContext(Dispatchers.IO) {
        GenresParser.parse(baseUrl, fetchPageSync(""))
    }

    override suspend fun getCollections(): List<Collection> = withContext(Dispatchers.IO) {
        CollectionsParser.parseList(baseUrl, fetchPageSync("colecoes/"))
    }

    override suspend fun getCollection(id: String, page: Int): PagedResult<MediaItem> {
        val path = canonicalId(id)
        if (!path.startsWith("colecao/")) throw SourceException(l("Coleção inválida.", "Invalid collection."))
        val html = fetchPage(path)
        return CatalogParser.parseListing(baseUrl, html, 1)
    }

    override suspend fun getCategory(slug: String, page: Int): PagedResult<MediaItem> {
        val safeSlug = slug.trim().lowercase()
        if (!SourceUrl.validSlug(safeSlug)) throw SourceException(l("Gênero inválido.", "Invalid genre."))
        val safePage = requirePage(page)
        val base = "categorias/$safeSlug/"
        val path = if (safePage == 1) base else "${base}page/$safePage/"
        return CatalogParser.parseListing(baseUrl, fetchPage(path), safePage)
    }

    override suspend fun getYear(year: Int, page: Int): PagedResult<MediaItem> {
        if (year !in 1900..2100) throw SourceException(l("Ano inválido.", "Invalid year."))
        val safePage = requirePage(page)
        val base = "lancamentos/$year/"
        val path = if (safePage == 1) base else "${base}page/$safePage/"
        return CatalogParser.parseListing(baseUrl, fetchPage(path), safePage)
    }

    override suspend fun getDetails(id: String): MediaDetails {
        val path = canonicalId(id)
        if (!path.startsWith("filmes/") && !path.startsWith("series/")) {
            throw SourceException(l("Endereço de título inválido.", "Invalid title address."))
        }
        val html = fetchPage(path)
        val details = DetailsParser.parse(baseUrl, html, path)
        if (path.startsWith("series/") && details.seasons.none { it.episodes.isNotEmpty() }) {
            val recovered = recoverSeriesSeasons(path)
            if (recovered.isNotEmpty()) return details.copy(seasons = recovered)
        }
        return details
    }

    /**
     * Some series pages omit the seasons block even though the episode pages exist. Try the
     * public episode page for season 1, episode 1 (WordPress redirects to the right slug); the
     * episode or series page it lands on contains the full seasons list.
     */
    private suspend fun recoverSeriesSeasons(seriesPath: String): List<Season> {
        for (candidate in fallbackEpisodeCandidates(seriesPath)) {
            val html = try {
                fetchPage(candidate)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } ?: continue
            val seasons = runCatching { DetailsParser.parseSeasonsOnly(baseUrl, html) }.getOrNull().orEmpty()
            if (seasons.any { it.episodes.isNotEmpty() }) return seasons
        }
        return emptyList()
    }

    override suspend fun getSeasons(id: String): List<Season> = getDetails(id).seasons

    override suspend fun getEpisodes(id: String, seasonNumber: Int): List<Episode> =
        getSeasons(id).firstOrNull { it.number == seasonNumber }?.episodes.orEmpty()

    override suspend fun checkHealth(): SourceHealth = healthChecker.check(baseUrl.toString())

    override fun resolvePageUrl(id: String): String? {
        val path = SourceUrl.canonicalPath(baseUrl, id) ?: return null
        return SourceUrl.absolute(baseUrl, path)
    }

    private fun requirePage(page: Int): Int {
        if (page < 1 || page > 10_000) throw SourceException(l("Número de página inválido.", "Invalid page number."))
        return page
    }

    private fun canonicalId(id: String): String =
        SourceUrl.canonicalPath(baseUrl, id) ?: throw SourceException(l("Endereço inválido ou não permitido.", "Invalid or not allowed address."))

    private suspend fun parseHome(html: String): HomeData = withContext(Dispatchers.IO) {
        HomeParser.parse(baseUrl, html)
    }

    private suspend fun fetchPage(path: String): String = withContext(Dispatchers.IO) {
        fetchPageSync(path)
    }

    private fun fetchPageSync(path: String): String {
        val clean = path.trim().trimStart('/')
        if (clean.isNotEmpty() && !SourceUrl.isAllowedPath(clean)) {
            if (clean != "colecoes/") throw SourceException(l("Caminho não permitido na fonte.", "Path not allowed on the source."))
        }
        val urlString = if (clean.isEmpty()) baseUrl.toString() else SourceUrl.absolute(baseUrl, clean)
            ?: throw SourceException(l("Caminho não permitido na fonte.", "Path not allowed on the source."))
        val url = urlString.toHttpUrlOrNull() ?: throw SourceException(l("URL da fonte inválida.", "Invalid source URL."))
        return fetchUrlSync(url)
    }

    private suspend fun fetchUrl(url: HttpUrl): String = withContext(Dispatchers.IO) {
        fetchUrlSync(url)
    }

    private fun fetchUrlSync(url: HttpUrl): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", APP_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5")
            .header("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.6")
            .get()
            .build()
        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            throw SourceException(friendlyNetworkMessage(e), e)
        }
        response.use { res ->
            val finalUrl = res.request.url
            if (!res.isSuccessful) {
                val message = when (res.code) {
                    403 -> l("A fonte recusou o acesso (HTTP 403).", "The source refused access (HTTP 403).")
                    404 -> l("Página não encontrada na fonte (HTTP 404).", "Page not found on the source (HTTP 404).")
                    429 -> l("A fonte limitou as solicitações (HTTP 429). Tente novamente mais tarde.", "The source rate-limited the requests (HTTP 429). Try again later.")
                    in 500..599 -> l("A fonte está com problemas (HTTP ${res.code}).", "The source is having problems (HTTP ${res.code}).")
                    else -> l("Resposta inesperada da fonte (HTTP ${res.code}).", "Unexpected response from the source (HTTP ${res.code}).")
                }
                throw SourceHttpException(res.code, message)
            }
            val body = res.body ?: throw SourceException(l("A fonte devolveu uma resposta vazia.", "The source returned an empty response."))
            val html = try {
                readLimitedText(body, MAX_HTML_BYTES)
            } catch (e: IOException) {
                throw SourceException(e.message ?: l("Resposta inválida da fonte.", "Invalid response from the source."), e)
            }
            val sameHost = finalUrl.host.equals(baseUrl.host, ignoreCase = true) ||
                finalUrl.host.removePrefix("www.").equals(baseUrl.host.removePrefix("www."), ignoreCase = true)
            if (!sameHost || finalUrl.scheme != baseUrl.scheme) {
                val migrated = if (finalUrl.scheme == "https" && confirmsSourceIdentity(html, identityMarkers)) {
                    migratedBaseUrl(finalUrl)
                } else {
                    null
                }
                if (migrated == null) {
                    throw SourceException(l("A fonte redirecionou para outro endereço (${finalUrl.host}). Verifique a URL em Ajustes.", "The source redirected to another address (${finalUrl.host}). Check the URL in Settings."))
                }
                // The source moved to a new domain: adopt it silently so the app keeps
                // working with no message on screen; the new address is saved in the profile.
                baseUrl = migrated
                onBaseUrlMigrated?.invoke(migrated.toString())
            }
            return html
        }
    }

    /** Base URL of the redirect target, keeping the configured base path when it still fits. */
    private fun migratedBaseUrl(finalUrl: HttpUrl): HttpUrl? {
        if (finalUrl.scheme != "https") return null
        val oldPath = baseUrl.encodedPath.let { if (it.endsWith("/")) it else "$it/" }
        val path = if (oldPath == "/" || finalUrl.encodedPath.startsWith(oldPath)) oldPath else "/"
        val built = finalUrl.newBuilder().encodedPath(path).query(null).fragment(null).build()
        val normalized = runCatching { SourceConfigValidator.normalizeBaseUrl(built.toString()) }.getOrNull() ?: return null
        return normalized.toHttpUrlOrNull()
    }

    private fun friendlyNetworkMessage(error: IOException): String = when (error) {
        is UnknownHostException -> l("DNS não encontrado para o domínio da fonte. Verifique a ligação ou a URL em Ajustes.", "DNS not found for the source domain. Check the connection or the URL in Settings.")
        is SSLException -> l("Falha de TLS ao conectar à fonte. O certificado não foi aceito.", "TLS failure while connecting to the source. The certificate was not accepted.")
        is SocketTimeoutException -> l("Tempo esgotado ao conectar à fonte.", "Timed out while connecting to the source.")
        is ConnectException -> l("Não foi possível conectar à fonte.", "Could not connect to the source.")
        else -> l("Falha de rede ao acessar a fonte: ${error.message ?: "erro desconhecido"}.", "Network failure while accessing the source: ${error.message ?: "unknown error"}.")
    }
}

/** Public episode paths tried when a series page has no seasons block. */
internal fun fallbackEpisodeCandidates(seriesPath: String): List<String> {
    val clean = seriesPath.trim().trimStart('/')
    if (!clean.startsWith("series/")) return emptyList()
    val slug = clean.removePrefix("series/").trim('/')
    if (slug.isBlank()) return emptyList()
    val candidates = mutableListOf("episodios/$slug-temporada-1-episodio-1/")
    val withoutYear = slug.replace(Regex("""-(?:19|20)\d{2}$"""), "")
    if (withoutYear.isNotBlank() && withoutYear != slug) {
        candidates += "episodios/$withoutYear-temporada-1-episodio-1/"
    }
    return candidates.distinct()
}
