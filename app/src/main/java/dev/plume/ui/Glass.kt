package dev.plume.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.View
import java.lang.ref.WeakReference

/**
 * The blurred wallpaper is this many pixels across: 320x180 is 16:9 and ~230 KB. A 128x72 one scaled 15 times to the
 * screen was mush however little it was blurred, so Clear could not show the wallpaper's shapes.
 */
internal const val GLASS_W = 320
internal const val GLASS_H = 180

/** A blur of [px] (opaque ARGB, [w]x[h]): [passes] box blurs of radius [radius], horizontal then vertical each time. */
internal fun boxBlur(px: IntArray, w: Int, h: Int, radius: Int, passes: Int = 2): IntArray {
    var src = px.copyOf()
    var dst = IntArray(px.size)
    repeat(passes) {
        for (horizontal in booleanArrayOf(true, false)) {
            val n = if (horizontal) w else h // pixels along a line
            val lines = if (horizontal) h else w
            val step = if (horizontal) 1 else w // from one pixel of a line to the next
            val lineStep = if (horizontal) w else 1 // from one line to the next
            for (l in 0 until lines) {
                val base = l * lineStep
                for (i in 0 until n) {
                    var r = 0
                    var g = 0
                    var b = 0
                    for (k in -radius..radius) {
                        val p = src[base + (i + k).coerceIn(0, n - 1) * step]
                        r += p shr 16 and 0xFF
                        g += p shr 8 and 0xFF
                        b += p and 0xFF
                    }
                    val c = 2 * radius + 1
                    dst[base + i * step] = (0xFF shl 24) or (r / c shl 16) or (g / c shl 8) or (b / c)
                }
            }
            val t = src
            src = dst
            dst = t
        }
    }
    return src
}

/**
 * The frost evens out the wallpaper, as glass does: its brightness pulled 40% toward the middle, so a bright sky or a
 * deep shadow under a pane no longer fights the text, and its colours richer (35% more saturation), so the evened
 * frost still looks alive. Light mode lifts them a tenth of the way to white. A thin tint ([glassHue]) goes on top.
 */
internal fun glassTone(px: IntArray, dark: Boolean): IntArray {
    val out = IntArray(px.size)
    for (i in px.indices) {
        val p = px[i]
        val r = p shr 16 and 0xFF
        val g = p shr 8 and 0xFF
        val b = p and 0xFF
        val grey = (r * 299 + g * 587 + b * 114) / 1000
        val even = (if (dark) 108 else 128) + (grey - 128) * 60 / 100
        var rr = (even + (r - grey) * 135 / 100).coerceIn(0, 255)
        var gg = (even + (g - grey) * 135 / 100).coerceIn(0, 255)
        var bb = (even + (b - grey) * 135 / 100).coerceIn(0, 255)
        if (!dark) {
            rr += (255 - rr) / 10
            gg += (255 - gg) / 10
            bb += (255 - bb) / 10
        }
        out[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
    }
    return out
}

/** The mean colour of [px] (opaque ARGB), opaque: what the glass is tinted with. */
internal fun meanColour(px: IntArray): Int {
    if (px.isEmpty()) return GLASS_GREY
    var r = 0L
    var g = 0L
    var b = 0L
    for (p in px) {
        r += p shr 16 and 0xFF
        g += p shr 8 and 0xFF
        b += p and 0xFF
    }
    val n = px.size
    return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
}

/** The tint before a wallpaper's colour is known. */
internal const val GLASS_GREY = 0xFF808080.toInt()

/**
 * The glass's tint, at [alpha]: dark grey ([dark]) or white with a tenth of the wallpaper's own colour [hue]. Only a
 * hint of it: more turned a red photo's glass brown and a green one's olive, which read as dirty, not as glass. Dark
 * is a dark grey, not pure black: it reads as dark frosted glass, black reads as smoked.
 */
internal fun glassHue(hue: Int, dark: Boolean, alpha: Int): Int {
    val c = IntArray(3) { k -> hue shr (16 - 8 * k) and 0xFF }
    for (k in 0..2) c[k] = if (dark) 24 + c[k] * 8 / 100 else 255 - (255 - c[k]) * 10 / 100
    return (alpha shl 24) or (c[0] shl 16) or (c[1] shl 8) or c[2]
}

/** How much brighter a focused tile's rim is than its rim at rest ([GlassSpec.edge]). */
internal const val EDGE_LIT = 0x40

/**
 * The glint: once focus has rested on a tile for [GLINT_WAIT] ms (so holding Right through the row does not make it
 * sparkle), a band of light runs once along its top rim in [GLINT_MS], the way focus moved, at most [GLINT_PEAK] white.
 */
internal const val GLINT_WAIT = 120L
internal const val GLINT_MS = 350L
internal const val GLINT_PEAK = 0x33

/** Where the glint's band is, 0 to 1 across the tile, at [ms] after focus came; null before it starts or after it ends. */
internal fun glintAt(ms: Long): Float? = ((ms - GLINT_WAIT).toFloat() / GLINT_MS).takeIf { it in 0f..1f }

/**
 * The numbers a glass pane paints with. [tintRest] and [tintLit] are the tiles' tint alphas ([glassHue]); [dim] and
 * [scrim] are the settings overlays; [radius] is the blur's; [lens] magnifies a still picture; [grain] is the fine
 * frost texture. [edge] is the light on the top rim at rest, [EDGE_LIT] more on focus: stronger on Clear, whose rim is
 * most of what shows it is glass. [shade] is the bottom rim's shadow, the same lit or not: with the light from above,
 * the pane looks thick.
 */
internal data class GlassSpec(
    val tintRest: Int,
    val tintLit: Int,
    val dim: Float,
    val scrim: Int,
    val radius: Int,
    val lens: Float,
    val grain: Boolean,
    val edge: Int,
    val shade: Int,
    val material: Boolean = false,
)

/** Adaptive Material Glass quality tiers prioritizing 60 fps on modest or Android 8–12 TV boxes. */
internal enum class GlassQuality(val level: Int) {
    FLUID(0),
    BALANCED(1),
    HIGH(2);

    companion object {
        fun fromLevel(level: Int): GlassQuality = entries.firstOrNull { it.level == level } ?: BALANCED
    }
}

/** Picks the starting quality tier from device hardware and any persisted drop-down tier. */
internal fun initialGlassQuality(
    isLowRam: Boolean,
    memoryClassMb: Int,
    sdkInt: Int,
    storedLevel: Int? = null,
): GlassQuality {
    val hwMax = if (isLowRam || memoryClassMb < 192 || sdkInt < 33) GlassQuality.BALANCED else GlassQuality.HIGH
    val stored = storedLevel?.takeIf { it in 0..2 }?.let { GlassQuality.fromLevel(it) } ?: return hwMax
    return if (stored.level < hwMax.level) stored else hwMax
}

/**
 * Hysteretic frame-budget monitor fed only while Material Glass animations run.
 * Steps down after [SLOW_STREAK] consecutive slow frames (> 22 ms) and recovers upward
 * only after [FAST_STREAK] consecutive smooth frames (< 17.2 ms) to prevent tier flapping.
 */
internal class GlassFrameMonitor(private val hwMax: GlassQuality) {
    private var slowStreak = 0
    private var fastStreak = 0

    fun record(current: GlassQuality, frameMs: Float): GlassQuality? {
        if (frameMs <= 0f || frameMs >= 120f) return null
        if (frameMs > 22f) {
            fastStreak = 0
            slowStreak++
            if (slowStreak >= SLOW_STREAK) {
                slowStreak = 0
                if (current.level > 0) return GlassQuality.fromLevel(current.level - 1)
            }
        } else if (frameMs < 17.2f) {
            slowStreak = 0
            fastStreak++
            if (fastStreak >= FAST_STREAK) {
                fastStreak = 0
                if (current.level < hwMax.level) return GlassQuality.fromLevel(current.level + 1)
            }
        } else {
            slowStreak = 0
            fastStreak = 0
        }
        return null
    }

    companion object {
        const val SLOW_STREAK = 6
        const val FAST_STREAK = 180
    }
}

/**
 * Material Glass (m3e×LG): translucent tonal glass with beveled refraction, directional Fresnel rim lighting,
 * subtle chromatic aberration along the bevel (AGSL RuntimeShader on API 33+, dual-rim specular fallback below).
 * Default glass style.
 */
internal val MATERIAL = GlassSpec(0x26, 0x42, 0.28f, 0x48, 3, 1.06f, false, 0x73, 0x2B, material = true)

/** A heavy blur that keeps the wallpaper's colours, a tint and a fine grain. */
internal val FROSTED = GlassSpec(0x38, 0x6B, 0.35f, 0x55, 5, 1f, true, 0x33, 0x1A)

/** The wallpaper nearly sharp, magnified a little, almost no tint. */
internal val CLEAR = GlassSpec(0x0D, 0x20, 0.25f, 0x40, 2, 1.1f, false, 0x59, 0x26)

/** The spec a stored choice means; null is off. Before the choice, Glass was a switch ([oldOn]); defaults to Material Glass. */
internal fun glassSpecOf(stored: String?, oldOn: Boolean): GlassSpec? = when (stored) {
    null -> if (oldOn) MATERIAL else null
    "off" -> null
    "clear" -> CLEAR
    "frosted" -> FROSTED
    "material" -> MATERIAL
    else -> MATERIAL
}

/** The stored value of [spec]; null is "off". */
internal fun glassKey(spec: GlassSpec?) = when (spec) {
    null -> "off"
    MATERIAL -> "material"
    CLEAR -> "clear"
    else -> "frosted"
}

/**
 * Bevel width and extrusion in dp sized for a glass piece [heightDp] tall, matching Material Glass's SizedAnchors
 * (32→6/2.5, 40→8/3, 56→12/4, 96→20/6 dp) so every tile's bevel keeps the same visual share of its height.
 */
internal fun materialGlassMetrics(heightDp: Float): Pair<Float, Float> {
    val anchors = arrayOf(
        Triple(32f, 6f, 2.5f),
        Triple(40f, 8f, 3f),
        Triple(56f, 12f, 4f),
        Triple(96f, 20f, 6f),
    )
    if (heightDp <= anchors.first().first) return anchors.first().second to anchors.first().third
    if (heightDp >= anchors.last().first) return anchors.last().second to anchors.last().third
    var lo = anchors[0]
    var hi = anchors[1]
    for (i in 0 until anchors.size - 1) {
        if (heightDp <= anchors[i + 1].first) {
            lo = anchors[i]
            hi = anchors[i + 1]
            break
        }
    }
    val t = (heightDp - lo.first) / (hi.first - lo.first)
    return (lo.second + (hi.second - lo.second) * t) to (lo.third + (hi.third - lo.third) * t)
}

/** Single-shape AGSL shader ported from Material Glass (beveled SDF height field, refraction, aberration, Fresnel rim). */
private const val MATERIAL_GLASS_AGSL = """
    uniform shader background;
    uniform float2 center;
    uniform float2 halfSize;
    uniform float cornerRadius;
    uniform float4 tint;
    uniform float extrusion;
    uniform float bevelWidth;
    uniform float strength;
    uniform float aberration;
    uniform float lightAngle;
    uniform float fresnelPower;
    uniform float rimSharpness;
    uniform float rimStrength;
    uniform float rimFloor;

    const float eps = 2.0;

    float sdRoundedRect(float2 p, float2 hs, float r) {
        float cr = clamp(r, 0.0, min(hs.x, hs.y));
        float2 q = abs(p) - hs + cr;
        return -(length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cr);
    }

    float heightAt(float2 point) {
        float d = sdRoundedRect(point - center, halfSize, cornerRadius);
        float t = clamp(d / max(bevelWidth, 1.0), 0.0, 1.0);
        return extrusion * sqrt(max(0.0, 1.0 - (1.0 - t) * (1.0 - t)));
    }

    float3 normalAt(float2 point) {
        float hL = heightAt(point - float2(eps, 0.0));
        float hR = heightAt(point + float2(eps, 0.0));
        float hD = heightAt(point - float2(0.0, eps));
        float hU = heightAt(point + float2(0.0, eps));
        return normalize(float3(hL - hR, hD - hU, 2.0 * eps));
    }

    half4 main(float2 point) {
        float d = sdRoundedRect(point - center, halfSize, cornerRadius);
        float mask = smoothstep(-1.0, 1.0, d);
        if (mask <= 0.0) {
            return half4(0.0);
        }
        if (d > bevelWidth + eps) {
            half3 seen = background.eval(point).rgb;
            half3 flat = mix(seen, half3(tint.rgb), tint.a);
            return half4(flat * mask, mask);
        }
        float3 n = normalAt(point);
        float3 viewDir = float3(0.0, 0.0, 1.0);
        float3 refracted = refract(viewDir, n, 1.0 / 1.5);
        float2 offset = refracted.xy * strength;
        half3 sampled;
        if (aberration > 0.001) {
            float2 abOffset = refracted.xy * aberration;
            sampled = half3(
                background.eval(point + offset + abOffset).r,
                background.eval(point + offset).g,
                background.eval(point + offset - abOffset).b
            );
        } else {
            sampled = background.eval(point + offset).rgb;
        }
        half3 tinted = mix(sampled, half3(tint.rgb), tint.a);

        float oneMinus = max(0.0, 1.0 - dot(n, viewDir));
        float fresnel = oneMinus > 1e-4 ? pow(oneMinus, fresnelPower) : 0.0;
        float2 lightDir = float2(cos(lightAngle), sin(lightAngle));
        float2 rimDir = normalize(n.xy + float2(1e-5, 0.0));
        float axis = abs(dot(rimDir, lightDir));
        float directional = axis > 1e-4 ? pow(axis, rimSharpness) : 0.0;
        float rim = fresnel * (rimFloor + (1.0 - rimFloor) * directional) * rimStrength;
        half3 lit = clamp(tinted + half3(rim), 0.0, 1.0);
        return half4(lit * mask, mask);
    }
"""

/** What is behind the home screen, as far as glass cares: a plain colour, a picture, or a video (blurred from its first frame). */
internal enum class Backdrop {
    PLAIN, PICTURE, VIDEO;

    companion object {
        fun of(choice: String) = when {
            choice.startsWith("plain:") -> PLAIN
            choice.startsWith("video:") -> VIDEO
            else -> PICTURE
        }
    }
}

/**
 * The wallpaper's colour [hue] made vivid (twice as saturated) at a set brightness: deep for [dark], pale for light.
 * The Wallpaper theme's glass and accents: a red photo gives amber or peach, never the brown of a darkened red.
 */
internal fun vivid(hue: Int, dark: Boolean): Int {
    val c = IntArray(3) { k -> hue shr (16 - 8 * k) and 0xFF }
    val grey = (c[0] * 299 + c[1] * 587 + c[2] * 114) / 1000
    val at = if (dark) 55 else 215
    for (k in 0..2) c[k] = (at + (c[k] - grey) * 2).coerceIn(0, 255)
    return (0xFF shl 24) or (c[0] shl 16) or (c[1] shl 8) or c[2]
}

/**
 * Everything glass paints follows from these, so two equal looks need no redraw. [style] is the stored choice (null
 * for off); [hue] is the wallpaper's mean colour, which tints the glass. [coloured] (the Wallpaper theme): the panels
 * and the settings' accents take that colour, [vivid]; tiles keep the thin tint.
 */
internal data class GlassLook(val style: GlassSpec?, val dark: Boolean, val backdrop: Backdrop, val hue: Int = GLASS_GREY, val coloured: Boolean = false) {
    /**
     * The style that shows: none on a plain background, which has nothing behind it. Clear needs a still picture: a
     * video moves, so the sharp still under a tile would not match it; there it is Frosted, whose heavy blur of the
     * video's first frame is soft enough not to show that it does not move.
     */
    val active: GlassSpec? get() = when {
        backdrop == Backdrop.PLAIN -> null
        backdrop == Backdrop.VIDEO && (style == CLEAR || style == MATERIAL) -> FROSTED
        else -> style
    }

    val lens: Float get() = active?.lens ?: 1f

    /** A tile's tint, at rest or [lit]: 0 with glass off. */
    fun tile(lit: Boolean): Int = active?.let {
        // Dark tint makes a focused tile darker, not brighter: on Clear and in the Wallpaper theme focus keeps the rest
        // tint and shows by its light (sheen, rim, glint) and lift instead.
        val more = lit && !(dark && (coloured || it == CLEAR))
        // Tiles keep the thin tint in the Wallpaper theme too: one vivid colour over every tile hid the colour of the
        // picture under each one, so a busy photo turned the whole row one flat colour.
        glassHue(hue, dark, (if (more) it.tintLit else it.tintRest) * (if (dark) 9 else 8) / 8)
    } ?: 0

    /** The panel's and menus' tint: as strong in both styles, as they carry text. */
    fun wash(): Int = tint(if (dark) 0x99 else 0x8C)

    /** The colour of picked choices and switches: the wallpaper's, bright on dark and deep on light; null for the plain ink. */
    fun accent(): Int? = if (coloured) vivid(hue, !dark) else null

    private fun tint(alpha: Int) = if (coloured) vivid(hue, dark) and 0xFFFFFF or (alpha shl 24) else glassHue(hue, dark, alpha)
}

/**
 * Where a [w]x[h] picture lands on the [GLASS_W]x[GLASS_H] screen, as the wallpaper view's centerCrop puts it: scaled by
 * the larger of the two ratios and centred. Left, top, right, bottom; a photo that is not 16:9 spills over the edges.
 */
internal fun glassCrop(w: Int, h: Int): FloatArray {
    if (w <= 0 || h <= 0) return floatArrayOf(0f, 0f, GLASS_W.toFloat(), GLASS_H.toFloat())
    val scale = maxOf(GLASS_W.toFloat() / w, GLASS_H.toFloat() / h)
    val dw = w * scale
    val dh = h * scale
    return floatArrayOf((GLASS_W - dw) / 2, (GLASS_H - dh) / 2, (GLASS_W + dw) / 2, (GLASS_H + dh) / 2)
}

/**
 * The wallpaper as it shows on the screen, as [GLASS_W]x[GLASS_H] pixels, not blurred yet. [ground] fills what the
 * picture does not cover.
 * Done once when a wallpaper loads, off the UI thread; kept (36 KB), so a style change only blurs it again.
 */
internal fun glassScreen(wallpaper: Bitmap, ground: Int): IntArray {
    // In two steps, or a 1920 px picture shrunk to 120 px in one would skip most of its pixels.
    val mid = Bitmap.createScaledBitmap(wallpaper, maxOf(1, wallpaper.width / 4), maxOf(1, wallpaper.height / 4), true)
    val screen = Bitmap.createBitmap(GLASS_W, GLASS_H, Bitmap.Config.ARGB_8888)
    val c = Canvas(screen)
    c.drawColor(ground or (0xFF shl 24))
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    val at = glassCrop(mid.width, mid.height)
    c.drawBitmap(mid, Rect(0, 0, mid.width, mid.height), RectF(at[0], at[1], at[2], at[3]), paint)
    if (mid !== wallpaper) mid.recycle()
    val px = IntArray(GLASS_W * GLASS_H)
    screen.getPixels(px, 0, GLASS_W, 0, 0, GLASS_W, GLASS_H)
    screen.recycle()
    return px
}

/**
 * The wallpaper as the screen shows it, sharp, for Clear's lens: three times the frost's size (960x540, 2 MB), kept
 * only while Clear is the style. Done once when a wallpaper loads, off the UI thread.
 */
internal fun glassSharp(wallpaper: Bitmap, ground: Int): Bitmap {
    val k = 3
    val sharp = Bitmap.createBitmap(GLASS_W * k, GLASS_H * k, Bitmap.Config.ARGB_8888)
    val c = Canvas(sharp)
    c.drawColor(ground or (0xFF shl 24))
    val at = glassCrop(wallpaper.width, wallpaper.height)
    c.drawBitmap(wallpaper, null, RectF(at[0] * k, at[1] * k, at[2] * k, at[3] * k), Paint(Paint.FILTER_BITMAP_FLAG))
    return sharp // Software pixels let the background worker bake tiles on every supported API.
}

/** Edge sampling expands outwards while the centre keeps its mild magnification. */
internal fun clearLensScale(edge: Float) = 1.1f / (1f + 0.35f * edge * edge * edge * edge)

/**
 * A [LENS_GRID] mesh for a [w] x [h] image of a tile centred at [cx], [cy] on screen, [halfW] x [halfH] in half
 * size: vertex positions in the image, and where each one samples the sharp picture, [sx] x [sy] of the screen's size.
 * The middle is evenly magnified; only a rim band ([LENS_RIM] of the short side) bends, as the thick edge of real
 * glass does. The band's depth is a superellipse (x^4 + y^4), so it follows the rounded corners without diagonal
 * creases. Vertices crowd toward the rim (a sine spacing), where the bend is, so its curve stays smooth.
 */
internal fun clearLensMesh(w: Int, h: Int, cx: Float, cy: Float, halfW: Float, halfH: Float, sx: Float, sy: Float): Pair<FloatArray, FloatArray> {
    val n = LENS_GRID + 1
    val verts = FloatArray(n * n * 2)
    val texs = FloatArray(n * n * 2)
    val band = LENS_RIM * 2f * minOf(halfW, halfH)
    fun at(i: Int) = kotlin.math.sin(Math.PI / 2 * (i * 2.0 / LENS_GRID - 1)).toFloat()
    fun depth(u: Float, half: Float) = (1f - (1f - kotlin.math.abs(u)) * half / band).coerceIn(0f, 1f)
    for (j in 0 until n) for (i in 0 until n) {
        val ux = at(i)
        val uy = at(j)
        val dx = depth(ux, halfW)
        val dy = depth(uy, halfH)
        val zoom = clearLensScale(minOf(1f, Math.pow((dx * dx * dx * dx + dy * dy * dy * dy).toDouble(), 0.25).toFloat()))
        val k = (j * n + i) * 2
        verts[k] = (ux + 1f) * w / 2f
        verts[k + 1] = (uy + 1f) * h / 2f
        texs[k] = (cx + ux * halfW / zoom) * sx
        texs[k + 1] = (cy + uy * halfH / zoom) * sy
    }
    return verts to texs
}

internal const val LENS_GRID = 24
internal const val LENS_RIM = 0.1f

/** Two triangles per cell of the [LENS_GRID] mesh. */
internal val LENS_INDICES = ShortArray(LENS_GRID * LENS_GRID * 6).also {
    val n = LENS_GRID + 1
    var k = 0
    for (j in 0 until LENS_GRID) for (i in 0 until LENS_GRID) {
        val a = (j * n + i).toShort()
        val b = (a + 1).toShort()
        val c = (a + n).toShort()
        val d = (c + 1).toShort()
        for (v in shortArrayOf(a, b, c, b, d, c)) it[k++] = v
    }
}

/** At most 2 MB across visible tile images, and never larger than the tile: an app row bakes near full size. */
internal fun clearCacheSize(w: Int, h: Int, visible: Int): Pair<Int, Int> {
    val factor = minOf(1.0, kotlin.math.sqrt(524288.0 / maxOf(1, visible) / w / h))
    return maxOf(1, (w * factor).toInt()) to maxOf(1, (h * factor).toInt())
}

/** Refresh shortly after geometry stops moving, independently of the focus glint. */
internal fun clearBakeDelay(now: Long, movedAt: Long) = (80L - (now - movedAt)).coerceAtLeast(0L)

internal const val CLEAR_FADE_MS = 120L
internal fun clearImageAlpha(elapsed: Long, alpha: Int, animate: Boolean) =
    if (animate) (alpha * (elapsed.toFloat() / CLEAR_FADE_MS).coerceIn(0f, 1f)).toInt() else alpha

/** Preserve the tile's total opacity while its two images overlap, without an offscreen layer. */
internal fun clearBaseAlpha(alpha: Int, imageAlpha: Int) =
    if (imageAlpha >= 255) 0 else ((alpha - imageAlpha) * 255f / (255 - imageAlpha)).toInt().coerceIn(0, 255)

/** The frost for [glassScreen] pixels: about a millisecond, so it is redone on the UI thread when the look changes. */
internal fun glassBlur(screen: IntArray, radius: Int, dark: Boolean) = glassTone(boxBlur(screen, GLASS_W, GLASS_H, radius, passes = 3), dark)

/**
 * The fine grain of frosted glass: a 64 px tile of soft light and dark specks, repeated. Made once; about 6% strong,
 * so it shows as texture, not as noise.
 */
internal fun grainShader(): BitmapShader = BitmapShader(grainBitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)

private val grainBitmap: Bitmap by lazy {
    val n = 64
    val r = java.util.Random(7) // the same grain every time
    val px = IntArray(n * n) { if (r.nextBoolean()) (r.nextInt(0x10) shl 24) or 0xFFFFFF else r.nextInt(0x10) shl 24 }
    Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
}

/**
 * Sits between the wallpaper and the home screen and paints the blurred wallpaper under each glass tile, at the
 * tile's own place, so the tile's see-through colour sits over frosted glass. One shader and a few rounded
 * rectangles: no library, no live blur, nothing for the GPU to redo on each frame.
 */
internal class GlassLayer(context: Context) : View(context) {
    private class Tile(val view: WeakReference<View>, val radius: Float, val sheen: Boolean) {
        var scroller: WeakReference<View>? = null
        var scrollerFound = false // resolved once, when the tile is attached: its row is there by then
        val area = Rect()
        val bakedArea = Rect()
        var image: Bitmap? = null
        var imageShader: BitmapShader? = null // set with image; drawn as a rounded rect so corners stay smooth
        var readyAt = 0L
        var prevShader: BitmapShader? = null // the image before this one, for the new one to fade in over
        var prevW = 0
        var prevH = 0
        var lastPrevW = 0
        var lastPrevH = 0
        val lastPrevRect = RectF()
        val lastImageRect = RectF()
        var lastImageW = 0
        var lastImageH = 0
        var cornerPx: Float = -1f // spring-morphed corner radius in px; -1f uses [radius]
        var focusAmt: Float = -1f // continuous focus intensity (0..1); -1f follows v.isFocused
    }

    private val tiles = ArrayList<Tile>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val matrix = Matrix()
    private val onePx = context.resources.displayMetrics.density
    private val visible = Rect()
    private val row = Rect()
    private val rect = RectF()
    private val sampleArea = Rect()
    private val imageBox = RectF()
    private val at = IntArray(2)
    private val scale = FloatArray(2)
    private var shader: BitmapShader? = null
    var blur: Bitmap? = null // the blurred wallpaper, for the surfaces that paint it themselves (GlassBox)
        private set
    var lens = 1f // see GlassSpec.lens
        set(v) {
            if (field != v) invalidate()
            field = v
        }
    private var sharpShader: BitmapShader? = null
    private var sharp: Bitmap? = null
    private var worker: java.util.concurrent.Executor? = null
    private var baking = false
    private var bakeQueued = false
    private var movedAt = 0L
    private var cacheFailed = false
    @Volatile private var cacheVersion = 0
    private var sharpSize = 1f to 1f
    private val sharpBase = Matrix()
    // Darken the sharp picture slightly without lifting shadows into a grey haze.
    private val lensPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(floatArrayOf(
            .9f, 0f, 0f, 0f, 0f,
            0f, .9f, 0f, 0f, 0f,
            0f, 0f, .9f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ))
    }
    /** The sharp wallpaper for Clear ([glassSharp]), or null when Clear is not shown. */
    fun setSharp(b: Bitmap?, executor: java.util.concurrent.Executor) {
        worker = executor
        cacheVersion++
        cacheFailed = false
        sharp = b
        sharpShader = b?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        if (b != null) sharpSize = b.width.toFloat() to b.height.toFloat()
        bindSharp()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = bindSharp()

    /** Maps the sharp picture for the plain fallback and clears images after a size change. */
    private fun bindSharp() {
        val sh = sharpShader
        cacheVersion++
        sharpBase.setScale(width / sharpSize.first, height / sharpSize.second)
        sh?.setLocalMatrix(sharpBase)
        invalidateShaderCaches()
        tiles.forEach {
            it.image = null; it.imageShader = null; it.prevShader = null; it.bakedArea.setEmpty()
            it.lastPrevRect.setEmpty(); it.lastImageRect.setEmpty()
        }
        lensPaint.shader = sh
        invalidate()
    }

    private fun queueBake() {
        if (bakeQueued || baking) return
        bakeQueued = true
        postDelayed(bake, clearBakeDelay(SystemClock.uptimeMillis(), movedAt))
    }

    private val bake = Runnable {
        bakeQueued = false
        val source = sharp
        if (!baking && source != null && isAttachedToWindow && width > 0 && height > 0) {
            val visibleTiles = tiles.filter { !it.area.isEmpty }
            val jobs = visibleTiles.filter {
                val (w, h) = clearCacheSize(it.area.width(), it.area.height(), visibleTiles.size)
                it.image == null || it.bakedArea != it.area || it.image!!.width != w || it.image!!.height != h
            }
                .map { it to Rect(it.area) }
            val version = cacheVersion
            val screenW = width
            val screenH = height
            val exec = worker
            if (jobs.isNotEmpty() && exec != null) {
                baking = true
                exec.execute {
                    val results = ArrayList<Triple<Tile, Rect, Bitmap>>()
                    var failed = false
                    try {
                        for ((tile, area) in jobs) {
                            if (cacheVersion != version) break
                            val (w, h) = clearCacheSize(area.width(), area.height(), visibleTiles.size)
                            val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            // One mesh bends the picture smoothly from centre to rim; on a software canvas, off the
                            // UI thread, so its cost is paid once per settle and never per frame.
                            val (verts, texs) = clearLensMesh(w, h, area.exactCenterX(), area.exactCenterY(),
                                area.width() / 2f, area.height() / 2f, source.width.toFloat() / screenW, source.height.toFloat() / screenH)
                            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
                            Canvas(image).drawVertices(Canvas.VertexMode.TRIANGLES, verts.size, verts, 0, texs, 0, null, 0,
                                LENS_INDICES, 0, LENS_INDICES.size, paint)
                            results += Triple(tile, area, image)
                        }
                    } catch (e: Exception) {
                        failed = true
                        android.util.Log.w("Plume", "glass cache failed", e)
                    } catch (e: OutOfMemoryError) {
                        failed = true
                        android.util.Log.w("Plume", "glass cache memory exhausted")
                    } finally {
                        post {
                            baking = false
                            if (cacheVersion == version && sharp === source && isAttachedToWindow && width == screenW && height == screenH &&
                                visibleTiles.size == tiles.count { !it.area.isEmpty }) {
                                cacheFailed = failed // Keep the plain lens after failure; retry on the next wallpaper or style change.
                                for ((tile, area, image) in results) {
                                    if (tile in tiles && tile.area == area) {
                                        tile.prevShader = tile.imageShader
                                        tile.prevW = tile.image?.width ?: 0
                                        tile.prevH = tile.image?.height ?: 0
                                        tile.image = image
                                        tile.imageShader = BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                                        tile.bakedArea.set(area)
                                        tile.readyAt = SystemClock.uptimeMillis()
                                        if (forceAnimations || android.animation.ValueAnimator.areAnimatorsEnabled()) until = maxOf(until, tile.readyAt + CLEAR_FADE_MS)
                                    } else {
                                        image.recycle()
                                    }
                                }
                            } else {
                                for ((_, _, image) in results) image.recycle()
                            }
                            if (isAttachedToWindow) invalidate() // An outdated job must still let the current viewport request its images.
                        }
                    }
                }
            }
        }
    }

    var edge = 0 // see GlassSpec.edge; 0 draws no rims
        set(v) {
            if (field != v) invalidate()
            field = v
        }
    var shade = 0 // see GlassSpec.shade
        set(v) {
            if (field != v) invalidate()
            field = v
        }
    var grain = false // see GlassSpec.grain
        set(v) {
            if (field != v) invalidate()
            field = v
        }
    var material = false // Material Glass bevel, directional Fresnel rim, and AGSL refraction/aberration on API 33+
        set(v) {
            if (field != v) invalidate()
            field = v
        }
    var forceAnimations = false // Allows Plume's own glint/fades when system animations are turned off
    var materialTint = 0 // ARGB tint blended into the Material Glass shader
    var rowMaterialTint = 0 // Band-sampled ARGB tint for main apps row frames (0 falls back to materialTint)
        set(v) {
            if (field != v) {
                field = v
                invalidate()
            }
        }
    var quality: GlassQuality = GlassQuality.HIGH
        set(v) {
            if (field != v) {
                field = v
                invalidate()
            }
        }
    private var materialShaderFailed = false
    private var materialShader: Any? = null // RuntimeShader on API 33+, kept as Any to stay safe on minSdk 26
    private val materialPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lensTintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    // Cached last-applied matrices/uniforms so resting frames skip redundant setLocalMatrix & JNI uniform calls.
    private var lastBgShader: BitmapShader? = null
    private var lastBgIsSharp = false
    private var lastBgLens = Float.NaN
    private var lastBgCx = Float.NaN
    private var lastBgCy = Float.NaN
    private var lastBgW = -1
    private var lastBgH = -1
    private var lastMatShader: Any? = null
    private var lastMatBg: BitmapShader? = null
    private var lastMatCx = Float.NaN
    private var lastMatCy = Float.NaN
    private var lastMatHw = Float.NaN
    private var lastMatHh = Float.NaN
    private var lastMatRadius = Float.NaN
    private var lastMatTr = Float.NaN
    private var lastMatTg = Float.NaN
    private var lastMatTb = Float.NaN
    private var lastMatTa = Float.NaN
    private var lastMatBevel = Float.NaN
    private var lastMatExtrusion = Float.NaN
    private var lastMatStrength = Float.NaN
    private var lastMatAberration = Float.NaN
    private var lastMatRimStrength = Float.NaN
    private var lastMatRimFloor = Float.NaN
    private var lastSweepBand = Float.NaN
    private var lastSweepH = Float.NaN
    private var lastSweepLeft = Float.NaN
    private var lastSweepTop = Float.NaN
    private var lastSheenH = Float.NaN
    private var lastSheenTop = Float.NaN
    private var lastBevelL = Float.NaN
    private var lastBevelT = Float.NaN
    private var lastBevelW = Float.NaN
    private var lastBevelH = Float.NaN
    private var lastRimH = Float.NaN
    private var lastRimTop = Float.NaN
    private var lastGlintBand = Float.NaN
    private var lastGlintTx = Float.NaN

    private fun invalidateShaderCaches() {
        lastBgShader = null
        lastMatBg = null
        lastMatShader = null
    }

    /** Updates [bg]'s local matrix only when shader instance, viewport, lens, or center actually changed. */
    private fun bindBgShader(bg: BitmapShader, cx: Float, cy: Float): Boolean {
        val isSharp = bg === sharpShader
        if (lastBgShader === bg && lastBgIsSharp == isSharp && lastBgLens == lens &&
            lastBgCx == cx && lastBgCy == cy && lastBgW == width && lastBgH == height) {
            return false
        }
        if (isSharp) {
            matrix.set(sharpBase)
        } else {
            matrix.setScale(width.toFloat() / GLASS_W, height.toFloat() / GLASS_H)
        }
        matrix.postScale(lens, lens, cx, cy)
        bg.setLocalMatrix(matrix)
        lastBgShader = bg
        lastBgIsSharp = isSharp
        lastBgLens = lens
        lastBgCx = cx
        lastBgCy = cy
        lastBgW = width
        lastBgH = height
        return true
    }
    // Single traveling liquid glass lens for the central TV apps row (replaces per-tile Material Glass stacking).
    private var lensHost: WeakReference<android.view.ViewGroup>? = null
    private var lensTarget: WeakReference<View>? = null
    private var lensCx = 0f
    private var lensCy = 0f
    private var lensW = 0f
    private var lensH = 0f
    private var lensRadiusPx = 0f
    private var lensAlpha = 0f
    private var lensFocusAmt = 0f
    private var lensSweepAmt = 0f
    private var lensSweepDir = 1f
    private var lensSweepProgress = 0f
    private val lensClip = Rect()
    private val lensHostAt = IntArray(2)
    private val lensSweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 1f, 0.28f,
            intArrayOf(0, 0x1CD6F4FF, 0x5CFFFFFF, 0x20D6F4FF, 0),
            floatArrayOf(0f, 0.22f, 0.48f, 0.72f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    // Chromatic inner bevel highlight for Material Glass fallback (API 26–32) and panel polish.
    private val bevelCoolPaint = edgePaint(onePx * 1.25f, top = true).apply {
        shader = LinearGradient(0f, 0f, 1f, 1f, intArrayOf(0x66D6F4FF, 0x18FFFFFF, 0), floatArrayOf(0f, 0.35f, 0.65f), Shader.TileMode.CLAMP)
    }
    private val bevelWarmPaint = edgePaint(onePx * 1.25f, top = false).apply {
        shader = LinearGradient(0f, 0f, 1f, 1f, intArrayOf(0, 0x16FFE4C4, 0x4DFFFFFF), floatArrayOf(0.35f, 0.7f, 1f), Shader.TileMode.CLAMP)
    }
    // What makes a pane read as glass without an outline: light caught on its top half, lit and shaded rims, and
    // the fine grain of frosted glass. All drawn with fixed shaders.
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, 0f, 1f, intArrayOf(0x4DFFFFFF, 0x12FFFFFF, 0), floatArrayOf(0f, 0.38f, 0.62f), Shader.TileMode.CLAMP)
    }
    private val grainPaint = Paint().apply { shader = grainShader() }
    private val edgePaint = edgePaint(onePx, top = true)
    private val shadePaint = edgePaint(onePx, top = false)
    private val unit = Matrix()
    private var until = 0L // keeps redrawing for a moment after a scroll or a focus change, which move the tiles
    // The glint (see GLINT_MS): the tile focus came to, when, from which side, and the band it draws.
    private var glintTile: WeakReference<View>? = null
    private var glintSince = 0L
    private var glintRight = true
    private var glintX = Float.NaN
    private val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = onePx
        shader = android.graphics.LinearGradient(0f, 0f, 1f, 0f, intArrayOf(0, -1, 0), null, Shader.TileMode.CLAMP)
    }

    /** [sheen] false: no light on the top half, for a big tile that carries text (Cue), where it reads as a white haze. */
    fun add(v: View, radius: Float, sheen: Boolean = true) {
        tiles.removeAll { it.view.get() == null }
        if (tiles.none { it.view.get() === v }) tiles += Tile(WeakReference(v), radius, sheen)
        invalidate()
    }

    fun remove(v: View) {
        tiles.removeAll { it.view.get().let { t -> t == null || t === v } }
        invalidate()
    }

    fun clearTiles() {
        cacheVersion++
        tiles.clear()
        releaseRowLens()
        invalidate()
    }

    /** Updates a tile's spring-driven corner morph (px, or -1f for default) and continuous focus intensity (0..1). */
    fun setTileMotion(v: View, cornerPx: Float = -1f, focusAmt: Float = -1f) {
        val t = tiles.firstOrNull { it.view.get() === v } ?: return
        val clamped = if (focusAmt < 0f) -1f else focusAmt.coerceIn(0f, 1f)
        if (t.cornerPx != cornerPx || t.focusAmt != clamped) {
            t.cornerPx = cornerPx
            t.focusAmt = clamped
            postInvalidateOnAnimation()
        }
    }

    /**
     * Moves the single traveling liquid Material Glass lens behind the children of [host] (coordinates in [host]'s local px).
     * While active, individual per-tile glass panes inside [host] are skipped so glass never double-stacks.
     */
    fun setRowLens(
        host: android.view.ViewGroup,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        radiusPx: Float,
        alpha: Float,
        focusAmt: Float = alpha,
        target: View? = null,
        sweepAmt: Float = 0f,
        sweepDir: Float = 1f,
        sweepProgress: Float = 0f,
    ) {
        lensHost = WeakReference(host)
        lensTarget = target?.let { WeakReference(it) }
        lensCx = cx
        lensCy = cy
        lensW = w
        lensH = h
        lensRadiusPx = radiusPx
        lensAlpha = alpha.coerceIn(0f, 1f)
        lensFocusAmt = focusAmt.coerceIn(0f, 1f)
        lensSweepAmt = sweepAmt.coerceIn(0f, 1f)
        lensSweepDir = if (sweepDir >= 0f) 1f else -1f
        lensSweepProgress = sweepProgress.coerceIn(0f, 1f)
        postInvalidateOnAnimation()
    }

    /** Marks [host] as owned by the single traveling row lens so its tiles never flash individual glass panes. */
    fun ownRowLens(host: android.view.ViewGroup) {
        if (lensHost?.get() !== host) {
            lensHost = WeakReference(host)
            lensTarget = null
            lensAlpha = 0f
            lensFocusAmt = 0f
            lensSweepAmt = 0f
            lensSweepProgress = 0f
            invalidate()
        }
    }

    /** Hides the traveling row lens while keeping [host] owned so unfocused row icons stay clean (no box pop). */
    fun clearRowLens(host: android.view.ViewGroup? = null) {
        if (host == null || lensHost?.get() === host) {
            if (lensAlpha != 0f || lensFocusAmt != 0f || lensTarget != null || lensSweepAmt != 0f) {
                lensTarget = null
                lensAlpha = 0f
                lensFocusAmt = 0f
                lensSweepAmt = 0f
                lensSweepProgress = 0f
                postInvalidateOnAnimation()
            }
        }
    }

    /** Releases row-lens ownership when [host] is rebuilt or switched away from Material Glass row-lens mode. */
    fun releaseRowLens(host: android.view.ViewGroup? = null) {
        if (host == null || lensHost?.get() === host) {
            lensHost = null
            lensTarget = null
            lensAlpha = 0f
            lensFocusAmt = 0f
            lensSweepAmt = 0f
            lensSweepProgress = 0f
            postInvalidateOnAnimation()
        }
    }

    /** True while [host] owns the active traveling row lens. */
    fun hasRowLens(host: android.view.ViewGroup): Boolean = lensHost?.get() === host && lensAlpha > 0.01f

    /** The blurred wallpaper, or null for none (a plain background has nothing to blur). */
    fun setBlur(px: IntArray?) = setBlurBitmap(px?.let { Bitmap.createBitmap(it, GLASS_W, GLASS_H, Bitmap.Config.ARGB_8888) })

    fun setBlurBitmap(b: Bitmap?) {
        blur = b
        shader = b?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        invalidateShaderCaches()
        invalidate()
    }

    // A layout pass can move the tiles with no scroll and no focus change (the cards load and push the row up):
    // draw again then, or the layer keeps frosting the places the tiles have left.
    private val moved = android.view.ViewTreeObserver.OnGlobalLayoutListener { invalidate() }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalLayoutListener(moved)
    }

    override fun onDetachedFromWindow() {
        cacheVersion++
        removeCallbacks(bake)
        bakeQueued = false
        tiles.forEach { it.image = null; it.imageShader = null; it.prevShader = null; it.area.setEmpty() }
        viewTreeObserver.removeOnGlobalLayoutListener(moved)
        super.onDetachedFromWindow()
    }

    /** Tiles move on a scroll or a focus lift: draw again for the next [ms]. */
    fun kick(ms: Long) {
        until = maxOf(until, SystemClock.uptimeMillis() + ms)
        postInvalidateOnAnimation()
    }

    override fun onDraw(c: Canvas) {
        if (tiles.isEmpty() && lensHost?.get() == null) return
        val s = shader
        // A new viewport can need smaller images to stay within the shared memory limit.
        var needsBake = false
        var geometryChanged = false
        paint.shader = s
        getLocationInWindow(at)
        val ox = at[0]
        val oy = at[1]
        val activeLensHost = if (material) lensHost?.get() else null
        var lensWinCx = Float.NaN
        var lensWinW = 0f
        if (activeLensHost != null && lensAlpha > 0.01f && activeLensHost.isShown && lensW > 1f) {
            activeLensHost.getLocationInWindow(lensHostAt)
            parentScale(activeLensHost)
            lensWinCx = lensHostAt[0] - ox.toFloat() + lensCx * scale[0]
            lensWinW = lensW * scale[0]
        }
        for (t in tiles) {
            val v = t.view.get() ?: continue
            val inRowLens = activeLensHost != null && v.parent === activeLensHost
            val alpha = alphaOf(v)
            if (alpha == 0 || !v.isShown || !v.getGlobalVisibleRect(visible)) {
                t.image = null; t.imageShader = null; t.prevShader = null; t.area.setEmpty()
                continue
            }
            // The frost is drawn here, not inside the scroller, so the scroller's clip doesn't reach it: cut it at
            // the scroller's box, or a scrolled tile's frost shows past it (a grey stub at the edge, a panel over the clock).
            if (!t.scrollerFound) {
                t.scrollerFound = true
                // Rows scroll sideways, the Rail and Wall apps up and down: both clip the frost to their box.
                var p = v.parent
                while (p != null && p !is android.widget.ScrollView && p !is android.widget.HorizontalScrollView) p = p.parent
                t.scroller = (p as? View)?.let { WeakReference(it) }
            }
            val scroller = t.scroller?.get()
            if (scroller != null && (!scroller.getGlobalVisibleRect(row) || !visible.intersect(row))) {
                t.image = null; t.imageShader = null; t.prevShader = null; t.area.setEmpty()
                continue
            }
            // A row also scales (it settles after an app closes): the frost must grow with the tile, or it slips.
            parentScale(v)
            val sx = v.scaleX * scale[0]
            val sy = v.scaleY * scale[1]
            v.getLocationInWindow(at)
            // Where the tile is drawn, lift and row scale included; what a scroll view cuts off stays cut off.
            rect.set(at[0] - ox.toFloat(), at[1] - oy.toFloat(), at[0] - ox + v.width * sx, at[1] - oy + v.height * sy)
            val drawAlpha = if (inRowLens && !lensWinCx.isNaN() && lensWinW > 1f) {
                val halfSpan = maxOf(lensWinW, rect.width()) * 0.62f
                val d = kotlin.math.abs(rect.centerX() - lensWinCx)
                val u = (1f - d / halfSpan).coerceIn(0f, 1f)
                val cover = (u * u * (3f - 2f * u) * lensAlpha).coerceIn(0f, 1f)
                (alpha * (1f - cover * 0.88f)).toInt().coerceIn(0, 255)
            } else alpha
            if (drawAlpha == 0) continue
            val baseRadius = when {
                t.cornerPx >= 0f -> t.cornerPx
                t.radius < 0f -> minOf(v.width, v.height) / 2f
                else -> t.radius
            }
            val frameRadius = if (inRowLens) maxOf(baseRadius, 18f * onePx) else baseRadius
            val rx = frameRadius * sx
            val ry = frameRadius * sy
            val lit = v.isFocused && !inRowLens
            val litAmt = if (inRowLens) 0f else if (material && t.focusAmt >= 0f) t.focusAmt else if (lit) 1f else 0f
            // Remove the tile's own focus transform from the cache key; its image scales with it.
            val left = rect.left - v.translationX * scale[0] + v.pivotX * (sx - scale[0])
            val top = rect.top - v.translationY * scale[1] + v.pivotY * (sy - scale[1])
            sampleArea.set(kotlin.math.round(left).toInt(), kotlin.math.round(top).toInt(),
                kotlin.math.round(left + v.width * scale[0]).toInt(), kotlin.math.round(top + v.height * scale[1]).toInt())
            // getLocationInWindow rounds to whole pixels during focus scaling; ignore that one-pixel jitter.
            if (t.area.isEmpty || kotlin.math.abs(t.area.left - sampleArea.left) > 1 || kotlin.math.abs(t.area.top - sampleArea.top) > 1 ||
                t.area.width() != sampleArea.width() || t.area.height() != sampleArea.height()) {
                t.area.set(sampleArea)
                geometryChanged = true
            }
            c.save()
            c.clipRect(visible.left - ox.toFloat(), visible.top - oy.toFloat(), visible.right - ox.toFloat(), visible.bottom - oy.toFloat())
            val sh = sharpShader
            // Regular tiles still paint their rimCard tint on top, so skip shader tinting to prevent double-tinting.
            // Row-lens icons have no background card, so their rest glass frame paints the wallpaper-adaptive tint directly.
            val usedMaterialShader = material && s != null && drawMaterialShader(c, s, rx, ry, drawAlpha, litAmt, withTint = inRowLens, rowFrame = inRowLens)
            if (sharp != null && !usedMaterialShader && !t.area.isEmpty && (t.image == null || t.bakedArea != t.area)) needsBake = true
            if (usedMaterialShader) {
                // Rendered in one beveled AGSL pass with refraction, chromatic aberration, and directional Fresnel rim.
                if (lit) glint(c, v, rx, ry, drawAlpha)
            } else if (sh != null) {
                // A tile that moves or changes size (the row sliding down as focus goes up, Cue opening) keeps
                // its last image, moved and stretched with it, until the new one is baked; the new one then fades in
                // over the old. The live lens on every tile, on every frame of a slide, made a slow TV's frames ~6 ms
                // too long. It is drawn only for a tile that has never had an image.
                val stale = t.image?.takeIf { t.bakedArea != t.area }
                val image = t.image?.takeIf { t.bakedArea == t.area } ?: stale
                val imageAlpha = if (image == null) 0 else if (stale != null) drawAlpha else clearImageAlpha(SystemClock.uptimeMillis() - t.readyAt, drawAlpha,
                    forceAnimations || android.animation.ValueAnimator.areAnimatorsEnabled())
                if (imageAlpha == drawAlpha) t.prevShader = null // faded in: the old image can go
                val prev = t.prevShader
                if (imageAlpha < drawAlpha && prev != null) {
                    if (t.lastPrevRect != rect || t.lastPrevW != t.prevW || t.lastPrevH != t.prevH) {
                        imageBox.set(0f, 0f, t.prevW.toFloat(), t.prevH.toFloat())
                        matrix.setRectToRect(imageBox, rect, Matrix.ScaleToFit.FILL)
                        prev.setLocalMatrix(matrix)
                        t.lastPrevRect.set(rect)
                        t.lastPrevW = t.prevW
                        t.lastPrevH = t.prevH
                    }
                    lensPaint.shader = prev
                    lensPaint.alpha = clearBaseAlpha(drawAlpha, imageAlpha)
                    c.drawRoundRect(rect, rx, ry, lensPaint)
                } else if (imageAlpha < drawAlpha) {
                    bindBgShader(sh, rect.centerX(), rect.centerY())
                    lensPaint.shader = sh
                    lensPaint.alpha = clearBaseAlpha(drawAlpha, imageAlpha)
                    c.drawRoundRect(rect, rx, ry, lensPaint)
                }
                val imageShader = t.imageShader
                if (image != null && imageShader != null && imageAlpha > 0) {
                    if (t.lastImageRect != rect || t.lastImageW != image.width || t.lastImageH != image.height) {
                        imageBox.set(0f, 0f, image.width.toFloat(), image.height.toFloat())
                        matrix.setRectToRect(imageBox, rect, Matrix.ScaleToFit.FILL)
                        imageShader.setLocalMatrix(matrix)
                        t.lastImageRect.set(rect)
                        t.lastImageW = image.width
                        t.lastImageH = image.height
                    }
                    lensPaint.shader = imageShader
                    lensPaint.alpha = imageAlpha
                    c.drawRoundRect(rect, rx, ry, lensPaint)
                }
                if (inRowLens) drawRowFrameTint(c, rx, ry, drawAlpha)
                light(c, rx, ry, drawAlpha, lit, t.sheen, if (inRowLens) 0.30f else litAmt)
                if (lit) glint(c, v, rx, ry, drawAlpha)
            } else if (s != null) {
                bindBgShader(s, rect.centerX(), rect.centerY())
                paint.alpha = drawAlpha
                c.drawRoundRect(rect, rx, ry, paint)
                if (grain) {
                    grainPaint.alpha = drawAlpha
                    c.drawRoundRect(rect, rx, ry, grainPaint)
                }
                if (inRowLens) drawRowFrameTint(c, rx, ry, drawAlpha)
                light(c, rx, ry, drawAlpha, lit, t.sheen, if (inRowLens) 0.30f else litAmt)
                if (lit) glint(c, v, rx, ry, drawAlpha)
            } else {
                if (inRowLens) drawRowFrameTint(c, rx, ry, drawAlpha)
                light(c, rx, ry, drawAlpha, lit, t.sheen, if (inRowLens) 0.30f else litAmt)
                if (lit) glint(c, v, rx, ry, drawAlpha)
            }
            c.restore()
        }
        if (material && s != null && activeLensHost != null && lensAlpha > 0.01f) {
            drawRowLens(c, s, activeLensHost, ox, oy)
        }
        val shaderHandlesGlass = material && s != null && Build.VERSION.SDK_INT >= 33 && !materialShaderFailed
        if (sharp != null && !cacheFailed && !shaderHandlesGlass) {
            if (geometryChanged) {
                cacheVersion++
                movedAt = SystemClock.uptimeMillis()
                removeCallbacks(bake)
                bakeQueued = false
            }
            val count = tiles.count { !it.area.isEmpty }
            if (needsBake || tiles.any {
                val image = it.image
                image != null && !it.area.isEmpty && clearCacheSize(it.area.width(), it.area.height(), count) != (image.width to image.height)
            }) queueBake()
        }
        if (SystemClock.uptimeMillis() < until) postInvalidateOnAnimation()
    }


    /** Paints the wallpaper-adaptive Material Glass tint wash for resting row-lens icon frames on API 26–32. */
    private fun drawRowFrameTint(c: Canvas, rx: Float, ry: Float, alpha: Int) {
        val tint = if (rowMaterialTint != 0) rowMaterialTint else materialTint
        val lum = if (tint != 0) (Color.red(tint) * 299 + Color.green(tint) * 587 + Color.blue(tint) * 114) / 255000f else 0f
        lensTintPaint.color = if (tint != 0) tint or (0xFF shl 24) else 0xFF1F2228.toInt()
        lensTintPaint.alpha = (((if (lum >= 0.5f) 0x57 else 0x66) * alpha) / 255f).toInt().coerceIn(0, 255)
        c.drawRoundRect(rect, rx, ry, lensTintPaint)
    }

    /**
     * Renders Material Glass through AGSL RuntimeShader (API 33+): beveled SDF surface, refraction,
     * subtle RGB chromatic aberration, tonal tint, and directional mirrored Fresnel rim lighting.
     * Returns false on API < 33 or if the GPU refuses the shader, letting the Canvas fallback paint cleanly.
     */
    private fun drawMaterialShader(
        c: Canvas,
        backdrop: BitmapShader,
        rx: Float,
        ry: Float,
        alpha: Int,
        litAmt: Float,
        withTint: Boolean = true,
        luminousLens: Boolean = false,
        sweepAmt: Float = 0f,
        rowFrame: Boolean = false,
    ): Boolean {
        if (Build.VERSION.SDK_INT < 33 || materialShaderFailed || width <= 0 || height <= 0 || rect.width() <= 1f || rect.height() <= 1f) return false
        val rs = (materialShader as? RuntimeShader) ?: try {
            RuntimeShader(MATERIAL_GLASS_AGSL).also { materialShader = it }
        } catch (_: Throwable) {
            materialShaderFailed = true
            return false
        }
        val bg = sharpShader ?: backdrop
        val cx = rect.centerX()
        val cy = rect.centerY()
        val rw = rect.width()
        val rh = rect.height()
        val bgUpdated = bindBgShader(bg, cx, cy)
        val (bevelDp, extrusionDp) = materialGlassMetrics(minOf(rw, rh) / onePx)
        val tint = if ((rowFrame || luminousLens) && rowMaterialTint != 0) rowMaterialTint else materialTint
        val f = litAmt.coerceIn(0f, 1f)
        val tr: Float
        val tg: Float
        val tb: Float
        val ta: Float
        if (luminousLens) {
            val rawR = if (tint != 0) Color.red(tint) / 255f else 0.12f
            val rawG = if (tint != 0) Color.green(tint) / 255f else 0.13f
            val rawB = if (tint != 0) Color.blue(tint) / 255f else 0.15f
            val lum = (rawR * 299f + rawG * 587f + rawB * 114f) / 1000f
            // Preserve smoked row-glass contrast so white glyphs stay legible over bright wallpaper areas.
            val lift = if (lum >= 0.5f) 0.16f else 0.08f
            tr = rawR + (0.86f - rawR) * lift
            tg = rawG + (0.90f - rawG) * lift
            tb = rawB + (0.96f - rawB) * lift
            ta = (if (lum >= 0.5f) 0.32f else 0.38f) + 0.04f * f
        } else if (rowFrame) {
            tr = if (tint != 0) Color.red(tint) / 255f else 0.12f
            tg = if (tint != 0) Color.green(tint) / 255f else 0.13f
            tb = if (tint != 0) Color.blue(tint) / 255f else 0.15f
            val lum = (tr * 299f + tg * 587f + tb * 114f) / 1000f
            ta = if (lum >= 0.5f) 0.34f else 0.40f
        } else {
            tr = Color.red(tint) / 255f
            tg = Color.green(tint) / 255f
            tb = Color.blue(tint) / 255f
            val baseA = (MATERIAL.tintRest + (MATERIAL.tintLit - MATERIAL.tintRest) * f) / 255f
            ta = if (withTint && tint != 0) maxOf(baseA, Color.alpha(tint) / 255f * (0.40f + 0.15f * f)) else 0f
        }
        val freshShader = lastMatShader !== rs
        if (freshShader) {
            rs.setFloatUniform("lightAngle", Math.toRadians(45.0).toFloat())
            rs.setFloatUniform("fresnelPower", 1.45f)
            rs.setFloatUniform("rimSharpness", 4.2f)
            lastMatShader = rs
        }
        // Skia RuntimeShader snapshots child shader matrices on setInputShader, so rebind whenever bg or its matrix changes.
        if (freshShader || bgUpdated || lastMatBg !== bg) {
            rs.setInputShader("background", bg)
            lastMatBg = bg
        }
        if (freshShader || lastMatCx != cx || lastMatCy != cy) {
            rs.setFloatUniform("center", cx, cy)
            lastMatCx = cx
            lastMatCy = cy
        }
        val hw = rw / 2f
        val hh = rh / 2f
        if (freshShader || lastMatHw != hw || lastMatHh != hh) {
            rs.setFloatUniform("halfSize", hw, hh)
            lastMatHw = hw
            lastMatHh = hh
        }
        val cr = minOf(rx, ry)
        if (freshShader || lastMatRadius != cr) {
            rs.setFloatUniform("cornerRadius", cr)
            lastMatRadius = cr
        }
        if (freshShader || lastMatTr != tr || lastMatTg != tg || lastMatTb != tb || lastMatTa != ta) {
            rs.setFloatUniform("tint", tr, tg, tb, ta)
            lastMatTr = tr
            lastMatTg = tg
            lastMatTb = tb
            lastMatTa = ta
        }
        val sAmt = sweepAmt.coerceIn(0f, 1f)
        val useAberration = quality == GlassQuality.HIGH
        val rowStrength = if (quality == GlassQuality.FLUID) 20f else 28f
        val bevelPx = bevelDp * onePx
        val extrusionPx = extrusionDp * onePx
        val strengthPx = (if (rowFrame) rowStrength else 28f + 12f * f + 10f * sAmt) * onePx
        val aberrationPx = if (useAberration) (if (rowFrame) 5.5f else 6f + 3f * f + 3.5f * sAmt) * onePx else 0f
        val rimStrength = if (rowFrame) 0.88f else 0.90f + 0.35f * f + 0.28f * sAmt
        val rimFloor = if (rowFrame) 0.26f else 0.24f + 0.14f * f
        if (freshShader || lastMatBevel != bevelPx) {
            rs.setFloatUniform("bevelWidth", bevelPx)
            lastMatBevel = bevelPx
        }
        if (freshShader || lastMatExtrusion != extrusionPx) {
            rs.setFloatUniform("extrusion", extrusionPx)
            lastMatExtrusion = extrusionPx
        }
        if (freshShader || lastMatStrength != strengthPx) {
            rs.setFloatUniform("strength", strengthPx)
            lastMatStrength = strengthPx
        }
        if (freshShader || lastMatAberration != aberrationPx) {
            rs.setFloatUniform("aberration", aberrationPx)
            lastMatAberration = aberrationPx
        }
        if (freshShader || lastMatRimStrength != rimStrength) {
            rs.setFloatUniform("rimStrength", rimStrength)
            lastMatRimStrength = rimStrength
        }
        if (freshShader || lastMatRimFloor != rimFloor) {
            rs.setFloatUniform("rimFloor", rimFloor)
            lastMatRimFloor = rimFloor
        }
        if (materialPaint.shader !== rs) materialPaint.shader = rs
        materialPaint.alpha = alpha
        c.drawRoundRect(rect, rx, ry, materialPaint)
        return true
    }

    /**
     * Draws the single traveling liquid Material Glass lens behind the stationary TV app row icons,
     * clipped strictly to the row's scroll container so it never bleeds past viewport edges.
     */
    private fun drawRowLens(c: Canvas, backdrop: BitmapShader, host: android.view.ViewGroup, ox: Int, oy: Int) {
        if (!host.isShown || lensW <= 1f || lensH <= 1f) return
        val a = (lensAlpha * alphaOf(host)).toInt().coerceIn(0, 255)
        if (a <= 0) return
        host.getLocationInWindow(lensHostAt)
        parentScale(host)
        val rxPos = lensHostAt[0] - ox.toFloat() + lensCx * scale[0]
        val ryPos = lensHostAt[1] - oy.toFloat() + lensCy * scale[1]
        val hw = lensW * 0.5f * scale[0]
        val hh = lensH * 0.5f * scale[1]
        val crx = lensRadiusPx * scale[0]
        val cry = lensRadiusPx * scale[1]
        rect.set(rxPos - hw, ryPos - hh, rxPos + hw, ryPos + hh)

        c.save()
        var p = host.parent
        while (p != null && p !is android.widget.ScrollView && p !is android.widget.HorizontalScrollView) p = p.parent
        val scroller = p as? View
        if (scroller != null && scroller.getGlobalVisibleRect(lensClip)) {
            c.clipRect(lensClip.left - ox.toFloat(), lensClip.top - oy.toFloat(), lensClip.right - ox.toFloat(), lensClip.bottom - oy.toFloat())
        }

        val usedShader = drawMaterialShader(c, backdrop, crx, cry, a, lensFocusAmt, withTint = true, luminousLens = true, sweepAmt = lensSweepAmt)
        if (!usedShader) {
            val sh = sharpShader
            if (sh != null) {
                bindBgShader(sh, rect.centerX(), rect.centerY())
                lensPaint.shader = sh
                lensPaint.alpha = a
                c.drawRoundRect(rect, crx, cry, lensPaint)
            } else {
                bindBgShader(backdrop, rect.centerX(), rect.centerY())
                paint.shader = backdrop
                paint.alpha = a
                c.drawRoundRect(rect, crx, cry, paint)
            }
            val tint = if (rowMaterialTint != 0) rowMaterialTint else materialTint
            val lum = if (tint != 0) (Color.red(tint) * 299 + Color.green(tint) * 587 + Color.blue(tint) * 114) / 255000f else 0f
            lensTintPaint.color = if (tint != 0) tint or (0xFF shl 24) else 0xFF1F2228.toInt()
            lensTintPaint.alpha = ((((if (lum >= 0.5f) 0x54 else 0x66) + 0x0A * lensFocusAmt.coerceIn(0f, 1f)) * a) / 255f).toInt().coerceIn(0, 255)
            c.drawRoundRect(rect, crx, cry, lensTintPaint)
            light(c, crx, cry, a, lit = true, sheen = true, litAmt = lensFocusAmt)
        }
        val drawSweepSheen = quality == GlassQuality.HIGH || (quality == GlassQuality.BALANCED && Build.VERSION.SDK_INT >= 33)
        if (drawSweepSheen && lensSweepAmt > 0.01f) {
            val band = rect.width() * 0.58f
            val p = if (lensSweepDir >= 0f) lensSweepProgress else 1f - lensSweepProgress
            val sweepLeft = rect.left - band + p * (rect.width() + band)
            val rh = rect.height()
            if (lastSweepBand != band || lastSweepH != rh || lastSweepLeft != sweepLeft || lastSweepTop != rect.top) {
                unit.setScale(band, rh)
                unit.postTranslate(sweepLeft, rect.top)
                lensSweepPaint.shader.setLocalMatrix(unit)
                lastSweepBand = band
                lastSweepH = rh
                lastSweepLeft = sweepLeft
                lastSweepTop = rect.top
            }
            lensSweepPaint.alpha = (0x88 * lensSweepAmt * a / 255f).toInt().coerceIn(0, 255)
            c.drawRoundRect(rect, crx, cry, lensSweepPaint)
        }
        lensTarget?.get()?.let { glint(c, it, crx, cry, a, dirRight = lensSweepDir >= 0f) }
        c.restore()
    }

    /** The light on the pane: the sheen on its top half, brighter on the focused tile. */
    private fun light(c: Canvas, rx: Float, ry: Float, alpha: Int, lit: Boolean, sheen: Boolean, litAmt: Float = if (lit) 1f else 0f) {
        val rw = rect.width()
        val rh = rect.height()
        if (rh <= 0f || rw <= 0f) return
        if (sheen) {
            if (lastSheenH != rh || lastSheenTop != rect.top) {
                unit.setScale(1f, rh)
                unit.postTranslate(0f, rect.top)
                sheenPaint.shader.setLocalMatrix(unit)
                lastSheenH = rh
                lastSheenTop = rect.top
            }
            sheenPaint.alpha = (if (lit) alpha else alpha * 3 / 4) / (if (sharpShader != null) 2 else 1) // Clear: its rims show the light, a full sheen hazes it
            c.drawRoundRect(rect, rx, ry, sheenPaint)
        }
        if (edge == 0) return
        edgePaint.alpha = (if (lit) edge + EDGE_LIT else edge) * alpha / 255
        shadePaint.alpha = shade * alpha / 255
        if (material) {
            val f = litAmt.coerceIn(0f, 1f)
            bevelCoolPaint.alpha = ((0x80 + (0xCC - 0x80) * f) * alpha / 255).toInt()
            bevelWarmPaint.alpha = ((0x66 + (0xB3 - 0x66) * f) * alpha / 255).toInt()
            if (lastBevelL != rect.left || lastBevelT != rect.top || lastBevelW != rw || lastBevelH != rh) {
                unit.setScale(rw, rh)
                unit.postTranslate(rect.left, rect.top)
                bevelCoolPaint.shader.setLocalMatrix(unit)
                bevelWarmPaint.shader.setLocalMatrix(unit)
                lastBevelL = rect.left
                lastBevelT = rect.top
                lastBevelW = rw
                lastBevelH = rh
            }
            val h = bevelCoolPaint.strokeWidth / 2f
            rect.inset(h, h)
            val crx = maxOf(0f, rx - h)
            val cry = maxOf(0f, ry - h)
            c.drawRoundRect(rect, crx, cry, bevelCoolPaint)
            c.drawRoundRect(rect, crx, cry, bevelWarmPaint)
            rect.inset(-h, -h)
        } else {
            if (lastRimH != rh || lastRimTop != rect.top) {
                unit.setScale(1f, rh)
                unit.postTranslate(0f, rect.top)
                edgePaint.shader.setLocalMatrix(unit)
                shadePaint.shader.setLocalMatrix(unit)
                lastRimH = rh
                lastRimTop = rect.top
            }
            val h = edgePaint.strokeWidth / 2
            rect.inset(h, h)
            val crx = maxOf(0f, rx - h)
            val cry = maxOf(0f, ry - h)
            c.drawRoundRect(rect, crx, cry, edgePaint)
            c.drawRoundRect(rect, crx, cry, shadePaint)
            rect.inset(-h, -h)
        }
    }

    /**
     * The glint on the focused tile [v]: a new tile starts it, from the side focus came from. Only the top third of the
     * tile is drawn, so it runs along the top rim and its corners. Off with the system's animations off.
     */
    private fun glint(c: Canvas, v: View, rx: Float, ry: Float, alpha: Int, dirRight: Boolean? = null) {
        val now = SystemClock.uptimeMillis()
        val animOn = forceAnimations || android.animation.ValueAnimator.areAnimatorsEnabled()
        if (glintTile?.get() !== v) {
            glintTile = WeakReference(v)
            glintSince = now
            if (dirRight != null) glintRight = dirRight
            else if (!glintX.isNaN()) glintRight = rect.centerX() >= glintX
            glintX = rect.centerX()
            if (animOn) until = maxOf(until, now + GLINT_WAIT + GLINT_MS)
        }
        if (!animOn) return
        val t = glintAt(now - glintSince) ?: return
        val band = rect.width() * 0.35f
        val tx = rect.left - band + (if (glintRight) t else 1 - t) * (rect.width() + band)
        if (lastGlintBand != band || lastGlintTx != tx) {
            unit.setScale(band, 1f)
            unit.postTranslate(tx, 0f)
            glintPaint.shader.setLocalMatrix(unit)
            lastGlintBand = band
            lastGlintTx = tx
        }
        glintPaint.alpha = (GLINT_PEAK * kotlin.math.sin(Math.PI * t) * alpha / 255).toInt()
        c.save()
        c.clipRect(rect.left, rect.top, rect.right, rect.top + rect.height() / 3)
        val h = onePx / 2
        rect.inset(h, h)
        c.drawRoundRect(rect, maxOf(0f, rx - h), maxOf(0f, ry - h), glintPaint)
        rect.inset(-h, -h)
        c.restore()
    }

    /** The tile's alpha multiplied by every parent's, so a fading row takes its frost with it. */
    private fun alphaOf(v: View): Int {
        var a = 1f
        var c: View? = v
        while (c != null) {
            a *= c.alpha
            if (a <= 0f) return 0
            c = c.parent as? View
        }
        return (a * 255f + 0.5f).toInt().coerceIn(0, 255)
    }

    /** The scale every parent puts on the tile; [scale] gets x, then y. */
    private fun parentScale(v: View) {
        var x = 1f
        var y = 1f
        var p = v.parent
        while (p is View) {
            x *= p.scaleX
            y *= p.scaleY
            p = p.parent
        }
        scale[0] = x
        scale[1] = y
    }
}

/**
 * A pane's rim as a hairline: white along the [top], or black along the bottom, fading out by halfway up or down the
 * sides, so the two never meet as an outline. Its shader runs 0 to 1 down the pane: scaled to the pane before a draw.
 */
internal fun edgePaint(onePx: Float, top: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = onePx
    shader = android.graphics.LinearGradient(0f, 0f, 0f, 1f, if (top) intArrayOf(-1, 0) else intArrayOf(0, 0xFF000000.toInt()),
        if (top) floatArrayOf(0f, 0.5f) else floatArrayOf(0.5f, 1f), Shader.TileMode.CLAMP)
}

/** Draws the light [top] and the shaded [bottom] rim inside [r], with [unit] mapping their shaders to its height. */
internal fun rims(c: Canvas, r: RectF, rx: Float, ry: Float, unit: Matrix, top: Paint, bottom: Paint) {
    if (r.height() <= 0f || r.width() <= 0f) return
    unit.setScale(1f, r.height())
    unit.postTranslate(0f, r.top)
    val h = top.strokeWidth / 2 // inside the pane, so a clip does not cut it in half
    r.inset(h, h)
    val crx = maxOf(0f, rx - h)
    val cry = maxOf(0f, ry - h)
    for (p in arrayOf(top, bottom)) {
        p.shader.setLocalMatrix(unit)
        c.drawRoundRect(r, crx, cry, p)
    }
    r.inset(-h, -h)
}

/** Where a view at ([x], [y]) on a [screenW]x[screenH] screen finds itself in the blurred wallpaper: scale x, scale y, shift x, shift y. */
internal fun glassMapping(screenW: Int, screenH: Int, x: Int, y: Int) =
    floatArrayOf(screenW.toFloat() / GLASS_W, screenH.toFloat() / GLASS_H, -x.toFloat(), -y.toFloat())

/**
 * The look of a frosted surface: the blurred wallpaper that is under the [host] view, at the host's own place, then a
 * tint (dark or white) and a little light on the top edge, with no outline. The blur is the one the tiles use, so
 * nothing is blurred again, and what is behind the surface (tiles, cards) does not show through the text.
 * [round] is the corner radius, [flatRight]: the right corners run off the screen (a panel along the right edge).
 * [ref] is the view whose wallpaper the blur shows (the activity root), so a surface in another window (a menu, a
 * dialog) still finds its place in the same blur. Until there is a blur (a card opened at start), the tint is solid.
 */
internal class GlassDrawable(private val host: View) : android.graphics.drawable.Drawable() {
    // Dithered: a dark blur and a faint gradient have only a few levels, which show as bands on a big surface. A menu
    // or a panel is drawn once and then sits still, so the dither costs nothing that shows (the tiles of the row differ).
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val grainPaint = Paint().apply { shader = grainShader() }
    private val edgePaint = edgePaint(host.resources.displayMetrics.density, top = true).apply { alpha = MATERIAL.edge }
    private val shadePaint = edgePaint(host.resources.displayMetrics.density, top = false).apply { alpha = MATERIAL.shade }
    private val bevelPaint = edgePaint(host.resources.displayMetrics.density * 1.25f, top = true).apply {
        shader = LinearGradient(0f, 0f, 1f, 1f, intArrayOf(0x66D6F4FF, 0x18FFFFFF, 0), floatArrayOf(0f, 0.35f, 0.65f), Shader.TileMode.CLAMP)
    }
    private val edgeMatrix = Matrix()
    private val matrix = Matrix()
    private val rect = RectF()
    private val at = IntArray(2)
    private val origin = IntArray(2)
    private var shader: BitmapShader? = null
    private var gloss: android.graphics.LinearGradient? = null
    var material = true
    var edgeAlpha = MATERIAL.edge
    var shadeAlpha = MATERIAL.shade
    var round = 0f
    var flatRight = false
    var ref: View? = null // the view the blur was made for; its size and place fix the mapping
    var wash = 0
    var highlight = 0 // white at the top edge, fading out: the light of the glass
        set(v) {
            field = v
            updateGloss()
        }

    /** The blur to paint, or null for a plain solid [wash] (a plain background has nothing to blur). */
    fun setBlur(b: Bitmap?) {
        shader = b?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        invalidateSelf()
        host.invalidate()
    }

    override fun onBoundsChange(r: Rect) {
        updateGloss()
    }

    private fun updateGloss() {
        val top = bounds.top.toFloat()
        val h = minOf(bounds.height().toFloat(), 120f * host.resources.displayMetrics.density)
        gloss = if (h > 0f) android.graphics.LinearGradient(0f, top, 0f, top + h, highlight, 0, Shader.TileMode.CLAMP) else null
    }

    override fun draw(c: Canvas) {
        rect.set(bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), bounds.bottom.toFloat())
        if (flatRight) rect.right += round
        shader?.let { s ->
            host.getLocationOnScreen(at)
            var effSx = host.scaleX
            var effSy = host.scaleY
            var p = host.parent
            while (p is View) {
                effSx *= p.scaleX
                effSy *= p.scaleY
                p = p.parent
            }
            val safeSx = if (kotlin.math.abs(effSx) > 0.01f) effSx else 1f
            val safeSy = if (kotlin.math.abs(effSy) > 0.01f) effSy else 1f
            val x = at[0] + bounds.left * safeSx
            val y = at[1] + bounds.top * safeSy
            val r = ref
            if (r != null && r.isAttachedToWindow && r.width > 0 && r.height > 0) {
                // The blur covers the activity's wallpaper, not the display: a menu or a panel in another window
                // finds its place in that same picture, and scaling compensates for animated transforms (SettingsPanel).
                r.getLocationOnScreen(origin)
                val sx = r.width.toFloat() / GLASS_W
                val sy = r.height.toFloat() / GLASS_H
                matrix.setScale(sx / safeSx, sy / safeSy)
                matrix.postTranslate((origin[0] - x) / safeSx, (origin[1] - y) / safeSy)
            } else {
                val m = glassMapping(host.resources.displayMetrics.widthPixels, host.resources.displayMetrics.heightPixels, x.toInt(), y.toInt())
                matrix.setScale(m[0] / safeSx, m[1] / safeSy)
                matrix.postTranslate(m[2] / safeSx, m[3] / safeSy)
            }
            s.setLocalMatrix(matrix)
            paint.shader = s
            c.drawRoundRect(rect, round, round, paint)
            if (!material) c.drawRoundRect(rect, round, round, grainPaint) // Frosted uses grain; Material Glass stays optically smooth
        }
        // Without a blur the tint is solid: see-through, the tiles and posters behind would show under the text.
        tintPaint.color = if (shader == null) wash or (0xFF shl 24) else wash
        c.drawRoundRect(rect, round, round, tintPaint)
        if (highlight != 0) {
            tintPaint.shader = gloss
            c.drawRoundRect(rect, round, round, tintPaint)
            tintPaint.shader = null
        }
        // The rims: Material Glass adds a subtle diagonal cool specular bevel on top of the directional rim.
        if (shader != null && edgeAlpha > 0) {
            edgePaint.alpha = edgeAlpha
            shadePaint.alpha = shadeAlpha
            rims(c, rect, round, round, edgeMatrix, edgePaint, shadePaint)
            if (material && rect.width() > 0f && rect.height() > 0f) {
                edgeMatrix.setScale(rect.width(), rect.height())
                edgeMatrix.postTranslate(rect.left, rect.top)
                val h = bevelPaint.strokeWidth / 2f
                rect.inset(h, h)
                bevelPaint.shader.setLocalMatrix(edgeMatrix)
                c.drawRoundRect(rect, maxOf(0f, round - h), maxOf(0f, round - h), bevelPaint)
                rect.inset(-h, -h)
            }
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
}

/** A menu, a card or a panel in frosted glass (see [GlassDrawable]), with the children on top. */
internal class GlassBox @JvmOverloads constructor(context: Context, attrs: android.util.AttributeSet? = null) : android.widget.LinearLayout(context, attrs) {
    val glass = GlassDrawable(this)

    init {
        setWillNotDraw(false)
    }

    override fun onDraw(c: Canvas) {
        // Glass off: the view still draws for its plain background, and an unstyled glass would paint solid black on it.
        if (willNotDraw()) return
        glass.setBounds(0, 0, width, height)
        glass.draw(c)
    }
}

/** The nearest parent of type [T], or null. */
internal inline fun <reified T> android.view.View.ancestor(): T? {
    var p = parent
    while (p != null && p !is T) p = p.parent
    return p as T?
}
