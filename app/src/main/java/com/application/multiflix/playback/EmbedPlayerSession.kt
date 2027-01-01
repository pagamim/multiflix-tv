package com.application.multiflix.playback

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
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
import com.application.multiflix.i18n.l
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface EmbedPlaybackState {
    data object Loading : EmbedPlaybackState
    data object Ready : EmbedPlaybackState
    data class Error(val message: String) : EmbedPlaybackState
}

/**
 * Minimal locked-down WebView session for public embed player pages.
 * Only the selected HTTPS embed host may load in the main frame; sub-frames are HTTPS/about.
 */
@SuppressLint("SetJavaScriptEnabled")
class EmbedPlayerSession(
    context: Context,
    private val embedUrl: String
) {
    val container = FrameLayout(context)
    val webView = WebView(context)

    private val _state = MutableStateFlow<EmbedPlaybackState>(EmbedPlaybackState.Loading)
    val state: StateFlow<EmbedPlaybackState> = _state.asStateFlow()

    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private val _challenge = MutableStateFlow(false)
    val challenge: StateFlow<Boolean> = _challenge.asStateFlow()

    private val allowedMainHosts: Set<String> = buildSet {
        val host = runCatching { Uri.parse(embedUrl).host }.getOrNull()?.lowercase()
        if (!host.isNullOrBlank()) {
            add(host)
            if (host.startsWith("www.")) add(host.removePrefix("www.")) else add("www.$host")
        }
    }

    @Volatile
    private var destroyed = false

    init {
        container.setBackgroundColor(Color.BLACK)
        container.isFocusable = false
        container.isFocusableInTouchMode = false
        container.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        container.addView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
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
                cacheMode = WebSettings.LOAD_DEFAULT
                mediaPlaybackRequiresUserGesture = false
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                userAgentString = browserLikeUserAgent(userAgentString)
            }
            // WebSettings.setSafeBrowsingEnabled is API 26+; the compat call is feature-checked.
            if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
                WebSettingsCompat.setSafeBrowsingEnabled(settings, true)
            }
            isFocusable = false
            isFocusableInTouchMode = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            setBackgroundColor(Color.BLACK)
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

                override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                    result?.cancel()
                    return true
                }

                override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                    result?.cancel()
                    return true
                }

                override fun onJsPrompt(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    defaultValue: String?,
                    result: JsPromptResult?
                ): Boolean {
                    result?.cancel()
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val uri = request?.url
                    if (uri != null && isCloudflareChallengeUrl(uri.host, uri.path) && !_challenge.value) {
                        Log.d(TAG, "challenge host detected host=${uri.host}")
                        _challenge.value = true
                    }
                    return null
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return true
                    val scheme = uri.scheme?.lowercase()
                    if (request.isForMainFrame) {
                        if (scheme != "https") return true
                        return uri.host?.lowercase() !in allowedMainHosts
                    }
                    return scheme != "https" && scheme != "about"
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (!destroyed) _state.value = EmbedPlaybackState.Loading
                    _playing.value = false
                    clearPageFocus()
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    clearPageFocus()
                    if (!destroyed && _state.value !is EmbedPlaybackState.Error) {
                        _state.value = EmbedPlaybackState.Ready
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        val detail = error?.description?.toString().orEmpty()
                        fail(
                            if (detail.isBlank()) {
                                l("Não foi possível carregar o vídeo.", "Could not load the video.")
                            } else {
                                l("Não foi possível carregar o vídeo: $detail", "Could not load the video: $detail")
                            }
                        )
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?
                ) {
                    val code = errorResponse?.statusCode ?: return
                    if (request?.isForMainFrame == true && code >= 400) {
                        fail(l("O servidor respondeu HTTP $code.", "The server returned HTTP $code."))
                    }
                }

                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                    fail(l("O leitor de vídeo reiniciou. Tente novamente.", "The video player restarted. Please try again."))
                    return true
                }
            }
        }
        runCatching {
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        }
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
                        val playing = parseLiveMediaPlaying(data) ?: return
                        _playing.value = playing
                    }
                }
            )
        }.onFailure { Log.d(TAG, "live media bridge unavailable: ${it.message}") }
        runCatching {
            WebViewCompat.addDocumentStartJavaScript(webView, LIVE_MEDIA_SCRIPT, setOf("*"))
        }.onFailure { Log.d(TAG, "live media script unavailable: ${it.message}") }
        // Challenge-only helper: Turnstile checkbox confirmation and the interstitial's own
        // "proceed" button. It never runs on ordinary pages and never reads or forges tokens.
        runCatching {
            WebViewCompat.addDocumentStartJavaScript(webView, CHALLENGE_SCRIPT, setOf("*"))
        }.onFailure { Log.d(TAG, "challenge script unavailable: ${it.message}") }
        clearPageFocus()
        if (embedUrl.startsWith("https://", ignoreCase = true)) {
            webView.loadUrl(embedUrl)
        } else {
            fail(l("Endereço de vídeo sem HTTPS.", "Video address without HTTPS."))
        }
    }

    fun reload() {
        if (destroyed || !embedUrl.startsWith("https://", ignoreCase = true)) return
        _playing.value = false
        _challenge.value = false
        _state.value = EmbedPlaybackState.Loading
        webView.loadUrl(embedUrl)
    }

    /** Keeps D-pad focus in Compose and blurs any DOM element the page may have focused. */
    fun clearPageFocus() {
        if (destroyed) return
        runCatching {
            webView.isFocusable = false
            webView.isFocusableInTouchMode = false
            webView.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            if (webView.isFocused) webView.clearFocus()
            webView.evaluateJavascript(
                "(function(){try{var a=document.activeElement;if(a&&a.blur){a.blur();}if(document.body&&document.body.focus){try{document.body.focus();}catch(e){}}}catch(e){}})()",
                null
            )
        }
    }

    private fun fail(message: String) {
        if (!destroyed) _state.value = EmbedPlaybackState.Error(message)
        clearPageFocus()
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        runCatching { webView.stopLoading() }
        runCatching { webView.loadUrl("about:blank") }
        runCatching { webView.removeAllViews() }
        runCatching { webView.destroy() }
        runCatching { container.removeAllViews() }
    }

    companion object {
        private const val TAG = "MFVLiveEmbed"
        private const val MEDIA_BRIDGE_NAME = "MultiFlixLiveMedia"

        /**
         * Passive live-video observer injected into every frame. It reports only the play state
         * of the largest <video> (live HLS has an infinite/NaN duration, so it is not filtered
         * by the on-demand observer's 90 s rule).
         */
        private val LIVE_MEDIA_SCRIPT = """
            (function () {
              'use strict';
              if (window.__mfLiveMediaHooked) return;
              window.__mfLiveMediaHooked = true;
              var last = null;
              var lastAt = 0;
              function bridge() {
                var b = window.MultiFlixLiveMedia;
                return (b && typeof b.postMessage === 'function') ? b : null;
              }
              function post(playing, video) {
                var now = Date.now();
                if (last === playing && now - lastAt < 900) return;
                last = playing;
                lastAt = now;
                try {
                  var b = bridge();
                  if (!b) return;
                  b.postMessage(JSON.stringify({
                    mf: 'media',
                    playing: playing,
                    ct: (video && typeof video.currentTime === 'number') ? video.currentTime : 0
                  }));
                } catch (e) {}
              }
              function pickVideo() {
                var list = document.querySelectorAll('video');
                var best = null;
                var bestArea = -1;
                for (var i = 0; i < list.length; i++) {
                  var v = list[i];
                  var area = (v.clientWidth || 0) * (v.clientHeight || 0);
                  if (area > bestArea) { best = v; bestArea = area; }
                }
                return best || (list.length ? list[0] : null);
              }
              function check() {
                var v = pickVideo();
                if (!v) return;
                var playing = !v.paused && !v.ended && (v.currentTime > 0 || v.readyState >= 2);
                post(playing, v);
              }
              try {
                ['playing', 'play', 'timeupdate', 'pause', 'ended', 'waiting', 'loadeddata'].forEach(function (ev) {
                  document.addEventListener(ev, function (e) {
                    var v = e && e.target;
                    if (v && String(v.tagName).toUpperCase() === 'VIDEO') check();
                  }, true);
                });
              } catch (e) {}
              setInterval(check, 700);
              check();
            })();
        """.trimIndent()

        /**
         * Challenge-only confirmation helper. It runs only on Cloudflare Turnstile frames or
         * challenge interstitial pages, clicks the standard confirmation checkbox once, and
         * clicks the interstitial's own proceed button once the challenge enables it.
         */
        private val CHALLENGE_SCRIPT = """
            (function () {
              'use strict';
              if (window.__mfChallengeHooked) return;
              window.__mfChallengeHooked = true;
              var host = String(location.hostname || '').toLowerCase();
              var cfSuffix = '.challenges.cloudflare.com';
              var cfFrame = host === 'challenges.cloudflare.com' ||
                (host.length > cfSuffix.length && host.slice(-cfSuffix.length) === cfSuffix);
              function isChallengePage() {
                try {
                  if (cfFrame) return true;
                  if (document.getElementById('bypass-button')) return true;
                  if (String(location.pathname || '').indexOf('/cdn-cgi/challenge') === 0) return true;
                  var scripts = document.querySelectorAll('script[src]');
                  for (var i = 0; i < scripts.length; i++) {
                    if (String(scripts[i].src).indexOf('challenges.cloudflare.com/turnstile') >= 0) return true;
                  }
                } catch (e) {}
                return false;
              }
              if (!isChallengePage()) return;
              var clicked = false;
              function confirmChallenge() {
                try {
                  var proceed = document.getElementById('bypass-button');
                  if (proceed && !proceed.disabled) {
                    proceed.click();
                    return;
                  }
                  if (clicked) return;
                  var box = document.querySelector('input[type="checkbox"], [role="checkbox"]');
                  if (!box) return;
                  clicked = true;
                  var r = box.getBoundingClientRect();
                  var x = r.left + r.width / 2;
                  var y = r.top + r.height / 2;
                  try { box.click(); } catch (e) {}
                  try {
                    ['pointerdown', 'mousedown', 'pointerup', 'mouseup', 'click'].forEach(function (t) {
                      box.dispatchEvent(new MouseEvent(t, {
                        bubbles: true, cancelable: true, view: window, clientX: x, clientY: y
                      }));
                    });
                  } catch (e) {}
                } catch (e) {}
              }
              var tries = 0;
              var timer = setInterval(function () {
                tries++;
                confirmChallenge();
                if (tries > 150) clearInterval(timer);
              }, 700);
              confirmChallenge();
            })();
        """.trimIndent()
    }
}
