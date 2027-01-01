package com.application.multiflix.ui

import com.application.multiflix.BuildConfig
import com.application.multiflix.update.AppChangelog
import com.application.multiflix.update.ChangelogAction
import com.application.multiflix.update.ChangelogItem
import com.application.multiflix.update.ReleaseNote
import com.application.multiflix.update.UpdateState
import com.application.multiflix.update.changelogAction
import com.application.multiflix.update.ReleaseInfo
import com.application.multiflix.ui.components.FocusOnEnter
import com.application.multiflix.ui.components.ButtonStyle
import com.application.multiflix.ui.components.AppDialog
import com.application.multiflix.ui.components.AppButton
import com.application.multiflix.i18n.l
import com.application.multiflix.i18n.AppStrings
import com.application.multiflix.i18n.AppLanguage
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.application.multiflix.R
import com.application.multiflix.core.userMessage
import com.application.multiflix.data.live.EpgProgramme
import com.application.multiflix.data.live.LiveChannel
import com.application.multiflix.data.live.LiveEmbedItem
import com.application.multiflix.data.live.LiveSection
import com.application.multiflix.domain.model.Collection
import com.application.multiflix.domain.model.Genre
import com.application.multiflix.domain.model.HomeRowIds
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.PlaybackAction
import com.application.multiflix.ui.catalog.CatalogScreen
import com.application.multiflix.ui.catalog.CatalogSort
import com.application.multiflix.ui.collections.CollectionsScreen
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.rememberHorizontalFocusWrap
import com.application.multiflix.ui.components.ProvideVisibleOnlyBringIntoView
import com.application.multiflix.ui.components.SnackbarMessage
import com.application.multiflix.ui.details.DetailsScreen
import com.application.multiflix.ui.genres.GenresScreen
import com.application.multiflix.ui.home.HomeScreen
import com.application.multiflix.ui.home.HomeRowUi
import com.application.multiflix.ui.live.EmbedPlayerScreen
import com.application.multiflix.ui.live.LiveDirectoryListScreen
import com.application.multiflix.ui.live.LiveHubScreen
import com.application.multiflix.ui.live.LiveListScreen
import com.application.multiflix.ui.live.LivePlayerScreen
import com.application.multiflix.ui.mylist.MyListScreen
import com.application.multiflix.ui.player.NativePlayerScreen
import com.application.multiflix.ui.player.InAppPlayerScreen
import com.application.multiflix.ui.search.SearchScreen
import com.application.multiflix.ui.settings.SettingsScreen
import com.application.multiflix.ui.theme.MultiFlixColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class NavTab {
    HOME,
    MOVIES,
    SERIES,
    COLLECTIONS,
    GENRES,
    MY_LIST,
    LIVE,
    SEARCH,
    SETTINGS
}

/** Label of a top-menu tab in the current app language. */
fun navTabLabel(tab: NavTab): String = when (tab) {
    NavTab.HOME -> l("Início", "Home")
    NavTab.MOVIES -> l("Filmes", "Movies")
    NavTab.SERIES -> l("Séries", "Series")
    NavTab.COLLECTIONS -> l("Coleções", "Collections")
    NavTab.GENRES -> l("Gêneros", "Genres")
    NavTab.MY_LIST -> l("Minha Lista", "My List")
    NavTab.LIVE -> l("TV em Directo", "Live TV")
    NavTab.SEARCH -> l("Buscar", "Search")
    NavTab.SETTINGS -> l("Configurações", "Settings")
}

sealed interface Screen {
    data object Home : Screen
    data class Catalog(
        val title: String,
        val contentType: MediaType?,
        val genre: Genre? = null,
        val collection: Collection? = null,
        val canGoBack: Boolean = false,
        val initialSort: CatalogSort = CatalogSort.RECENT
    ) : Screen

    data object Collections : Screen
    data object Genres : Screen
    data class Details(val item: MediaItem) : Screen
    data object Search : Screen
    data object MyList : Screen
    data object LiveHub : Screen
    data class LiveList(val section: LiveSection) : Screen
    data class LivePlayer(
        val channels: List<LiveChannel>,
        val startIndex: Int,
        val epg: Map<String, List<EpgProgramme>>
    ) : Screen
    data class EmbedPlayer(
        val items: List<LiveEmbedItem>,
        val startIndex: Int
    ) : Screen
    data object Settings : Screen
    data class InAppPlayer(val action: PlaybackAction.OpenSourcePage) : Screen
    data class NativePlayer(val action: PlaybackAction.NativePlayback) : Screen
}

private class StackEntry(
    val id: Long,
    val screen: Screen,
    val store: ViewModelStore = ViewModelStore()
) : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore
        get() = store
}

private fun rootScreenFor(tab: NavTab, catalogSort: CatalogSort = CatalogSort.RECENT): Screen = when (tab) {
    NavTab.HOME -> Screen.Home
    NavTab.MOVIES -> Screen.Catalog(
        title = l("Filmes", "Movies"),
        contentType = MediaType.MOVIE,
        initialSort = catalogSort
    )
    NavTab.SERIES -> Screen.Catalog(
        title = l("Séries", "Series"),
        contentType = MediaType.SERIES,
        initialSort = catalogSort
    )
    NavTab.COLLECTIONS -> Screen.Collections
    NavTab.GENRES -> Screen.Genres
    NavTab.SEARCH -> Screen.Search
    NavTab.MY_LIST -> Screen.MyList
    NavTab.LIVE -> Screen.LiveHub
    NavTab.SETTINGS -> Screen.Settings
}

/** True when [screen] is the root screen of [tab], independent of its initial sort. */
private fun isRootScreenOf(tab: NavTab, screen: Screen): Boolean = when (tab) {
    NavTab.HOME -> screen is Screen.Home
    NavTab.MOVIES -> screen is Screen.Catalog && !screen.canGoBack && screen.genre == null &&
        screen.collection == null && screen.contentType == MediaType.MOVIE
    NavTab.SERIES -> screen is Screen.Catalog && !screen.canGoBack && screen.genre == null &&
        screen.collection == null && screen.contentType == MediaType.SERIES
    NavTab.COLLECTIONS -> screen is Screen.Collections
    NavTab.GENRES -> screen is Screen.Genres
    NavTab.SEARCH -> screen is Screen.Search
    NavTab.MY_LIST -> screen is Screen.MyList
    NavTab.LIVE -> screen is Screen.LiveHub
    NavTab.SETTINGS -> screen is Screen.Settings
}

@Composable
fun MultiFlixRoot(
    accountLabel: String? = null,
    onAccountClick: (() -> Unit)? = null,
    openSettingsRequest: Int = 0,
    onFullscreenChange: (Boolean) -> Unit = {}
) {
    val container = LocalAppContainer.current
    var nextEntryId by remember { mutableStateOf(1L) }
    var stack by remember { mutableStateOf(listOf(StackEntry(0L, Screen.Home))) }
    var currentTab by remember { mutableStateOf(NavTab.HOME) }
    var globalMessage by remember { mutableStateOf<String?>(null) }
    var resolvingPlatformTitle by remember { mutableStateOf<String?>(null) }
    val saveableStateHolder = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val savedLanguage by container.preferences.appLanguage.collectAsState(initial = null as AppLanguage?)
    LaunchedEffect(savedLanguage) { savedLanguage?.let { AppStrings.updateLanguage(it) } }
    val updateState by container.appUpdater.state.collectAsState()
    var mandatoryUpdate by remember { mutableStateOf<ReleaseInfo?>(null) }
    var changelogNote by remember { mutableStateOf<ReleaseNote?>(null) }
    val watchNextOpenId by container.watchNextOpenItemId.collectAsState()

    // Keep the found update mandatory until the installer finishes, even when the
    // background check changes state or playback temporarily hides the dialog.
    LaunchedEffect(updateState) {
        when (val s = updateState) {
            is UpdateState.Available -> mandatoryUpdate = s.release
            is UpdateState.Downloading -> mandatoryUpdate = s.release
            is UpdateState.NeedsPermission -> mandatoryUpdate = s.release
            is UpdateState.Installing -> mandatoryUpdate = s.release
            is UpdateState.Error -> s.release?.let { mandatoryUpdate = it }
            UpdateState.Idle -> mandatoryUpdate = null
            else -> Unit
        }
    }

    // Small "what's new" popup once after the app updates to a new version.
    LaunchedEffect(Unit) {
        val currentCode = BuildConfig.VERSION_CODE
        val prefs = container.preferences
        val lastSeen = prefs.lastSeenVersionCode()
        val info = runCatching {
            container.appContext.packageManager.getPackageInfo(container.appContext.packageName, 0)
        }.getOrNull()
        when (changelogAction(lastSeen, currentCode, info?.firstInstallTime ?: 0L, info?.lastUpdateTime ?: 0L)) {
            ChangelogAction.NONE -> Unit
            ChangelogAction.SAVE_ONLY -> prefs.saveLastSeenVersionCode(currentCode)
            ChangelogAction.SHOW -> {
                prefs.saveLastSeenVersionCode(currentCode)
                AppChangelog.noteFor(currentCode)?.let { changelogNote = it }
            }
        }
    }

    // Opened from a Watch Next / recently watched tile on the TV home screen: show the title details.
    LaunchedEffect(watchNextOpenId) {
        val id = watchNextOpenId ?: return@LaunchedEffect
        // Read the recent list before clearing the request: changing the request state first
        // would cancel this effect (key change) while the Room query is still suspended.
        val item = try {
            container.libraryRepository.observeRecent().first().firstOrNull { it.item.id == id }?.item
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        container.consumeWatchNextOpen()
        android.util.Log.d("MultiFlixWatchNext", "open request id=$id found=${item != null}")
        if (item != null) {
            stack.forEach { it.store.clear() }
            val homeId = nextEntryId
            nextEntryId += 2
            stack = listOf(
                StackEntry(homeId, Screen.Home),
                StackEntry(homeId + 1, Screen.Details(item))
            )
            currentTab = NavTab.HOME
            globalMessage = null
        } else {
            globalMessage = l("Conteúdo não encontrado no histórico.", "Title not found in history.")
        }
    }

    val current = stack.last()
    val isFullscreen = current.screen is Screen.InAppPlayer || current.screen is Screen.NativePlayer ||
        current.screen is Screen.LivePlayer || current.screen is Screen.EmbedPlayer

    fun navigate(screen: Screen) {
        val id = nextEntryId
        nextEntryId += 1
        stack = stack + StackEntry(id, screen)
    }

    fun pop() {
        if (stack.size <= 1) return
        val removed = stack.last()
        stack = stack.dropLast(1)
        removed.store.clear()
    }

    fun selectTab(tab: NavTab) {
        if (tab == currentTab && stack.size == 1 && isRootScreenOf(tab, stack.first().screen)) {
            // Choosing the active tab again asks the visible screen to refresh its data.
            container.signalRefresh()
            return
        }
        stack.forEach { it.store.clear() }
        val id = nextEntryId
        nextEntryId += 1
        stack = listOf(StackEntry(id, rootScreenFor(tab)))
        currentTab = tab
        globalMessage = null
    }

    fun openPlayback(action: PlaybackAction?) {
        when (action) {
            is PlaybackAction.OpenSourcePage -> navigate(Screen.InAppPlayer(action))
            is PlaybackAction.NativePlayback -> navigate(Screen.NativePlayer(action))
            is PlaybackAction.Unavailable -> globalMessage = action.reason
            null -> globalMessage = l(
                "Não foi possível abrir a reprodução.",
                "Could not start playback."
            )
        }
    }

    fun playItem(item: MediaItem) {
        openPlayback(
            container.playbackResolver.websiteAction(
                canonicalId = item.id,
                title = item.title,
                posterUrl = item.posterUrl,
                backdropUrl = item.backdropUrl,
                itemId = item.id,
                mediaType = item.type
            )
        )
    }

    // Service catalog (search filter) items live in a bundled index; the click resolves the title
    // to the active source, so details, watchlist and playback keep using active-source ids.
    fun openPlatformItem(item: MediaItem) {
        if (resolvingPlatformTitle != null) return
        resolvingPlatformTitle = item.title
        scope.launch {
            try {
                val resolved = container.platformItemResolver.resolve(item)
                if (resolved != null) {
                    navigate(Screen.Details(resolved))
                } else {
                    globalMessage = l(
                        "“${item.title}” não está disponível na fonte ativa.",
                        "“${item.title}” is not available on the active source."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                globalMessage = e.userMessage()
            } finally {
                resolvingPlatformTitle = null
            }
        }
    }

    fun openRowAll(row: HomeRowUi) {
        if (row.id.startsWith(HomeRowIds.CATEGORY_PREFIX)) {
            // Category rows keep the existing genre catalog (sourced from the category page).
            val slug = row.id.removePrefix(HomeRowIds.CATEGORY_PREFIX)
            navigate(
                Screen.Catalog(
                    title = row.title,
                    contentType = null,
                    genre = Genre(slug = slug, name = row.title),
                    canGoBack = true
                )
            )
            return
        }
        val target = homeRowTarget(row.id, row.title) ?: return
        // Switch the top menu to the matching Filmes/Séries tab with its sort selected.
        stack.forEach { it.store.clear() }
        val id = nextEntryId
        nextEntryId += 1
        stack = listOf(StackEntry(id, rootScreenFor(target.tab, target.sort)))
        currentTab = target.tab
        globalMessage = null
    }

    BackHandler(enabled = stack.size > 1 || currentTab != NavTab.HOME) {
        when {
            stack.size > 1 -> pop()
            currentTab != NavTab.HOME -> selectTab(NavTab.HOME)
        }
    }

    // AuthGate asks to open Settings (e.g. from the subscription expiry warning).
    LaunchedEffect(openSettingsRequest) {
        if (openSettingsRequest > 0) selectTab(NavTab.SETTINGS)
    }
    LaunchedEffect(isFullscreen) { onFullscreenChange(isFullscreen) }

    ProvideVisibleOnlyBringIntoView {
    Box(modifier = Modifier.fillMaxSize().background(MultiFlixColors.Background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!isFullscreen) {
                TopBar(
                    selectedTab = currentTab,
                    onTabSelected = ::selectTab,
                    accountLabel = accountLabel,
                    onAccountClick = onAccountClick
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val entry = current
                CompositionLocalProvider(LocalViewModelStoreOwner provides entry) {
                    saveableStateHolder.SaveableStateProvider(entry.id) {
                        key(entry.id) {
                            when (val screen = entry.screen) {
                                Screen.Home -> HomeScreen(
                                    onItemClick = { navigate(Screen.Details(it)) },
                                    onPlayItem = { playItem(it) },
                                    onOpenRowAll = ::openRowAll
                                )
                                is Screen.Catalog -> {
                                    val isRootTabCatalog = !screen.canGoBack && screen.genre == null &&
                                        screen.collection == null && screen.contentType != null
                                    val catalogTitle = if (isRootTabCatalog) {
                                        navTabLabel(
                                            if (screen.contentType == MediaType.MOVIE) NavTab.MOVIES
                                            else NavTab.SERIES
                                        )
                                    } else {
                                        screen.title
                                    }
                                    CatalogScreen(
                                        title = catalogTitle,
                                        contentType = screen.contentType,
                                        genre = screen.genre,
                                        collection = screen.collection,
                                        initialSort = screen.initialSort,
                                        onItemClick = { navigate(Screen.Details(it)) },
                                        onPlatformItemClick = ::openPlatformItem,
                                        onBack = if (screen.canGoBack) ({ pop() }) else null
                                    )
                                }
                                Screen.Collections -> CollectionsScreen(
                                    onCollectionClick = { collection ->
                                        navigate(
                                            Screen.Catalog(
                                                title = collection.title,
                                                contentType = null,
                                                collection = collection,
                                                canGoBack = true
                                            )
                                        )
                                    }
                                )
                                Screen.Genres -> GenresScreen(
                                    onGenreClick = { genre ->
                                        navigate(
                                            Screen.Catalog(
                                                title = genre.name,
                                                contentType = null,
                                                genre = genre,
                                                canGoBack = true
                                            )
                                        )
                                    }
                                )
                                Screen.Search -> SearchScreen(
                                    onItemClick = { navigate(Screen.Details(it)) },
                                    onPlatformItemClick = ::openPlatformItem
                                )
                                Screen.MyList -> MyListScreen(
                                    onItemClick = { navigate(Screen.Details(it)) },
                                    onExplore = { selectTab(NavTab.MOVIES) }
                                )
                                Screen.LiveHub -> LiveHubScreen(
                                    onOpenSection = { navigate(Screen.LiveList(it)) }
                                )
                                is Screen.LiveList -> if (screen.section == LiveSection.PORTUGAL) {
                                    LiveListScreen(
                                        section = screen.section,
                                        onPlay = { channels, startIndex, epg ->
                                            navigate(Screen.LivePlayer(channels, startIndex, epg))
                                        }
                                    )
                                } else {
                                    LiveDirectoryListScreen(
                                        section = screen.section,
                                        onPlay = { items, startIndex ->
                                            navigate(Screen.EmbedPlayer(items, startIndex))
                                        }
                                    )
                                }
                                is Screen.LivePlayer -> LivePlayerScreen(
                                    channels = screen.channels,
                                    startIndex = screen.startIndex,
                                    epg = screen.epg,
                                    onClose = ::pop
                                )
                                is Screen.EmbedPlayer -> EmbedPlayerScreen(
                                    items = screen.items,
                                    startIndex = screen.startIndex,
                                    onClose = ::pop
                                )
                                Screen.Settings -> SettingsScreen()
                                is Screen.Details -> DetailsScreen(
                                    preview = screen.item,
                                    onPlay = ::openPlayback
                                )
                                is Screen.InAppPlayer -> InAppPlayerScreen(
                                    action = screen.action,
                                    onClose = ::pop
                                )
                                is Screen.NativePlayer -> NativePlayerScreen(
                                    action = screen.action,
                                    onClose = ::pop
                                )
                            }
                        }
                    }
                }
            }
        }
        SnackbarMessage(
            message = globalMessage,
            onDismiss = { globalMessage = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
        )
        val openingTitle = resolvingPlatformTitle
        if (openingTitle != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x9905070C)),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(MultiFlixColors.Surface)
                        .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(14.dp))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = MultiFlixColors.Accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    AppText(
                        text = l("Abrindo “$openingTitle”…", "Opening “$openingTitle”…"),
                        size = 13.sp,
                        weight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
        val mandatoryRelease = mandatoryUpdate
        val noteToShow = changelogNote
        if (noteToShow != null && !isFullscreen && mandatoryRelease == null && savedLanguage != null) {
            ChangelogDialog(note = noteToShow, onDismiss = { changelogNote = null })
        }
        if (mandatoryRelease != null && !isFullscreen && resolvingPlatformTitle == null && savedLanguage != null) {
            MandatoryUpdateDialog(
                release = mandatoryRelease,
                state = updateState,
                onInstall = { container.appUpdater.downloadAndInstall() }
            )
        }
    }
    }
}

/**
 * Notes body of the update dialogs: scrolls with touch and with TV Up/Down (the dialog
 * passes its own preview-key handler so D-pad scrolling works while the button has focus).
 */
@Composable
private fun ChangelogNotes(
    items: List<ChangelogItem>,
    scrollState: androidx.compose.foundation.ScrollState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        items.forEach { item ->
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppText(text = "•", size = 14.sp, weight = FontWeight.Bold, color = MultiFlixColors.AccentWarm)
                AppText(
                    text = l(item.pt, item.en),
                    size = 13.sp,
                    color = MultiFlixColors.TextPrimary,
                    lineHeight = 19.sp
                )
            }
        }
    }
}

@Composable
private fun rememberDialogScrollKeys(
    scrollState: androidx.compose.foundation.ScrollState
): (KeyEvent) -> Boolean = remember(scrollState) {
    { event ->
        when (event.key) {
            Key.DirectionUp, Key.DirectionDown -> {
                if (event.type == KeyEventType.KeyDown) {
                    val delta = if (event.key == Key.DirectionDown) 96f else -96f
                    scrollState.dispatchRawDelta(delta)
                }
                true
            }
            else -> false
        }
    }
}

@Composable
private fun DialogFooter(
    scrollState: androidx.compose.foundation.ScrollState,
    button: @Composable () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        if (scrollState.maxValue > 0) {
            AppText(
                text = l("▲▼ para percorrer", "▲▼ to scroll"),
                size = 11.sp,
                color = MultiFlixColors.TextMuted,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        button()
    }
}

@Composable
private fun ChangelogDialog(
    note: ReleaseNote,
    onDismiss: () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    val scrollState = rememberScrollState()
    AppDialog(
        title = l("Novidades da versão ${note.versionName}", "What's new in version ${note.versionName}"),
        onDismiss = onDismiss,
        maxHeightFraction = 0.74f,
        onPreviewKey = rememberDialogScrollKeys(scrollState)
    ) {
        AppText(
            text = l("O que mudou nesta atualização:", "What changed in this update:"),
            size = 13.sp,
            color = MultiFlixColors.TextSecondary,
            lineHeight = 19.sp
        )
        ChangelogNotes(
            items = note.items,
            scrollState = scrollState,
            modifier = Modifier.weight(1f, fill = false)
        )
        DialogFooter(scrollState) {
            AppButton(
                text = l("Fechar", "Close"),
                onClick = onDismiss,
                style = ButtonStyle.PRIMARY,
                focusRequester = closeFocus
            )
        }
        FocusOnEnter(closeFocus, delayMs = 200)
    }
}

@Composable
private fun MandatoryUpdateDialog(
    release: ReleaseInfo,
    state: UpdateState,
    onInstall: () -> Unit
) {
    val installFocus = remember { FocusRequester() }
    val scrollState = rememberScrollState()
    val notes = remember(release) {
        AppChangelog.noteFor(release.versionCode)?.items?.takeIf { it.isNotEmpty() } ?: release.notes
    }
    AppDialog(
        title = l("Atualização obrigatória", "Required update"),
        onDismiss = {},
        maxHeightFraction = 0.74f,
        dismissible = false,
        onPreviewKey = rememberDialogScrollKeys(scrollState)
    ) {
        AppText(
            text = l(
                "MultiFlix ${release.versionName} (${release.versionCode}) está disponível. Instale esta atualização para continuar.",
                "MultiFlix ${release.versionName} (${release.versionCode}) is available. Install this update to continue."
            ),
            size = 13.sp,
            color = MultiFlixColors.TextSecondary,
            lineHeight = 19.sp
        )
        if (notes.isNotEmpty()) {
            AppText(
                text = l("O que mudou nesta atualização:", "What changed in this update:"),
                size = 13.sp,
                color = MultiFlixColors.TextSecondary,
                lineHeight = 19.sp
            )
            ChangelogNotes(
                items = notes,
                scrollState = scrollState,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
        val status = when (state) {
            is UpdateState.Downloading -> {
                val pct = if (state.totalBytes > 0) (state.downloadedBytes * 100 / state.totalBytes).coerceIn(0, 100) else 0
                l("Baixando ${release.versionName}… $pct%", "Downloading ${release.versionName}… $pct%")
            }
            is UpdateState.NeedsPermission ->
                l("Permita instalar apps desconhecidos para este app e toque de novo em Continuar.", "Allow installing unknown apps for this app, then press Continue again.")
            is UpdateState.Installing ->
                l("Abrindo o instalador do Android para ${release.versionName}…", "Opening the Android installer for ${release.versionName}…")
            is UpdateState.Error -> state.message
            else -> null
        }
        if (status != null) {
            AppText(
                text = status,
                size = 12.sp,
                color = if (state is UpdateState.Error) MultiFlixColors.Error else MultiFlixColors.TextSecondary,
                lineHeight = 18.sp
            )
        }
        DialogFooter(scrollState) {
            val label = when (state) {
                is UpdateState.Error -> l("Tentar novamente", "Try again")
                is UpdateState.NeedsPermission -> l("Continuar", "Continue")
                else -> l("Instalar agora", "Install now")
            }
            AppButton(
                text = label,
                onClick = onInstall,
                style = ButtonStyle.PRIMARY,
                focusRequester = installFocus
            )
        }
        FocusOnEnter(installFocus, delayMs = 200)
    }
}

@Composable
private fun TopBar(
    selectedTab: NavTab,
    onTabSelected: (NavTab) -> Unit,
    accountLabel: String? = null,
    onAccountClick: (() -> Unit)? = null
) {
    val hasAccount = accountLabel != null && onAccountClick != null
    val focusWrap = rememberHorizontalFocusWrap()
    val itemCount = NavTab.entries.size + if (hasAccount) 1 else 0
    Column(modifier = Modifier.fillMaxWidth().background(MultiFlixColors.BackgroundElevated)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(focusWrap.wrapModifier(itemCount))
                .height(62.dp)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_brand),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp)
                )
                AppText(
                    text = "MULTIFLIX",
                    size = 15.sp,
                    weight = FontWeight.Black,
                    letterSpacing = 0.5.sp,
                    maxLines = 1
                )
                AppText(
                    text = "TV",
                    size = 11.sp,
                    weight = FontWeight.Black,
                    color = MultiFlixColors.AccentWarm,
                    maxLines = 1
                )
            }
            NavTab.entries.forEachIndexed { index, tab ->
                NavTabItem(
                    label = navTabLabel(tab),
                    selected = tab == selectedTab,
                    onClick = { onTabSelected(tab) },
                    focusRequester = focusWrap.requester(index),
                    onFocusedChange = { focusWrap.onFocusedChange(index, it) }
                )
            }
            if (accountLabel != null && onAccountClick != null) {
                Spacer(modifier = Modifier.weight(1f))
                val accountIndex = NavTab.entries.size
                AccountChip(
                    label = accountLabel,
                    onClick = onAccountClick,
                    focusRequester = focusWrap.requester(accountIndex),
                    onFocusedChange = { focusWrap.onFocusedChange(accountIndex, it) }
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MultiFlixColors.Outline.copy(alpha = 0.55f))
        )
    }
}

@Composable
private fun AccountChip(
    label: String,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    onFocusedChange: ((Boolean) -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .padding(start = 6.dp)
            .widthIn(max = 230.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                onFocusedChange?.invoke(it.isFocused)
            }
            .clip(shape)
            .background(if (focused) MultiFlixColors.Accent else MultiFlixColors.SurfaceHigh)
            .border(1.dp, if (focused) Color.White else MultiFlixColors.Outline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        AppText(
            text = label,
            size = 11.sp,
            weight = FontWeight.SemiBold,
            color = if (focused) Color.White else MultiFlixColors.TextPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun NavTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    onFocusedChange: ((Boolean) -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, tween(120), label = "navTabScale")
    val shape = RoundedCornerShape(9.dp)
    val background = when {
        focused -> MultiFlixColors.Accent
        selected -> MultiFlixColors.SurfaceHigh
        else -> Color.Transparent
    }
    val foreground = when {
        focused -> Color.White
        selected -> MultiFlixColors.TextPrimary
        else -> MultiFlixColors.TextSecondary
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    ) {
        Box(
            modifier = Modifier
                .height(34.dp)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged {
                    focused = it.isFocused
                    onFocusedChange?.invoke(it.isFocused)
                }
                .clip(shape)
                .background(background)
                .then(if (focused) Modifier.border(1.5.dp, Color.White, shape) else Modifier)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick
                )
                .padding(horizontal = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            AppText(
                text = label,
                size = 13.sp,
                weight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
                color = foreground,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .padding(top = 3.dp)
                .width(18.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(if (selected) MultiFlixColors.Accent else Color.Transparent)
        )
    }
}
