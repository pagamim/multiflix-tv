@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.application.multiflix.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Keeps a whole card or hero visible when one of its controls gains focus.
 *
 * Compose already scrolls just enough to show the focused button. On screens where a card
 * has several lines of context (subscription status, hero title/backdrop), that leaves the
 * top of the card scrolled out above the viewport when focus returns from a lower item.
 * This helper asks the parent lazy list to reveal the whole container instead. Cards taller
 * than the viewport are skipped so the focused control itself never scrolls out of view.
 */
@Stable
class FocusRevealState internal constructor(
    private val scope: CoroutineScope,
    private val requester: BringIntoViewRequester,
    private val maxRevealHeightPx: Float
) {
    private var heightPx = 0

    val modifier: Modifier = Modifier
        .bringIntoViewRequester(requester)
        .onGloballyPositioned { coordinates -> heightPx = coordinates.size.height }

    fun onChildFocused(focused: Boolean) {
        if (!focused) return
        if (!cardFitsRevealViewport(heightPx, maxRevealHeightPx)) return
        scope.launch { runCatching { requester.bringIntoView() } }
    }
}

internal fun cardFitsRevealViewport(heightPx: Int, maxHeightPx: Float): Boolean =
    heightPx > 0 && heightPx <= maxHeightPx

val LocalFocusReveal = compositionLocalOf<FocusRevealState?> { null }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberFocusReveal(): FocusRevealState {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val maxRevealHeightPx = remember(density, screenHeightDp) {
        with(density) { (screenHeightDp.dp - 90.dp).coerceAtLeast(1.dp).toPx() }
    }
    return remember(scope, requester, maxRevealHeightPx) {
        FocusRevealState(scope, requester, maxRevealHeightPx)
    }
}

/** Box that reveals its whole bounds when a shared button/chip inside it gains focus. */
@Composable
fun FocusRevealBox(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val reveal = rememberFocusReveal()
    CompositionLocalProvider(LocalFocusReveal provides reveal) {
        Box(modifier = reveal.modifier.then(modifier), content = content)
    }
}

/** Column that reveals its whole bounds when a shared button/chip inside it gains focus. */
@Composable
fun FocusRevealColumn(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit
) {
    val reveal = rememberFocusReveal()
    CompositionLocalProvider(LocalFocusReveal provides reveal) {
        Column(
            modifier = reveal.modifier.then(modifier),
            verticalArrangement = verticalArrangement,
            content = content
        )
    }
}
