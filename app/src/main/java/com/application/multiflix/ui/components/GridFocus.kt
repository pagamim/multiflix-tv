package com.application.multiflix.ui.components

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * D-pad UP/DOWN navigation for poster grids on TV.
 *
 * A LazyVerticalGrid composes only the rows that are visible. The default focus search
 * cannot find a card in the next row when that row is below the viewport, so focus jumps
 * to another card of the same row (or to column 1). This modifier intercepts UP/DOWN,
 * scrolls the grid by the minimum distance that shows the next row, and then focuses the
 * card in the same column. UP on the first row, DOWN after the last card and LEFT/RIGHT
 * inside a row use the normal focus order.
 */
@Composable
fun rememberGridKeyModifier(
    state: LazyGridState,
    itemCount: Int,
    focusedIndex: () -> Int?,
    focusIndex: (Int) -> Boolean,
    onUpFromFirstRow: (() -> Boolean)? = null
): Modifier {
    val scope = rememberCoroutineScope()
    val latestFocusedIndex by rememberUpdatedState(focusedIndex)
    val latestFocusIndex by rememberUpdatedState(focusIndex)
    val latestOnUpFromFirstRow by rememberUpdatedState(onUpFromFirstRow)
    val moving = remember { mutableStateOf(false) }

    return remember(state, itemCount) {
        Modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val key = event.key
            val navigationKey = key == Key.DirectionUp || key == Key.DirectionDown ||
                key == Key.DirectionLeft || key == Key.DirectionRight
            if (!navigationKey) return@onPreviewKeyEvent false
            if (moving.value) return@onPreviewKeyEvent true

            val index = latestFocusedIndex() ?: return@onPreviewKeyEvent false
            if (index < 0 || index >= itemCount) return@onPreviewKeyEvent false
            val info = state.layoutInfo
            val current = info.visibleItemsInfo.firstOrNull { it.index == index }
                ?: return@onPreviewKeyEvent false
            if (current.row == LazyGridItemInfo.UnknownRow || current.column == LazyGridItemInfo.UnknownColumn) {
                return@onPreviewKeyEvent false
            }

            val spanCount = info.visibleItemsInfo
                .filter { it.row != LazyGridItemInfo.UnknownRow && it.column != LazyGridItemInfo.UnknownColumn }
                .groupBy { it.row }
                .maxOfOrNull { (_, rowItems) -> rowItems.maxOf { it.column } + 1 }
                ?: 1
            val rowItems = info.visibleItemsInfo.filter { it.row == current.row && it.index < itemCount }
            val lastColumnInRow = rowItems.maxOfOrNull { it.column } ?: current.column

            when (key) {
                Key.DirectionLeft -> current.column == 0
                Key.DirectionRight -> current.column >= lastColumnInRow
                Key.DirectionUp -> {
                    if (current.row <= 0) {
                        return@onPreviewKeyEvent latestOnUpFromFirstRow?.invoke() == true
                    }
                    val target = index - spanCount
                    if (target < 0) return@onPreviewKeyEvent false
                    val spacing = info.mainAxisItemSpacing
                    val targetTop = current.offset.y - spacing - current.size.height
                    // Scroll only when the target card is outside the viewport, and only the
                    // distance needed to show it. A card already on screen means no scroll
                    // (no small jump of the list).
                    val delta = if (targetTop < info.viewportStartOffset) {
                        targetTop - info.viewportStartOffset
                    } else 0
                    moveGridFocus(
                        state, scope, moving, target, delta.toFloat(), itemCount, latestFocusIndex
                    )
                    true
                }
                Key.DirectionDown -> {
                    val target = index + spanCount
                    if (target >= itemCount) return@onPreviewKeyEvent false
                    val spacing = info.mainAxisItemSpacing
                    val targetTop = current.offset.y + current.size.height + spacing
                    val targetBottom = targetTop + current.size.height
                    // Scroll only when the target card is below the viewport, and only the
                    // distance needed to show it (same feel as the rows on Inicio).
                    val delta = if (targetBottom > info.viewportEndOffset) {
                        targetBottom - info.viewportEndOffset
                    } else 0
                    moveGridFocus(
                        state, scope, moving, target, delta.toFloat(), itemCount, latestFocusIndex
                    )
                    true
                }
                else -> false
            }
        }
    }
}

private fun moveGridFocus(
    state: LazyGridState,
    scope: CoroutineScope,
    moving: MutableState<Boolean>,
    targetIndex: Int,
    scrollDelta: Float,
    itemCount: Int,
    focusIndex: (Int) -> Boolean
) {
    if (targetIndex < 0 || targetIndex >= itemCount || moving.value) return
    moving.value = true
    scope.launch {
        try {
            if (scrollDelta > 1f || scrollDelta < -1f) {
                // Instant, non-animated scroll by the exact missing distance: the grid does
                // not slide or jump, it only moves enough to reveal the target card.
                runCatching { state.scroll { scrollBy(scrollDelta) } }
                withTimeoutOrNull(300) {
                    snapshotFlow {
                        state.layoutInfo.visibleItemsInfo.any { it.index == targetIndex }
                    }.first { it }
                }
            }
            // Let the grid place the card before moving the focus to it.
            delay(16)
            focusIndex(targetIndex)
        } finally {
            moving.value = false
        }
    }
}
