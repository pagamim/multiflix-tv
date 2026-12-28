package com.application.multiflix.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.application.multiflix.i18n.l
import com.application.multiflix.data.platform.PlatformService
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.ui.appViewModel
import com.application.multiflix.ui.components.AppChip
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.EmptyState
import com.application.multiflix.ui.components.ErrorState
import com.application.multiflix.ui.components.FocusOnEnter
import com.application.multiflix.ui.components.LoadingState
import com.application.multiflix.ui.components.PosterCard
import com.application.multiflix.ui.components.SearchField
import com.application.multiflix.ui.components.rememberHorizontalFocusWrap
import com.application.multiflix.ui.components.SnackbarMessage
import com.application.multiflix.ui.components.rememberGridKeyModifier
import com.application.multiflix.ui.theme.MultiFlixColors

@Composable
fun SearchScreen(
    onItemClick: (MediaItem) -> Unit,
    onPlatformItemClick: (MediaItem) -> Unit
) {
    val vm: SearchViewModel = appViewModel { SearchViewModel(it) }
    val state by vm.uiState.collectAsState()
    val searchFocus = remember { FocusRequester() }
    FocusOnEnter(searchFocus, enabled = true, delayMs = 180)
    val service = state.service

    val subtitle = if (service != null) {
        val typeLabel = when (state.filter) {
            SearchFilter.ALL -> null
            SearchFilter.MOVIES -> l(if (state.serviceResults.size == 1) "filme" else "filmes", if (state.serviceResults.size == 1) "movie" else "movies")
            SearchFilter.SERIES -> l(if (state.serviceResults.size == 1) "série" else "séries", if (state.serviceResults.size == 1) "series" else "series")
        }
        if (state.query.isBlank()) {
            if (typeLabel != null) {
                l(
                    "${service.label} · ${formatCount(state.serviceResults.size)} $typeLabel no catálogo",
                    "${service.label} · ${formatCount(state.serviceResults.size)} $typeLabel in the catalog"
                )
            } else {
                l(
                    "${service.label} · ${formatCount(state.serviceTotal)} títulos no catálogo",
                    "${service.label} · ${formatCount(state.serviceTotal)} titles in the catalog"
                )
            }
        } else {
            val count = state.serviceResults.size
            l(
                "${service.label} · ${formatCount(count)} ${if (count == 1) "resultado" else "resultados"} para “${state.query.trim()}”",
                "${service.label} · ${formatCount(count)} ${if (count == 1) "result" else "results"} for “${state.query.trim()}”"
            )
        }
    } else {
        l("Filmes e séries pela página pública da fonte", "Movies and series from the source public page")
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 24.dp, end = 24.dp, top = 14.dp)
        ) {
            AppText(text = l("Buscar", "Search"), size = 24.sp, weight = FontWeight.Bold, maxLines = 1)
            AppText(
                text = subtitle,
                size = 12.sp,
                color = MultiFlixColors.TextSecondary,
                maxLines = 1
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SearchField(
                    value = state.query,
                    onValueChange = vm::onQueryChange,
                    placeholder = if (service != null) {
                        l("Buscar títulos na ${service.label}…", "Search titles on ${service.label}…")
                    } else {
                        l("Digite o nome de um filme ou série…", "Type the name of a movie or series…")
                    },
                    onSearch = vm::onSearchNow,
                    modifier = Modifier.weight(1f),
                    focusRequester = searchFocus
                )
                if (state.query.isNotBlank()) {
                    AppChip(text = l("Limpar", "Clear"), onClick = vm::clearQuery)
                }
            }
            val filterWrap = rememberHorizontalFocusWrap()
            val hasClearHistory = service == null && state.history.isNotEmpty()
            val filterCount = SearchFilter.entries.size + if (hasClearHistory) 1 else 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(filterWrap.wrapModifier(filterCount))
                    .padding(top = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchFilter.entries.forEachIndexed { index, filter ->
                    AppChip(
                        text = when (filter) {
                            SearchFilter.ALL -> l("Tudo", "All")
                            SearchFilter.MOVIES -> l("Filmes", "Movies")
                            SearchFilter.SERIES -> l("Séries", "Series")
                        },
                        selected = state.filter == filter,
                        onClick = { vm.setFilter(filter) },
                        focusRequester = filterWrap.requester(index),
                        onFocusedChange = { filterWrap.onFocusedChange(index, it) }
                    )
                }
                Box(modifier = Modifier.weight(1f))
                if (hasClearHistory) {
                    val clearIndex = SearchFilter.entries.size
                    AppChip(
                        text = l("Limpar histórico", "Clear history"),
                        onClick = vm::clearHistory,
                        focusRequester = filterWrap.requester(clearIndex),
                        onFocusedChange = { filterWrap.onFocusedChange(clearIndex, it) }
                    )
                }
            }
            // Service filter: lists only titles of the chosen streaming service.
            val serviceWrap = rememberHorizontalFocusWrap()
            val serviceCount = 1 + PlatformService.entries.size
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(serviceWrap.wrapModifier(serviceCount))
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppText(
                    text = l("Serviço", "Service"),
                    size = 11.sp,
                    weight = FontWeight.SemiBold,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
                AppChip(
                    text = l("Todos", "All"),
                    selected = service == null,
                    onClick = { vm.setService(null) },
                    focusRequester = serviceWrap.requester(0),
                    onFocusedChange = { serviceWrap.onFocusedChange(0, it) }
                )
                PlatformService.entries.forEachIndexed { index, item ->
                    val chipIndex = index + 1
                    AppChip(
                        text = item.label,
                        selected = service == item,
                        onClick = { vm.setService(item) },
                        focusRequester = serviceWrap.requester(chipIndex),
                        onFocusedChange = { serviceWrap.onFocusedChange(chipIndex, it) }
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 4.dp)
            ) {
                // Reset the grid (scroll and anchoring) when the service, the query or the type
                // filter changes, so new results always start at the top.
                key(service?.slug ?: "source", state.query.trim(), state.filter) {
                    when {
                        service != null -> {
                            when {
                                state.serviceLoading && state.serviceResults.isEmpty() -> LoadingState(
                                    message = l("Carregando o catálogo ${service.label}…", "Loading the ${service.label} catalog…")
                                )
                                state.error != null -> ErrorState(
                                    title = l("Falha no catálogo do serviço", "Service catalog error"),
                                    message = state.error ?: "",
                                    onRetry = vm::retryService
                                )
                                state.serviceResults.isEmpty() -> EmptyState(
                                    title = l("Nenhum resultado", "No results"),
                                    message = if (state.query.isBlank()) {
                                        l("${service.label}: nenhum título com este filtro de tipo.", "${service.label}: no titles with this type filter.")
                                    } else {
                                        l("${service.label}: nada encontrado para “${state.query.trim()}” com este filtro.", "${service.label}: nothing found for “${state.query.trim()}” with this filter.")
                                    },
                                    actionText = if (state.filter != SearchFilter.ALL) l("Ver tudo", "See all") else null,
                                    onAction = if (state.filter != SearchFilter.ALL) {
                                        { vm.setFilter(SearchFilter.ALL) }
                                    } else null
                                )
                                else -> ResultsGrid(
                                    items = state.serviceResults,
                                    onItemClick = onPlatformItemClick,
                                    onLongClick = vm::toggleWatchlist
                                )
                            }
                        }
                        state.query.isBlank() -> {
                            if (state.history.isEmpty()) {
                                EmptyState(
                                    title = l("Busque filmes e séries", "Search movies and series"),
                                    message = l(
                                        "Digite o nome de um título acima. A busca consulta a página pública da fonte. Para ver só um serviço, escolha Netflix, Prime Video, Disney+, HBO Max ou Apple TV+ em Serviço.",
                                        "Type a title name above. The search queries the source public page. To see one service only, choose Netflix, Prime Video, Disney+, HBO Max or Apple TV+ under Service."
                                    ),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = 10.dp)
                                ) {
                                    AppText(
                                        text = l("Buscas recentes", "Recent searches"),
                                        size = 13.sp,
                                        weight = FontWeight.SemiBold,
                                        color = MultiFlixColors.TextSecondary,
                                        maxLines = 1
                                    )
                                    val historyListState = rememberLazyListState()
                                    val historyWrap = rememberHorizontalFocusWrap(historyListState)
                                    LazyRow(
                                        state = historyListState,
                                        modifier = Modifier
                                            .padding(top = 8.dp)
                                            .then(historyWrap.wrapModifier(state.history.size)),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        itemsIndexed(state.history, key = { _, query -> query }) { index, query ->
                                            AppChip(
                                                text = query,
                                                onClick = { vm.onHistorySelected(query) },
                                                focusRequester = historyWrap.requester(index),
                                                onFocusedChange = { historyWrap.onFocusedChange(index, it) }
                                            )
                                        }
                                    }
                                    AppText(
                                        text = l("Selecione uma busca recente ou digite acima para buscar.", "Select a recent search or type above to search."),
                                        size = 12.sp,
                                        color = MultiFlixColors.TextMuted,
                                        modifier = Modifier.padding(top = 12.dp)
                                    )
                                }
                            }
                        }
                        state.isLoading || !state.hasSearched -> LoadingState(message = l("Buscando “${state.query.trim()}”…", "Searching “${state.query.trim()}”…"))
                        state.error != null -> ErrorState(
                            title = l("Falha na busca", "Search error"),
                            message = state.error ?: "",
                            onRetry = vm::onSearchNow
                        )
                        else -> {
                            val filtered = remember(state.results, state.filter) {
                                when (state.filter) {
                                    SearchFilter.ALL -> state.results
                                    SearchFilter.MOVIES -> state.results.filter { it.type == MediaType.MOVIE }
                                    SearchFilter.SERIES -> state.results.filter { it.type == MediaType.SERIES }
                                }
                            }
                            if (filtered.isEmpty()) {
                                EmptyState(
                                    title = l("Nenhum resultado", "No results"),
                                    message = l("Nada encontrado para “${state.query.trim()}” com este filtro.", "Nothing found for “${state.query.trim()}” with this filter."),
                                    actionText = if (state.filter != SearchFilter.ALL) l("Ver tudo", "See all") else null,
                                    onAction = if (state.filter != SearchFilter.ALL) {
                                        { vm.setFilter(SearchFilter.ALL) }
                                    } else null
                                )
                            } else {
                                ResultsGrid(
                                    items = filtered,
                                    onItemClick = onItemClick,
                                    onLongClick = vm::toggleWatchlist
                                )
                            }
                        }
                    }
                }
            }
        }
        SnackbarMessage(
            message = state.message,
            onDismiss = vm::clearMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 22.dp)
        )
    }
}

@Composable
private fun ResultsGrid(
    items: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit,
    onLongClick: (MediaItem) -> Unit
) {
    val gridState = rememberLazyGridState()
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    var focusedId by remember { mutableStateOf<String?>(null) }
    val gridKeyModifier = rememberGridKeyModifier(
        state = gridState,
        itemCount = items.size,
        focusedIndex = { items.indexOfFirst { it.id == focusedId } },
        focusIndex = { index ->
            items.getOrNull(index)?.let { requesters[it.id] }?.let { requester ->
                runCatching { requester.requestFocus() }.isSuccess
            } ?: false
        }
    )
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 128.dp),
        state = gridState,
        modifier = Modifier.fillMaxSize().then(gridKeyModifier),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(items, key = { _, item -> item.id }) { _, item ->
            val requester = requesters.getOrPut(item.id) { FocusRequester() }
            PosterCard(
                item = item,
                onClick = { onItemClick(item) },
                onLongClick = { onLongClick(item) },
                modifier = Modifier.fillMaxWidth(),
                focusRequester = requester,
                onFocused = { focusedId = item.id }
            )
        }
    }
}

private fun formatCount(value: Int): String =
    value.toString().reversed().chunked(3).joinToString(".").reversed()
