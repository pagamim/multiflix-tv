package com.application.multiflix.ui.mylist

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.application.multiflix.i18n.l
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.ui.appViewModel
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.EmptyState
import com.application.multiflix.ui.components.LoadingState
import com.application.multiflix.ui.components.PosterCard
import com.application.multiflix.ui.components.SnackbarMessage
import com.application.multiflix.ui.components.rememberGridKeyModifier
import com.application.multiflix.ui.theme.MultiFlixColors
import kotlinx.coroutines.delay

@Composable
fun MyListScreen(
    onItemClick: (MediaItem) -> Unit,
    onExplore: () -> Unit
) {
    val vm: MyListViewModel = appViewModel { MyListViewModel(it) }
    val items by vm.items.collectAsState()
    val isLoading by vm.isLoading.collectAsState()
    val message by vm.messageState.collectAsState()

    val gridState = rememberLazyGridState()
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    var lastFocusedId by rememberSaveable { mutableStateOf<String?>(null) }
    var focusRequested by remember { mutableStateOf(false) }
    val gridKeyModifier = rememberGridKeyModifier(
        state = gridState,
        itemCount = items.size,
        focusedIndex = { items.indexOfFirst { it.id == lastFocusedId } },
        focusIndex = { index ->
            items.getOrNull(index)?.let { requesters[it.id] }?.let { requester ->
                runCatching { requester.requestFocus() }.isSuccess
            } ?: false
        }
    )

    LaunchedEffect(isLoading, items.size) {
        if (!isLoading && items.isNotEmpty() && !focusRequested) {
            delay(180)
            val saved = lastFocusedId?.let { requesters[it] }
            val restored = saved != null && runCatching { saved.requestFocus() }.isSuccess
            if (!restored) {
                items.firstOrNull()?.let { first ->
                    requesters[first.id]?.let { requester -> runCatching { requester.requestFocus() } }
                }
            }
            focusRequested = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 6.dp)
            ) {
                AppText(text = l("Minha Lista", "My List"), size = 24.sp, weight = FontWeight.Bold, maxLines = 1)
                AppText(
                    text = when {
                        isLoading -> l("Carregando sua lista…", "Loading your list…")
                        items.isEmpty() -> l("Nenhum título salvo neste aparelho", "No saved titles on this device")
                        else -> l(
                            "${items.size} ${if (items.size == 1) "título salvo" else "títulos salvos"} · segure OK para remover",
                            "${items.size} ${if (items.size == 1) "saved title" else "saved titles"} · hold OK to remove"
                        )
                    },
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
                    isLoading -> LoadingState(message = l("Carregando sua lista…", "Loading your list…"))
                    items.isEmpty() -> EmptyState(
                        title = l("Sua lista está vazia", "Your list is empty"),
                        message = l(
                            "Segure OK em um pôster ou use “Minha Lista” nos detalhes para salvar filmes e séries neste aparelho.",
                            "Long-press OK on a poster or use “My List” on details to save movies and series on this device."
                        ),
                        actionText = l("Explorar filmes", "Explore movies"),
                        onAction = onExplore
                    )
                    else -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 128.dp),
                        state = gridState,
                        modifier = Modifier.fillMaxSize().then(gridKeyModifier),
                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(items, key = { _, item -> item.id }) { _, item ->
                            val requester = requesters.getOrPut(item.id) { FocusRequester() }
                            PosterCard(
                                item = item,
                                onClick = { onItemClick(item) },
                                onLongClick = { vm.remove(item) },
                                modifier = Modifier.fillMaxWidth(),
                                focusRequester = requester,
                                onFocused = { lastFocusedId = item.id }
                            )
                        }
                    }
                }
            }
        }
        SnackbarMessage(
            message = message,
            onDismiss = vm::clearMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 22.dp)
        )
    }
}
