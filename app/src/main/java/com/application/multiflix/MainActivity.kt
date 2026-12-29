package com.application.multiflix

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.application.multiflix.ui.LocalAppContainer
import com.application.multiflix.ui.auth.AuthGate
import com.application.multiflix.ui.theme.MultiFlixColors
import com.application.multiflix.ui.theme.MultiFlixTheme

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        // Coming back to the app refreshes visible screens quietly when their data is stale.
        (application as MultiFlixApp).container.signalRefresh()
        // Dev app: re-check the 24h trial / subscription entitlement on resume.
        (application as MultiFlixApp).container.authRepository.refreshEntitlement()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWatchNextIntent(intent)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val handler = (application as MultiFlixApp).container.playerDpadKeyHandler
        if (isPlayerDpadKey(event.keyCode)) {
            val handled = handler?.invoke(event)
            Log.d("PFTPlayer", "dpad key=${event.keyCode} action=${event.action} hasHandler=${handler != null} handled=$handled")
            if (handled == true) return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isPlayerDpadKey(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER -> true
        else -> false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val container = (application as MultiFlixApp).container
        handleWatchNextIntent(intent)
        setContent {
            MultiFlixTheme {
                CompositionLocalProvider(LocalAppContainer provides container) {
                    Box(modifier = Modifier.fillMaxSize().background(MultiFlixColors.Background)) {
                        AuthGate()
                    }
                }
            }
        }
    }

    /** Opens the details page of a title tapped in the Google TV / Android TV Watch Next row. */
    private fun handleWatchNextIntent(intent: Intent?) {
        val id = intent?.getStringExtra(EXTRA_WATCH_NEXT_ITEM_ID)?.trim().orEmpty()
        if (id.isEmpty()) return
        Log.d("MultiFlixWatchNext", "intent open id=$id")
        (application as MultiFlixApp).container.openFromWatchNext(id)
        intent?.removeExtra(EXTRA_WATCH_NEXT_ITEM_ID)
    }

    companion object {
        const val EXTRA_WATCH_NEXT_ITEM_ID = "com.application.multiflix.extra.WATCH_NEXT_ITEM_ID"
    }
}
