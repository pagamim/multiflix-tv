package com.application.multiflix.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.delay

/**
 * Moves D-pad focus to a sensible first control when a screen appears. Failure is ignored
 * because the target may not be composed yet (for example, a loading or error state).
 */
@Composable
fun FocusOnEnter(
    focusRequester: FocusRequester,
    enabled: Boolean = true,
    delayMs: Long = 160
) {
    LaunchedEffect(enabled) {
        if (enabled) {
            delay(delayMs)
            runCatching { focusRequester.requestFocus() }
        }
    }
}
