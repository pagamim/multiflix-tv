package com.application.multiflix.data.live

import com.application.multiflix.data.source.JsonCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.text.Normalizer
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/** One player option extracted from a catalog page. [buttonLabel] is kept only for debugging. */
@Serializable
internal data class SecondaryOption(
    val url: String,
    val buttonLabel: String = ""
)

@Serializable
internal data class SecondaryChannel(
    val id: String,
    val title: String,
    val slug: String,
    val pageUrl: String
)

@Serializable
internal data class SecondaryEvent(
    val id: String,
    val title: String,
    val pageUrl: String,
    val startMs: Long = 0L,
    val options: List<SecondaryOption> = emptyList()
)

@Serializable
internal data class WpRendered(val rendered: String = "")

@Serializable
internal data class WpChannelDto(
    val id: Long = 0,
    val slug: String = "",
    val link: String = "",
    val title: WpRendered? = null,
    @SerialName("mtv_canal_cat") val categories: List<Int> = emptyList()
)

@Serializable
internal data class WpEventDto(
    val id: Long = 0,
    val title: WpRendered? = null,
    val link: String = "",
    val date: String = "",
    val categories: List<Int> = emptyList(),
    val content: WpRendered? = null
)

/**
 * Secondary public catalog. Only the catalogue structure is fetched up front; channel stream
 * lists are resolved lazily from their pages and cached in memory. Any failure is non-fatal
 * and simply leaves the primary catalogue untouched.
 */
class LiveSecondaryCatalog(
    private val dir: File,
    private val httpClient: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
    private val baseUrl: String = DEFAULT_BASE_URL
) {
    private val channelsFile = File(dir, "secondary_channels.json")
    private val eventsFile = File(dir, "secondary_events.json")
    private val channelsMutex = Mutex()
    private val eventsMutex = Mutex()
    private val optionMutex = Mutex()
    private val pageOptions = ConcurrentHashMap<String, List<SecondaryOption>>()

    @Volatile
    private var channelsCache: List<SecondaryChannel>? = null
    private var channelsCachedAt = 0L

    @Volatile
    private var eventsCache: List<SecondaryEvent>? = null
    private var eventsCachedAt = 0L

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
                val rows = fetchWpRows<WpChannelDto>(
                    path = "/wp-json/wp/v2/mtv_canal",
                    fields = "id,slug,link,title,mtv_canal_cat"
                ) { raw -> JsonCodec.json.decodeFromString<List<WpChannelDto>>(raw) }
                val parsed = rows.mapNotNull { dto ->
                    val title = dto.title?.rendered.orEmpty()
                    val slug = dto.slug.trim()
                    val link = dto.link.trim().ifBlank {
                        if (slug.isNotEmpty()) "$baseUrl/canal/$slug/" else ""
                    }
                    if (dto.id <= 0L || title.isBlank() || link.isBlank()) return@mapNotNull null
                    SecondaryChannel(
                        id = dto.id.toString(),
                        title = title,
                        slug = slug,
                        pageUrl = link
                    )
                }.distinctBy { it.id }
                if (parsed.isEmpty()) return@withLock channelsCache ?: runCatching {
                    if (channelsFile.exists()) {
                        JsonCodec.json.decodeFromString<List<SecondaryChannel>>(channelsFile.readText(Charsets.UTF_8))
                    } else emptyList()
                }.getOrNull()?.takeIf { it.isNotEmpty() }
                writeCache(channelsFile, JsonCodec.json.encodeToString(channelsCacheSerializer(), parsed), now)
                channelsCache = parsed
                channelsCachedAt = now
                parsed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("MultiFlixLiveSec", "channels load failed: ${e.javaClass.simpleName}: ${e.message}")
                channelsCache ?: runCatching {
                    if (channelsFile.exists()) {
                        JsonCodec.json.decodeFromString<List<SecondaryChannel>>(channelsFile.readText(Charsets.UTF_8))
                    } else emptyList()
                }.getOrNull()?.takeIf { it.isNotEmpty() }
            }
        }
    }

    internal suspend fun loadEvents(force: Boolean = false): List<SecondaryEvent>? = withContext(Dispatchers.IO) {
        eventsMutex.withLock {
            val now = clock()
            if (!force) {
                eventsCache?.takeIf { now - eventsCachedAt < EVENTS_TTL_MS }?.let { return@withLock it }
                if (eventsFile.exists() && now - eventsFile.lastModified() < EVENTS_TTL_MS) {
                    val fromDisk = runCatching {
                        JsonCodec.json.decodeFromString<List<SecondaryEvent>>(eventsFile.readText(Charsets.UTF_8))
                    }.getOrNull()?.takeIf { it.isNotEmpty() }
                    if (fromDisk != null) {
                        eventsCache = fromDisk
                        eventsCachedAt = eventsFile.lastModified()
                        return@withLock fromDisk
                    }
                }
            }
            try {
                val rows = fetchWpRows<WpEventDto>(
                    path = "/wp-json/wp/v2/posts",
                    fields = "id,title,link,date,categories,content"
                ) { raw -> JsonCodec.json.decodeFromString<List<WpEventDto>>(raw) }
                val parsed = rows.mapNotNull { dto ->
                    val title = dto.title?.rendered.orEmpty()
                    if (dto.id <= 0L || title.isBlank()) return@mapNotNull null
                    val html = dto.content?.rendered.orEmpty()
                    val options = parsePlayerOptions(html)
                    val startMs = parseEventStartMs(html, dto.date)
                    SecondaryEvent(
                        id = dto.id.toString(),
                        title = title,
                        pageUrl = dto.link.trim(),
                        startMs = startMs,
                        options = options
                    )
                }.distinctBy { it.id }
                if (parsed.isEmpty() && rows.isEmpty()) {
                    return@withLock eventsCache ?: emptyList<SecondaryEvent>()
                }
                writeCache(eventsFile, JsonCodec.json.encodeToString(eventsCacheSerializer(), parsed), now)
                eventsCache = parsed
                eventsCachedAt = now
                parsed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                eventsCache ?: runCatching {
                    if (eventsFile.exists()) {
                        JsonCodec.json.decodeFromString<List<SecondaryEvent>>(eventsFile.readText(Charsets.UTF_8))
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
                val html = httpGetText(pageUrl, accept = "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5")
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

    private suspend fun <T> fetchWpRows(
        path: String,
        fields: String,
        parse: (String) -> List<T>
    ): List<T> {
        // The first page reports the total page count; remaining pages are fetched together.
        val first = httpGetJsonPage("$baseUrl$path?per_page=100&page=1&_fields=$fields")
        val totalPages = first.totalPages.coerceIn(1, MAX_PAGES)
        val bodies = mutableListOf(first.body)
        if (totalPages > 1) {
            val rest = coroutineScope {
                (2..totalPages).map { page ->
                    async(Dispatchers.IO) {
                        runCatching {
                            httpGetJsonPage("$baseUrl$path?per_page=100&page=$page&_fields=$fields").body
                        }.getOrNull()
                    }
                }.awaitAll()
            }
            rest.filterNotNull().forEach { bodies += it }
        }
        return bodies.flatMap(parse)
    }

    private fun httpGetJsonPage(url: String): RawJsonPage {
        if (!url.startsWith("https://", ignoreCase = true)) throw IOException("HTTPS required")
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) throw IOException("Empty response")
            val totalPages = response.header("X-WP-TotalPages")?.toIntOrNull() ?: 1
            return RawJsonPage(body = body, totalPages = totalPages)
        }
    }

    private data class RawJsonPage(val body: String, val totalPages: Int)

    private fun httpGetText(url: String, accept: String): String {
        if (!url.startsWith("https://", ignoreCase = true)) throw IOException("HTTPS required")
        val request = Request.Builder()
            .url(url)
            .header("Accept", accept)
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
        private const val DEFAULT_BASE_URL = "https://multicanaishd.ad"
        private const val USER_AGENT = "multiflix-tv/1.1"
        private const val CHANNELS_TTL_MS = 10L * 60L * 1000L
        private const val EVENTS_TTL_MS = 3L * 60L * 1000L
        private const val MAX_PAGES = 8

        private val eventDateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US)

        // Precompiled once: ICU Pattern.compile on Android is expensive and used to run on
        // every title/merge call (causing main-thread stalls / ANRs when opening Live TV).
        private val BUTTON_PLAYER_REGEX = Regex(
            """<button\b[^>]*?\bdata-player-url\s*=\s*["']([^"']+)["'][^>]*>(.*?)</button>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val ANY_PLAYER_REGEX = Regex(
            """\bdata-player-url\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        private val HTML_TAG_REGEX = Regex("""<[^>]*>""")
        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val HEX_ENTITY_REGEX = Regex("""&#x([0-9a-fA-F]+);""")
        private val DEC_ENTITY_REGEX = Regex("""&#([0-9]+);""")
        private val EVENT_START_REGEX = Regex("""data-event-start\s*=\s*["'](\d{9,})["']""")
        private val ASSISTIR_PREFIX_REGEX = Regex("""^\s*assistir\s+""", RegexOption.IGNORE_CASE)
        private val CANAL_PREFIX_REGEX = Regex("""^\s*canal\s+""", RegexOption.IGNORE_CASE)
        private val TITLE_SUFFIX_REGEX = Regex(
            """\s+(?:ao vivo|online|grátis|gratis|hd|full hd)\s*$""",
            RegexOption.IGNORE_CASE
        )
        private val COMBINING_MARKS_REGEX = Regex("""\p{InCombiningDiacriticalMarks}+""")
        private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]+""")
        private val EVENT_DATE_SUFFIX_REGEX = Regex("""\s+\d{1,2}/\d{1,2}/\d{2,4}\s*$""")
        private val EVENT_ISO_SUFFIX_REGEX = Regex("""\s+\d{4}-\d{2}-\d{2}\s*$""")
        private val EVENT_VERSUS_REGEX = Regex("""\s+(?:x|vs|v)\s+""")
        private val ESPN_SEGMENT_REGEX = Regex("""^espn(\d*)$""")
        private val ELEVEN_SEGMENT_REGEX = Regex("""^(?:pt_)?eleven(\d+)$""")
        private val SPORTV_SEGMENT_REGEX = Regex("""^sportv(\d*)$""")
        private val GLOBO_SEGMENT_REGEX = Regex("""^globo([a-z]{2})$""")
        private val OPEN_SEGMENT_REGEX = Regex("""^(record|sbt|band)$""")

        private fun channelsCacheSerializer() = kotlinx.serialization.builtins.ListSerializer(SecondaryChannel.serializer())
        private fun eventsCacheSerializer() = kotlinx.serialization.builtins.ListSerializer(SecondaryEvent.serializer())

        /**
         * Captcha/ad-gated player hosts that cannot play inside the locked-down WebView
         * without bypassing their protection. They are never offered as secondary streams.
         */
        private val blockedPlayerHosts = listOf("ebtv2.lat", "rdembed.online")

        internal fun isSupportedPlayerUrl(url: String): Boolean {
            if (!url.startsWith("https://", ignoreCase = true)) return false
            val host = runCatching { java.net.URI(url).host }.getOrNull()
                ?.lowercase(Locale.ROOT)
                ?.trimEnd('.')
                ?: return false
            if (host.isBlank()) return false
            return blockedPlayerHosts.none { blocked -> host == blocked || host.endsWith(".$blocked") }
        }

        internal fun parsePlayerOptions(html: String): List<SecondaryOption> {
            if (html.isBlank()) return emptyList()
            val result = mutableListOf<SecondaryOption>()
            val seenUrls = mutableSetOf<String>()
            for (match in BUTTON_PLAYER_REGEX.findAll(html)) {
                val url = cleanUrl(match.groupValues[1])
                if (!isSupportedPlayerUrl(url)) continue
                if (!seenUrls.add(url)) continue
                val text = stripHtml(match.groupValues[2]).trim()
                result += SecondaryOption(url = url, buttonLabel = text)
            }
            for (match in ANY_PLAYER_REGEX.findAll(html)) {
                val url = cleanUrl(match.groupValues[1])
                if (!isSupportedPlayerUrl(url)) continue
                if (!seenUrls.add(url)) continue
                result += SecondaryOption(url = url)
            }
            return result
        }

        private fun cleanUrl(raw: String): String = decodeHtmlEntities(raw)
            .replace("\\/", "/")
            .trim()

        internal fun stripHtml(raw: String): String {
            val noTags = raw.replace(HTML_TAG_REGEX, " ")
            return decodeHtmlEntities(noTags).replace(WHITESPACE_REGEX, " ").trim()
        }

        internal fun decodeHtmlEntities(raw: String): String {
            if ('&' !in raw) return raw
            var out = raw
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#039;", "'")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&nbsp;", " ")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
            out = HEX_ENTITY_REGEX.replace(out) { m ->
                m.groupValues[1].toIntOrNull(16)?.let { codePoint -> String(Character.toChars(codePoint)) } ?: m.value
            }
            out = DEC_ENTITY_REGEX.replace(out) { m ->
                m.groupValues[1].toIntOrNull()?.let { codePoint -> String(Character.toChars(codePoint)) } ?: m.value
            }
            return out
        }

        internal fun parseEventStartMs(html: String, date: String): Long {
            EVENT_START_REGEX.find(html)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { seconds ->
                    return seconds * 1000L
                }
            val raw = date.trim()
            if (raw.isEmpty()) return 0L
            return runCatching {
                LocalDateTime.parse(raw, eventDateFormat).toInstant(ZoneOffset.ofHours(-3)).toEpochMilli()
            }.getOrDefault(0L)
        }

        /** Human title with the site's wrapper words removed, e.g. "Assistir Globo SP ao vivo online". */
        internal fun secondaryTitle(raw: String): String {
            var text = stripHtml(raw)
            text = text.replace(ASSISTIR_PREFIX_REGEX, "")
            text = text.replace(CANAL_PREFIX_REGEX, "")
            while (true) {
                val cleaned = TITLE_SUFFIX_REGEX.replace(text, "")
                if (cleaned == text) break
                text = cleaned
            }
            return text.replace(WHITESPACE_REGEX, " ").trim().trim('-', '–', '—', '|').trim()
        }

        internal fun normalizeLiveName(raw: String): String {
            val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
            val noAccents = decomposed.replace(COMBINING_MARKS_REGEX, "")
            return noAccents
                .lowercase(Locale.ROOT)
                .replace('&', ' ')
                .replace(NON_ALNUM_REGEX, " ")
                .trim()
                .replace(WHITESPACE_REGEX, " ")
        }

        internal val regionTokens: Set<String> = setOf(
            "ac", "al", "am", "ap", "ba", "ce", "df", "es", "go", "ma", "mg", "ms", "mt",
            "pa", "pb", "pe", "pi", "pr", "rj", "rn", "ro", "rr", "rs", "sc", "se", "sp", "to",
            "acre", "alagoas", "amapa", "amazonas", "bahia", "ceara", "distrito federal",
            "espirito santo", "goias", "maranhao", "mato grosso", "mato grosso do sul", "minas gerais",
            "para", "paraiba", "parana", "pernambuco", "piaui", "rio de janeiro", "rio grande do norte",
            "rio grande do sul", "rondonia", "roraima", "santa catarina", "sao paulo", "sergipe", "tocantins"
        )

        internal fun matchesRegionalChild(primaryName: String, secondaryName: String): Boolean {
            val base = normalizeLiveName(primaryName)
            val candidate = normalizeLiveName(secondaryName)
            if (base.isEmpty() || candidate == base) return false
            val prefix = "$base "
            if (!candidate.startsWith(prefix)) return false
            val suffix = candidate.removePrefix(prefix).trim()
            if (suffix.isEmpty()) return false
            return suffix in regionTokens || suffix.split(' ').all { it in regionTokens }
        }

        internal fun eventMatchKey(rawTitle: String): String {
            var text = stripHtml(rawTitle)
            text = text.replace(EVENT_DATE_SUFFIX_REGEX, "")
            text = text.replace(EVENT_ISO_SUFFIX_REGEX, "")
            text = secondaryTitle(text)
            val normalized = normalizeLiveName(text)
            val parts = normalized.split(EVENT_VERSUS_REGEX).filter { it.isNotBlank() }
            return if (parts.size == 2) parts.sorted().joinToString("|") else normalized
        }

        internal fun buildEventStreams(options: List<SecondaryOption>): List<LiveStream> {
            val result = mutableListOf<LiveStream>()
            val seenUrls = mutableSetOf<String>()
            val labelCounts = mutableMapOf<String, Int>()
            options.forEachIndexed { index, option ->
                val url = option.url.trim()
                if (!isSupportedPlayerUrl(url)) return@forEachIndexed
                if (!seenUrls.add(url)) return@forEachIndexed
                val baseLabel = feedLabelFromUrl(url) ?: "Stream ${index + 1}"
                val count = (labelCounts[baseLabel] ?: 0) + 1
                labelCounts[baseLabel] = count
                val label = if (count == 1) baseLabel else "$baseLabel · $count"
                result += LiveStream(label = label, quality = "", url = url)
            }
            return result
        }

        private fun feedLabelFromUrl(url: String): String? {
            val path = runCatching { java.net.URI(url).path }.getOrNull().orEmpty()
            val segment = path.trim('/').substringAfterLast('/').lowercase(Locale.ROOT)
            if (segment.isEmpty() || '-' in segment) return null
            ESPN_SEGMENT_REGEX.matchEntire(segment)?.let { m ->
                val n = m.groupValues[1]
                return if (n.isEmpty()) "ESPN" else "ESPN $n"
            }
            ELEVEN_SEGMENT_REGEX.matchEntire(segment)?.let { m ->
                return "Eleven ${m.groupValues[1]}"
            }
            SPORTV_SEGMENT_REGEX.matchEntire(segment)?.let { m ->
                val n = m.groupValues[1]
                return if (n.isEmpty()) "Sportv" else "Sportv $n"
            }
            GLOBO_SEGMENT_REGEX.matchEntire(segment)?.let { m ->
                return "Globo ${m.groupValues[1].uppercase(Locale.ROOT)}"
            }
            OPEN_SEGMENT_REGEX.matchEntire(segment)?.let { m ->
                return m.groupValues[1].replaceFirstChar { it.uppercase(Locale.ROOT) }
            }
            return null
        }

        private data class SecondaryCandidate(
            val sc: SecondaryChannel,
            val display: String,
            val normalized: String,
            val regionalBaseKeys: List<String>
        )

        private fun regionalBaseKeys(normalized: String): List<String> {
            val tokens = normalized.split(' ').filter { it.isNotEmpty() }
            if (tokens.size < 2) return emptyList()
            val keys = mutableListOf<String>()
            for (split in 1 until tokens.size) {
                val suffix = tokens.subList(split, tokens.size).joinToString(" ")
                val isRegion = suffix in regionTokens || suffix.split(' ').all { it in regionTokens }
                if (isRegion) {
                    keys += tokens.subList(0, split).joinToString(" ")
                }
            }
            return keys
        }

        internal fun mergeChannels(
            channels: List<LiveDirectoryChannel>,
            secondaryChannels: List<SecondaryChannel>?
        ): List<LiveDirectoryChannel> {
            if (secondaryChannels.isNullOrEmpty()) return channels
            val candidates = secondaryChannels.mapNotNull { sc ->
                val display = secondaryTitle(sc.title)
                if (display.isBlank()) return@mapNotNull null
                val normalized = normalizeLiveName(display)
                if (normalized.isEmpty()) return@mapNotNull null
                SecondaryCandidate(sc, display, normalized, regionalBaseKeys(normalized))
            }
            if (candidates.isEmpty()) return channels
            val exactByNormalized = candidates.groupBy { it.normalized }
            val regionalByBase = HashMap<String, MutableList<SecondaryCandidate>>()
            for (candidate in candidates) {
                for (baseKey in candidate.regionalBaseKeys) {
                    regionalByBase.getOrPut(baseKey) { mutableListOf() } += candidate
                }
            }
            return channels.map { channel ->
                val normalizedName = normalizeLiveName(channel.name)
                val exact = exactByNormalized[normalizedName].orEmpty()
                val regional = regionalByBase[normalizedName].orEmpty()
                val feeds = (exact + regional)
                    .distinctBy { it.sc.id }
                    .mapNotNull { candidate ->
                        val url = candidate.sc.pageUrl.trim()
                        if (!url.startsWith("https://", ignoreCase = true)) null
                        else LiveFeedRef(label = candidate.display, url = url)
                    }
                    .sortedWith(compareBy<LiveFeedRef> { it.label.equals(channel.name, ignoreCase = true).not() }.thenBy { it.label.lowercase(Locale.ROOT) })
                if (feeds.isEmpty()) return@map channel
                val withoutSecondary = channel.providers.filterNot { it.key == LIVE_PROVIDER_SECONDARY }
                channel.copy(
                    providers = withoutSecondary + LiveProvider(
                        key = LIVE_PROVIDER_SECONDARY,
                        lazyFeeds = feeds
                    )
                )
            }
        }

        internal fun mergeMatches(
            matches: List<LiveDirectoryMatch>,
            secondaryEvents: List<SecondaryEvent>?
        ): List<LiveDirectoryMatch> {
            if (secondaryEvents.isNullOrEmpty()) return matches
            val eventsByKey = secondaryEvents
                .filter { it.options.isNotEmpty() }
                .groupBy { eventMatchKey(it.title) }
            if (eventsByKey.isEmpty()) return matches
            return matches.map { match ->
                val key = eventMatchKey(match.title)
                val candidates = eventsByKey[key].orEmpty()
                if (candidates.isEmpty()) return@map match
                val event = if (candidates.size == 1) {
                    candidates.first()
                } else {
                    candidates.minByOrNull { candidate ->
                        val delta = if (match.startMs > 0L && candidate.startMs > 0L) {
                            abs(candidate.startMs - match.startMs)
                        } else Long.MAX_VALUE
                        delta
                    } ?: candidates.first()
                }
                val primaryUrls = match.providers.flatMap { it.playableStreams }.map { it.url }.toSet()
                val streams = buildEventStreams(event.options).filter { it.url !in primaryUrls }
                if (streams.isEmpty()) return@map match
                val withoutSecondary = match.providers.filterNot { it.key == LIVE_PROVIDER_SECONDARY }
                match.copy(
                    providers = withoutSecondary + LiveProvider(
                        key = LIVE_PROVIDER_SECONDARY,
                        streams = streams
                    )
                )
            }
        }
    }
}

