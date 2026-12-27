package com.application.multiflix.ui.player

import com.application.multiflix.i18n.l
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.application.multiflix.domain.model.PlaybackAction
import com.application.multiflix.ui.components.AppButton
import com.application.multiflix.ui.components.AppText
import com.application.multiflix.ui.components.ButtonStyle
import com.application.multiflix.ui.components.FocusOnEnter
import com.application.multiflix.ui.theme.MultiFlixColors

/**
 * Native Media3 screen for a future source that explicitly authorises native playback.
 * MultiFlix never returns NativePlayback, so this screen is not reachable with the default source.
 */
@Composable
fun NativePlayerScreen(
    action: PlaybackAction.NativePlayback,
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    val context = LocalContext.current
    val exoPlayer = remember(action.mediaUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(action.mediaUri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }
    Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(MultiFlixColors.BackgroundElevated)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val closeFocus = remember { androidx.compose.ui.focus.FocusRequester() }
            FocusOnEnter(closeFocus, delayMs = 140)
            AppButton(
                text = l("Fechar", "Close"),
                onClick = onClose,
                style = ButtonStyle.SECONDARY,
                focusRequester = closeFocus
            )
            AppText(
                text = action.title,
                size = 14.sp,
                weight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 12.dp),
                maxLines = 1
            )
        }
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            update = { view -> view.player = exoPlayer }
        )
    }
}
