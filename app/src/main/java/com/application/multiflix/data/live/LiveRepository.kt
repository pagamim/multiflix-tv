package com.application.multiflix.data.live

import com.application.multiflix.i18n.l
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * Public IPTV data from M3UPT (https://m3upt.com), a public playlist of official streams.
 * The M3U list and the XMLTV guide are cached in the app files directory.
 */
class LiveRepository(
    context: Context,
    private val httpClient: OkHttpClient,
    @Suppress("unused") private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val dir = File(context.filesDir, "live")
    private val channelsFile = File(dir, "channels.m3u")
    private val epgFile = File(dir, "epg.tsv")
    private val mutex = Mutex()

    @Volatile
    private var channelsCache: List<LiveChannel>? = null

    @Volatile
    private var epgCache: Map<String, List<EpgProgramme>>? = null

    private val _lastUpdatedAtMs = MutableStateFlow(0L)
    val lastUpdatedAtMs: StateFlow<Long> = _lastUpdatedAtMs.asStateFlow()

    suspend fun channels(force: Boolean = false): List<LiveChannel> = withContext(Dispatchers.IO) {
        mutex.withLock {
            channelsCache?.takeIf { !force }?.let { return@withLock it }
            val now = clock()
            val fromDisk = if (!force && channelsFile.exists() && now - channelsFile.lastModified() < CHANNELS_TTL_MS) {
                runCatching { M3uParser.parse(channelsFile.readText(Charsets.UTF_8)) }
                    .getOrNull()
                    ?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
            val list = fromDisk ?: run {
                val text = httpGetText(M3U_URL)
                val parsed = M3uParser.parse(text)
                if (parsed.isEmpty()) error(l("A lista de canais veio vazia.", "The channel list is empty."))
                dir.mkdirs()
                channelsFile.writeText(text, Charsets.UTF_8)
                channelsFile.setLastModified(now)
                parsed
            }
            channelsCache = list
            _lastUpdatedAtMs.value = now
            list
        }
    }

    suspend fun epg(channels: List<LiveChannel>, force: Boolean = false): Map<String, List<EpgProgramme>> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                epgCache?.takeIf { !force }?.let { return@withLock it }
                val now = clock()
                val ids = channels.map { it.tvgId }.filter { it.isNotBlank() }.toSet()
                if (ids.isEmpty()) return@withLock emptyMap()
                val fromDisk = if (!force && epgFile.exists() && now - epgFile.lastModified() < EPG_TTL_MS) {
                    runCatching { readEpgFile(epgFile) }.getOrNull()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
                val programmes = fromDisk ?: run {
                    fetchEpg(ids, now)
                }
                val grouped = programmes
                    .filter { it.channelId in ids }
                    .groupBy { it.channelId }
                    .mapValues { (_, list) -> list.sortedBy { it.startMs } }
                epgCache = grouped
                grouped
            }
        }

    private suspend fun fetchEpg(ids: Set<String>, now: Long): List<EpgProgramme> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(EPG_URL)
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("EPG HTTP ${response.code}")
            val body = response.body ?: error(l("EPG vazio", "Empty EPG"))
            val stream = body.byteStream()
            val buffered = java.io.BufferedInputStream(stream, 8192)
            buffered.mark(2)
            val first = buffered.read()
            val second = buffered.read()
            buffered.reset()
            val readerInput = if (first == 0x1f && second == 0x8b) GZIPInputStream(buffered) else buffered
            val programmes = readerInput.bufferedReader(Charsets.UTF_8).use { reader ->
                EpgParser.parse(reader, ids, now - EPG_PAST_MS, now + EPG_FUTURE_MS)
            }
            if (programmes.isEmpty()) return@withContext emptyList()
            dir.mkdirs()
            val tmp = File(dir, "epg.tsv.part")
            tmp.bufferedWriter(Charsets.UTF_8).use { writer ->
                programmes.forEach { writer.appendLine(it.toTsv()) }
            }
            if (epgFile.exists()) epgFile.delete()
            if (tmp.renameTo(epgFile)) epgFile.setLastModified(now)
            programmes
        }
    }

    private fun readEpgFile(file: File): List<EpgProgramme> {
        val out = ArrayList<EpgProgramme>(4096)
        file.bufferedReader(Charsets.UTF_8).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) continue
                val parts = line.split('\t', limit = 5)
                if (parts.size < 4) continue
                val start = parts[1].toLongOrNull() ?: continue
                val stop = parts[2].toLongOrNull() ?: continue
                out += EpgProgramme(
                    channelId = parts[0],
                    startMs = start,
                    stopMs = stop,
                    title = parts[3],
                    description = parts.getOrNull(4)?.takeIf { it.isNotBlank() }
                )
            }
        }
        return out
    }

    private fun EpgProgramme.toTsv(): String =
        listOf(channelId, startMs.toString(), stopMs.toString(), title, description.orEmpty())
            .joinToString("\t") { value ->
                value.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
            }

    private fun httpGetText(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return response.body?.string() ?: error(l("Resposta vazia.", "Empty response."))
        }
    }

    companion object {
        const val M3U_URL = "https://m3upt.com/iptv"
        const val EPG_URL = "https://m3upt.com/epg"
        private const val USER_AGENT = "multiflix-tv/1.1"
        private const val CHANNELS_TTL_MS = 6L * 60L * 60L * 1000L
        private const val EPG_TTL_MS = 12L * 60L * 60L * 1000L
        private const val EPG_PAST_MS = 6L * 60L * 60L * 1000L
        private const val EPG_FUTURE_MS = 72L * 60L * 60L * 1000L
    }
}
