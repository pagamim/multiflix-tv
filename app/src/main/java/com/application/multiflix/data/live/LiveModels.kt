package com.application.multiflix.data.live

import com.application.multiflix.i18n.l
import java.io.BufferedReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

enum class LiveSection {
    PORTUGAL,
    BRAZIL,
    SPORTS;

    val label: String
        get() = when (this) {
            PORTUGAL -> l("Canais de Portugal", "Channels from Portugal")
            BRAZIL -> l("Canais do Brasil", "Channels from Brazil")
            SPORTS -> l("Jogos de Futebol", "Football matches")
        }
}

enum class LiveGroup {
    PORTUGAL,
    RADIOS,
    BEACHCAM,
    OTHER;

    val label: String
        get() = when (this) {
            PORTUGAL -> "Portugal"
            RADIOS -> l("Rádios", "Radio")
            BEACHCAM -> "Beachcam"
            OTHER -> l("Outros", "Other")
        }
}

/** One entry of the public M3UPT playlist with the HTTP headers its stream needs. */
data class LiveChannel(
    val id: String,
    val name: String,
    val group: LiveGroup,
    val tvgId: String,
    val logoUrl: String?,
    val url: String,
    val userAgent: String?,
    val origin: String?,
    val referrer: String?,
    val drm: Boolean
) {
    val isDash: Boolean get() = url.substringBefore('?').lowercase(Locale.ROOT).contains(".mpd")
    val isHttps: Boolean get() = url.startsWith("https://", ignoreCase = true)
    val playable: Boolean get() = !drm && isHttps && url.isNotBlank()
    val blockedReason: String?
        get() = when {
            drm -> l("Canal protegido por DRM (ClearKey). Não é suportado pelo app.", "Channel protected by DRM (ClearKey). Not supported by the app.")
            url.isBlank() -> l("Canal sem endereço de vídeo.", "Channel with no video address.")
            !isHttps -> l("Endereço sem HTTPS. O app não aceita conexões sem TLS.", "Address without HTTPS. The app does not accept connections without TLS.")
            else -> null
        }

    val headers: Map<String, String>
        get() = buildMap {
            userAgent?.let { put("User-Agent", it) }
            origin?.let { put("Origin", it) }
            referrer?.let { put("Referer", it) }
        }
}

data class EpgProgramme(
    val channelId: String,
    val startMs: Long,
    val stopMs: Long,
    val title: String,
    val description: String?
)

data class NowNext(val now: EpgProgramme?, val next: EpgProgramme?)

/** A sports-channel programme with a football-related title (match, highlights, magazine). */
data class FootballEvent(
    val channel: LiveChannel,
    val programme: EpgProgramme
) {
    fun isLive(nowMs: Long): Boolean = programme.startMs <= nowMs && nowMs < programme.stopMs
}

internal object M3uParser {
    private val attrRegex = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")
    private val allowedGroups = mapOf(
        "tv" to LiveGroup.PORTUGAL,
        "rádios" to LiveGroup.RADIOS,
        "radios" to LiveGroup.RADIOS,
        "beachcam" to LiveGroup.BEACHCAM,
        "fallback" to LiveGroup.OTHER
    )

    /** Parses the TV, Rádios, Beachcam and Fallback groups; VOD, test and DRM-test groups are skipped. */
    fun parse(text: String): List<LiveChannel> {
        val out = ArrayList<LiveChannel>()
        var attrs: Map<String, String> = emptyMap()
        var name: String? = null
        var group: LiveGroup? = null
        var userAgent: String? = null
        var origin: String? = null
        var referrer: String? = null
        var drm = false
        var count = 0

        fun reset() {
            attrs = emptyMap()
            name = null
            group = null
            userAgent = null
            origin = null
            referrer = null
            drm = false
        }

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    reset()
                    val attrPart = line.substringAfter('#').substringBefore(',')
                    val map = attrRegex.findAll(attrPart).associate {
                        it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2]
                    }
                    attrs = map
                    name = line.substringAfterLast(',', "").trim().ifBlank { map["tvg-name"].orEmpty().trim() }
                    group = allowedGroups[map["group-title"].orEmpty().trim().lowercase(Locale.ROOT)]
                }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val body = line.substringAfter(':').trim()
                    val key = body.substringBefore('=', "").trim().lowercase(Locale.ROOT)
                    val value = body.substringAfter('=', "").trim().trim('"')
                    when (key) {
                        "http-user-agent" -> userAgent = value.ifBlank { null }
                        "http-origin" -> origin = value.ifBlank { null }
                        "http-referrer", "http-referer" -> referrer = value.ifBlank { null }
                    }
                }
                line.startsWith("#KODIPROP:", ignoreCase = true) -> {
                    val lower = line.lowercase(Locale.ROOT)
                    if (lower.contains("drm") || lower.contains("clearkey") || lower.contains("license")) drm = true
                }
                line.startsWith("#") -> Unit
                else -> {
                    val targetGroup = group
                    val targetName = name
                    if (targetGroup != null && !targetName.isNullOrBlank() &&
                        (line.startsWith("https://", ignoreCase = true) || line.startsWith("http://", ignoreCase = true))
                    ) {
                        count += 1
                        val tvgId = attrs["tvg-id"].orEmpty().trim()
                        val logo = attrs["tvg-logo"].orEmpty().trim().takeIf { it.startsWith("https://", ignoreCase = true) }
                        out += LiveChannel(
                            id = tvgId.ifBlank { "ch" } + "#" + count,
                            name = targetName,
                            group = targetGroup,
                            tvgId = tvgId,
                            logoUrl = logo,
                            url = line,
                            userAgent = userAgent,
                            origin = origin,
                            referrer = referrer,
                            drm = drm
                        )
                    }
                    reset()
                }
            }
        }
        return out
    }
}

private val brazilNameRegex = Regex("(?i)brasil|brazil|brazi")
private val sportsNameRegex = Regex(
    "(?i)\\b(sport|sports|esporte|esportes|desporto|futebol|football|bein|espn|dazn|eurosport|combate|premiere|sportv|eleven|fifa|nba|ufc|formula|motorvision|fuel|canal 11)\\b|real madrid tv|red bull tv"
)
private val footballTitleRegex = Regex(
    "(?i)futebol|football|futsal|liga|ligue 1|premier league|champions|europa league|benfica|porto|sporting|braga|sele[cç][aã]o|mundial|copa|derby|cl[aá]ssico|brasileir|\\bvs\\.?\\b|\\s+x\\s+"
)

internal fun isBrazilChannel(channel: LiveChannel): Boolean {
    if (channel.group != LiveGroup.PORTUGAL && channel.group != LiveGroup.OTHER) return false
    if (channel.tvgId.endsWith(".br", ignoreCase = true)) return true
    if (brazilNameRegex.containsMatchIn(channel.name)) return true
    val hosts = listOfNotNull(channel.origin, channel.referrer).mapNotNull { value ->
        runCatching { java.net.URI(value).host }.getOrNull()
    }
    return hosts.any { it.endsWith(".br", ignoreCase = true) || it.contains("brasil", ignoreCase = true) }
}

internal fun isSportsChannel(channel: LiveChannel): Boolean {
    if (channel.group != LiveGroup.PORTUGAL && channel.group != LiveGroup.OTHER) return false
    return sportsNameRegex.containsMatchIn(channel.name)
}

internal fun isFootballTitle(title: String): Boolean = footballTitleRegex.containsMatchIn(title)

/** All channels of a section; Brazil and sports lists drop repeated channel names. */
fun channelsForSection(channels: List<LiveChannel>, section: LiveSection): List<LiveChannel> = when (section) {
    LiveSection.PORTUGAL -> channels.filter { it.group == LiveGroup.PORTUGAL }
    LiveSection.BRAZIL -> channels.filter(::isBrazilChannel)
    LiveSection.SPORTS -> channels.filter(::isSportsChannel)
}.let { list ->
    if (section == LiveSection.PORTUGAL) list
    else list.distinctBy { it.name.lowercase(Locale.ROOT) }
}

fun channelsInGroup(channels: List<LiveChannel>, group: LiveGroup): List<LiveChannel> =
    channels.filter { it.group == group }

fun nowNext(channel: LiveChannel, epg: Map<String, List<EpgProgramme>>, nowMs: Long): NowNext {
    if (channel.tvgId.isBlank()) return NowNext(null, null)
    val list = epg[channel.tvgId] ?: return NowNext(null, null)
    var current: EpgProgramme? = null
    var next: EpgProgramme? = null
    for (programme in list) {
        if (programme.startMs <= nowMs && nowMs < programme.stopMs) {
            if (current == null || programme.startMs > current.startMs) current = programme
        } else if (programme.startMs > nowMs) {
            if (next == null || programme.startMs < next.startMs) next = programme
        }
    }
    return NowNext(current, next)
}

/**
 * Football programmes on the sports channels of the list, starting before [horizonMs] and
 * ending after [nowMs]. Live events come first, then the nearest upcoming ones.
 */
fun footballEvents(
    allChannels: List<LiveChannel>,
    epg: Map<String, List<EpgProgramme>>,
    nowMs: Long,
    horizonMs: Long = nowMs + 72L * 60L * 60L * 1000L,
    limit: Int = 80
): List<FootballEvent> {
    val sports = allChannels.filter(::isSportsChannel).distinctBy { it.name.lowercase(Locale.ROOT) }
    val events = ArrayList<FootballEvent>()
    for (channel in sports) {
        if (channel.tvgId.isBlank()) continue
        val programmes = epg[channel.tvgId] ?: continue
        for (programme in programmes) {
            if (programme.stopMs <= nowMs || programme.startMs > horizonMs) continue
            if (!isFootballTitle(programme.title)) continue
            events += FootballEvent(channel, programme)
        }
    }
    return events
        .sortedWith(compareBy<FootballEvent> { if (it.isLive(nowMs)) 0 else 1 }.thenBy { it.programme.startMs })
        .take(limit)
}

internal object EpgParser {
    private val dateTimeFormat = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    private val compactFormat = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    private val programmeRegex = Regex("""<programme\b([^>]*)>(.*?)</programme>""", RegexOption.DOT_MATCHES_ALL)
    private val channelRegex = Regex("""(?:^|\s)channel="([^"]*)"""")
    private val startRegex = Regex("""(?:^|\s)start="([^"]*)"""")
    private val stopRegex = Regex("""(?:^|\s)stop="([^"]*)"""")
    private val titleRegex = Regex("""<title[^>]*>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
    private val descRegex = Regex("""<desc[^>]*>(.*?)</desc>""", RegexOption.DOT_MATCHES_ALL)
    private val tagRegex = Regex("""<[^>]+>""")
    private val hexEntityRegex = Regex("""&#x([0-9a-fA-F]+);""")
    private val decEntityRegex = Regex("""&#(\d+);""")
    private val spacesRegex = Regex("""\s+""")

    /**
     * Streaming XMLTV parser: reads line by line and keeps only programmes of [keepChannelIds]
     * inside the window [windowStartMs, windowEndMs]. Handles one-line and multi-line entries.
     */
    fun parse(
        reader: BufferedReader,
        keepChannelIds: Set<String>,
        windowStartMs: Long,
        windowEndMs: Long
    ): List<EpgProgramme> {
        val out = ArrayList<EpgProgramme>(4096)
        var buffer: StringBuilder? = null
        while (true) {
            val line = reader.readLine() ?: break
            if (buffer == null) {
                if (!line.contains("<programme")) continue
                if (line.contains("</programme>")) {
                    addChunk(line, keepChannelIds, windowStartMs, windowEndMs, out)
                } else {
                    buffer = StringBuilder(line)
                }
            } else {
                buffer.append(' ').append(line)
                if (line.contains("</programme>")) {
                    addChunk(buffer.toString(), keepChannelIds, windowStartMs, windowEndMs, out)
                    buffer = null
                }
            }
        }
        return out
    }

    private fun addChunk(
        chunk: String,
        keepChannelIds: Set<String>,
        windowStartMs: Long,
        windowEndMs: Long,
        out: MutableList<EpgProgramme>
    ) {
        val match = programmeRegex.find(chunk) ?: return
        val attrs = match.groupValues[1]
        val channelId = channelRegex.find(attrs)?.groupValues?.get(1)?.let(::decodeXml)?.trim().orEmpty()
        if (channelId.isEmpty() || channelId !in keepChannelIds) return
        val start = parseTimestamp(startRegex.find(attrs)?.groupValues?.get(1)) ?: return
        val stop = parseTimestamp(stopRegex.find(attrs)?.groupValues?.get(1)) ?: return
        if (stop <= start || stop < windowStartMs || start > windowEndMs) return
        val body = match.groupValues[2]
        val title = cleanText(titleRegex.find(body)?.groupValues?.get(1).orEmpty())
        if (title.isEmpty()) return
        val description = cleanText(descRegex.find(body)?.groupValues?.get(1).orEmpty()).takeIf { it.isNotEmpty() }
        out += EpgProgramme(
            channelId = channelId,
            startMs = start,
            stopMs = stop,
            title = title,
            description = description
        )
    }

    internal fun parseTimestamp(raw: String?): Long? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        return runCatching {
            if (value.length <= 14) {
                synchronized(compactFormat) { compactFormat.parse(value)?.time }
            } else {
                synchronized(dateTimeFormat) { dateTimeFormat.parse(value)?.time }
            }
        }.getOrNull()
    }

    private fun cleanText(raw: String): String {
        if (raw.isEmpty()) return ""
        val withoutTags = tagRegex.replace(raw, " ")
        return spacesRegex.replace(decodeXml(withoutTags), " ").trim()
    }

    internal fun decodeXml(raw: String): String {
        var text = raw
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
        text = hexEntityRegex.replace(text) { match ->
            val code = match.groupValues[1].toIntOrNull(16)
            if (code != null && code in 0..0x10FFFF && code !in 0xD800..0xDFFF) String(Character.toChars(code)) else match.value
        }
        text = decEntityRegex.replace(text) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 0..0x10FFFF && code !in 0xD800..0xDFFF) String(Character.toChars(code)) else match.value
        }
        return text.replace("&amp;", "&")
    }
}
