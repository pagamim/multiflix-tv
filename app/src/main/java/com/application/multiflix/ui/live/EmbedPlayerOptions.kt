package com.application.multiflix.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.application.multiflix.data.live.LiveProvider
import com.application.multiflix.data.live.LiveStream
import com.application.multiflix.i18n.l
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.SmallBadge
import com.application.multiflix.ui.theme.MultiFlixColors

internal enum class EmbedPanelMode {
    NONE,
    ROWS,
    LINKS,
    STREAMS
}

@Composable
internal fun EmbedOptionsPanel(
    mode: EmbedPanelMode,
    title: String?,
    providers: List<LiveProvider>,
    providerIndex: Int,
    streams: List<LiveStream>,
    selectedStreamIndex: Int,
    activeRow: Int,
    listSelection: Int,
    resolving: Boolean,
    resolveMessage: String?,
    onSelectProvider: (Int) -> Unit,
    onSelectStream: (Int) -> Unit
) {
    if (mode == EmbedPanelMode.NONE) return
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
                    text = l("Opções", "Options"),
                    size = 18.sp,
                    weight = FontWeight.Bold,
                    maxLines = 1
                )
                AppText(
                    text = title ?: l("Ao vivo", "Live"),
                    size = 12.sp,
                    color = MultiFlixColors.TextSecondary,
                    maxLines = 1
                )
            }
            when (mode) {
                EmbedPanelMode.ROWS -> {
                    OptionValueRow(
                        label = l("Link", "Link"),
                        value = liveProviderLabel(providerIndex),
                        focused = activeRow == 0
                    )
                    OptionValueRow(
                        label = l("Stream", "Stream"),
                        value = when {
                            resolving -> l("A carregar…", "Loading…")
                            streams.isNotEmpty() -> liveStreamLabel(streams[selectedStreamIndex.coerceIn(0, streams.size - 1)])
                            else -> l("Sem streams", "No streams")
                        },
                        focused = activeRow == 1
                    )
                    if (!resolveMessage.isNullOrBlank()) {
                        AppText(
                            text = resolveMessage,
                            size = 12.sp,
                            color = MultiFlixColors.Error,
                            maxLines = 2
                        )
                    }
                    AppText(
                        text = l(
                            "Cima/Baixo: escolher · Esq/Dir: mudar · OK: lista · Voltar: fechar",
                            "Up/Down: choose · Left/Right: change · OK: list · Back: close"
                        ),
                        size = 11.sp,
                        color = MultiFlixColors.TextMuted,
                        maxLines = 1
                    )
                }
                EmbedPanelMode.LINKS, EmbedPanelMode.STREAMS -> {
                    val listState = rememberLazyListState()
                    val count = if (mode == EmbedPanelMode.LINKS) providers.size else streams.size
                    LaunchedEffect(mode, listSelection, count) {
                        if (count > 0) {
                            runCatching { listState.scrollToItem(listSelection.coerceIn(0, count - 1)) }
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (mode == EmbedPanelMode.LINKS) {
                            itemsIndexed(providers, key = { i, p -> "link:$i:${p.key}" }) { i, provider ->
                                val streamCount = provider.playableStreams.size
                                val subtitle = when {
                                    streamCount > 0 -> l("$streamCount streams", "$streamCount streams")
                                    provider.playable -> l("Streams disponíveis", "Streams available")
                                    else -> l("Sem streams", "No streams")
                                }
                                SelectableOptionRow(
                                    label = liveProviderLabel(i),
                                    subtitle = subtitle,
                                    selected = i == providerIndex,
                                    focused = i == listSelection,
                                    onClick = { onSelectProvider(i) }
                                )
                            }
                        } else {
                            itemsIndexed(streams, key = { i, s -> "stream:$i:${s.url}" }) { i, stream ->
                                SelectableOptionRow(
                                    label = liveStreamLabel(stream),
                                    subtitle = null,
                                    selected = i == selectedStreamIndex.coerceIn(0, (streams.size - 1).coerceAtLeast(0)),
                                    focused = i == listSelection,
                                    onClick = { onSelectStream(i) }
                                )
                            }
                        }
                    }
                    AppText(
                        text = l(
                            "Cima/Baixo: escolher · OK: abrir · Voltar: voltar",
                            "Up/Down: choose · OK: open · Back: back"
                        ),
                        size = 11.sp,
                        color = MultiFlixColors.TextMuted,
                        maxLines = 1
                    )
                }
                EmbedPanelMode.NONE -> Unit
            }
        }
    }
}

private fun providerLabelFor(index: Int): String = "Link ${index + 1}"

@Composable
private fun OptionValueRow(
    label: String,
    value: String,
    focused: Boolean
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) MultiFlixColors.SurfaceHigh else MultiFlixColors.SurfaceHigher.copy(alpha = 0.45f))
            .border(
                if (focused) 2.dp else 1.dp,
                if (focused) MultiFlixColors.Accent else MultiFlixColors.Outline.copy(alpha = 0.7f),
                shape
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppText(
            text = label,
            size = 12.sp,
            color = MultiFlixColors.TextSecondary,
            maxLines = 1
        )
        AppText(
            text = value,
            size = 15.sp,
            weight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        AppText(
            text = "‹ ›",
            size = 14.sp,
            color = if (focused) MultiFlixColors.Accent else MultiFlixColors.TextMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun SelectableOptionRow(
    label: String,
    subtitle: String?,
    selected: Boolean,
    focused: Boolean,
    onClick: () -> Unit
) {
    var rowFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { rowFocused = it.isFocused }
            .clip(shape)
            .background(
                if (focused || rowFocused) MultiFlixColors.SurfaceHigh
                else MultiFlixColors.SurfaceHigher.copy(alpha = 0.45f)
            )
            .border(
                if (focused || rowFocused) 2.dp else 1.dp,
                if (focused || rowFocused) MultiFlixColors.Accent else MultiFlixColors.Outline.copy(alpha = 0.7f),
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
                text = label,
                size = 13.sp,
                weight = FontWeight.SemiBold,
                maxLines = 1
            )
            if (!subtitle.isNullOrBlank()) {
                AppText(
                    text = subtitle,
                    size = 10.sp,
                    color = MultiFlixColors.TextMuted,
                    maxLines = 1
                )
            }
        }
        if (selected) {
            SmallBadge(
                text = l("Atual", "Current"),
                background = MultiFlixColors.Accent
            )
        }
    }
}

internal fun liveProviderLabel(index: Int): String = providerLabelFor(index)

internal fun liveStreamLabel(stream: LiveStream): String {
    val label = stream.label.ifBlank { l("Stream", "Stream") }
    return if (stream.quality.isNotBlank()) "$label · ${stream.quality}" else label
}
