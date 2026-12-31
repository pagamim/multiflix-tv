package com.application.multiflix.data.live

import com.application.multiflix.data.source.JsonCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Third public Live TV catalog (multicanaistv.bid).
 *
 * The index page lists channel pages. Each channel page exposes one or more `data-url`
 * embed options that are resolved lazily (only when the user opens that channel) and
 * cached in memory. Failures are non-fatal: the primary and secondary catalogs remain.
 */
class LiveTertiaryCatalog(
    private val dir: File,
    private val httpClient: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
    private val baseUrl: String = DEFAULT_BASE_URL
) {
    private val channelsFile = File(dir, "tertiary_channels.json")
    private val channelsMutex = Mutex()
    private val optionMutex = Mutex()
    private val pageOptions = ConcurrentHashMap<String, List<SecondaryOption>>()

    @Volatile
    private var channelsCache: List<SecondaryChannel>? = null
    private var channelsCachedAt = 0L

    internal suspend fun loadChannels(force: Boolean = false): List<SecondaryChannel>? = withContext(Dispatchers.IO) {
        channelsMutex.withLock {
            val now = clock()
            if (force) {
                // A forced refresh asks for fresh links; drop lazily resolved page options too.
                pageOptions.clear()
            }
            if (!force) {
                channelsCache?.takeIf { now - channelsCachedAt < CHANNELS_TTL_MS }?.let { return@withLock it }
                if (channelsFile.exists() && now - channelsFile.lastModified() < CHANNELS_TTL_MS) {
                    val fromDisk = runCatching {
                        JsonCodec.json.decodeFromString<List<SecondaryChannel>>(channelsFile.readText(Charsets.UTF_8))
                    }.getOrNull()?.takeIf { it.isNotEmpty() }
                    if (fromDisk != null) {
                        channelsCache = fromDisk
                        channelsCachedAt = channelsFile.lastModified()
                        return@withLock fromDisk
                    }
                }
            }
            try {
                val html = httpGetText("$baseUrl/canais/")
                val parsed = parseIndex(html, baseUrl)
                android.util.Log.i("MultiFlixLiveTertiary", "index bytes=${html.length} parsed=${parsed.size}")
                if (parsed.isEmpty()) return@withLock channelsCache ?: runCatching {
                    if (channelsFile.exists()) {
                        JsonCodec.json.decodeFromString<List<SecondaryChannel>>(channelsFile.readText(Charsets.UTF_8))
                    } else emptyList()
                }.getOrNull()?.takeIf { it.isNotEmpty() }
                writeCache(channelsFile, JsonCodec.json.encodeToString(parsed), now)
                channelsCache = parsed
                channelsCachedAt = now
                parsed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("MultiFlixLiveTertiary", "channels load failed: ${e.javaClass.simpleName}: ${e.message}")
                channelsCache ?: runCatching {
                    if (channelsFile.exists()) {
                        JsonCodec.json.decodeFromString<List<SecondaryChannel>>(channelsFile.readText(Charsets.UTF_8))
                    } else emptyList()
                }.getOrNull()?.takeIf { it.isNotEmpty() }
            }
        }
    }

    /** Resolves the player options of a channel page; empty list on any failure. */
    internal suspend fun resolveChannelOptions(pageUrl: String): List<SecondaryOption> = withContext(Dispatchers.IO) {
        if (!pageUrl.startsWith("https://", ignoreCase = true)) return@withContext emptyList()
        pageOptions[pageUrl]?.let { return@withContext it }
        optionMutex.withLock {
            pageOptions[pageUrl]?.let { return@withLock it }
            try {
                val html = httpGetText(pageUrl)
                val parsed = parsePlayerOptions(html)
                if (parsed.isNotEmpty()) pageOptions[pageUrl] = parsed
                parsed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    private fun httpGetText(url: String): String {
        if (!url.startsWith("https://", ignoreCase = true)) throw IOException("HTTPS required")
        val request = Request.Builder()
            .url(url)
            .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5")
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            return response.body?.string().orEmpty()
        }
    }

    private fun writeCache(file: File, raw: String, now: Long) {
        dir.mkdirs()
        val tmp = File(dir, "${file.name}.part")
        tmp.writeText(raw, Charsets.UTF_8)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            file.writeText(raw, Charsets.UTF_8)
            tmp.delete()
        }
        file.setLastModified(now)
    }

    companion object {
        private const val DEFAULT_BASE_URL = "https://multicanaistv.bid"
        private const val USER_AGENT = "multiflix-tv/1.1"
        private const val CHANNELS_TTL_MS = 30L * 60L * 1000L

        private val DATA_URL_REGEX = Regex(
            """<a\b[^>]*\bdata-url\s*=\s*["']([^"']+)["'][^>]*>""",
            RegexOption.IGNORE_CASE
        )

        private val STATE_BY_UF = mapOf(
            "ac" to "acre", "al" to "alagoas", "am" to "amazonas", "ap" to "amapa",
            "ba" to "bahia", "ce" to "ceara", "df" to "distrito federal",
            "es" to "espirito santo", "go" to "goias", "ma" to "maranhao",
            "mg" to "minas gerais", "ms" to "mato grosso do sul", "mt" to "mato grosso",
            "pa" to "para", "pb" to "paraiba", "pe" to "pernambuco", "pi" to "piaui",
            "pr" to "parana", "rj" to "rio de janeiro", "rn" to "rio grande do norte",
            "ro" to "rondonia", "rr" to "roraima", "rs" to "rio grande do sul",
            "sc" to "santa catarina", "se" to "sergipe", "sp" to "sao paulo",
            "to" to "tocantins"
        )

        private val CHANNEL_ALIASES = mapOf(
            "cazetv" to "caze tv",
            "sbtnews" to "sbt news",
            "recordnews" to "record news",
            "bandnews" to "band news",
            "bandsports" to "band sports",
            "cnnbrasil" to "cnn brasil",
            "globonews" to "globo news",
            "discoverychannel" to "discovery channel",
            "animalplanet" to "animal planet",
            "cartoonnetwork" to "cartoon network",
            "adultswim" to "adult swim"
        )

        /** Parses the channel index page into channel page references. */
        internal fun parseIndex(html: String, baseUrl: String): List<SecondaryChannel> {
            if (html.isBlank()) return emptyList()
            val doc = runCatching { Jsoup.parse(html, baseUrl) }.getOrNull() ?: return emptyList()
            val result = mutableListOf<SecondaryChannel>()
            val seen = mutableSetOf<String>()
            for (anchor in doc.select("a[href]")) {
                val href = anchor.absUrl("href").ifBlank { anchor.attr("href") }
                if (!href.startsWith("https://", ignoreCase = true)) continue
                val path = runCatching { java.net.URI(href).path }.getOrNull().orEmpty().trim('/')
                if (!path.startsWith("canais/")) continue
                val slug = path.removePrefix("canais/").trim('/')
                if (slug.isEmpty() || '/' in slug) continue
                if (!seen.add(slug)) continue
                val title = anchor.text().trim().ifBlank { anchor.attr("title").trim() }
                if (title.isBlank()) continue
                result += SecondaryChannel(
                    id = slug,
                    title = title,
                    slug = slug,
                    pageUrl = "$baseUrl/canais/$slug/"
                )
            }
            return result
        }

        /** Player options are the `data-url` links of the channel page. */
        internal fun parsePlayerOptions(html: String): List<SecondaryOption> {
            if (html.isBlank()) return emptyList()
            val result = mutableListOf<SecondaryOption>()
            val seen = mutableSetOf<String>()
            for (match in DATA_URL_REGEX.findAll(html)) {
                val url = LiveSecondaryCatalog.decodeHtmlEntities(match.groupValues[1])
                    .replace("\\/", "/")
                    .trim()
                if (!LiveSecondaryCatalog.isSupportedPlayerUrl(url)) continue
                if (!seen.add(url)) continue
                result += SecondaryOption(url = url)
            }
            return result
        }

        internal fun matchKey(display: String): String {
            val cleaned = LiveSecondaryCatalog.secondaryTitle(display)
            val normalized = LiveSecondaryCatalog.normalizeLiveName(cleaned)
            val tokens = normalized.split(' ').filter { it.isNotEmpty() }.toMutableList()
            if (tokens.lastOrNull() == "alternativo") tokens.removeAt(tokens.lastIndex)
            if (tokens.size >= 2 && tokens.last() in STATE_BY_UF) {
                val uf = tokens.removeAt(tokens.lastIndex)
                tokens += STATE_BY_UF.getValue(uf)
            }
            val joined = tokens.joinToString(" ")
            return CHANNEL_ALIASES[joined] ?: joined
        }

        private fun regionalBaseKeys(key: String): List<String> {
            val tokens = key.split(' ').filter { it.isNotEmpty() }
            if (tokens.size < 2) return emptyList()
            val keys = mutableListOf<String>()
            for (split in 1 until tokens.size) {
                val suffix = tokens.subList(split, tokens.size).joinToString(" ")
                val isRegion = suffix in LiveSecondaryCatalog.regionTokens ||
                    suffix.split(' ').all { it in LiveSecondaryCatalog.regionTokens }
                if (isRegion) keys += tokens.subList(0, split).joinToString(" ")
            }
            return keys
        }

        private data class TertiaryCandidate(
            val channel: SecondaryChannel,
            val display: String,
            val key: String
        )

        internal fun mergeChannels(
            channels: List<LiveDirectoryChannel>,
            tertiaryChannels: List<SecondaryChannel>?
        ): List<LiveDirectoryChannel> {
            if (tertiaryChannels.isNullOrEmpty()) return channels
            val candidates = tertiaryChannels.mapNotNull { channel ->
                val display = LiveSecondaryCatalog.secondaryTitle(channel.title)
                val key = matchKey(display)
                val url = channel.pageUrl.trim()
                if (display.isBlank() || key.isBlank() || !url.startsWith("https://", ignoreCase = true)) {
                    return@mapNotNull null
                }
                TertiaryCandidate(channel, display, key)
            }
            if (candidates.isEmpty()) return channels
            val exactByKey = candidates.groupBy { it.key }
            val regionalByBase = HashMap<String, MutableList<TertiaryCandidate>>()
            for (candidate in candidates) {
                for (base in regionalBaseKeys(candidate.key)) {
                    regionalByBase.getOrPut(base) { mutableListOf() } += candidate
                }
            }
            return channels.map { channel ->
                val channelKey = matchKey(channel.name)
                val exact = exactByKey[channelKey].orEmpty()
                val regional = regionalByBase[channelKey].orEmpty()
                val feeds = (exact + regional)
                    .distinctBy { it.channel.id }
                    .map { LiveFeedRef(label = it.display, url = it.channel.pageUrl) }
                    .sortedWith(compareBy<LiveFeedRef> { it.label.equals(channel.name, ignoreCase = true).not() }.thenBy { it.label.lowercase(Locale.ROOT) })
                if (feeds.isEmpty()) return@map channel
                val without = channel.providers.filterNot { it.key == LIVE_PROVIDER_TERTIARY }
                channel.copy(
                    providers = without + LiveProvider(
                        key = LIVE_PROVIDER_TERTIARY,
                        lazyFeeds = feeds
                    )
                )
            }
        }
    }
}
