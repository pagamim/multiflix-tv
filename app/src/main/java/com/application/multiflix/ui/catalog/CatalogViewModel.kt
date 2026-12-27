package com.application.multiflix.ui.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.application.multiflix.core.userMessage
import com.application.multiflix.data.platform.PlatformCatalog
import com.application.multiflix.data.platform.PlatformCatalogFilter
import com.application.multiflix.data.platform.PlatformService
import com.application.multiflix.di.AppContainer
import com.application.multiflix.domain.model.Collection
import com.application.multiflix.domain.model.Genre
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.PagedResult
import com.application.multiflix.i18n.l
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CatalogSort {
    POPULAR,
    MOST_WATCHED,
    RECENT,
    UPDATED,
    RATING,
    YEAR,
    TITLE;

    /** Localized chip label for the current app language. */
    val label: String
        get() = when (this) {
            POPULAR -> l("Mais popular", "Most popular")
            MOST_WATCHED -> l("Mais visto", "Most watched")
            RECENT -> l("Recentes", "Recent")
            UPDATED -> l("Recentemente atualizado", "Recently updated")
            RATING -> l("Nota", "Rating")
            YEAR -> l("Ano", "Year")
            TITLE -> l("Título", "Title")
        }
}

data class CatalogUiState(
    val items: List<MediaItem> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val loadMoreError: String? = null,
    val hasMore: Boolean = true,
    val page: Int = 0,
    val query: String = "",
    val selectedGenreSlug: String? = null,
    val selectedYear: Int? = null,
    val sort: CatalogSort = CatalogSort.RECENT,
    val genres: List<Genre> = emptyList(),
    val message: String? = null,
    /** Selected streaming service (bundled catalog); null shows the regular source catalog. */
    val service: PlatformService? = null,
    val serviceItems: List<MediaItem> = emptyList(),
    /** Titles of this type in the whole selected service, before the text filter. */
    val serviceTotal: Int = 0,
    val serviceLoading: Boolean = false
)

class CatalogViewModel(
    private val container: AppContainer,
    private val contentType: MediaType?,
    initialGenre: Genre? = null,
    private val collection: Collection? = null,
    initialSort: CatalogSort = CatalogSort.RECENT
) : ViewModel() {
    private val content = container.contentRepository
    private val library = container.libraryRepository
    private val platformCatalog = container.platformCatalog
    private val platformResolver = container.platformItemResolver

    private val canSearchOrFilter = contentType != null && collection == null && initialGenre == null
    private val _state = MutableStateFlow(
        CatalogUiState(selectedGenreSlug = initialGenre?.slug, sort = initialSort)
    )
    val uiState: StateFlow<CatalogUiState> = _state.asStateFlow()

    private var requestId = 0
    private var loadJob: Job? = null
    private var moreJob: Job? = null
    private var debounceJob: Job? = null
    private var serviceJob: Job? = null
    private var catalog: PlatformCatalog? = null
    private var sortSignals = CatalogSortSignals()
    private var sortSignalsLoaded = false

    private data class CatalogSnapshot(
        val query: String,
        val genreSlug: String?,
        val year: Int?,
        val sort: CatalogSort
    )

    private data class PageFetch(
        val items: List<MediaItem>,
        val hasMore: Boolean,
        val nextPage: Int
    )

    init {
        if (canSearchOrFilter) {
            viewModelScope.launch {
                try {
                    val genres = content.getGenres()
                    _state.update { it.copy(genres = genres) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Catalogue still works without the genre list.
                }
            }
        }
        reload()
        viewModelScope.launch {
            container.refreshSignals.drop(1).collect { refreshFirstPageInBackground() }
        }
    }

    /** Quietly refreshes the first page when its cached copy is stale; never shows a spinner. */
    private fun refreshFirstPageInBackground() {
        val current = _state.value
        val skip = current.isLoading || current.isLoadingMore || current.page > 2 || current.query.isNotBlank() ||
            current.service != null
        android.util.Log.d("PFTRefresh", "catalog signal page=${current.page} skip=$skip")
        if (skip) return
        val id = requestId
        val snapshot = snapshotFrom(current)
        viewModelScope.launch {
            try {
                val result = loadFromSource(snapshot, 1)
                android.util.Log.d("PFTRefresh", "catalog refreshed items=${result.items.size}")
                if (id != requestId) return@launch
                if (snapshot.sort.needsHomeSignals || _state.value.sort.needsHomeSignals) ensureSortSignals()
                if (id != requestId) return@launch
                _state.update { st ->
                    if (st.page <= 2) {
                        st.copy(
                            items = sortCatalogItems(result.items, st.sort, sortSignals),
                            hasMore = result.hasMore,
                            page = result.nextPage,
                            error = null
                        )
                    } else {
                        st
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent refresh keeps the current list on failure.
            }
        }
    }

    private fun snapshotFrom(state: CatalogUiState) = CatalogSnapshot(
        query = state.query.trim(),
        genreSlug = state.selectedGenreSlug,
        year = state.selectedYear,
        sort = state.sort
    )

    private suspend fun loadFromSource(snapshot: CatalogSnapshot, startPage: Int): PageFetch {
        if (collection != null) {
            val result = content.getCollection(collection.id, 1)
            val filtered = result.items.filter { contentType == null || it.type == contentType }
            return PageFetch(filtered, hasMore = false, nextPage = 1)
        }
        if (snapshot.query.isNotBlank() && contentType != null) {
            val results = content.search(snapshot.query).filter { it.type == contentType }
            return PageFetch(results, hasMore = false, nextPage = 1)
        }

        var page = startPage.coerceAtLeast(1)
        var attempts = 0
        var hasMore = false
        val collected = mutableListOf<MediaItem>()
        while (true) {
            val result = when {
                snapshot.genreSlug != null -> content.getCategory(snapshot.genreSlug, page)
                snapshot.year != null -> content.getYear(snapshot.year, page)
                contentType == MediaType.MOVIE -> content.getMovies(page)
                contentType == MediaType.SERIES -> content.getSeries(page)
                else -> PagedResult(emptyList(), page, hasMore = false)
            }
            val filtered = if (contentType != null) result.items.filter { it.type == contentType } else result.items
            collected += filtered
            hasMore = result.hasMore
            attempts += 1
            page += 1
            if (collected.isNotEmpty() || !hasMore || attempts >= 3) break
        }
        return PageFetch(collected.distinctBy { it.id }, hasMore, page)
    }

    /** Loads the cached source home page once to rank popular / most-watched items. */
    private suspend fun ensureSortSignals() {
        if (sortSignalsLoaded) return
        val home = try {
            content.peekHome() ?: content.getHome()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        sortSignals = catalogSortSignalsFromHome(home, contentType)
        sortSignalsLoaded = true
    }

    fun reload() {
        if (_state.value.service != null) {
            refreshServiceItems()
            return
        }
        requestId += 1
        val id = requestId
        loadJob?.cancel()
        moreJob?.cancel()
        _state.update {
            it.copy(
                isLoading = true,
                isLoadingMore = false,
                error = null,
                loadMoreError = null,
                items = emptyList(),
                hasMore = true,
                page = 0
            )
        }
        val snapshot = snapshotFrom(_state.value)
        loadJob = viewModelScope.launch {
            try {
                val result = loadFromSource(snapshot, 1)
                if (id != requestId) return@launch
                if (snapshot.sort.needsHomeSignals || _state.value.sort.needsHomeSignals) ensureSortSignals()
                if (id != requestId) return@launch
                _state.update { st ->
                    st.copy(
                        isLoading = false,
                        items = sortCatalogItems(result.items, st.sort, sortSignals),
                        hasMore = result.hasMore,
                        page = result.nextPage,
                        error = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (id == requestId) {
                    _state.update { it.copy(isLoading = false, error = e.userMessage()) }
                }
            }
        }
    }

    fun loadNextPage() {
        val current = _state.value
        if (current.service != null) return
        if (current.isLoading || current.isLoadingMore || !current.hasMore ||
            current.error != null || current.loadMoreError != null
        ) return
        val id = requestId
        val startPage = if (current.page <= 0) 1 else current.page
        val snapshot = snapshotFrom(current)
        _state.update { it.copy(isLoadingMore = true) }
        moreJob = viewModelScope.launch {
            try {
                val result = loadFromSource(snapshot, startPage)
                if (id != requestId) return@launch
                if (snapshot.sort.needsHomeSignals || _state.value.sort.needsHomeSignals) ensureSortSignals()
                if (id != requestId) return@launch
                _state.update { st ->
                    val combined = (st.items + result.items).distinctBy { it.id }
                    st.copy(
                        isLoadingMore = false,
                        items = sortCatalogItems(combined, st.sort, sortSignals),
                        hasMore = result.hasMore,
                        page = result.nextPage,
                        loadMoreError = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (id == requestId) {
                    _state.update { it.copy(isLoadingMore = false, loadMoreError = e.userMessage()) }
                }
            }
        }
    }

    fun retryLoadMore() {
        _state.update { it.copy(loadMoreError = null) }
        loadNextPage()
    }

    fun onQueryChange(value: String) {
        if (!canSearchOrFilter) return
        debounceJob?.cancel()
        if (_state.value.service != null) {
            // Service catalog: local text filter, no network request.
            _state.update { it.copy(query = value, message = null) }
            refreshServiceItems()
            return
        }
        val clearFilters = value.isNotBlank()
        _state.update {
            it.copy(
                query = value,
                selectedGenreSlug = if (clearFilters) null else it.selectedGenreSlug,
                selectedYear = if (clearFilters) null else it.selectedYear,
                message = null
            )
        }
        if (value.isBlank()) {
            reload()
            return
        }
        debounceJob = viewModelScope.launch {
            delay(350)
            reload()
        }
    }

    fun onSearchNow() {
        if (!canSearchOrFilter) return
        debounceJob?.cancel()
        if (_state.value.service != null) {
            refreshServiceItems()
            return
        }
        reload()
    }

    fun clearQuery() {
        debounceJob?.cancel()
        _state.update { it.copy(query = "") }
        if (_state.value.service != null) refreshServiceItems() else reload()
    }

    fun clearFilters() {
        debounceJob?.cancel()
        _state.update { it.copy(query = "", selectedGenreSlug = null, selectedYear = null) }
        if (_state.value.service != null) refreshServiceItems() else reload()
    }

    /** Chooses a streaming service for this catalogue; null shows the regular source catalog. */
    fun setService(service: PlatformService?) {
        if (!canSearchOrFilter) return
        val current = _state.value
        if (current.service == service) return
        debounceJob?.cancel()
        serviceJob?.cancel()
        _state.update {
            it.copy(
                service = service,
                serviceItems = emptyList(),
                serviceTotal = 0,
                serviceLoading = service != null,
                selectedGenreSlug = null,
                selectedYear = null,
                error = null,
                loadMoreError = null,
                message = null
            )
        }
        when {
            service != null -> refreshServiceItems()
            _state.value.query.isNotBlank() -> reload()
            // Back to the source catalog: the loaded source items are still valid (or loading).
            _state.value.items.isEmpty() && !_state.value.isLoading -> reload()
        }
    }

    fun retryService() {
        if (_state.value.service != null) refreshServiceItems()
    }

    private fun refreshServiceItems() {
        val snapshot = _state.value
        val service = snapshot.service ?: return
        val type = contentType ?: return
        serviceJob?.cancel()
        if (catalog == null) _state.update { it.copy(serviceLoading = true, error = null) }
        serviceJob = viewModelScope.launch {
            try {
                val loaded = catalog ?: platformCatalog.load().also { catalog = it }
                val total = loaded.items(service).count { PlatformCatalogFilter.matchesType(it.type, type) }
                val filtered = PlatformCatalogFilter.filter(loaded, service, snapshot.query, type)
                if (_state.value.service == service) {
                    _state.update {
                        it.copy(
                            serviceItems = filtered.map { item -> item.toMediaItem() },
                            serviceTotal = total,
                            serviceLoading = false,
                            error = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_state.value.service == service) {
                    _state.update { it.copy(serviceLoading = false, error = e.userMessage()) }
                }
            }
        }
    }

    fun onGenreSelected(slug: String?) {
        if (!canSearchOrFilter || _state.value.service != null) return
        val current = _state.value
        if (current.selectedGenreSlug == slug && current.query.isBlank()) return
        debounceJob?.cancel()
        _state.update { it.copy(selectedGenreSlug = slug, selectedYear = null, query = "") }
        reload()
    }

    fun onYearSelected(year: Int?) {
        if (!canSearchOrFilter || _state.value.service != null) return
        val current = _state.value
        val next = if (current.selectedYear == year) null else year
        if (next == current.selectedYear && current.query.isBlank()) return
        debounceJob?.cancel()
        _state.update { it.copy(selectedYear = next, selectedGenreSlug = null, query = "") }
        reload()
    }

    fun onSortSelected(sort: CatalogSort) {
        val current = _state.value
        if (current.service != null) return
        if (current.sort == sort) return
        if (sort == CatalogSort.RECENT) {
            _state.update { it.copy(sort = sort) }
            reload()
            return
        }
        _state.update { it.copy(sort = sort) }
        viewModelScope.launch {
            if (sort.needsHomeSignals) ensureSortSignals()
            _state.update { st ->
                if (st.sort == sort) {
                    st.copy(items = sortCatalogItems(st.items, sort, sortSignals))
                } else {
                    st
                }
            }
        }
    }

    fun refresh() = reload()

    fun retry() {
        if (_state.value.service != null) refreshServiceItems() else reload()
    }

    fun toggleWatchlist(item: MediaItem) {
        viewModelScope.launch {
            try {
                val target = if (_state.value.service != null) {
                    // Catalog items come from the service index; the watchlist stores active-source ids.
                    platformResolver.resolve(item)
                        ?: run {
                            _state.update {
                                it.copy(
                                    message = l(
                                        "“${item.title}” não está disponível na fonte ativa.",
                                        "“${item.title}” is not available on the active source."
                                    )
                                )
                            }
                            return@launch
                        }
                } else {
                    item
                }
                val saved = library.toggleWatchlist(target)
                _state.update {
                    it.copy(
                        message = if (saved) l("Adicionado à Minha Lista", "Added to My List")
                        else l("Removido da Minha Lista", "Removed from My List")
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = e.userMessage()) }
            }
        }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }
}
