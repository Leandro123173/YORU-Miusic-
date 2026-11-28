// LegacyLiquidGlass.kt

package com.mochyy.mochymusic.ui.component

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.ChromeGlassStyle
import com.mochyy.mochymusic.constants.ChromeGlassStyleKey
import com.mochyy.mochymusic.constants.DefaultLiquidGlassIntensity
import com.mochyy.mochymusic.constants.LiquidGlassIntensityKey
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference

/*
 * Liquid glass for phones older than Android 13 (made with Android 10 in mind).
 *
 * The real liquid glass (LiquidGlass.kt) is an AGSL shader, and AGSL only exists from Android 13, so
 * on older phones the bars used to fall back to the plain dark frost. This is a look-alike that
 * uses nothing but gradients and strokes, which every Android version can draw:
 *   - a lighter, see-through body that is brighter at the top, like a lit pane of glass
 *   - a thick, bevelled edge (a few soft rings fading inwards) that stands in for the lens bend
 *   - a thin cyan / pink fringe on the edge that stands in for the colour split
 *   - a bright rim at the top left and a fainter one at the bottom right (drawLiquidRim)
 *   - a small bright streak just under the top edge, the "wet" highlight
 * What it cannot do on Android 10 is blur or bend what is really behind the bar, because the phone
 * has no way to do that cheaply before Android 12 (RenderEffect) and Android 13 (AGSL). From
 * Android 12 the real blur is kept under it.
 */

/** true when the bars should use the look-alike: liquid glass is switched on but this phone can't run the shader */
@Composable
internal fun rememberLegacyLiquidActive(): Boolean {
    val (style) = rememberEnumPreference(ChromeGlassStyleKey, defaultValue = ChromeGlassStyle.LIQUID)
    return style == ChromeGlassStyle.LIQUID && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
}

// below android 12 there is no blur at all, so the body has to stay darker or the icons get lost over a busy page
private const val BodyAlphaNoBlur = 0.58f
private const val BodyAlphaBlur = 0.36f

// the soft blur of android 12 and 12L, lighter than the frost's so the edge still reads as glass
private const val LegacyLiquidBlur = 18f

private val MiniPlayerCorner = 20.dp

/**
 * The bars' glass while liquid glass is on and the phone is older than Android 13. Same slot as
 * [FrostedChromeGlass] fills; the parent has to clip it to the bar's shape, like the frost.
 */
@Composable
internal fun LegacyLiquidChromeGlass(
    state: GlassState,
    pureBlack: Boolean,
    accentWash: (() -> Color)?,
    modifier: Modifier = Modifier,
    // the mini player's corners are a fixed 20dp, the two bars are full stadiums
    surface: ChromeSurface = ChromeSurface.NavBar,
) {
    val (intensityPref) = rememberPreference(LiquidGlassIntensityKey, defaultValue = DefaultLiquidGlassIntensity)
    val intensity = intensityPref.coerceIn(0f, 1f)
    val look = remember(intensity) { LiquidLook(intensity) }
    val chrome = if (pureBlack) Color.Black else GlassChromeColor
    val hasBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(modifier = modifier) {
        GlassPillBackground(
            state = state,
            blurRadius = { LegacyLiquidBlur },
            tint = chrome.copy(alpha = if (hasBlur) BodyAlphaBlur else BodyAlphaNoBlur),
            // on android 12 the blurred app is drawn over this; below it there is no app to draw, so the body is the tint alone
            foundationColor = if (hasBlur) chrome else null,
            accentWash = accentWash,
            tileMode = android.graphics.Shader.TileMode.CLAMP,
            bleed = false,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val corner = if (surface == ChromeSurface.MiniPlayer) MiniPlayerCorner.toPx() else size.height / 2f
            drawLegacyLiquidGlass(look, corner)
        }
    }
}

/**
 * Everything that makes the plain fill look like glass, drawn over a rounded bar the size of this
 * scope. Gradients only, so it costs next to nothing.
 */
internal fun DrawScope.drawLegacyLiquidGlass(look: LiquidLook, cornerPx: Float) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val k = 0.5f + look.intensity
    val corner = cornerPx.coerceAtMost(minOf(h, w) / 2f)
    val dp = 1.dp.toPx()

    // 1. the body: lit from the top, a little clearer at the bottom
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.16f * k),
            0.45f to Color.White.copy(alpha = 0.04f * k),
            1f to Color.White.copy(alpha = 0.07f * k),
        ),
        size = size,
        cornerRadius = CornerRadius(corner),
    )

    // 2. the thick edge: rings that start bright at the border and fade inwards, the lens bend
    val rings = floatArrayOf(0.13f, 0.085f, 0.05f, 0.025f)
    var inset = 0f
    for (alpha in rings) {
        val ringWidth = 2.2f * dp
        val half = ringWidth / 2f
        val offset = inset + half
        val ringSize = Size(w - offset * 2f, h - offset * 2f)
        if (ringSize.width > 0f && ringSize.height > 0f) {
            drawRoundRect(
                brush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = alpha * k * 1.5f),
                    0.5f to Color.White.copy(alpha = alpha * k * 0.55f),
                    1f to Color.White.copy(alpha = alpha * k),
                    start = Offset.Zero,
                    end = Offset(w, h),
                ),
                topLeft = Offset(offset, offset),
                size = ringSize,
                cornerRadius = CornerRadius((corner - offset).coerceAtLeast(0f)),
                style = Stroke(ringWidth),
            )
        }
        inset += ringWidth * 0.9f
    }

    // 3. the sheen across the face and the bright line along the edge, the same as the lyrics and queue cards get
    drawLiquidRim(look, Offset.Zero, size, corner)

    // 4. the colour fringe: cyan on the lit side, pink on the far one, hugging the inside of the rim
    val fringeWidth = 1.1f * dp
    val fringeOffset = 1.8f * dp
    val fringeSize = Size(w - fringeOffset * 2f, h - fringeOffset * 2f)
    if (fringeSize.width > 0f && fringeSize.height > 0f) {
        drawRoundRect(
            brush = Brush.linearGradient(
                0f to Color(0xFF86E8FF).copy(alpha = 0.34f * look.intensity.coerceAtLeast(0.25f)),
                0.4f to Color.Transparent,
                0.6f to Color.Transparent,
                1f to Color(0xFFFF8FD6).copy(alpha = 0.28f * look.intensity.coerceAtLeast(0.25f)),
                start = Offset.Zero,
                end = Offset(w, h),
            ),
            topLeft = Offset(fringeOffset, fringeOffset),
            size = fringeSize,
            cornerRadius = CornerRadius((corner - fringeOffset).coerceAtLeast(0f)),
            style = Stroke(fringeWidth),
        )
    }

    // 5. the wet highlight: a short bright streak just under the top edge, fading out at both ends
    val streakHeight = (h * 0.07f).coerceIn(1.5f * dp, 3.5f * dp)
    val streakInsetX = corner * 0.85f
    val streakWidth = w - streakInsetX * 2f
    if (streakWidth > 0f) {
        drawRoundRect(
            brush = Brush.horizontalGradient(
                0f to Color.Transparent,
                0.25f to Color.White.copy(alpha = (0.30f * k).coerceAtMost(0.7f)),
                0.75f to Color.White.copy(alpha = (0.18f * k).coerceAtMost(0.5f)),
                1f to Color.Transparent,
                startX = streakInsetX,
                endX = streakInsetX + streakWidth,
            ),
            topLeft = Offset(streakInsetX, 3.2f * dp),
            size = Size(streakWidth, streakHeight),
            cornerRadius = CornerRadius(streakHeight / 2f),
        )
    }
}
