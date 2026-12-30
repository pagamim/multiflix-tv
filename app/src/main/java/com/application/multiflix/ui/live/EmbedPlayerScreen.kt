package com.application.multiflix.ui.live

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.application.multiflix.data.live.LiveEmbed
import com.application.multiflix.data.live.LiveEmbedItem
import com.application.multiflix.i18n.l
import com.application.multiflix.playback.EmbedPlaybackState
import com.application.multiflix.playback.EmbedPlayerSession
import com.application.multiflix.ui.LocalAppContainer
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.SmallBadge
import com.application.multiflix.ui.theme.MultiFlixColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun EmbedPlayerScreen(
    items: List<LiveEmbedItem>,
    startIndex: Int,
    onClose: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = LocalView.current
    val container = LocalAppContainer.current
    val playableIndices = remember(items) { items.indices.filter { items[it].playable } }
    var index by remember(items, startIndex) {
        val initial = startIndex.takeIf { items.getOrNull(it)?.playable == true }
            ?: playableIndices.firstOrNull()
            ?: 0
        mutableStateOf(initial.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    }
    var selectedEmbed by remember { mutableStateOf(0) }
    var reloadKey by remember { mutableStateOf(0) }
    var pickerVisible by remember { mutableStateOf(false) }
    var overlayVisible by remember { mutableStateOf(true) }
    var overlayTick by remember { mutableStateOf(0) }
    val rootFocus = remember { FocusRequester() }

    val item = items.getOrNull(index)
    val embeds = remember(item) { item?.playableEmbeds ?: emptyList() }
    val selectedEmbedIndex = selectedEmbed.coerceIn(0, (embeds.size - 1).coerceAtLeast(0))
    val embed = embeds.getOrNull(selectedEmbedIndex)

    val session = remember(item?.id, selectedEmbedIndex, reloadKey) {
        embed?.let { EmbedPlayerSession(context, it.url) }
    }
    DisposableEffect(session) {
        onDispose { session?.destroy() }
    }
    val fallbackState = remember(session) {
        MutableStateFlow<EmbedPlaybackState>(
            EmbedPlaybackState.Error(l("Sem servidor HTTPS disponível.", "No HTTPS server available."))
        )
    }
    val stateFlow = session?.state ?: fallbackState
    val playbackState by stateFlow.collectAsState()

    var timedOut by remember(session, reloadKey) { mutableStateOf(false) }
    LaunchedEffect(session, playbackState, reloadKey) {
        timedOut = false
        if (playbackState is EmbedPlaybackState.Loading) {
            delay(25_000)
            timedOut = true
        }
    }
    val errorMessage = (playbackState as? EmbedPlaybackState.Error)?.message
        ?: if (timedOut) l("O vídeo demorou demasiado a carregar.", "The video took too long to load.") else null

    DisposableEffect(Unit) {
        container.playerDpadKeyHandler = { nativeEvent -> view.dispatchKeyEvent(nativeEvent) }
        onDispose {
            if (container.playerDpadKeyHandler != null) container.playerDpadKeyHandler = null
        }
    }

    DisposableEffect(playbackState, index, selectedEmbedIndex) {
        session?.clearPageFocus()
        onDispose { }
    }

    BackHandler {
        if (pickerVisible) pickerVisible = false else onClose()
    }

    LaunchedEffect(overlayVisible, overlayTick, index, pickerVisible, playbackState) {
        if (overlayVisible && !pickerVisible && playbackState is EmbedPlaybackState.Ready) {
            delay(5_000)
            overlayVisible = false
        }
    }

    LaunchedEffect(pickerVisible, index, selectedEmbedIndex, reloadKey) {
        if (!pickerVisible) {
            delay(90)
            runCatching { rootFocus.requestFocus() }
            session?.clearPageFocus()
        }
    }

    val pickerListState = rememberLazyListState()
    val pickerRequesters = remember(embeds) { List(embeds.size) { FocusRequester() } }
    LaunchedEffect(pickerVisible, embeds) {
        if (pickerVisible && embeds.isNotEmpty()) {
            pickerListState.scrollToItem(selectedEmbedIndex)
            delay(100)
            runCatching { pickerRequesters.getOrNull(selectedEmbedIndex)?.requestFocus() }
        }
    }

    fun stepItem(direction: Int) {
        if (playableIndices.size <= 1) return
        val currentPos = playableIndices.indexOf(index).let { if (it < 0) 0 else it }
        val nextPos = (currentPos + direction + playableIndices.size) % playableIndices.size
        index = playableIndices[nextPos]
        selectedEmbed = 0
        pickerVisible = false
        overlayVisible = true
        overlayTick++
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown,
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> true
                        else -> false
                    }
                }
                if (pickerVisible) return@onPreviewKeyEvent false
                val repeat = event.nativeKeyEvent.repeatCount > 0
                when (event.key) {
                    Key.DirectionLeft -> {
                        if (!repeat) stepItem(-1)
                        true
                    }
                    Key.DirectionRight -> {
                        if (!repeat) stepItem(1)
                        true
                    }
                    Key.DirectionUp -> {
                        if (!repeat && embeds.size > 1) {
                            pickerVisible = true
                            overlayVisible = true
                            overlayTick++
                        }
                        true
                    }
                    Key.DirectionDown -> {
                        if (!repeat) {
                            overlayVisible = !overlayVisible
                            overlayTick++
                        }
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (!repeat) {
                            if (errorMessage != null) {
                                reloadKey++
                            } else {
                                overlayVisible = !overlayVisible
                                overlayTick++
                            }
                        }
                        true
                    }
                    else -> false
                }
            }
    ) {
        if (session != null) {
            AndroidView(
                factory = { session.container },
                update = { session.clearPageFocus() },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (playbackState is EmbedPlaybackState.Loading && errorMessage == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    color = MultiFlixColors.Accent,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp)
                )
                AppText(
                    text = l("A carregar o vídeo…", "Loading video…"),
                    size = 12.sp,
                    color = MultiFlixColors.TextSecondary,
                    maxLines = 1
                )
            }
        }

        if (overlayVisible && !pickerVisible && errorMessage == null) {
            val subtitle = listOfNotNull(
                item?.subtitle,
                embed?.let(::serverLabel)
            ).filter { it.isNotBlank() }.joinToString(" · ")
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCC05070C))
                    .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                AppText(
                    text = item?.title ?: l("Ao vivo", "Live"),
                    size = 17.sp,
                    weight = FontWeight.Bold,
                    maxLines = 1
                )
                if (subtitle.isNotEmpty()) {
                    AppText(
                        text = subtitle,
                        size = 12.sp,
                        color = MultiFlixColors.TextSecondary,
                        maxLines = 1
                    )
                }
                AppText(
                    text = if (embeds.size > 1) {
                        l("Cima: servidores · Baixo/OK: ecrã · Esq/Dir: outro · Voltar: sair", "Up: servers · Down/OK: screen · Left/Right: next · Back: exit")
                    } else {
                        l("Baixo/OK: ecrã · Esq/Dir: outro · Voltar: sair", "Down/OK: screen · Left/Right: next · Back: exit")
                    },
                    size = 10.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            }
        }

        if (errorMessage != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(600.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xE605070C))
                    .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                SmallBadge(
                    text = l("Falha no vídeo", "Video failed"),
                    background = MultiFlixColors.Error
                )
                AppText(
                    text = item?.title ?: l("Ao vivo", "Live"),
                    size = 17.sp,
                    weight = FontWeight.Bold,
                    maxLines = 1
                )
                AppText(
                    text = errorMessage,
                    size = 13.sp,
                    color = MultiFlixColors.Error,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
                AppText(
                    text = if (embeds.size > 1) {
                        l("OK: tentar de novo · Cima: trocar servidor · Esq/Dir: outro · Voltar: sair", "OK: try again · Up: switch server · Left/Right: next · Back: exit")
                    } else {
                        l("OK: tentar de novo · Esq/Dir: outro · Voltar: sair", "OK: try again · Left/Right: next · Back: exit")
                    },
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp
                )
            }
        }

        if (pickerVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC05070C)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .width(760.dp)
                        .fillMaxHeight(0.8f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MultiFlixColors.Surface)
                        .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(16.dp))
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        AppText(
                            text = l("Servidores", "Servers"),
                            size = 18.sp,
                            weight = FontWeight.Bold,
                            maxLines = 1
                        )
                        AppText(
                            text = item?.title ?: l("Ao vivo", "Live"),
                            size = 12.sp,
                            color = MultiFlixColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                    LazyColumn(
                        state = pickerListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        itemsIndexed(embeds, key = { i, e -> "embed:$i:${e.url}" }) { i, option ->
                            ServerRow(
                                embed = option,
                                selected = i == selectedEmbedIndex,
                                focusRequester = pickerRequesters[i],
                                onClick = {
                                    selectedEmbed = i
                                    reloadKey++
                                    pickerVisible = false
                                    overlayVisible = true
                                    overlayTick++
                                }
                            )
                        }
                    }
                    AppText(
                        text = l("Cima/Baixo: escolher · OK: abrir · Voltar: fechar", "Up/Down: choose · OK: open · Back: close"),
                        size = 11.sp,
                        color = MultiFlixColors.TextMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ServerRow(
    embed: LiveEmbed,
    selected: Boolean,
    focusRequester: FocusRequester,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) MultiFlixColors.SurfaceHigh else MultiFlixColors.SurfaceHigher.copy(alpha = 0.45f))
            .border(
                if (focused) 2.dp else 1.dp,
                if (focused) MultiFlixColors.Accent else MultiFlixColors.Outline.copy(alpha = 0.7f),
                shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AppText(
                text = serverLabel(embed),
                size = 13.sp,
                weight = FontWeight.SemiBold,
                maxLines = 1
            )
            AppText(
                text = embed.url.substringAfter("://").substringBefore('/'),
                size = 10.sp,
                color = MultiFlixColors.TextMuted,
                maxLines = 1
            )
        }
        if (selected) {
            SmallBadge(
                text = l("Atual", "Current"),
                background = MultiFlixColors.Accent
            )
        }
    }
}

private fun serverLabel(embed: LiveEmbed): String {
    val provider = embed.provider.ifBlank { l("Servidor", "Server") }
    return if (embed.quality.isNotBlank()) "$provider · ${embed.quality}" else provider
}
