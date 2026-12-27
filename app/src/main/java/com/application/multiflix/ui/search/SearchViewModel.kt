package com.application.multiflix.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.application.multiflix.core.userMessage
import com.application.multiflix.data.platform.PlatformCatalog
import com.application.multiflix.data.platform.PlatformCatalogFilter
import com.application.multiflix.data.platform.PlatformService
import com.application.multiflix.di.AppContainer
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.i18n.l
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SearchFilter {
    ALL,
    MOVIES,
    SERIES;

    val label: String
        get() = when (this) {
            ALL -> l("Tudo", "All")
            MOVIES -> l("Filmes", "Movies")
            SERIES -> l("Séries", "Series")
        }
}

data class SearchUiState(
    val query: String = "",
    val results: List<MediaItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val history: List<String> = emptyList(),
    val filter: SearchFilter = SearchFilter.ALL,
    val hasSearched: Boolean = false,
    val message: String? = null,
    /** Selected streaming service; when set the results come from that service's catalog. */
    val service: PlatformService? = null,
    val serviceResults: List<MediaItem> = emptyList(),
    /** Number of titles of the selected service, before the text and type filters. */
    val serviceTotal: Int = 0,
    val serviceLoading: Boolean = false
) {
    val typeFilter: MediaType?
        get() = when (filter) {
            SearchFilter.ALL -> null
            SearchFilter.MOVIES -> MediaType.MOVIE
            SearchFilter.SERIES -> MediaType.SERIES
        }
}

class SearchViewModel(private val container: AppContainer) : ViewModel() {
    private val content = container.contentRepository
    private val library = container.libraryRepository
    private val prefs = container.preferences
    private val platformCatalog = container.platformCatalog
    private val platformResolver = container.platformItemResolver

    private val _state = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _state.asStateFlow()

    private var debounceJob: Job? = null
    private var searchJob: Job? = null
    private var serviceJob: Job? = null
    private var catalog: PlatformCatalog? = null

    init {
        viewModelScope.launch {
            prefs.searchHistory.collect { history -> _state.update { it.copy(history = history) } }
        }
    }

    fun onQueryChange(value: String) {
        debounceJob?.cancel()
        searchJob?.cancel()
        _state.update {
            it.copy(
                query = value,
                results = emptyList(),
                isLoading = false,
                hasSearched = false,
                error = null
            )
        }
        if (_state.value.service != null) {
            // Service catalog: local text filter, no network request.
            refreshServiceResults()
            return
        }
        if (value.isBlank()) return
        debounceJob = viewModelScope.launch {
            delay(350)
            startSearch(value)
        }
    }

    fun onSearchNow() {
        debounceJob?.cancel()
        if (_state.value.service != null) {
            refreshServiceResults()
            return
        }
        val query = _state.value.query
        if (query.isNotBlank()) startSearch(query)
    }

    fun onHistorySelected(query: String) {
        debounceJob?.cancel()
        _state.update { it.copy(query = query) }
        if (_state.value.service != null) refreshServiceResults() else startSearch(query)
    }

    private fun startSearch(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return
        searchJob?.cancel()
        _state.update { it.copy(isLoading = true, error = null, hasSearched = true) }
        searchJob = viewModelScope.launch {
            try {
                val results = content.search(query)
                if (_state.value.query.trim() == query) {
                    _state.update { it.copy(results = results, isLoading = false, error = null) }
                }
                prefs.addSearchQuery(query)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_state.value.query.trim() == query) {
                    _state.update {
                        it.copy(results = emptyList(), isLoading = false, error = e.userMessage())
                    }
                }
            }
        }
    }

    fun setFilter(filter: SearchFilter) {
        _state.update { it.copy(filter = filter) }
        if (_state.value.service != null) refreshServiceResults()
    }

    /** Chooses a streaming service; null shows the regular active-source search again. */
    fun setService(service: PlatformService?) {
        if (_state.value.service == service) return
        debounceJob?.cancel()
        searchJob?.cancel()
        serviceJob?.cancel()
        _state.update {
            it.copy(
                service = service,
                serviceResults = emptyList(),
                serviceTotal = 0,
                serviceLoading = service != null,
                error = null,
                results = emptyList(),
                isLoading = false,
                hasSearched = false
            )
        }
        if (service != null) refreshServiceResults()
    }

    fun retryService() {
        if (_state.value.service != null) refreshServiceResults()
    }

    private fun refreshServiceResults() {
        val snapshot = _state.value
        val service = snapshot.service ?: return
        serviceJob?.cancel()
        if (catalog == null) _state.update { it.copy(serviceLoading = true, error = null) }
        serviceJob = viewModelScope.launch {
            try {
                val loaded = catalog ?: platformCatalog.load().also { catalog = it }
                val filtered = PlatformCatalogFilter.filter(loaded, service, snapshot.query, snapshot.typeFilter)
                if (_state.value.service == service) {
                    _state.update {
                        it.copy(
                            serviceResults = filtered.map { item -> item.toMediaItem() },
                            serviceTotal = loaded.items(service).size,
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

    fun clearQuery() {
        debounceJob?.cancel()
        searchJob?.cancel()
        _state.update {
            it.copy(query = "", results = emptyList(), isLoading = false, error = null, hasSearched = false)
        }
        if (_state.value.service != null) refreshServiceResults()
    }

    fun clearHistory() {
        viewModelScope.launch {
            try {
                prefs.clearSearchHistory()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = e.userMessage()) }
            }
        }
    }

    fun toggleWatchlist(item: MediaItem) {
        viewModelScope.launch {
            try {
                val target = if (_state.value.service != null) {
                    // Catalog items come from the service index; the watchlist stores active-source ids.
                    platformResolver.resolve(item)
                        ?: run {
                            _state.update {
                                it.copy(message = l("“${item.title}” não está disponível na fonte ativa.", "“${item.title}” is not available on the active source."))
                            }
                            return@launch
                        }
                } else {
                    item
                }
                val saved = library.toggleWatchlist(target)
                _state.update {
                    it.copy(message = if (saved) l("Adicionado à Minha Lista", "Added to My List") else l("Removido da Minha Lista", "Removed from My List"))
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
