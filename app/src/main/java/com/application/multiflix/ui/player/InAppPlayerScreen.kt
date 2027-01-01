package com.application.multiflix.ui.player

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.application.multiflix.core.database.IntroSegmentEntity
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.application.multiflix.domain.model.PlaybackAction
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.playback.EmbedExtraAction
import com.application.multiflix.playback.EmbedState
import com.application.multiflix.playback.EmbedTracks
import com.application.multiflix.i18n.AppStrings
import com.application.multiflix.i18n.l
import com.application.multiflix.i18n.localizeTrackLabel
import com.application.multiflix.playback.EMBED_WATCHDOG_MS
import com.application.multiflix.playback.allowsAutoStartTap
import com.application.multiflix.playback.embedExtraActions
import com.application.multiflix.playback.embedHasPlaybackEvidence
import com.application.multiflix.playback.embedWatchdogDue
import com.application.multiflix.playback.embedWatchdogTimeoutMs
import com.application.multiflix.playback.ResolvedStream
import com.application.multiflix.playback.SEEK_STEP_SECONDS
import com.application.multiflix.playback.SeekClickState
import com.application.multiflix.playback.SourceStreamSession
import com.application.multiflix.playback.webViewVersionWarning
import com.application.multiflix.playback.StreamChannel
import com.application.multiflix.playback.StreamKind
import com.application.multiflix.playback.StreamLanguage
import com.application.multiflix.playback.StreamOptionsState
import com.application.multiflix.playback.StreamResult
import com.application.multiflix.playback.TrackPickerOption
import com.application.multiflix.playback.UpNextPlay
import com.application.multiflix.playback.formatClock
import com.application.multiflix.playback.nextSeekClick
import com.application.multiflix.playback.SEEK_OVERLAY_STEP_SECONDS
import com.application.multiflix.playback.clampSeekTargetMs
import com.application.multiflix.playback.seekAccelerationStageIndex
import com.application.multiflix.playback.seekAutoConfirmDue
import com.application.multiflix.playback.seekQuickNavTargetMs
import com.application.multiflix.playback.seekSpeedLevel
import com.application.multiflix.playback.seekTargetAfterStep
import com.application.multiflix.playback.seekTickStepSeconds
import com.application.multiflix.playback.keyboardHoldStepSeconds
import com.application.multiflix.playback.SEEK_AUTO_CONFIRM_MS
import com.application.multiflix.playback.SEEK_HOLD_START_DELAY_MS
import com.application.multiflix.playback.SEEK_TICK_MS
import com.application.multiflix.playback.trackPickerOptions
import com.application.multiflix.ui.LocalAppContainer
import com.application.multiflix.ui.components.AppButton
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.ButtonStyle
import com.application.multiflix.ui.components.FocusOnEnter
import com.application.multiflix.ui.components.WrapRow
import com.application.multiflix.ui.components.rememberHorizontalFocusWrap
import com.application.multiflix.ui.theme.MultiFlixColors
import com.application.multiflix.ui.theme.PillCorner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

private enum class PlayerOverlay { NONE, PICKER, SUBTITLES }

private data class ActivePlayback(
    val language: StreamLanguage,
    val channel: StreamChannel,
    val stream: ResolvedStream
)

private const val SEEK_STEP_MS = 10_000L
private const val CONTROLS_HIDE_MS = 5_000L
// Embed-player cursor: shown on key press, hidden right after the user stops pressing keys.
private const val CURSOR_HIDE_MS = 1_000L
// Embed-player fine cursor step (D-pad held) and long-press OK scrub (drag on the provider bar).
private const val FINE_STEP_DP = 8
private const val SCRUB_HOLD_MS = 500L
// Embed keyboard mode (default): OK play/pause; holding OK switches to cursor mode (advanced).
private const val KEYBOARD_CURSOR_HOLD_MS = 600L
// Keyboard seek hold: after the first click, holding LEFT/RIGHT seeks in 1-second steps.
private const val SEEK_HOLD_INITIAL_DELAY_MS = 450L
private const val SEEK_HOLD_INTERVAL_MS = 200L
private const val EMBED_OSD_HIDE_MS = 3_000L
private const val EXTRAS_HIDE_MS = 5_000L
// Autoplay: countdown shown at the end of a video before the next episode / suggestion starts.
private const val AUTOPLAY_SECONDS = 5
// Autoplay on embed channels: wait for the provider player, then tap its center when the
// passive media observer has not reported the main video playing (the poster waits for a click).
private const val EMBED_AUTO_START_DELAY_MS = 2_500L
private const val EMBED_AUTO_START_RETRY_MS = 4_000L
private const val EMBED_AUTO_START_TAP_MS = 70L
private const val EMBED_AUTO_START_TAPS = 2

/** Language, channel and subtitle choices of the finished video, reused by the next playback. */
private data class AutoPlayPrefs(
    val languageLabel: String?,
    val languageIndex: Int,
    val channelLabel: String?,
    val channelIndex: Int,
    val subtitlesEnabled: Boolean
)

/** Touch state of the virtual "finger" that the embed cursor sends to the provider player. */
private class EmbedTouchState {
    var downTime = 0L
    var down = false
}
private const val STREAM_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

/**
 * Native in-app player with a stream picker.
 *
 * Flow: "Assistir" opens this screen; the picker lists every language tab of the source player
 * (Dublado, Legendado) and the channels of each language.
 *
 * - Direct channels (HLS/MP4) play in Media3 ExoPlayer, full screen, with Compose controls:
 *   play/pause, -10s/+10s, Legendas and Canais e idiomas.
 * - Channels that the source serves only as an external player page open that player inside the
 *   app: the source's own player frame fills the screen (the rest of the source page is
 *   hidden and the source selector is driven automatically), with a native top bar, an
 *   on-screen remote cursor and Back returning to the native picker. No browser page is shown.
 *
 * There is no browser UI, address bar or site menus. The [SourceStreamSession] page is hidden
 * except for the source's own player frame on embed-only channels.
 */
@Composable
fun InAppPlayerScreen(
    action: PlaybackAction.OpenSourcePage,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val container = LocalAppContainer.current
    val webViewWarning = remember(AppStrings.language) { webViewVersionWarning(context) }
    // Current playback request; autoplay replaces it with the next episode / suggestion.
    var currentAction by remember { mutableStateOf(action) }
    val session = remember(currentAction.pageUri) { SourceStreamSession(context, currentAction.pageUri) }
    val optionsState by sessionState(session, session.options)
    val embedState by sessionState(session, session.embedState)
    val embedEndedTick by sessionState(session, session.embedEnded)
    val embedPlaying by sessionState(session, session.embedPlaying)
    val embedStatus by sessionState(session, session.embedStatus)
    val embedTracks by sessionState(session, session.embedTracks)
    val embedChallenge by sessionState(session, session.embedChallenge)
    val options = (optionsState as? StreamOptionsState.Ready)?.languages.orEmpty()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val stepPx = with(density) { 34.dp.toPx() }
    val fineStepPx = with(density) { FINE_STEP_DP.dp.toPx() }

    var activeLanguageId by remember { mutableStateOf<String?>(null) }
    var subtitlesEnabled by remember { mutableStateOf(true) }
    var playback by remember { mutableStateOf<ActivePlayback?>(null) }
    var resolvingLabel by remember { mutableStateOf<String?>(null) }
    var resolveError by remember { mutableStateOf<String?>(null) }
    var overlay by remember { mutableStateOf(PlayerOverlay.NONE) }
    var controlsVisible by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableStateOf(0) }
    var seekHint by remember { mutableStateOf<String?>(null) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var ended by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var playbackState by remember { mutableStateOf(Player.STATE_IDLE) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var embedBarVisible by remember { mutableStateOf(false) }
    var embedBarTick by remember { mutableStateOf(0) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var cursorX by remember { mutableStateOf(0f) }
    var cursorY by remember { mutableStateOf(0f) }
    var cursorReady by remember { mutableStateOf(false) }
    var cursorVisible by remember { mutableStateOf(false) }
    var cursorTick by remember { mutableStateOf(0) }
    var scrubMode by remember { mutableStateOf(false) }
    var okHeld by remember { mutableStateOf(false) }
    var okHoldTick by remember { mutableStateOf(0) }
    var embedKeyboardMode by remember { mutableStateOf(true) }
    var embedOsdVisible by remember { mutableStateOf(false) }
    var embedOsdTick by remember { mutableStateOf(0) }
    var embedSeekBadge by remember { mutableStateOf<String?>(null) }
    var embedSeekClick by remember { mutableStateOf(SeekClickState()) }
    var okKeyboardHeld by remember { mutableStateOf(false) }
    var okKeyboardTick by remember { mutableStateOf(0) }
    var seekHoldDir by remember { mutableStateOf(0) }
    var seekHoldTotal by remember { mutableStateOf(0) }
    var seekHoldTick by remember { mutableStateOf(0) }
    var embedExtrasOpen by remember { mutableStateOf(false) }
    var embedExtrasIndex by remember { mutableStateOf(0) }
    var embedExtrasTick by remember { mutableStateOf(0) }
    var embedTrackPicker by remember { mutableStateOf<EmbedExtraAction?>(null) }
    var embedTrackPickerIndex by remember { mutableStateOf(0) }
    var nativeHoldDir by remember { mutableStateOf(0) }
    var nativeHoldTick by remember { mutableStateOf(0) }
    var nativeHoldStartMs by remember { mutableStateOf(0L) }
    // Selectable seek timeline (premium seek overlay). When active it previews a selected
    // position; OK confirms, Back cancels, an idle preview auto-confirms after 6 s.
    var seekActive by remember { mutableStateOf(false) }
    var seekTargetMs by remember { mutableStateOf(0L) }
    var seekOriginalMs by remember { mutableStateOf(0L) }
    var seekDurationMs by remember { mutableStateOf(0L) }
    var seekWasPlaying by remember { mutableStateOf(false) }
    var seekDir by remember { mutableStateOf(0) }
    var seekTimelineTick by remember { mutableStateOf(0) }
    var seekHoldStartMs by remember { mutableStateOf(0L) }
    var seekStage by remember { mutableStateOf(0) }
    var seekQuickNav by remember { mutableStateOf(false) }
    var seekQuickNavIndex by remember { mutableStateOf(0) }
    var seekInputTick by remember { mutableStateOf(0) }
    var nativeTimelineFocused by remember { mutableStateOf(false) }
    var nextPlay by remember { mutableStateOf<UpNextPlay?>(null) }
    var resolvingNext by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf<Int?>(null) }
    var countdownCancelled by remember { mutableStateOf(false) }
    var pendingAutoPlay by remember { mutableStateOf<AutoPlayPrefs?>(null) }
    var startingNext by remember { mutableStateOf<String?>(null) }
    var autoStartEmbed by remember { mutableStateOf(false) }
    var embedWatchdogVisible by remember { mutableStateOf(false) }
    var embedWatchdogDismissed by remember { mutableStateOf(false) }
    var watchdogHasFocus by remember { mutableStateOf(false) }
    val touch = remember { EmbedTouchState() }

    val rootFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    val overlayFocus = remember { FocusRequester() }
    val watchdogFocus = remember { FocusRequester() }
    val skipFocus = remember { FocusRequester() }
    val controlsWrap = rememberHorizontalFocusWrap()
    val focusManager = LocalFocusManager.current

    val activeLanguage = options.firstOrNull { it.id == activeLanguageId } ?: options.firstOrNull()
    val isEmbed = playback?.stream?.kind == StreamKind.EMBED
    val nativeActive = playback != null && !isEmbed
    val embedActive = isEmbed && overlay == PlayerOverlay.NONE && embedState !is EmbedState.Failed && !ended
    val embedWatchdogShowing = embedWatchdogVisible && embedActive
    val embedRunning = embedActive && !embedWatchdogShowing
    // Latest values for the watchdog loop: status/progress updates must not reset its timer.
    val latestEmbedState by rememberUpdatedState(embedState)
    val latestEmbedRunning by rememberUpdatedState(embedRunning)
    val latestEmbedPlaying by rememberUpdatedState(embedPlaying)
    val latestEmbedStatus by rememberUpdatedState(embedStatus)
    val latestEmbedChallenge by rememberUpdatedState(embedChallenge)
    val latestAutoStartEmbed by rememberUpdatedState(autoStartEmbed)
    val latestWatchdogDismissed by rememberUpdatedState(embedWatchdogDismissed)
    val latestOverlay by rememberUpdatedState(overlay)
    val focusOnRoot = embedRunning ||
        (nativeActive && overlay == PlayerOverlay.NONE && !controlsVisible && mediaError == null && !ended)

    DisposableEffect(embedActive) {
        container.playerDpadKeyHandler = if (embedActive) {
            { nativeEvent -> view.dispatchKeyEvent(nativeEvent) }
        } else null
        onDispose { container.playerDpadKeyHandler = null }
    }

    // Skip Intro: automatic IntroDB segment cached per movie/episode content key.
    val introDao = remember(container) { container.database.introSegmentDao() }
    val introContentKey = remember(currentAction.itemId, currentAction.seasonNumber, currentAction.episodeNumber, currentAction.pageUri) {
        buildString {
            append(currentAction.itemId ?: currentAction.pageUri)
            val s = currentAction.seasonNumber
            val e = currentAction.episodeNumber
            if (s != null && e != null) append(":S${s}E${e}")
        }
    }
    var introSegment by remember { mutableStateOf<IntroSegmentEntity?>(null) }
    var introHint by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(introContentKey) {
        val cached = runCatching { introDao.get(introContentKey) }.getOrNull()
        introSegment = cached
        if (cached == null) {
            val fallbackUri = currentAction.itemId?.let { id ->
                runCatching { container.contentRepository.resolvePageUrl(id) }.getOrNull()
            }
            val auto = runCatching {
                container.introDbRepository.lookup(
                    pageUri = currentAction.pageUri,
                    fallbackPageUri = fallbackUri,
                    season = currentAction.seasonNumber,
                    episode = currentAction.episodeNumber,
                    isMovie = currentAction.mediaType != MediaType.SERIES && currentAction.seasonNumber == null
                )
            }.getOrNull()
            if (auto != null) {
                val entity = IntroSegmentEntity(
                    contentKey = introContentKey,
                    startSeconds = auto.startSeconds,
                    endSeconds = auto.endSeconds,
                    source = "introdb",
                    updatedAt = System.currentTimeMillis()
                )
                val stillMissing = runCatching { introDao.get(introContentKey) }.getOrNull() == null
                if (stillMissing) {
                    runCatching { introDao.upsert(entity) }
                    introSegment = entity
                }
            }
        }
    }
    LaunchedEffect(introHint) {
        if (introHint != null) {
            delay(4000)
            introHint = null
        }
    }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context, buildMediaSourceFactory()).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            setHandleAudioBecomingNoisy(true)
        }
    }

    val introPosSeconds: Double = when {
        isEmbed -> embedStatus?.positionSeconds ?: -1.0
        nativeActive -> if (durationMs > 0L) positionMs / 1000.0 else -1.0
        else -> -1.0
    }
    val introActive = introSegment?.let { seg ->
        seg.endSeconds > seg.startSeconds + 1.0 &&
            introPosSeconds >= seg.startSeconds &&
            introPosSeconds < seg.endSeconds - 0.5
    } == true && playback != null && !ended && overlay == PlayerOverlay.NONE && !seekActive

    fun skipIntroSegment() {
        val seg = introSegment ?: return
        if (seg.endSeconds <= seg.startSeconds) return
        if (isEmbed && embedRunning) {
            session.seekEmbedTo(seg.endSeconds, resume = true)
            embedSeekBadge = l("A saltar a abertura…", "Skipping intro…")
            embedOsdVisible = true
            embedOsdTick++
            embedBarVisible = true
            embedBarTick++
            embedExtrasOpen = false
            embedSeekClick = SeekClickState()
            seekHoldDir = 0
        } else if (nativeActive) {
            val target = (seg.endSeconds * 1000.0).toLong().coerceAtLeast(0L)
            exoPlayer.seekTo(target)
            positionMs = target
            controlsVisible = true
            interactionTick++
        }
        introHint = l("A saltar a abertura", "Skipping intro")
    }

    LaunchedEffect(introActive) {
        if (!introActive) return@LaunchedEffect
        if (isEmbed && embedRunning) {
            embedOsdVisible = true
            embedOsdTick++
            embedBarVisible = true
            embedBarTick++
        } else if (nativeActive) {
            controlsVisible = true
            interactionTick++
            delay(250)
            runCatching { skipFocus.requestFocus() }
        }
    }

    DisposableEffect(session) {
        onDispose { session.destroy() }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
                if (state == Player.STATE_ENDED) ended = true
            }

            override fun onPlayerError(error: PlaybackException) {
                mediaError = playerErrorText(error)
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    DisposableEffect(playback != null) {
        view.keepScreenOn = playback != null
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(playback != null, isEmbed) {
        session.container.visibility = if (nativeActive) View.INVISIBLE else View.VISIBLE
        session.setEmbedMode(isEmbed)
    }

    LaunchedEffect(isEmbed, embedState) {
        if (isEmbed && embedState is EmbedState.Ready) {
            session.showSourceStage()
        }
    }

    LaunchedEffect(embedBarVisible, embedBarTick, embedRunning, seekActive) {
        if (embedRunning && embedBarVisible && !seekActive) {
            delay(5_000)
            if (!seekActive) embedBarVisible = false
        }
    }

    LaunchedEffect(cursorVisible, cursorTick, embedRunning, scrubMode, okHeld) {
        // The cursor stays on screen while the finger is down (hold / scrub).
        if (embedRunning && cursorVisible && !scrubMode && !okHeld) {
            delay(CURSOR_HIDE_MS)
            cursorVisible = false
        }
    }

    LaunchedEffect(embedOsdVisible, embedOsdTick, embedRunning, embedExtrasOpen, seekHoldDir, embedTrackPicker, seekActive) {
        if (embedRunning && embedOsdVisible && !seekActive && !embedExtrasOpen && embedTrackPicker == null && seekHoldDir == 0) {
            delay(EMBED_OSD_HIDE_MS)
            embedOsdVisible = false
            embedSeekBadge = null
        }
    }

    // CC/audio options (and the track list inside them) close after 5 s without key input
    // and return to the plain player view.
    LaunchedEffect(embedExtrasOpen, embedTrackPicker, embedExtrasTick, embedRunning) {
        if (embedRunning && (embedExtrasOpen || embedTrackPicker != null)) {
            delay(EXTRAS_HIDE_MS)
            if (embedRunning && (embedExtrasOpen || embedTrackPicker != null)) {
                embedExtrasOpen = false
                embedExtrasIndex = 0
                embedTrackPicker = null
                embedTrackPickerIndex = 0
                embedOsdVisible = false
                embedSeekBadge = null
                embedBarVisible = false
            }
        }
    }

    // Keyboard mode: holding OK switches to the cursor mode (last-resort fallback).
    LaunchedEffect(okKeyboardTick, okKeyboardHeld, embedKeyboardMode, embedRunning) {
        if (okKeyboardTick == 0 || !okKeyboardHeld || !embedKeyboardMode || !embedRunning) return@LaunchedEffect
        delay(KEYBOARD_CURSOR_HOLD_MS)
        if (okKeyboardHeld && embedKeyboardMode && embedRunning) {
            okKeyboardHeld = false
            seekHoldDir = 0
            embedExtrasOpen = false
            embedKeyboardMode = false
            embedOsdVisible = false
            embedSeekBadge = null
            embedBarVisible = true
            embedBarTick++
            cursorVisible = true
            cursorTick++
            if (viewport.width > 0 && viewport.height > 0) {
                cursorX = viewport.width * 0.5f
                cursorY = viewport.height * 0.5f
                cursorReady = true
            }
        }
    }

    // Embed player: OK sends a finger down to the provider player. A quick release is a tap
    // (click on a button, or a direct click on the time bar). Holding OK for SCRUB_HOLD_MS
    // turns the hold into a scrub (drag): the D-pad moves the finger along the bar while the
    // provider shows the time, and the next OK lifts the finger (seek). Back cancels.
    LaunchedEffect(okHoldTick, embedRunning) {
        if (okHoldTick == 0 || !okHeld || scrubMode || !embedRunning) return@LaunchedEffect
        delay(SCRUB_HOLD_MS)
        if (okHeld && !scrubMode && embedRunning) {
            okHeld = false
            scrubMode = true
            cursorVisible = true
            cursorTick++
        }
    }

    LaunchedEffect(options) {
        if (options.isNotEmpty() && options.none { it.id == activeLanguageId }) {
            activeLanguageId = options.first().id
        }
    }

    LaunchedEffect(nativeActive) {
        if (!nativeActive) return@LaunchedEffect
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val d = exoPlayer.duration
            durationMs = if (d == C.TIME_UNSET || d < 0) 0L else d
            delay(500)
        }
    }

    LaunchedEffect(seekHint) {
        if (seekHint != null) {
            delay(1_200)
            seekHint = null
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, interactionTick, overlay, mediaError, ended, resolvingLabel, seekActive) {
        if (!controlsVisible || !isPlaying || seekActive || overlay != PlayerOverlay.NONE || mediaError != null || ended || resolvingLabel != null) {
            return@LaunchedEffect
        }
        delay(CONTROLS_HIDE_MS)
        controlsVisible = false
    }

    LaunchedEffect(nativeActive, controlsVisible, overlay, mediaError, ended) {
        val hidden = nativeActive && overlay == PlayerOverlay.NONE && mediaError == null && !ended && !controlsVisible
        if (hidden) {
            delay(120)
            runCatching { rootFocus.requestFocus() }
        }
    }

    LaunchedEffect(embedRunning) {
        if (embedRunning) {
            delay(140)
            runCatching { rootFocus.requestFocus() }
        }
    }

    // Provider pages can focus their own DOM player after load or on touches. Keep the helper
    // WebView out of focus while an embed stream is active and keep Compose root focused.
    LaunchedEffect(embedActive, embedWatchdogShowing) {
        if (!embedActive) return@LaunchedEffect
        while (true) {
            session.clearPageFocus()
            if (!embedWatchdogShowing) runCatching { rootFocus.requestFocus() }
            delay(500)
        }
    }

    LaunchedEffect(nativeActive, controlsVisible, overlay, mediaError, ended) {
        val shown = nativeActive && overlay == PlayerOverlay.NONE && mediaError == null && !ended && controlsVisible
        if (shown) {
            delay(100)
            runCatching { playPauseFocus.requestFocus() }
        }
    }

    LaunchedEffect(mediaError, embedState, isEmbed) {
        val wantFocus = mediaError != null || (isEmbed && embedState is EmbedState.Failed)
        if (!wantFocus) return@LaunchedEffect
        repeat(4) { attempt ->
            if (isEmbed) session.clearPageFocus()
            delay(if (attempt == 0) 160 else 200)
            runCatching { overlayFocus.requestFocus() }
        }
    }

    // Watchdog card: take real key focus, clear the helper WebView focus and retry until the
    // first card button is focused so the first D-pad press never goes to the wrong button.
    LaunchedEffect(embedWatchdogShowing) {
        if (!embedWatchdogShowing) {
            watchdogHasFocus = false
            return@LaunchedEffect
        }
        session.clearPageFocus()
        repeat(8) { attempt ->
            delay(if (attempt == 0) 140 else 220)
            val requested = runCatching { watchdogFocus.requestFocus() }
            if (requested.isFailure) {
                Log.d("PFTPlayer", "watchdog focus request failed: ${requested.exceptionOrNull()?.message}")
            }
            delay(60)
            if (!watchdogHasFocus) {
                runCatching { focusManager.moveFocus(FocusDirection.Right) }
                delay(60)
            }
            if (!watchdogHasFocus) {
                runCatching { focusManager.moveFocus(FocusDirection.Next) }
                delay(60)
            }
            Log.d("PFTPlayer", "watchdog focus attempt=$attempt ok=$watchdogHasFocus")
            if (watchdogHasFocus) return@LaunchedEffect
        }
    }

    val autoPlayCountdownVisible = ended && !countdownCancelled && countdown != null && nextPlay != null
    LaunchedEffect(ended, autoPlayCountdownVisible, resolvingNext, countdownCancelled) {
        if (ended && overlay == PlayerOverlay.NONE) {
            delay(160)
            runCatching { overlayFocus.requestFocus() }
        }
    }

    fun applyTextPreference(stream: ResolvedStream? = playback?.stream) {
        val enabled = stream?.captionUrl != null && subtitlesEnabled
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
            .setPreferredTextLanguage("pt")
            .setSelectUndeterminedTextLanguage(true)
            .build()
    }

    fun togglePlayPause() {
        exoPlayer.playWhenReady = !exoPlayer.playWhenReady
        interactionTick++
    }

    fun seekBy(deltaMs: Long) {
        if (playback == null) return
        val rawDuration = exoPlayer.duration
        val end = if (rawDuration != C.TIME_UNSET && rawDuration > 0) rawDuration else Long.MAX_VALUE
        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, end)
        exoPlayer.seekTo(target)
        positionMs = target
        seekHint = if (deltaMs < 0) "-${-deltaMs / 1000}s" else "+${deltaMs / 1000}s"
        interactionTick++
    }

    /**
     * Keyboard mode seek: one click adds 10 s; fast clicks in the same direction stack
     * (2 clicks = 20 s, 3 clicks = 30 s...). Keeping the key held after a click switches to
     * 1-second steps (see the hold effect below) and keeps the OSD preview visible until
     * the key is released.
     */
    fun embedStartSeek(direction: Int) {
        if (!embedRunning || !embedKeyboardMode) return
        val (next, delta) = nextSeekClick(embedSeekClick, direction, SystemClock.uptimeMillis())
        embedSeekClick = next
        val total = if (delta < 0) -delta else delta
        session.seekEmbed(direction * SEEK_STEP_SECONDS)
        seekHoldDir = direction
        seekHoldTotal = total
        seekHoldTick++
        embedSeekBadge = if (direction < 0) "−$total s" else "+$total s"
        embedOsdVisible = true
        embedOsdTick++
        embedBarVisible = true
        embedBarTick++
    }

    /** Opens the popup list of subtitle or audio tracks (plus Off for subtitles). */
    fun openTrackPicker(action: EmbedExtraAction) {
        val options = trackPickerOptions(action, embedTracks, l("Desligado", "Off"))
        if (options.isEmpty()) {
            session.requestEmbedTracks()
            return
        }
        seekHoldDir = 0
        embedExtrasOpen = false
        embedTrackPickerIndex = options.indexOfFirst { it.active }.coerceAtLeast(0)
        embedTrackPicker = action
        embedExtrasTick++
        embedOsdVisible = false
        embedSeekBadge = null
        embedBarVisible = true
        embedBarTick++
        session.requestEmbedTracks()
    }

    fun closeTrackPicker(backToOptions: Boolean) {
        embedTrackPicker = null
        embedTrackPickerIndex = 0
        if (backToOptions) {
            embedExtrasOpen = true
            embedExtrasTick++
            embedOsdVisible = true
            embedOsdTick++
            embedBarVisible = true
            embedBarTick++
        }
    }

    fun applyTrackPicker() {
        val action = embedTrackPicker ?: return
        val options = trackPickerOptions(action, embedTracks, l("Desligado", "Off"))
        if (options.isEmpty()) {
            closeTrackPicker(backToOptions = false)
            return
        }
        val option = options[embedTrackPickerIndex.coerceIn(0, options.lastIndex)]
        when (action) {
            EmbedExtraAction.TEXT -> session.setEmbedTextTrack(option.trackIndex)
            EmbedExtraAction.AUDIO -> session.setEmbedAudioTrack(option.trackIndex)
        }
        embedTrackPicker = null
        embedTrackPickerIndex = 0
        embedExtrasOpen = false
        embedOsdVisible = true
        embedOsdTick++
        embedBarVisible = true
        embedBarTick++
        embedSeekBadge = null
        session.requestEmbedTracks()
    }

    /** Leaves the selectable seek timeline without applying the preview. */
    fun resetSeekState() {
        seekActive = false
        seekQuickNav = false
        seekQuickNavIndex = 0
        seekDir = 0
        seekStage = 0
        seekTimelineTick++
        seekInputTick++
    }

    /**
     * Selects the timeline: remembers the original position and play state and opens the
     * preview overlay at the current position. Playback is never paused while previewing.
     */
    fun enterSeekMode() {
        if (seekActive) return
        if (isEmbed) {
            if (!embedRunning || embedState !is EmbedState.Ready) return
            val status = embedStatus ?: return
            val dur = (status.durationSeconds * 1000.0).toLong()
            if (dur <= 0L) return
            val pos = (status.positionSeconds * 1000.0).toLong().coerceIn(0L, dur)
            seekDurationMs = dur
            seekOriginalMs = pos
            seekTargetMs = clampSeekTargetMs(pos, dur)
            seekWasPlaying = !status.paused
            seekActive = true
            seekDir = 0
            seekStage = 0
            seekQuickNav = false
            seekQuickNavIndex = 0
            seekInputTick++
            seekTimelineTick++
            embedExtrasOpen = false
            embedTrackPicker = null
            embedTrackPickerIndex = 0
            embedSeekClick = SeekClickState()
            seekHoldDir = 0
            embedSeekBadge = null
            embedOsdVisible = false
            embedBarVisible = true
            embedBarTick++
        } else if (nativeActive) {
            if (durationMs <= 0L) return
            val pos = positionMs.coerceIn(0L, durationMs)
            seekDurationMs = durationMs
            seekOriginalMs = pos
            seekTargetMs = clampSeekTargetMs(pos, durationMs)
            seekWasPlaying = exoPlayer.playWhenReady || isPlaying
            seekActive = true
            seekDir = 0
            seekStage = 0
            seekQuickNav = false
            seekQuickNavIndex = 0
            seekInputTick++
            seekTimelineTick++
            interactionTick++
        }
    }

    /** One precision step inside the timeline (5 s) that also restarts the hold acceleration. */
    fun seekPreviewStep(direction: Int) {
        if (!seekActive) return
        val dir = if (direction < 0) -1 else 1
        seekDir = dir
        seekStage = 0
        seekTargetMs = seekTargetAfterStep(seekTargetMs, dir, SEEK_OVERLAY_STEP_SECONDS * 1000L, seekDurationMs)
        seekHoldStartMs = SystemClock.uptimeMillis()
        seekTimelineTick++
        seekInputTick++
    }

    fun seekStopHold() {
        if (seekDir != 0) {
            seekDir = 0
            seekStage = 0
            seekTimelineTick++
            seekInputTick++
        }
    }

    /** Applies the preview (OK / timeout) or cancels it (Back) without changing play state. */
    fun exitSeekMode(commit: Boolean) {
        if (!seekActive) return
        val target = seekTargetMs
        val wasPlaying = seekWasPlaying
        val changed = target != seekOriginalMs
        seekActive = false
        seekQuickNav = false
        seekQuickNavIndex = 0
        seekDir = 0
        seekStage = 0
        seekTimelineTick++
        seekInputTick++
        if (isEmbed) {
            if (commit && changed) {
                session.seekEmbedTo(target / 1000.0, resume = wasPlaying)
            }
            embedOsdVisible = false
            embedSeekBadge = null
            embedBarVisible = true
            embedBarTick++
            embedSeekClick = SeekClickState()
            seekHoldDir = 0
            session.requestEmbedStatus()
        } else {
            if (commit && changed) {
                exoPlayer.seekTo(target.coerceAtLeast(0L))
                positionMs = target
            }
            controlsVisible = false
            interactionTick++
        }
    }

    fun resetCursor() {
        if (viewport.width > 0 && viewport.height > 0) {
            cursorX = viewport.width * 0.5f
            cursorY = viewport.height * 0.5f
            cursorReady = true
        }
    }

    fun moveCursor(dx: Float, dy: Float) {
        val width = viewport.width.toFloat()
        val height = viewport.height.toFloat()
        if (width <= 0f || height <= 0f) return
        val margin = with(density) { 6.dp.toPx() }
        cursorX = (cursorX + dx).coerceIn(margin, width - margin)
        cursorY = (cursorY + dy).coerceIn(margin, height - margin)
    }

    fun sendTouch(action: Int, x: Float, y: Float, downTime: Long) {
        val ev = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
        session.webView.dispatchTouchEvent(ev)
        ev.recycle()
        // A touch on the provider page can give the WebView real Android focus again,
        // which would swallow the D-pad keys. Give focus back to the Compose player UI.
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            session.clearPageFocus()
            runCatching { rootFocus.requestFocus() }
        }
    }

    /** Taps the provider player center once, only on providers that allow an automatic tap. */
    fun tapEmbedCenter(reason: String) {
        val url = playback?.stream?.url ?: return
        if (!allowsAutoStartTap(url)) {
            Log.d("PFTPlayer", "center tap skipped reason=$reason: provider not tapped")
            embedSeekBadge = l("Segure OK: cursor", "Hold OK: cursor")
            embedOsdVisible = true
            embedOsdTick++
            embedBarVisible = true
            embedBarTick++
            return
        }
        if (viewport.width <= 0 || viewport.height <= 0 || touch.down || scrubMode) return
        val centerX = viewport.width * 0.5f
        val centerY = viewport.height * 0.5f
        Log.d("PFTPlayer", "center tap reason=$reason")
        val downTime = SystemClock.uptimeMillis()
        sendTouch(MotionEvent.ACTION_DOWN, centerX, centerY, downTime)
        scope.launch {
            delay(EMBED_AUTO_START_TAP_MS)
            runCatching { sendTouch(MotionEvent.ACTION_UP, centerX, centerY, downTime) }
        }
    }

    /** Finger down at the cursor (embed player). It stays down until [embedUp]. */
    fun embedDown(x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        touch.downTime = now
        touch.down = true
        sendTouch(MotionEvent.ACTION_DOWN, x, y, now)
    }

    /** Drags the finger that is down (scrub / hold-drag on the provider's time bar). */
    fun embedMove(x: Float, y: Float) {
        if (!touch.down) return
        sendTouch(MotionEvent.ACTION_MOVE, x, y, touch.downTime)
    }

    /** Lifts the finger: a tap (no move) or the end of a scrub (commits the seek). */
    fun embedUp(x: Float, y: Float) {
        if (!touch.down) return
        sendTouch(MotionEvent.ACTION_UP, x, y, touch.downTime)
        touch.down = false
    }

    /** Cancels the gesture (Back in scrub mode, channel change): the player drops the drag. */
    fun cancelEmbedTouch() {
        if (touch.down) {
            sendTouch(MotionEvent.ACTION_CANCEL, cursorX, cursorY, touch.downTime)
            touch.down = false
        }
        scrubMode = false
        okHeld = false
        okHoldTick++
        okKeyboardHeld = false
        okKeyboardTick++
    }

    /** Leaves cursor mode and returns to the default Teclas mode. Back calls this. */
    fun exitCursorToKeyboard() {
        cancelEmbedTouch()
        embedKeyboardMode = true
        embedExtrasOpen = false
        embedTrackPicker = null
        embedTrackPickerIndex = 0
        cursorVisible = false
        embedOsdVisible = true
        embedOsdTick++
        embedBarVisible = true
        embedBarTick++
        embedSeekBadge = null
        embedSeekClick = SeekClickState()
        seekHoldDir = 0
        session.requestEmbedStatus()
    }

    // Selectable timeline hold: after a short pause the preview accelerates through time
    // stages by how long the key is held (not by the number of key-repeat events).
    // Release stops the movement at once; direction changes restart the precision step.
    LaunchedEffect(seekTimelineTick, seekActive) {
        if (!seekActive || seekTimelineTick == 0) return@LaunchedEffect
        val dir = seekDir
        if (dir == 0) return@LaunchedEffect
        val start = seekHoldStartMs
        delay(SEEK_HOLD_START_DELAY_MS)
        while (seekActive && seekDir == dir) {
            val held = SystemClock.uptimeMillis() - start
            val stage = seekAccelerationStageIndex(held)
            seekStage = stage
            val step = seekTickStepSeconds(stage) * 1000L
            seekTargetMs = seekTargetAfterStep(seekTargetMs, dir, step, seekDurationMs)
            seekInputTick++
            delay(SEEK_TICK_MS)
        }
    }

    // Inactivity timeout: an ordinary timeline preview commits after 6 seconds without input.
    // It never commits while the quick-navigation area is open or a key is held.
    LaunchedEffect(seekActive, seekInputTick, seekQuickNav, seekDir) {
        if (!seekActive || seekQuickNav || seekDir != 0) return@LaunchedEffect
        val started = SystemClock.uptimeMillis()
        delay(SEEK_AUTO_CONFIRM_MS)
        if (seekAutoConfirmDue(SystemClock.uptimeMillis() - started, seekQuickNav, seekDir != 0)) {
            exitSeekMode(commit = seekTargetMs != seekOriginalMs)
        }
    }

    // Keyboard seek hold: after SEEK_HOLD_INITIAL_DELAY_MS with LEFT/RIGHT still down, the
    // seek starts in precise 1-second steps and accelerates as the key stays held, keeping
    // the OSD preview on screen until the key is released at the final position.
    LaunchedEffect(seekHoldDir, seekHoldTick, embedRunning, embedKeyboardMode) {
        val dir = seekHoldDir
        if (seekHoldTick == 0 || dir == 0 || !embedRunning || !embedKeyboardMode) return@LaunchedEffect
        val start = SystemClock.uptimeMillis()
        delay(SEEK_HOLD_INITIAL_DELAY_MS)
        while (true) {
            val step = keyboardHoldStepSeconds(SystemClock.uptimeMillis() - start)
            session.seekEmbed(dir * step)
            seekHoldTotal += step
            embedSeekBadge = if (dir < 0) "−${seekHoldTotal} s" else "+${seekHoldTotal} s"
            embedOsdVisible = true
            embedOsdTick++
            embedBarVisible = true
            embedBarTick++
            delay(SEEK_HOLD_INTERVAL_MS)
        }
    }

    // Native key hold: same timer-driven precision-then-acceleration steps as the embed
    // keyboard hold, independent of the remote's key-repeat stream.
    LaunchedEffect(nativeHoldDir, nativeHoldTick, nativeActive) {
        val dir = nativeHoldDir
        if (nativeHoldTick == 0 || dir == 0 || !nativeActive) return@LaunchedEffect
        val start = nativeHoldStartMs
        delay(SEEK_HOLD_INITIAL_DELAY_MS)
        while (true) {
            val step = keyboardHoldStepSeconds(SystemClock.uptimeMillis() - start)
            seekBy(dir * step * 1000L)
            delay(SEEK_HOLD_INTERVAL_MS)
        }
    }

    // Embed channels: the provider player mounts with its poster paused. After a channel is
    // chosen (or an autoplay transition), tap the center once or twice unless the passive media
    // observer reports the main video playing. Turnstile providers are never tapped automatically.
    LaunchedEffect(
        session, autoStartEmbed, embedState, embedRunning, embedPlaying,
        playback?.stream?.url, viewport.width, viewport.height
    ) {
        if (!autoStartEmbed) return@LaunchedEffect
        if (embedState is EmbedState.Failed) {
            autoStartEmbed = false
            return@LaunchedEffect
        }
        if (embedState !is EmbedState.Ready || !embedRunning) return@LaunchedEffect
        if (embedPlaying) {
            Log.d("PFTPlayer", "auto-start skipped: playing")
            autoStartEmbed = false
            return@LaunchedEffect
        }
        val url = playback?.stream?.url ?: return@LaunchedEffect
        if (!allowsAutoStartTap(url)) {
            Log.d("PFTPlayer", "auto-start skipped: provider not tapped")
            autoStartEmbed = false
            return@LaunchedEffect
        }
        if (viewport.width <= 0 || viewport.height <= 0) return@LaunchedEffect
        val centerX = viewport.width * 0.5f
        val centerY = viewport.height * 0.5f
        delay(EMBED_AUTO_START_DELAY_MS)
        for (attempt in 1..EMBED_AUTO_START_TAPS) {
            if (!autoStartEmbed || !embedRunning || embedPlaying) break
            if (touch.down || okHeld || scrubMode) break
            Log.d("PFTPlayer", "auto-start tap attempt=$attempt")
            val downTime = SystemClock.uptimeMillis()
            sendTouch(MotionEvent.ACTION_DOWN, centerX, centerY, downTime)
            try {
                delay(EMBED_AUTO_START_TAP_MS)
            } finally {
                runCatching { sendTouch(MotionEvent.ACTION_UP, centerX, centerY, downTime) }
            }
            if (attempt < EMBED_AUTO_START_TAPS && autoStartEmbed && embedRunning && !embedPlaying) {
                delay(EMBED_AUTO_START_RETRY_MS)
            }
        }
        if (!embedPlaying) autoStartEmbed = false
    }

    LaunchedEffect(isEmbed, embedState, playback?.channel?.id) {
        if (!isEmbed || embedState !is EmbedState.Ready) embedWatchdogVisible = false
    }

    // Dead / Cloudflare-blocked provider watchdog: the source page mounted the provider
    // player, but its main video reports no playback evidence. The timer runs from the
    // moment the page is ready and auto-start taps finished, and status updates never reset
    // it. Cloudflare/Turnstile or protected hosts get a longer grace so the user can solve
    // the challenge or the challenge can solve itself before the warning card appears.
    LaunchedEffect(
        session, playback?.stream?.url, playback?.channel?.id, isEmbed, embedWatchdogDismissed
    ) {
        if (!isEmbed) return@LaunchedEffect
        val streamUrl = playback?.stream?.url.orEmpty()
        var readySince: Long? = null
        while (true) {
            delay(400)
            if (latestWatchdogDismissed) return@LaunchedEffect
            if (latestEmbedState is EmbedState.Failed) return@LaunchedEffect
            if (latestOverlay != PlayerOverlay.NONE || !latestEmbedRunning) {
                readySince = null
                continue
            }
            if (latestEmbedState !is EmbedState.Ready || latestAutoStartEmbed) {
                readySince = null
                continue
            }
            if (embedHasPlaybackEvidence(latestEmbedPlaying, latestEmbedStatus)) return@LaunchedEffect
            val now = SystemClock.uptimeMillis()
            if (readySince == null) readySince = now
            val timeout = embedWatchdogTimeoutMs(
                challenge = latestEmbedChallenge,
                protectedHost = !allowsAutoStartTap(streamUrl)
            )
            if (embedWatchdogDue(
                    ready = true,
                    hasEvidence = false,
                    elapsedMs = now - readySince,
                    dismissed = latestWatchdogDismissed,
                    timeoutMs = timeout
                )
            ) {
                embedWatchdogVisible = true
                return@LaunchedEffect
            }
        }
    }

    fun startPlayback(
        language: StreamLanguage,
        channel: StreamChannel,
        stream: ResolvedStream,
        autoStart: Boolean = false
    ) {
        resetSeekState()
        startingNext = null
        pendingAutoPlay = null
        countdown = null
        nextPlay = null
        resolvingNext = false
        countdownCancelled = false
        activeLanguageId = language.id
        mediaError = null
        ended = false
        positionMs = 0L
        durationMs = 0L
        resolveError = null
        overlay = PlayerOverlay.NONE
        embedWatchdogVisible = false
        embedWatchdogDismissed = false
        autoStartEmbed = autoStart && stream.kind == StreamKind.EMBED
        if (stream.kind == StreamKind.EMBED) {
            cancelEmbedTouch()
            exoPlayer.stop()
            controlsVisible = false
            playback = ActivePlayback(language, channel, stream)
            embedKeyboardMode = true
            embedOsdVisible = false
            embedSeekBadge = null
            embedSeekClick = SeekClickState()
            seekHoldDir = 0
            embedExtrasOpen = false
            embedExtrasIndex = 0
            embedTrackPicker = null
            embedTrackPickerIndex = 0
            embedBarVisible = true
            embedBarTick++
            cursorVisible = false
            resetCursor()
            session.showSourceStage()
            session.startEmbed(channel.id)
        } else {
            session.stopEmbed()
            playback = ActivePlayback(language, channel, stream)
            exoPlayer.setMediaItem(stream.toMediaItem())
            applyTextPreference(stream)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            controlsVisible = true
            interactionTick++
        }
    }

    fun returnToPicker() {
        resetSeekState()
        cancelEmbedTouch()
        session.stopEmbed()
        overlay = PlayerOverlay.NONE
        controlsVisible = false
        resolveError = null
        embedBarVisible = false
        embedOsdVisible = false
        embedSeekBadge = null
        embedSeekClick = SeekClickState()
        seekHoldDir = 0
        embedExtrasOpen = false
        embedExtrasIndex = 0
        embedTrackPicker = null
        embedTrackPickerIndex = 0
        embedKeyboardMode = true
        okKeyboardHeld = false
        okKeyboardTick++
        cursorVisible = false
        autoStartEmbed = false
        embedWatchdogVisible = false
        embedWatchdogDismissed = false
        playback = null
    }

    fun replay() {
        val current = playback ?: return
        resetSeekState()
        mediaError = null
        ended = false
        overlay = PlayerOverlay.NONE
        countdown = null
        nextPlay = null
        resolvingNext = false
        countdownCancelled = false
        if (current.stream.kind == StreamKind.EMBED) {
            // Embed player: mount the provider player again on the same channel.
            startPlayback(current.language, current.channel, current.stream)
            return
        }
        exoPlayer.setMediaItem(current.stream.toMediaItem())
        applyTextPreference(current.stream)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        controlsVisible = true
        interactionTick++
    }

    fun chooseChannel(language: StreamLanguage, channel: StreamChannel, autoStart: Boolean = false) {
        if (resolvingLabel != null) return
        val current = playback
        if (overlay == PlayerOverlay.PICKER && current != null &&
            current.language.id == language.id && current.channel.id == channel.id &&
            mediaError == null && !ended
        ) {
            overlay = PlayerOverlay.NONE
            controlsVisible = true
            interactionTick++
            cursorVisible = true
            cursorTick++
            autoStartEmbed = false
            return
        }
        resolveError = null
        resolvingLabel = channel.label
        scope.launch {
            val result = session.getStream(channel.id)
            resolvingLabel = null
            when (result) {
                is StreamResult.Success -> startPlayback(language, channel, result.stream, autoStart)
                is StreamResult.Failure -> {
                    resolveError = result.message
                    pendingAutoPlay = null
                    startingNext = null
                    autoStartEmbed = false
                }
            }
        }
    }

    fun cancelCountdown() {
        countdownCancelled = true
        countdown = null
    }

    /** Starts the next episode / suggestion, keeping the language, channel and subtitle choices. */
    fun startUpNext(next: UpNextPlay) {
        val current = playback
        val prefs = if (current != null) {
            AutoPlayPrefs(
                languageLabel = current.language.label,
                languageIndex = options.indexOfFirst { it.id == current.language.id }.coerceAtLeast(0),
                channelLabel = current.channel.label,
                channelIndex = current.language.channels
                    .indexOfFirst { it.id == current.channel.id }
                    .coerceAtLeast(0),
                subtitlesEnabled = subtitlesEnabled
            )
        } else {
            AutoPlayPrefs(null, 0, null, 0, subtitlesEnabled)
        }
        resetSeekState()
        cancelEmbedTouch()
        exoPlayer.stop()
        countdown = null
        nextPlay = null
        resolvingNext = false
        countdownCancelled = false
        ended = false
        mediaError = null
        resolveError = null
        resolvingLabel = null
        playback = null
        overlay = PlayerOverlay.NONE
        controlsVisible = false
        cursorVisible = false
        embedBarVisible = false
        embedOsdVisible = false
        embedSeekBadge = null
        embedSeekClick = SeekClickState()
        seekHoldDir = 0
        embedExtrasOpen = false
        embedExtrasIndex = 0
        embedTrackPicker = null
        embedTrackPickerIndex = 0
        embedKeyboardMode = true
        okKeyboardHeld = false
        okKeyboardTick++
        autoStartEmbed = false
        embedWatchdogVisible = false
        embedWatchdogDismissed = false
        pendingAutoPlay = prefs
        startingNext = next.title
        currentAction = next.action
    }

    // End of video (ExoPlayer STATE_ENDED or embed player "ended" event): look up the next
    // episode or a "Mais assistidos" suggestion, then start the 5-second countdown.
    LaunchedEffect(ended) {
        if (!ended) return@LaunchedEffect
        countdown = null
        countdownCancelled = false
        if (nextPlay == null) {
            resolvingNext = true
            val resolved = try {
                container.upNextResolver.resolve(currentAction)
            } catch (e: CancellationException) {
                resolvingNext = false
                throw e
            } catch (_: Exception) {
                null
            }
            resolvingNext = false
            nextPlay = resolved
        }
        if (nextPlay != null && !countdownCancelled) countdown = AUTOPLAY_SECONDS
    }

    LaunchedEffect(countdown) {
        val value = countdown ?: return@LaunchedEffect
        if (value <= 0) {
            countdown = null
            nextPlay?.let { startUpNext(it) }
            return@LaunchedEffect
        }
        delay(1_000)
        if (countdown == value) countdown = value - 1
    }

    // Embed players: the passive media observer in the page reports the end of the video.
    LaunchedEffect(session, embedEndedTick) {
        if (embedEndedTick <= 0) return@LaunchedEffect
        val playing = playback ?: return@LaunchedEffect
        if (playing.stream.kind != StreamKind.EMBED || overlay != PlayerOverlay.NONE || ended) return@LaunchedEffect
        if (embedState !is EmbedState.Ready) return@LaunchedEffect
        cancelEmbedTouch()
        cursorVisible = false
        embedBarVisible = false
        autoStartEmbed = false
        ended = true
    }

    // Autoplay: when the options of the next title arrive, choose the same language and channel
    // that were playing (by label, then by position, then the first option).
    LaunchedEffect(optionsState, pendingAutoPlay) {
        if (pendingAutoPlay != null && optionsState is StreamOptionsState.Error) {
            pendingAutoPlay = null
            startingNext = null
        }
    }

    LaunchedEffect(options, pendingAutoPlay) {
        val prefs = pendingAutoPlay ?: return@LaunchedEffect
        if (options.isEmpty()) return@LaunchedEffect
        pendingAutoPlay = null
        val language = prefs.languageLabel
            ?.let { label -> options.firstOrNull { it.label.equals(label, ignoreCase = true) } }
            ?: options.getOrNull(prefs.languageIndex.coerceIn(0, options.lastIndex))
            ?: options.first()
        val channels = language.channels
        val channel = prefs.channelLabel
            ?.let { label -> channels.firstOrNull { it.label.equals(label, ignoreCase = true) } }
            ?: channels.getOrNull(prefs.channelIndex.coerceIn(0, channels.lastIndex))
            ?: channels.firstOrNull()
        activeLanguageId = language.id
        subtitlesEnabled = prefs.subtitlesEnabled
        if (channel == null) startingNext = null else chooseChannel(language, channel, autoStart = true)
    }

    BackHandler {
        if (seekActive) {
            if (seekQuickNav) {
                seekQuickNav = false
                seekInputTick++
            } else {
                exitSeekMode(commit = false)
            }
            return@BackHandler
        }
        if (isEmbed && autoStartEmbed) autoStartEmbed = false
        if (ended && overlay == PlayerOverlay.NONE && !countdownCancelled && countdown != null) {
            cancelCountdown()
            return@BackHandler
        }
        if (isEmbed && overlay == PlayerOverlay.NONE && !embedKeyboardMode) {
            // Back always leaves cursor mode and returns to the default Teclas mode.
            exitCursorToKeyboard()
            return@BackHandler
        }
        if (isEmbed && overlay == PlayerOverlay.NONE && embedTrackPicker != null) {
            closeTrackPicker(backToOptions = true)
            return@BackHandler
        }
        if (isEmbed && overlay == PlayerOverlay.NONE && embedExtrasOpen) {
            embedExtrasOpen = false
            embedOsdVisible = false
            embedSeekBadge = null
            return@BackHandler
        }
        if (isEmbed && overlay == PlayerOverlay.NONE && (scrubMode || okHeld || touch.down)) {
            // Back cancels an active scrub / finger-down instead of leaving the channel.
            cancelEmbedTouch()
            return@BackHandler
        }
        if (isEmbed && overlay == PlayerOverlay.NONE &&
            (embedOsdVisible || embedBarVisible || seekHoldDir != 0 || embedSeekBadge != null)
        ) {
            // Back hides the OSD / seek bar first and returns to normal playback.
            seekHoldDir = 0
            embedOsdVisible = false
            embedSeekBadge = null
            embedSeekClick = SeekClickState()
            embedBarVisible = false
            session.requestEmbedStatus()
            return@BackHandler
        }
        seekHoldDir = 0
        when {
            overlay != PlayerOverlay.NONE -> overlay = PlayerOverlay.NONE
            playback == null -> onClose()
            isEmbed -> returnToPicker()
            controlsVisible -> controlsVisible = false
            else -> onClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { size ->
                viewport = size
                if (!cursorReady && size.width > 0 && size.height > 0) {
                    cursorX = size.width * 0.5f
                    cursorY = size.height * 0.5f
                    cursorReady = true
                }
            }
            .focusRequester(rootFocus)
            .focusable(enabled = focusOnRoot)
            .onPreviewKeyEvent { event ->
                // Selectable seek timeline: while open it owns Left/Right (5 s per click, hold
                // to accelerate), Up (quick navigation: beginning/end), OK (confirm) and
                // Down (blocked); Back cancels through BackHandler.
                if (seekActive) {
                    if (event.type == KeyEventType.KeyUp) {
                        return@onPreviewKeyEvent when (event.key) {
                            Key.DirectionLeft, Key.DirectionRight -> {
                                if (!seekQuickNav) seekStopHold()
                                true
                            }
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter,
                            Key.DirectionUp, Key.DirectionDown -> true
                            else -> false
                        }
                    }
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val repeat = event.nativeKeyEvent.repeatCount > 0
                    if (seekQuickNav) {
                        return@onPreviewKeyEvent when (event.key) {
                            Key.DirectionLeft -> {
                                if (!repeat) {
                                    seekQuickNavIndex = 0
                                    seekInputTick++
                                }
                                true
                            }
                            Key.DirectionRight -> {
                                if (!repeat) {
                                    seekQuickNavIndex = 1
                                    seekInputTick++
                                }
                                true
                            }
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                if (!repeat) {
                                    seekTargetMs = seekQuickNavTargetMs(seekQuickNavIndex, seekDurationMs)
                                    seekQuickNav = false
                                    seekInputTick++
                                }
                                true
                            }
                            Key.DirectionUp, Key.DirectionDown -> {
                                if (!repeat) {
                                    seekQuickNav = false
                                    seekInputTick++
                                }
                                true
                            }
                            else -> false
                        }
                    }
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionLeft -> {
                            if (!repeat) seekPreviewStep(-1)
                            true
                        }
                        Key.DirectionRight -> {
                            if (!repeat) seekPreviewStep(1)
                            true
                        }
                        Key.DirectionUp -> {
                            if (!repeat) {
                                seekStopHold()
                                seekQuickNav = true
                                seekQuickNavIndex = 0
                                seekInputTick++
                            }
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (!repeat) exitSeekMode(commit = true)
                            true
                        }
                        Key.DirectionDown -> true
                        else -> false
                    }
                }
                val embedKey = embedRunning
                val nativeKey = playback != null && playback?.stream?.kind != StreamKind.EMBED &&
                    overlay == PlayerOverlay.NONE && !controlsVisible && mediaError == null && !ended
                if (!embedKey && !nativeKey) return@onPreviewKeyEvent false
                if (embedKey && autoStartEmbed) autoStartEmbed = false
                val okKey = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
                if (embedTrackPicker != null) {
                    // Back must reach BackHandler so it closes the list (returns to the options).
                    if (event.key == Key.Back) return@onPreviewKeyEvent false
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                    val repeat = event.nativeKeyEvent.repeatCount > 0
                    val options = trackPickerOptions(embedTrackPicker!!, embedTracks, l("Desligado", "Off"))
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionUp -> {
                            if (!repeat && options.isNotEmpty()) {
                                embedTrackPickerIndex = (embedTrackPickerIndex - 1 + options.size) % options.size
                                embedExtrasTick++
                            }
                            true
                        }
                        Key.DirectionDown -> {
                            if (!repeat && options.isNotEmpty()) {
                                embedTrackPickerIndex = (embedTrackPickerIndex + 1) % options.size
                                embedExtrasTick++
                            }
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (!repeat) applyTrackPicker()
                            true
                        }
                        else -> true
                    }
                }
                if (embedKey && embedKeyboardMode) {
                    // Keyboard mode (default): LEFT/RIGHT opens the fused timeline and moves the
                    // preview in 5 s steps (hold to accelerate) without pausing playback;
                    // OK confirms the preview; UP opens the timeline / quick navigation;
                    // DOWN = exposed CC/audio options; hold OK = cursor mode (advanced).
                    if (event.type == KeyEventType.KeyUp) {
                        if (okKey) {
                            if (embedExtrasOpen) return@onPreviewKeyEvent true
                            if (okKeyboardHeld) {
                                okKeyboardHeld = false
                                okKeyboardTick++
                                embedSeekClick = SeekClickState()
                                seekHoldDir = 0
                                if (embedStatus == null && !embedPlaying && embedState is EmbedState.Ready) {
                                    tapEmbedCenter("ok-no-media")
                                    embedSeekBadge = l("Iniciando o vídeo…", "Starting video…")
                                } else {
                                    session.toggleEmbed()
                                    embedSeekBadge = if (embedStatus?.paused == true) l("Reproduzir", "Play") else l("Pausar", "Pause")
                                }
                                embedOsdVisible = true
                                embedOsdTick++
                                embedBarVisible = true
                                embedBarTick++
                            }
                            return@onPreviewKeyEvent true
                        }
                        return@onPreviewKeyEvent when (event.key) {
                            Key.DirectionLeft, Key.DirectionRight -> {
                                seekHoldDir = 0
                                true
                            }
                            Key.DirectionUp, Key.DirectionDown -> true
                            else -> false
                        }
                    }
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                    val repeat = event.nativeKeyEvent.repeatCount > 0
                    if (okKeyboardHeld && !okKey) {
                        okKeyboardHeld = false
                        okKeyboardTick++
                    }
                    if (embedExtrasOpen) {
                        val baseActions = embedExtraActions(embedTracks)
                        val skipOffset = if (introActive) 1 else 0
                        val total = skipOffset + baseActions.size
                        return@onPreviewKeyEvent when (event.key) {
                            Key.DirectionLeft -> {
                                if (!repeat && total > 0) {
                                    embedExtrasIndex = (embedExtrasIndex - 1 + total) % total
                                    embedExtrasTick++
                                    embedOsdTick++
                                }
                                true
                            }
                            Key.DirectionRight -> {
                                if (!repeat && total > 0) {
                                    embedExtrasIndex = (embedExtrasIndex + 1) % total
                                    embedExtrasTick++
                                    embedOsdTick++
                                }
                                true
                            }
                            Key.DirectionUp, Key.DirectionDown -> {
                                if (!repeat) {
                                    embedExtrasOpen = false
                                    embedOsdVisible = true
                                    embedOsdTick++
                                    embedSeekBadge = null
                                }
                                true
                            }
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                if (!repeat) {
                                    val index = embedExtrasIndex.coerceIn(0, (total - 1).coerceAtLeast(0))
                                    when {
                                        introActive && index == 0 -> {
                                            embedExtrasOpen = false
                                            skipIntroSegment()
                                        }
                                        else -> {
                                            val action = baseActions.getOrNull(index - skipOffset)
                                            if (action != null) {
                                                openTrackPicker(action)
                                            } else {
                                                embedExtrasOpen = false
                                                embedOsdVisible = true
                                                embedOsdTick++
                                            }
                                        }
                                    }
                                }
                                true
                            }
                            else -> false
                        }
                    }
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionLeft, Key.DirectionRight -> {
                            if (!repeat) {
                                val dir = if (event.key == Key.DirectionLeft) -1 else 1
                                if (!seekActive) enterSeekMode()
                                if (seekActive) {
                                    seekPreviewStep(dir)
                                } else {
                                    // Timeline not ready yet (provider status still arriving):
                                    // ask for it and show feedback instead of doing nothing.
                                    session.requestEmbedStatus()
                                    embedOsdVisible = true
                                    embedOsdTick++
                                    embedBarVisible = true
                                    embedBarTick++
                                    embedSeekBadge = l("Preparando a linha do tempo…", "Preparing timeline…")
                                }
                            }
                            true
                        }
                        Key.DirectionUp -> {
                            if (!repeat) {
                                if (embedStatus != null && embedRunning) {
                                    enterSeekMode()
                                } else {
                                    embedOsdVisible = true
                                    embedOsdTick++
                                    embedBarVisible = true
                                    embedBarTick++
                                }
                            }
                            true
                        }
                        Key.DirectionDown -> {
                            if (!repeat) {
                                seekHoldDir = 0
                                embedExtrasOpen = true
                                embedExtrasIndex = 0
                                embedExtrasTick++
                                embedOsdVisible = true
                                embedOsdTick++
                                embedBarVisible = true
                                embedBarTick++
                                session.requestEmbedTracks()
                                session.requestEmbedStatus()
                            }
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (!repeat && !okKeyboardHeld) {
                                okKeyboardHeld = true
                                okKeyboardTick++
                            }
                            true
                        }
                        else -> false
                    }
                }
                if (embedKey && okKey && event.type == KeyEventType.KeyUp) {
                    // Short OK press = tap: the finger lifts when OK is released. In scrub mode
                    // the finger stays down (the next OK press lifts it and fixes the time).
                    if (!scrubMode && okHeld) {
                        embedUp(cursorX, cursorY)
                        okHeld = false
                        okHoldTick++
                    }
                    return@onPreviewKeyEvent true
                }
                if (event.type != KeyEventType.KeyDown) {
                    if (event.key == Key.DirectionLeft || event.key == Key.DirectionRight) {
                        nativeHoldDir = 0
                    }
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown,
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> true
                        else -> false
                    }
                }
                if (embedKey) {
                    val repeat = event.nativeKeyEvent.repeatCount > 0
                    val handled = when (event.key) {
                        Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown -> {
                            // Quick press: normal step. Held D-pad: small steps (fine aim on
                            // small controls and on the provider's time bar).
                            val step = if (repeat) fineStepPx else stepPx
                            when (event.key) {
                                Key.DirectionLeft -> moveCursor(-step, 0f)
                                Key.DirectionRight -> moveCursor(step, 0f)
                                Key.DirectionUp -> moveCursor(0f, -step)
                                else -> moveCursor(0f, step)
                            }
                            if (scrubMode || okHeld) {
                                // Finger is down: the move drags it along the bar.
                                embedMove(cursorX, cursorY)
                            }
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (!repeat) {
                                if (scrubMode) {
                                    // Scrub done: lift the finger on the chosen time (seek).
                                    embedUp(cursorX, cursorY)
                                    scrubMode = false
                                    okHoldTick++
                                } else if (!okHeld) {
                                    // Finger down; a quick release is a tap, a long hold
                                    // becomes a scrub (see the SCRUB_HOLD_MS effect).
                                    embedDown(cursorX, cursorY)
                                    okHeld = true
                                    okHoldTick++
                                }
                            }
                            true
                        }
                        else -> false
                    }
                    if (handled) {
                        embedBarVisible = true
                        embedBarTick++
                        cursorVisible = true
                        cursorTick++
                    }
                    handled
                } else {
                    val repeat = event.nativeKeyEvent.repeatCount > 0
                    when (event.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            controlsVisible = true
                            togglePlayPause()
                            true
                        }
                        Key.DirectionLeft, Key.DirectionRight -> {
                            val dir = if (event.key == Key.DirectionLeft) -1 else 1
                            if (!repeat) {
                                seekBy(dir * SEEK_STEP_MS)
                                nativeHoldDir = dir
                                nativeHoldStartMs = SystemClock.uptimeMillis()
                                nativeHoldTick++
                            }
                            true
                        }
                        Key.DirectionUp, Key.DirectionDown -> {
                            controlsVisible = true
                            true
                        }
                        else -> false
                    }
                }
            }
    ) {
        // Helper page: resolves the channel list and stream addresses in the source's own page
        // context. It stays behind the opaque app UI; for embed-only channels it shows the
        // source's own player frame full-screen (see SourceStreamSession).
        key(session) {
            AndroidView(
                factory = { session.container },
                modifier = Modifier.fillMaxSize()
            )
        }

        val current = playback
        if (current == null) {
            val opening = startingNext
            if (opening != null) {
                AutoNextStage(title = opening, backdropUrl = currentAction.backdropUrl)
            } else PickerStage(
                title = currentAction.title,
                backdropUrl = currentAction.backdropUrl,
                optionsState = optionsState,
                activeLanguage = activeLanguage,
                onLanguageSelected = { language ->
                    activeLanguageId = language.id
                    resolveError = null
                },
                resolvingLabel = resolvingLabel,
                errorMessage = resolveError,
                webViewWarning = webViewWarning,
                onChannelSelected = { language, channel -> chooseChannel(language, channel, autoStart = true) },
                onRetry = {
                    resolveError = null
                    resolvingLabel = null
                    session.retry()
                },
                onClose = onClose
            )
        } else if (isEmbed) {
            // Embed-only channel: the source's own player is mounted full-screen by the helper
            // (no browser page, no site menus). Native overlay, cursor and Back sit on top.
            when (val state = embedState) {
                is EmbedState.Failed -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xB305070C)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .padding(horizontal = 20.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MultiFlixColors.Surface)
                            .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(18.dp))
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AppText(
                            text = l("Não foi possível abrir este canal", "Could not open this channel"),
                            size = 20.sp,
                            weight = FontWeight.Black,
                            textAlign = TextAlign.Center
                        )
                        AppText(
                            text = state.message,
                            size = 13.sp,
                            color = MultiFlixColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp
                        )
                        if (webViewWarning != null) {
                            AppText(
                                text = webViewWarning,
                                size = 12.sp,
                                color = MultiFlixColors.Warning,
                                textAlign = TextAlign.Center,
                                lineHeight = 17.sp
                            )
                        }
                        WrapRow(
                            count = 3,
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) { wrap ->
                            AppButton(
                                text = l("Tentar de novo", "Try again"),
                                onClick = {
                                    autoStartEmbed = false
                                    session.showSourceStage()
                                    session.startEmbed(current.channel.id)
                                },
                                icon = Icons.Filled.Refresh,
                                style = ButtonStyle.PRIMARY,
                                focusRequester = wrap.requester(0, overlayFocus),
                                onFocusedChange = { wrap.onFocusedChange(0, it) }
                            )
                            AppButton(
                                text = l("Escolher outro canal", "Choose another channel"),
                                onClick = { returnToPicker() },
                                style = ButtonStyle.SECONDARY,
                                focusRequester = wrap.requester(1),
                                onFocusedChange = { wrap.onFocusedChange(1, it) }
                            )
                            AppButton(
                                text = l("Voltar", "Back"),
                                onClick = onClose,
                                style = ButtonStyle.SECONDARY,
                                focusRequester = wrap.requester(2),
                                onFocusedChange = { wrap.onFocusedChange(2, it) }
                            )
                        }
                    }
                }
                else -> {
                    if (state is EmbedState.Starting || state is EmbedState.Idle) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xCC05070C))
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = MultiFlixColors.Accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                AppText(
                                    text = l("Abrindo ${localizeTrackLabel(current.channel.label)}…", "Opening ${localizeTrackLabel(current.channel.label)}…"),
                                    size = 12.sp,
                                    weight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    if (embedBarVisible) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(listOf(Color(0xE6000000), Color(0x80000000), Color.Transparent))
                                )
                                .padding(start = 26.dp, end = 26.dp, top = 18.dp, bottom = 44.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = l("Voltar", "Back"),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                AppText(
                                    text = currentAction.title,
                                    size = 17.sp,
                                    weight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                                AppText(
                                    text = "${localizeTrackLabel(current.language.label)}  ·  ${localizeTrackLabel(current.channel.label)}  ·  ${l("player da fonte", "source player")}  ·  ${if (embedKeyboardMode) l("teclas", "keys") else l("cursor", "cursor")}",
                                    size = 12.sp,
                                    weight = FontWeight.Medium,
                                    color = Color(0xFFC7CEDB),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    if (embedKeyboardMode && embedRunning && (embedOsdVisible || seekActive)) {
                        val status = embedStatus
                        val durMs = if (seekActive) {
                            seekDurationMs
                        } else {
                            ((status?.durationSeconds ?: 0.0) * 1000).toLong()
                        }
                        val posMs = ((status?.positionSeconds ?: 0.0) * 1000).toLong()
                        val actualMs = if (seekActive) {
                            posMs.coerceIn(0L, seekDurationMs.coerceAtLeast(1L))
                        } else {
                            posMs.coerceIn(0L, durMs.coerceAtLeast(1L))
                        }
                        val baseActions = embedExtraActions(embedTracks)
                        val activeText = embedTracks.text.firstOrNull { it.active }?.label?.let { localizeTrackLabel(it) }
                        val activeAudio = embedTracks.audio.firstOrNull { it.active }?.label?.let { localizeTrackLabel(it) }
                        val extraLabels = buildList {
                            if (introActive) add(l("Pular abertura", "Skip intro"))
                            baseActions.forEach { action ->
                                add(
                                    when (action) {
                                        EmbedExtraAction.TEXT ->
                                            if (activeText != null) "CC: $activeText" else l("CC: desligado", "CC: off")
                                        EmbedExtraAction.AUDIO ->
                                            if (activeAudio != null) "${l("Áudio", "Audio")}: $activeAudio"
                                            else l("Áudio: padrão", "Audio: default")
                                    }
                                )
                            }
                        }
                        val liveHint = if (introActive) {
                            l(
                                "Cima: barra de tempo · Baixo: opções · Pular abertura: Baixo + OK",
                                "Up: timeline · Down: options · Skip intro: Down + OK"
                            )
                        } else {
                            l(
                                "Cima: barra de tempo · Baixo: opções · Segure OK: cursor",
                                "Up: timeline · Down: options · Hold OK: cursor"
                            )
                        }
                        EmbedTimelinePanel(
                            title = currentAction.title,
                            subtitle = "${localizeTrackLabel(current.language.label)} · ${localizeTrackLabel(current.channel.label)} · ${l("player da fonte", "source player")}",
                            badge = embedSeekBadge,
                            statusLabel = when {
                                status == null -> l("A carregar o vídeo…", "Loading video…")
                                status.paused -> l("Pausado", "Paused")
                                else -> l("A reproduzir", "Playing")
                            },
                            actualMs = actualMs,
                            selectedMs = if (seekActive) seekTargetMs else actualMs,
                            durationMs = if (seekActive) seekDurationMs else durMs,
                            previewing = seekActive,
                            holding = seekDir != 0,
                            stage = seekStage,
                            quickNavOpen = seekQuickNav,
                            quickNavIndex = seekQuickNavIndex,
                            hint = if (seekActive) seekPanelHint(seekQuickNav) else liveHint,
                            extrasOpen = embedExtrasOpen && !seekActive,
                            extraLabels = extraLabels,
                            extraIndex = embedExtrasIndex.coerceIn(0, (extraLabels.size - 1).coerceAtLeast(0)),
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                    embedTrackPicker?.let { pickerAction ->
                        val pickerOptions = trackPickerOptions(pickerAction, embedTracks, l("Desligado", "Off"))
                        EmbedTrackPicker(
                            action = pickerAction,
                            options = pickerOptions,
                            selectedIndex = embedTrackPickerIndex.coerceIn(0, (pickerOptions.size - 1).coerceAtLeast(0))
                        )
                    }
                    if (cursorReady && cursorVisible && embedRunning) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val x = cursorX
                            val y = cursorY
                            // Vertical guide line: helps line the pointer up with the provider's time bar.
                            drawLine(
                                color = if (scrubMode) Color(0xE6FFFFFF) else Color(0x55FFFFFF),
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = if (scrubMode) 2.dp.toPx() else 1.5.dp.toPx()
                            )
                            val pointer = Path().apply {
                                moveTo(x, y)
                                lineTo(x, y + 30.dp.toPx())
                                lineTo(x + 8.dp.toPx(), y + 22.5f.dp.toPx())
                                lineTo(x + 13.5f.dp.toPx(), y + 33.5f.dp.toPx())
                                lineTo(x + 18.dp.toPx(), y + 31.dp.toPx())
                                lineTo(x + 12.5f.dp.toPx(), y + 20.5f.dp.toPx())
                                lineTo(x + 22.dp.toPx(), y + 20.5f.dp.toPx())
                                close()
                            }
                            drawPath(pointer, Color(0x88000000), style = Stroke(width = 8.dp.toPx(), join = StrokeJoin.Round))
                            drawPath(pointer, Color.White)
                            drawPath(pointer, Color(0xCC000000), style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
                        }
                    }
                    val hasExtraActions = embedExtraActions(embedTracks).isNotEmpty()
                    val hintText = when {
                        seekActive -> null
                        scrubMode -> l(
                            "Direcional: ajustar o tempo  ·  OK: fixar  ·  Voltar: cancelar",
                            "D-pad: adjust time  ·  OK: confirm  ·  Back: cancel"
                        )
                        embedKeyboardMode && embedExtrasOpen && !hasExtraActions -> l(
                            "Sem opções de legenda/áudio  ·  OK ou Baixo: fechar",
                            "No subtitle/audio options  ·  OK or Down: close"
                        )
                        embedKeyboardMode && embedExtrasOpen -> l(
                            "Esquerda/Direita: opção  ·  OK: abrir lista  ·  Baixo: fechar",
                            "Left/Right: option  ·  OK: open list  ·  Down: close"
                        )
                        embedKeyboardMode && embedBarVisible && hasExtraActions -> l(
                            "Esq/Dir: ±10 s (segure para acelerar) · Cima: barra de tempo · Baixo: opções · Segure OK: cursor · Voltar: canais",
                            "Left/Right: ±10 s (hold to accelerate) · Up: timeline · Down: options · Hold OK: cursor · Back: channels"
                        )
                        embedKeyboardMode && embedBarVisible -> l(
                            "Esq/Dir: ±10 s (segure para acelerar) · Cima: barra de tempo · Segure OK: cursor · Voltar: canais",
                            "Left/Right: ±10 s (hold to accelerate) · Up: timeline · Hold OK: cursor · Back: channels"
                        )
                        embedBarVisible -> l(
                            "Direcional: cursor  ·  OK: tocar  ·  Segure OK: arrastar  ·  Voltar: teclas (2x: canais)",
                            "D-pad: cursor  ·  OK: tap  ·  Hold OK: drag  ·  Back: keys (2x: channels)"
                        )
                        else -> null
                    }
                    if (hintText != null) {
                        // Top of the screen: never covers the provider's own control bar and time.
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 96.dp)
                                .clip(PillCorner)
                                .background(Color(0xCC05070C))
                                .border(1.dp, Color(0x33FFFFFF), PillCorner)
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            AppText(
                                text = hintText,
                                size = 11.sp,
                                weight = FontWeight.Medium,
                                color = Color(0xFFE6EAF2)
                            )
                        }
                    }
                    if (embedWatchdogShowing) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xB305070C)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 760.dp)
                                    .padding(horizontal = 20.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MultiFlixColors.Surface)
                                    .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(18.dp))
                                    .padding(22.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AppText(
                                    text = l("O canal não começou a tocar", "This channel did not start playing"),
                                    size = 20.sp,
                                    weight = FontWeight.Black,
                                    textAlign = TextAlign.Center
                                )
                                AppText(
                                    text = if (embedChallenge) {
                                        l(
                                            "O provedor pediu uma verificação do navegador (Cloudflare) e não liberou o vídeo. Tente de novo ou escolha outro canal.",
                                            "The provider asked for a browser check (Cloudflare) and did not release the video. Try again or choose another channel."
                                        )
                                    } else {
                                        l(
                                            "A fonte abriu o player, mas o vídeo não começou em ${EMBED_WATCHDOG_MS / 1000} segundos. O canal pode estar fora do ar ou bloqueado.",
                                            "The source opened the player, but the video did not start within ${EMBED_WATCHDOG_MS / 1000} seconds. The channel may be down or blocked."
                                        )
                                    },
                                    size = 13.sp,
                                    color = MultiFlixColors.TextSecondary,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 19.sp
                                )
                                WrapRow(
                                    count = 3,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) { wrap ->
                                    AppButton(
                                        text = l("Tentar de novo", "Try again"),
                                        onClick = {
                                            embedWatchdogVisible = false
                                            embedWatchdogDismissed = false
                                            autoStartEmbed = false
                                            session.showSourceStage()
                                            session.startEmbed(current.channel.id)
                                        },
                                        icon = Icons.Filled.Refresh,
                                        style = ButtonStyle.PRIMARY,
                                        focusRequester = wrap.requester(0, watchdogFocus),
                                        onFocusedChange = {
                                            watchdogHasFocus = it
                                            wrap.onFocusedChange(0, it)
                                        }
                                    )
                                    AppButton(
                                        text = l("Escolher outro canal", "Choose another channel"),
                                        onClick = {
                                            embedWatchdogVisible = false
                                            embedWatchdogDismissed = false
                                            returnToPicker()
                                        },
                                        style = ButtonStyle.SECONDARY,
                                        focusRequester = wrap.requester(1),
                                        onFocusedChange = { wrap.onFocusedChange(1, it) }
                                    )
                                    AppButton(
                                        text = l("Continuar esperando", "Keep waiting"),
                                        onClick = {
                                            embedWatchdogVisible = false
                                            embedWatchdogDismissed = true
                                        },
                                        style = ButtonStyle.SECONDARY,
                                        focusRequester = wrap.requester(2),
                                        onFocusedChange = { wrap.onFocusedChange(2, it) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // Source-player (embed) hint pill: only reachable in this branch because
            // embedRunning is false while the native ExoPlayer branch below is active.
            if (introActive && embedRunning && embedKeyboardMode && !embedExtrasOpen && !seekActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 22.dp, end = 24.dp)
                        .clip(PillCorner)
                        .background(Color(0xD905070C))
                        .border(1.dp, MultiFlixColors.Accent, PillCorner)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    AppText(
                        text = l("Pular abertura · Baixo + OK", "Skip intro · Down + OK"),
                        size = 12.sp,
                        weight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = exoPlayer
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        setKeepContentOnPlayerReset(true)
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        subtitleView?.setStyle(
                            CaptionStyleCompat(
                                android.graphics.Color.WHITE,
                                android.graphics.Color.argb(150, 0, 0, 0),
                                android.graphics.Color.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_NONE,
                                android.graphics.Color.WHITE,
                                null
                            )
                        )
                        subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_DIP, 23f)
                    }
                },
                update = { it.player = exoPlayer },
                modifier = Modifier.fillMaxSize()
            )

            val subtitlesAvailable = current.stream.captionUrl != null
            val buffering = playbackState == Player.STATE_BUFFERING

            if (overlay == PlayerOverlay.NONE && mediaError == null && !ended && resolvingLabel != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xCC05070C))
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        AppText(text = l("Preparando $resolvingLabel…", "Preparing $resolvingLabel…"), size = 12.sp, weight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            } else if (overlay == PlayerOverlay.NONE && mediaError == null && !ended && buffering) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xCC05070C))
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = MultiFlixColors.Accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        AppText(text = l("Carregando o canal…", "Loading the channel…"), size = 12.sp, weight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }

            if (introHint != null && overlay == PlayerOverlay.NONE) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 24.dp)
                        .clip(PillCorner)
                        .background(Color(0xE605070C))
                        .border(1.dp, MultiFlixColors.AccentWarm, PillCorner)
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AppText(
                        text = introHint.orEmpty(),
                        size = 13.sp,
                        weight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            if (seekHint != null && overlay == PlayerOverlay.NONE && mediaError == null && !ended) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(PillCorner)
                        .background(Color(0xCC05070C))
                        .border(1.dp, Color(0x33FFFFFF), PillCorner)
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AppText(
                        text = "$seekHint  ·  ${formatClock(positionMs)}",
                        size = 13.sp,
                        weight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            if (controlsVisible && overlay == PlayerOverlay.NONE && mediaError == null && !ended) {
                // Top bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(Color(0xE6000000), Color(0x80000000), Color.Transparent))
                        )
                        .padding(start = 26.dp, end = 26.dp, top = 18.dp, bottom = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = l("Voltar", "Back"),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        AppText(
                            text = currentAction.title,
                            size = 17.sp,
                            weight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1
                        )
                        AppText(
                            text = "${localizeTrackLabel(current.language.label)}  ·  ${localizeTrackLabel(current.channel.label)}",
                            size = 12.sp,
                            weight = FontWeight.Medium,
                            color = Color(0xFFC7CEDB),
                            maxLines = 1
                        )
                    }
                    if (subtitlesAvailable) {
                        Box(
                            modifier = Modifier
                                .clip(PillCorner)
                                .background(Color(0x66000000))
                                .border(1.dp, Color(0x33FFFFFF), PillCorner)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            AppText(
                                text = if (subtitlesEnabled) l("Legendas: Português", "Subtitles: Portuguese") else l("Legendas: desligadas", "Subtitles: off"),
                                size = 11.sp,
                                weight = FontWeight.SemiBold,
                                color = Color(0xFFE6EAF2),
                                maxLines = 1
                            )
                        }
                    }
                }

                // Bottom bar (hidden while the selectable seek timeline is open)
                if (!seekActive) Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000), Color(0xF2000000)))
                        )
                        .padding(start = 28.dp, end = 28.dp, top = 56.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { nativeTimelineFocused = it.isFocused }
                            .focusable(enabled = durationMs > 0L)
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                val repeat = event.nativeKeyEvent.repeatCount > 0
                                when (event.key) {
                                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                        if (!repeat) enterSeekMode()
                                        true
                                    }
                                    Key.DirectionLeft, Key.DirectionRight -> {
                                        if (!repeat) {
                                            enterSeekMode()
                                            if (seekActive) {
                                                seekPreviewStep(if (event.key == Key.DirectionLeft) -1 else 1)
                                            }
                                        }
                                        true
                                    }
                                    else -> false
                                }
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (nativeTimelineFocused) Color(0x1FFFFFFF) else Color.Transparent)
                            .border(
                                width = if (nativeTimelineFocused) 1.5.dp else 0.dp,
                                color = if (nativeTimelineFocused) MultiFlixColors.Accent else Color.Transparent,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppText(text = formatClock(positionMs), size = 11.sp, weight = FontWeight.SemiBold, color = Color.White)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0x55FFFFFF))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .fillMaxHeight()
                                    .background(MultiFlixColors.Accent)
                            )
                        }
                        AppText(
                            text = formatClock(durationMs),
                            size = 11.sp,
                            weight = FontWeight.SemiBold,
                            color = Color(0xFFC7CEDB)
                        )
                    }
                    if (nativeTimelineFocused) {
                        AppText(
                            text = l(
                                "Barra de tempo selecionada · OK: procurar · Esquerda/Direita: ±5 s",
                                "Timeline selected · OK: seek · Left/Right: ±5 s"
                            ),
                            size = 10.sp,
                            weight = FontWeight.Medium,
                            color = MultiFlixColors.AccentWarm,
                            maxLines = 1
                        )
                    }
                    Row(
                        modifier = Modifier.then(controlsWrap.wrapModifier(6) { idx ->
                            when (idx) {
                                3 -> subtitlesAvailable
                                4 -> introActive
                                else -> true
                            }
                        }),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerCircleButton(
                            icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            label = if (isPlaying) l("Pausar", "Pause") else l("Continuar", "Resume"),
                            onClick = { togglePlayPause() },
                            focusRequester = controlsWrap.requester(0, playPauseFocus),
                            onFocused = {
                                interactionTick++
                                controlsWrap.onFocusedChange(0, true)
                            }
                        )
                        PlayerCircleButton(
                            icon = Icons.Filled.Replay10,
                            label = "-10s",
                            onClick = { seekBy(-SEEK_STEP_MS) },
                            focusRequester = controlsWrap.requester(1),
                            onFocused = {
                                interactionTick++
                                controlsWrap.onFocusedChange(1, true)
                            }
                        )
                        PlayerCircleButton(
                            icon = Icons.Filled.Forward10,
                            label = "+10s",
                            onClick = { seekBy(SEEK_STEP_MS) },
                            focusRequester = controlsWrap.requester(2),
                            onFocused = {
                                interactionTick++
                                controlsWrap.onFocusedChange(2, true)
                            }
                        )
                        if (subtitlesAvailable) {
                            PlayerCircleButton(
                                icon = Icons.Filled.Subtitles,
                                label = l("Legendas", "Subtitles"),
                                onClick = { overlay = PlayerOverlay.SUBTITLES },
                                focusRequester = controlsWrap.requester(3),
                                onFocused = {
                                    interactionTick++
                                    controlsWrap.onFocusedChange(3, true)
                                }
                            )
                        }
                        if (introActive) {
                            PlayerCircleButton(
                                icon = Icons.Filled.SkipNext,
                                label = l("Pular abertura", "Skip intro"),
                                onClick = { skipIntroSegment() },
                                focusRequester = controlsWrap.requester(4, skipFocus),
                                onFocused = {
                                    interactionTick++
                                    controlsWrap.onFocusedChange(4, true)
                                }
                            )
                        }
                        PlayerCircleButton(
                            icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                            label = l("Canais e idiomas", "Channels and languages"),
                            onClick = {
                                resolveError = null
                                overlay = PlayerOverlay.PICKER
                            },
                            focusRequester = controlsWrap.requester(5),
                            onFocused = {
                                interactionTick++
                                controlsWrap.onFocusedChange(5, true)
                            }
                        )
                    }
                }
            }

            if (nativeActive && seekActive) {
                SeekPanel(
                    selectedMs = seekTargetMs,
                    actualMs = positionMs.coerceIn(0L, seekDurationMs.coerceAtLeast(1L)),
                    durationMs = seekDurationMs,
                    holding = seekDir != 0,
                    stage = seekStage,
                    quickNavOpen = seekQuickNav,
                    quickNavIndex = seekQuickNavIndex,
                    hint = seekPanelHint(seekQuickNav),
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            if (overlay == PlayerOverlay.SUBTITLES) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xD905070C)),
                    contentAlignment = Alignment.Center
                ) {
                    SubtitlesSheet(
                        languageLabel = localizeTrackLabel(current.language.label),
                        channelLabel = localizeTrackLabel(current.channel.label),
                        available = subtitlesAvailable,
                        enabled = subtitlesEnabled,
                        onSelect = { enabled ->
                            subtitlesEnabled = enabled
                            applyTextPreference()
                            overlay = PlayerOverlay.NONE
                            controlsVisible = true
                            interactionTick++
                        },
                        onClose = {
                            overlay = PlayerOverlay.NONE
                            controlsVisible = true
                            interactionTick++
                        }
                    )
                }
            }

            if (overlay == PlayerOverlay.PICKER) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xD905070C)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .widthIn(max = 880.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MultiFlixColors.Surface)
                            .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(18.dp))
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppText(
                                text = l("Canais e idiomas", "Channels and languages"),
                                size = 20.sp,
                                weight = FontWeight.Black,
                                modifier = Modifier.weight(1f)
                            )
                            AppText(text = l("Voltar fecha", "Back closes"), size = 11.sp, color = MultiFlixColors.TextMuted)
                        }
                        when (val state = optionsState) {
                            StreamOptionsState.Loading -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = MultiFlixColors.Accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                AppText(l("Carregando canais da fonte…", "Loading source channels…"), size = 13.sp, color = MultiFlixColors.TextSecondary)
                            }
                            is StreamOptionsState.Error -> AppText(
                                text = state.message,
                                size = 13.sp,
                                color = MultiFlixColors.Error,
                                lineHeight = 19.sp
                            )
                            is StreamOptionsState.Ready -> StreamPickerPanel(
                                languages = state.languages,
                                activeLanguage = activeLanguage,
                                onLanguageSelected = { language ->
                                    activeLanguageId = language.id
                                    resolveError = null
                                },
                                selectedChannelId = current.channel.id,
                                busyLabel = resolvingLabel,
                                errorMessage = resolveError,
                                webViewWarning = webViewWarning,
                                onChannelSelected = { language, channel -> chooseChannel(language, channel) }
                            )
                        }
                    }
                }
            }

            if (overlay == PlayerOverlay.NONE && mediaError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xB305070C)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .padding(horizontal = 20.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MultiFlixColors.Surface)
                            .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(18.dp))
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AppText(
                            text = l("Não foi possível reproduzir", "Could not play"),
                            size = 20.sp,
                            weight = FontWeight.Black,
                            textAlign = TextAlign.Center
                        )
                        AppText(
                            text = mediaError.orEmpty(),
                            size = 13.sp,
                            color = MultiFlixColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp
                        )
                        WrapRow(
                            count = 3,
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) { wrap ->
                            AppButton(
                                text = l("Tentar de novo", "Try again"),
                                onClick = { replay() },
                                icon = Icons.Filled.Refresh,
                                style = ButtonStyle.PRIMARY,
                                focusRequester = wrap.requester(0, overlayFocus),
                                onFocusedChange = { wrap.onFocusedChange(0, it) }
                            )
                            AppButton(
                                text = l("Escolher outro canal", "Choose another channel"),
                                onClick = {
                                    resolveError = null
                                    overlay = PlayerOverlay.PICKER
                                },
                                style = ButtonStyle.SECONDARY,
                                focusRequester = wrap.requester(1),
                                onFocusedChange = { wrap.onFocusedChange(1, it) }
                            )
                            AppButton(
                                text = l("Voltar", "Back"),
                                onClick = onClose,
                                style = ButtonStyle.SECONDARY,
                                focusRequester = wrap.requester(2),
                                onFocusedChange = { wrap.onFocusedChange(2, it) }
                            )
                        }
                    }
                }
            }
        }

        // End of video, for native and embed channels: 5-second autoplay countdown with the next
        // episode or a "Mais assistidos" suggestion, or the finished card.
        if (current != null && overlay == PlayerOverlay.NONE && ended) {
            EndedAutoPlayOverlay(
                actionTitle = currentAction.title,
                next = nextPlay,
                countdown = countdown,
                resolving = resolvingNext,
                cancelled = countdownCancelled,
                onPlayNow = { nextPlay?.let { startUpNext(it) } },
                onCancel = { cancelCountdown() },
                onReplay = { replay() },
                onChooseChannel = {
                    resolveError = null
                    overlay = PlayerOverlay.PICKER
                },
                onClose = onClose,
                primaryFocus = overlayFocus
            )
        }
    }
}

/**
 * Collects a StateFlow of [session]. The value resets synchronously when the session changes
 * (autoplay), so the options of the previous title can never be read for the new session.
 */
@Composable
private fun <T> sessionState(session: SourceStreamSession, flow: StateFlow<T>): State<T> {
    val state = remember(session) { mutableStateOf(flow.value) }
    LaunchedEffect(session) {
        flow.collect { state.value = it }
    }
    return state
}

@Composable
private fun AutoNextStage(title: String, backdropUrl: String?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        PickerBackdrop(backdropUrl = backdropUrl)
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xE605070C))
                .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(18.dp))
                .padding(horizontal = 34.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                color = MultiFlixColors.Accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(28.dp)
            )
            AppText(
                text = l("A seguir", "Up next"),
                size = 11.sp,
                weight = FontWeight.Bold,
                color = MultiFlixColors.AccentWarm,
                letterSpacing = 1.2.sp,
                maxLines = 1
            )
            AppText(
                text = title,
                size = 20.sp,
                weight = FontWeight.Black,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
            AppText(
                text = l("Abrindo com o mesmo idioma e canal…", "Opening with the same language and channel…"),
                size = 12.sp,
                color = MultiFlixColors.TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun EndedAutoPlayOverlay(
    actionTitle: String,
    next: UpNextPlay?,
    countdown: Int?,
    resolving: Boolean,
    cancelled: Boolean,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    onReplay: () -> Unit,
    onChooseChannel: () -> Unit,
    onClose: () -> Unit,
    primaryFocus: FocusRequester
) {
    val showCountdown = !cancelled && countdown != null && next != null
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB305070C)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MultiFlixColors.Surface)
                .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(18.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showCountdown) {
                val remaining = countdown ?: 0
                AppText(
                    text = next?.heading ?: l("A seguir", "Up next"),
                    size = 11.sp,
                    weight = FontWeight.Bold,
                    color = MultiFlixColors.AccentWarm,
                    letterSpacing = 1.2.sp,
                    maxLines = 1
                )
                AppText(
                    text = next?.title.orEmpty(),
                    size = 20.sp,
                    weight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
                AppText(
                    text = l("\"$actionTitle\" terminou.", "\"$actionTitle\" ended."),
                    size = 12.sp,
                    color = MultiFlixColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0x33FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((remaining.toFloat() / AUTOPLAY_SECONDS).coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(MultiFlixColors.Accent)
                    )
                }
                AppText(
                    text = l("O próximo vídeo começa em ${remaining}s", "The next video starts in ${remaining}s"),
                    size = 12.sp,
                    weight = FontWeight.SemiBold,
                    color = Color(0xFFE6EAF2),
                    maxLines = 1
                )
                WrapRow(
                    count = 2,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) { wrap ->
                    AppButton(
                        text = l("Assistir agora", "Watch now"),
                        onClick = onPlayNow,
                        icon = Icons.Filled.PlayArrow,
                        style = ButtonStyle.PRIMARY,
                        focusRequester = wrap.requester(0, primaryFocus),
                        onFocusedChange = { wrap.onFocusedChange(0, it) }
                    )
                    AppButton(
                        text = l("Cancelar", "Cancel"),
                        onClick = onCancel,
                        style = ButtonStyle.SECONDARY,
                        focusRequester = wrap.requester(1),
                        onFocusedChange = { wrap.onFocusedChange(1, it) }
                    )
                }
            } else {
                AppText(
                    text = l("Fim do vídeo", "End of video"),
                    size = 20.sp,
                    weight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )
                AppText(
                    text = when {
                        resolving -> l("Procurando o próximo vídeo…", "Looking for the next video…")
                        cancelled && next != null -> l("\"$actionTitle\" terminou. Próximo: ${next.title}.", "\"$actionTitle\" ended. Next: ${next.title}.")
                        else -> l("\"$actionTitle\" terminou.", "\"$actionTitle\" ended.")
                    },
                    size = 13.sp,
                    color = MultiFlixColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )
                if (resolving) {
                    CircularProgressIndicator(
                        color = MultiFlixColors.Accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                }
                WrapRow(
                    count = 3,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) { wrap ->
                    AppButton(
                        text = l("Reproduzir de novo", "Play again"),
                        onClick = onReplay,
                        icon = Icons.Filled.Refresh,
                        style = ButtonStyle.PRIMARY,
                        focusRequester = wrap.requester(0, primaryFocus),
                        onFocusedChange = { wrap.onFocusedChange(0, it) }
                    )
                    AppButton(
                        text = l("Escolher outro canal", "Choose another channel"),
                        onClick = onChooseChannel,
                        style = ButtonStyle.SECONDARY,
                        focusRequester = wrap.requester(1),
                        onFocusedChange = { wrap.onFocusedChange(1, it) }
                    )
                    AppButton(
                        text = l("Voltar", "Back"),
                        onClick = onClose,
                        style = ButtonStyle.SECONDARY,
                        focusRequester = wrap.requester(2),
                        onFocusedChange = { wrap.onFocusedChange(2, it) }
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Picker (initial full screen stage)
// ---------------------------------------------------------------------------------------------

@Composable
private fun PickerStage(
    title: String,
    backdropUrl: String?,
    optionsState: StreamOptionsState,
    activeLanguage: StreamLanguage?,
    onLanguageSelected: (StreamLanguage) -> Unit,
    resolvingLabel: String?,
    errorMessage: String?,
    webViewWarning: String?,
    onChannelSelected: (StreamLanguage, StreamChannel) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        PickerBackdrop(backdropUrl)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 36.dp, vertical = 22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppButton(
                    text = l("Voltar", "Back"),
                    onClick = onClose,
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    style = ButtonStyle.GHOST
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            AppText(
                text = l("ASSISTIR AGORA", "WATCH NOW"),
                size = 12.sp,
                weight = FontWeight.Black,
                color = MultiFlixColors.AccentWarm,
                letterSpacing = 1.4.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            AppText(
                text = title,
                size = 33.sp,
                weight = FontWeight.Black,
                maxLines = 2,
                lineHeight = 37.sp,
                modifier = Modifier.widthIn(max = 840.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            AppText(
                text = l(
                    "Escolha o idioma e o canal para começar.",
                    "Choose the language and channel to start."
                ),
                size = 13.sp,
                color = MultiFlixColors.TextSecondary,
                modifier = Modifier.widthIn(max = 720.dp)
            )
            Spacer(modifier = Modifier.height(18.dp))
            when (optionsState) {
                StreamOptionsState.Loading -> PickerCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MultiFlixColors.Accent,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(26.dp)
                        )
                        AppText(
                            text = l("Buscando canais na fonte…", "Looking for channels on the source…"),
                            size = 14.sp,
                            weight = FontWeight.Medium
                        )
                    }
                }
                is StreamOptionsState.Error -> PickerCard {
                    val retryFocus = remember { FocusRequester() }
                    FocusOnEnter(retryFocus, delayMs = 180)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppText(text = l("Não foi possível carregar os canais", "Could not load the channels"), size = 17.sp, weight = FontWeight.Bold)
                        AppText(
                            text = optionsState.message,
                            size = 13.sp,
                            color = MultiFlixColors.TextSecondary,
                            lineHeight = 19.sp
                        )
                        if (webViewWarning != null) {
                            AppText(
                                text = webViewWarning,
                                size = 12.sp,
                                color = MultiFlixColors.Warning,
                                lineHeight = 17.sp
                            )
                        }
                        WrapRow(
                            count = 2,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) { wrap ->
                            AppButton(
                                text = l("Tentar de novo", "Try again"),
                                onClick = onRetry,
                                icon = Icons.Filled.Refresh,
                                style = ButtonStyle.PRIMARY,
                                focusRequester = wrap.requester(0, retryFocus),
                                onFocusedChange = { wrap.onFocusedChange(0, it) }
                            )
                            AppButton(
                                text = l("Voltar", "Back"),
                                onClick = onClose,
                                style = ButtonStyle.SECONDARY,
                                focusRequester = wrap.requester(1),
                                onFocusedChange = { wrap.onFocusedChange(1, it) }
                            )
                        }
                    }
                }
                is StreamOptionsState.Ready -> PickerCard {
                    StreamPickerPanel(
                        languages = optionsState.languages,
                        activeLanguage = activeLanguage,
                        onLanguageSelected = onLanguageSelected,
                        selectedChannelId = null,
                        busyLabel = resolvingLabel,
                        errorMessage = errorMessage,
                        webViewWarning = webViewWarning,
                        onChannelSelected = onChannelSelected
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            AppText(
                text = l("Direcional: navegar  ·  OK: escolher  ·  Voltar: sair", "D-pad: navigate  ·  OK: choose  ·  Back: exit"),
                size = 11.sp,
                color = MultiFlixColors.TextMuted
            )
            Spacer(modifier = Modifier.weight(0.12f))
        }
    }
}

@Composable
private fun PickerBackdrop(backdropUrl: String?) {
    Box(modifier = Modifier.fillMaxSize().background(MultiFlixColors.Background)) {
        if (!backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(backdropUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xD907090F), Color(0x9907090F), Color(0xFA07090F))
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xE607090F), Color(0x5507090F), Color(0x0007090F))
                    )
                )
        )
    }
}

@Composable
private fun PickerCard(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 860.dp)
            .clip(shape)
            .background(Color(0xEB0C1019))
            .border(1.dp, MultiFlixColors.Outline, shape)
            .padding(20.dp)
    ) {
        content()
    }
}

@Composable
private fun StreamPickerPanel(
    languages: List<StreamLanguage>,
    activeLanguage: StreamLanguage?,
    onLanguageSelected: (StreamLanguage) -> Unit,
    selectedChannelId: String?,
    busyLabel: String?,
    errorMessage: String?,
    webViewWarning: String?,
    onChannelSelected: (StreamLanguage, StreamChannel) -> Unit
) {
    val language = activeLanguage ?: languages.firstOrNull()
    val requesters = remember(languages) { mutableMapOf<String, FocusRequester>() }
    fun requesterFor(channelId: String): FocusRequester = requesters.getOrPut(channelId) { FocusRequester() }
    val tabWrap = rememberHorizontalFocusWrap()
    val channelWrap = rememberHorizontalFocusWrap()
    val focusTarget = language?.channels?.firstOrNull { it.id == selectedChannelId }?.id
        ?: language?.channels?.firstOrNull()?.id

    LaunchedEffect(Unit) {
        delay(140)
        if (focusTarget != null) {
            runCatching { requesterFor(focusTarget).requestFocus() }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val tabCount = if (languages.size > 1) languages.size else 1
        Row(
            modifier = Modifier.then(tabWrap.wrapModifier(tabCount)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppText(text = l("Idioma", "Language"), size = 12.sp, weight = FontWeight.Bold, color = MultiFlixColors.TextSecondary)
            if (languages.size > 1) {
                languages.forEachIndexed { index, lang ->
                    PickerTab(
                        text = localizeTrackLabel(lang.label),
                        selected = lang.id == language?.id,
                        onSelected = { onLanguageSelected(lang) },
                        focusRequester = tabWrap.requester(index),
                        onFocusedChange = { tabWrap.onFocusedChange(index, it) }
                    )
                }
            } else if (language != null) {
                PickerTab(
                    text = localizeTrackLabel(language.label),
                    selected = true,
                    onSelected = {},
                    focusRequester = tabWrap.requester(0),
                    onFocusedChange = { tabWrap.onFocusedChange(0, it) }
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppText(text = l("Canal", "Channel"), size = 12.sp, weight = FontWeight.Bold, color = MultiFlixColors.TextSecondary)
            val channels = language?.channels.orEmpty()
            Row(
                modifier = Modifier.then(channelWrap.wrapModifier(channels.size)),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                channels.forEachIndexed { index, channel ->
                    ChannelCard(
                        label = localizeTrackLabel(channel.label),
                        busy = busyLabel != null && busyLabel == channel.label,
                        waiting = busyLabel != null,
                        focusRequester = channelWrap.requester(index, requesterFor(channel.id)),
                        onFocusedChange = { channelWrap.onFocusedChange(index, it) },
                        onClick = { if (language != null) onChannelSelected(language, channel) }
                    )
                }
            }
        }

        if (busyLabel != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    color = MultiFlixColors.Accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
                AppText(
                    text = l("Preparando $busyLabel…", "Preparing $busyLabel…"),
                    size = 12.sp,
                    weight = FontWeight.Medium,
                    color = MultiFlixColors.TextSecondary
                )
            }
        }

        if (errorMessage != null) {
            AppText(
                text = errorMessage,
                size = 12.sp,
                weight = FontWeight.Medium,
                color = MultiFlixColors.Error,
                lineHeight = 17.sp
            )
        }

        if (webViewWarning != null) {
            AppText(
                text = webViewWarning,
                size = 12.sp,
                color = MultiFlixColors.Warning,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun PickerTab(
    text: String,
    selected: Boolean,
    onSelected: () -> Unit,
    focusRequester: FocusRequester? = null,
    onFocusedChange: ((Boolean) -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val shape = PillCorner
    val background = when {
        focused -> Color.White
        selected -> MultiFlixColors.Accent
        else -> MultiFlixColors.SurfaceHigh
    }
    val foreground = when {
        focused -> MultiFlixColors.Background
        selected -> Color.White
        else -> MultiFlixColors.TextSecondary
    }
    Box(
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                onFocusedChange?.invoke(it.isFocused)
            }
            .clip(shape)
            .background(background)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else if (selected) Color.Transparent else MultiFlixColors.Outline,
                shape = shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onSelected
            )
            .padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        AppText(text = text, size = 13.sp, weight = FontWeight.Bold, color = foreground, maxLines = 1)
    }
}

@Composable
private fun ChannelCard(
    label: String,
    busy: Boolean,
    waiting: Boolean,
    focusRequester: FocusRequester,
    onFocusedChange: ((Boolean) -> Unit)? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, tween(120), label = "channelCardScale")
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .width(152.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .focusRequester(focusRequester)
            .onFocusChanged {
                focused = it.isFocused
                onFocusedChange?.invoke(it.isFocused)
            }
            .clip(shape)
            .background(if (focused) MultiFlixColors.SurfaceHigher else MultiFlixColors.SurfaceHigh)
            .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else MultiFlixColors.Outline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (focused) MultiFlixColors.Accent else MultiFlixColors.Accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            if (busy) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            } else {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Column {
            AppText(text = label, size = 14.sp, weight = FontWeight.Bold, maxLines = 1)
            AppText(
                text = when {
                    busy -> l("Abrindo…", "Opening…")
                    waiting -> l("Aguarde…", "Please wait…")
                    else -> l("Tocar agora", "Play now")
                },
                size = 11.sp,
                color = MultiFlixColors.TextSecondary,
                maxLines = 1
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Player overlays
// ---------------------------------------------------------------------------------------------

@Composable
private fun PlayerCircleButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {}
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, tween(120), label = "playerButtonScale")
    Column(
        modifier = Modifier
            .width(96.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                val nowFocused = it.isFocused
                focused = nowFocused
                if (nowFocused) onFocused()
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(if (focused) Color.White else Color(0xB305070C))
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) Color.White else Color(0x55FFFFFF),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (focused) MultiFlixColors.Background else Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
        AppText(
            text = label,
            size = 11.sp,
            weight = if (focused) FontWeight.Bold else FontWeight.Medium,
            color = if (focused) Color.White else MultiFlixColors.TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun EmbedTimelinePanel(
    title: String,
    subtitle: String,
    badge: String?,
    statusLabel: String,
    actualMs: Long,
    selectedMs: Long,
    durationMs: Long,
    previewing: Boolean,
    holding: Boolean,
    stage: Int,
    quickNavOpen: Boolean,
    quickNavIndex: Int,
    hint: String,
    extrasOpen: Boolean,
    extraLabels: List<String>,
    extraIndex: Int,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val actualFraction = (actualMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val selectedFraction = if (previewing) {
        (selectedMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        actualFraction
    }
    val deltaMs = selectedMs - actualMs
    val deltaSeconds = (deltaMs / 1000.0).roundToLong()
    val deltaRoundedMs = deltaSeconds * 1000L
    val remainingMs = (durationMs - selectedMs).coerceAtLeast(0L)
    val speedLevel = seekSpeedLevel(stage, holding)
    val deltaLabel = when {
        deltaSeconds > 0L -> "+${formatClock(deltaRoundedMs)}"
        deltaSeconds < 0L -> "−${formatClock(-deltaRoundedMs)}"
        else -> formatClock(0)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000), Color(0xF505070C))))
            .padding(start = 40.dp, end = 40.dp, top = 70.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                AppText(text = title, size = 17.sp, weight = FontWeight.Bold, color = Color.White, maxLines = 1)
                AppText(text = subtitle, size = 12.sp, weight = FontWeight.Medium, color = Color(0xFFC7CEDB), maxLines = 1)
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                AppText(
                    text = badge ?: statusLabel,
                    size = 13.sp,
                    weight = FontWeight.Bold,
                    color = if (badge != null) MultiFlixColors.AccentWarm else Color.White,
                    maxLines = 1
                )
                AppText(
                    text = "${formatClock(actualMs)} / ${formatClock(durationMs)}",
                    size = 12.sp,
                    weight = FontWeight.SemiBold,
                    color = Color(0xFFC7CEDB),
                    maxLines = 1
                )
            }
        }
        if (extrasOpen && extraLabels.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                extraLabels.forEachIndexed { position, label ->
                    val selected = position == extraIndex.coerceIn(0, extraLabels.lastIndex)
                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier
                            .clip(shape)
                            .background(if (selected) MultiFlixColors.Accent else Color(0x66000000))
                            .border(1.dp, if (selected) Color.White else Color(0x33FFFFFF), shape)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        AppText(
                            text = label,
                            size = 12.sp,
                            weight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        if (previewing) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppText(
                            text = l("PROCURAR", "SEEK"),
                            size = 11.sp,
                            weight = FontWeight.Black,
                            color = MultiFlixColors.Accent
                        )
                        if (deltaSeconds != 0L) {
                            Box(
                                modifier = Modifier
                                    .clip(PillCorner)
                                    .background(Color(0x33FFFFFF))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                AppText(
                                    text = deltaLabel,
                                    size = 11.sp,
                                    weight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                        if (speedLevel > 0) {
                            AppText(
                                text = "›".repeat(speedLevel),
                                size = 17.sp,
                                weight = FontWeight.Black,
                                color = MultiFlixColors.AccentWarm,
                                maxLines = 1
                            )
                        }
                    }
                    AppText(
                        text = formatClock(selectedMs),
                        size = 34.sp,
                        weight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    AppText(
                        text = "${l("Agora", "Now")} ${formatClock(actualMs)}",
                        size = 12.sp,
                        weight = FontWeight.Medium,
                        color = MultiFlixColors.TextSecondary,
                        maxLines = 1
                    )
                    AppText(
                        text = "${l("Total", "Total")} ${formatClock(durationMs)}",
                        size = 12.sp,
                        weight = FontWeight.Medium,
                        color = MultiFlixColors.TextSecondary,
                        maxLines = 1
                    )
                    AppText(
                        text = "${l("Restam", "Left")} ${formatClock(remainingMs)}",
                        size = 13.sp,
                        weight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
            TimelineTrack(
                actualFraction = actualFraction,
                selectedFraction = selectedFraction,
                previewing = true
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AppText(text = "0:00", size = 11.sp, weight = FontWeight.Medium, color = MultiFlixColors.TextMuted)
                if (deltaSeconds != 0L) {
                    AppText(
                        text = if (deltaSeconds > 0L) "→ +${formatClock(deltaRoundedMs)}" else "← −${formatClock(-deltaRoundedMs)}",
                        size = 11.sp,
                        weight = FontWeight.SemiBold,
                        color = Color(0xFFC7CEDB)
                    )
                }
                AppText(text = formatClock(durationMs), size = 11.sp, weight = FontWeight.Medium, color = MultiFlixColors.TextMuted)
            }
            if (quickNavOpen) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppText(
                        text = l("Ir para:", "Go to:"),
                        size = 12.sp,
                        weight = FontWeight.SemiBold,
                        color = Color(0xFFC7CEDB)
                    )
                    QuickNavChip(
                        label = l("Início", "Beginning"),
                        selected = quickNavIndex == 0,
                        icon = Icons.Filled.Replay10
                    )
                    QuickNavChip(
                        label = l("Fim", "End"),
                        selected = quickNavIndex == 1,
                        icon = Icons.Filled.Forward10
                    )
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    AppText(
                        text = l("BARRA DE TEMPO", "TIMELINE"),
                        size = 11.sp,
                        weight = FontWeight.Black,
                        color = MultiFlixColors.Accent
                    )
                    AppText(
                        text = formatClock(actualMs),
                        size = 34.sp,
                        weight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    AppText(
                        text = "${l("Total", "Total")} ${formatClock(durationMs)}",
                        size = 12.sp,
                        weight = FontWeight.Medium,
                        color = MultiFlixColors.TextSecondary,
                        maxLines = 1
                    )
                    AppText(
                        text = "${l("Restam", "Left")} ${formatClock((durationMs - actualMs).coerceAtLeast(0L))}",
                        size = 13.sp,
                        weight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
            TimelineTrack(
                actualFraction = actualFraction,
                selectedFraction = actualFraction,
                previewing = false
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AppText(text = "0:00", size = 11.sp, weight = FontWeight.Medium, color = MultiFlixColors.TextMuted)
                AppText(text = formatClock(durationMs), size = 11.sp, weight = FontWeight.Medium, color = MultiFlixColors.TextMuted)
            }
        }
        AppText(
            text = hint,
            size = 11.sp,
            weight = FontWeight.Medium,
            color = Color(0xFFC7CEDB),
            maxLines = 1
        )
    }
}

@Composable
private fun TimelineTrack(
    actualFraction: Float,
    selectedFraction: Float,
    previewing: Boolean
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
    ) {
        val cy = size.height / 2f
        val trackHeight = 8.dp.toPx()
        val trackRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        drawRoundRect(
            color = Color(0x55FFFFFF),
            topLeft = Offset(0f, cy - trackHeight / 2f),
            size = Size(size.width, trackHeight),
            cornerRadius = trackRadius
        )
        drawRoundRect(
            color = MultiFlixColors.Accent,
            topLeft = Offset(0f, cy - trackHeight / 2f),
            size = Size(size.width * selectedFraction, trackHeight),
            cornerRadius = trackRadius
        )
        if (previewing) {
            val actualX = size.width * actualFraction
            drawLine(
                color = Color.White,
                start = Offset(actualX, cy - 9.dp.toPx()),
                end = Offset(actualX, cy + 9.dp.toPx()),
                strokeWidth = 2.dp.toPx()
            )
        }
        val selectedX = size.width * selectedFraction
        drawCircle(color = Color.White, radius = 10.dp.toPx(), center = Offset(selectedX, cy))
        drawCircle(color = MultiFlixColors.Accent, radius = 6.dp.toPx(), center = Offset(selectedX, cy))
    }
}

@Composable
private fun SeekPanel(
    selectedMs: Long,
    actualMs: Long,
    durationMs: Long,
    holding: Boolean,
    stage: Int,
    quickNavOpen: Boolean,
    quickNavIndex: Int,
    hint: String,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val selectedFraction = (selectedMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val actualFraction = (actualMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val deltaMs = selectedMs - actualMs
    val deltaSeconds = (deltaMs / 1000.0).roundToLong()
    val deltaRoundedMs = deltaSeconds * 1000L
    val remainingMs = (durationMs - selectedMs).coerceAtLeast(0L)
    val speedLevel = seekSpeedLevel(stage, holding)
    val deltaLabel = when {
        deltaSeconds > 0L -> "+${formatClock(deltaRoundedMs)}"
        deltaSeconds < 0L -> "−${formatClock(-deltaRoundedMs)}"
        else -> formatClock(0)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000), Color(0xF505070C))))
            .padding(start = 40.dp, end = 40.dp, top = 70.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppText(
                        text = l("PROCURAR", "SEEK"),
                        size = 11.sp,
                        weight = FontWeight.Black,
                        color = MultiFlixColors.Accent
                    )
                    if (deltaSeconds != 0L) {
                        Box(
                            modifier = Modifier
                                .clip(PillCorner)
                                .background(Color(0x33FFFFFF))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            AppText(
                                text = deltaLabel,
                                size = 11.sp,
                                weight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                    if (speedLevel > 0) {
                        AppText(
                            text = "›".repeat(speedLevel),
                            size = 17.sp,
                            weight = FontWeight.Black,
                            color = MultiFlixColors.AccentWarm,
                            maxLines = 1
                        )
                    }
                }
                AppText(
                    text = formatClock(selectedMs),
                    size = 34.sp,
                    weight = FontWeight.Black,
                    color = Color.White,
                    maxLines = 1
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                AppText(
                    text = "${l("Agora", "Now")} ${formatClock(actualMs)}",
                    size = 12.sp,
                    weight = FontWeight.Medium,
                    color = MultiFlixColors.TextSecondary,
                    maxLines = 1
                )
                AppText(
                    text = "${l("Total", "Total")} ${formatClock(durationMs)}",
                    size = 12.sp,
                    weight = FontWeight.Medium,
                    color = MultiFlixColors.TextSecondary,
                    maxLines = 1
                )
                AppText(
                    text = "${l("Restam", "Left")} ${formatClock(remainingMs)}",
                    size = 13.sp,
                    weight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
        ) {
            val cy = size.height / 2f
            val trackHeight = 8.dp.toPx()
            val trackRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                color = Color(0x55FFFFFF),
                topLeft = Offset(0f, cy - trackHeight / 2f),
                size = Size(size.width, trackHeight),
                cornerRadius = trackRadius
            )
            drawRoundRect(
                color = MultiFlixColors.Accent,
                topLeft = Offset(0f, cy - trackHeight / 2f),
                size = Size(size.width * selectedFraction, trackHeight),
                cornerRadius = trackRadius
            )
            val actualX = size.width * actualFraction
            drawLine(
                color = Color.White,
                start = Offset(actualX, cy - 9.dp.toPx()),
                end = Offset(actualX, cy + 9.dp.toPx()),
                strokeWidth = 2.dp.toPx()
            )
            val selectedX = size.width * selectedFraction
            drawCircle(color = Color.White, radius = 10.dp.toPx(), center = Offset(selectedX, cy))
            drawCircle(color = MultiFlixColors.Accent, radius = 6.dp.toPx(), center = Offset(selectedX, cy))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AppText(text = "0:00", size = 11.sp, weight = FontWeight.Medium, color = MultiFlixColors.TextMuted)
            if (deltaSeconds != 0L) {
                AppText(
                    text = if (deltaSeconds > 0L) "→ +${formatClock(deltaRoundedMs)}" else "← −${formatClock(-deltaRoundedMs)}",
                    size = 11.sp,
                    weight = FontWeight.SemiBold,
                    color = Color(0xFFC7CEDB)
                )
            }
            AppText(text = formatClock(durationMs), size = 11.sp, weight = FontWeight.Medium, color = MultiFlixColors.TextMuted)
        }
        if (quickNavOpen) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AppText(
                    text = l("Ir para:", "Go to:"),
                    size = 12.sp,
                    weight = FontWeight.SemiBold,
                    color = Color(0xFFC7CEDB)
                )
                QuickNavChip(
                    label = l("Início", "Beginning"),
                    selected = quickNavIndex == 0,
                    icon = Icons.Filled.Replay10
                )
                QuickNavChip(
                    label = l("Fim", "End"),
                    selected = quickNavIndex == 1,
                    icon = Icons.Filled.Forward10
                )
            }
        }
        AppText(
            text = hint,
            size = 11.sp,
            weight = FontWeight.Medium,
            color = Color(0xFFC7CEDB),
            maxLines = 1
        )
    }
}

@Composable
private fun QuickNavChip(label: String, selected: Boolean, icon: ImageVector) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) MultiFlixColors.Accent else Color(0x66000000))
            .border(1.dp, if (selected) Color.White else Color(0x44FFFFFF), shape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
        AppText(
            text = label,
            size = 13.sp,
            weight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1
        )
    }
}

private fun seekPanelHint(quickNavOpen: Boolean): String = if (quickNavOpen) {
    l("Esquerda/Direita: escolher · OK: selecionar · Voltar: fechar", "Left/Right: choose · OK: select · Back: close")
} else {
    l(
        "Esquerda/Direita: ±5 s (segure para acelerar) · OK: confirmar · Cima: início/fim · Voltar: cancelar",
        "Left/Right: ±5 s (hold to accelerate) · OK: confirm · Up: start/end · Back: cancel"
    )
}

@Composable
private fun EmbedTrackPicker(
    action: EmbedExtraAction,
    options: List<TrackPickerOption>,
    selectedIndex: Int
) {
    val listState = rememberLazyListState()
    LaunchedEffect(selectedIndex, options.size) {
        if (options.isNotEmpty()) {
            listState.animateScrollToItem(selectedIndex.coerceIn(0, options.lastIndex))
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAE05070C)),
        contentAlignment = Alignment.Center
    ) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .padding(horizontal = 20.dp)
                .clip(shape)
                .background(MultiFlixColors.Surface)
                .border(1.dp, MultiFlixColors.Outline, shape)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppText(
                text = when (action) {
                    EmbedExtraAction.TEXT -> l("Legendas", "Subtitles")
                    EmbedExtraAction.AUDIO -> l("Áudio", "Audio")
                },
                size = 20.sp,
                weight = FontWeight.Black
            )
            if (options.isEmpty()) {
                AppText(
                    text = l("Sem opções disponíveis neste player.", "No options available from this player."),
                    size = 13.sp,
                    color = MultiFlixColors.TextSecondary
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 430.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(options) { index, option ->
                        val focused = index == selectedIndex
                        val rowShape = RoundedCornerShape(10.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rowShape)
                                .background(if (focused) MultiFlixColors.SurfaceHigher else MultiFlixColors.SurfaceHigh)
                                .border(
                                    width = if (focused) 2.dp else 1.dp,
                                    color = when {
                                        focused -> Color.White
                                        option.active -> MultiFlixColors.Accent
                                        else -> MultiFlixColors.Outline
                                    },
                                    shape = rowShape
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (option.active) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (option.active) MultiFlixColors.Accent else MultiFlixColors.TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            AppText(
                                text = localizeTrackLabel(option.label),
                                size = 14.sp,
                                weight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 2
                            )
                            if (option.active) {
                                AppText(
                                    text = l("Atual", "Current"),
                                    size = 11.sp,
                                    weight = FontWeight.SemiBold,
                                    color = MultiFlixColors.AccentWarm,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                AppText(
                    text = l("Cima/Baixo: escolher  ·  OK: aplicar  ·  Voltar: fechar", "Up/Down: choose  ·  OK: apply  ·  Back: close"),
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted
                )
            }
        }
    }
}

@Composable
private fun SubtitlesSheet(
    languageLabel: String,
    channelLabel: String,
    available: Boolean,
    enabled: Boolean,
    onSelect: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val selectedFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    FocusOnEnter(if (available) selectedFocus else closeFocus, delayMs = 160)
    Column(
        modifier = Modifier
            .widthIn(max = 540.dp)
            .padding(horizontal = 20.dp)
            .clip(shape)
            .background(MultiFlixColors.Surface)
            .border(1.dp, MultiFlixColors.Outline, shape)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppText(text = l("Legendas", "Subtitles"), size = 20.sp, weight = FontWeight.Black)
        AppText(
            text = "${localizeTrackLabel(languageLabel)}  ·  ${localizeTrackLabel(channelLabel)}",
            size = 12.sp,
            weight = FontWeight.Medium,
            color = MultiFlixColors.TextSecondary
        )
        if (!available) {
            AppText(
                text = l("Este canal não tem legendas selecionáveis na fonte.", "This channel has no selectable subtitles on the source."),
                size = 13.sp,
                color = MultiFlixColors.TextMuted,
                lineHeight = 19.sp
            )
            AppButton(
                text = l("Fechar", "Close"),
                onClick = onClose,
                style = ButtonStyle.PRIMARY,
                focusRequester = closeFocus
            )
        } else {
            AppText(
                text = l("Escolha a legenda para este canal.", "Choose the subtitle for this channel."),
                size = 13.sp,
                color = MultiFlixColors.TextSecondary
            )
            SubtitleOptionRow(
                text = l("Português", "Portuguese"),
                selected = enabled,
                focusRequester = if (enabled) selectedFocus else null,
                onClick = { onSelect(true) }
            )
            SubtitleOptionRow(
                text = l("Desligado", "Off"),
                selected = !enabled,
                focusRequester = if (!enabled) selectedFocus else null,
                onClick = { onSelect(false) }
            )
            AppText(
                text = l("OK confirma  ·  Voltar fecha", "OK confirms  ·  Back closes"),
                size = 11.sp,
                color = MultiFlixColors.TextMuted
            )
        }
    }
}

@Composable
private fun SubtitleOptionRow(
    text: String,
    selected: Boolean,
    focusRequester: FocusRequester?,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) MultiFlixColors.SurfaceHigher else MultiFlixColors.SurfaceHigh)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    selected -> MultiFlixColors.Accent
                    else -> MultiFlixColors.Outline
                },
                shape = shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) MultiFlixColors.Accent else MultiFlixColors.TextMuted,
            modifier = Modifier.size(20.dp)
        )
        AppText(
            text = text,
            size = 14.sp,
            weight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            AppText(text = l("Atual", "Current"), size = 11.sp, weight = FontWeight.SemiBold, color = MultiFlixColors.AccentWarm)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Media helpers
// ---------------------------------------------------------------------------------------------

private fun buildMediaSourceFactory(): DefaultMediaSourceFactory {
    val dataSourceFactory = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(20_000)
        .setDefaultRequestProperties(
            mapOf(
                "Referer" to "https://plenoflu.com/",
                "User-Agent" to STREAM_USER_AGENT
            )
        )
    return DefaultMediaSourceFactory(dataSourceFactory)
}

private fun ResolvedStream.toMediaItem(): MediaItem {
    val builder = MediaItem.Builder().setUri(url)
    when (kind) {
        StreamKind.HLS -> builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        StreamKind.MP4 -> builder.setMimeType(MimeTypes.VIDEO_MP4)
        else -> Unit
    }
    val caption = captionUrl
    if (caption != null) {
        builder.setSubtitleConfigurations(
            listOf(
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(caption))
                    .setMimeType(MimeTypes.TEXT_VTT)
                    .setLanguage("pt")
                    .setLabel(l("Português", "Portuguese"))
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
            )
        )
    }
    return builder.build()
}

private fun playerErrorText(error: PlaybackException): String = when (error.errorCode) {
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
        l("A fonte recusou ou não encontrou o vídeo (${error.errorCodeName}). Escolha outro canal.", "The source refused or did not find the video (${error.errorCodeName}). Choose another channel.")
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
        l("Sem conexão com a fonte do vídeo. Verifique a internet e tente de novo.", "No connection to the video source. Check the internet and try again.")
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED ->
        l("O aparelho não conseguiu decodificar este vídeo. Escolha outro canal.", "The device could not decode this video. Choose another channel.")
    else -> l("Falha ao reproduzir este canal (${error.errorCodeName}).", "Failed to play this channel (${error.errorCodeName}).")
}
