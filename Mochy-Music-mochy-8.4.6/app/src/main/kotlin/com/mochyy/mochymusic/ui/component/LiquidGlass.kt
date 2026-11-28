// LiquidGlass.kt

package com.mochyy.mochymusic.ui.component

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.ChromeGlassStyle
import com.mochyy.mochymusic.constants.ChromeGlassStyleKey
import com.mochyy.mochymusic.constants.DefaultLiquidGlassIntensity
import com.mochyy.mochymusic.constants.LiquidGlassIntensityKey
import com.mochyy.mochymusic.modules.skin.ActiveGlass
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference

/*
 * Liquid glass.
 *
 * The nav bar, the wide bar and the mini player already draw their glass through the same path a
 * look module's glass does (ModuleChromeGlass: what's under the bar, blurred, then an agsl shader
 * over it). Liquid glass is one more shader for that path, built into the app, so those three
 * bars get it from a single switch (ChromeGlassStyle.LIQUID, set in Customise > Liquid glass).
 *
 * The shader treats the bar as a thick lens: near the edge the picture behind it is pulled in
 * from outside the bar (the bending), the red, green and blue are bent a hair apart (dispersion),
 * and a thin bright line runs along the edge, brightest where the edge faces the top left (the
 * specular rim). The lit tab's pill is drawn by the shader too, as a smaller drop of the same glass.
 *
 * AGSL needs android 13. Older phones keep the frosted glass, and surfaces that draw their own fill
 * (the lyrics and queue cards, the floating bubble) use [drawLiquidRim], which is plain gradients and
 * works everywhere.
 */

// the agsl, using mochy's glass uniforms (see glassEffect in ModuleGlass.kt) plus "intensity"
private const val LiquidGlassAgsl = """
uniform shader content;
uniform float2 size;
uniform float margin;
uniform float radius;
uniform float density;
uniform float quality;
uniform float intensity;
layout(color) uniform half4 chrome;
uniform float4 pill;
uniform float pillShown;
uniform float pillLift;

// distance to a rounded box centred on the origin: negative inside, positive outside
float sdBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;
}

float barSdf(float2 p) {
    return sdBox(p - size * 0.5, size * 0.5 - float2(margin), radius);
}

// which way the edge faces, pointing out of the glass
float2 barNormal(float2 p) {
    float e = 1.0;
    float2 g = float2(
        barSdf(p + float2(e, 0.0)) - barSdf(p - float2(e, 0.0)),
        barSdf(p + float2(0.0, e)) - barSdf(p - float2(0.0, e)));
    float l = length(g);
    return l > 0.0001 ? g / l : float2(0.0, -1.0);
}

half4 main(float2 p) {
    float d = barSdf(p);
    float cover = clamp(0.5 - d, 0.0, 1.0);
    if (cover <= 0.0) return half4(0.0);

    float depth = max(-d, 0.0);
    // the band along the edge that bends, and how far it pulls the picture
    float band = (10.0 + 12.0 * intensity) * density;
    float edge = clamp(1.0 - depth / band, 0.0, 1.0);
    float bend = edge * edge * (4.0 + 22.0 * intensity) * density;
    float2 n = barNormal(p);

    float4 c;
    if (quality > 0.5) {
        float spread = 0.10 * intensity;
        c.r = float(content.eval(p + n * bend * (1.0 + spread)).r);
        c.g = float(content.eval(p + n * bend).g);
        c.b = float(content.eval(p + n * bend * (1.0 - spread)).b);
        c.a = float(content.eval(p + n * bend).a);
    } else {
        c = float4(content.eval(p + n * bend));
    }

    // the picture over the chrome colour, then tinted: lightly on dark pages, more over bright ones so the icons keep reading
    float3 tint = float3(chrome.rgb);
    float3 base = c.rgb + tint * (1.0 - c.a);
    float luma = dot(base, float3(0.299, 0.587, 0.114));
    float3 col = mix(base, tint, 0.10 + 0.18 * smoothstep(0.35, 0.9, luma));

    // the rim: a hairline at the edge, strongest facing the light, a faint one on the far side, and a soft glow just inside
    float2 light = normalize(float2(-0.55, -0.85));
    float facing = dot(n, light);
    float lit = max(facing, 0.0);
    float away = max(-facing, 0.0);
    float line = exp(-depth / (1.4 * density));
    float glow = exp(-depth / (7.0 * density));
    float spec = line * (0.25 + 0.75 * pow(lit, 3.0) + 0.35 * pow(away, 3.0));
    col += float3(spec * (0.55 + 0.50 * intensity));
    col += float3(glow * (0.08 + 0.14 * lit) * (0.5 + intensity));
    float top = clamp(1.0 - (p.y - margin) / max(size.y - margin * 2.0, 1.0), 0.0, 1.0);
    col += float3(0.035 * top);

    // the lit tab: a smaller drop of the same glass that brightens a little more while a finger holds it
    if (pillShown > 0.001) {
        float2 pc = (pill.xy + pill.zw) * 0.5;
        float2 pb = (pill.zw - pill.xy) * 0.5;
        float pd = sdBox(p - pc, pb, min(pb.x, pb.y));
        float inside = clamp(0.5 - pd, 0.0, 1.0) * pillShown;
        float rimPill = exp(-max(-pd, 0.0) / (1.2 * density));
        col += float3(inside * (0.10 + 0.08 * pillLift));
        col += float3(inside * rimPill * (0.35 + 0.25 * pillLift));
    }

    return half4(float4(clamp(col, 0.0, 1.0) * cover, cover));
}
"""

// built once for the process: each bar builds its own effect from it, which copies the uniforms it set
private var liquidShaderCache: Any? = null

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun liquidGlassShader(): Any =
    liquidShaderCache ?: createAgslShader(LiquidGlassAgsl).also { liquidShaderCache = it }

// the lens bends what the blur leaves behind, so the blur itself stays much lighter than the frost's
private const val LiquidBlurDp = 6f

// the shader reads up to this far past the bar (the bend), the glass keeps a margin of the app for it
private const val LiquidMarginDp = 30f

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun buildLiquidGlass(intensity: Float): ActiveGlass = ActiveGlass(
    moduleId = "mochy.liquid",
    shader = liquidGlassShader(),
    blurDp = LiquidBlurDp,
    marginDp = LiquidMarginDp,
    uniforms = mapOf("intensity" to intensity.coerceIn(0f, 1f)),
    // the shader draws its own rim and the lit tab, so the bars leave their hairline and pill out
    outline = false,
    shadow = true,
    drawsPill = true,
)

/** the glass the bars draw while the style is liquid, null below android 13 where agsl can't run */
@Composable
internal fun rememberLiquidChromeGlass(): ActiveGlass? {
    val (intensity) = rememberPreference(LiquidGlassIntensityKey, defaultValue = DefaultLiquidGlassIntensity)
    return remember(intensity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) buildLiquidGlass(intensity) else null
    }
}

/** how the liquid look is set right now, for surfaces that draw their own fill */
@Immutable
class LiquidLook(val intensity: Float)

/** the liquid look while the style is on (any android version), null while it's off; read it in composition, hand it to the drawing */
@Composable
fun rememberLiquidLook(): LiquidLook? {
    val (style) = rememberEnumPreference(ChromeGlassStyleKey, defaultValue = ChromeGlassStyle.LIQUID)
    val (intensity) = rememberPreference(LiquidGlassIntensityKey, defaultValue = DefaultLiquidGlassIntensity)
    if (style != ChromeGlassStyle.LIQUID) return null
    return remember(intensity) { LiquidLook(intensity.coerceIn(0f, 1f)) }
}

private val RimWidth = 1.6.dp

/**
 * The liquid glass's sheen and rim over a rounded rectangle that already has its own fill: a soft
 * diagonal highlight across the face, and an edge line that's bright at the top left, faint across the
 * middle and bright again at the bottom right, like light running round a thick pane. Gradients only,
 * so it costs next to nothing and runs on every android version.
 */
fun DrawScope.drawLiquidRim(
    look: LiquidLook,
    topLeft: Offset,
    size: Size,
    corner: Float,
    alpha: Float = 1f,
) {
    if (size.width <= 0f || size.height <= 0f || alpha <= 0f) return
    val k = 0.5f + look.intensity
    val end = Offset(topLeft.x + size.width, topLeft.y + size.height)
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.11f * k),
            0.45f to Color.White.copy(alpha = 0.02f * k),
            1f to Color.White.copy(alpha = 0.06f * k),
            start = topLeft,
            end = end,
        ),
        topLeft = topLeft,
        size = size,
        cornerRadius = CornerRadius(corner),
        alpha = alpha,
    )
    // kept just inside the shape, so a parent's clip can't shave half of the line off
    val w = RimWidth.toPx()
    val inset = w / 2f
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = (0.55f * k).coerceAtMost(0.9f)),
            0.35f to Color.White.copy(alpha = 0.07f),
            0.65f to Color.White.copy(alpha = 0.05f),
            1f to Color.White.copy(alpha = (0.32f * k).coerceAtMost(0.7f)),
            start = topLeft,
            end = end,
        ),
        topLeft = Offset(topLeft.x + inset, topLeft.y + inset),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius((corner - inset).coerceAtLeast(0f)),
        style = Stroke(w),
        alpha = alpha,
    )
}

/**
 * [drawLiquidRim] for a shape that isn't a rounded rectangle, like the floating bubble with its tail:
 * the same sheen across the face and the same edge line, drawn along [path] inside a box of [size].
 */
fun DrawScope.drawLiquidRimPath(
    look: LiquidLook,
    path: Path,
    size: Size,
    alpha: Float = 1f,
) {
    if (size.width <= 0f || size.height <= 0f || alpha <= 0f) return
    val k = 0.5f + look.intensity
    val end = Offset(size.width, size.height)
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.16f * k),
            0.45f to Color.White.copy(alpha = 0.03f * k),
            1f to Color.White.copy(alpha = 0.08f * k),
            start = Offset.Zero,
            end = end,
        ),
        alpha = alpha,
    )
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = (0.75f * k).coerceAtMost(0.95f)),
            0.35f to Color.White.copy(alpha = 0.12f),
            0.65f to Color.White.copy(alpha = 0.08f),
            1f to Color.White.copy(alpha = (0.45f * k).coerceAtMost(0.8f)),
            start = Offset.Zero,
            end = end,
        ),
        style = Stroke(RimWidth.toPx()),
        alpha = alpha,
    )
}
