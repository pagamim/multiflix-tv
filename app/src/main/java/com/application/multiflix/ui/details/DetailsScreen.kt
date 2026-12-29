package com.application.multiflix.ui.details

import com.application.multiflix.i18n.l
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.application.multiflix.domain.model.Episode
import com.application.multiflix.domain.model.MediaDetails
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.PlaybackAction
import com.application.multiflix.ui.appViewModel
import com.application.multiflix.ui.components.AppButton
import com.application.multiflix.ui.components.AppChip
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.ButtonStyle
import com.application.multiflix.ui.components.FocusOnEnter
import com.application.multiflix.ui.components.FocusRevealBox
import com.application.multiflix.ui.components.HorizontalFocusWrapState
import com.application.multiflix.ui.components.LoadingState
import com.application.multiflix.ui.components.rememberHorizontalFocusWrap
import com.application.multiflix.ui.components.RatingPill
import com.application.multiflix.ui.components.SmallBadge
import com.application.multiflix.ui.components.SnackbarMessage
import com.application.multiflix.ui.theme.MultiFlixColors

@Composable
fun DetailsScreen(
    preview: MediaItem,
    onPlay: (PlaybackAction?) -> Unit
) {
    val vm: DetailsViewModel = appViewModel { DetailsViewModel(it, preview) }
    val state by vm.uiState.collectAsState()
    val heroFocusWrap = rememberHorizontalFocusWrap()
    val playFocus = heroFocusWrap.requester(0)
    FocusOnEnter(playFocus, enabled = true, delayMs = 200)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 34.dp)
        ) {
            item(key = "hero") {
                DetailsHero(
                    state = state,
                    playFocus = playFocus,
                    heroFocusWrap = heroFocusWrap,
                    onMainPlay = { onPlay(vm.mainPlayAction()) },
                    onToggleList = vm::toggleWatchlist
                )
            }
            when {
                state.isLoading -> {
                    item(key = "loading") {
                        LoadingState(
                            message = l("Carregando detalhes…", "Loading details…"),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp)
                        )
                    }
                }
                state.error != null -> {
                    item(key = "error") {
                        DetailsErrorCard(message = state.error ?: "", onRetry = vm::retry)
                    }
                }
                else -> {
                    item(key = "synopsis") {
                        SynopsisSection(state)
                    }
                    item(key = "meta") {
                        MetaSection(state)
                    }
                    val details = state.details
                    val item = state.item
                    if (details != null && item.type == MediaType.SERIES) {
                        item(key = "seasons-title") {
                            SectionHeader(title = l("Temporadas e episódios", "Seasons and episodes"))
                        }
                        val seasons = details.seasons
                        if (seasons.isEmpty()) {
                            item(key = "seasons-empty") {
                                AppText(
                                    text = l("A fonte pública não listou temporadas para esta série. “Assistir” abre a página da série no site.", "The public source did not list seasons for this series. “Watch” opens the series page on the site."),
                                    size = 13.sp,
                                    color = MultiFlixColors.TextMuted,
                                    lineHeight = 19.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 8.dp)
                                )
                            }
                        } else {
                            item(key = "seasons-chips") {
                                val seasonListState = rememberLazyListState()
                                val seasonWrap = rememberHorizontalFocusWrap(seasonListState)
                                LazyRow(
                                    state = seasonListState,
                                    modifier = Modifier.then(seasonWrap.wrapModifier(seasons.size)),
                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    itemsIndexed(seasons, key = { _, season -> season.number }) { index, season ->
                                        AppChip(
                                            text = season.title.ifBlank { l("Temporada ${season.number}", "Season ${season.number}") },
                                            selected = state.selectedSeason == season.number,
                                            onClick = { vm.onSeasonSelected(season.number) },
                                            focusRequester = seasonWrap.requester(index),
                                            onFocusedChange = { seasonWrap.onFocusedChange(index, it) }
                                        )
                                    }
                                }
                            }
                            item(key = "episodes-note") {
                                AppText(
                                    text = l("A fonte pública não publica sinopse dos episódios. Título e data vêm da lista de episódios.", "The public source does not publish episode synopses. Title and date come from the episode list."),
                                    size = 11.sp,
                                    color = MultiFlixColors.TextMuted,
                                    lineHeight = 16.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 4.dp)
                                )
                            }
                            val episodes = state.currentSeasonEpisodes
                            items(episodes, key = { it.id }) { episode ->
                                EpisodeRow(
                                    episode = episode,
                                    selected = state.focusedEpisode?.id == episode.id,
                                    onClick = { onPlay(vm.episodePlayAction(episode)) },
                                    onFocused = { vm.onEpisodeFocused(episode) }
                                )
                            }
                        }
                    }
                    if (details != null) {
                        item(key = "playback-note") {
                            PlaybackNoteCard()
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
private fun DetailsHero(
    state: DetailsUiState,
    playFocus: FocusRequester,
    heroFocusWrap: HorizontalFocusWrapState,
    onMainPlay: () -> Unit,
    onToggleList: () -> Unit
) {
    val item = state.item
    val context = LocalContext.current
    val backdropUrl = item.backdropUrl ?: item.posterUrl
    val backdropModel = remember(backdropUrl) {
        if (backdropUrl.isNullOrBlank()) null
        else ImageRequest.Builder(context).data(backdropUrl).crossfade(true).build()
    }
    val posterModel = remember(item.posterUrl) {
        if (item.posterUrl.isNullOrBlank()) null
        else ImageRequest.Builder(context).data(item.posterUrl).crossfade(true).build()
    }
    FocusRevealBox(
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp)
            .background(
                Brush.linearGradient(
                    listOf(MultiFlixColors.BackgroundElevated, MultiFlixColors.Surface, MultiFlixColors.Background)
                )
            )
    ) {
        if (backdropModel != null) {
            AsyncImage(
                model = backdropModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to MultiFlixColors.Background.copy(alpha = 0.95f),
                        0.55f to MultiFlixColors.Background.copy(alpha = 0.66f),
                        1f to Color.Transparent
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.5f to Color.Transparent,
                        1f to MultiFlixColors.Background
                    )
                )
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (posterModel != null) {
                AsyncImage(
                    model = posterModel,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(96.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(10.dp))
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                    val duration = state.details?.durationMinutes ?: item.durationMinutes
                    duration?.let {
                        AppText(text = "$it min", size = 12.sp, weight = FontWeight.Medium, color = MultiFlixColors.TextSecondary)
                    }
                }
                AppText(
                    text = item.title,
                    size = 28.sp,
                    weight = FontWeight.Black,
                    maxLines = 2,
                    lineHeight = 31.sp
                )
                if (item.genres.isNotEmpty()) {
                    AppText(
                        text = item.genres.joinToString(" • "),
                        size = 12.sp,
                        weight = FontWeight.SemiBold,
                        color = MultiFlixColors.AccentWarm,
                        maxLines = 1
                    )
                }
                Row(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .then(heroFocusWrap.wrapModifier(2)),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val focusedEpisode = state.focusedEpisode
                    val playLabel = if (item.type == MediaType.SERIES) {
                        if (focusedEpisode != null) l("Assistir T${focusedEpisode.seasonNumber} E${focusedEpisode.episodeNumber}", "Watch T${focusedEpisode.seasonNumber} E${focusedEpisode.episodeNumber}")
                        else l("Abrir na fonte", "Open on source")
                    } else {
                        l("Assistir", "Watch")
                    }
                    AppButton(
                        text = playLabel,
                        onClick = onMainPlay,
                        icon = Icons.Filled.PlayArrow,
                        style = ButtonStyle.PRIMARY,
                        focusRequester = playFocus,
                        onFocusedChange = { heroFocusWrap.onFocusedChange(0, it) }
                    )
                    AppButton(
                        text = if (state.isSaved) l("Na Minha Lista", "In My List") else l("Minha Lista", "My List"),
                        onClick = onToggleList,
                        icon = if (state.isSaved) Icons.Filled.Check else Icons.Filled.Add,
                        style = ButtonStyle.SECONDARY,
                        focusRequester = heroFocusWrap.requester(1),
                        onFocusedChange = { heroFocusWrap.onFocusedChange(1, it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 6.dp),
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
        AppText(text = title, size = 18.sp, weight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun SynopsisSection(state: DetailsUiState) {
    val synopsis = state.item.synopsis
    val hasSynopsis = !synopsis.isNullOrBlank()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        AppText(text = l("Sinopse", "Synopsis"), size = 16.sp, weight = FontWeight.Bold, maxLines = 1)
        AppText(
            text = if (hasSynopsis) synopsis.orEmpty() else l("A fonte pública não publicou sinopse para este título.", "The public source did not publish a synopsis for this title."),
            size = 14.sp,
            color = if (hasSynopsis) MultiFlixColors.TextSecondary else MultiFlixColors.TextMuted,
            lineHeight = 21.sp
        )
    }
}

@Composable
private fun MetaSection(state: DetailsUiState) {
    val details = state.details ?: return
    val item = state.item
    val rows = buildList {
        details.originalTitle?.takeIf { it.isNotBlank() && !it.equals(item.title, ignoreCase = true) }?.let {
            add(l("Título original", "Original title") to it)
        }
        val duration = details.durationMinutes ?: item.durationMinutes
        duration?.let { add(l("Duração", "Duration") to "$it min") }
        if (details.directors.isNotEmpty()) add(l("Direção", "Directors") to details.directors.joinToString(", "))
        if (details.cast.isNotEmpty()) {
            val cast = details.cast.take(10).joinToString(", ")
            add(l("Elenco", "Cast") to if (details.cast.size > 10) "$cast…" else cast)
        }
        if (details.countries.isNotEmpty()) add(l("Países", "Countries") to details.countries.joinToString(", "))
        if (details.audioLanguages.isNotEmpty()) add(l("Idiomas", "Languages") to details.audioLanguages.joinToString(", "))
    }
    if (rows.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MultiFlixColors.Surface.copy(alpha = 0.72f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        rows.forEach { (label, value) ->
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppText(
                    text = label,
                    size = 12.sp,
                    weight = FontWeight.SemiBold,
                    color = MultiFlixColors.TextMuted,
                    modifier = Modifier.width(118.dp),
                    maxLines = 1
                )
                AppText(
                    text = value,
                    size = 13.sp,
                    color = MultiFlixColors.TextSecondary,
                    lineHeight = 18.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DetailsErrorCard(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MultiFlixColors.Surface)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppText(text = l("Não foi possível carregar os detalhes", "Could not load the details"), size = 17.sp, weight = FontWeight.Bold, textAlign = TextAlign.Center)
        AppText(text = message, size = 13.sp, color = MultiFlixColors.TextSecondary, textAlign = TextAlign.Center, lineHeight = 19.sp)
        AppButton(
            text = l("Tentar de novo", "Try again"),
            onClick = onRetry,
            icon = Icons.Filled.Refresh,
            style = ButtonStyle.PRIMARY
        )
    }
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    selected: Boolean,
    onClick: () -> Unit,
    onFocused: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.015f else 1f, tween(130), label = "episodeScale")
    val borderColor by animateColorAsState(
        if (focused || selected) MultiFlixColors.Accent else MultiFlixColors.Outline.copy(alpha = 0.55f),
        tween(130),
        label = "episodeBorder"
    )
    val shape = RoundedCornerShape(12.dp)
    val context = LocalContext.current
    val thumbModel = remember(episode.thumbnailUrl) {
        if (episode.thumbnailUrl.isNullOrBlank()) null
        else ImageRequest.Builder(context).data(episode.thumbnailUrl).crossfade(true).build()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 5.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clip(shape)
            .background(if (focused || selected) MultiFlixColors.SurfaceHigh else MultiFlixColors.Surface.copy(alpha = 0.72f))
            .border(if (focused || selected) 2.dp else 1.dp, borderColor, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .width(132.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MultiFlixColors.SurfaceHigher),
            contentAlignment = Alignment.Center
        ) {
            if (thumbModel != null) {
                AsyncImage(
                    model = thumbModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AppText(
                    text = "T${episode.seasonNumber} E${episode.episodeNumber}",
                    size = 13.sp,
                    weight = FontWeight.Bold,
                    color = MultiFlixColors.TextMuted
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmallBadge(
                    text = "T${episode.seasonNumber} E${episode.episodeNumber}",
                    background = if (focused || selected) MultiFlixColors.Accent else MultiFlixColors.SurfaceHigher
                )
                AppText(
                    text = episode.title,
                    size = 14.sp,
                    weight = FontWeight.SemiBold,
                    maxLines = 2,
                    lineHeight = 18.sp
                )
            }
            if (!episode.description.isNullOrBlank()) {
                AppText(
                    text = episode.description,
                    size = 12.sp,
                    color = MultiFlixColors.TextSecondary,
                    maxLines = 2,
                    lineHeight = 16.sp
                )
            } else {
                AppText(
                    text = l("Sem sinopse na fonte pública", "No synopsis on the public source"),
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            }
            if (!episode.airDate.isNullOrBlank()) {
                AppText(
                    text = l("Exibido em ${episode.airDate}", "Aired on ${episode.airDate}"),
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            }
        }
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (focused || selected) MultiFlixColors.Accent else MultiFlixColors.SurfaceHigher),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.material3.Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PlaybackNoteCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 18.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MultiFlixColors.Surface.copy(alpha = 0.6f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AppText(text = l("Player dentro do app", "Player inside the app"), size = 13.sp, weight = FontWeight.SemiBold)
        AppText(
            text = l("“Assistir” abre o seletor de canais do app: escolha dublado ou legendado, o canal e, no legendado, a legenda. O vídeo toca em tela cheia, sem abrir navegador nem sair do app. Canais diretos usam o player nativo; canais que a fonte entrega como player externo abrem o player da fonte dentro do app.", "“Watch” opens the app channel picker: choose dubbed or subtitled, the channel, and for subtitled, the subtitle. The video plays full screen without opening a browser or leaving the app. Direct channels use the native player; channels the source delivers as an external player open the source player inside the app."),
            size = 12.sp,
            color = MultiFlixColors.TextMuted,
            lineHeight = 17.sp
        )
    }
}
