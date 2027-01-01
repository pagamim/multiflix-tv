package com.application.multiflix.playback

import com.application.multiflix.i18n.l
import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Helper for the in-app player.
 *
 * It loads the active source's public playback page (the same HTTPS page the site serves for
 * embedding) in a locked-down WebView. The source's own player frame lists the channels and
 * resolves the selected channel through the page's own request. The app reads those answers
 * inside the page instead of asking the user to browse the site:
 * - HLS/MP4 answers go to Media3 ExoPlayer (native player).
 * - Embed-page answers (external player providers) are loaded by the source's own player frame;
 *   the helper shows only that player full-screen inside the app, with native overlays on top.
 *
 * Security policy:
 * - HTTPS is required; cleartext and mixed content are never allowed.
 * - Main-frame navigation stays on the playback page host; sub-frames are HTTPS only.
 * - The main script bridge is limited to the player origin and exposes no Android API.
 * - No file/content access, geolocation, camera or microphone permission, no TLS bypass.
 */
@SuppressLint("SetJavaScriptEnabled")
class SourceStreamSession(
    context: Context,
    private val pageUri: String
) {
    val container = FrameLayout(context)
    val webView: WebView = WebView(context)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _options = MutableStateFlow<StreamOptionsState>(StreamOptionsState.Loading)
    val options: StateFlow<StreamOptionsState> = _options.asStateFlow()
    private val _embedState = MutableStateFlow<EmbedState>(EmbedState.Idle)
    val embedState: StateFlow<EmbedState> = _embedState.asStateFlow()

    /** Increments when the video of the embed player reports that it ended (autoplay trigger). */
    private val _embedEnded = MutableStateFlow(0)
    val embedEnded: StateFlow<Int> = _embedEnded.asStateFlow()

    /** True after the provider player reports its main video playing; reset on each embed start. */
    private val _embedPlaying = MutableStateFlow(false)
    val embedPlaying: StateFlow<Boolean> = _embedPlaying.asStateFlow()

    /** Time/duration/paused state of the provider's main video (for the native OSD and seeking). */
    private val _embedStatus = MutableStateFlow<EmbedStatus?>(null)
    val embedStatus: StateFlow<EmbedStatus?> = _embedStatus.asStateFlow()

    /** Caption and audio tracks exposed by the provider's main HTML5 video. */
    private val _embedTracks = MutableStateFlow(EmbedTracks())
    val embedTracks: StateFlow<EmbedTracks> = _embedTracks.asStateFlow()

    /** True when a request URL of the current embed load points at a Cloudflare challenge host. */
    private val _embedChallenge = MutableStateFlow(false)
    val embedChallenge: StateFlow<Boolean> = _embedChallenge.asStateFlow()

    private var replyProxy: JavaScriptReplyProxy? = null

    /** Reply proxy of the frame that owns the main video (media commands go to that frame). */
    private var mediaProxy: JavaScriptReplyProxy? = null
    private val pending = mutableMapOf<String, CompletableDeferred<StreamResult>>()
    private var optionsTimeout: Job? = null
    private var embedTimeout: Job? = null
    private var frameRecoveryJob: Job? = null

    /** Id of the player frame instance that sent the newest message. */
    private var activeFrameId: String? = null

    /** Channel id whose embed player is being opened (repeated if the page replaces its frame). */
    private var embedChannelId: String? = null
    private val supported: Boolean =
        WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)

    private val pageOrigin: String? = runCatching {
        val uri = Uri.parse(pageUri)
        if (uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
            "https://${uri.host}"
        } else {
            null
        }
    }.getOrNull()

    private val allowedMainHosts: Set<String> = buildSet {
        val host = runCatching { Uri.parse(pageUri).host }.getOrNull()?.lowercase()
        if (!host.isNullOrBlank()) {
            add(host)
            if (host.startsWith("www.")) add(host.removePrefix("www.")) else add("www.$host")
        }
    }

    init {
        if (!supported) {
            _options.value = StreamOptionsState.Error(
                l("Este aparelho não tem os recursos de WebView necessários para o player integrado. Atualize o Android System WebView.", "This device lacks the WebView features needed for the built-in player. Update Android System WebView.")
            )
        } else {
            webView.apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    setGeolocationEnabled(false)
                    blockNetworkImage = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                    mediaPlaybackRequiresUserGesture = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    setSupportZoom(false)
                    builtInZoomControls = false
                    displayZoomControls = false
                    userAgentString = userAgentString + " MultiFlixTV/1.0"
                }
                // WebSettings.setSafeBrowsingEnabled is API 26+; the compat call is feature-checked.
                if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
                    WebSettingsCompat.setSafeBrowsingEnabled(settings, true)
                }
                isFocusable = false
                isFocusableInTouchMode = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                container.isFocusable = false
                container.isFocusableInTouchMode = false
                container.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                setBackgroundColor(android.graphics.Color.BLACK)
                webChromeClient = object : WebChromeClient() {
                    override fun onPermissionRequest(request: PermissionRequest?) {
                        request?.deny()
                    }

                    override fun onGeolocationPermissionsShowPrompt(
                        origin: String?,
                        callback: GeolocationPermissions.Callback?
                    ) {
                        callback?.invoke(origin, false, false)
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val uri = request?.url ?: return true
                        val scheme = uri.scheme?.lowercase()
                        if (request.isForMainFrame) {
                            if (scheme != "https") return true
                            return uri.host?.lowercase() !in allowedMainHosts
                        }
                        return scheme != "https" && scheme != "about"
                    }

                    // Read-only observation of the request URL host/path; the request is
                    // returned unchanged (null = continue normally). Used only to explain a
                    // provider that stays black because of a Cloudflare challenge.
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val uri = request?.url
                        if (uri != null && isCloudflareChallengeUrl(uri.host, uri.path)) {
                            if (!_embedChallenge.value) {
                                Log.d(TAG, "challenge host detected host=${uri.host}")
                                _embedChallenge.value = true
                            }
                        }
                        return null
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        if (request?.isForMainFrame == true) {
                            val detail = error?.description?.toString().orEmpty()
                            failOptions(
                                if (detail.isBlank()) l("Falha ao carregar a página da fonte.", "Failed to load the source page.")
                                else l("Falha ao carregar a página da fonte: $detail", "Failed to load the source page: $detail")
                            )
                        }
                    }

                    override fun onReceivedHttpError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        errorResponse: WebResourceResponse?
                    ) {
                        val code = errorResponse?.statusCode ?: 0
                        if (code < 400) return
                        val uri = request?.url ?: return
                        val path = uri.path.orEmpty()
                        val isPlayerFrame = uri.host.equals(PLENOFLU_HOST, ignoreCase = true) &&
                            (path.startsWith("/movie/") || path.startsWith("/tvshow/"))
                        if (request.isForMainFrame || isPlayerFrame) {
                            Log.d(TAG, "http error $code for $uri")
                            failOptions(l("A fonte do player respondeu HTTP $code.", "The player source returned HTTP $code."))
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        clearPageFocus()
                    }

                    override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                        failOptions(l("O processo da página da fonte foi encerrado. Feche o player e abra de novo.", "The source page process ended. Close the player and open it again."))
                        return true
                    }
                }
            }
            container.addView(
                webView,
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            )
            runCatching {
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
            }
            WebViewCompat.addWebMessageListener(
                webView,
                BRIDGE_NAME,
                setOf(PLENOFLU_ORIGIN),
                object : WebViewCompat.WebMessageListener {
                    override fun onPostMessage(
                        view: WebView,
                        message: WebMessageCompat,
                        sourceOrigin: Uri,
                        isMainFrame: Boolean,
                        reply: JavaScriptReplyProxy
                    ) {
                        if (sourceOrigin.scheme?.lowercase() != "https") return
                        if (!sourceOrigin.host.equals(PLENOFLU_HOST, ignoreCase = true)) return
                        val data = message.data ?: return
                        replyProxy = reply
                        handleMessage(data)
                    }
                }
            )
            WebViewCompat.addDocumentStartJavaScript(webView, IFRAME_SCRIPT, setOf(PLENOFLU_ORIGIN))
            if (pageOrigin != null) {
                WebViewCompat.addDocumentStartJavaScript(webView, MAIN_SCRIPT, setOf(pageOrigin))
            }
            // Passive end-of-video observer for the provider's own player frame (autoplay).
            // Only "ended" events of a main video (>= MIN_ENDED_VIDEO_SECONDS) are accepted.
            runCatching {
                WebViewCompat.addWebMessageListener(
                    webView,
                    MEDIA_BRIDGE_NAME,
                    setOf("*"),
                    object : WebViewCompat.WebMessageListener {
                        override fun onPostMessage(
                            view: WebView,
                            message: WebMessageCompat,
                            sourceOrigin: Uri,
                            isMainFrame: Boolean,
                            reply: JavaScriptReplyProxy
                        ) {
                            if (sourceOrigin.scheme?.lowercase() != "https") return
                            val data = message.data ?: return
                            if (handleMediaMessage(data, isMainFrame)) mediaProxy = reply
                        }
                    }
                )
            }.onFailure { Log.d(TAG, "media bridge unavailable: ${it.message}") }
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, MEDIA_SCRIPT, setOf("*"))
            }.onFailure { Log.d(TAG, "media script unavailable: ${it.message}") }
            startOptionsTimeout()
            loadPage()
        }
    }

    /**
     * Keeps the hidden helper page out of Android focus so D-pad keys always reach the Compose
     * player UI. WebView can re-enable focus when content loads, so call this when overlays open.
     */
    fun clearPageFocus() {
        if (!supported) return
        runCatching {
            webView.isFocusable = false
            webView.isFocusableInTouchMode = false
            webView.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            container.isFocusable = false
            container.isFocusableInTouchMode = false
            container.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            if (webView.isFocused) webView.clearFocus()
            if (container.isFocused) container.clearFocus()
            // Provider players often focus a DOM element (for example #player) after load.
            // That focus can swallow D-pad key events even when the Android views are not focusable.
            webView.evaluateJavascript(
                "(function(){try{var a=document.activeElement;if(a&&a.blur){a.blur();}if(document.body&&document.body.focus){try{document.body.focus();}catch(e){}}}catch(e){}})()",
                null
            )
        }
    }


    /** Enables images only while the source's own player is on screen. */
    fun setEmbedMode(active: Boolean) {
        if (!supported) return
        runCatching { webView.settings.blockNetworkImage = !active }
        clearPageFocus()
    }

    /** Makes the source's player frame fill the page (hides the rest of the page). */
    fun showSourceStage() {
        if (!supported) return
        clearPageFocus()
        runCatching {
            webView.evaluateJavascript(
                "(function(){try{return !!(window.__pftShowStage&&window.__pftShowStage());}catch(e){return false;}})()",
                null
            )
        }
    }

    /**
     * Asks the player frame to open an embed channel with the source's own flow (the same click
     * handler as the site). The source page then mounts the provider's player inside its frame.
     */
    fun startEmbed(channelId: String) {
        clearPageFocus()
        _embedPlaying.value = false
        _embedStatus.value = null
        _embedTracks.value = EmbedTracks()
        _embedChallenge.value = false
        mediaProxy = null
        val proxy = replyProxy
        if (proxy == null) {
            _embedState.value = EmbedState.Failed(l("A página da fonte ainda está carregando. Aguarde e tente de novo.", "The source page is still loading. Wait and try again."))
            return
        }
        embedTimeout?.cancel()
        embedChannelId = channelId
        _embedState.value = EmbedState.Starting
        val payload = buildJsonObject {
            put("cmd", "embed")
            put("id", channelId)
        }.toString()
        scope.launch {
            runCatching { proxy.postMessage(payload) }.onFailure {
                _embedState.value = EmbedState.Failed(l("Não foi possível falar com a página da fonte. Tente de novo.", "Could not talk to the source page. Try again."))
            }
        }
        embedTimeout = scope.launch {
            delay(EMBED_TIMEOUT_MS)
            if (_embedState.value is EmbedState.Starting) {
                _embedState.value = EmbedState.Failed(
                    l("A fonte demorou para abrir o player deste canal. Tente de novo ou escolha outro canal.", "The source took too long to open this channel player. Try again or choose another channel.")
                )
            }
        }
    }

    /** Removes the embed player from the source frame and resets the source selector. */
    fun stopEmbed() {
        embedTimeout?.cancel()
        frameRecoveryJob?.cancel()
        embedChannelId = null
        _embedPlaying.value = false
        _embedStatus.value = null
        _embedTracks.value = EmbedTracks()
        _embedChallenge.value = false
        mediaProxy = null
        _embedState.value = EmbedState.Idle
        val proxy = replyProxy ?: return
        val payload = buildJsonObject { put("cmd", "embed-stop") }.toString()
        scope.launch { runCatching { proxy.postMessage(payload) } }
    }

    /** Reloads the source page and asks for the channel list again. */
    fun retry() {
        if (!supported) return
        embedTimeout?.cancel()
        frameRecoveryJob?.cancel()
        embedChannelId = null
        activeFrameId = null
        _embedPlaying.value = false
        _embedStatus.value = null
        _embedTracks.value = EmbedTracks()
        _embedChallenge.value = false
        mediaProxy = null
        _embedState.value = EmbedState.Idle
        _options.value = StreamOptionsState.Loading
        replyProxy = null
        startOptionsTimeout()
        loadPage()
    }

    /** Asks the page for the stream of [channelId] and waits for its answer. */
    suspend fun getStream(channelId: String): StreamResult {
        val proxy = replyProxy
            ?: return StreamResult.Failure(l("A página da fonte ainda está carregando. Aguarde um instante e tente de novo.", "The source page is still loading. Wait a moment and try again."))
        val deferred = CompletableDeferred<StreamResult>()
        pending.remove(channelId)?.complete(StreamResult.Failure(l("Pedido substituído.", "Request replaced.")))
        pending[channelId] = deferred
        val payload = buildJsonObject {
            put("cmd", "play")
            put("id", channelId)
        }.toString()
        scope.launch {
            runCatching { proxy.postMessage(payload) }
                .onFailure { pending.remove(channelId)?.complete(StreamResult.Failure(l("Não foi possível falar com a página da fonte. Tente de novo.", "Could not talk to the source page. Try again."))) }
        }
        val result = withTimeoutOrNull(STREAM_TIMEOUT_MS) { deferred.await() }
        pending.remove(channelId)
        return result ?: StreamResult.Failure(l("A fonte demorou para responder. Tente de novo.", "The source took too long to respond. Try again."))
    }

    fun destroy() {
        scope.cancel()
        pending.values.forEach { it.complete(StreamResult.Failure("Player fechado.")) }
        pending.clear()
        optionsTimeout?.cancel()
        embedTimeout?.cancel()
        frameRecoveryJob?.cancel()
        runCatching { webView.stopLoading() }
        runCatching { webView.loadUrl("about:blank") }
        runCatching { container.removeAllViews() }
        runCatching { webView.destroy() }
    }

    private fun loadPage() {
        runCatching { webView.loadUrl(pageUri) }
    }

    private fun startOptionsTimeout() {
        optionsTimeout?.cancel()
        optionsTimeout = scope.launch {
            delay(OPTIONS_TIMEOUT_MS)
            if (_options.value is StreamOptionsState.Loading) {
                _options.value = StreamOptionsState.Error(
                    l("A fonte demorou para listar os canais. Verifique a conexão e tente de novo.", "The source took too long to list the channels. Check the connection and try again.")
                )
            }
        }
    }

    private fun failOptions(message: String) {
        optionsTimeout?.cancel()
        if (_options.value is StreamOptionsState.Loading) {
            _options.value = StreamOptionsState.Error(message)
        }
        if (_embedState.value is EmbedState.Starting) {
            embedTimeout?.cancel()
            _embedState.value = EmbedState.Failed(message)
        }
        frameRecoveryJob?.cancel()
        embedChannelId = null
        _embedPlaying.value = false
        _embedStatus.value = null
        _embedTracks.value = EmbedTracks()
        _embedChallenge.value = false
        mediaProxy = null
        val snapshot = pending.values.toList()
        pending.clear()
        snapshot.forEach { it.complete(StreamResult.Failure(message)) }
    }

    /**
     * Validates the messages of the provider player frame: playback state (playing/ended) and
     * the main video status (time/dur/paused). Ads and live streams (duration < 90 s or not
     * finite) are ignored. Returns true when the message came from the main-video frame.
     */
    private fun handleMediaMessage(raw: String, isMainFrame: Boolean): Boolean {
        val tracks = parseEmbedTracks(raw)
        if (tracks != null) {
            _embedTracks.value = tracks
            return true
        }
        val status = parseEmbedStatus(raw)
        if (status != null) {
            _embedStatus.value = status
            return true
        }
        val event = parseEmbedMediaEvent(raw)
        if (event == null) {
            Log.d(TAG, "media message ignored main=$isMainFrame")
            return false
        }
        val duration = event.durationSeconds.toLong()
        if (event.playing) {
            Log.d(TAG, "media playing dur=$duration main=$isMainFrame")
            _embedPlaying.value = true
        } else {
            Log.d(TAG, "media ended dur=$duration main=$isMainFrame")
            _embedPlaying.value = false
            _embedEnded.value += 1
        }
        return true
    }

    /** Sends a relative seek command (seconds) to the provider frame that owns the main video. */
    fun seekEmbed(deltaSeconds: Int) {
        val target = mediaProxy ?: return
        val payload = buildJsonObject {
            put("cmd", "seek")
            put("delta", deltaSeconds)
        }.toString()
        scope.launch { runCatching { target.postMessage(payload) } }
    }

    /** Pauses or resumes the provider's main video (used while the seek overlay previews). */
    fun setEmbedPaused(paused: Boolean) {
        val target = mediaProxy ?: return
        val payload = buildJsonObject {
            put("cmd", "setpaused")
            put("paused", paused)
        }.toString()
        scope.launch { runCatching { target.postMessage(payload) } }
    }

    /**
     * Seeks the provider's main video to an absolute position (seconds) and either resumes
     * playback or keeps it paused (the state remembered when the seek overlay opened).
     */
    fun seekEmbedTo(positionSeconds: Double, resume: Boolean) {
        val target = mediaProxy ?: return
        val safe = if (positionSeconds.isFinite()) positionSeconds.coerceAtLeast(0.0) else 0.0
        val payload = buildJsonObject {
            put("cmd", "seekto")
            put("time", safe)
            put("play", resume)
        }.toString()
        scope.launch { runCatching { target.postMessage(payload) } }
    }

    /** Toggles play/pause of the provider's main video. */
    fun toggleEmbed() {
        val target = mediaProxy ?: return
        val payload = buildJsonObject { put("cmd", "toggle") }.toString()
        scope.launch { runCatching { target.postMessage(payload) } }
    }

    /** Asks the provider frame for a fresh time/paused status. */
    fun requestEmbedStatus() {
        val target = mediaProxy ?: return
        val payload = buildJsonObject { put("cmd", "status") }.toString()
        scope.launch { runCatching { target.postMessage(payload) } }
    }

    /** Asks the provider frame for its caption and audio track lists. */
    fun requestEmbedTracks() {
        val target = mediaProxy ?: return
        val payload = buildJsonObject { put("cmd", "tracks") }.toString()
        scope.launch { runCatching { target.postMessage(payload) } }
    }

    /** Selects a caption track by index, or -1 to turn captions off. */
    fun setEmbedTextTrack(index: Int) {
        val target = mediaProxy ?: return
        val payload = buildJsonObject {
            put("cmd", "settext")
            put("index", index)
        }.toString()
        scope.launch { runCatching { target.postMessage(payload) } }
    }

    /** Selects an audio track by index when the browser exposes the audio track list. */
    fun setEmbedAudioTrack(index: Int) {
        val target = mediaProxy ?: return
        val payload = buildJsonObject {
            put("cmd", "setaudio")
            put("index", index)
        }.toString()
        scope.launch { runCatching { target.postMessage(payload) } }
    }

    /**
     * The source page can replace its player frame once right after it loads (a new
     * frame-ready arrives). Commands sent to the old frame (a pending channel request or the
     * embed command of an autoplay start) are then lost. Repeat them once for the current
     * frame as soon as it sends its own channel list, so its scripts are ready.
     */
    private fun resendPendingToFrame() {
        val pendingPlay = pending.keys.toList()
        val embedId = embedChannelId?.takeIf { _embedState.value is EmbedState.Starting }
        if (pendingPlay.isEmpty() && embedId == null) return
        frameRecoveryJob?.cancel()
        frameRecoveryJob = scope.launch {
            delay(FRAME_RESEND_DELAY_MS)
            val target = replyProxy ?: return@launch
            pendingPlay.forEach { id ->
                if (pending.containsKey(id)) {
                    val payload = buildJsonObject {
                        put("cmd", "play")
                        put("id", id)
                    }.toString()
                    runCatching { target.postMessage(payload) }
                }
            }
            if (embedId != null && _embedState.value is EmbedState.Starting && embedChannelId == embedId) {
                val payload = buildJsonObject {
                    put("cmd", "embed")
                    put("id", embedId)
                }.toString()
                runCatching { target.postMessage(payload) }
            }
        }
    }

    private fun handleMessage(raw: String) {
        val message = parseFrameMessage(raw) ?: return
        val fid = message.fid
        if (message.type == "frame-ready") {
            if (fid != null) activeFrameId = fid
        } else if (fid != null) {
            if (activeFrameId == null) {
                activeFrameId = fid
            } else if (fid != activeFrameId) {
                // A player frame that the page already replaced.
                Log.d(TAG, "stale frame message type=${message.type} fid=$fid")
                return
            }
        }
        Log.d(TAG, "bridge message type=${message.type}")
        when (message.type) {
            "options" -> {
                optionsTimeout?.cancel()
                val languages = message.languages.filter { it.channels.isNotEmpty() }
                _options.value = if (languages.isNotEmpty()) {
                    StreamOptionsState.Ready(languages)
                } else {
                    StreamOptionsState.Error(
                        message.error?.takeIf { it.isNotBlank() }
                            ?: l("A fonte não listou canais para este conteúdo.", "The source did not list channels for this content.")
                    )
                }
                resendPendingToFrame()
            }
            "stream" -> {
                val id = message.id ?: return
                val url = message.url.orEmpty()
                Log.d(
                    TAG,
                    "stream id=$id kind=${streamKindOf(url)} host=${runCatching { Uri.parse(url).host }.getOrNull()} caption=${message.caption != null}"
                )
                pending.remove(id)?.complete(resolvedStreamFrom(message))
            }
            "stream-error" -> {
                val id = message.id ?: return
                pending.remove(id)?.complete(
                    StreamResult.Failure(
                        message.message?.takeIf { it.isNotBlank() } ?: l("A fonte recusou este canal. Escolha outro.", "The source refused this channel. Choose another one.")
                    )
                )
            }
            "embed-ready" -> {
                embedTimeout?.cancel()
                embedChannelId = null
                if (_embedState.value is EmbedState.Starting) {
                    _embedState.value = EmbedState.Ready
                }
            }
            "embed-error" -> {
                embedTimeout?.cancel()
                embedChannelId = null
                _embedPlaying.value = false
                _embedStatus.value = null
        _embedTracks.value = EmbedTracks()
                mediaProxy = null
                if (_embedState.value is EmbedState.Starting) {
                    _embedState.value = EmbedState.Failed(
                        message.message?.takeIf { it.isNotBlank() }
                            ?: l("A fonte não abriu o player deste canal. Escolha outro canal.", "The source did not open this channel player. Choose another channel.")
                    )
                }
            }
        }
    }

    companion object {
        const val PLENOFLU_HOST = "plenoflu.com"
        const val PLENOFLU_ORIGIN = "https://plenoflu.com"
        private const val TAG = "PFTPlayer"
        private const val BRIDGE_NAME = "MultiFlixPlayer"
        private const val MEDIA_BRIDGE_NAME = "MultiFlixMedia"
        private const val OPTIONS_TIMEOUT_MS = 35_000L
        private const val STREAM_TIMEOUT_MS = 25_000L
        private const val EMBED_TIMEOUT_MS = 28_000L
        private const val FRAME_RESEND_DELAY_MS = 450L

        /**
         * Runs in the player frame (source player origin) before its own scripts.
         * It reads the channel list that the page itself renders, asks the page's own API for the
         * selected channel (the same request the page's click handler makes), and for embed
         * channels it uses the page's own channel click handler and shows the provider player
         * inside the source frame. Answers go to the app through the origin-limited bridge.
         */
        private val IFRAME_SCRIPT = """
            (function () {
              'use strict';
              if (window.__pftBridgeReady) return;
              window.__pftBridgeReady = true;

              // Random id of this frame instance, so the app ignores messages of a replaced frame.
              var FID = Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 8);

              function post(obj) {
                try {
                  if (window.MultiFlixPlayer && typeof window.MultiFlixPlayer.postMessage === 'function') {
                    obj.fid = FID;
                    window.MultiFlixPlayer.postMessage(JSON.stringify(obj));
                  }
                } catch (e) {}
              }

              function clean(t) { return String(t || '').replace(/\s+/g, ' ').trim(); }
              function textOf(el) { return el ? clean(el.textContent) : ''; }

              function channelsOf(container) {
                var out = [];
                var items = container ? container.querySelectorAll('.player_select_item') : [];
                for (var i = 0; i < items.length; i++) {
                  var id = items[i].getAttribute('data-id') || '';
                  if (!id) continue;
                  var label = textOf(items[i].querySelector('.player_select_name')) || ('Canal ' + (out.length + 1));
                  out.push({ id: id, label: label });
                }
                return out;
              }

              function collectOptions() {
                var containers = document.querySelectorAll('.players_select_items');
                var tabs = document.querySelectorAll('.select_language[data-target]');
                var languages = [];
                if (tabs.length > 0) {
                  for (var t = 0; t < tabs.length; t++) {
                    var target = tabs[t].getAttribute('data-target') || '';
                    var box = target ? document.querySelector('.players_select_items[data-target="' + target + '"]') : null;
                    var chans = channelsOf(box);
                    if (!chans.length) continue;
                    languages.push({ id: target || String(t + 1), label: textOf(tabs[t]) || ('Opção ' + (t + 1)), channels: chans });
                  }
                } else {
                  var single = '';
                  var selText = textOf(document.querySelector('.select_languages'));
                  if (/legendado/i.test(selText) && !/dublado/i.test(selText)) single = 'Legendado';
                  else if (/dublado/i.test(selText)) single = 'Dublado';
                  for (var i = 0; i < containers.length; i++) {
                    var list = channelsOf(containers[i]);
                    if (!list.length) continue;
                    languages.push({ id: containers[i].getAttribute('data-target') || '1', label: single || 'Dublado', channels: list });
                    break;
                  }
                }
                return languages;
              }

              function getToken() {
                if (window.TVSHOW_TOKEN) return String(window.TVSHOW_TOKEN);
                var scripts = document.querySelectorAll('script:not([src])');
                for (var i = 0; i < scripts.length; i++) {
                  var m = /player_token\s*:\s*['"]([^'"]+)['"]/.exec(scripts[i].textContent || '');
                  if (m) return m[1];
                }
                return '';
              }

              function errorText(xhr) {
                try {
                  var r = xhr && xhr.responseJSON;
                  if (r && r.data && r.data.errors) return String(r.data.errors);
                  if (r && r.message) return String(r.message);
                } catch (e) {}
                return 'A fonte recusou o pedido deste canal. Escolha outro.';
              }

              // Same caption mapping as the source page: two legacy ids point to files under /app/caption.
              function resolveCaption(raw) {
                if (raw == null || raw === '') return null;
                var cap = String(raw);
                var path = location.pathname || '';
                var movie = /^\/movie\/(\d+)/.exec(path);
                if (movie && cap === movie[1]) cap = '/app/caption/movie/' + movie[1] + '.vtt';
                var show = /^\/tvshow\/(\d+)/.exec(path);
                if (show && cap === show[1]) cap = '/app/caption/tvshow/' + show[1] + '/leg/s1e1.vtt';
                try { return new URL(cap, 'https://plenoflu.com').href; } catch (e) { return cap; }
              }

              function whenReady(fn) {
                if (document.readyState === 'loading') {
                  document.addEventListener('DOMContentLoaded', fn, { once: true });
                } else {
                  fn();
                }
              }

              function play(id) {
                whenReady(function () {
                  var attempts = 0;
                  function attempt() {
                    var token = getToken();
                    var jq = window.jQuery || window.$;
                    if (!token || !jq) {
                      attempts++;
                      if (attempts < 40) { setTimeout(attempt, 150); return; }
                      if (!token) { post({ type: 'stream-error', id: id, message: 'A fonte não informou o token do player.' }); }
                      else { post({ type: 'stream-error', id: id, message: 'A página da fonte não carregou o player.' }); }
                      return;
                    }
                    jq.ajax({
                      url: 'https://plenoflu.com/api',
                      method: 'POST',
                      dataType: 'json',
                      data: { action: 'getPlayer', video_id: id, player_token: token }
                    }).done(function (msg) {
                      try {
                        var d = msg && msg.data;
                        if (!d || !d.video_url) {
                          post({ type: 'stream-error', id: id, message: 'A fonte não retornou o vídeo deste canal.' });
                          return;
                        }
                        var url = String(d.video_url);
                        if (url.indexOf('http') !== 0) { try { url = atob(url); } catch (e) {} }
                        post({ type: 'stream', id: id, url: url, caption: resolveCaption(d.video_caption_url) });
                      } catch (e) {
                        post({ type: 'stream-error', id: id, message: 'Resposta inválida da fonte.' });
                      }
                    }).fail(function (xhr) {
                      post({ type: 'stream-error', id: id, message: errorText(xhr) });
                    });
                  }
                  attempt();
                });
              }

              function hideChrome() {
                try {
                  if (document.getElementById('pft-hide')) return;
                  var st = document.createElement('style');
                  st.id = 'pft-hide';
                  st.textContent = '.changeOptions,.changeEpisode,.seasonepisodeSelector,.player_loading{display:none!important}';
                  (document.head || document.documentElement).appendChild(st);
                } catch (e) {}
              }

              function clearEmbed() {
                try {
                  var c = document.querySelector('.changeOptions');
                  if (c) c.click();
                  var infra = document.querySelector('.player_container .infra');
                  if (infra) infra.innerHTML = '';
                  var loading = document.querySelector('.player_loading');
                  if (loading) loading.remove();
                  window.rteamPlayerPending = false;
                } catch (e) {}
              }

              // Opens an embed channel with the page's own click handler. The source preroll
              // prompt is bypassed so the provider player mounts right away, then the helper
              // surface shows only that player (the app adds its own overlay controls).
              function startEmbedNow(id) {
                hideChrome();
                var rp = window.RteamPreroll;
                if (rp) {
                  rp.show = function (host, playContent) {
                    try { if (typeof playContent === 'function') playContent(); } catch (e) {}
                  };
                }
                var items = document.querySelectorAll('.player_select_item');
                var target = null;
                for (var i = 0; i < items.length; i++) {
                  if ((items[i].getAttribute('data-id') || '') === id) { target = items[i]; break; }
                }
                if (!target) {
                  post({ type: 'embed-error', id: id, message: 'Este canal não está mais disponível na página da fonte.' });
                  return;
                }
                clearEmbed();
                try { target.click(); } catch (e) {
                  post({ type: 'embed-error', id: id, message: 'Não foi possível abrir este canal.' });
                  return;
                }
                var tries = 0;
                var timer = setInterval(function () {
                  tries++;
                  var frame = document.querySelector('.player_container .infra iframe');
                  if (frame && (frame.getAttribute('src') || '')) {
                    clearInterval(timer);
                    post({ type: 'embed-ready', id: id });
                    return;
                  }
                  if (tries >= 60) {
                    clearInterval(timer);
                    post({ type: 'embed-error', id: id, message: 'A fonte não abriu o player deste canal. Tente de novo ou escolha outro canal.' });
                  }
                }, 300);
              }

              function startEmbed(id) {
                whenReady(function () { startEmbedNow(id); });
              }

              var timer = null;
              function sendOptionsNow() {
                var languages = collectOptions();
                if (!languages.length) return false;
                if (timer) { clearInterval(timer); timer = null; }
                post({ type: 'options', languages: languages });
                return true;
              }

              var tries = 0;
              function startPolling() {
                if (timer) return;
                tries = 0;
                timer = setInterval(function () {
                  tries++;
                  if (sendOptionsNow()) return;
                  if (tries >= 75) {
                    clearInterval(timer); timer = null;
                    post({ type: 'options', languages: [], error: 'A fonte não listou canais para este conteúdo.' });
                  }
                }, 400);
              }

              function onNativeMessage(event) {
                var data = event && event.data;
                if (!data || typeof data !== 'string') return;
                var cmd;
                try { cmd = JSON.parse(data); } catch (e) { return; }
                if (!cmd || typeof cmd.cmd !== 'string') return;
                if (cmd.cmd === 'play' && cmd.id) play(String(cmd.id));
                if (cmd.cmd === 'embed' && cmd.id) startEmbed(String(cmd.id));
                if (cmd.cmd === 'embed-stop') clearEmbed();
                if (cmd.cmd === 'options') sendOptionsNow();
              }

              var attachTries = 0;
              function attach() {
                if (!window.MultiFlixPlayer) return false;
                window.MultiFlixPlayer.onmessage = onNativeMessage;
                return true;
              }
              if (!attach()) {
                var attachTimer = setInterval(function () {
                  attachTries++;
                  if (attach() || attachTries > 50) clearInterval(attachTimer);
                }, 100);
              }

              post({ type: 'frame-ready' });
              if (document.readyState === 'loading') {
                document.addEventListener('DOMContentLoaded', startPolling);
              } else {
                startPolling();
              }
            })();
        """.trimIndent()

        /**
         * Passive end-of-video observer, injected in every frame (the provider player runs in
         * its own iframe). It only listens to the standard HTML video events and posts a small
         * message to the app; it does not touch the player, the page or its protection.
         */
        private val MEDIA_SCRIPT = """
            (function () {
              'use strict';
              if (window.__pftMediaHooked) return;
              window.__pftMediaHooked = true;

              // Provider pages sometimes draw their own back pill on top of the video
              // (embedded provider "Voltar" link). Hide only that chrome; playback is untouched.
              function hideProviderBack() {
                try {
                  if (document.getElementById('pft-hide-provider')) return;
                  var st = document.createElement('style');
                  st.id = 'pft-hide-provider';
                  st.textContent = 'a[onclick*="closePlayer"]{display:none!important}';
                  (document.head || document.documentElement).appendChild(st);
                } catch (e) {}
              }
              hideProviderBack();
              if (document.readyState === 'loading') {
                document.addEventListener('DOMContentLoaded', hideProviderBack, { once: true });
              }

              var mainVideo = null;
              var lastStatusAt = 0;
              var lastStatusKey = '';

              function mediaBridge() {
                var b = window.MultiFlixMedia;
                return (b && typeof b.postMessage === 'function') ? b : null;
              }

              function post(obj) {
                try {
                  var b = mediaBridge();
                  if (!b) return;
                  b.postMessage(JSON.stringify(obj));
                } catch (e) {}
              }

              function mainDuration(video) {
                if (!video || typeof video.duration !== 'number' || !isFinite(video.duration) || video.duration < 90) return -1;
                return video.duration;
              }

              function videoOf(event) {
                var t = event && event.target;
                if (!t || !t.tagName) return null;
                return String(t.tagName).toUpperCase() === 'VIDEO' ? t : null;
              }

              // Main video only (>= 90 s): ad clips and live streams are ignored on both events.
              function postPlaying(video) {
                if (!video || video.__pftPlayingPosted) return;
                if (video.paused || video.ended) return;
                var dur = mainDuration(video);
                if (dur < 0) return;
                video.__pftPlayingPosted = true;
                post({ pft: 'media', state: 'playing', dur: dur });
              }

              function postEnded(video) {
                if (!video || video.__pftEndPosted) return;
                video.__pftEndPosted = true;
                post({ pft: 'media', state: 'ended', dur: mainDuration(video) });
              }

              function postStatus(video, force) {
                if (!video) return;
                var dur = mainDuration(video);
                if (dur < 0) return;
                var now = Date.now();
                var time = (typeof video.currentTime === 'number' && isFinite(video.currentTime)) ? video.currentTime : 0;
                if (time < 0) time = 0;
                if (time > dur) time = dur;
                var paused = !!video.paused;
                var key = (paused ? 'p' : 'r') + Math.round(time);
                if (!force) {
                  if (now - lastStatusAt < 300) return;
                  if (paused && key === lastStatusKey && now - lastStatusAt < 1500) return;
                }
                lastStatusAt = now;
                lastStatusKey = key;
                post({ pft: 'media', state: 'status', time: time, dur: dur, paused: paused });
              }

              // Picks the largest video with a real duration (the provider's main video).
              function pickVideo() {
                var list = document.querySelectorAll('video');
                var best = null;
                var bestArea = -1;
                for (var i = 0; i < list.length; i++) {
                  var v = list[i];
                  if (mainDuration(v) < 0) continue;
                  var area = (v.clientWidth || 0) * (v.clientHeight || 0);
                  if (area > bestArea) { best = v; bestArea = area; }
                }
                return best;
              }

              function refreshMain() {
                var v = pickVideo();
                if (v) mainVideo = v;
                if (mainVideo && !document.contains(mainVideo)) mainVideo = null;
                return mainVideo;
              }

              document.addEventListener('playing', function (event) {
                var video = videoOf(event);
                if (!video) return;
                if (mainDuration(video) >= 0) mainVideo = video;
                postPlaying(video);
                postStatus(video, true);
              }, true);

              document.addEventListener('play', function (event) {
                var video = videoOf(event);
                if (video) postStatus(video, true);
              }, true);

              document.addEventListener('pause', function (event) {
                var video = videoOf(event);
                if (video) postStatus(video, true);
              }, true);

              document.addEventListener('seeked', function (event) {
                var video = videoOf(event);
                if (video) postStatus(video, true);
              }, true);

              document.addEventListener('ended', function (event) {
                var video = videoOf(event);
                if (video) postEnded(video);
              }, true);

              // Some players stop just before the media end and never fire 'ended'.
              document.addEventListener('timeupdate', function (event) {
                var video = videoOf(event);
                if (!video) return;
                postPlaying(video);
                postStatus(video, false);
                if (video.__pftEndPosted) return;
                var dur = mainDuration(video);
                if (dur < 0) return;
                if (!video.paused && !video.ended && video.currentTime >= dur - 0.35) {
                  postEnded(video);
                }
              }, true);

              function trackLabel(t, i, prefix) {
                var label = t ? String(t.label || t.language || '').replace(/\s+/g, ' ').trim() : '';
                return label || (prefix + ' ' + (i + 1));
              }

              function cleanLabel(value, max) {
                var out = String(value || '').replace(/\s+/g, ' ').trim();
                if (max > 0 && out.length > max) out = out.slice(0, max - 1) + '…';
                return out;
              }

              function jwInstance() {
                try {
                  if (typeof window.jwplayer === 'function') {
                    var jw = window.jwplayer();
                    if (jw && (jw.getCaptionsList || jw.getAudioTracks)) return jw;
                  }
                } catch (e) {}
                return null;
              }

              // Embedded player with a subtitle panel: exposes its state on window.__JW.SUB.
              function stellarSub() {
                try {
                  if (window.__JW && window.__JW.SUB) return { jw: window.__JW, sub: window.__JW.SUB };
                } catch (e) {}
                return null;
              }

              function stellarLabel(key) {
                var st = stellarSub();
                var sub = st ? st.sub : null;
                if (!key) return 'Legenda';
                if (key.indexOf('os:') === 0) {
                  var link = key.slice(3);
                  var results = (sub && sub.results) || [];
                  for (var i = 0; i < results.length; i++) {
                    if (String(results[i].SubDownloadLink || '') === link) {
                      return results[i].SubFileName || results[i].LanguageName || 'Legenda';
                    }
                  }
                  var tail = link.replace(/^https?:\/\//, '').replace(/[?#].*$/, '').split('/').pop();
                  return tail || 'Legenda';
                }
                if (key.indexOf('def:') === 0) {
                  var d = sub && sub.defaultSubs ? sub.defaultSubs[Number(key.slice(4))] : null;
                  if (d) return d.label || d.lang || d.language || key;
                  return key;
                }
                if (key === 'custom' && sub && sub.customSub) return sub.customSub.label || 'Legenda';
                return key;
              }

              function collectStellarTracks() {
                var text = [];
                var st = stellarSub();
                if (!st) return text;
                var activeKey = String(st.sub.activeKey || 'off');
                var limit = 8;
                var seen = {};
                function add(key, label) {
                  if (!key || key === 'off' || seen[key]) return;
                  seen[key] = true;
                  text.push({ index: text.length, key: key, label: cleanLabel(label || 'Legenda', 34), active: key === activeKey });
                }
                var menu = window.__ccMenu || document.querySelector('.jw-menu');
                var addedFromDom = false;
                if (menu) {
                  var rows = menu.querySelectorAll('.jw-row[data-key], .jw-result[data-key]');
                  for (var i = 0; i < rows.length; i++) {
                    var el = rows[i];
                    var key = el.getAttribute('data-key') || '';
                    if (!key || key === 'off') continue;
                    var isResult = String(el.className || '').indexOf('jw-result') >= 0;
                    if (isResult && text.length >= limit) continue;
                    var nameEl = el.querySelector('.jw-r-name') || el.querySelector('.jw-row-label');
                    add(key, nameEl ? nameEl.textContent : key);
                    addedFromDom = true;
                  }
                }
                if (!addedFromDom) {
                  var defs = st.sub.defaultSubs || [];
                  for (var d = 0; d < defs.length; d++) {
                    var def = defs[d] || {};
                    add('def:' + d, def.label || def.lang || def.language || ('Legenda ' + (d + 1)));
                  }
                  var results = st.sub.results || [];
                  for (var r = 0; r < results.length && r < limit; r++) {
                    var res = results[r] || {};
                    add('os:' + String(res.SubDownloadLink || ''), res.SubFileName || res.LanguageName || 'Legenda');
                  }
                }
                if (st.sub.customSub) add('custom', st.sub.customSub.label || 'Legenda');
                if (activeKey !== 'off' && !seen[activeKey]) {
                  // Active track from a saved preference or a search not yet rendered: keep it
                  // first so OK cycles to the listed alternatives instead of turning CC off.
                  text.unshift({ index: 0, key: activeKey, label: cleanLabel(stellarLabel(activeKey), 34), active: true });
                  for (var ti = 0; ti < text.length; ti++) text[ti].index = ti;
                }
                return text;
              }

              // Real tracks exposed by the running provider player: standard HTML5 lists,
              // JW Player API (captions/audio) or the embedded player subtitle panel.
              function collectTracks(v) {
                var text = [];
                var audio = [];
                try {
                  if (v && v.textTracks) {
                    for (var i = 0; i < v.textTracks.length; i++) {
                      var tt = v.textTracks[i];
                      var kind = tt && tt.kind ? String(tt.kind) : '';
                      if (kind && kind !== 'subtitles' && kind !== 'captions') continue;
                      text.push({ index: i, label: trackLabel(tt, text.length, 'Legenda'), active: !!tt && tt.mode === 'showing' });
                    }
                  }
                } catch (e) {}
                try {
                  if (v && v.audioTracks) {
                    for (var j = 0; j < v.audioTracks.length; j++) {
                      var at = v.audioTracks[j];
                      audio.push({ index: j, label: trackLabel(at, j, 'Audio'), active: !!at && !!at.enabled });
                    }
                  }
                } catch (e) {}
                if (!text.length || !audio.length) {
                  var jw = jwInstance();
                  if (jw) {
                    if (!text.length && jw.getCaptionsList) {
                      try {
                        var caps = jw.getCaptionsList() || [];
                        var curCap = jw.getCurrentCaptions ? jw.getCurrentCaptions() : -1;
                        for (var c = 0; c < caps.length; c++) {
                          var cap = caps[c] || {};
                          var cid = String(cap.id == null ? '' : cap.id).toLowerCase();
                          if (!cid || cid === 'off') continue;
                          text.push({ index: c, label: cleanLabel(cap.label || cap.name || ('Legenda ' + (c + 1)), 30), active: c === curCap });
                        }
                      } catch (e) {}
                    }
                    if (!audio.length && jw.getAudioTracks) {
                      try {
                        var auds = jw.getAudioTracks() || [];
                        var curAudio = jw.getCurrentAudioTrack ? jw.getCurrentAudioTrack() : -1;
                        for (var a = 0; a < auds.length; a++) {
                          var aud = auds[a] || {};
                          audio.push({ index: a, label: cleanLabel(aud.name || aud.label || aud.language || ('Audio ' + (a + 1)), 24), active: a === curAudio });
                        }
                      } catch (e) {}
                    }
                  }
                }
                if (!text.length) text = collectStellarTracks();
                return { text: text, audio: audio };
              }

              function postTracks(v) {
                var t = collectTracks(v);
                post({ pft: 'media', state: 'tracks', text: t.text, audio: t.audio });
              }

              // Clicks a row of the provider's own subtitle panel.
              function clickProviderRow(key) {
                var els = document.querySelectorAll('.jw-menu [data-key]');
                for (var i = 0; i < els.length; i++) {
                  if (els[i].getAttribute('data-key') === key) {
                    try { els[i].click(); return true; } catch (e) { return false; }
                  }
                }
                return false;
              }

              // Native keyboard-mode controls: standard <video> play/pause/currentTime/tracks.
              function onCommand(event) {
                var data = event && event.data;
                if (typeof data !== 'string') return;
                var cmd;
                try { cmd = JSON.parse(data); } catch (e) { return; }
                if (!cmd || typeof cmd.cmd !== 'string') return;
                var v = refreshMain();
                if (cmd.cmd === 'tracks') {
                  if (v) postTracks(v);
                  else post({ pft: 'media', state: 'tracks', text: [], audio: [] });
                } else if (cmd.cmd === 'settext' && v) {
                  var wanted = Number(cmd.index);
                  if (!isFinite(wanted)) wanted = -1;
                  var textDone = false;
                  try {
                    var stdText = false;
                    if (v.textTracks) {
                      for (var t0 = 0; t0 < v.textTracks.length; t0++) {
                        var tt0 = v.textTracks[t0];
                        var kind0 = tt0 && tt0.kind ? String(tt0.kind) : '';
                        if (!kind0 || kind0 === 'subtitles' || kind0 === 'captions') stdText = true;
                      }
                    }
                    if (stdText) {
                      for (var i = 0; i < v.textTracks.length; i++) {
                        var tt = v.textTracks[i];
                        var kind = tt && tt.kind ? String(tt.kind) : '';
                        if (kind && kind !== 'subtitles' && kind !== 'captions') continue;
                        tt.mode = (i === wanted) ? 'showing' : 'disabled';
                      }
                      textDone = true;
                    }
                  } catch (e) {}
                  if (!textDone) {
                    var jwT = jwInstance();
                    if (jwT && typeof jwT.setCurrentCaptions === 'function') {
                      try { jwT.setCurrentCaptions(wanted < 0 ? 0 : wanted); textDone = true; } catch (e) {}
                    }
                  }
                  if (!textDone) {
                    var list = collectStellarTracks();
                    var key = 'off';
                    if (wanted >= 0 && wanted < list.length) key = list[wanted].key;
                    textDone = clickProviderRow(key);
                  }
                  postTracks(v);
                  setTimeout(function () { try { postTracks(v); } catch (e) {} }, 600);
                } else if (cmd.cmd === 'setaudio' && v) {
                  var wantedAudio = Number(cmd.index);
                  if (!isFinite(wantedAudio)) wantedAudio = 0;
                  var audioDone = false;
                  try {
                    if (v.audioTracks && v.audioTracks.length) {
                      for (var j = 0; j < v.audioTracks.length; j++) {
                        v.audioTracks[j].enabled = (j === wantedAudio);
                      }
                      audioDone = true;
                    }
                  } catch (e) {}
                  if (!audioDone) {
                    var jwA = jwInstance();
                    if (jwA && typeof jwA.setCurrentAudioTrack === 'function') {
                      try { jwA.setCurrentAudioTrack(wantedAudio); audioDone = true; } catch (e) {}
                    }
                  }
                  postTracks(v);
                  setTimeout(function () { try { postTracks(v); } catch (e) {} }, 600);
                } else if (cmd.cmd === 'seek' && v) {
                  var delta = Number(cmd.delta) || 0;
                  var dur = mainDuration(v);
                  if (dur < 0) return;
                  var target = (Number(v.currentTime) || 0) + delta;
                  if (target < 0) target = 0;
                  if (target > dur - 0.5) target = dur - 0.5;
                  try { v.currentTime = target; } catch (e) {}
                  postStatus(v, true);
                } else if (cmd.cmd === 'setpaused' && v) {
                  try {
                    if (cmd.paused) {
                      v.pause();
                    } else {
                      var pp = v.play();
                      if (pp && typeof pp.catch === 'function') pp.catch(function () {});
                    }
                  } catch (e) {}
                  setTimeout(function () { postStatus(v, true); }, 150);
                } else if (cmd.cmd === 'seekto' && v) {
                  var seekTarget = Number(cmd.time);
                  var seekDur = mainDuration(v);
                  if (!isFinite(seekTarget) || seekDur < 0) return;
                  if (seekTarget < 0) seekTarget = 0;
                  if (seekTarget > seekDur - 0.5) seekTarget = seekDur - 0.5;
                  try { v.currentTime = seekTarget; } catch (e) {}
                  try {
                    if (cmd.play) {
                      var p2 = v.play();
                      if (p2 && typeof p2.catch === 'function') p2.catch(function () {});
                    } else {
                      v.pause();
                    }
                  } catch (e) {}
                  postStatus(v, true);
                  setTimeout(function () { postStatus(v, true); }, 400);
                } else if (cmd.cmd === 'toggle' && v) {
                  try {
                    if (v.paused) {
                      var p = v.play();
                      if (p && typeof p.catch === 'function') p.catch(function () {});
                    } else {
                      v.pause();
                    }
                  } catch (e) {}
                  setTimeout(function () { postStatus(v, true); }, 120);
                } else if (cmd.cmd === 'status' && v) {
                  postStatus(v, true);
                }
              }

              var attachTries = 0;
              function attach() {
                var b = mediaBridge();
                if (!b) return false;
                try { b.onmessage = onCommand; } catch (e) { return false; }
                return true;
              }
              if (!attach()) {
                var attachTimer = setInterval(function () {
                  attachTries++;
                  if (attach() || attachTries > 60) clearInterval(attachTimer);
                }, 100);
              }

              // Keeps the frame proxy fresh (even while paused) and posts status when a video appears.
              setInterval(function () {
                var v = refreshMain();
                if (v) postStatus(v, false);
              }, 500);
            })();
        """.trimIndent()

        /**
         * Runs in the source playback page (main frame) before its own scripts. When an embed
         * channel is on screen, it hides everything on the page except the player frame and
         * stretches that frame over the whole screen.
         */
        private val MAIN_SCRIPT = """
            (function () {
              'use strict';
              window.__pftShowStage = function () {
                try {
                  var frame = document.querySelector('#playcontainer iframe.metaframe') ||
                              document.querySelector('#playcontainer iframe') ||
                              document.querySelector('.dooplay_player iframe') ||
                              document.querySelector('iframe[src*="plenoflu.com"]');
                  if (!frame) return false;
                  var node = frame;
                  while (node && node !== document.body && node.parentNode) {
                    var parent = node.parentNode;
                    var child = parent.firstElementChild;
                    while (child) {
                      if (child !== node) { child.style.setProperty('display', 'none', 'important'); }
                      child = child.nextElementSibling;
                    }
                    parent.style.setProperty('overflow', 'visible', 'important');
                    parent.style.setProperty('transform', 'none', 'important');
                    parent.style.setProperty('filter', 'none', 'important');
                    parent.style.setProperty('contain', 'none', 'important');
                    node = parent;
                  }
                  document.documentElement.style.setProperty('overflow', 'hidden', 'important');
                  if (document.body) {
                    document.body.style.setProperty('overflow', 'hidden', 'important');
                    document.body.style.setProperty('background', '#000', 'important');
                  }
                  frame.style.setProperty('position', 'fixed', 'important');
                  frame.style.setProperty('top', '0', 'important');
                  frame.style.setProperty('left', '0', 'important');
                  frame.style.setProperty('width', '100vw', 'important');
                  frame.style.setProperty('height', '100vh', 'important');
                  frame.style.setProperty('max-width', 'none', 'important');
                  frame.style.setProperty('z-index', '2147483000', 'important');
                  frame.style.setProperty('background', '#000', 'important');
                  frame.style.setProperty('border', '0', 'important');
                  return true;
                } catch (e) { return false; }
              };
            })();
        """.trimIndent()
    }
}
