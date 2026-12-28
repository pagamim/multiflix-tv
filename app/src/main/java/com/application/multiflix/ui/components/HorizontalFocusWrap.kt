package com.application.multiflix.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Left/Right wrap-around for a horizontal row of focusable controls.
 *
 * Left on the first item jumps to the last item; Right on the last item jumps to the
 * first item. For LazyRows the target item is scrolled into view before focus moves.
 */
@Stable
class HorizontalFocusWrapState(
    private val scope: CoroutineScope,
    private val lazyListState: LazyListState? = null
) {
    private val requesters = mutableMapOf<Int, FocusRequester>()
    private var focusedIndex by mutableStateOf(-1)

    fun requester(index: Int, existing: FocusRequester? = null): FocusRequester {
        if (existing != null) {
            requesters[index] = existing
            return existing
        }
        return requesters.getOrPut(index) { FocusRequester() }
    }

    fun onFocusedChange(index: Int, focused: Boolean) {
        if (focused) focusedIndex = index
    }

    fun wrapModifier(
        count: Int,
        enabled: (Int) -> Boolean = { true }
    ): Modifier = Modifier.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val direction = when (event.key) {
            Key.DirectionLeft -> -1
            Key.DirectionRight -> 1
            else -> return@onPreviewKeyEvent false
        }
        val current = focusedIndex
        if (count <= 1 || current < 0 || current >= count) return@onPreviewKeyEvent false
        val atEdge = if (direction < 0) {
            (current - 1 downTo 0).none { enabled(it) }
        } else {
            (current + 1 until count).none { enabled(it) }
        }
        if (!atEdge) return@onPreviewKeyEvent false
        val target = if (direction < 0) {
            (count - 1 downTo 0).firstOrNull { it != current && enabled(it) }
        } else {
            (0 until count).firstOrNull { it != current && enabled(it) }
        } ?: return@onPreviewKeyEvent false
        jumpTo(target)
        true
    }

    private fun jumpTo(target: Int) {
        val lazy = lazyListState
        if (lazy == null) {
            runCatching { requester(target).requestFocus() }
            return
        }
        scope.launch {
            try {
                lazy.scrollToItem(target)
                withTimeoutOrNull(300) {
                    snapshotFlow {
                        lazy.layoutInfo.visibleItemsInfo.any { it.index == target }
                    }.first { it }
                }
                delay(16)
                runCatching { requester(target).requestFocus() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Ignore: focus stays on the current item if the target cannot be focused.
            }
        }
    }
}

@Composable
fun rememberHorizontalFocusWrap(
    lazyListState: LazyListState? = null
): HorizontalFocusWrapState {
    val scope = rememberCoroutineScope()
    return remember(lazyListState) { HorizontalFocusWrapState(scope, lazyListState) }
}

/** Static Row of horizontally wrapping focusable controls. */
@Composable
fun WrapRow(
    count: Int,
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: @Composable RowScope.(HorizontalFocusWrapState) -> Unit
) {
    val state = rememberHorizontalFocusWrap()
    Row(
        modifier = modifier.then(state.wrapModifier(count)),
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = verticalAlignment
    ) {
        content(state)
    }
}
