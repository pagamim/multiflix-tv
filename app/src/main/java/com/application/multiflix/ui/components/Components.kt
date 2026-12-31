package com.application.multiflix.ui.components

import com.application.multiflix.i18n.l
import com.application.multiflix.i18n.localizeBadgeLabel
import com.application.multiflix.i18n.localizeSourceCountLabel
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text as TvText
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.application.multiflix.domain.model.Collection
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.ui.theme.MultiFlixColors
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MultiFlixColors.TextPrimary,
    size: TextUnit = 14.sp,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    letterSpacing: TextUnit = TextUnit.Unspecified
) {
    TvText(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = size,
        fontWeight = weight,
        maxLines = maxLines,
        minLines = minLines,
        overflow = overflow,
        textAlign = textAlign,
        lineHeight = lineHeight,
        letterSpacing = letterSpacing
    )
}

enum class ButtonStyle { PRIMARY, SECONDARY, DANGER, GHOST }

@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: ButtonStyle = ButtonStyle.SECONDARY,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    onFocusedChange: ((Boolean) -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val focusReveal = LocalFocusReveal.current
    val scale by animateFloatAsState(if (focused) 1.04f else 1f, tween(140), label = "buttonScale")
    val normalBg = when (style) {
        ButtonStyle.PRIMARY -> MultiFlixColors.Accent
        ButtonStyle.SECONDARY -> MultiFlixColors.SurfaceHigh
        ButtonStyle.DANGER -> MultiFlixColors.Error.copy(alpha = 0.16f)
        ButtonStyle.GHOST -> Color.Transparent
    }
    val focusedBg = when (style) {
        ButtonStyle.PRIMARY -> MultiFlixColors.TextPrimary
        ButtonStyle.SECONDARY -> MultiFlixColors.Accent
        ButtonStyle.DANGER -> MultiFlixColors.Error
        ButtonStyle.GHOST -> MultiFlixColors.SurfaceHigh
    }
    val normalFg = when (style) {
        ButtonStyle.PRIMARY -> Color.White
        ButtonStyle.SECONDARY -> MultiFlixColors.TextPrimary
        ButtonStyle.DANGER -> MultiFlixColors.Error
        ButtonStyle.GHOST -> MultiFlixColors.TextSecondary
    }
    val focusedFg = when (style) {
        ButtonStyle.PRIMARY -> MultiFlixColors.Background
        ButtonStyle.SECONDARY -> Color.White
        ButtonStyle.DANGER -> MultiFlixColors.Ink
        ButtonStyle.GHOST -> MultiFlixColors.TextPrimary
    }
    val container by animateColorAsState(if (focused) focusedBg else normalBg, tween(140), label = "buttonBg")
    val content by animateColorAsState(if (focused) focusedFg else normalFg, tween(140), label = "buttonFg")
    val shape = RoundedCornerShape(12.dp)
    val borderColor = when {
        !enabled -> MultiFlixColors.Outline.copy(alpha = 0.4f)
        focused -> if (style == ButtonStyle.PRIMARY || style == ButtonStyle.SECONDARY) Color.White else MultiFlixColors.Accent
        style == ButtonStyle.GHOST -> Color.Transparent
        style == ButtonStyle.PRIMARY -> MultiFlixColors.Accent
        else -> MultiFlixColors.Outline
    }
    val disabledModifier = if (enabled) Modifier else Modifier
    Row(
        modifier = modifier
            .then(disabledModifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                val nowFocused = it.isFocused && enabled
                focused = nowFocused
                focusReveal?.onChildFocused(nowFocused)
                onFocusedChange?.invoke(nowFocused)
            }
            .clip(shape)
            .background(if (enabled) container else MultiFlixColors.Surface.copy(alpha = 0.45f))
            .border(if (focused) 2.dp else 1.dp, borderColor, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) content else MultiFlixColors.TextMuted.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
        }
        AppText(
            text = text,
            color = if (enabled) content else MultiFlixColors.TextMuted.copy(alpha = 0.5f),
            size = 13.sp,
            weight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun AppIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.GHOST,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    size: Dp = 42.dp,
    onFocusedChange: ((Boolean) -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val focusReveal = LocalFocusReveal.current
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, tween(140), label = "iconButtonScale")
    val container = when {
        focused -> if (style == ButtonStyle.PRIMARY) MultiFlixColors.TextPrimary else MultiFlixColors.Accent
        style == ButtonStyle.PRIMARY -> MultiFlixColors.Accent
        else -> MultiFlixColors.SurfaceHigh
    }
    val content = when {
        focused -> if (style == ButtonStyle.PRIMARY) MultiFlixColors.Background else Color.White
        style == ButtonStyle.PRIMARY -> Color.White
        else -> MultiFlixColors.TextPrimary
    }
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                val nowFocused = it.isFocused && enabled
                focused = nowFocused
                focusReveal?.onChildFocused(nowFocused)
                onFocusedChange?.invoke(nowFocused)
            }
            .clip(CircleShape)
            .background(if (enabled) container else MultiFlixColors.Surface.copy(alpha = 0.4f))
            .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else MultiFlixColors.Outline.copy(alpha = 0.7f), CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) content else MultiFlixColors.TextMuted.copy(alpha = 0.5f),
            modifier = Modifier.size(size * 0.48f)
        )
    }
}

@Composable
fun AppChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    onFocusedChange: ((Boolean) -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val focusReveal = LocalFocusReveal.current
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, tween(130), label = "chipScale")
    val shape = RoundedCornerShape(999.dp)
    val background = when {
        focused -> MultiFlixColors.TextPrimary
        selected -> MultiFlixColors.Accent.copy(alpha = 0.2f)
        else -> MultiFlixColors.SurfaceHigh
    }
    val foreground = when {
        focused -> MultiFlixColors.Background
        selected -> MultiFlixColors.AccentWarm
        else -> MultiFlixColors.TextSecondary
    }
    val borderColor = when {
        focused -> Color.White
        selected -> MultiFlixColors.Accent.copy(alpha = 0.8f)
        else -> MultiFlixColors.Outline
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                val nowFocused = it.isFocused && enabled
                focused = nowFocused
                focusReveal?.onChildFocused(nowFocused)
                onFocusedChange?.invoke(nowFocused)
            }
            .clip(shape)
            .background(if (enabled) background else MultiFlixColors.Surface.copy(alpha = 0.4f))
            .border(if (focused) 2.dp else 1.dp, borderColor, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 15.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        AppText(
            text = text,
            color = if (enabled) foreground else MultiFlixColors.TextMuted.copy(alpha = 0.5f),
            size = 12.sp,
            weight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun RatingPill(
    rating: Double,
    modifier: Modifier = Modifier
) {
    val text = formatRating(rating)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Color(0xCC05070C))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = MultiFlixColors.AccentWarm,
            modifier = Modifier.size(11.dp)
        )
        AppText(text = text, size = 11.sp, weight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}

@Composable
fun SmallBadge(text: String, modifier: Modifier = Modifier, background: Color = MultiFlixColors.Accent) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        AppText(text = text.uppercase(Locale("pt", "BR")), size = 9.sp, weight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TileCard(
    title: String,
    subtitle: String?,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    rating: Double? = null,
    topBadge: String? = null,
    bottomBadge: String? = null,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    aspectRatio: Float = 2f / 3f
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.055f else 1f, tween(150), label = "tileScale")
    val borderColor by animateColorAsState(
        if (focused) MultiFlixColors.Accent else Color.Transparent,
        tween(150),
        label = "tileBorder"
    )
    val shape = RoundedCornerShape(12.dp)
    val interaction = remember { MutableInteractionSource() }
    val context = LocalContext.current
    val imageModel = remember(imageUrl) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .crossfade(true)
            .build()
    }
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onLongClick = onLongClick,
            onClick = onClick
        )
    } else {
        Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onClick = onClick
        )
    }

    Column(
        modifier = modifier
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .clip(RoundedCornerShape(14.dp))
            .background(if (focused) MultiFlixColors.SurfaceHigh else MultiFlixColors.Surface.copy(alpha = 0.55f))
            .padding(4.dp)
            .then(clickModifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .clip(shape)
                .background(MultiFlixColors.SurfaceHigh)
        ) {
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageModel,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(MultiFlixColors.SurfaceHigher, MultiFlixColors.Surface)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AppText(
                        text = title.take(2).uppercase(Locale("pt", "BR")),
                        size = 28.sp,
                        weight = FontWeight.Black,
                        color = MultiFlixColors.TextMuted
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.55f to Color.Transparent,
                            1f to Color(0xCC05070C)
                        )
                    )
            )
            if (rating != null) {
                RatingPill(
                    rating = rating,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp)
                )
            }
            if (!topBadge.isNullOrBlank()) {
                SmallBadge(
                    text = topBadge,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                )
            }
            if (!bottomBadge.isNullOrBlank()) {
                AppText(
                    text = bottomBadge,
                    color = Color.White,
                    size = 10.sp,
                    weight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xCC05070C))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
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
            // Fixed text area (2 title lines + 1 subtitle line) on every tile, so all tiles
            // have the same height and rows never change height while the focus moves.
            AppText(
                text = title,
                size = 13.sp,
                weight = FontWeight.SemiBold,
                color = MultiFlixColors.TextPrimary,
                maxLines = 2,
                minLines = 2,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(2.dp))
            AppText(
                text = subtitle?.takeIf { it.isNotBlank() } ?: " ",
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

/** Loading placeholder with exactly the same size as [PosterCard], so a row keeps its height
 *  when its content arrives (no layout jump). Not focusable. */
@Composable
fun PosterPlaceholder(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MultiFlixColors.Surface.copy(alpha = 0.55f))
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .background(MultiFlixColors.SurfaceHigh)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 7.dp)
        ) {
            AppText(text = " ", size = 13.sp, weight = FontWeight.SemiBold, maxLines = 2, minLines = 2, lineHeight = 16.sp)
            Spacer(Modifier.height(2.dp))
            AppText(text = " ", size = 11.sp, weight = FontWeight.Medium, maxLines = 1, minLines = 1, lineHeight = 14.sp)
        }
    }
}

@Composable
fun PosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    metaOverride: String? = null,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null
) {
    val subtitle = metaOverride ?: item.episodeLabel?.takeIf { it.isNotBlank() } ?: listOfNotNull(
        item.year?.toString(),
        when (item.type) {
            MediaType.SERIES -> l("Série", "Series")
            MediaType.MOVIE -> l("Filme", "Movie")
            else -> null
        }
    ).joinToString(" · ").takeIf { it.isNotBlank() }
    TileCard(
        title = item.title,
        subtitle = subtitle,
        imageUrl = item.posterUrl ?: item.backdropUrl,
        onClick = onClick,
        modifier = modifier,
        onLongClick = onLongClick,
        rating = item.rating,
        topBadge = localizeBadgeLabel(item.badge),
        focusRequester = focusRequester,
        onFocused = onFocused
    )
}

@Composable
fun CollectionCard(
    collection: Collection,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null
) {
    TileCard(
        title = collection.title,
        subtitle = localizeSourceCountLabel(collection.countLabel),
        imageUrl = collection.posterUrl,
        onClick = onClick,
        modifier = modifier,
        focusRequester = focusRequester,
        onFocused = onFocused,
        bottomBadge = l("Coleção", "Collection")
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null
) {
    var focused by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var fieldFocused by remember { mutableStateOf(false) }
    var keyboardWasShown by remember { mutableStateOf(false) }
    val imeVisible = WindowInsets.isImeVisible
    val localFocus = remember { FocusRequester() }
    val nodeFocus = focusRequester ?: localFocus
    val fieldFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(12.dp)
    val active = focused || editing

    fun stopEditing() {
        editing = false
        fieldFocused = false
        keyboard?.hide()
        runCatching { nodeFocus.requestFocus() }
    }

    LaunchedEffect(editing) {
        if (editing) {
            fieldFocused = false
            // The text field enters composition on this change. Request focus after
            // it is attached, so the on-screen keyboard opens only on OK/Enter/click.
            for (attempt in 1..6) {
                delay(40)
                if (runCatching { fieldFocus.requestFocus() }.isSuccess) break
            }
            keyboard?.show()
        }
    }

    // When the on-screen keyboard is closed with Back, leave edit mode and give the
    // normal D-pad focus back to the search bar.
    LaunchedEffect(editing, imeVisible, fieldFocused) {
        if (!editing) {
            keyboardWasShown = false
            return@LaunchedEffect
        }
        if (imeVisible) {
            keyboardWasShown = true
        } else if (keyboardWasShown && fieldFocused) {
            stopEditing()
        }
    }

    // The search bar is a normal focusable control. The text field (and the on-screen
    // keyboard) only start after OK/Enter or a click on the bar, not when focus arrives.
    Box(
        modifier = modifier
            .height(44.dp)
            .focusRequester(nodeFocus)
            .onFocusChanged {
                if (!editing) {
                    focused = it.isFocused
                } else if (it.isFocused) {
                    focused = true
                }
            }
            .clip(shape)
            .background(MultiFlixColors.Surface)
            .border(if (active) 2.dp else 1.dp, if (active) MultiFlixColors.Accent else MultiFlixColors.Outline, shape)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (editing) return@onPreviewKeyEvent false
                val ok = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
                if (!ok) return@onPreviewKeyEvent false
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        editing = true
                        true
                    }
                    KeyEventType.KeyUp -> true
                    else -> false
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button
            ) { if (!editing) editing = true }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = if (active) MultiFlixColors.Accent else MultiFlixColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (editing) {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = MultiFlixColors.TextPrimary,
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(MultiFlixColors.Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            onSearch()
                            stopEditing()
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(fieldFocus)
                            .onFocusChanged { state ->
                                if (state.isFocused) {
                                    fieldFocused = true
                                } else {
                                    // Ignore the initial false event when the field is created;
                                    // only a real focus loss ends editing.
                                    if (fieldFocused && editing) {
                                        editing = false
                                        focused = false
                                        keyboard?.hide()
                                    }
                                    fieldFocused = false
                                }
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    (event.key == Key.Back || event.key == Key.Escape)
                                ) {
                                    stopEditing()
                                    true
                                } else {
                                    false
                                }
                            }
                    )
                } else {
                    AppText(
                        text = value.ifEmpty { placeholder },
                        color = if (value.isEmpty()) MultiFlixColors.TextMuted else MultiFlixColors.TextPrimary,
                        size = 14.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun LoadingState(
    message: String = l("Carregando…", "Loading…"),
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CircularProgressIndicator(color = MultiFlixColors.Accent, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
            AppText(text = message, color = MultiFlixColors.TextSecondary, size = 13.sp, weight = FontWeight.Medium)
        }
    }
}

@Composable
fun ErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    retryFocusRequester: FocusRequester? = null
) {
    Box(modifier = modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.width(560.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MultiFlixColors.Error,
                modifier = Modifier.size(40.dp)
            )
            AppText(text = title, size = 22.sp, weight = FontWeight.Bold, textAlign = TextAlign.Center)
            AppText(
                text = message,
                size = 14.sp,
                color = MultiFlixColors.TextSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
            if (onRetry != null) {
                Spacer(Modifier.height(4.dp))
                AppButton(
                    text = l("Tentar de novo", "Try again"),
                    onClick = onRetry,
                    icon = Icons.Filled.Refresh,
                    style = ButtonStyle.PRIMARY,
                    focusRequester = retryFocusRequester
                )
            }
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    actionFocusRequester: FocusRequester? = null
) {
    Box(modifier = modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.width(520.dp)
        ) {
            AppText(text = title, size = 22.sp, weight = FontWeight.Bold, textAlign = TextAlign.Center)
            AppText(text = message, size = 14.sp, color = MultiFlixColors.TextSecondary, textAlign = TextAlign.Center, lineHeight = 20.sp)
            if (actionText != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                AppButton(text = actionText, onClick = onAction, style = ButtonStyle.PRIMARY, focusRequester = actionFocusRequester)
            }
        }
    }
}

@Composable
fun SnackbarMessage(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (message == null) return
    LaunchedEffect(message) {
        delay(2600)
        onDismiss()
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MultiFlixColors.SurfaceHigher)
            .border(1.dp, MultiFlixColors.Accent.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppText(text = message, size = 13.sp, weight = FontWeight.SemiBold, color = MultiFlixColors.TextPrimary, maxLines = 2)
    }
}

fun formatRating(rating: Double): String = String.format(Locale("pt", "BR"), "%.1f", rating)

fun String.toInitials(): String =
    trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
