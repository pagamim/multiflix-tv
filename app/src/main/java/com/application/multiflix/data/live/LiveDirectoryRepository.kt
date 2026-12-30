package com.application.multiflix.data.live

import com.application.multiflix.data.source.JsonCodec
import com.application.multiflix.i18n.l
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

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
    private val baseUrl: String = DEFAULT_BASE_URL
) {
    private val channelsFile = File(dir, "directory_channels.json")
    private val matchesFile = File(dir, "directory_matches.json")
    private val mutex = Mutex()

    @Volatile
    private var channelsCache: List<LiveDirectoryChannel>? = null
    private var channelsCachedAt = 0L

    @Volatile
    private var matchesCache: List<LiveDirectoryMatch>? = null
    private var matchesCachedAt = 0L

    suspend fun channels(force: Boolean = false): LiveDirectoryResult<List<LiveDirectoryChannel>> =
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
                        embeds = dto.embeds.mapIndexedNotNull { index, embed -> embed.toModel(index) },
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
                            embeds = dto.embeds.mapIndexedNotNull { index, embed -> embed.toModel(index) }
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

        private fun DirectoryEmbedDto.toModel(index: Int): LiveEmbed? {
            val url = embedUrl.trim()
            if (!url.startsWith("https://", ignoreCase = true)) return null
            return LiveEmbed(
                provider = provider.trim().ifEmpty { "Servidor ${index + 1}" },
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
