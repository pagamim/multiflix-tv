package com.application.multiflix.ui.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.CircularProgressIndicator
import com.application.multiflix.i18n.l
import com.application.multiflix.data.platform.PlatformService
import com.application.multiflix.domain.model.Collection
import com.application.multiflix.domain.model.Genre
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.ui.appViewModel
import com.application.multiflix.ui.components.AppButton
import com.application.multiflix.ui.components.AppChip
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.ButtonStyle
import com.application.multiflix.ui.components.EmptyState
import com.application.multiflix.ui.components.ErrorState
import com.application.multiflix.ui.components.LoadingState
import com.application.multiflix.ui.components.PosterCard
import com.application.multiflix.ui.components.ProvideNoAutoBringIntoView
import com.application.multiflix.ui.components.SearchField
import com.application.multiflix.ui.components.rememberHorizontalFocusWrap
import com.application.multiflix.ui.components.rememberGridKeyModifier
import com.application.multiflix.ui.components.SnackbarMessage
import com.application.multiflix.ui.theme.MultiFlixColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val FILTER_YEARS = (2026 downTo 2000).toList()

@Composable
fun CatalogScreen(
    title: String,
    contentType: MediaType?,
    genre: Genre? = null,
    collection: Collection? = null,
    initialSort: CatalogSort = CatalogSort.RECENT,
    onItemClick: (MediaItem) -> Unit,
    onPlatformItemClick: (MediaItem) -> Unit,
    onBack: (() -> Unit)? = null
) {
    val vm: CatalogViewModel = appViewModel { CatalogViewModel(it, contentType, genre, collection, initialSort) }
    val state by vm.uiState.collectAsState()

    val canSearchOrFilter = contentType != null && collection == null && genre == null
    val service = state.service

    val gridState = rememberLazyGridState()
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val sortFocusWrap = rememberHorizontalFocusWrap()
    val sortFocus = sortFocusWrap.requester(CatalogSort.entries.indexOf(state.sort).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    val serviceListState = rememberLazyListState()
    val serviceWrap = rememberHorizontalFocusWrap(serviceListState)
    val genreListState = rememberLazyListState()
    val genreWrap = rememberHorizontalFocusWrap(genreListState)
    val yearListState = rememberLazyListState()
    val yearWrap = rememberHorizontalFocusWrap(yearListState)
    var serviceFocusIndex by remember { mutableIntStateOf(0) }
    var genreFocusIndex by remember { mutableIntStateOf(0) }
    var yearFocusIndex by remember { mutableIntStateOf(0) }
    val emptyActionFocus = remember { FocusRequester() }
    var focusAfterFilter by remember { mutableStateOf(false) }
    var lastFocusedId by rememberSaveable { mutableStateOf<String?>(null) }
    var focusRequested by remember { mutableStateOf(false) }

    fun focusSafely(requester: FocusRequester?): Boolean =
        requester != null && runCatching { requester.requestFocus() }.isSuccess

    fun focusServiceRow(): Boolean =
        focusSafely(serviceWrap.requester(serviceFocusIndex.coerceIn(0, PlatformService.entries.size)))

    fun focusYearRow(): Boolean =
        focusSafely(yearWrap.requester(yearFocusIndex.coerceIn(0, FILTER_YEARS.size)))

    fun focusGenreRow(): Boolean =
        if (state.genres.isNotEmpty()) {
            focusSafely(genreWrap.requester(genreFocusIndex.coerceIn(0, state.genres.size)))
        } else {
            focusYearRow()
        }

    val gridKeyModifier = rememberGridKeyModifier(
        state = gridState,
        itemCount = state.items.size,
        focusedIndex = { state.items.indexOfFirst { it.id == lastFocusedId } },
        focusIndex = { index ->
            state.items.getOrNull(index)?.let { requesters[it.id] }?.let { requester ->
                runCatching { requester.requestFocus() }.isSuccess
            } ?: false
        },
        onUpFromFirstRow = { if (canSearchOrFilter) focusYearRow() else false }
    )

    LaunchedEffect(state.isLoading, state.items.size) {
        if (!state.isLoading && state.items.isNotEmpty() && !focusRequested) {
            delay(180)
            val saved = lastFocusedId?.let { requesters[it] }
            val restored = saved != null && runCatching { saved.requestFocus() }.isSuccess
            if (!restored) {
                val first = state.items.firstOrNull()?.let { requesters[it.id] }
                val firstOk = first != null && runCatching { first.requestFocus() }.isSuccess
                if (!firstOk) runCatching { sortFocus.requestFocus() }
            }
            focusRequested = true
        }
    }

    // After a genre/year filter is chosen, keep D-pad focus usable: move it to the first
    // result card (or to the empty/error action) instead of losing focus with the chip.
    LaunchedEffect(state.isLoading, state.items.size, state.selectedGenreSlug, state.selectedYear) {
        if (!focusAfterFilter || state.isLoading) return@LaunchedEffect
        focusAfterFilter = false
        delay(180)
        if (state.error != null) {
            runCatching { emptyActionFocus.requestFocus() }
            return@LaunchedEffect
        }
        if (state.items.isEmpty()) {
            runCatching { emptyActionFocus.requestFocus() }
            return@LaunchedEffect
        }
        runCatching { gridState.scrollToItem(0) }
        delay(60)
        val first = state.items.firstOrNull()?.let { requesters[it.id] }
        if (first == null || !runCatching { first.requestFocus() }.isSuccess) {
            runCatching { emptyActionFocus.requestFocus() }
        }
    }

    val shouldLoadMore by remember(gridState) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 5
        }
    }
    LaunchedEffect(
        shouldLoadMore,
        state.items.size,
        state.hasMore,
        state.isLoadingMore,
        state.isLoading,
        state.loadMoreError,
        state.error
    ) {
        if (shouldLoadMore && state.hasMore && !state.isLoading && !state.isLoadingMore &&
            state.loadMoreError == null && state.error == null && state.items.isNotEmpty()
        ) {
            vm.loadNextPage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onBack != null) {
                    AppChip(text = l("‹ Voltar", "‹ Back"), onClick = onBack)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        AppText(text = title, size = 24.sp, weight = FontWeight.Bold, maxLines = 1)
                        AppText(
                            text = subtitleFor(state, contentType),
                            size = 12.sp,
                            color = MultiFlixColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                    if (service == null) {
                        Row(
                            modifier = Modifier.then(sortFocusWrap.wrapModifier(CatalogSort.entries.size)),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            AppText(text = l("Ordenar:", "Sort:"), size = 12.sp, color = MultiFlixColors.TextMuted, maxLines = 1)
                            CatalogSort.entries.forEachIndexed { index, sort ->
                                AppChip(
                                    text = sort.label,
                                    onClick = { vm.onSortSelected(sort) },
                                    selected = state.sort == sort,
                                    focusRequester = sortFocusWrap.requester(index),
                                    onFocusedChange = { sortFocusWrap.onFocusedChange(index, it) }
                                )
                            }
                        }
                    }
                }
                if (canSearchOrFilter) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SearchField(
                            value = state.query,
                            onValueChange = vm::onQueryChange,
                            placeholder = if (service != null) {
                                l("Buscar títulos na ${service.label}…", "Search titles on ${service.label}…")
                            } else {
                                l("Buscar em ${title.lowercase()}…", "Search in ${title.lowercase()}…")
                            },
                            onSearch = vm::onSearchNow,
                            modifier = Modifier.width(340.dp)
                        )
                        if (state.query.isNotBlank()) {
                            AppChip(text = l("Limpar busca", "Clear search"), onClick = vm::clearQuery)
                        }
                    }
                }
            }

            // Service filter: lists only titles of the chosen streaming service (Filmes/Séries).
            if (canSearchOrFilter) {
                val serviceCount = 1 + PlatformService.entries.size
                LazyRow(
                    state = serviceListState,
                    modifier = Modifier
                        .then(serviceWrap.wrapModifier(serviceCount))
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            if (event.key == Key.DirectionDown) {
                                if (service != null) false
                                else if (state.genres.isNotEmpty()) focusGenreRow()
                                else focusYearRow()
                            } else false
                        },
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "service:label") {
                        AppText(
                            text = l("Serviço", "Service"),
                            size = 11.sp,
                            weight = FontWeight.SemiBold,
                            color = MultiFlixColors.TextMuted,
                            maxLines = 1
                        )
                    }
                    item(key = "service:all") {
                        AppChip(
                            text = l("Todos", "All"),
                            selected = service == null,
                            onClick = { vm.setService(null) },
                            focusRequester = serviceWrap.requester(0),
                            onFocusedChange = {
                                if (it) serviceFocusIndex = 0
                                serviceWrap.onFocusedChange(0, it)
                            }
                        )
                    }
                    items(PlatformService.entries.size, key = { "service:${PlatformService.entries[it].slug}" }) { index ->
                        val option = PlatformService.entries[index]
                        val chipIndex = index + 1
                        AppChip(
                            text = option.label,
                            selected = service == option,
                            onClick = { vm.setService(option) },
                            focusRequester = serviceWrap.requester(chipIndex),
                            onFocusedChange = {
                                if (it) serviceFocusIndex = chipIndex
                                serviceWrap.onFocusedChange(chipIndex, it)
                            }
                        )
                    }
                }
            }

            if (canSearchOrFilter && service == null && state.genres.isNotEmpty()) {
                val genreCount = 1 + state.genres.size
                LazyRow(
                    state = genreListState,
                    modifier = Modifier
                        .then(genreWrap.wrapModifier(genreCount))
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (event.key) {
                                Key.DirectionUp -> focusServiceRow()
                                Key.DirectionDown -> focusYearRow()
                                else -> false
                            }
                        },
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "genre:all") {
                        AppChip(
                            text = l("Todos os gêneros", "All genres"),
                            selected = state.selectedGenreSlug == null,
                            onClick = {
                                if (state.selectedGenreSlug != null) {
                                    focusAfterFilter = true
                                    vm.onGenreSelected(null)
                                }
                            },
                            focusRequester = genreWrap.requester(0),
                            onFocusedChange = {
                                if (it) genreFocusIndex = 0
                                genreWrap.onFocusedChange(0, it)
                            }
                        )
                    }
                    items(state.genres.size, key = { "genre:${state.genres[it].slug}" }) { index ->
                        val item = state.genres[index]
                        val chipIndex = index + 1
                        AppChip(
                            text = item.name,
                            selected = state.selectedGenreSlug == item.slug,
                            onClick = {
                                if (state.selectedGenreSlug != item.slug) {
                                    focusAfterFilter = true
                                    vm.onGenreSelected(item.slug)
                                }
                            },
                            focusRequester = genreWrap.requester(chipIndex),
                            onFocusedChange = {
                                if (it) genreFocusIndex = chipIndex
                                genreWrap.onFocusedChange(chipIndex, it)
                            }
                        )
                    }
                }
            }

            if (canSearchOrFilter && service == null) {
                val yearCount = 1 + FILTER_YEARS.size
                LazyRow(
                    state = yearListState,
                    modifier = Modifier
                        .then(yearWrap.wrapModifier(yearCount))
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (event.key) {
                                Key.DirectionUp ->
                                    if (state.genres.isNotEmpty()) focusGenreRow() else focusServiceRow()
                                Key.DirectionDown -> {
                                    if (state.items.isEmpty()) {
                                        false
                                    } else {
                                        scope.launch {
                                            runCatching { gridState.scrollToItem(0) }
                                            delay(60)
                                            val first = state.items.firstOrNull()?.let { requesters[it.id] }
                                            if (first != null) runCatching { first.requestFocus() }
                                        }
                                        true
                                    }
                                }
                                else -> false
                            }
                        },
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "year:all") {
                        AppChip(
                            text = l("Todos os anos", "All years"),
                            selected = state.selectedYear == null,
                            onClick = {
                                if (state.selectedYear != null) {
                                    focusAfterFilter = true
                                    vm.onYearSelected(null)
                                }
                            },
                            focusRequester = yearWrap.requester(0),
                            onFocusedChange = {
                                if (it) yearFocusIndex = 0
                                yearWrap.onFocusedChange(0, it)
                            }
                        )
                    }
                    items(FILTER_YEARS.size, key = { "year:${FILTER_YEARS[it]}" }) { index ->
                        val year = FILTER_YEARS[index]
                        val chipIndex = index + 1
                        AppChip(
                            text = year.toString(),
                            selected = state.selectedYear == year,
                            onClick = {
                                focusAfterFilter = true
                                vm.onYearSelected(year)
                            },
                            focusRequester = yearWrap.requester(chipIndex),
                            onFocusedChange = {
                                if (it) yearFocusIndex = chipIndex
                                yearWrap.onFocusedChange(chipIndex, it)
                            }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    service != null -> {
                        when {
                            state.serviceLoading && state.serviceItems.isEmpty() -> LoadingState(
                                message = l("Carregando catálogo ${service.label}…", "Loading ${service.label} catalog…")
                            )
                            state.error != null -> ErrorState(
                                title = l(
                                    "Não foi possível carregar o catálogo do serviço",
                                    "Could not load the service catalog"
                                ),
                                message = state.error ?: "",
                                onRetry = vm::retryService,
                                retryFocusRequester = emptyActionFocus
                            )
                            state.serviceItems.isEmpty() -> {
                                val hasQuery = state.query.isNotBlank()
                                EmptyState(
                                    title = if (hasQuery) l("Nenhum resultado", "No results")
                                    else l("Nada por aqui", "Nothing here"),
                                    message = if (hasQuery) {
                                        l(
                                            "${service.label}: nenhum título encontrado para “${state.query.trim()}” neste catálogo.",
                                            "${service.label}: no title found for “${state.query.trim()}” in this catalog."
                                        )
                                    } else {
                                        l(
                                            "${service.label}: nenhum título deste tipo no catálogo.",
                                            "${service.label}: no titles of this type in the catalog."
                                        )
                                    },
                                    actionText = if (hasQuery) l("Limpar busca", "Clear search") else null,
                                    onAction = if (hasQuery) vm::clearQuery else null
                                )
                            }
                            else -> {
                                // New grid for each service/query so results always start at the top.
                                key(service.slug, state.query.trim()) {
                                    ServiceCatalogGrid(
                                        items = state.serviceItems,
                                        onItemClick = onPlatformItemClick,
                                        onLongClick = vm::toggleWatchlist
                                    )
                                }
                            }
                        }
                    }
                    state.isLoading -> LoadingState(message = l("Carregando catálogo…", "Loading catalog…"))
                    state.error != null -> ErrorState(
                        title = l("Não foi possível carregar o catálogo", "Could not load the catalog"),
                        message = state.error ?: "",
                        onRetry = vm::retry,
                        retryFocusRequester = emptyActionFocus
                    )
                    state.items.isEmpty() -> {
                        val hasQuery = state.query.isNotBlank()
                        val hasFilter = state.selectedGenreSlug != null || state.selectedYear != null
                        EmptyState(
                            title = if (hasQuery) l("Nenhum resultado", "No results")
                            else l("Nada por aqui", "Nothing here"),
                            message = when {
                                hasQuery -> l(
                                    "Nenhum título encontrado para \"${state.query}\" neste catálogo.",
                                    "No title found for \"${state.query}\" in this catalog."
                                )
                                hasFilter -> l(
                                    "A fonte não retornou títulos para estes filtros.",
                                    "The source returned no titles for these filters."
                                )
                                state.hasMore -> l(
                                    "A fonte retornou páginas sem itens deste tipo.",
                                    "The source returned pages without items of this type."
                                )
                                else -> l(
                                    "A fonte não retornou títulos para este catálogo.",
                                    "The source returned no titles for this catalog."
                                )
                            },
                            actionText = when {
                                hasQuery -> l("Limpar busca", "Clear search")
                                hasFilter -> l("Limpar filtros", "Clear filters")
                                state.hasMore -> l("Carregar mais", "Load more")
                                else -> null
                            },
                            onAction = when {
                                hasQuery -> {
                                    { focusAfterFilter = true; vm.clearQuery() }
                                }
                                hasFilter -> {
                                    { focusAfterFilter = true; vm.clearFilters() }
                                }
                                state.hasMore -> vm::loadNextPage
                                else -> null
                            },
                            actionFocusRequester = emptyActionFocus
                        )
                    }
                    else -> {
                        ProvideNoAutoBringIntoView {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 128.dp),
                                state = gridState,
                                modifier = Modifier.fillMaxSize().then(gridKeyModifier),
                                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(state.items, key = { _, item -> item.id }) { _, item ->
                                    val requester = requesters.getOrPut(item.id) { FocusRequester() }
                                    PosterCard(
                                        item = item,
                                        onClick = { onItemClick(item) },
                                        onLongClick = { vm.toggleWatchlist(item) },
                                        modifier = Modifier.fillMaxWidth(),
                                        focusRequester = requester,
                                        onFocused = { lastFocusedId = item.id }
                                    )
                                }
                                item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
                                    CatalogFooter(
                                        state = state,
                                        onLoadMore = vm::loadNextPage,
                                        onRetryLoadMore = vm::retryLoadMore
                                    )
                                }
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
                .padding(bottom = 20.dp)
        )
    }
}

private fun subtitleFor(state: CatalogUiState, contentType: MediaType?): String {
    val service = state.service
    if (service != null) {
        if (state.query.isNotBlank()) {
            val count = state.serviceItems.size
            val countText = formatCount(count)
            return l(
                "${service.label} · $countText ${if (count == 1) "resultado" else "resultados"} para “${state.query.trim()}”",
                "${service.label} · $countText ${if (count == 1) "result" else "results"} for “${state.query.trim()}”"
            )
        }
        val size = state.serviceItems.size
        val countText = formatCount(size)
        val noun = when (contentType) {
            MediaType.SERIES -> l(if (size == 1) "série" else "séries", if (size == 1) "series" else "series")
            else -> l(if (size == 1) "filme" else "filmes", if (size == 1) "movie" else "movies")
        }
        return l(
            "${service.label} · $countText $noun no catálogo",
            "${service.label} · $countText $noun in the catalog"
        )
    }
    return when {
        state.query.isNotBlank() && state.isLoading ->
            l("Buscando \"${state.query}\"…", "Searching \"${state.query}\"…")
        state.query.isNotBlank() ->
            l("Resultados para \"${state.query}\"", "Results for \"${state.query}\"")
        state.isLoading -> l("Carregando…", "Loading…")
        else -> buildString {
            append(state.items.size)
            append(
                if (state.items.size == 1) l(" título carregado", " title loaded")
                else l(" títulos carregados", " titles loaded")
            )
            if (state.hasMore) append(l(" · role para carregar mais", " · scroll to load more"))
        }
    }
}

private fun formatCount(value: Int): String =
    value.toString().reversed().chunked(3).joinToString(".").reversed()

/** Grid of the bundled service catalog: local data, newest first, no pagination footer. */
@Composable
private fun ServiceCatalogGrid(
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
    ProvideNoAutoBringIntoView {
        LazyVerticalGrid(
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
                    onLongClick = { onLongClick(item) },
                    modifier = Modifier.fillMaxWidth(),
                    focusRequester = requester,
                    onFocused = { focusedId = item.id }
                )
            }
        }
    }
}

@Composable
private fun CatalogFooter(
    state: CatalogUiState,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            state.isLoadingMore -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = MultiFlixColors.Accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    AppText(
                        text = l("Carregando mais…", "Loading more…"),
                        size = 12.sp,
                        color = MultiFlixColors.TextSecondary
                    )
                }
            }
            state.loadMoreError != null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppText(
                        text = state.loadMoreError,
                        size = 12.sp,
                        color = MultiFlixColors.Error,
                        textAlign = TextAlign.Center
                    )
                    AppButton(
                        text = l("Tentar de novo", "Try again"),
                        onClick = onRetryLoadMore,
                        icon = Icons.Filled.Refresh,
                        style = ButtonStyle.SECONDARY
                    )
                }
            }
            state.hasMore -> {
                AppButton(
                    text = l("Carregar mais", "Load more"),
                    onClick = onLoadMore,
                    icon = Icons.Filled.Add,
                    style = ButtonStyle.SECONDARY
                )
            }
            state.query.isBlank() && state.items.isNotEmpty() -> {
                AppText(
                    text = l("Você chegou ao fim da lista.", "You reached the end of the list."),
                    size = 12.sp,
                    color = MultiFlixColors.TextMuted
                )
            }
        }
    }
}
