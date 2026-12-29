package com.application.multiflix.playback

import com.application.multiflix.core.network.APP_USER_AGENT
import com.application.multiflix.core.network.readLimitedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

data class IntroDbIds(
    val imdbId: String? = null,
    val tmdbId: String? = null
)

data class IntroDbSegment(
    val startSeconds: Double,
    val endSeconds: Double,
    val confidence: Double
)

object IntroDbParser {
    private val imdbRegex = Regex("""imdb\.com\\?/title\\?/(tt\d{7,12})""", RegexOption.IGNORE_CASE)
    private val tmdbRegex = Regex("""themoviedb\.org\\?/(?:movie|tv)\\?/(\d+)""", RegexOption.IGNORE_CASE)

    /** Reads public IMDb/TMDB ids from JSON-LD or public links on the watch page. */
    fun parseIds(html: String): IntroDbIds? {
        val doc = runCatching { Jsoup.parse(html) }.getOrNull()
        val candidates = buildList {
            doc?.select("script[type=application/ld+json]")?.forEach { add(it.data().ifBlank { it.html() }) }
            doc?.select("meta[content*=imdb.com/title/], meta[content*=themoviedb.org/]")?.forEach { add(it.attr("content")) }
            doc?.select("a[href*=imdb.com/title/], a[href*=themoviedb.org/]")?.forEach { add(it.attr("href")) }
        }
        for (candidate in candidates) {
            val imdb = imdbRegex.find(candidate)?.groupValues?.get(1)
            val tmdb = tmdbRegex.find(candidate)?.groupValues?.get(1)
            if (imdb != null || tmdb != null) return IntroDbIds(imdb, tmdb)
        }
        return null
    }

    /** Parses IntroDB `/segments` JSON and applies conservative confidence/duration checks. */
    fun parseSegment(body: String): IntroDbSegment? {
        val root = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val intro = root["intro"] as? JsonObject ?: return null
        val start = (intro["start_sec"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull() ?: return null
        val end = (intro["end_sec"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull() ?: return null
        val confidence = (intro["confidence"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull() ?: 0.0
        if (!start.isFinite() || !end.isFinite() || start < 0.0) return null
        val duration = end - start
        if (duration < 3.0 || duration > 300.0) return null
        if (!confidence.isFinite() || confidence < 0.5) return null
        return IntroDbSegment(start, end, confidence)
    }
}

/** Dev-only automatic Skip Intro metadata lookup through the public IntroDB API. */
class IntroDbRepository(
    httpClient: OkHttpClient,
    private val baseUrl: String = "https://api.introdb.app"
) {
    private val client = httpClient.newBuilder()
        .cache(null)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()
    private val base = baseUrl.trimEnd('/')

    suspend fun lookup(
        pageUri: String,
        fallbackPageUri: String? = null,
        season: Int? = null,
        episode: Int? = null,
        isMovie: Boolean = false
    ): IntroDbSegment? = withContext(Dispatchers.IO) {
        if (!isMovie && (season == null || episode == null)) return@withContext null
        val ids = fetchIds(pageUri)
            ?: fallbackPageUri?.takeIf { it != pageUri }?.let { fetchIds(it) }
            ?: return@withContext null
        val builder = base.toHttpUrlOrNull()?.newBuilder()?.addPathSegment("segments")
            ?: return@withContext null
        when {
            ids.imdbId != null -> builder.addQueryParameter("imdb_id", ids.imdbId)
            ids.tmdbId != null -> builder.addQueryParameter("tmdb_id", ids.tmdbId)
            else -> return@withContext null
        }
        if (isMovie) {
            builder.addQueryParameter("is_movie", "true")
        } else {
            builder.addQueryParameter("season", season.toString())
            builder.addQueryParameter("episode", episode.toString())
        }
        val request = Request.Builder()
            .url(builder.build())
            .header("User-Agent", APP_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body ?: return@use null
                IntroDbParser.parseSegment(readLimitedText(body, 64 * 1024))
            }
        }.getOrNull()
    }

    private fun fetchIds(pageUri: String): IntroDbIds? {
        val request = Request.Builder()
            .url(pageUri)
            .header("User-Agent", APP_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5")
            .get()
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body ?: return@use null
                IntroDbParser.parseIds(readLimitedText(body, 3 * 1024 * 1024))
            }
        }.getOrNull()
    }
}
