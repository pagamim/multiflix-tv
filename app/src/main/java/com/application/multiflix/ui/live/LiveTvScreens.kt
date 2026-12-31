package com.application.multiflix.ui.live

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.application.multiflix.i18n.l
import com.application.multiflix.data.live.EpgProgramme
import com.application.multiflix.data.live.FootballEvent
import com.application.multiflix.data.live.LiveChannel
import com.application.multiflix.data.live.LiveGroup
import com.application.multiflix.data.live.LiveSection
import com.application.multiflix.data.live.NowNext
import com.application.multiflix.data.live.channelsForSection
import com.application.multiflix.data.live.channelsInGroup
import com.application.multiflix.data.live.footballEvents
import com.application.multiflix.data.live.nowNext
import com.application.multiflix.ui.appViewModel
import com.application.multiflix.ui.components.AppButton
import com.application.multiflix.ui.components.AppChip
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.ButtonStyle
import com.application.multiflix.ui.components.EmptyState
import com.application.multiflix.ui.components.ErrorState
import com.application.multiflix.ui.components.FocusOnEnter
import com.application.multiflix.ui.components.LoadingState
import com.application.multiflix.ui.components.rememberHorizontalFocusWrap
import com.application.multiflix.ui.components.SmallBadge
import com.application.multiflix.ui.components.SnackbarMessage
import com.application.multiflix.ui.theme.MultiFlixColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LiveHubScreen(onOpenSection: (LiveSection) -> Unit) {
    val firstFocus = remember { FocusRequester() }
    FocusOnEnter(firstFocus, delayMs = 180)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 42.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "live-header") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AppText(text = l("TV em Directo", "Live TV"), size = 24.sp, weight = FontWeight.Bold, maxLines = 1)
                AppText(
                    text = l("Canais públicos de Portugal, do Brasil e desporto, com guia de programação (EPG).", "Public channels from Portugal, Brazil and sports, with a TV guide (EPG)."),
                    size = 12.sp,
                    color = MultiFlixColors.TextSecondary,
                    maxLines = 1
                )
            }
        }
        item(key = "portugal") {
            LiveSectionCard(
                section = LiveSection.PORTUGAL,
                title = LiveSection.PORTUGAL.label,
                description = l("RTP, SIC, TVI, notícias, generalistas, rádios e praias (Beachcam).", "RTP, SIC, TVI, news, general channels, radio and beaches (Beachcam)."),
                focusRequester = firstFocus,
                onClick = { onOpenSection(LiveSection.PORTUGAL) }
            )
        }
        item(key = "brazil") {
            LiveSectionCard(
                section = LiveSection.BRAZIL,
                title = LiveSection.BRAZIL.label,
                description = l("Canais brasileiros por categoria, com logótipos e guia de programação (EPG).", "Brazilian channels by category, with logos and a TV guide (EPG)."),
                onClick = { onOpenSection(LiveSection.BRAZIL) }
            )
        }
        item(key = "sports") {
            LiveSectionCard(
                section = LiveSection.SPORTS,
                title = LiveSection.SPORTS.label,
                description = l("Jogos de futebol em direto, próximos e terminados, e canais de desporto.", "Live, upcoming and finished football matches, plus sports channels."),
                onClick = { onOpenSection(LiveSection.SPORTS) }
            )
        }
        item(key = "live-note") {
            AppText(
                text = l("Portugal: M3UPT (m3upt.com), projeto público de streams oficiais. Canais com DRM/ClearKey ou sem HTTPS aparecem na lista mas não tocam.", "Portugal: M3UPT (m3upt.com), a public project of official streams. Channels with DRM/ClearKey or without HTTPS appear in the list but do not play."),
                size = 11.sp,
                color = MultiFlixColors.TextMuted,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun LiveSectionCard(
    section: LiveSection,
    title: String,
    description: String,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) MultiFlixColors.SurfaceHigh else MultiFlixColors.Surface)
            .border(if (focused) 2.dp else 1.dp, if (focused) MultiFlixColors.Accent else MultiFlixColors.Outline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (focused) MultiFlixColors.Accent else MultiFlixColors.SurfaceHigher),
            contentAlignment = Alignment.Center
        ) {
            when (section) {
                LiveSection.PORTUGAL -> FlagIcon(
                    flag = LiveFlag.PORTUGAL,
                    modifier = Modifier.width(32.dp).height(21.dp)
                )
                LiveSection.BRAZIL -> FlagIcon(
                    flag = LiveFlag.BRAZIL,
                    modifier = Modifier.width(32.dp).height(21.dp)
                )
                LiveSection.SPORTS -> SoccerBallIcon(modifier = Modifier.size(30.dp))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            AppText(text = title, size = 16.sp, weight = FontWeight.Bold, maxLines = 1)
            AppText(text = description, size = 12.sp, color = MultiFlixColors.TextSecondary, lineHeight = 17.sp)
        }
        AppText(
            text = l("Abrir ›", "Open ›"),
            size = 12.sp,
            weight = FontWeight.SemiBold,
            color = if (focused) MultiFlixColors.AccentWarm else MultiFlixColors.TextMuted,
            maxLines = 1
        )
    }
}

private enum class LiveFlag { PORTUGAL, BRAZIL }

@Composable
private fun FlagIcon(
    flag: LiveFlag,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.clip(RoundedCornerShape(3.dp))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (flag) {
                LiveFlag.PORTUGAL -> {
                    drawRect(color = Color(0xFF046A38), topLeft = Offset.Zero, size = Size(w * 0.4f, h))
                    drawRect(color = Color(0xFFDA291C), topLeft = Offset(w * 0.4f, 0f), size = Size(w * 0.6f, h))
                    val cx = w * 0.4f
                    val cy = h * 0.5f
                    val radius = h * 0.30f
                    drawCircle(color = Color(0xFFFFE900), radius = radius, center = Offset(cx, cy))
                    drawCircle(
                        color = Color(0xFFDA291C),
                        radius = radius * 0.62f,
                        center = Offset(cx, cy),
                        style = Stroke(width = radius * 0.18f)
                    )
                    drawCircle(color = Color.White, radius = radius * 0.38f, center = Offset(cx, cy))
                    drawRect(
                        color = Color(0xFFDA291C),
                        topLeft = Offset(cx - radius * 0.22f, cy - radius * 0.25f),
                        size = Size(radius * 0.44f, radius * 0.5f)
                    )
                }
                LiveFlag.BRAZIL -> {
                    drawRect(color = Color(0xFF009C3B))
                    val diamond = Path().apply {
                        moveTo(w * 0.5f, h * 0.08f)
                        lineTo(w * 0.92f, h * 0.5f)
                        lineTo(w * 0.5f, h * 0.92f)
                        lineTo(w * 0.08f, h * 0.5f)
                        close()
                    }
                    drawPath(diamond, color = Color(0xFFFFDF00))
                    drawCircle(color = Color(0xFF002776), radius = h * 0.23f, center = Offset(w * 0.5f, h * 0.5f))
                    drawLine(
                        color = Color.White,
                        start = Offset(w * 0.35f, h * 0.58f),
                        end = Offset(w * 0.67f, h * 0.42f),
                        strokeWidth = h * 0.085f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun SoccerBallIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val radius = minOf(w, h) * 0.46f
        drawCircle(color = Color.White, radius = radius, center = Offset(cx, cy))
        drawCircle(
            color = Color(0xFF111111),
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = radius * 0.14f)
        )
        val centerRadius = radius * 0.30f
        drawCircle(color = Color(0xFF111111), radius = centerRadius, center = Offset(cx, cy))
        repeat(5) { index ->
            val angle = (-90.0 + index * 72.0) * PI / 180.0
            val px = cx + cos(angle).toFloat() * radius * 0.63f
            val py = cy + sin(angle).toFloat() * radius * 0.63f
            drawLine(
                color = Color(0xFF111111),
                start = Offset(
                    cx + cos(angle).toFloat() * centerRadius * 0.8f,
                    cy + sin(angle).toFloat() * centerRadius * 0.8f
                ),
                end = Offset(px, py),
                strokeWidth = radius * 0.10f
            )
            drawCircle(color = Color(0xFF111111), radius = radius * 0.19f, center = Offset(px, py))
        }
    }
}

@Composable
fun LiveListScreen(
    section: LiveSection,
    onPlay: (channels: List<LiveChannel>, startIndex: Int, epg: Map<String, List<EpgProgramme>>) -> Unit
) {
    val vm: LiveViewModel = appViewModel { LiveViewModel(it.liveRepository) }
    val state by vm.state.collectAsState()
    LaunchedEffect(Unit) { vm.load() }

    var group by remember { mutableStateOf(LiveGroup.PORTUGAL) }
    var sportsTab by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    val initialFocus = remember { FocusRequester() }
    val groupWrap = rememberHorizontalFocusWrap()
    val sportsWrap = rememberHorizontalFocusWrap()
    var focusDone by remember(section) { mutableStateOf(false) }
    val retryFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowMs = System.currentTimeMillis()
        }
    }

    val ready = state as? LiveUiState.Ready
    LaunchedEffect(ready != null) {
        if (ready != null && !focusDone) {
            delay(160)
            runCatching { initialFocus.requestFocus() }
            focusDone = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val current = state) {
            LiveUiState.Loading -> LoadingState(message = l("Carregando canais…", "Loading channels…"))
            is LiveUiState.Error -> {
                FocusOnEnter(retryFocus, delayMs = 200)
                ErrorState(
                    title = l("Canais indisponíveis", "Channels unavailable"),
                    message = current.message,
                    onRetry = vm::refresh,
                    retryFocusRequester = retryFocus
                )
            }
            is LiveUiState.Ready -> {
                val all = current.channels
                val epg = current.epg
                val portugalGroup = group
                val list = when (section) {
                    LiveSection.PORTUGAL -> channelsInGroup(all, portugalGroup)
                    LiveSection.BRAZIL -> channelsForSection(all, LiveSection.BRAZIL)
                    LiveSection.SPORTS -> channelsForSection(all, LiveSection.SPORTS)
                }
                val events = if (section == LiveSection.SPORTS && epg.isNotEmpty()) {
                    footballEvents(all, epg, nowMs)
                } else {
                    emptyList()
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                AppText(text = section.label, size = 22.sp, weight = FontWeight.Bold, maxLines = 1)
                                AppText(
                                    text = when {
                                        current.epgLoading -> l("Guia de programação: carregando…", "TV guide: loading…")
                                        epg.isNotEmpty() -> l("Guia de programação disponível", "TV guide available")
                                        else -> l("Sem guia de programação (EPG) para esta lista", "No TV guide (EPG) for this list")
                                    },
                                    size = 11.sp,
                                    color = MultiFlixColors.TextMuted,
                                    maxLines = 1
                                )
                            }
                            AppButton(
                                text = l("Atualizar", "Refresh"),
                                onClick = vm::refresh,
                                style = ButtonStyle.SECONDARY
                            )
                        }
                        when (section) {
                            LiveSection.PORTUGAL -> Row(
                                modifier = Modifier.then(groupWrap.wrapModifier(4)),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val groups = listOf(
                                    LiveGroup.PORTUGAL,
                                    LiveGroup.RADIOS,
                                    LiveGroup.BEACHCAM,
                                    LiveGroup.OTHER
                                )
                                groups.forEachIndexed { index, item ->
                                    AppChip(
                                        text = item.label,
                                        selected = group == item,
                                        onClick = { group = item },
                                        focusRequester = groupWrap.requester(index, if (index == 0) initialFocus else null),
                                        onFocusedChange = { groupWrap.onFocusedChange(index, it) }
                                    )
                                }
                            }
                            LiveSection.SPORTS -> Row(
                                modifier = Modifier.then(sportsWrap.wrapModifier(2)),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppChip(
                                    text = l("Canais (${list.size})", "Channels (${list.size})"),
                                    selected = sportsTab == 0,
                                    onClick = { sportsTab = 0 },
                                    focusRequester = sportsWrap.requester(0, initialFocus),
                                    onFocusedChange = { sportsWrap.onFocusedChange(0, it) }
                                )
                                AppChip(
                                    text = if (epg.isEmpty()) l("Jogos (EPG)", "Matches (EPG)") else l("Jogos (${events.size})", "Matches (${events.size})"),
                                    selected = sportsTab == 1,
                                    onClick = { sportsTab = 1 },
                                    focusRequester = sportsWrap.requester(1),
                                    onFocusedChange = { sportsWrap.onFocusedChange(1, it) }
                                )
                            }
                            LiveSection.BRAZIL -> AppText(
                                text = l("${list.size} canais brasileiros", "${list.size} Brazilian channels"),
                                size = 12.sp,
                                weight = FontWeight.SemiBold,
                                color = MultiFlixColors.TextSecondary,
                                modifier = Modifier.padding(top = 4.dp),
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    when {
                        section == LiveSection.SPORTS && sportsTab == 1 -> {
                            if (epg.isEmpty()) {
                                if (current.epgLoading) LoadingState(message = l("Carregando o guia de programação…", "Loading the TV guide…"))
                                else EmptyState(
                                    title = l("Sem guia de programação", "No TV guide"),
                                    message = l("O guia público (EPG) não respondeu. Toque em Atualizar para tentar de novo.", "The public guide (EPG) did not respond. Press Refresh to try again.")
                                )
                            } else if (events.isEmpty()) {
                                EmptyState(
                                    title = l("Sem jogos no guia", "No matches in the guide"),
                                    message = l("O guia público não tem programas de futebol nas próximas 72 horas para os canais de desporto desta lista.", "The public guide has no football programmes in the next 72 hours for the sports channels in this list.")
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 42.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    itemsIndexed(events, key = { index, event -> "ev-$index-${event.channel.id}-${event.programme.startMs}" }) { _, event ->
                                        EventRow(
                                            event = event,
                                            nowMs = nowMs,
                                            onClick = {
                                                val idx = list.indexOfFirst { it.id == event.channel.id }
                                                if (idx < 0) message = l("Canal fora desta lista.", "Channel not in this list.")
                                                else if (!event.channel.playable) message = event.channel.blockedReason ?: l("Canal indisponível.", "Channel unavailable.")
                                                else onPlay(list, idx, epg)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        list.isEmpty() -> EmptyState(
                            title = l("Nenhum canal nesta categoria", "No channels in this category"),
                            message = l("A lista pública não trouxe canais para esta categoria agora. Toque em Atualizar ou escolha outra categoria.", "The public list returned no channels for this category right now. Press Refresh or choose another category.")
                        )
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 42.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(list, key = { _, channel -> channel.id }) { index, channel ->
                                ChannelRow(
                                    channel = channel,
                                    epg = epg,
                                    nowMs = nowMs,
                                    focusRequester = if (section == LiveSection.BRAZIL && index == 0) initialFocus else null,
                                    onClick = {
                                        if (!channel.playable) message = channel.blockedReason ?: l("Canal indisponível.", "Channel unavailable.")
                                        else onPlay(list, index, epg)
                                    }
                                )
                            }
                        }
                    }
                }
            }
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
private fun ChannelRow(
    channel: LiveChannel,
    epg: Map<String, List<EpgProgramme>>,
    nowMs: Long,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val nn = remember(channel.tvgId, epg, nowMs / 30_000L) { nowNext(channel, epg, nowMs) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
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
        ChannelLogo(
            channel = channel,
            modifier = Modifier
                .width(64.dp)
                .height(40.dp)
                .then(if (channel.playable) Modifier else Modifier.alpha(0.45f))
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppText(
                    text = channel.name,
                    size = 14.sp,
                    weight = FontWeight.SemiBold,
                    color = if (channel.playable) MultiFlixColors.TextPrimary else MultiFlixColors.TextMuted,
                    maxLines = 1
                )
                if (channel.drm) SmallBadge(text = "DRM", background = MultiFlixColors.Error)
                else if (!channel.isHttps) SmallBadge(text = l("Sem HTTPS", "No HTTPS"), background = MultiFlixColors.TextMuted)
            }
            if (!channel.playable) {
                AppText(
                    text = channel.blockedReason.orEmpty(),
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            } else if (nn.now != null) {
                AppText(
                    text = l("Agora", "Now") + ": ${nn.now.title} · ${formatTime(nn.now.startMs)}–${formatTime(nn.now.stopMs)}",
                    size = 12.sp,
                    color = MultiFlixColors.TextSecondary,
                    maxLines = 1
                )
                val total = (nn.now.stopMs - nn.now.startMs).coerceAtLeast(1L)
                val fraction = ((nowMs - nn.now.startMs).toFloat() / total.toFloat()).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0x33FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .background(MultiFlixColors.Accent)
                    )
                }
                if (nn.next != null) {
                    AppText(
                        text = l("A seguir", "Next") + ": ${nn.next.title} · ${formatTime(nn.next.startMs)}",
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
        if (channel.playable) {
            if (channel.group == LiveGroup.RADIOS) SmallBadge(text = l("Rádio", "Radio"), background = MultiFlixColors.SurfaceHigher)
            else if (channel.group == LiveGroup.BEACHCAM) SmallBadge(text = l("Praia", "Beach"), background = MultiFlixColors.SurfaceHigher)
        }
    }
}

@Composable
private fun EventRow(
    event: FootballEvent,
    nowMs: Long,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val live = event.isLive(nowMs)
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
        Column(modifier = Modifier.width(92.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AppText(
                text = if (live) l("Agora", "Now") else formatDayTime(event.programme.startMs),
                size = 12.sp,
                weight = FontWeight.Bold,
                color = if (live) MultiFlixColors.AccentWarm else MultiFlixColors.TextSecondary,
                maxLines = 1
            )
            AppText(
                text = if (live) l("até ${formatTime(event.programme.stopMs)}", "until ${formatTime(event.programme.stopMs)}") else "${formatTime(event.programme.startMs)}–${formatTime(event.programme.stopMs)}",
                size = 10.sp,
                color = MultiFlixColors.TextMuted,
                maxLines = 1
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AppText(text = event.programme.title, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
            AppText(
                text = event.channel.name + (event.programme.description?.let { " · $it" } ?: ""),
                size = 11.sp,
                color = MultiFlixColors.TextMuted,
                maxLines = 1
            )
        }
        if (live) SmallBadge(text = l("Em direto", "Live"), background = MultiFlixColors.Accent)
    }
}

@Composable
private fun ChannelLogo(channel: LiveChannel, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MultiFlixColors.SurfaceHigh),
        contentAlignment = Alignment.Center
    ) {
        val logo = channel.logoUrl
        if (!logo.isNullOrBlank()) {
            AsyncImage(
                model = logo,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
            )
        } else {
            AppText(
                text = channel.name.take(2).uppercase(Locale("pt", "BR")),
                size = 12.sp,
                weight = FontWeight.Bold,
                color = MultiFlixColors.TextMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
fun LivePlayerScreen(
    channels: List<LiveChannel>,
    startIndex: Int,
    epg: Map<String, List<EpgProgramme>>,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val playableIndices = remember(channels) { channels.indices.filter { channels[it].playable } }
    var index by remember { mutableStateOf(startIndex.coerceIn(0, (channels.size - 1).coerceAtLeast(0))) }
    var reloadKey by remember { mutableStateOf(0) }
    var error by remember(index, reloadKey) { mutableStateOf<String?>(null) }
    var buffering by remember(index, reloadKey) { mutableStateOf(true) }
    var overlayVisible by remember { mutableStateOf(true) }
    var overlayTick by remember { mutableStateOf(0) }
    var guideVisible by remember { mutableStateOf(false) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    val rootFocus = remember { FocusRequester() }
    val channel = channels.getOrNull(index)

    BackHandler {
        if (guideVisible) guideVisible = false else onClose()
    }

    LaunchedEffect(index, reloadKey) {
        val ch = channels.getOrNull(index)
        error = when {
            ch == null -> l("Canal indisponível.", "Channel unavailable.")
            !ch.playable -> ch.blockedReason ?: l("Canal indisponível.", "Channel unavailable.")
            else -> null
        }
        buffering = ch?.playable == true
        overlayVisible = true
        overlayTick++
        guideVisible = false
        delay(140)
        runCatching { rootFocus.requestFocus() }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(overlayVisible, overlayTick, index, guideVisible) {
        if (overlayVisible && !guideVisible) {
            delay(6_000)
            overlayVisible = false
        }
    }

    val exoPlayer = remember(index, reloadKey) {
        val ch = channels.getOrNull(index)
        if (ch == null || !ch.playable) {
            null
        } else {
            val headers = ch.headers
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(headers["User-Agent"] ?: "multiflix-tv/1.1")
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(15_000)
            val extraHeaders = headers.filterKeys { it != "User-Agent" }
            if (extraHeaders.isNotEmpty()) httpFactory.setDefaultRequestProperties(extraHeaders)
            val mediaSourceFactory = DefaultMediaSourceFactory(httpFactory)
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(mediaSourceFactory)
                .build()
                .apply {
                    val itemBuilder = ExoMediaItem.Builder().setUri(ch.url)
                    val lower = ch.url.substringBefore('?').lowercase(Locale.ROOT)
                    when {
                        ch.isDash -> itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
                        lower.contains(".m3u8") || lower.contains("/hls/") -> itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                    }
                    setMediaItem(itemBuilder.build())
                    playWhenReady = true
                    prepare()
                }
        }
    }

    DisposableEffect(exoPlayer, index) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
            }

            override fun onPlayerError(e: PlaybackException) {
                error = l("Não foi possível abrir este canal (${e.errorCodeName}).", "Could not open this channel (${e.errorCodeName}).")
                buffering = false
            }
        }
        exoPlayer?.addListener(listener)
        onDispose {
            exoPlayer?.removeListener(listener)
            exoPlayer?.release()
        }
    }

    fun step(direction: Int) {
        if (playableIndices.isEmpty()) return
        val currentPos = playableIndices.indexOf(index).let { if (it < 0) 0 else it }
        val nextPos = (currentPos + direction + playableIndices.size) % playableIndices.size
        index = playableIndices[nextPos]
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
                val repeat = event.nativeKeyEvent.repeatCount > 0
                when (event.key) {
                    Key.DirectionLeft -> {
                        if (!repeat) step(-1)
                        true
                    }
                    Key.DirectionRight -> {
                        if (!repeat) step(1)
                        true
                    }
                    Key.DirectionUp -> {
                        if (!repeat) {
                            guideVisible = !guideVisible
                            overlayVisible = true
                            overlayTick++
                        }
                        true
                    }
                    Key.DirectionDown -> {
                        if (!repeat) {
                            guideVisible = false
                            overlayVisible = true
                            overlayTick++
                        }
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (!repeat) {
                            if (error != null) {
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
        if (exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT)
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { view -> view.player = exoPlayer }
            )
        }

        if (buffering && error == null && exoPlayer != null) {
            CircularProgressIndicator(
                color = MultiFlixColors.Accent,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
            )
        }

        if (channel != null && error == null && overlayVisible) {
            val nn = nowNext(channel, epg, nowMs)
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color(0xF2000000), Color(0xCC05070C), Color.Transparent))
                    )
                    .padding(start = 36.dp, end = 36.dp, top = 22.dp, bottom = 46.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SmallBadge(text = l("Em direto", "Live"), background = MultiFlixColors.Accent)
                    AppText(text = channel.name, size = 22.sp, weight = FontWeight.Bold, maxLines = 1)
                    val position = playableIndices.indexOf(index) + 1
                    if (position > 0) {
                        AppText(
                            text = "$position / ${playableIndices.size}",
                            size = 12.sp,
                            weight = FontWeight.SemiBold,
                            color = MultiFlixColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                }
                val now = nn.now
                if (now != null) {
                    AppText(
                        text = l("Agora: ${now.title} · ${formatTime(now.startMs)}–${formatTime(now.stopMs)}", "Now: ${now.title} · ${formatTime(now.startMs)}–${formatTime(now.stopMs)}"),
                        size = 14.sp,
                        weight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    val total = (now.stopMs - now.startMs).coerceAtLeast(1L)
                    val fraction = ((nowMs - now.startMs).toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.46f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0x55FFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .background(MultiFlixColors.Accent)
                        )
                    }
                } else {
                    AppText(text = l("Sem programação no guia para este canal.", "No guide data for this channel."), size = 12.sp, color = MultiFlixColors.TextSecondary, maxLines = 1)
                }
                nn.next?.let { next ->
                    AppText(
                        text = l("A seguir: ${next.title} · ${formatTime(next.startMs)}", "Next: ${next.title} · ${formatTime(next.startMs)}"),
                        size = 12.sp,
                        color = MultiFlixColors.TextSecondary,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                AppText(
                    text = l("Esquerda/Direita: mudar de canal  ·  OK: informações  ·  Cima: guia  ·  Voltar: lista", "Left/Right: change channel  ·  OK: info  ·  Up: guide  ·  Back: list"),
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            }
        }

        if (channel != null && guideVisible) {
            val programmes = epg[channel.tvgId].orEmpty()
            val startAt = programmes.indexOfFirst { it.stopMs > nowMs }.coerceAtLeast(0)
            val visible = programmes.drop(startAt).take(7)
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(430.dp)
                    .background(MultiFlixColors.Scrim)
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppText(text = l("Guia · ${channel.name}", "Guide · ${channel.name}"), size = 16.sp, weight = FontWeight.Bold, maxLines = 1)
                if (visible.isEmpty()) {
                    AppText(text = l("Sem programação no guia para este canal.", "No guide data for this channel."), size = 12.sp, color = MultiFlixColors.TextSecondary, lineHeight = 17.sp)
                } else {
                    visible.forEach { programme ->
                        val live = programme.startMs <= nowMs && nowMs < programme.stopMs
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (live) MultiFlixColors.SurfaceHigh else MultiFlixColors.Surface.copy(alpha = 0.75f))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            AppText(
                                text = "${formatTime(programme.startMs)}–${formatTime(programme.stopMs)}" + if (live) l("  ·  Agora", "  ·  Now") else "",
                                size = 10.sp,
                                weight = FontWeight.SemiBold,
                                color = if (live) MultiFlixColors.AccentWarm else MultiFlixColors.TextMuted,
                                maxLines = 1
                            )
                            AppText(
                                text = programme.title,
                                size = 13.sp,
                                weight = if (live) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 2,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
                AppText(
                    text = l("Cima ou Baixo: fechar o guia", "Up or Down: close the guide"),
                    size = 10.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            }
        }

        if (error != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(560.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xE60C1019))
                    .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppText(text = channel?.name ?: l("Canal", "Channel"), size = 16.sp, weight = FontWeight.Bold, maxLines = 1)
                AppText(
                    text = error.orEmpty(),
                    size = 13.sp,
                    color = MultiFlixColors.Error,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    lineHeight = 18.sp
                )
                AppText(
                    text = l("OK: tentar de novo  ·  Esquerda/Direita: outro canal  ·  Voltar: lista", "OK: try again  ·  Left/Right: another channel  ·  Back: list"),
                    size = 11.sp,
                    color = MultiFlixColors.TextMuted,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 2
                )
            }
        }
    }
}

private val timeFormat = SimpleDateFormat("HH:mm", Locale("pt", "PT"))
private val dayTimeFormat = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "PT"))

private fun formatTime(ms: Long): String = timeFormat.format(Date(ms))
private fun formatDayTime(ms: Long): String = dayTimeFormat.format(Date(ms))
