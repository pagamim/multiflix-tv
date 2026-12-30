package com.application.multiflix.playback

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.view.ViewGroup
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
                safeBrowsingEnabled = true
                setGeolocationEnabled(false)
                cacheMode = WebSettings.LOAD_DEFAULT
                mediaPlaybackRequiresUserGesture = false
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                userAgentString = userAgentString + " MultiFlixTV/1.0"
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
        clearPageFocus()
        if (embedUrl.startsWith("https://", ignoreCase = true)) {
            webView.loadUrl(embedUrl)
        } else {
            fail(l("Endereço de vídeo sem HTTPS.", "Video address without HTTPS."))
        }
    }

    fun reload() {
        if (destroyed || !embedUrl.startsWith("https://", ignoreCase = true)) return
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
}
