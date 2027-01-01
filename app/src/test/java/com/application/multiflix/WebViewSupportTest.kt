package com.application.multiflix

import com.application.multiflix.playback.MIN_WEBVIEW_MAJOR
import com.application.multiflix.playback.parseWebViewMajorVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebViewSupportTest {

    @Test
    fun webViewMajorVersionComesFromTheVersionPrefix() {
        assertEquals(106, parseWebViewMajorVersion("106.0.5249.126"))
        assertEquals(88, parseWebViewMajorVersion("88.0.4324.181"))
        assertEquals(44, parseWebViewMajorVersion(" 44.0.2403.119 "))
        assertEquals(MIN_WEBVIEW_MAJOR, parseWebViewMajorVersion("$MIN_WEBVIEW_MAJOR.0.0.0"))
    }

    @Test
    fun unreadableWebViewVersionIsNull() {
        assertNull(parseWebViewMajorVersion(null))
        assertNull(parseWebViewMajorVersion(""))
        assertNull(parseWebViewMajorVersion("unknown"))
    }
}
