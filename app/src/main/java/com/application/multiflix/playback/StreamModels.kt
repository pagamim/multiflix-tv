package com.application.multiflix.playback

import com.application.multiflix.i18n.l
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.util.Locale

/** One selectable channel of a language (for example "Canal 1" of the dubbed list). */
@Serializable
data class StreamChannel(
    val id: String,
    val label: String
)

/** A language tab of the source player ("Dublado", "Legendado") with its channels. */
@Serializable
data class StreamLanguage(
    val id: String,
    val label: String,
    val channels: List<StreamChannel> = emptyList()
)

enum class StreamKind { HLS, MP4, EMBED, UNKNOWN }

data class ResolvedStream(
    val url: String,
    val captionUrl: String?,
    val kind: StreamKind
)

sealed interface StreamOptionsState {
    data object Loading : StreamOptionsState
    data class Ready(val languages: List<StreamLanguage>) : StreamOptionsState
    data class Error(val message: String) : StreamOptionsState
}

sealed interface StreamResult {
    data class Success(val stream: ResolvedStream) : StreamResult
    data class Failure(val message: String) : StreamResult
}

/** State of the in-app fallback player for channels that the source returns as an embed page. */
sealed interface EmbedState {
    data object Idle : EmbedState
    data object Starting : EmbedState
    data object Ready : EmbedState
    data class Failed(val message: String) : EmbedState
}

/** Message posted by the injected helper script in the source player frame. */
@Serializable
internal data class PlayerFrameMessage(
    val type: String = "",
    val languages: List<StreamLanguage> = emptyList(),
    val error: String? = null,
    val id: String? = null,
    val url: String? = null,
    val caption: String? = null,
    val message: String? = null,
    /** Random id of the player frame instance that sent the message (the page can replace its frame). */
    val fid: String? = null
)

internal val playerJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

internal fun parseFrameMessage(raw: String): PlayerFrameMessage? =
    runCatching { playerJson.decodeFromString<PlayerFrameMessage>(raw) }.getOrNull()

/** A passive media event sent by the provider player frame: main video started or ended. */
internal data class EmbedMediaEvent(
    val playing: Boolean,
    val durationSeconds: Double
)

private const val MIN_EMBED_MEDIA_SECONDS = 90.0

/**
 * Validates {"pft":"media","state":"playing"|"ended","dur":<seconds>}. Ad clips, live streams
 * and malformed messages are ignored; the same threshold is used for start and end detection.
 */
internal fun parseEmbedMediaEvent(raw: String): EmbedMediaEvent? {
    val obj = runCatching { playerJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
    val kind = (obj["pft"] as? JsonPrimitive)?.contentOrNull
    if (kind != "media") return null
    val state = (obj["state"] as? JsonPrimitive)?.contentOrNull
    val playing = when (state) {
        "playing" -> true
        "ended" -> false
        else -> return null
    }
    val duration = (obj["dur"] as? JsonPrimitive)?.doubleOrNull ?: -1.0
    if (!duration.isFinite() || duration < MIN_EMBED_MEDIA_SECONDS) return null
    return EmbedMediaEvent(playing = playing, durationSeconds = duration)
}

/** Time, duration and play state of the provider's main video (for the native OSD and seeking). */
data class EmbedStatus(
    val positionSeconds: Double,
    val durationSeconds: Double,
    val paused: Boolean
)

/**
 * Validates {"pft":"media","state":"status","time":<s>,"dur":<s>,"paused":<bool>}.
 * Only the main video (duration >= 90 s) is accepted; ads and live streams are ignored.
 */
internal fun parseEmbedStatus(raw: String): EmbedStatus? {
    val obj = runCatching { playerJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
    val kind = (obj["pft"] as? JsonPrimitive)?.contentOrNull
    if (kind != "media") return null
    val state = (obj["state"] as? JsonPrimitive)?.contentOrNull
    if (state != "status") return null
    val time = (obj["time"] as? JsonPrimitive)?.doubleOrNull ?: -1.0
    val duration = (obj["dur"] as? JsonPrimitive)?.doubleOrNull ?: -1.0
    val paused = (obj["paused"] as? JsonPrimitive)?.booleanOrNull ?: return null
    if (!time.isFinite() || time < 0.0) return null
    if (!duration.isFinite() || duration < MIN_EMBED_MEDIA_SECONDS) return null
    return EmbedStatus(positionSeconds = time.coerceAtMost(duration), durationSeconds = duration, paused = paused)
}

internal const val SEEK_STEP_SECONDS = 10
internal const val SEEK_FINE_STEP_SECONDS = 1
internal const val SEEK_STACK_WINDOW_MS = 1_500L

/** Last D-pad seek run: direction (-1 or +1), number of clicks and time of the last click. */
internal data class SeekClickState(
    val direction: Int = 0,
    val count: Int = 0,
    val lastAtMs: Long = 0L
)

/** One subtitle/caption or audio track exposed by the provider's main HTML5 video. */
data class EmbedTrack(
    val index: Int,
    val label: String,
    val active: Boolean
)

/** Available caption and audio tracks reported by the provider player (empty = not exposed). */
data class EmbedTracks(
    val text: List<EmbedTrack> = emptyList(),
    val audio: List<EmbedTrack> = emptyList()
)

/** A working option in the Teclas options row. Only tracks the provider really exposes are listed. */
internal enum class EmbedExtraAction { TEXT, AUDIO }

internal fun embedExtraActions(tracks: EmbedTracks): List<EmbedExtraAction> = buildList {
    if (tracks.text.isNotEmpty()) add(EmbedExtraAction.TEXT)
    if (tracks.audio.isNotEmpty()) add(EmbedExtraAction.AUDIO)
}

/** One row of the subtitle/audio picker popup. A negative track index means "off". */
data class TrackPickerOption(
    val label: String,
    val trackIndex: Int,
    val active: Boolean,
    val off: Boolean = false
)

/**
 * Rows of the popup selector: every real track reported by the provider. For subtitles the
 * last row is Off (track index -1), marked active when no subtitle track is showing.
 */
internal fun trackPickerOptions(
    action: EmbedExtraAction,
    tracks: EmbedTracks,
    offLabel: String
): List<TrackPickerOption> = when (action) {
    EmbedExtraAction.TEXT -> buildList {
        tracks.text.forEach { track ->
            add(TrackPickerOption(label = track.label, trackIndex = track.index, active = track.active))
        }
        add(
            TrackPickerOption(
                label = offLabel,
                trackIndex = -1,
                active = tracks.text.none { it.active },
                off = true
            )
        )
    }
    EmbedExtraAction.AUDIO -> tracks.audio.map { track ->
        TrackPickerOption(label = track.label, trackIndex = track.index, active = track.active)
    }
}

/**
 * Validates {"pft":"media","state":"tracks","text":[{index,label,active}],"audio":[...]}.
 * Returns null for any other message.
 */
internal fun parseEmbedTracks(raw: String): EmbedTracks? {
    val obj = runCatching { playerJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
    if ((obj["pft"] as? JsonPrimitive)?.contentOrNull != "media") return null
    if ((obj["state"] as? JsonPrimitive)?.contentOrNull != "tracks") return null
    fun list(name: String): List<EmbedTrack> {
        val array = obj[name] as? JsonArray ?: return emptyList()
        return array.mapIndexedNotNull { pos, element ->
            val item = element as? JsonObject ?: return@mapIndexedNotNull null
            val label = (item["label"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (label.isEmpty()) return@mapIndexedNotNull null
            val index = (item["index"] as? JsonPrimitive)?.intOrNull ?: pos
            val active = (item["active"] as? JsonPrimitive)?.booleanOrNull ?: false
            EmbedTrack(index = index, label = label, active = active)
        }
    }
    return EmbedTracks(text = list("text"), audio = list("audio"))
}

/**
 * YouTube-like stacked seek: each click adds another 10 s in the same direction. Two clicks in
 * the same direction inside [windowMs] give 20 s, three give 30 s, and so on. A direction change
 * or a pause longer than [windowMs] starts a new count. Returns the new state and the delta in
 * seconds (negative = back).
 */
internal fun nextSeekClick(
    state: SeekClickState,
    direction: Int,
    nowMs: Long,
    windowMs: Long = SEEK_STACK_WINDOW_MS
): Pair<SeekClickState, Int> {
    val dir = if (direction < 0) -1 else 1
    val sameRun = state.direction == dir && state.count > 0 && nowMs - state.lastAtMs in 0..windowMs
    val count = if (sameRun) state.count + 1 else 1
    return SeekClickState(direction = dir, count = count, lastAtMs = nowMs) to
        (dir * SEEK_STEP_SECONDS * count)
}

/** Validates {"mf":"media","playing":<bool>} from the live embed observer; null if unknown. */
internal fun parseLiveMediaPlaying(raw: String): Boolean? {
    val obj = runCatching { playerJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
    if ((obj["mf"] as? JsonPrimitive)?.contentOrNull != "media") return null
    return (obj["playing"] as? JsonPrimitive)?.booleanOrNull
}

private val USER_AGENT_VERSION_REGEX = Regex("""\s+Version/[0-9.]+""")
private val USER_AGENT_SPACES_REGEX = Regex("""\s{2,}""")

/**
 * Removes WebView/app markers (Android "wv" token, "Version/4.0", app suffix) so live embed
 * pages see a standard Chrome user agent, which lets Cloudflare Turnstile run normally.
 */
internal fun browserLikeUserAgent(raw: String): String =
    raw.replace("; wv", "")
        .replace(USER_AGENT_VERSION_REGEX, "")
        .replace("MultiFlixTV/1.0", "")
        .replace(USER_AGENT_SPACES_REGEX, " ")
        .trim()

/**
 * Automatic center taps are safe only on provider players that start from their own poster.
 * Providers that present Cloudflare Turnstile are never tapped automatically: the tap must
 * not interact with the challenge.
 */
internal fun allowsAutoStartTap(embedUrl: String): Boolean {
    val host = runCatching { java.net.URI(embedUrl).host }.getOrNull()?.lowercase().orEmpty()
    if (host.isBlank()) return false
    return !host.contains("streambetter") && !host.contains("cloudflare")
}

/** A provider player that shows no playback evidence for this long gets the warning card. */
internal const val EMBED_WATCHDOG_MS = 13_000L

/** Longer grace for providers with Cloudflare/Turnstile: the user needs time to solve it. */
internal const val EMBED_WATCHDOG_CHALLENGE_MS = 45_000L

internal fun embedWatchdogTimeoutMs(challenge: Boolean, protectedHost: Boolean): Long =
    if (challenge || protectedHost) EMBED_WATCHDOG_CHALLENGE_MS else EMBED_WATCHDOG_MS

/**
 * True when the provider player reported the main video playing or real progress (position > 0).
 * A status paused at 0:00 only means the player loaded its duration; the video never started.
 */
internal fun embedHasPlaybackEvidence(playing: Boolean, status: EmbedStatus?): Boolean =
    playing || (status != null && status.positionSeconds > 0.0)

/** Watchdog decision: the embed player is mounted but has no playback evidence yet. */
internal fun embedWatchdogDue(
    ready: Boolean,
    hasEvidence: Boolean,
    elapsedMs: Long,
    dismissed: Boolean,
    timeoutMs: Long = EMBED_WATCHDOG_MS
): Boolean = ready && !hasEvidence && !dismissed && elapsedMs >= timeoutMs

/**
 * Read-only Cloudflare challenge detection from the request URL (host and path only; the
 * request itself is never changed or blocked), used to explain why a provider stayed black.
 */
internal fun isCloudflareChallengeUrl(host: String?, path: String?): Boolean {
    val h = host?.trim()?.lowercase()?.trimEnd('.') ?: ""
    if (h == "challenges.cloudflare.com" || h.endsWith(".challenges.cloudflare.com")) return true
    if (h == "challenge-platform.com" || h.endsWith(".challenge-platform.com")) return true
    val p = path?.lowercase().orEmpty()
    return p.contains("/cdn-cgi/challenge-platform")
}

/** Mirrors the source player's own player detection: HLS, progressive MP4, or an external embed. */
fun streamKindOf(url: String): StreamKind {
    val lower = url.lowercase(Locale.ROOT)
    return when {
        lower.contains(".m3u8") || lower.contains("/hls/") -> StreamKind.HLS
        lower.contains(".mp4") -> StreamKind.MP4
        lower.startsWith("https://") || lower.startsWith("http://") -> StreamKind.EMBED
        else -> StreamKind.UNKNOWN
    }
}

fun isSubbedLanguage(language: StreamLanguage): Boolean =
    language.id == "2" || language.label.contains("legend", ignoreCase = true)

/**
 * Turns a "stream" message into a playable result. The app only accepts HTTPS addresses; HLS
 * and MP4 use the native player, while an embed page uses the in-app source player surface.
 */
internal fun resolvedStreamFrom(message: PlayerFrameMessage): StreamResult {
    val url = message.url?.trim().orEmpty()
    if (!url.startsWith("https://", ignoreCase = true)) {
        return StreamResult.Failure(l("A fonte retornou um endereço de vídeo sem HTTPS. O player nativo só aceita HTTPS.", "The source returned a video address without HTTPS. The native player only accepts HTTPS."))
    }
    val kind = streamKindOf(url)
    if (kind == StreamKind.UNKNOWN) {
        return StreamResult.Failure(l("A fonte retornou um endereço de vídeo inválido.", "The source returned an invalid video address."))
    }
    val caption = message.caption?.trim().orEmpty().takeIf { it.startsWith("https://", ignoreCase = true) }
    return StreamResult.Success(ResolvedStream(url = url, captionUrl = caption, kind = kind))
}

fun formatClock(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}
