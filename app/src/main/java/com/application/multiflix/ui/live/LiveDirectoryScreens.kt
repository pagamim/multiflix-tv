package com.application.multiflix.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.application.multiflix.data.live.LiveDirectoryChannel
import com.application.multiflix.data.live.LiveDirectoryMatch
import com.application.multiflix.data.live.LiveEmbedItem
import com.application.multiflix.data.live.LiveMatchStatus
import com.application.multiflix.data.live.LiveSection
import com.application.multiflix.data.live.liveChannelCategories
import com.application.multiflix.data.live.liveSportChannels
import com.application.multiflix.i18n.l
import com.application.multiflix.ui.appViewModel
import com.application.multiflix.ui.components.AppButton
import com.application.multiflix.ui.components.AppChip
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.ButtonStyle
import com.application.multiflix.ui.components.EmptyState
import com.application.multiflix.ui.components.ErrorState
import com.application.multiflix.ui.components.FocusOnEnter
import com.application.multiflix.ui.components.LoadingState
import com.application.multiflix.ui.components.SmallBadge
import com.application.multiflix.ui.components.SnackbarMessage
import com.application.multiflix.ui.components.rememberHorizontalFocusWrap
import com.application.multiflix.ui.theme.MultiFlixColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LiveDirectoryListScreen(
    section: LiveSection,
    onPlay: (items: List<LiveEmbedItem>, startIndex: Int) -> Unit
) {
    val vm: LiveDirectoryViewModel = appViewModel(key = "live-directory-${section.name}") {
        LiveDirectoryViewModel(it.liveDirectoryRepository, section)
    }
    val state by vm.state.collectAsState()
    LaunchedEffect(section) {
        if (section == LiveSection.SPORTS) {
            // Every entry into Desporto refreshes the directory and ranks the best working links.
            vm.load(force = true, rankSports = true)
        } else {
            vm.load()
        }
    }
    LaunchedEffect(section) {
        if (section == LiveSection.SPORTS) {
            while (true) {
                delay(90_000)
                vm.refreshQuietly()
            }
        }
    }

    var message by remember { mutableStateOf<String?>(null) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    val retryFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowMs = System.currentTimeMillis()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val current = state) {
            LiveDirectoryUiState.Loading -> LoadingState(
                message = if (section == LiveSection.BRAZIL) {
                    l("Carregando canais…", "Loading channels…")
                } else {
                    l("Carregando jogos…", "Loading matches…")
                }
            )
            is LiveDirectoryUiState.Error -> {
                FocusOnEnter(retryFocus, delayMs = 200)
                ErrorState(
                    title = l("Conteúdo indisponível", "Content unavailable"),
                    message = current.message,
                    onRetry = vm::refresh,
                    retryFocusRequester = retryFocus
                )
            }
            is LiveDirectoryUiState.BrazilReady -> BrazilDirectoryContent(
                channels = current.channels,
                stale = current.stale,
                nowMs = nowMs,
                onRefresh = vm::refresh,
                onMessage = { message = it },
                onPlay = onPlay
            )
            is LiveDirectoryUiState.SportsReady -> SportsDirectoryContent(
                matches = current.matches,
                channels = current.channels,
                stale = current.stale,
                refreshing = current.refreshing,
                nowMs = nowMs,
                onRefresh = vm::refresh,
                onMessage = { message = it },
                onPlay = onPlay
            )
        }
        SnackbarMessage(
            message = message,
            onDismiss = { message = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 22.dp)
        )
    }
}

@Composable
private fun BrazilDirectoryContent(
    channels: List<LiveDirectoryChannel>,
    stale: Boolean,
    nowMs: Long,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onPlay: (List<LiveEmbedItem>, Int) -> Unit
) {
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var focusDone by remember { mutableStateOf(false) }
    val initialFocus = remember { FocusRequester() }
    val categories = remember(channels) { liveChannelCategories(channels) }
    val counts = remember(channels) { channels.groupingBy { it.category }.eachCount() }
    val selectedCategory = category?.takeIf { it in categories }
    val filtered = remember(channels, selectedCategory) {
        if (selectedCategory == null) channels else channels.filter { it.category == selectedCategory }
    }
    val playable = remember(filtered) { filtered.filter { it.playable } }

    LaunchedEffect(Unit) {
        if (!focusDone) {
            delay(160)
            runCatching { initialFocus.requestFocus() }
            focusDone = true
        }
    }

    val listState = rememberLazyListState()
    val chipWrap = rememberHorizontalFocusWrap(listState)
    val chipCount = 1 + categories.size

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AppText(text = LiveSection.BRAZIL.label, size = 22.sp, weight = FontWeight.Bold, maxLines = 1)
                AppText(
                    text = when {
                        stale -> l("A mostrar dados guardados. Sem ligação ao serviço.", "Showing cached data. No connection to the service.")
                        channels.any { it.hasEpg } -> l("Guia de programação disponível", "TV guide available")
                        else -> l("Sem guia de programação disponível", "No TV guide available")
                    },
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            }
            AppButton(
                text = l("Atualizar", "Refresh"),
                onClick = onRefresh,
                style = ButtonStyle.SECONDARY
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .then(chipWrap.wrapModifier(chipCount)),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "category:all") {
                AppChip(
                    text = l("Todos (${channels.size})", "All (${channels.size})"),
                    selected = selectedCategory == null,
                    onClick = { category = null },
                    focusRequester = chipWrap.requester(0, initialFocus),
                    onFocusedChange = { chipWrap.onFocusedChange(0, it) }
                )
            }
            itemsIndexed(categories, key = { _, name -> "category:$name" }) { index, name ->
                val chipIndex = index + 1
                AppChip(
                    text = "${localizedCategory(name)} (${counts[name] ?: 0})",
                    selected = selectedCategory == name,
                    onClick = { category = name },
                    focusRequester = chipWrap.requester(chipIndex),
                    onFocusedChange = { chipWrap.onFocusedChange(chipIndex, it) }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            EmptyState(
                title = l("Nenhum canal nesta categoria", "No channels in this category"),
                message = l(
                    "Não há canais nesta categoria agora. Toque em Atualizar ou escolha outra categoria.",
                    "There are no channels in this category right now. Press Refresh or choose another category."
                )
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 42.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filtered, key = { _, channel -> channel.id }) { _, channel ->
                    DirectoryChannelRow(
                        channel = channel,
                        nowMs = nowMs,
                        onClick = {
                            if (!channel.playable) {
                                onMessage(l("Canal sem servidor HTTPS disponível.", "Channel has no HTTPS server available."))
                            } else {
                                val items = playable.map { it.toEmbedItem() }
                                val selected = playable.indexOf(channel)
                                if (selected >= 0) onPlay(items, selected)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SportsDirectoryContent(
    matches: List<LiveDirectoryMatch>,
    channels: List<LiveDirectoryChannel>,
    stale: Boolean,
    refreshing: Boolean,
    nowMs: Long,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onPlay: (List<LiveEmbedItem>, Int) -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var statusFilter by rememberSaveable { mutableStateOf<LiveMatchStatus?>(null) }
    var focusDone by remember { mutableStateOf(false) }
    val initialFocus = remember { FocusRequester() }
    val sportChannels = remember(channels) { liveSportChannels(channels) }
    val playableSportChannels = remember(sportChannels) { sportChannels.filter { it.playable } }
    val filteredMatches = remember(matches, statusFilter) {
        if (statusFilter == null) matches else matches.filter { it.status == statusFilter }
    }
    val playableMatches = remember(filteredMatches) { filteredMatches.filter { it.playable } }

    LaunchedEffect(Unit) {
        if (!focusDone) {
            delay(160)
            runCatching { initialFocus.requestFocus() }
            focusDone = true
        }
    }

    val tabsState = rememberLazyListState()
    val tabsWrap = rememberHorizontalFocusWrap(tabsState)
    val statusState = rememberLazyListState()
    val statusWrap = rememberHorizontalFocusWrap(statusState)
    val statuses = remember {
        listOf(null, LiveMatchStatus.LIVE, LiveMatchStatus.UPCOMING, LiveMatchStatus.FINISHED)
    }
    val statusCounts = remember(matches) { matches.groupingBy { it.status }.eachCount() }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AppText(text = LiveSection.SPORTS.label, size = 22.sp, weight = FontWeight.Bold, maxLines = 1)
                AppText(
                    text = when {
                        stale -> l("A mostrar dados guardados. Sem ligação ao serviço.", "Showing cached data. No connection to the service.")
                        refreshing -> l("A atualizar os melhores links de desporto…", "Refreshing the best sports links…")
                        else -> l(
                            "${matches.size} jogos · ${sportChannels.size} canais de desporto",
                            "${matches.size} matches · ${sportChannels.size} sports channels"
                        )
                    },
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            }
            AppButton(
                text = l("Atualizar", "Refresh"),
                onClick = onRefresh,
                style = ButtonStyle.SECONDARY
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
            state = tabsState,
            modifier = Modifier
                .fillMaxWidth()
                .then(tabsWrap.wrapModifier(2)),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "sports:matches") {
                AppChip(
                    text = l("Jogos (${matches.size})", "Matches (${matches.size})"),
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    focusRequester = tabsWrap.requester(0, initialFocus),
                    onFocusedChange = { tabsWrap.onFocusedChange(0, it) }
                )
            }
            item(key = "sports:channels") {
                AppChip(
                    text = l("Canais (${sportChannels.size})", "Channels (${sportChannels.size})"),
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    focusRequester = tabsWrap.requester(1),
                    onFocusedChange = { tabsWrap.onFocusedChange(1, it) }
                )
            }
        }
        if (tab == 0) {
            Spacer(modifier = Modifier.height(4.dp))
            LazyRow(
                state = statusState,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(statusWrap.wrapModifier(statuses.size)),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(statuses, key = { _, status -> "status:${status?.name ?: "all"}" }) { index, status ->
                    val count = if (status == null) matches.size else statusCounts[status] ?: 0
                    AppChip(
                        text = "${if (status == null) l("Todos", "All") else matchStatusLabel(status)} ($count)",
                        selected = statusFilter == status,
                        onClick = { statusFilter = status },
                        focusRequester = statusWrap.requester(index),
                        onFocusedChange = { statusWrap.onFocusedChange(index, it) }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        when {
            tab == 1 && sportChannels.isEmpty() -> EmptyState(
                title = l("Sem canais de desporto", "No sports channels"),
                message = l("O catálogo não trouxe canais de desporto agora.", "The catalogue returned no sports channels right now.")
            )
            tab == 1 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 42.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(sportChannels, key = { _, channel -> channel.id }) { _, channel ->
                    DirectoryChannelRow(
                        channel = channel,
                        nowMs = nowMs,
                        onClick = {
                            if (!channel.playable) {
                                onMessage(l("Canal sem servidor HTTPS disponível.", "Channel has no HTTPS server available."))
                            } else {
                                val items = playableSportChannels.map { it.toEmbedItem() }
                                val selected = playableSportChannels.indexOf(channel)
                                if (selected >= 0) onPlay(items, selected)
                            }
                        }
                    )
                }
            }
            matches.isEmpty() -> EmptyState(
                title = l("Sem jogos disponíveis", "No matches available"),
                message = l("O catálogo não trouxe jogos agora. Toque em Atualizar para tentar de novo.", "The catalogue returned no matches right now. Press Refresh to try again.")
            )
            filteredMatches.isEmpty() -> EmptyState(
                title = l("Sem jogos neste filtro", "No matches in this filter"),
                message = l("Escolha outro estado ou toque em Atualizar.", "Choose another status or press Refresh.")
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 42.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filteredMatches, key = { _, match -> match.id }) { _, match ->
                    DirectoryMatchRow(
                        match = match,
                        nowMs = nowMs,
                        onClick = {
                            if (!match.playable) {
                                onMessage(l("Jogo sem servidor HTTPS disponível.", "Match has no HTTPS server available."))
                            } else {
                                val items = playableMatches.map { it.toEmbedItem() }
                                val selected = playableMatches.indexOf(match)
                                if (selected >= 0) onPlay(items, selected)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectoryChannelRow(
    channel: LiveDirectoryChannel,
    nowMs: Long,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) MultiFlixColors.SurfaceHigh else MultiFlixColors.Surface)
            .border(if (focused) 2.dp else 1.dp, if (focused) MultiFlixColors.Accent else MultiFlixColors.Outline.copy(alpha = 0.7f), shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        DirectoryLogo(
            name = channel.name,
            logoUrl = channel.logoUrl,
            modifier = Modifier
                .width(64.dp)
                .height(40.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppText(
                    text = channel.name,
                    size = 14.sp,
                    weight = FontWeight.SemiBold,
                    maxLines = 1
                )
                if (channel.category.isNotBlank()) {
                    SmallBadge(
                        text = localizedCategory(channel.category),
                        background = MultiFlixColors.SurfaceHigher
                    )
                }
            }
            if (!channel.playable) {
                AppText(
                    text = l("Sem servidor HTTPS disponível.", "No HTTPS server available."),
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            } else if (channel.now != null) {
                AppText(
                    text = l("Agora", "Now") + ": ${channel.now.title} · ${formatLiveTime(channel.now.startMs)}–${formatLiveTime(channel.now.stopMs)}",
                    size = 12.sp,
                    color = MultiFlixColors.TextSecondary,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0x33FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(channel.now.progress(nowMs))
                            .fillMaxHeight()
                            .background(MultiFlixColors.Accent)
                    )
                }
                if (channel.next != null) {
                    AppText(
                        text = l("A seguir", "Next") + ": ${channel.next.title} · ${formatLiveTime(channel.next.startMs)}",
                        size = 11.sp,
                        color = MultiFlixColors.TextMuted,
                        maxLines = 1
                    )
                }
            } else {
                AppText(
                    text = l("Sem programação no guia para este canal.", "No guide data for this channel."),
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun DirectoryMatchRow(
    match: LiveDirectoryMatch,
    nowMs: Long,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val detail = listOfNotNull(
        match.competition,
        match.category?.takeIf { it.isNotBlank() }?.let(::localizedCategory),
        match.startMs.takeIf { it > 0 }?.let(::formatLiveDayTime)
    ).joinToString(" · ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) MultiFlixColors.SurfaceHigh else MultiFlixColors.Surface)
            .border(if (focused) 2.dp else 1.dp, if (focused) MultiFlixColors.Accent else MultiFlixColors.Outline.copy(alpha = 0.7f), shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .width(108.dp)
                .height(61.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MultiFlixColors.SurfaceHigh),
            contentAlignment = Alignment.Center
        ) {
            AppText(
                text = "VS",
                size = 12.sp,
                weight = FontWeight.Bold,
                color = MultiFlixColors.TextMuted,
                maxLines = 1
            )
            if (!match.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = match.posterUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            AppText(
                text = match.title,
                size = 14.sp,
                weight = FontWeight.SemiBold,
                maxLines = 1
            )
            if (detail.isNotEmpty()) {
                AppText(
                    text = detail,
                    size = 11.sp,
                    color = MultiFlixColors.TextSecondary,
                    maxLines = 1
                )
            }
            if (!match.playable) {
                AppText(
                    text = l("Sem servidor HTTPS disponível.", "No HTTPS server available."),
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            } else if (match.status == LiveMatchStatus.UPCOMING && match.startMs > 0) {
                val diff = match.startMs - nowMs
                if (diff in 1..86_400_000L) {
                    val minutes = ((diff + 59_999L) / 60_000L).coerceAtLeast(1L)
                    AppText(
                        text = if (minutes < 60) {
                            l("Começa dentro de $minutes min", "Starts in $minutes min")
                        } else {
                            val hours = minutes / 60
                            l("Começa dentro de $hours h", "Starts in $hours h")
                        },
                        size = 11.sp,
                        color = MultiFlixColors.TextMuted,
                        maxLines = 1
                    )
                }
            }
        }
        if (match.status != LiveMatchStatus.UNKNOWN) {
            SmallBadge(
                text = matchStatusLabel(match.status),
                background = matchStatusColor(match.status)
            )
        }
    }
}

@Composable
private fun DirectoryLogo(
    name: String,
    logoUrl: String?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MultiFlixColors.SurfaceHigh),
        contentAlignment = Alignment.Center
    ) {
        if (!logoUrl.isNullOrBlank()) {
            AsyncImage(
                model = logoUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
            )
        } else {
            AppText(
                text = name.take(2).uppercase(Locale.getDefault()),
                size = 12.sp,
                weight = FontWeight.Bold,
                color = MultiFlixColors.TextMuted,
                maxLines = 1
            )
        }
    }
}

private fun LiveDirectoryChannel.toEmbedItem(): LiveEmbedItem = LiveEmbedItem(
    id = "channel:$id",
    title = name,
    subtitle = category.takeIf { it.isNotBlank() }?.let(::localizedCategory),
    logoUrl = logoUrl,
    providers = providers.filter { it.playable }
)

private fun LiveDirectoryMatch.toEmbedItem(): LiveEmbedItem = LiveEmbedItem(
    id = "match:$id",
    title = title,
    subtitle = listOfNotNull(
        competition,
        category?.takeIf { it.isNotBlank() }?.let(::localizedCategory),
        startMs.takeIf { it > 0 }?.let(::formatLiveDayTime)
    ).joinToString(" · ").takeIf { it.isNotEmpty() },
    logoUrl = posterUrl,
    providers = providers.filter { it.playable }
)

private fun localizedCategory(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
    "canais abertos" -> l("Canais Abertos", "Free-to-air")
    "esportes" -> l("Esportes", "Sports")
    "filmes e séries" -> l("Filmes e Séries", "Movies & Series")
    "entretenimento" -> l("Entretenimento", "Entertainment")
    "documentários" -> l("Documentários", "Documentaries")
    "infantil" -> l("Infantil", "Kids")
    "notícias" -> l("Notícias", "News")
    "futebol" -> l("Futebol", "Football")
    "basquete" -> l("Basquete", "Basketball")
    "fórmula 1" -> l("Fórmula 1", "Formula 1")
    "outros esportes" -> l("Outros Esportes", "Other sports")
    "ufc/mma" -> l("UFC/MMA", "UFC/MMA")
    "vôlei" -> l("Vôlei", "Volleyball")
    else -> raw.trim()
}

private fun matchStatusLabel(status: LiveMatchStatus): String = when (status) {
    LiveMatchStatus.LIVE -> l("Em direto", "Live")
    LiveMatchStatus.UPCOMING -> l("Próximo", "Upcoming")
    LiveMatchStatus.FINISHED -> l("Terminado", "Finished")
    LiveMatchStatus.UNKNOWN -> l("Estado desconhecido", "Status unknown")
}

private fun matchStatusColor(status: LiveMatchStatus): Color = when (status) {
    LiveMatchStatus.LIVE -> MultiFlixColors.Error
    LiveMatchStatus.UPCOMING -> MultiFlixColors.SurfaceHigher
    LiveMatchStatus.FINISHED -> MultiFlixColors.TextMuted
    LiveMatchStatus.UNKNOWN -> MultiFlixColors.SurfaceHigher
}

private val liveTimeFormat = SimpleDateFormat("HH:mm", Locale("pt", "PT"))
private val liveDayTimeFormat = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "PT"))

private fun formatLiveTime(ms: Long): String = liveTimeFormat.format(Date(ms))
private fun formatLiveDayTime(ms: Long): String = liveDayTimeFormat.format(Date(ms))
