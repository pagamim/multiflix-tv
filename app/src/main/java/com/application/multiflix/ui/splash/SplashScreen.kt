package com.application.multiflix.ui.splash

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.application.multiflix.R
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Approved opening loading screen (State §48). Language-neutral: only "NN%" is shown.
private const val DESIGN_W = 1920f
private const val DESIGN_H = 1080f
private const val SPLASH_SECONDS = 3.0f

private val BgColor = Color(0xFF07090F)
private val BgDark = Color(0xFF03050A)
private val TrackColor = Color(0xFF1B2332)
private val TrackEdge = Color(0xFF283449)
private val Accent = Color(0xFFFF4D5E)
private val AccentDeep = Color(0xFFD92D43)
private val AccentWarm = Color(0xFFFFB35C)
private val TextPrimary = Color(0xFFF5F7FB)
private val TextSecondary = Color(0xFFA8B1C2)
private val Ink = Color(0xFF150608)
private val FillMid = Color(0xFFFF5A52)
private val TipColor = Color(0xFFFF8068)

private fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

private fun easeOutCubic(u: Float): Float {
    val v = clamp01(u)
    val inv = 1f - v
    return 1f - inv * inv * inv
}

private fun easeInOut(u: Float): Float {
    val v = clamp01(u)
    return v * v * (3f - 2f * v)
}

private fun easeOutBack(u: Float, s: Float = 1.3f): Float {
    val v = clamp01(u)
    val c3 = s + 1f
    val d = v - 1f
    return 1f + c3 * d * d * d + s * d * d
}

private fun progressAt(t: Float): Float {
    val u = clamp01((t - 0.48f) / (2.60f - 0.48f))
    return 0.25f * u + 0.75f * (u * u * (3f - 2f * u))
}

@Composable
fun MultiFlixSplash(
    versionName: String,
    isDevBuild: Boolean,
    onFinished: () -> Unit
) {
    var elapsed by remember { mutableFloatStateOf(0f) }
    val currentOnFinished = rememberUpdatedState(onFinished)
    val textMeasurer = rememberTextMeasurer()
    val brand = ImageBitmap.imageResource(R.drawable.ic_brand)
    val latoBlack = remember { FontFamily(Font(R.font.lato_black, FontWeight.Black)) }
    val latoBold = remember { FontFamily(Font(R.font.lato_bold, FontWeight.Bold)) }
    val layoutCache = remember { mutableMapOf<String, TextLayoutResult>() }

    LaunchedEffect(Unit) {
        var startNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (startNanos == 0L) startNanos = now
                elapsed = ((now - startNanos) / 1_000_000_000f).coerceAtMost(SPLASH_SECONDS)
            }
            if (elapsed >= SPLASH_SECONDS) {
                currentOnFinished.value()
                break
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val scale = min(size.width / DESIGN_W, size.height / DESIGN_H)
        val ox = (size.width - DESIGN_W * scale) * 0.5f
        val oy = (size.height - DESIGN_H * scale) * 0.5f
        val t = elapsed

        fun px(x: Float): Float = ox + x * scale
        fun py(y: Float): Float = oy + y * scale
        fun len(v: Float): Float = v * scale

        fun cachedLayout(key: String, produce: () -> TextLayoutResult): TextLayoutResult =
            layoutCache.getOrPut(key, produce)

        fun drawTextAt(
            key: String,
            text: String,
            leftX: Float,
            baselineY: Float,
            sizePx: Float,
            family: FontFamily,
            weight: FontWeight,
            color: Color,
            trackingPx: Float,
            alpha: Float,
            alignRight: Boolean = false
        ) {
            if (alpha <= 0.001f) return
            val layout = cachedLayout(key) {
                textMeasurer.measure(
                    text = text,
                    style = TextStyle(
                        color = color,
                        fontFamily = family,
                        fontWeight = weight,
                        fontSize = len(sizePx).toSp(),
                        letterSpacing = len(trackingPx).toSp()
                    ),
                    softWrap = false
                )
            }
            val x = if (alignRight) leftX - layout.size.width else leftX
            drawText(
                textLayoutResult = layout,
                color = color.copy(alpha = color.alpha * alpha),
                topLeft = Offset(x, baselineY - layout.firstBaseline)
            )
        }

        // --- background: #07090F + soft vignette -----------------------------
        drawRect(color = BgColor)
        drawRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to Color.Transparent,
                    0.42f to Color.Transparent,
                    0.72f to BgDark.copy(alpha = 0.16f),
                    1f to BgDark.copy(alpha = 0.46f)
                ),
                center = Offset(size.width * 0.5f, size.height * 0.5f),
                radius = size.maxDimension * 0.72f
            )
        )

        // --- background drifting glows ---------------------------------------
        fun glow(cx: Float, cy: Float, radiusPx: Float, color: Color, maxAlpha: Float) {
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to color.copy(alpha = maxAlpha),
                        0.28f to color.copy(alpha = maxAlpha * 0.48f),
                        0.55f to color.copy(alpha = maxAlpha * 0.14f),
                        0.80f to color.copy(alpha = maxAlpha * 0.025f),
                        1f to Color.Transparent
                    ),
                    center = Offset(px(cx), py(cy)),
                    radius = len(radiusPx)
                ),
                radius = len(radiusPx),
                center = Offset(px(cx), py(cy))
            )
        }
        glow(
            cx = 400f + 16f * sin(t * 0.6f),
            cy = 250f + 10f * kotlin.math.cos(t * 0.7f),
            radiusPx = 750f,
            color = Color(0xFF3A4CAA),
            maxAlpha = 26f / 255f
        )
        glow(
            cx = 960f + 24f * sin(t * 0.65f + 0.5f),
            cy = 400f + 12f * kotlin.math.cos(t * 0.8f),
            radiusPx = 850f,
            color = Accent,
            maxAlpha = (48f / 255f) * (0.90f + 0.10f * sin(2f * Math.PI.toFloat() * 0.40f * t + 1f))
        )
        glow(
            cx = 1430f + 24f * sin(t * 0.55f + 1.2f),
            cy = 825f + 14f * sin(t * 0.75f),
            radiusPx = 550f,
            color = AccentWarm,
            maxAlpha = (22f / 255f) * (0.90f + 0.10f * sin(2f * Math.PI.toFloat() * 0.35f * t + 2.1f))
        )

        val fade = if (t >= 2.74f) 1f - easeInOut(clamp01((t - 2.74f) / 0.26f)) else 1f

        // --- completion beat ring --------------------------------------------
        if (t >= 2.60f && t <= 2.99f) {
            val u = clamp01((t - 2.60f) / 0.38f)
            val diameter = 200f + 200f * easeOutCubic(u)
            val ringAlpha = 0.62f * Math.pow((1f - u).toDouble(), 1.6).toFloat() * fade
            if (ringAlpha > 0.001f) {
                drawCircle(
                    color = Accent.copy(alpha = ringAlpha),
                    radius = len(diameter * 0.5f),
                    center = Offset(px(960f), py(392f)),
                    style = Stroke(width = len(4f))
                )
            }
        }

        // --- icon halo + icon -------------------------------------------------
        val iconU = easeOutCubic((t - 0.05f) / 0.34f)
        val haloU = clamp01((t - 0.10f) / 0.55f)
        var haloK = easeOutCubic(haloU) * (0.92f + 0.08f * sin(2f * Math.PI.toFloat() * 0.5f * t))
        if (t >= 2.60f) haloK += 0.55f * exp(-(t - 2.60f) / 0.12f).toFloat()
        haloK = (haloK * fade).coerceAtMost(1f)
        if (haloK > 0.001f) {
            val haloR = len(330f)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Accent.copy(alpha = 0.44f * haloK),
                        0.45f to Accent.copy(alpha = 0.26f * haloK),
                        0.78f to Accent.copy(alpha = 0.06f * haloK),
                        1f to Color.Transparent
                    ),
                    center = Offset(px(960f), py(392f)),
                    radius = haloR
                ),
                radius = haloR,
                center = Offset(px(960f), py(392f))
            )
        }
        val scaleU = clamp01((t - 0.05f) / 0.62f)
        val iconScale = 0.88f + 0.12f * easeOutBack(scaleU, 1.2f)
        if (iconU > 0.001f) {
            val iconPx = len(176f * iconScale)
            val iconX = px(960f) - iconPx * 0.5f
            val iconY = py(392f) - iconPx * 0.5f
            drawImage(
                image = brand,
                dstOffset = androidx.compose.ui.unit.IntOffset(iconX.roundToInt(), iconY.roundToInt()),
                dstSize = androidx.compose.ui.unit.IntSize(iconPx.roundToInt(), iconPx.roundToInt()),
                alpha = iconU * fade,
                filterQuality = FilterQuality.High
            )
        }

        // --- wordmark: MULTIFLIX (white) + TV (warm) -------------------------
        val wordAlpha = easeOutCubic((t - 0.24f) / 0.40f) * fade
        if (wordAlpha > 0.001f) {
            val wordY = 16f * (1f - easeOutCubic((t - 0.24f) / 0.40f))
            val wordLayout = cachedLayout("wm:MULTIFLIX") {
                textMeasurer.measure(
                    text = "MULTIFLIX",
                    style = TextStyle(
                        color = TextPrimary,
                        fontFamily = latoBlack,
                        fontWeight = FontWeight.Black,
                        fontSize = len(78f).toSp(),
                        letterSpacing = len(10f).toSp()
                    ),
                    softWrap = false
                )
            }
            val tvLayout = cachedLayout("wm:TV") {
                textMeasurer.measure(
                    text = "TV",
                    style = TextStyle(
                        color = AccentWarm,
                        fontFamily = latoBlack,
                        fontWeight = FontWeight.Black,
                        fontSize = len(34f).toSp(),
                        letterSpacing = len(6f).toSp()
                    ),
                    softWrap = false
                )
            }
            val gap = len(28f)
            val totalW = wordLayout.size.width + gap + tvLayout.size.width
            val left = px(960f) - totalW * 0.5f
            val baseline = py(574f + wordY)
            drawText(
                textLayoutResult = wordLayout,
                color = TextPrimary.copy(alpha = wordAlpha),
                topLeft = Offset(left, baseline - wordLayout.firstBaseline)
            )
            drawText(
                textLayoutResult = tvLayout,
                color = AccentWarm.copy(alpha = wordAlpha),
                topLeft = Offset(left + wordLayout.size.width + gap, baseline - tvLayout.firstBaseline)
            )
        }

        // --- progress row: NN% + track + fill + shimmer + tip -----------------
        val rowAlpha = easeOutCubic((t - 0.38f) / 0.36f)
        val rowY = 10f * (1f - rowAlpha)
        if (rowAlpha > 0.001f) {
            val a = rowAlpha * fade
            val progress = progressAt(t)
            val percent = (progress * 100f).roundToInt().coerceIn(0, 100)
            drawTextAt(
                key = "pct:$percent",
                text = "$percent%",
                leftX = px(640f + 640f),
                baselineY = py(704f + rowY),
                sizePx = 20f,
                family = latoBold,
                weight = FontWeight.Bold,
                color = TextSecondary,
                trackingPx = 1f,
                alpha = a,
                alignRight = true
            )

            val barLeft = px(640f)
            val barTop = py(728f + rowY)
            val barWidth = len(640f)
            val barHeight = len(10f)
            val radius = CornerRadius(barHeight * 0.5f, barHeight * 0.5f)
            drawRoundRect(
                color = TrackColor.copy(alpha = a),
                topLeft = Offset(barLeft, barTop),
                size = Size(barWidth, barHeight),
                cornerRadius = radius
            )
            drawRoundRect(
                color = TrackEdge.copy(alpha = a),
                topLeft = Offset(barLeft, barTop),
                size = Size(barWidth, barHeight),
                cornerRadius = radius,
                style = Stroke(width = len(1f).coerceAtLeast(1f))
            )

            val fillPx = (640f * progress).roundToInt().toFloat()
            if (fillPx >= 1f) {
                val fillW = len(fillPx)
                val fillPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = barLeft,
                            top = barTop,
                            right = barLeft + fillW,
                            bottom = barTop + barHeight,
                            cornerRadius = radius
                        )
                    )
                }
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0f to AccentDeep,
                            0.35f to Accent,
                            0.72f to FillMid,
                            1f to AccentWarm
                        ),
                        start = Offset(barLeft, barTop),
                        end = Offset(barLeft + barWidth, barTop)
                    ),
                    topLeft = Offset(barLeft, barTop),
                    size = Size(fillW, barHeight),
                    cornerRadius = radius,
                    alpha = a
                )

                if (fillPx < 639f && t >= 0.72f && t < 2.60f) {
                    val su = ((t - 0.72f) % 1.02f) / 1.02f
                    val sx = -160f + su * (640f + 320f)
                    val bandHalf = len(80f)
                    val bandCenter = px(sx)
                    clipPath(fillPath) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Transparent,
                                    0.5f to Color.White.copy(alpha = 0.22f * a),
                                    1f to Color.Transparent
                                ),
                                startX = bandCenter - bandHalf,
                                endX = bandCenter + bandHalf
                            ),
                            topLeft = Offset(bandCenter - bandHalf, barTop),
                            size = Size(bandHalf * 2f, barHeight)
                        )
                    }
                }

                if (fillPx < 639f) {
                    val k = clamp01(fillPx / 14f) * clamp01((640f - fillPx) / 42f) *
                        (0.80f + 0.20f * sin(2f * Math.PI.toFloat() * 1.7f * t)) * a
                    if (k > 0.001f) {
                        val tipCenter = Offset(barLeft + fillW, barTop + barHeight * 0.5f)
                        val tipR = len(55f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0f to TipColor.copy(alpha = 0.90f * k),
                                    0.55f to TipColor.copy(alpha = 0.40f * k),
                                    1f to Color.Transparent
                                ),
                                center = tipCenter,
                                radius = tipR
                            ),
                            radius = tipR,
                            center = tipCenter
                        )
                    }
                }
            }
        }

        // --- DEV badge: amber pill top-right with versionName ----------------
        if (isDevBuild) {
            val badgeAlpha = easeOutCubic((t - 0.35f) / 0.40f)
            if (badgeAlpha > 0.001f) {
                val a = badgeAlpha * fade
                val devLayout = cachedLayout("badge:DEV") {
                    textMeasurer.measure(
                        text = "DEV",
                        style = TextStyle(
                            color = Ink,
                            fontFamily = latoBlack,
                            fontWeight = FontWeight.Black,
                            fontSize = len(21f).toSp(),
                            letterSpacing = len(3f).toSp()
                        ),
                        softWrap = false
                    )
                }
                val verLayout = cachedLayout("badge:VER:$versionName") {
                    textMeasurer.measure(
                        text = versionName,
                        style = TextStyle(
                            color = Ink,
                            fontFamily = latoBold,
                            fontWeight = FontWeight.Bold,
                            fontSize = len(18f).toSp(),
                            letterSpacing = len(0.5f).toSp()
                        ),
                        softWrap = false
                    )
                }
                val pad = 24f
                val gap = 14f
                val dividerW = 2f
                val badgeH = 48f
                val totalDesignW = ceil(
                    pad + (devLayout.size.width / scale) + gap + dividerW + gap +
                        (verLayout.size.width / scale) + pad
                )
                val by = -12f * (1f - badgeAlpha)
                val left = px(1810f - totalDesignW)
                val top = py(84f + by)
                val badgeW = len(totalDesignW)
                val badgeHpx = len(badgeH)
                val badgeRadius = CornerRadius(badgeHpx * 0.5f, badgeHpx * 0.5f)
                drawRoundRect(
                    color = AccentWarm.copy(alpha = a),
                    topLeft = Offset(left, top),
                    size = Size(badgeW, badgeHpx),
                    cornerRadius = badgeRadius
                )
                val baseline = top + len(32f)
                val devLeft = left + len(pad)
                drawText(
                    textLayoutResult = devLayout,
                    color = Ink.copy(alpha = a),
                    topLeft = Offset(devLeft, baseline - devLayout.firstBaseline)
                )
                val divLeft = devLeft + devLayout.size.width + len(gap)
                drawRect(
                    color = Ink.copy(alpha = (115f / 255f) * a),
                    topLeft = Offset(divLeft, top + len(14f)),
                    size = Size(len(dividerW).coerceAtLeast(1f), len(19f))
                )
                val verLeft = divLeft + len(dividerW) + len(gap)
                drawText(
                    textLayoutResult = verLayout,
                    color = Ink.copy(alpha = a),
                    topLeft = Offset(verLeft, baseline - verLayout.firstBaseline)
                )
            }
        }
    }
}
