package com.application.multiflix.data.live

import com.application.multiflix.data.source.JsonCodec
import com.application.multiflix.i18n.l
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

data class LiveDirectoryResult<T>(
    val data: T,
    val stale: Boolean
)

/**
 * Public channel and match directory used by the Brazil and sports sections of Live TV.
 * Responses are cached in the app files directory; an expired cache is kept as an
 * offline fallback when a refresh fails.
 */
class LiveDirectoryRepository(
    private val dir: File,
    private val httpClient: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val secondaryCatalog: LiveSecondaryCatalog? =
        if (baseUrl == DEFAULT_BASE_URL) LiveSecondaryCatalog(dir, httpClient, clock) else null,
    private val tertiaryCatalog: LiveTertiaryCatalog? =
        if (baseUrl == DEFAULT_BASE_URL) LiveTertiaryCatalog(dir, httpClient, clock) else null
) {
    private val channelsFile = File(dir, "directory_channels.json")
    private val matchesFile = File(dir, "directory_matches.json")
    private val mutex = Mutex()
    private val probeClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 24
                }
            )
            .callTimeout(4, TimeUnit.SECONDS)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var channelsCache: List<LiveDirectoryChannel>? = null
    private var channelsCachedAt = 0L

    @Volatile
    private var matchesCache: List<LiveDirectoryMatch>? = null
    private var matchesCachedAt = 0L

    suspend fun channels(force: Boolean = false): LiveDirectoryResult<List<LiveDirectoryChannel>> =
        coroutineScope {
            val secondaryTask = secondaryCatalog?.let { catalog ->
                async { catalog.loadChannels(force) }
            }
            val tertiaryTask = tertiaryCatalog?.let { catalog ->
                async { catalog.loadChannels(force) }
            }
            val primary = primaryChannels(force)
            val secondary = secondaryTask?.await()
            val tertiary = tertiaryTask?.await()
            val merged = withContext(Dispatchers.Default) {
                val withSecondary = LiveSecondaryCatalog.mergeChannels(primary.data, secondary)
                LiveTertiaryCatalog.mergeChannels(withSecondary, tertiary)
            }
            android.util.Log.i(
                "MultiFlixLiveDir",
                "channels primary=${primary.data.size} secondary=${secondary?.size} tertiary=${tertiary?.size} merged=${merged.size} " +
                    "link2=${merged.count { ch -> ch.providers.any { it.key == "secondary" } }} " +
                    "link3=${merged.count { ch -> ch.providers.any { it.key == "tertiary" } }}"
            )
            LiveDirectoryResult(
                data = merged,
                stale = primary.stale
            )
        }

    private suspend fun primaryChannels(force: Boolean = false): LiveDirectoryResult<List<LiveDirectoryChannel>> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val now = clock()
                if (!force) {
                    channelsCache?.takeIf { now - channelsCachedAt < CHANNELS_TTL_MS }?.let {
                        return@withLock LiveDirectoryResult(it, stale = false)
                    }
                    if (channelsFile.exists() && now - channelsFile.lastModified() < CHANNELS_TTL_MS) {
                        val fromDisk = runCatching {
                            parseChannels(channelsFile.readText(Charsets.UTF_8))
                        }.getOrNull()?.takeIf { it.isNotEmpty() }
                        if (fromDisk != null) {
                            channelsCache = fromDisk
                            channelsCachedAt = channelsFile.lastModified()
                            return@withLock LiveDirectoryResult(fromDisk, stale = false)
                        }
                    }
                }
                try {
                    val raw = httpGetText("$baseUrl/channels")
                    val parsed = runCatching { parseChannels(raw) }.getOrElse {
                        throw LiveDirectoryException(l("Resposta inválida do serviço de canais.", "Invalid response from the channel service."))
                    }
                    if (parsed.isEmpty()) {
                        throw LiveDirectoryException(l("A lista de canais veio vazia.", "The channel list is empty."))
                    }
                    writeCache(channelsFile, raw, now)
                    channelsCache = parsed
                    channelsCachedAt = now
                    LiveDirectoryResult(parsed, stale = false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val fallback = channelsCache ?: runCatching {
                        if (channelsFile.exists()) parseChannels(channelsFile.readText(Charsets.UTF_8)) else emptyList()
                    }.getOrNull()?.takeIf { it.isNotEmpty() }
                    if (fallback != null) {
                        channelsCache = fallback
                        LiveDirectoryResult(fallback, stale = true)
                    } else {
                        throw LiveDirectoryException(errorMessage(e))
                    }
                }
            }
        }

    suspend fun matches(force: Boolean = false): LiveDirectoryResult<List<LiveDirectoryMatch>> =
        coroutineScope {
            val secondaryTask = secondaryCatalog?.let { catalog ->
                async { catalog.loadEvents(force) }
            }
            val primary = primaryMatches(force)
            val secondary = secondaryTask?.await()
            val merged = withContext(Dispatchers.Default) {
                LiveSecondaryCatalog.mergeMatches(primary.data, secondary)
            }
            LiveDirectoryResult(
                data = merged,
                stale = primary.stale
            )
        }

    private suspend fun primaryMatches(force: Boolean = false): LiveDirectoryResult<List<LiveDirectoryMatch>> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val now = clock()
                if (!force) {
                    matchesCache?.takeIf { now - matchesCachedAt < MATCHES_TTL_MS }?.let {
                        return@withLock LiveDirectoryResult(it, stale = false)
                    }
                    if (matchesFile.exists() && now - matchesFile.lastModified() < MATCHES_TTL_MS) {
                        val fromDisk = runCatching {
                            parseMatches(matchesFile.readText(Charsets.UTF_8))
                        }.getOrNull()
                        if (fromDisk != null) {
                            matchesCache = fromDisk
                            matchesCachedAt = matchesFile.lastModified()
                            return@withLock LiveDirectoryResult(fromDisk, stale = false)
                        }
                    }
                }
                try {
                    val raw = httpGetText("$baseUrl/sports")
                    val parsed = runCatching { parseMatches(raw) }.getOrElse {
                        throw LiveDirectoryException(l("Resposta inválida do serviço de jogos.", "Invalid response from the match service."))
                    }
                    writeCache(matchesFile, raw, now)
                    matchesCache = parsed
                    matchesCachedAt = now
                    LiveDirectoryResult(parsed, stale = false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val fallback = matchesCache ?: runCatching {
                        if (matchesFile.exists()) parseMatches(matchesFile.readText(Charsets.UTF_8)) else null
                    }.getOrNull()
                    if (fallback != null) {
                        matchesCache = fallback
                        LiveDirectoryResult(fallback, stale = true)
                    } else {
                        throw LiveDirectoryException(errorMessage(e))
                    }
                }
            }
        }

    /** Streams of a provider; lazy channel pages are fetched only when needed. */
    suspend fun resolveStreams(provider: LiveProvider): List<LiveStream> {
        if (provider.playableStreams.isNotEmpty()) return provider.playableStreams
        if (provider.lazyFeeds.isEmpty()) return emptyList()
        val tertiary = provider.key == LIVE_PROVIDER_TERTIARY
        if (tertiary && tertiaryCatalog == null) return emptyList()
        if (!tertiary && secondaryCatalog == null) return emptyList()
        val resolved = coroutineScope {
            provider.lazyFeeds.map { feed ->
                async {
                    val options = if (tertiary) {
                        tertiaryCatalog?.resolveChannelOptions(feed.url).orEmpty()
                    } else {
                        secondaryCatalog?.resolveChannelOptions(feed.url).orEmpty()
                    }
                    feed to options
                }
            }.awaitAll()
        }
        val result = mutableListOf<LiveStream>()
        val seenUrls = mutableSetOf<String>()
        for ((feed, options) in resolved) {
            var alternate = 0
            for (option in options) {
                val url = option.url.trim()
                if (!LiveSecondaryCatalog.isSupportedPlayerUrl(url)) continue
                if (!seenUrls.add(url)) continue
                alternate += 1
                val label = if (alternate == 1) feed.label else "${feed.label} · $alternate"
                result += LiveStream(label = label, quality = "", url = url)
            }
        }
        return result
    }

    /**
     * Refreshes the football directory links: probes the live/upcoming match streams and
     * sports-channel streams, then puts the fastest healthy sources first. Dead links stay
     * at the end as a last-resort fallback so the player can still try them.
     */
    suspend fun optimizeSportsDirectory(
        matches: List<LiveDirectoryMatch>,
        channels: List<LiveDirectoryChannel>
    ): Pair<List<LiveDirectoryMatch>, List<LiveDirectoryChannel>> {
        val probeTargets = LinkedHashMap<String, LiveStream>()
        fun add(stream: LiveStream) {
            if (probeTargets.size >= MAX_SPORTS_PROBE_STREAMS) return
            if (!stream.playable) return
            probeTargets.putIfAbsent(stream.url, stream)
        }
        matches
            .filter { it.status != LiveMatchStatus.FINISHED }
            .sortedWith(
                compareBy<LiveDirectoryMatch> {
                    when (it.status) {
                        LiveMatchStatus.LIVE -> 0
                        LiveMatchStatus.UPCOMING -> 1
                        else -> 2
                    }
                }.thenBy { it.startMs }
            )
            .forEach { match ->
                match.providers.forEach { provider ->
                    provider.playableStreams.forEach(::add)
                }
            }
        liveSportChannels(channels).forEach { channel ->
            channel.providers.forEach { provider ->
                provider.playableStreams.forEach(::add)
            }
        }
        if (probeTargets.isEmpty()) return matches to channels
        val probes = try {
            probeStreams(probeTargets.values.toList(), limit = MAX_SPORTS_PROBE_STREAMS)
                .associateBy { it.url }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
        if (probes.isEmpty()) return matches to channels
        return withContext(Dispatchers.Default) {
            rankSportsDirectory(matches, channels, probes)
        }
    }

    /** Quick HEAD probe used only to pick the fastest healthy failover stream. */
    suspend fun probeStreams(
        streams: List<LiveStream>,
        limit: Int = MAX_PROBE_STREAMS
    ): List<LiveStreamProbe> = coroutineScope {
        streams
            .filter { it.playable }
            .distinctBy { it.url }
            .take(limit.coerceAtLeast(1))
            .map { stream ->
                async(Dispatchers.IO) {
                    val started = System.nanoTime()
                    val request = Request.Builder()
                        .url(stream.url)
                        .head()
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5")
                        .build()
                    val healthy = try {
                        probeClient.newCall(request).execute().use { response ->
                            response.isSuccessful || response.code == 405 || response.code in 300..399
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        false
                    }
                    LiveStreamProbe(
                        url = stream.url,
                        healthy = healthy,
                        elapsedMs = (System.nanoTime() - started) / 1_000_000L
                    )
                }
            }
            .awaitAll()
    }

    private fun httpGetText(url: String): String {
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://127.0.0.1", ignoreCase = true)) {
            throw LiveDirectoryException(l("O serviço não usa HTTPS.", "The service does not use HTTPS."))
        }
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw LiveDirectoryException(
                        l("O serviço respondeu HTTP ${response.code}.", "The service returned HTTP ${response.code}.")
                    )
                }
                return response.body?.string() ?: throw LiveDirectoryException(
                    l("Resposta vazia do serviço.", "Empty response from the service.")
                )
            }
        } catch (e: IOException) {
            throw LiveDirectoryException(l("Sem ligação ao serviço de canais.", "No connection to the channel service."))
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

    private fun errorMessage(e: Exception): String = when (e) {
        is LiveDirectoryException -> e.message ?: l("Erro no serviço de canais.", "Channel service error.")
        else -> l("Sem ligação ao serviço de canais.", "No connection to the channel service.")
    }

    companion object {
        private const val DEFAULT_BASE_URL = "https://api.reidoscanais.love"
        private const val USER_AGENT = "multiflix-tv/1.1"
        private const val CHANNELS_TTL_MS = 3L * 60L * 1000L
        private const val MATCHES_TTL_MS = 2L * 60L * 1000L
        private const val MAX_PROBE_STREAMS = 20
        private const val MAX_SPORTS_PROBE_STREAMS = 40
        private val matchDateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

        internal fun parseChannels(raw: String): List<LiveDirectoryChannel> {
            val envelope = JsonCodec.json.decodeFromString<DirectoryChannelsEnvelope>(raw)
            if (!envelope.success) {
                throw LiveDirectoryException(
                    envelope.error?.trim()?.takeIf { it.isNotEmpty() }
                        ?: l("O serviço de canais respondeu com erro.", "The channel service returned an error.")
                )
            }
            val rows = envelope.data ?: throw LiveDirectoryException(
                l("Resposta sem canais.", "Response without channels.")
            )
            return rows
                .filter { it.id.isNotBlank() && it.name.isNotBlank() }
                .distinctBy { it.id }
                .map { dto ->
                    val epg = dto.epg
                    LiveDirectoryChannel(
                        id = dto.id.trim(),
                        name = dto.name.trim(),
                        description = dto.description?.trim()?.takeIf { it.isNotEmpty() },
                        logoUrl = dto.logoUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) },
                        category = dto.category.trim(),
                        providers = listOfNotNull(
                            primaryProvider(
                                dto.embeds.mapIndexedNotNull { index, embed -> embed.toStream(index) }
                            )
                        ),
                        now = epg?.current.toProgramme(),
                        next = epg?.next.toProgramme()
                    )
                }
        }

        internal fun parseMatches(raw: String): List<LiveDirectoryMatch> {
            val envelope = JsonCodec.json.decodeFromString<DirectoryMatchesEnvelope>(raw)
            if (!envelope.success) {
                throw LiveDirectoryException(
                    envelope.error?.trim()?.takeIf { it.isNotEmpty() }
                        ?: l("O serviço de jogos respondeu com erro.", "The match service returned an error.")
                )
            }
            val rows = envelope.data ?: throw LiveDirectoryException(
                l("Resposta sem jogos.", "Response without matches.")
            )
            return sortMatches(
                rows
                    .filter { it.id.isNotBlank() && it.title.isNotBlank() }
                    .distinctBy { it.id }
                    .map { dto ->
                        LiveDirectoryMatch(
                            id = dto.id.trim(),
                            title = dto.title.trim(),
                            description = dto.description?.trim()?.takeIf { it.isNotEmpty() },
                            posterUrl = dto.poster?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) },
                            category = dto.category?.trim()?.takeIf { it.isNotEmpty() },
                            competition = dto.competition?.trim()?.takeIf { it.isNotEmpty() },
                            startMs = parseStartMs(dto.startTimestamp, dto.startTime),
                            status = parseStatus(dto.status),
                            popular = dto.popular,
                            providers = listOfNotNull(
                                primaryProvider(
                                    dto.embeds.mapIndexedNotNull { index, embed -> embed.toStream(index) }
                                )
                            )
                        )
                    }
            )
        }

        internal fun sortMatches(matches: List<LiveDirectoryMatch>): List<LiveDirectoryMatch> =
            matches.sortedWith(
                compareBy<LiveDirectoryMatch> { statusRank(it.status) }
                    .thenComparator { a, b ->
                        if (a.status == LiveMatchStatus.FINISHED) b.startMs.compareTo(a.startMs)
                        else a.startMs.compareTo(b.startMs)
                    }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )

        private fun statusRank(status: LiveMatchStatus): Int = when (status) {
            LiveMatchStatus.LIVE -> 0
            LiveMatchStatus.UPCOMING -> 1
            LiveMatchStatus.UNKNOWN -> 2
            LiveMatchStatus.FINISHED -> 3
        }

        private fun parseStatus(raw: String): LiveMatchStatus = when (raw.trim().lowercase(Locale.ROOT)) {
            "live" -> LiveMatchStatus.LIVE
            "upcoming" -> LiveMatchStatus.UPCOMING
            "finished" -> LiveMatchStatus.FINISHED
            else -> LiveMatchStatus.UNKNOWN
        }

        private fun parseStartMs(timestampSeconds: Long?, raw: String?): Long {
            timestampSeconds?.takeIf { it > 0 }?.let { return it * 1000L }
            val value = raw?.trim().orEmpty()
            if (value.isEmpty()) return 0L
            return runCatching {
                LocalDateTime.parse(value, matchDateFormat).toInstant(ZoneOffset.ofHours(-3)).toEpochMilli()
            }.getOrDefault(0L)
        }

        private fun primaryProvider(streams: List<LiveStream>): LiveProvider? {
            val playable = streams.filter { it.playable }
            if (playable.isEmpty()) return null
            return LiveProvider(
                key = LIVE_PROVIDER_PRIMARY,
                streams = playable
            )
        }

        private fun DirectoryEmbedDto.toStream(index: Int): LiveStream? {
            val url = embedUrl.trim()
            if (!url.startsWith("https://", ignoreCase = true)) return null
            return LiveStream(
                label = provider.trim().ifEmpty { "Stream ${index + 1}" },
                quality = quality.trim(),
                url = url
            )
        }

        private fun DirectoryEpgSlotDto?.toProgramme(): LiveGuideProgramme? {
            val slot = this ?: return null
            val title = slot.title.trim()
            val start = slot.startTime?.takeIf { it > 0 }?.times(1000L) ?: return null
            val stop = slot.endTime?.takeIf { it > start / 1000L }?.times(1000L) ?: return null
            if (title.isEmpty()) return null
            return LiveGuideProgramme(
                title = title,
                description = slot.description?.trim()?.takeIf { it.isNotEmpty() },
                startMs = start,
                stopMs = stop,
                formattedTime = slot.formattedTime?.trim()?.takeIf { it.isNotEmpty() },
                imageUrl = slot.image?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }
            )
        }
    }
}

class LiveDirectoryException(message: String) : Exception(message)

/** Orders streams inside a provider: healthy fastest first, unprobed next, dead last. */
internal fun rankLiveStreams(
    streams: List<LiveStream>,
    probes: Map<String, LiveStreamProbe>
): List<LiveStream> {
    if (probes.isEmpty()) return streams
    return streams.sortedWith(
        compareBy<LiveStream> { stream ->
            when (probes[stream.url]?.healthy) {
                true -> 0
                null -> 1
                false -> 2
            }
        }.thenBy { stream ->
            probes[stream.url]?.takeIf { it.healthy }?.elapsedMs ?: Long.MAX_VALUE
        }
    )
}

private data class RankedProvider(
    val provider: LiveProvider,
    val rank: Int,
    val bestElapsedMs: Long,
    val originalIndex: Int
)

/** Orders provider links: working ones first (fastest healthy link), unknown/lazy next, dead last. */
internal fun rankLiveProviders(
    providers: List<LiveProvider>,
    probes: Map<String, LiveStreamProbe>
): List<LiveProvider> {
    if (probes.isEmpty()) return providers
    return providers.mapIndexed { index, provider ->
        val streams = provider.streams
        val anyHealthy = streams.any { probes[it.url]?.healthy == true }
        val anyUnknown = provider.lazyFeeds.isNotEmpty() || streams.any { probes[it.url] == null }
        val bestMs = streams.mapNotNull { stream ->
            probes[stream.url]?.takeIf { it.healthy }?.elapsedMs
        }.minOrNull() ?: Long.MAX_VALUE
        RankedProvider(
            provider = provider.copy(streams = rankLiveStreams(streams, probes)),
            rank = when {
                anyHealthy -> 0
                anyUnknown -> 1
                else -> 2
            },
            bestElapsedMs = bestMs,
            originalIndex = index
        )
    }
        .sortedWith(
            compareBy<RankedProvider> { it.rank }
                .thenBy { it.bestElapsedMs }
                .thenBy { it.originalIndex }
        )
        .map { it.provider }
}

internal fun rankSportsDirectory(
    matches: List<LiveDirectoryMatch>,
    channels: List<LiveDirectoryChannel>,
    probes: Map<String, LiveStreamProbe>
): Pair<List<LiveDirectoryMatch>, List<LiveDirectoryChannel>> {
    val rankedMatches = matches.map { match ->
        match.copy(providers = rankLiveProviders(match.providers, probes))
    }
    val rankedChannels = channels.map { channel ->
        channel.copy(providers = rankLiveProviders(channel.providers, probes))
    }
    return rankedMatches to rankedChannels
}
