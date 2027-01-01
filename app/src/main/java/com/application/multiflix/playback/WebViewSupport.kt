package com.application.multiflix.playback

import android.content.Context
import android.os.Build
import androidx.webkit.WebViewCompat
import com.application.multiflix.i18n.l

/**
 * Minimum Android System WebView major version that supports the JavaScript bridges used by
 * the built-in embed players (document-start scripts and the web message listener).
 */
internal const val MIN_WEBVIEW_MAJOR = 88

/** Major version from a WebView package version name ("106.0.5249.126" -> 106), or null. */
internal fun parseWebViewMajorVersion(versionName: String?): Int? =
    versionName?.trim()?.substringBefore('.')?.toIntOrNull()

/**
 * Localized warning shown in the embed players when the installed WebView is older than
 * [MIN_WEBVIEW_MAJOR], or on Android 6/7 when the WebView version cannot be read.
 * Returns null when the WebView is new enough.
 */
internal fun webViewVersionWarning(context: Context): String? {
    val versionName = runCatching { WebViewCompat.getCurrentWebViewPackage(context) }.getOrNull()?.versionName
    val major = parseWebViewMajorVersion(versionName)
    val old = when {
        major != null -> major < MIN_WEBVIEW_MAJOR
        else -> Build.VERSION.SDK_INT < Build.VERSION_CODES.O
    }
    if (!old) return null
    val label = versionName?.trim().orEmpty()
    return if (label.isNotEmpty()) {
        l(
            "Android System WebView $label está desatualizado. Alguns canais podem não abrir. Atualize o Android System WebView nas definições do aparelho.",
            "Android System WebView $label is out of date. Some channels may not open. Update Android System WebView in the device settings."
        )
    } else {
        l(
            "O Android System WebView deste aparelho está desatualizado. Alguns canais podem não abrir. Atualize o Android System WebView nas definições do aparelho.",
            "This device's Android System WebView is out of date. Some channels may not open. Update Android System WebView in the device settings."
        )
    }
}
