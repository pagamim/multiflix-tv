package com.application.multiflix.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.application.multiflix.domain.model.HomeRowIds
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.i18n.l
import com.application.multiflix.i18n.localizeBadgeLabel
import com.application.multiflix.ui.appViewModel
import com.application.multiflix.ui.homeRowTarget
import com.application.multiflix.ui.components.AppButton
import com.application.multiflix.ui.components.AppIconButton
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.ButtonStyle
import com.application.multiflix.ui.components.FocusRevealBox
import com.application.multiflix.ui.components.HorizontalFocusWrapState
import com.application.multiflix.ui.components.LoadingState
import com.application.multiflix.ui.components.rememberHorizontalFocusWrap
import com.application.multiflix.ui.components.PosterCard
import com.application.multiflix.ui.components.PosterPlaceholder
import com.application.multiflix.ui.components.RatingPill
import com.application.multiflix.ui.components.SmallBadge
import com.application.multiflix.ui.components.SnackbarMessage
import kotlinx.coroutines.launch
import com.application.multiflix.ui.theme.MultiFlixColors
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    onItemClick: (MediaItem) -> Unit,
    onPlayItem: (MediaItem) -> Unit,
    onOpenRowAll: (HomeRowUi) -> Unit
) {
    val vm: HomeViewModel = appViewModel { HomeViewModel(it) }
    val state by vm.uiState.collectAsState()
    val listState = rememberLazyListState()

    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val heroFocusWrap = rememberHorizontalFocusWrap()
    val heroFocus = heroFocusWrap.requester(0)
    var lastFocusedId by rememberSaveable { mutableStateOf<String?>("hero:assistir") }
    var didRestoreFocus by remember { mutableStateOf(false) }
    var heroIndex by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(state.featured.size) {
        if (state.featured.isNotEmpty()) heroIndex = heroIndex.coerceIn(0, state.featured.lastIndex)
    }

    LaunchedEffect(state.heroLoading, state.heroError, state.rows) {
        if (!didRestoreFocus && !state.heroLoading) {
            val hasContent = state.featured.isNotEmpty() || state.heroError != null ||
                state.rows.any { it.entries.isNotEmpty() }
            if (hasContent) {
                delay(180)
                val target = lastFocusedId?.let { requesters[it] }
                val restored = target != null && runCatching { target.requestFocus() }.isSuccess
                if (!restored) runCatching { heroFocus.requestFocus() }
                didRestoreFocus = true
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item(key = "hero") {
                HeroSection(
                    state = state,
                    heroIndex = heroIndex,
                    onHeroIndexChange = { heroIndex = it },
                    playFocus = heroFocus,
                    heroFocusWrap = heroFocusWrap,
                    onPlayItem = { item ->
                        vm.recordOpened(item)
                        onPlayItem(item)
                    },
                    onItemClick = onItemClick,
                    onToggleList = vm::toggleWatchlist,
                    onRetry = vm::refresh
                )
            }
            items(items = state.rows, key = { it.id }) { row ->
                HomeRowSection(
                    row = row,
                    requesters = requesters,
                    onItemClick = onItemClick,
                    onToggleList = vm::toggleWatchlist,
                    onRetry = vm::retryRow,
                    onOpenAll = onOpenRowAll,
                    onCardFocused = { lastFocusedId = it }
                )
            }
            if (!state.heroLoading && state.featured.isEmpty() && state.rows.isEmpty() && state.heroError == null) {
                item(key = "empty") {
                    LoadingState(message = l("Nenhuma linha ativa. Ative linhas em Configurações.", "No active rows. Enable rows in Settings."), modifier = Modifier.height(200.dp))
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
private fun HeroSection(
    state: HomeUiState,
    heroIndex: Int,
    onHeroIndexChange: (Int) -> Unit,
    playFocus: FocusRequester,
    heroFocusWrap: HorizontalFocusWrapState,
    onPlayItem: (MediaItem) -> Unit,
    onItemClick: (MediaItem) -> Unit,
    onToggleList: (MediaItem) -> Unit,
    onRetry: () -> Unit
) {
    val count = state.featured.size
    val safeIndex = if (count > 0) heroIndex.coerceIn(0, count - 1) else 0
    // Slideshow: the next highlighted title appears every 3 seconds.
    LaunchedEffect(count, safeIndex) {
        if (count > 1) {
            delay(3_000)
            onHeroIndexChange((safeIndex + 1) % count)
        }
    }
    FocusRevealBox(
        modifier = Modifier
            .fillMaxWidth()
            .height(292.dp)
            .background(
                Brush.linearGradient(
                    listOf(MultiFlixColors.BackgroundElevated, MultiFlixColors.Surface, MultiFlixColors.Background)
                )
            )
    ) {
        when {
            state.featured.isEmpty() && state.heroLoading -> {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(horizontal = 28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = MultiFlixColors.Accent,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(24.dp)
                    )
                    AppText(
                        text = l("Carregando destaques…", "Loading highlights…"),
                        color = MultiFlixColors.TextSecondary,
                        size = 14.sp,
                        weight = FontWeight.Medium
                    )
                }
            }
            state.featured.isEmpty() && state.heroError != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(horizontal = 28.dp)
                        .widthIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppText(text = l("Não foi possível carregar a página inicial", "Could not load the home page"), size = 22.sp, weight = FontWeight.Bold)
                    AppText(text = state.heroError, size = 14.sp, color = MultiFlixColors.TextSecondary, lineHeight = 20.sp)
                    AppButton(
                        text = l("Tentar de novo", "Try again"),
                        onClick = onRetry,
                        icon = Icons.Filled.Refresh,
                        style = ButtonStyle.PRIMARY,
                        focusRequester = playFocus
                    )
                }
            }
            state.featured.isNotEmpty() -> {
                val index = safeIndex
                val item = state.featured[index]
                HeroSlide(
                    item = item,
                    index = index,
                    count = state.featured.size,
                    onHeroIndexChange = onHeroIndexChange,
                    playFocus = playFocus,
                    heroFocusWrap = heroFocusWrap,
                    onPlayItem = onPlayItem,
                    onItemClick = onItemClick,
                    onToggleList = onToggleList
                )
            }
        }
    }
}

/** Series from the home slideshow open the normal details/episode menu; movies play directly. */
internal fun heroPrimaryOpensDetails(item: MediaItem): Boolean = item.type == MediaType.SERIES

@Composable
private fun HeroSlide(
    item: MediaItem,
    index: Int,
    count: Int,
    onHeroIndexChange: (Int) -> Unit,
    playFocus: FocusRequester,
    heroFocusWrap: HorizontalFocusWrapState,
    onPlayItem: (MediaItem) -> Unit,
    onItemClick: (MediaItem) -> Unit,
    onToggleList: (MediaItem) -> Unit
) {
    val context = LocalContext.current
    val imageUrl = item.backdropUrl ?: item.posterUrl
    val imageModel = remember(imageUrl) {
        if (imageUrl.isNullOrBlank()) null
        else ImageRequest.Builder(context).data(imageUrl).crossfade(true).build()
    }
    Box(modifier = Modifier.fillMaxSize()) {
        // Full artwork is never cropped or zoomed. A blurred, darkened cover copy fills the
        // side areas with matching colors, and the complete image sits centered on top.
        // Only the image crossfades, so the focused button keeps focus while the slideshow advances.
        Crossfade(targetState = imageModel, animationSpec = tween(450), label = "heroBackdrop") { model ->
            if (model != null) {
                Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                    // Ambient backdrop: same artwork cropped to fill, scaled, blurred and dimmed.
                    AsyncImage(
                        model = model,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.12f
                                scaleY = 1.12f
                                alpha = 0.62f
                            }
                            .blur(radius = 28.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                    )
                    // Soft dark wash separates the complete artwork from the ambient backdrop.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to MultiFlixColors.Background.copy(alpha = 0.18f),
                                    0.55f to MultiFlixColors.Background.copy(alpha = 0.10f),
                                    1f to MultiFlixColors.Background.copy(alpha = 0.55f)
                                )
                            )
                    )
                    // Foreground: the whole artwork, centered and uncropped.
                    AsyncImage(
                        model = model,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        // Soft side scrims frame the artwork; the stronger bottom scrim keeps the title
        // and controls readable without hiding the artwork.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to MultiFlixColors.Background.copy(alpha = 0.55f),
                        0.24f to MultiFlixColors.Background.copy(alpha = 0.08f),
                        0.76f to MultiFlixColors.Background.copy(alpha = 0.08f),
                        1f to MultiFlixColors.Background.copy(alpha = 0.55f)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.40f to Color.Transparent,
                        0.70f to MultiFlixColors.Background.copy(alpha = 0.74f),
                        1f to MultiFlixColors.Background
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmallBadge(text = if (item.type == MediaType.SERIES) l("Série", "Series") else l("Filme", "Movie"))
                item.year?.let {
                    AppText(text = it.toString(), size = 12.sp, weight = FontWeight.Bold, color = MultiFlixColors.TextSecondary)
                }
                item.rating?.let { RatingPill(rating = it) }
                item.badge?.takeIf { it.isNotBlank() && it.lowercase() != "destaque" }?.let {
                    SmallBadge(text = localizeBadgeLabel(it) ?: it, background = MultiFlixColors.SurfaceHigher)
                }
            }
            AppText(
                text = item.title,
                size = 26.sp,
                weight = FontWeight.Black,
                maxLines = 2,
                lineHeight = 28.sp
            )
            if (item.genres.isNotEmpty()) {
                AppText(
                    text = item.genres.take(3).joinToString(" • "),
                    size = 12.sp,
                    weight = FontWeight.SemiBold,
                    color = MultiFlixColors.AccentWarm,
                    maxLines = 1
                )
            }
            if (!item.synopsis.isNullOrBlank()) {
                AppText(
                    text = item.synopsis,
                    size = 12.sp,
                    color = MultiFlixColors.TextSecondary,
                    maxLines = 1,
                    lineHeight = 16.sp
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(heroFocusWrap.wrapModifier(if (count > 1) 5 else 3)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                AppButton(
                    text = l("Assistir", "Watch"),
                    onClick = {
                        if (heroPrimaryOpensDetails(item)) onItemClick(item) else onPlayItem(item)
                    },
                    icon = Icons.Filled.PlayArrow,
                    style = ButtonStyle.PRIMARY,
                    focusRequester = playFocus,
                    onFocusedChange = { heroFocusWrap.onFocusedChange(0, it) }
                )
                AppButton(
                    text = l("Detalhes", "Details"),
                    onClick = { onItemClick(item) },
                    icon = Icons.Filled.Info,
                    style = ButtonStyle.SECONDARY,
                    focusRequester = heroFocusWrap.requester(1),
                    onFocusedChange = { heroFocusWrap.onFocusedChange(1, it) }
                )
                AppButton(
                    text = l("Minha Lista", "My List"),
                    onClick = { onToggleList(item) },
                    icon = Icons.Filled.Add,
                    style = ButtonStyle.GHOST,
                    focusRequester = heroFocusWrap.requester(2),
                    onFocusedChange = { heroFocusWrap.onFocusedChange(2, it) }
                )
                if (count > 1) {
                    Spacer(Modifier.weight(1f))
                    AppIconButton(
                        icon = Icons.Filled.KeyboardArrowLeft,
                        contentDescription = l("Destaque anterior", "Previous highlight"),
                        onClick = { onHeroIndexChange((index - 1 + count) % count) },
                        size = 36.dp,
                        focusRequester = heroFocusWrap.requester(3),
                        onFocusedChange = { heroFocusWrap.onFocusedChange(3, it) }
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        // One dot per slide: the count always matches the featured list.
                        repeat(count) { dot ->
                            val active = dot == index
                            val dotWidth by animateDpAsState(
                                targetValue = if (active) 22.dp else 6.dp,
                                animationSpec = tween(220),
                                label = "heroDotWidth"
                            )
                            Box(
                                modifier = Modifier
                                    .width(dotWidth)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(if (active) MultiFlixColors.Accent else MultiFlixColors.TextMuted.copy(alpha = 0.55f))
                            )
                        }
                    }
                    AppIconButton(
                        icon = Icons.Filled.KeyboardArrowRight,
                        contentDescription = l("Próximo destaque", "Next highlight"),
                        onClick = { onHeroIndexChange((index + 1) % count) },
                        size = 36.dp,
                        focusRequester = heroFocusWrap.requester(4),
                        onFocusedChange = { heroFocusWrap.onFocusedChange(4, it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeRowSection(
    row: HomeRowUi,
    requesters: MutableMap<String, FocusRequester>,
    onItemClick: (MediaItem) -> Unit,
    onToggleList: (MediaItem) -> Unit,
    onRetry: (String) -> Unit,
    onOpenAll: (HomeRowUi) -> Unit,
    onCardFocused: (String) -> Unit
) {
    val target = homeRowTarget(row.id, row.title)
    val canOpenAll = row.id.startsWith(HomeRowIds.CATEGORY_PREFIX) || target != null
    val seeAllSubtitle = if (row.id.startsWith(HomeRowIds.CATEGORY_PREFIX)) {
        row.title
    } else when (target?.contentType) {
        MediaType.MOVIE -> l("Filmes", "Movies")
        MediaType.SERIES -> l("Séries", "Series")
        else -> row.title
    }
    val rowState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var seeAllShown by remember(row.id) { mutableStateOf(false) }
    var seeAllMoving by remember(row.id) { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        // Fixed header height: the row keeps the same height while the content loads.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 6.dp)
                .height(36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MultiFlixColors.Accent)
            )
            AppText(
                text = row.title,
                size = 18.sp,
                weight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
        }
        when {
            row.isLoading -> {
                Row(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    repeat(6) {
                        PosterPlaceholder(modifier = Modifier.width(128.dp))
                    }
                }
            }
            row.error != null -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MultiFlixColors.Surface)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AppText(
                        text = row.error,
                        size = 13.sp,
                        color = MultiFlixColors.TextSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 2
                    )
                    AppButton(
                        text = l("Tentar de novo", "Try again"),
                        onClick = { onRetry(row.id) },
                        icon = Icons.Filled.Refresh,
                        style = ButtonStyle.SECONDARY
                    )
                }
            }
            row.entries.isNotEmpty() -> {
                LazyRow(
                    state = rowState,
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(
                        items = row.entries,
                        key = { index, entry -> "${row.id}:${entry.item.id}:$index" }
                    ) { index, entry ->
                        val key = "card:${row.id}:${entry.item.id}"
                        val requester = requesters.getOrPut(key) { FocusRequester() }
                        val isLast = index == row.entries.lastIndex
                        val card: @Composable () -> Unit = {
                            PosterCard(
                                item = entry.item,
                                onClick = { onItemClick(entry.item) },
                                onLongClick = { onToggleList(entry.item) },
                                metaOverride = entry.metaOverride,
                                modifier = Modifier.width(128.dp),
                                focusRequester = requester,
                                onFocused = { onCardFocused(key) }
                            )
                        }
                        if (canOpenAll && isLast) {
                            // RIGHT on the last card reveals the "Ver tudo" tile and moves focus to it.
                            Box(
                                modifier = Modifier.onPreviewKeyEvent { event ->
                                    if (event.key != Key.DirectionRight) return@onPreviewKeyEvent false
                                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                                    if (seeAllMoving) return@onPreviewKeyEvent true
                                    seeAllMoving = true
                                    seeAllShown = true
                                    val seeKey = "seeall:${row.id}"
                                    scope.launch {
                                        try {
                                            withFrameNanos { }
                                            runCatching { rowState.scrollToItem(row.entries.size) }
                                            withFrameNanos { }
                                            withFrameNanos { }
                                            runCatching { requesters[seeKey]?.requestFocus() }
                                        } finally {
                                            seeAllMoving = false
                                        }
                                    }
                                    true
                                }
                            ) {
                                card()
                            }
                        } else {
                            card()
                        }
                    }
                    if (canOpenAll && seeAllShown) {
                        // Extra tile after the last card: it is added only after the user
                        // presses RIGHT once more on the last title of the row.
                        item(key = "${row.id}:seeall") {
                            val key = "seeall:${row.id}"
                            val requester = requesters.getOrPut(key) { FocusRequester() }
                            SeeAllTile(
                                subtitle = seeAllSubtitle,
                                onClick = { onOpenAll(row) },
                                modifier = Modifier.width(128.dp),
                                focusRequester = requester,
                                onFocused = { onCardFocused(key) }
                            )
                        }
                    }
                }
            }
            else -> {
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

/** Last tile of a home row: it opens the matching Filmes/Séries tab or the genre catalog. */
@Composable
private fun SeeAllTile(
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.055f else 1f, tween(150), label = "seeAllScale")
    val borderColor by animateColorAsState(
        if (focused) MultiFlixColors.Accent else MultiFlixColors.Outline,
        tween(150),
        label = "seeAllBorder"
    )
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .zIndex(if (focused) 2f else 0f)
            .focusRequester(focusRequester ?: FocusRequester())
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
            .clip(RoundedCornerShape(14.dp))
            .background(MultiFlixColors.SurfaceHigh)
            .padding(4.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(MultiFlixColors.SurfaceHigher, MultiFlixColors.Surface)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowRight,
                contentDescription = l("Ver tudo", "See all"),
                tint = MultiFlixColors.Accent,
                modifier = Modifier.size(36.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(if (focused) 2.5.dp else 1.dp, borderColor, shape)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 7.dp)
        ) {
            AppText(
                text = l("Ver tudo", "See all"),
                size = 13.sp,
                weight = FontWeight.SemiBold,
                color = MultiFlixColors.TextPrimary,
                maxLines = 2,
                minLines = 2,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(2.dp))
            AppText(
                text = subtitle,
                size = 11.sp,
                weight = FontWeight.Medium,
                color = if (focused) MultiFlixColors.AccentWarm else MultiFlixColors.TextMuted,
                maxLines = 1,
                minLines = 1,
                lineHeight = 14.sp
            )
        }
    }
}
