package com.application.multiflix.ui.components

import com.application.multiflix.i18n.l
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.application.multiflix.domain.model.HealthStatus
import com.application.multiflix.domain.model.SourceHealth
import com.application.multiflix.ui.theme.MultiFlixColors

@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    maxWidth: Dp = 560.dp,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = if (dismissible) onDismiss else ({}),
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xE605070C))
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .width(maxWidth)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MultiFlixColors.SurfaceHigh)
                    .border(1.dp, MultiFlixColors.Outline, RoundedCornerShape(18.dp))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppText(text = title, size = 20.sp, weight = FontWeight.Bold, maxLines = 2)
                content()
            }
        }
    }
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    focusRequester: FocusRequester? = null,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(
            color = MultiFlixColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        ),
        cursorBrush = SolidColor(MultiFlixColors.Accent),
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onDone = {
                keyboard?.hide()
                focusManager.clearFocus()
                onImeAction?.invoke()
            },
            onGo = {
                keyboard?.hide()
                focusManager.clearFocus()
                onImeAction?.invoke()
            },
            onSearch = {
                keyboard?.hide()
                focusManager.clearFocus()
                onImeAction?.invoke()
            }
        ),
        modifier = modifier
            .height(46.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                    Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                    else -> false
                }
            },
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(MultiFlixColors.Surface)
                    .border(
                        if (focused) 2.dp else 1.dp,
                        if (focused) MultiFlixColors.Accent else MultiFlixColors.Outline,
                        shape
                    )
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        AppText(text = placeholder, color = MultiFlixColors.TextMuted, size = 13.sp, maxLines = 1)
                    }
                    innerTextField()
                }
            }
        }
    )
}

@Composable
fun AppTextArea(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    focusRequester: FocusRequester? = null
) {
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = false,
        maxLines = 10,
        textStyle = TextStyle(
            color = MultiFlixColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            lineHeight = 18.sp
        ),
        cursorBrush = SolidColor(MultiFlixColors.Accent),
        modifier = modifier
            .fillMaxWidth()
            .height(150.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                    Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                    else -> false
                }
            },
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(MultiFlixColors.Surface)
                    .border(
                        if (focused) 2.dp else 1.dp,
                        if (focused) MultiFlixColors.Accent else MultiFlixColors.Outline,
                        shape
                    )
                    .padding(12.dp)
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    AppText(text = placeholder, color = MultiFlixColors.TextMuted, size = 13.sp, maxLines = 2)
                }
                innerTextField()
            }
        }
    )
}

@Composable
fun HealthBadge(health: SourceHealth?, modifier: Modifier = Modifier) {
    val (label, color) = when (health?.status) {
        null -> l("Não testado", "Not tested") to MultiFlixColors.TextMuted
        HealthStatus.AVAILABLE -> l("Disponível", "Available") to MultiFlixColors.Success
        HealthStatus.DNS_ERROR -> l("DNS não encontrado", "DNS not found") to MultiFlixColors.Error
        HealthStatus.TLS_ERROR -> l("Erro de TLS", "TLS error") to MultiFlixColors.Error
        HealthStatus.TIMEOUT -> l("Tempo esgotado", "Timed out") to MultiFlixColors.Warning
        HealthStatus.FORBIDDEN -> l("Acesso negado (403)", "Access denied (403)") to MultiFlixColors.Error
        HealthStatus.NOT_FOUND -> l("Não encontrado (404)", "Not found (404)") to MultiFlixColors.Error
        HealthStatus.RATE_LIMITED -> l("Limite de acesso (429)", "Rate limit (429)") to MultiFlixColors.Warning
        HealthStatus.SERVER_ERROR -> l("Erro no servidor", "Server error") to MultiFlixColors.Error
        HealthStatus.UNEXPECTED_REDIRECT -> l("Redirecionamento inesperado", "Unexpected redirect") to MultiFlixColors.Error
        HealthStatus.INVALID_URL -> l("URL inválida", "Invalid URL") to MultiFlixColors.Error
        HealthStatus.UNEXPECTED_CONTENT -> l("Conteúdo inesperado", "Unexpected content") to MultiFlixColors.Warning
        HealthStatus.UNREACHABLE -> l("Sem conexão", "No connection") to MultiFlixColors.Error
        HealthStatus.HTTP_ERROR -> l("Erro HTTP", "HTTP error") to MultiFlixColors.Error
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        AppText(text = label, color = color, size = 11.sp, weight = FontWeight.SemiBold, maxLines = 1)
    }
}
