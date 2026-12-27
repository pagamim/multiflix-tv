package com.application.multiflix.ui.collections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.application.multiflix.i18n.l
import com.application.multiflix.domain.model.Collection
import com.application.multiflix.ui.appViewModel
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.CollectionCard
import com.application.multiflix.ui.components.EmptyState
import com.application.multiflix.ui.components.ErrorState
import com.application.multiflix.ui.components.LoadingState
import com.application.multiflix.ui.components.rememberGridKeyModifier
import com.application.multiflix.ui.theme.MultiFlixColors
import kotlinx.coroutines.delay

@Composable
fun CollectionsScreen(onCollectionClick: (Collection) -> Unit) {
    val vm: CollectionsViewModel = appViewModel { CollectionsViewModel(it) }
    val state by vm.uiState.collectAsState()

    val gridState = rememberLazyGridState()
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    var lastFocusedId by rememberSaveable { mutableStateOf<String?>(null) }
    var focusRequested by remember { mutableStateOf(false) }
    val gridKeyModifier = rememberGridKeyModifier(
        state = gridState,
        itemCount = state.collections.size,
        focusedIndex = { state.collections.indexOfFirst { it.id == lastFocusedId } },
        focusIndex = { index ->
            state.collections.getOrNull(index)?.let { requesters[it.id] }?.let { requester ->
                runCatching { requester.requestFocus() }.isSuccess
            } ?: false
        }
    )

    LaunchedEffect(state.isLoading, state.collections.size) {
        if (!state.isLoading && state.collections.isNotEmpty() && !focusRequested) {
            delay(180)
            val saved = lastFocusedId?.let { requesters[it] }
            val restored = saved != null && runCatching { saved.requestFocus() }.isSuccess
            if (!restored) {
                state.collections.firstOrNull()?.let { first ->
                    requesters[first.id]?.let { requester -> runCatching { requester.requestFocus() } }
                }
            }
            focusRequested = true
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 8.dp)
        ) {
            AppText(text = l("Coleções", "Collections"), size = 24.sp, weight = FontWeight.Bold, maxLines = 1)
            AppText(
                text = if (state.isLoading) l("Carregando coleções…", "Loading collections…")
                else l("${state.collections.size} coleções públicas da fonte", "${state.collections.size} public collections from the source"),
                size = 12.sp,
                color = MultiFlixColors.TextSecondary,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                state.isLoading -> LoadingState(message = l("Carregando coleções…", "Loading collections…"))
                state.error != null -> ErrorState(
                    title = l("Não foi possível carregar as coleções", "Could not load the collections"),
                    message = state.error ?: "",
                    onRetry = vm::retry
                )
                state.collections.isEmpty() -> EmptyState(
                    title = l("Nenhuma coleção encontrada", "No collections found"),
                    message = l("A fonte não retornou coleções públicas agora.", "The source returned no public collections right now."),
                    actionText = l("Tentar de novo", "Try again"),
                    onAction = vm::retry
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 140.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize().then(gridKeyModifier),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(state.collections, key = { _, item -> item.id }) { _, collection ->
                        val requester = requesters.getOrPut(collection.id) { FocusRequester() }
                        CollectionCard(
                            collection = collection,
                            onClick = { onCollectionClick(collection) },
                            modifier = Modifier.fillMaxWidth(),
                            focusRequester = requester,
                            onFocused = { lastFocusedId = collection.id }
                        )
                    }
                }
            }
        }
    }
}
