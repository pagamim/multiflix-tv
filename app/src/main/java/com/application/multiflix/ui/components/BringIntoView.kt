package com.application.multiflix.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/**
 * TV focus-scroll rule used by the whole app.
 *
 * Compose Foundation 1.7 uses [LocalBringIntoViewSpec]` = PivotBringIntoViewSpec` on devices with
 * the Leanback feature: every focus gain moves the focused item to 30% of the viewport, even
 * when the item is already fully visible. In this app that made the whole screen "jump" on each
 * D-pad press (home hero scrolling under the top bar, rows sliding one card per press, chips and
 * grids re-centering).
 *
 * This spec only scrolls when the focused item is partly outside the viewport, and then by the
 * smallest distance that shows it completely. Fully visible items never move the screen.
 */
@OptIn(ExperimentalFoundationApi::class)
object VisibleOnlyBringIntoViewSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val trailingEdge = offset + size
        return when {
            // Item larger than the viewport: align its leading edge with the viewport start.
            offset < 0f && trailingEdge > containerSize -> offset
            offset < 0f -> offset
            trailingEdge > containerSize -> trailingEdge - containerSize
            else -> 0f
        }
    }
}

/**
 * Disables Compose's automatic focus bring-into-view. Poster grids move focus and scroll
 * explicitly in [rememberGridKeyModifier], so the extra focus scroll only caused small jumps.
 */
@OptIn(ExperimentalFoundationApi::class)
object NoAutoBringIntoViewSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProvideVisibleOnlyBringIntoView(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalBringIntoViewSpec provides VisibleOnlyBringIntoViewSpec, content = content)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProvideNoAutoBringIntoView(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalBringIntoViewSpec provides NoAutoBringIntoViewSpec, content = content)
}
