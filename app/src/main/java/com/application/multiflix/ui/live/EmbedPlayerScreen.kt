package com.application.multiflix.ui.live

import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.application.multiflix.data.live.LiveEmbedItem
import com.application.multiflix.data.live.LiveProvider
import com.application.multiflix.data.live.LiveStream
import com.application.multiflix.i18n.AppStrings
import com.application.multiflix.i18n.l
import com.application.multiflix.playback.EmbedPlaybackState
import com.application.multiflix.playback.EmbedPlayerSession
import com.application.multiflix.playback.allowsAutoStartTap
import com.application.multiflix.playback.webViewVersionWarning
import com.application.multiflix.ui.LocalAppContainer
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.SmallBadge
import com.application.multiflix.ui.theme.MultiFlixColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

private const val MAX_FAILOVER_PROBE = 20
// Live embed auto-start (same timing as the movie/series auto-start path).
private const val LIVE_EMBED_AUTO_START_DELAY_MS = 2_500L
private const val LIVE_EMBED_AUTO_START_RETRY_MS = 4_000L
private const val LIVE_EMBED_AUTO_START_TAP_MS = 70L
private const val LIVE_EMBED_AUTO_START_TAPS = 2
private const val LIVE_EMBED_TAG = "MFVLiveEmbed"

private fun sendEmbedTouch(
    session: EmbedPlayerSession,
    action: Int,
    x: Float,
    y: Float,
    downTime: Long
) {
    val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
    runCatching { session.webView.dispatchTouchEvent(event) }
    event.recycle()
}

private fun initialProviderIndex(providers: List<LiveProvider>): Int {
    val eager = providers.indexOfFirst { it.playableStreams.isNotEmpty() }
    if (eager >= 0) return eager
    val any = providers.indexOfFirst { it.playable }
    return any.coerceAtLeast(0)
}

@Composable
fun EmbedPlayerScreen(
    items: List<LiveEmbedItem>,
    startIndex: Int,
    onClose: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = LocalView.current
    val container = LocalAppContainer.current
    val webViewWarning = remember(AppStrings.language) { webViewVersionWarning(context) }
    val playableIndices = remember(items) { items.indices.filter { items[it].playable } }
    var index by remember(items, startIndex) {
        val initial = startIndex.takeIf { items.getOrNull(it)?.playable == true }
            ?: playableIndices.firstOrNull()
            ?: 0
        mutableIntStateOf(initial.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    }
    val item = items.getOrNull(index)
    val providers = remember(item) { item?.providers.orEmpty() }

    var providerIndex by remember(index) { mutableIntStateOf(initialProviderIndex(providers)) }
    var streamIndex by remember(index) { mutableIntStateOf(0) }
    var reloadKey by remember(index) { mutableIntStateOf(0) }
    var panelMode by remember(index) { mutableStateOf(EmbedPanelMode.NONE) }
    var panelRow by remember(index) { mutableIntStateOf(0) }
    var listSelection by remember(index) { mutableIntStateOf(0) }
    var overlayVisible by remember(index) { mutableStateOf(true) }
    var overlayTick by remember(index) { mutableIntStateOf(0) }
    var resolvingProvider by remember(index) { mutableStateOf<Int?>(null) }
    var failoverInFlight by remember(index) { mutableStateOf(false) }
    val resolvedStreams = remember(index) { mutableStateMapOf<Int, List<LiveStream>>() }
    val failedProviders = remember(index) { mutableStateMapOf<Int, String>() }
    val triedUrls = remember(index) { mutableSetOf<String>() }
    val rootFocus = remember { FocusRequester() }

    val currentProvider = providers.getOrNull(providerIndex)
    val currentStreams = resolvedStreams[providerIndex] ?: currentProvider?.playableStreams.orEmpty()
    val selectedStreamIndex = streamIndex.coerceIn(0, (currentStreams.size - 1).coerceAtLeast(0))
    val stream = currentStreams.getOrNull(selectedStreamIndex)
    val resolvingCurrent = resolvingProvider == providerIndex ||
        (currentProvider?.needsResolve == true && resolvedStreams[providerIndex] == null && !failedProviders.containsKey(providerIndex))

    val session = remember(item?.id, providerIndex, stream?.url, reloadKey) {
        stream?.let { EmbedPlayerSession(context, it.url) }
    }
    DisposableEffect(session) {
        onDispose { session?.destroy() }
    }
    val fallbackState = remember(session) {
        MutableStateFlow<EmbedPlaybackState>(
            EmbedPlaybackState.Error(l("Sem servidor HTTPS disponível.", "No HTTPS server available."))
        )
    }
    val fallbackPlaying = remember(session) { MutableStateFlow(false) }
    val stateFlow = session?.state ?: fallbackState
    val playingFlow = session?.playing ?: fallbackPlaying
    val playbackState by stateFlow.collectAsState()
    val playing by playingFlow.collectAsState()

    var timedOut by remember(session, reloadKey) { mutableStateOf(false) }
    LaunchedEffect(session, playbackState, reloadKey) {
        timedOut = false
        if (playbackState is EmbedPlaybackState.Loading) {
            delay(25_000)
            timedOut = true
        }
    }
    val providerError = if (stream == null) {
        failedProviders[providerIndex] ?: if (currentProvider?.playable == true) null
        else l("Sem servidor HTTPS disponível.", "No HTTPS server available.")
    } else null
    val rawPlaybackError = if (stream != null) (playbackState as? EmbedPlaybackState.Error)?.message else null
    val timeoutError = if (timedOut && stream != null) {
        l("O vídeo demorou demasiado a carregar.", "The video took too long to load.")
    } else null
    val errorMessage = providerError ?: rawPlaybackError ?: timeoutError

    DisposableEffect(Unit) {
        container.playerDpadKeyHandler = { nativeEvent -> view.dispatchKeyEvent(nativeEvent) }
        onDispose {
            if (container.playerDpadKeyHandler != null) container.playerDpadKeyHandler = null
        }
    }
    DisposableEffect(playbackState, index, providerIndex, selectedStreamIndex) {
        session?.clearPageFocus()
        onDispose { }
    }

    LaunchedEffect(index, providerIndex) {
        val provider = providers.getOrNull(providerIndex) ?: return@LaunchedEffect
        val available = resolvedStreams[providerIndex] ?: provider.playableStreams
        if (available.isEmpty() && provider.needsResolve) {
            resolvingProvider = providerIndex
            val streams = try {
                container.liveDirectoryRepository.resolveStreams(provider)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            resolvingProvider = null
            if (streams.isEmpty()) {
                failedProviders[providerIndex] = l("Sem streams disponíveis neste link.", "No streams available on this link.")
            } else {
                failedProviders.remove(providerIndex)
                resolvedStreams[providerIndex] = streams
                streamIndex = 0
                reloadKey++
            }
        } else if (available.isNotEmpty()) {
            failedProviders.remove(providerIndex)
        }
    }

    LaunchedEffect(session) {
        stream?.url?.let { triedUrls.add(it) }
    }

    // Live embed auto-start parity with movies/series: the provider player mounts paused on
    // its poster. Once the page is ready and the passive media observer has not reported the
    // main video playing, tap the center once or twice. Turnstile/cloudflare embed hosts are
    // never tapped automatically.
    LaunchedEffect(
        session, playbackState, playing, stream?.url, index, providerIndex,
        selectedStreamIndex, panelMode
    ) {
        if (session == null) return@LaunchedEffect
        if (playbackState !is EmbedPlaybackState.Ready || playing) return@LaunchedEffect
        if (panelMode != EmbedPanelMode.NONE) return@LaunchedEffect
        val url = stream?.url ?: return@LaunchedEffect
        if (!allowsAutoStartTap(url)) return@LaunchedEffect
        delay(LIVE_EMBED_AUTO_START_DELAY_MS)
        for (attempt in 1..LIVE_EMBED_AUTO_START_TAPS) {
            if (playing || panelMode != EmbedPanelMode.NONE) break
            val width = session.container.width
            val height = session.container.height
            if (width <= 0 || height <= 0) break
            val centerX = width * 0.5f
            val centerY = height * 0.5f
            Log.d(LIVE_EMBED_TAG, "auto-start tap attempt=$attempt")
            val downTime = SystemClock.uptimeMillis()
            sendEmbedTouch(session, MotionEvent.ACTION_DOWN, centerX, centerY, downTime)
            try {
                delay(LIVE_EMBED_AUTO_START_TAP_MS)
            } finally {
                runCatching {
                    sendEmbedTouch(session, MotionEvent.ACTION_UP, centerX, centerY, downTime)
                }
                session.clearPageFocus()
                runCatching { rootFocus.requestFocus() }
            }
            if (attempt < LIVE_EMBED_AUTO_START_TAPS && !playing) {
                delay(LIVE_EMBED_AUTO_START_RETRY_MS)
            }
        }
    }

    fun selectProvider(target: Int, closePanel: Boolean) {
        if (target !in providers.indices) return
        providerIndex = target
        streamIndex = 0
        triedUrls.clear()
        failoverInFlight = false
        reloadKey++
        overlayVisible = true
        overlayTick++
        if (closePanel) panelMode = EmbedPanelMode.NONE
    }

    fun selectStream(target: Int, closePanel: Boolean) {
        val list = currentStreams
        if (target !in list.indices) return
        streamIndex = target
        triedUrls.clear()
        triedUrls.add(list[target].url)
        failoverInFlight = false
        reloadKey++
        overlayVisible = true
        overlayTick++
        if (closePanel) panelMode = EmbedPanelMode.NONE
    }

    suspend fun tryNextAlternative() {
        if (failoverInFlight) return
        stream?.url?.let { triedUrls.add(it) }
        val known = mutableListOf<Pair<Int, Int>>()
        var lazyProvider: Int? = null
        providers.forEachIndexed { pi, provider ->
            val list = resolvedStreams[pi] ?: provider.playableStreams
            if (list.isNotEmpty()) {
                list.forEachIndexed { si, candidate ->
                    if (candidate.playable && candidate.url !in triedUrls) known += pi to si
                }
            } else if (provider.needsResolve && !failedProviders.containsKey(pi) && pi !in resolvedStreams.keys && lazyProvider == null) {
                lazyProvider = pi
            }
        }

        fun streamsOf(pi: Int): List<LiveStream> =
            resolvedStreams[pi] ?: providers.getOrNull(pi)?.playableStreams.orEmpty()

        suspend fun fastestHealthy(candidates: List<Pair<Int, Int>>): Pair<Int, Int>? {
            if (candidates.isEmpty()) return null
            val probes = try {
                container.liveDirectoryRepository.probeStreams(
                    candidates.map { (pi, si) -> streamsOf(pi)[si] }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            val byUrl = probes.associateBy { it.url }
            return candidates
                .mapNotNull { position ->
                    val url = streamsOf(position.first).getOrNull(position.second)?.url ?: return@mapNotNull null
                    val probe = byUrl[url] ?: return@mapNotNull null
                    if (probe.healthy) position to probe.elapsedMs else null
                }
                .minByOrNull { it.second }
                ?.first
        }

        fun activateKnown(target: Pair<Int, Int>) {
            providerIndex = target.first
            streamIndex = target.second
            failedProviders.remove(target.first)
            reloadKey++
            overlayVisible = true
            overlayTick++
        }

        val healthy = fastestHealthy(known.take(MAX_FAILOVER_PROBE))
        if (healthy != null) {
            activateKnown(healthy)
            return
        }

        val lazyIndex = lazyProvider
        if (lazyIndex != null) {
            failoverInFlight = true
            val provider = providers.getOrNull(lazyIndex)
            resolvingProvider = lazyIndex
            val streams = try {
                if (provider != null) container.liveDirectoryRepository.resolveStreams(provider) else emptyList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            resolvingProvider = null
            if (streams.isEmpty()) {
                failedProviders[lazyIndex] = l("Sem streams disponíveis neste link.", "No streams available on this link.")
                failoverInFlight = false
                tryNextAlternative()
                return
            }
            failedProviders.remove(lazyIndex)
            resolvedStreams[lazyIndex] = streams
            val resolvedCandidates = streams.mapIndexedNotNull { si, candidate ->
                if (candidate.playable && candidate.url !in triedUrls) lazyIndex to si else null
            }
            val target = fastestHealthy(resolvedCandidates.take(MAX_FAILOVER_PROBE))
                ?: resolvedCandidates.firstOrNull()
            if (target != null) activateKnown(target)
            failoverInFlight = false
            return
        }

        if (known.isNotEmpty()) {
            activateKnown(known.first())
        }
    }

    LaunchedEffect(errorMessage, stream?.url, index) {
        if (errorMessage != null) {
            delay(50)
            tryNextAlternative()
        }
    }

    fun openPanel() {
        panelMode = EmbedPanelMode.ROWS
        panelRow = 0
        listSelection = providerIndex
        overlayVisible = true
        overlayTick++
    }

    BackHandler {
        when (panelMode) {
            EmbedPanelMode.NONE -> onClose()
            EmbedPanelMode.ROWS -> panelMode = EmbedPanelMode.NONE
            else -> panelMode = EmbedPanelMode.ROWS
        }
    }

    LaunchedEffect(panelMode, index, stream?.url, reloadKey) {
        delay(60)
        runCatching { rootFocus.requestFocus() }
        session?.clearPageFocus()
    }

    LaunchedEffect(overlayVisible, overlayTick, index, panelMode, playbackState) {
        if (overlayVisible && panelMode == EmbedPanelMode.NONE && playbackState is EmbedPlaybackState.Ready) {
            delay(5_000)
            overlayVisible = false
        }
    }

    fun stepItem(direction: Int) {
        if (playableIndices.size <= 1) return
        val currentPos = playableIndices.indexOf(index).let { if (it < 0) 0 else it }
        val nextPos = (currentPos + direction + playableIndices.size) % playableIndices.size
        index = playableIndices[nextPos]
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown,
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> true
                        else -> false
                    }
                }
                val repeat = event.nativeKeyEvent.repeatCount > 0
                if (panelMode != EmbedPanelMode.NONE) {
                    val mode = panelMode
                    when (event.key) {
                        Key.DirectionUp -> {
                            if (!repeat) {
                                if (mode == EmbedPanelMode.ROWS) {
                                    panelRow = (panelRow + 1) % 2
                                } else {
                                    val count = if (mode == EmbedPanelMode.LINKS) providers.size else currentStreams.size
                                    if (count > 0) listSelection = (listSelection - 1 + count) % count
                                }
                            }
                            true
                        }
                        Key.DirectionDown -> {
                            if (!repeat) {
                                if (mode == EmbedPanelMode.ROWS) {
                                    panelRow = (panelRow + 1) % 2
                                } else {
                                    val count = if (mode == EmbedPanelMode.LINKS) providers.size else currentStreams.size
                                    if (count > 0) listSelection = (listSelection + 1) % count
                                }
                            }
                            true
                        }
                        Key.DirectionLeft -> {
                            if (!repeat) {
                                if (mode == EmbedPanelMode.ROWS && panelRow == 0) {
                                    if (providers.size > 1) {
                                        selectProvider((providerIndex - 1 + providers.size) % providers.size, closePanel = false)
                                    }
                                } else if (mode == EmbedPanelMode.ROWS && panelRow == 1) {
                                    if (currentStreams.size > 1) {
                                        selectStream((selectedStreamIndex - 1 + currentStreams.size) % currentStreams.size, closePanel = false)
                                    }
                                }
                            }
                            true
                        }
                        Key.DirectionRight -> {
                            if (!repeat) {
                                if (mode == EmbedPanelMode.ROWS && panelRow == 0) {
                                    if (providers.size > 1) {
                                        selectProvider((providerIndex + 1) % providers.size, closePanel = false)
                                    }
                                } else if (mode == EmbedPanelMode.ROWS && panelRow == 1) {
                                    if (currentStreams.size > 1) {
                                        selectStream((selectedStreamIndex + 1) % currentStreams.size, closePanel = false)
                                    }
                                }
                            }
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (!repeat) {
                                if (mode == EmbedPanelMode.ROWS) {
                                    if (panelRow == 0) {
                                        panelMode = EmbedPanelMode.LINKS
                                        listSelection = providerIndex
                                    } else if (currentStreams.isNotEmpty()) {
                                        panelMode = EmbedPanelMode.STREAMS
                                        listSelection = selectedStreamIndex
                                    }
                                } else if (mode == EmbedPanelMode.LINKS) {
                                    selectProvider(listSelection.coerceIn(0, (providers.size - 1).coerceAtLeast(0)), closePanel = true)
                                } else if (mode == EmbedPanelMode.STREAMS) {
                                    selectStream(listSelection.coerceIn(0, (currentStreams.size - 1).coerceAtLeast(0)), closePanel = true)
                                }
                            }
                            true
                        }
                        else -> false
                    }
                } else {
                    when (event.key) {
                        Key.DirectionLeft -> {
                            if (!repeat) stepItem(-1)
                            true
                        }
                        Key.DirectionRight -> {
                            if (!repeat) stepItem(1)
                            true
                        }
                        Key.DirectionUp -> {
                            if (!repeat) openPanel()
                            true
                        }
                        Key.DirectionDown -> {
                            if (!repeat) openPanel()
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (!repeat) {
                                if (errorMessage != null) {
                                    triedUrls.clear()
                                    reloadKey++
                                } else {
                                    overlayVisible = !overlayVisible
                                    overlayTick++
                                }
                            }
                            true
                        }
                        else -> false
                    }
                }
            }
    ) {
        if (session != null) {
            // Recreate the AndroidView host when the session changes (Link/Stream switch):
            // the old WebView is destroyed with its container, so it must not stay attached.
            key(session) {
                AndroidView(
                    factory = { session.container },
                    update = { session.clearPageFocus() },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (errorMessage == null && (session == null || playbackState is EmbedPlaybackState.Loading)) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    color = MultiFlixColors.Accent,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp)
                )
                AppText(
                    text = l("A carregar o vídeo…", "Loading video…"),
                    size = 12.sp,
                    color = MultiFlixColors.TextSecondary,
                    maxLines = 1
                )
            }
        }

        if (overlayVisible && panelMode == EmbedPanelMode.NONE && errorMessage == null) {
            val subtitle = listOfNotNull(
                item?.subtitle,
                currentProvider?.let { liveProviderLabel(providerIndex) },
                stream?.let(::liveStreamLabel) ?: if (resolvingCurrent) l("A carregar…", "Loading…") else null
            ).filter { it.isNotBlank() }.joinToString(" · ")
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCC05070C))
                    .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                AppText(
                    text = item?.title ?: l("Ao vivo", "Live"),
                    size = 17.sp,
                    weight = FontWeight.Bold,
                    maxLines = 1
                )
                if (subtitle.isNotEmpty()) {
                    AppText(
                        text = subtitle,
                        size = 12.sp,
                        color = MultiFlixColors.TextSecondary,
                        maxLines = 1
                    )
                }
                AppText(
                    text = l("Baixo: opções · OK: ecrã · Esq/Dir: outro · Voltar: sair", "Down: options · OK: screen · Left/Right: next · Back: exit"),
                    size = 10.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            }
        }

        if (errorMessage != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(600.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xE605070C))
                    .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                SmallBadge(
                    text = l("Falha no vídeo", "Video failed"),
                    background = MultiFlixColors.Error
                )
                AppText(
                    text = item?.title ?: l("Ao vivo", "Live"),
                    size = 17.sp,
                    weight = FontWeight.Bold,
                    maxLines = 1
                )
                AppText(
                    text = errorMessage,
                    size = 13.sp,
                    color = MultiFlixColors.Error,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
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
                AppText(
                    text = l("OK: tentar de novo · Baixo: opções · Esq/Dir: outro · Voltar: sair", "OK: try again · Down: options · Left/Right: next · Back: exit"),
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp
                )
            }
        }

        EmbedOptionsPanel(
            mode = panelMode,
            title = item?.title,
            providers = providers,
            providerIndex = providerIndex,
            streams = currentStreams,
            selectedStreamIndex = selectedStreamIndex,
            activeRow = panelRow,
            listSelection = listSelection,
            resolving = resolvingCurrent,
            resolveMessage = failedProviders[providerIndex],
            onSelectProvider = { target -> selectProvider(target, closePanel = true) },
            onSelectStream = { target -> selectStream(target, closePanel = true) }
        )
    }
}
