package com.application.multiflix.ui.home

import com.application.multiflix.i18n.l
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.application.multiflix.core.userMessage
import com.application.multiflix.di.AppContainer
import com.application.multiflix.domain.model.DEFAULT_HOME_ROWS
import com.application.multiflix.domain.model.HomeData
import com.application.multiflix.domain.model.HomeRowConfig
import com.application.multiflix.domain.model.HomeRowIds
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.RecentEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.application.multiflix.ui.homeRowDisplayTitle

/** A page is considered stale after this time; the home screen then refreshes quietly. */
private const val HOME_FRESH_WINDOW_MS = 90_000L

/** A home view created right after the app process started always fetches fresh data. */
private const val APP_START_FORCE_MS = 20_000L

data class HomeRowEntry(
    val item: MediaItem,
    val metaOverride: String? = null
)

data class HomeRowUi(
    val id: String,
    val title: String,
    val entries: List<HomeRowEntry> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

data class HomeUiState(
    val featured: List<MediaItem> = emptyList(),
    val heroLoading: Boolean = true,
    val heroError: String? = null,
    val rows: List<HomeRowUi> = emptyList(),
    val message: String? = null
)

/**
 * Home screen state with cache-first loading and automatic refresh.
 *
 * - On open, the last saved home page is shown at once (no blank screen), then the app fetches
 *   fresh data and swaps the content when it arrives.
 * - New content on the source's home page is picked up by the refresh. New source rows that are
 *   not in the saved row settings yet are shown automatically.
 * - The screen refreshes quietly when the app comes back to the foreground or the active tab is
 *   chosen again, when the cached page is older than [HOME_FRESH_WINDOW_MS].
 */
class HomeViewModel(private val container: AppContainer) : ViewModel() {
    private val content = container.contentRepository
    private val library = container.libraryRepository
    private val prefs = container.preferences

    private sealed interface RowFetch {
        data object Loading : RowFetch
        data class Success(val items: List<MediaItem>) : RowFetch
        data class Error(val message: String) : RowFetch
    }

    private data class HeroState(val data: HomeData?, val loading: Boolean, val error: String?)

    private val homeData = MutableStateFlow<HomeData?>(null)
    private val homeLoading = MutableStateFlow(true)
    private val homeError = MutableStateFlow<String?>(null)
    private val categoryStates = MutableStateFlow<Map<String, RowFetch>>(emptyMap())
    private val message = MutableStateFlow<String?>(null)
    private var homeRequestId = 0
    private var backgroundRefreshing = false
    private val homeSettled = CompletableDeferred<Unit>()
    private val categoryJobs = mutableMapOf<String, Job>()

    private val heroState = combine(homeData, homeLoading, homeError) { data, loading, error ->
        HeroState(data, loading, error)
    }
    private val configs = prefs.homeRows.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DEFAULT_HOME_ROWS)
    private val recent = library.observeRecent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val uiState: StateFlow<HomeUiState> = combine(
        configs,
        recent,
        heroState,
        categoryStates,
        message
    ) { rowConfigs, recentItems, hero, categories, msg ->
        buildState(rowConfigs, recentItems, hero, categories, msg)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    init {
        loadHome()
        viewModelScope.launch {
            prefs.homeRows.collectLatest { rows ->
                // Give the home request the first network slots; category rows follow right after.
                homeSettled.await()
                ensureCategories(rows)
            }
        }
        viewModelScope.launch {
            container.refreshSignals.drop(1).collect { refreshInBackground() }
        }
    }

    private fun buildState(
        rowConfigs: List<HomeRowConfig>,
        recentItems: List<RecentEntry>,
        hero: HeroState,
        categories: Map<String, RowFetch>,
        msg: String?
    ): HomeUiState {
        val rows = rowConfigs.filter { it.enabled }.mapNotNull { cfg ->
            when {
                cfg.id == HomeRowIds.RECENT -> {
                    if (recentItems.isEmpty()) null
                    else HomeRowUi(
                        id = cfg.id,
                        title = homeRowDisplayTitle(cfg.id, cfg.title),
                        entries = recentItems.map {
                            HomeRowEntry(it.item, l("Aberto recentemente", "Recently opened"))
                        }
                    )
                }
                cfg.id.startsWith("source:") -> {
                    val data = hero.data
                    when {
                        data == null && hero.loading -> HomeRowUi(cfg.id, homeRowDisplayTitle(cfg.id, cfg.title), isLoading = true)
                        data == null && hero.error != null -> HomeRowUi(cfg.id, homeRowDisplayTitle(cfg.id, cfg.title), error = hero.error)
                        else -> {
                            val row = data?.rows?.firstOrNull { it.id == cfg.id }
                            if (row == null) {
                                HomeRowUi(cfg.id, homeRowDisplayTitle(cfg.id, cfg.title), error = l("Linha não encontrada na página inicial.", "Row not found on the home page."))
                            } else {
                                HomeRowUi(cfg.id, homeRowDisplayTitle(cfg.id, cfg.title), entries = row.items.take(16).map { HomeRowEntry(it) })
                            }
                        }
                    }
                }
                cfg.id.startsWith(HomeRowIds.CATEGORY_PREFIX) -> {
                    val slug = cfg.id.removePrefix(HomeRowIds.CATEGORY_PREFIX)
                    when (val fetch = categories[slug]) {
                        null, RowFetch.Loading -> HomeRowUi(cfg.id, cfg.title, isLoading = true)
                        is RowFetch.Success -> HomeRowUi(cfg.id, cfg.title, entries = fetch.items.map { HomeRowEntry(it) })
                        is RowFetch.Error -> HomeRowUi(cfg.id, cfg.title, error = fetch.message)
                    }
                }
                else -> null
            }
        }
        // Rows that exist on the source's home page but are not in the saved row settings yet
        // (for example a new section added by the source) are shown automatically.
        val configuredIds = rowConfigs.mapTo(mutableSetOf()) { it.id }
        val extraSourceRows = hero.data?.rows.orEmpty()
            .filter { row -> row.id.startsWith("source:") && row.id !in configuredIds && row.items.isNotEmpty() }
            .map { row ->
                HomeRowUi(
                    id = row.id,
                    title = row.title,
                    entries = row.items.take(16).map { HomeRowEntry(it) }
                )
            }
        // Extra source rows go right after the last configured source row, so the home screen
        // follows the source's own order before the category rows.
        val lastSourceIndex = rows.indexOfLast { it.id.startsWith("source:") }
        val mergedRows = when {
            extraSourceRows.isEmpty() -> rows
            lastSourceIndex >= 0 -> rows.take(lastSourceIndex + 1) + extraSourceRows + rows.drop(lastSourceIndex + 1)
            else -> rows + extraSourceRows
        }
        val featured = buildHero(hero.data)
        val heroError = hero.error.takeIf { featured.isEmpty() && !hero.loading }
        return HomeUiState(
            featured = featured,
            heroLoading = hero.loading && featured.isEmpty(),
            heroError = heroError,
            rows = mergedRows,
            message = msg
        )
    }

    private fun loadHome(forceNetwork: Boolean = false) {
        homeRequestId += 1
        val request = homeRequestId
        homeLoading.value = true
        homeError.value = null
        viewModelScope.launch {
            // 1) Show the last saved home page right away, so the screen is never blank.
            if (homeData.value == null) {
                val cached = try {
                    content.peekHome()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (cached != null && request == homeRequestId) {
                    homeData.value = cached
                }
            }
            // 2) Fetch fresh data when needed and swap the content in when it arrives.
            val age = try {
                content.homeAgeMs()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val appJustStarted = System.currentTimeMillis() - container.processStartedAtMs < APP_START_FORCE_MS
            val mustFetchNow = forceNetwork || homeData.value == null || age == null ||
                age >= HOME_FRESH_WINDOW_MS || appJustStarted
            try {
                val data = if (mustFetchNow) content.refreshHome() else content.getHome()
                if (request == homeRequestId) {
                    homeData.value = data
                    homeError.value = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (request == homeRequestId && homeData.value == null) {
                    homeError.value = e.userMessage()
                }
            } finally {
                if (request == homeRequestId) homeLoading.value = false
                if (!homeSettled.isCompleted) homeSettled.complete(Unit)
            }
        }
    }

    /**
     * Quiet refresh: keeps the current screen, fetches fresh data only when the cached home
     * page is older than the freshness window, and updates rows in place.
     */
    private fun refreshInBackground(force: Boolean = false) {
        if (backgroundRefreshing) return
        backgroundRefreshing = true
        val request = homeRequestId
        viewModelScope.launch {
            try {
                val age = try {
                    content.homeAgeMs()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                val shouldFetch = force || age == null || age >= HOME_FRESH_WINDOW_MS
                android.util.Log.d("PFTRefresh", "home signal ageMs=$age fetch=$shouldFetch")
                if (!shouldFetch) return@launch
                val data = content.refreshHome()
                android.util.Log.d("PFTRefresh", "home refreshed rows=${data.rows.size} featured=${data.featured.size}")
                if (request == homeRequestId) {
                    homeData.value = data
                    homeError.value = null
                    homeLoading.value = false
                }
                refreshCategoriesInBackground()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent refresh: keep what is on screen and try again on the next signal.
            } finally {
                backgroundRefreshing = false
            }
        }
    }

    private suspend fun refreshCategoriesInBackground() {
        val currentRows = try {
            prefs.homeRows.first()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        currentRows
            .filter { it.enabled && it.id.startsWith(HomeRowIds.CATEGORY_PREFIX) }
            .forEach { cfg ->
                val slug = cfg.id.removePrefix(HomeRowIds.CATEGORY_PREFIX)
                if (categoryJobs[slug]?.isActive == true) return@forEach
                categoryJobs[slug] = viewModelScope.launch {
                    try {
                        // Cache-aware: fetches only when the row's copy is older than the window.
                        val page = content.getCategory(slug, 1)
                        updateCategory(slug, RowFetch.Success(page.items.take(16)))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Keep the row that is already on screen.
                    }
                }
            }
    }

    private fun ensureCategories(rowConfigs: List<HomeRowConfig>) {
        rowConfigs
            .filter { it.enabled && it.id.startsWith(HomeRowIds.CATEGORY_PREFIX) }
            .forEach { cfg ->
                val slug = cfg.id.removePrefix(HomeRowIds.CATEGORY_PREFIX)
                if (categoryStates.value[slug] == null && categoryJobs[slug]?.isActive != true) {
                    fetchCategory(slug)
                }
            }
    }

    private fun fetchCategory(slug: String) {
        categoryJobs[slug]?.cancel()
        updateCategory(slug, RowFetch.Loading)
        categoryJobs[slug] = viewModelScope.launch {
            try {
                val page = content.getCategory(slug, 1)
                updateCategory(slug, RowFetch.Success(page.items.take(16)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateCategory(slug, RowFetch.Error(e.userMessage()))
            }
        }
    }

    private fun updateCategory(slug: String, fetch: RowFetch) {
        categoryStates.update { current -> current + (slug to fetch) }
    }

    fun refresh() {
        homeData.value = null
        categoryStates.value = emptyMap()
        categoryJobs.values.forEach { it.cancel() }
        categoryJobs.clear()
        loadHome(forceNetwork = true)
        viewModelScope.launch {
            ensureCategories(prefs.homeRows.first())
        }
    }

    fun retryRow(rowId: String) {
        if (rowId.startsWith(HomeRowIds.CATEGORY_PREFIX)) {
            fetchCategory(rowId.removePrefix(HomeRowIds.CATEGORY_PREFIX))
        } else {
            refresh()
        }
    }

    fun toggleWatchlist(item: MediaItem) {
        viewModelScope.launch {
            try {
                val saved = library.toggleWatchlist(item)
                message.value = if (saved) l("Adicionado à Minha Lista", "Added to My List") else l("Removido da Minha Lista", "Removed from My List")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.value = e.userMessage()
            }
        }
    }

    fun recordOpened(item: MediaItem) {
        viewModelScope.launch {
            try {
                library.recordOpened(item)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Recent history is best-effort.
            }
        }
    }

    fun clearMessage() {
        message.value = null
    }
}

    /**
     * Home slideshow list: new series first (badge "Novo"), or the most popular series when
     * there are no new series; new movies first, or the most popular movies when there are no
     * new movies ("Mais assistidos" row order, then rating). Falls back to the source's own
     * highlights when nothing else is available.
     */
internal fun buildHero(data: HomeData?): List<MediaItem> {
        if (data == null) return emptyList()
        val featuredById = data.featured.associateBy { it.id }
        val popularity = mutableMapOf<String, Int>()
        data.rows.filter { row ->
            val t = row.title.lowercase()
            t.contains("mais assistidos") || t.contains("populares") || t.contains("em alta") || t.contains("top")
        }.forEach { row ->
            row.items.forEach { item -> if (item.id !in popularity) popularity[item.id] = popularity.size }
        }
        val heroRows = data.rows.filterNot { row ->
            row.id.endsWith("ultimos-episodios") ||
                row.title.contains("episódio", ignoreCase = true) ||
                row.title.contains("episode", ignoreCase = true)
        }
        val all = (heroRows.flatMap { it.items } + data.featured)
            .filter { it.episodeLabel.isNullOrBlank() }
            .distinctBy { it.id }
        val byPopularity = compareBy<MediaItem> { popularity[it.id] ?: Int.MAX_VALUE }
            .thenByDescending { it.rating ?: 0.0 }
        val series = all.filter { it.type == MediaType.SERIES }
        val movies = all.filter { it.type == MediaType.MOVIE }
        val newSeries = series.filter { it.badge.equals("Novo", ignoreCase = true) }
        val popularSeries = series.sortedWith(byPopularity)
        val chosenSeries = if (newSeries.isNotEmpty()) {
            (newSeries + popularSeries.filter { candidate -> newSeries.none { it.id == candidate.id } })
                .take(maxOf(4, newSeries.size.coerceAtMost(6)))
        } else {
            popularSeries.take(5)
        }
        val newMovies = movies.filter { it.badge.equals("Novo", ignoreCase = true) }
        val popularMovies = movies.sortedWith(byPopularity)
        val chosenMovies = if (newMovies.isNotEmpty()) newMovies.take(6) else popularMovies.take(5)
        val ordered = (chosenSeries + chosenMovies).distinctBy { it.id }.map { item ->
            val heroCopy = featuredById[item.id]
            val backdrop = item.backdropUrl ?: heroCopy?.backdropUrl
            if (backdrop != null && backdrop != item.backdropUrl) item.copy(backdropUrl = backdrop) else item
        }
        return ordered.ifEmpty { data.featured }.take(12)
    }
