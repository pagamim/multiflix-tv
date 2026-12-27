package com.application.multiflix.ui.genres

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.application.multiflix.i18n.l
import com.application.multiflix.domain.model.Genre
import com.application.multiflix.ui.appViewModel
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.EmptyState
import com.application.multiflix.ui.components.ErrorState
import com.application.multiflix.ui.components.LoadingState
import com.application.multiflix.ui.components.rememberGridKeyModifier
import com.application.multiflix.ui.theme.MultiFlixColors
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun GenresScreen(onGenreClick: (Genre) -> Unit) {
    val vm: GenresViewModel = appViewModel { GenresViewModel(it) }
    val state by vm.uiState.collectAsState()

    val gridState = rememberLazyGridState()
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    var lastFocusedId by rememberSaveable { mutableStateOf<String?>(null) }
    var focusRequested by remember { mutableStateOf(false) }
    val gridKeyModifier = rememberGridKeyModifier(
        state = gridState,
        itemCount = state.genres.size,
        focusedIndex = { state.genres.indexOfFirst { it.slug == lastFocusedId } },
        focusIndex = { index ->
            state.genres.getOrNull(index)?.let { requesters[it.slug] }?.let { requester ->
                runCatching { requester.requestFocus() }.isSuccess
            } ?: false
        }
    )

    LaunchedEffect(state.isLoading, state.genres.size) {
        if (!state.isLoading && state.genres.isNotEmpty() && !focusRequested) {
            delay(180)
            val saved = lastFocusedId?.let { requesters[it] }
            val restored = saved != null && runCatching { saved.requestFocus() }.isSuccess
            if (!restored) {
                state.genres.firstOrNull()?.let { first ->
                    requesters[first.slug]?.let { requester -> runCatching { requester.requestFocus() } }
                }
            }
            focusRequested = true
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 8.dp)
        ) {
            AppText(text = l("Gêneros", "Genres"), size = 24.sp, weight = FontWeight.Bold, maxLines = 1)
            AppText(
                text = if (state.isLoading) l("Carregando gêneros…", "Loading genres…")
                else l("${state.genres.size} gêneros disponíveis na fonte", "${state.genres.size} genres available on the source"),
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
                state.isLoading -> LoadingState(message = l("Carregando gêneros…", "Loading genres…"))
                state.error != null -> ErrorState(
                    title = l("Não foi possível carregar os gêneros", "Could not load the genres"),
                    message = state.error ?: "",
                    onRetry = vm::retry
                )
                state.genres.isEmpty() -> EmptyState(
                    title = l("Nenhum gênero encontrado", "No genres found"),
                    message = l("A fonte não retornou a lista de gêneros agora.", "The source returned no genre list right now."),
                    actionText = l("Tentar de novo", "Try again"),
                    onAction = vm::retry
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 180.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize().then(gridKeyModifier),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(state.genres, key = { _, item -> item.slug }) { _, genre ->
                        val requester = requesters.getOrPut(genre.slug) { FocusRequester() }
                        GenreCard(
                            name = genre.name,
                            onClick = { onGenreClick(genre) },
                            modifier = Modifier.fillMaxWidth(),
                            focusRequester = requester,
                            onFocused = { lastFocusedId = genre.slug }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GenreCard(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, tween(140), label = "genreScale")
    val borderColor by animateColorAsState(
        if (focused) MultiFlixColors.Accent else MultiFlixColors.Outline.copy(alpha = 0.75f),
        tween(140),
        label = "genreBorder"
    )
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .clip(shape)
            .background(if (focused) MultiFlixColors.SurfaceHigher else MultiFlixColors.Surface)
            .border(if (focused) 2.dp else 1.dp, borderColor, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (focused) MultiFlixColors.Accent else MultiFlixColors.SurfaceHigh),
            contentAlignment = Alignment.Center
        ) {
            AppText(
                text = name.trim().take(1).uppercase(Locale("pt", "BR")).ifEmpty { "?" },
                size = 16.sp,
                weight = FontWeight.Black,
                color = if (focused) Color.White else MultiFlixColors.AccentWarm
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            AppText(
                text = name,
                size = 15.sp,
                weight = FontWeight.SemiBold,
                maxLines = 2,
                lineHeight = 18.sp
            )
            AppText(
                text = l("Ver títulos", "View titles"),
                size = 11.sp,
                weight = FontWeight.Medium,
                color = if (focused) MultiFlixColors.AccentWarm else MultiFlixColors.TextMuted,
                maxLines = 1
            )
        }
    }
}
