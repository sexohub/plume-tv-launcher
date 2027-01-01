package dev.plume.home

import android.app.ActivityManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.ACCENTS
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.MainActivity.Companion.GLYPHS
import dev.plume.MainActivity.Companion.GREYSCALE
import dev.plume.MainActivity.Companion.HDMI
import dev.plume.MainActivity.Companion.INK_MARK
import dev.plume.MainActivity.Companion.ROW_TILES
import dev.plume.R
import dev.plume.theme.Items
import dev.plume.ui.FROSTED
import dev.plume.ui.GlassFrameMonitor
import dev.plume.ui.GlassQuality
import dev.plume.ui.MATERIAL
import dev.plume.ui.MaterialMotion
import dev.plume.ui.SpringConfig
import dev.plume.ui.SpringState
import dev.plume.ui.dp
import dev.plume.ui.fittingLabel
import dev.plume.ui.initialGlassQuality
import dev.plume.ui.materialPressedCornerDp
import dev.plume.ui.runTween
import dev.plume.wallpaper.glassActive
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The icon styles, in the order the setting steps through them. */
internal val ICON_STYLE_KEYS = listOf("mono", "colour", "banner", "bannermono")

/** Banner and Monochrome banner: the row shows the apps' own pictures in 16:9 tiles. */
internal fun isBannerStyle(style: String) = style.startsWith("banner")

/** The style a stored choice means. Before styles, Colour was an on/off setting ([oldColour]): it decides until a style is picked. */
internal fun iconStyleOf(stored: String?, oldColour: Boolean) =
    stored?.takeIf { it in ICON_STYLE_KEYS } ?: if (oldColour) "colour" else "mono"

/**
 * [art] is a banner-shaped icon pack picture, already decoded for the home tile by [IconPacks].
 * Raster banners narrower than the tile they will fill fall back to the app's mark instead of being stretched;
 * scalable (vector/adaptive) artwork has no raster source and stays sharp at any size.
 */
internal fun MainActivity.bannerTile(a: App, art: Drawable? = null, isPackArt: Boolean = art != null): View? {
    if (a.pkg.startsWith(HDMI)) return null
    val banner = art ?: homeApps.appBanner(a) ?: return null
    // Compare against the tile it will actually fill at the current Size setting, not the Standard tile: a 320×180
    // banner is sharp at Standard and Large on a 1080p UI, but must fall back to the mark instead of stretching at
    // Largest (or at a high-density UI). Pack art is already decoded for the tile, so allow the small tolerance of
    // its per-icon pixel cap before treating it as too small.
    val targetWidth = homeApps.bannerTargetWidth()
    val neededWidth = if (isPackArt && targetWidth != null) minOf(targetWidth * 15 / 16, MAX_PACK_BITMAP_SIDE) else targetWidth
    val sourceWidth = banner.rasterSourceWidth()
    if (neededWidth != null && sourceWidth in 1 until neededWidth) return null
    // Drawn once, centre-cropped, at the tile's exact size: a row of banners then costs ~80 KB each, not the
    // banner's own size, and the full-size banner isn't kept. An icon-size column's width isn't known until layout.
    val w = homeApps.bannerWidth()
    val bmp = w?.let { bannerBitmap(banner, it) }
    // Monochrome banner: grey at rest, in colour while selected, as the marks brighten in dark mode.
    val grey = homeApps.iconStyle() == "bannermono"
    val rest = if (dark) 0.8f else 1f
    val pic = ImageView(this).apply {
        bmp?.let { setImageBitmap(it) }
        scaleType = ImageView.ScaleType.FIT_XY
        if (grey) { colorFilter = GREYSCALE; alpha = rest }
    }
    // A colour banner rests dimmed a little, so the selected one, risen out of the row, also stands out in
    // brightness. The dim fades over the same 160 ms as the lift.
    val dim = View(this).apply { setBackgroundColor(Color.BLACK); alpha = if (grey) 0f else look.bannerDim }
    val col = FrameLayout(this).apply {
        addView(pic, MATCH_PARENT, MATCH_PARENT)
        addView(dim, MATCH_PARENT, MATCH_PARENT)
        tag = a.pkg
        setOnClickListener { launch(a) }
    }
    if (w == null) {
        // An icon-size column banner fills the column: rasterize once the column's box is measured, not at a row
        // tile width.
        val onLayout = object : View.OnLayoutChangeListener {
            override fun onLayoutChange(v: View, left: Int, top: Int, right: Int, bottom: Int,
                                        oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int) {
                val width = homeApps.bannerWidth() ?: return
                if (right - left != width) return
                v.removeOnLayoutChangeListener(this)
                bannerBitmap(banner, width)?.let { pic.setImageBitmap(it) }
            }
        }
        col.addOnLayoutChangeListener(onLayout)
    }
    style(col, dp(look.shape.tileRadius), card = false, lift = partLift(look.focus.lift, BANNER_LIFT), rise = !homeApps.iconColumn()) { focused ->
        val animOn = homeApps.animationsAllowed()
        val force = homeApps.forceAnimationsOn()
        if (!grey) dim.runTween(animOn, force, look.focus.duration, alpha = if (focused) 0f else look.bannerDim)
        if (!grey) return@style
        pic.colorFilter = if (focused) null else GREYSCALE
        pic.runTween(animOn, force, look.focus.duration, alpha = if (focused) 1f else rest)
    }
    return col
}

/** Width of the raster source in [Drawable], or 0 when the artwork is scalable (vector/adaptive) and never soft. */
private fun Drawable.rasterSourceWidth(): Int = when (this) {
    is BitmapDrawable -> bitmap?.width ?: 0
    is LayerDrawable -> (0 until numberOfLayers).mapNotNull { getDrawable(it)?.rasterSourceWidth()?.takeIf { w -> w > 0 } }.maxOrNull() ?: 0
    is DrawableWrapper -> drawable?.rasterSourceWidth() ?: 0
    else -> 0
}

/** The banner centre-cropped into a 16:9 [w]-wide bitmap, or null when that leaves nothing to draw. */
private fun bannerBitmap(banner: Drawable, w: Int): Bitmap? {
    val h = w * 9 / 16
    if (w <= 0 || h <= 0) return null
    val bw = banner.intrinsicWidth.takeIf { it > 0 } ?: w
    val bh = banner.intrinsicHeight.takeIf { it > 0 } ?: h
    val scale = maxOf(w.toFloat() / bw, h.toFloat() / bh)
    val dw = (bw * scale).toInt()
    val dh = (bh * scale).toInt()
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    banner.filterBitmap()
    banner.setBounds((w - dw) / 2, (h - dh) / 2, (w - dw) / 2 + dw, (h - dh) / 2 + dh)
    banner.draw(Canvas(bmp))
    return bmp
}

/** The home row shows marks only by default (see rowNames); the All apps grid always labels them. */
internal fun MainActivity.appTile(a: App, labeled: Boolean = true, window: Boolean = false, forceName: Boolean = false): View {
    val component = if (a.pkg.startsWith(HDMI)) null else a.launch.component?.flattenToString()
    val bannerRow = !labeled && !window && isBannerStyle(homeApps.iconStyle())
    val uploadedBanner = if (bannerRow) AppPictures.read(this, a.pkg, banner = true) else null
    if (bannerRow) {
        // Order: the person's uploaded banner, then banner-shaped pack art, then the app's own banner. All go
        // through bannerTile, so Banner and Monochrome banner treat them the same at every row size.
        val packArt = if (uploadedBanner == null) component?.let { iconPack?.banner(resources, it) } else null
        bannerTile(a, uploadedBanner ?: packArt, isPackArt = packArt != null)?.let { it.contentDescription = a.label; return it }
    }
    val uploadedIcon = if (!labeled && !a.pkg.startsWith(HDMI) && !bannerRow) AppPictures.read(this, a.pkg, banner = false) else null
    component?.let { iconPack?.icon(resources, it) }?.let { packed ->
        // A person's uploaded icon keeps precedence over a globally selected pack.
        if (labeled || bannerRow || uploadedIcon == null) {
            val drawable = homeApps.customIcon(a.pkg) ?: packed
            if (!homeApps.colourIcons()) drawable.colorFilter = GREYSCALE
            return tile(a.label.takeIf { labeled }, drawable, false, a.pkg) { launch(a) }
                .apply { contentDescription = a.label }
        }
    }
    val logo = LOGOS[a.pkg]
    val custom = uploadedIcon
        ?.apply { if (!homeApps.colourIcons()) colorFilter = GREYSCALE }
        ?: homeApps.customIcon(a.pkg)
    val name = a.label.takeIf { labeled }
    // Colour mode keeps the same marks, tinted with the brand colour (or the colour the app's icon is mostly).
    val colour = homeApps.colourIcons()
    // A banner style, an app with no banner: its own colour behind its mark in white, so the row doesn't mix pictures
    // and grey squares. HDMI tiles keep the plain mark.
    val onColour = !labeled && isBannerStyle(homeApps.iconStyle()) && !a.pkg.startsWith(HDMI)
    val t = when {
        custom != null -> tile(name, custom, false, a.pkg) { launch(a) }
        a.pkg.startsWith(HDMI) -> tile(name, a.icon, true, a.pkg,
            tint = BRAND_COLOURS[hdmiIcon(a.label, true)]?.takeIf { colour }) { launch(a) }
        logo != null -> tile(name.takeIf { forceName || !logo.second }, getDrawable(logo.first)!!, true, a.pkg,
            wordmarkInset = if (!logo.second) null else if (labeled) dp(28) else (dp(14) * homeApps.rowScale()).toInt(),
            tint = if (onColour && BRAND_COLOURS[a.pkg] != null) Color.WHITE else BRAND_COLOURS[a.pkg]?.takeIf { colour }) { launch(a) }
            .also { if (onColour) BRAND_COLOURS[a.pkg]?.let { c -> it.backgroundTintList = ColorStateList.valueOf(homeApps.deepen(c)) } }
        else -> cachedGlyph(a, labeled)?.let { g ->
            val accent = cachedAccent(a)
            tile(name, g, true, a.pkg, tint = if (onColour && accent != null) Color.WHITE else if (colour) accent else null) { launch(a) }
                .also { if (onColour && accent != null) it.backgroundTintList = ColorStateList.valueOf(homeApps.deepen(accent)) }
        }
            ?: if (colour || onColour) tile(name, a.icon.constantState?.newDrawable(resources) ?: a.icon, false, a.pkg) { launch(a) }
            // A copy: greying the shared icon itself would keep it grey after switching to colour.
            else tile(name, (a.icon.constantState?.newDrawable(resources) ?: a.icon).mutate().apply { colorFilter = GREYSCALE }, false, a.pkg) { launch(a) }
    }
    t.contentDescription = a.label
    return t
}

/**
 * An app as one line of an icon-size column: its square tile ([size] dp), and its name beside it when [named]. The
 * line takes focus and lifts/rises with the theme's focus tokens; the tile brightens to the lit card/glass fill
 * instead of drawing a plate, and with no name the tile still sits at the line's start, so icons line up with and
 * without names. The tile is [appTile]'s, so every icon style, picture and fallback stays as the row has them.
 */
internal fun MainActivity.iconRow(a: App, size: Int, named: Boolean): View {
    val tile = appTile(a, labeled = false).apply { isFocusable = false }
    // A wordmark is cropped to fill a wide row tile; a square tile fits it whole inside its inset instead.
    val mark = (tile as? ViewGroup)?.getChildAt(0) as? ImageView
    mark?.takeIf { it.scaleType == ImageView.ScaleType.CENTER_CROP }?.scaleType = ImageView.ScaleType.FIT_CENTER
    val radius = dp(look.shape.tileRadius)
    val rest = tile.background
    val lit = if (dark) rimCard(radius, lit = true, frosted = glassActive()) else Baked(baked, cardBakeKey(look, lookRev, radius, lit = true),
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(look.cardLitTop, look.cardLitBottom)).apply {
            setDither(true)
            cornerRadius = radius.toFloat()
        })
    val name = if (named) fittingLabel(a.label, look.type.tileLabelSize.toFloat(), look).apply { gravity = Gravity.CENTER_VERTICAL } else null
    val line = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(dp(8), 0, dp(if (named) 12 else 8), 0)
        addView(tile, LinearLayout.LayoutParams(dp(size), dp(size)))
        name?.let { addView(it, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(16) }) }
        tag = a.pkg
        contentDescription = a.label
        setOnClickListener { tile.performClick() }
    }
    style(line, radius, card = false, sheen = false, shadow = false) { focused ->
        tile.background = if (focused) lit else rest
        if (dark) mark?.runTween(homeApps.animationsAllowed(), homeApps.forceAnimationsOn(), look.focus.duration, alpha = if (focused) 1f else 0.8f)
        if (glassActive()) glass.kick(260) // the line's lift moves its frosted tile
        homeApps.paintRow(line)
        name?.setActive(focused && !homeApps.editing) // a name too wide for its line scrolls while selected, not while moving
    }
    line.background = null
    line.clipToOutline = false // no outline or clip around the line; the tile clips itself
    return line
}

/** White card: logo on top, name underneath. With no label the mark sits alone, centred, at one size. */
internal fun MainActivity.tile(label: String?, icon: Drawable, mono: Boolean, tag: String, wordmarkInset: Int? = null, tint: Int? = null, onClick: () -> Unit): View {
    val col = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
    }
    val img = ImageView(this).apply {
        setImageDrawable(icon.mutate().filterBitmap())
        scaleType = ImageView.ScaleType.FIT_CENTER
        if (mono) {
            setColorFilter(tint ?: fg)
            if (tint == null) this.tag = INK_MARK // no explicit tint: fitInk retints it against the wallpaper
        }
    }
    val text = label?.let {
        fittingLabel(it, look.type.tileLabelSize.toFloat(), look).apply {
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(7), dp(6), 0)
        }
    }
    // Same card as light mode; in dark the marks rest slightly dimmed and brighten with focus.
    val restLogo = if (dark) 0.8f else 1f
    val restText = if (dark) 0.65f else 1f
    img.alpha = restLogo
    text?.alpha = restText
    style(col, dp(look.shape.tileRadius), card = true) { focused ->
        text?.setActive(focused) // a name too wide for the tile scrolls while it is selected
        if (!dark) return@style
        val animOn = homeApps.animationsAllowed()
        val force = homeApps.forceAnimationsOn()
        img.runTween(animOn, force, look.focus.duration, alpha = if (focused) 1f else restLogo)
        text?.runTween(animOn, force, look.focus.duration, alpha = if (focused) 1f else restText)
    }
    if (text == null) {
        // Icons share one height. Wordmarks sit in a square viewport, so fit them by width instead
        // (crop the empty top and bottom) or they shrink to a sliver.
        if (wordmarkInset != null) {
            img.scaleType = ImageView.ScaleType.CENTER_CROP
            img.setPadding(wordmarkInset, 0, wordmarkInset, 0)
        } else {
            val s = homeApps.rowScale() // only home row tiles have no name: All apps keeps its one size
            val v = ((if (isBannerStyle(homeApps.iconStyle())) dp(8) else dp(20)) * s).toInt() // banner rows are shorter
            val h = (dp(16) * s).toInt()
            img.setPadding(h, v, h, v)
        }
        col.addView(img, LinearLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    } else {
        col.addView(img, LinearLayout.LayoutParams(MATCH_PARENT, dp(26)))
        col.addView(text, LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }
    col.tag = tag
    col.setOnClickListener { onClick() }
    return col
}

internal const val MAX_GLYPH_RENDER = 768

/** Full pixel size to render a glyph for a display box: 1.25× leaves headroom for focus lift without softening. */
internal fun glyphRenderSide(boxPx: Int): Int =
    ((boxPx.coerceAtLeast(1).toLong() * 5 + 3) / 4).coerceAtMost(MAX_GLYPH_RENDER.toLong()).toInt()

/** Second-pass render size after a probe's trimmed symbol is too small: scales by the inverse cropped area, capped. */
internal fun glyphRefineSide(probeSide: Int, wantedSide: Int): Int {
    if (probeSide <= 0 || probeSide >= wantedSide) return probeSide
    val needed = ((wantedSide.toLong() * wantedSide + probeSide - 1) / probeSide)
        .coerceAtMost(MAX_GLYPH_RENDER.toLong()).toInt()
    return maxOf(probeSide, needed)
}

internal data class CachedGlyph(val side: Int, val bitmap: Bitmap?)

/**
 * A mono mark from an adaptive icon's foreground layer (its symbol, without the coloured backplate),
 * cropped to the safe zone. Brightness becomes opacity: the light symbol becomes the mark, and dark
 * details in it (a note inside a circle) become holes, so the mono tint keeps them. Null for old
 * single-layer icons and for photo-like layers that fill the square, which keep the greyscale look.
 *
 * Rendered to [targetSide] display pixels; a probe pass measures how much of the safe zone the symbol
 * actually fills, then a second pass renders larger so small symbols still have enough pixels after
 * trimming and scaling to the tile ([glyphRefineSide]).
 */
internal fun MainActivity.glyph(icon: Drawable, targetSide: Int): Bitmap? {
    val wanted = targetSide.coerceIn(1, MAX_GLYPH_RENDER)
    val probe = glyphBitmap(icon, wanted) ?: return null
    val refined = glyphRefineSide(probe.width, wanted)
    if (refined <= wanted) return probe
    probe.recycle()
    return glyphBitmap(icon, refined)
}

private fun MainActivity.glyphBitmap(icon: Drawable, size: Int): Bitmap? {
    val fg = (icon as? AdaptiveIconDrawable)?.foreground ?: return null
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    // Layers are 108dp with the symbol inside the middle 72dp; drawing at 1.5x crops to that.
    val oldBounds = Rect()
    fg.copyBounds(oldBounds)
    try {
        fg.filterBitmap()
        fg.setBounds(-size / 4, -size / 4, size * 5 / 4, size * 5 / 4)
        fg.draw(Canvas(bmp))
    } finally {
        fg.setBounds(oldBounds)
    }
    val px = IntArray(size * size)
    bmp.getPixels(px, 0, size, 0, 0, size, size)
    var opaque = 0
    for (c in px) if (Color.alpha(c) > 200) opaque++
    if (opaque > px.size * 0.7) { bmp.recycle(); return null } // a picture, not a symbol
    var peak = 0
    for (i in px.indices) {
        val c = px[i]
        val a = (Color.alpha(c) * (0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)) / 255f).toInt()
        px[i] = a
        if (a > peak) peak = a
    }
    if (peak <= 0) { bmp.recycle(); return null }
    // Stretch so the brightest part is fully opaque: an orange symbol shouldn't look dimmer than a white one.
    var l = size; var r = -1; var t = size; var b = -1
    for (y in 0 until size) for (x in 0 until size) {
        val i = y * size + x
        val a = (px[i] * 255 / peak).coerceAtMost(255)
        px[i] = Color.argb(a, 255, 255, 255)
        if (a > 40) {
            if (x < l) l = x
            if (x > r) r = x
            if (y < t) t = y
            if (y > b) b = y
        }
    }
    if (r < 0) { bmp.recycle(); return null }
    bmp.setPixels(px, 0, size, 0, 0, size, size)
    // Trim to the visible mark (as a square, centred), so small symbols fill the tile like the logos do.
    val side = maxOf(r - l, b - t) + 1
    val x = ((l + r + 1 - side) / 2).coerceIn(0, size - side)
    val y = ((t + b + 1 - side) / 2).coerceIn(0, size - side)
    val cropped = Bitmap.createBitmap(bmp, x, y, side, side)
    if (cropped !== bmp) bmp.recycle()
    return cropped
}

/** glyph() walks every pixel, too slow to redo on each row rebuild; kept per app and target size until it changes. */
internal fun MainActivity.cachedGlyph(a: App, labeled: Boolean = false): Drawable? {
    val side = glyphRenderSide(homeApps.glyphBoxPx(labeled))
    val cached = GLYPHS[a.pkg]
    val bmp = if (cached != null && cached.side >= side) cached.bitmap else {
        val made = glyph(a.icon, side)
        GLYPHS[a.pkg] = CachedGlyph(side, made)
        made
    }
    return bmp?.let { BitmapDrawable(resources, it).filterBitmap() }
}

/**
 * The colour an icon is mostly, for tinting its mark: the biggest hue among its vivid pixels (backplate
 * included, which is where most apps keep their colour). Null if it's all greys, or too close to the
 * card colour to read on it; the mark then stays the theme's mono colour.
 */
internal fun MainActivity.accent(icon: Drawable): Int? {
    val size = 32
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    icon.constantState?.newDrawable(resources)?.apply { setBounds(0, 0, size, size) }?.draw(Canvas(bmp)) ?: run { bmp.recycle(); return null }
    val px = IntArray(size * size).also { bmp.getPixels(it, 0, size, 0, 0, size, size) }
    bmp.recycle()
    val hsv = FloatArray(3)
    val buckets = px.filter { Color.alpha(it) > 200 }
        .filter { Color.colorToHSV(it, hsv); hsv[1] > 0.35f && hsv[2] > 0.3f }
        .groupBy { Color.colorToHSV(it, hsv); (hsv[0] / 30).toInt() } // 12 hue buckets
    val top = buckets.values.maxByOrNull { it.size }?.takeIf { it.size > px.size / 20 } ?: return null
    return Color.rgb(top.sumOf { Color.red(it) } / top.size, top.sumOf { Color.green(it) } / top.size, top.sumOf { Color.blue(it) } / top.size)
}

/** accent() per app, kept like GLYPHS; the contrast check is per theme, so it runs on every use. */
internal fun MainActivity.cachedAccent(a: App): Int? {
    val c = if (a.pkg in ACCENTS) ACCENTS[a.pkg] else accent(a.icon).also { ACCENTS[a.pkg] = it }
    val lum = c?.let { Color.luminance(it) } ?: return null
    return c.takeIf { if (dark) lum > 0.08f else lum < 0.6f }
}

/** How much more a banner grows than an icon tile: the theme's lift times this, as growth over 1. */
internal const val BANNER_LIFT = 1.5f

/** How much more a Continue watching card grows than an icon tile. */
internal const val CARD_LIFT = 1.25f

/**
 * The theme's [lift] for a part that grows [part] times as much: Classic's 1.08 gives banners 1.12 and cards 1.1,
 * as they always had, and a theme with no lift (1.0) gets none anywhere.
 */
internal fun partLift(lift: Float, part: Float) = 1 + (lift - 1) * part

/**
 * The scale a focused tile or card of [width] px grows to. It stops short of the gap ([gap] px), so even at the
 * largest size it doesn't cover its neighbours: each side grows by at most 0.6 of the gap, and never past the
 * scroller's [side] bleed, where it would be clipped.
 */
internal fun focusGrow(lift: Float, gap: Float, width: Float, side: Float) = minOf(lift, 1 + minOf(gap * 1.2f, side * 2) / width)

/** Classic's rise in dp: a theme's rise scales the lift-up against it. */
internal const val CLASSIC_RISE = 4

/**
 * How far a focused tile or card of [height] px rises: 6 % of its height, at least [floor] (4 dp), scaled by the
 * theme's [rise] against [CLASSIC_RISE]. Classic is unchanged, a theme's 2 rises half as far and 0 not at all. It
 * stops where the tile, grown to [grow], would leave the [top] room above it (the scroller's bleed, or a row title's gap).
 */
internal fun focusRise(height: Float, grow: Float, floor: Float, rise: Int, top: Float): Float {
    val classic = maxOf(height * 0.06f, floor)
    val scaled = classic * rise / CLASSIC_RISE
    return minOf(scaled, maxOf(0f, top - height * (grow - 1) / 2))
}

/**
 * tvOS-style focus, no outline: the focused card lifts (scale + shadow). Light mode adds a soft
 * top sheen; dark mode brightens the glass gradient instead (a white sheen would haze it grey).
 * Only transform/alpha/colour change, so it stays on the GPU and costs no re-layout.
 */
internal fun MainActivity.style(v: View, radius: Int, card: Boolean, lift: Float = look.focus.lift, frost: Boolean = true, rise: Boolean = true, top: Int = BLEED_TOP, sheen: Boolean = true, shadow: Boolean = true, onFocus: ((Boolean) -> Unit)? = null) {
    fun gradient(top: Int, bottom: Int) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
        cornerRadius = radius.toFloat()
        setDither(true)
    }
    val sheenLayer = Baked(baked, sheenKey(look, lookRev, radius), gradient(look.sheenTop, look.sheenBottom)).apply { alpha = 0 }
    val rest = if (card) Baked(baked, cardBakeKey(look, lookRev, radius, lit = false), gradient(look.cardRestTop, look.cardRestBottom)) else null
    val lit = if (card) Baked(baked, cardBakeKey(look, lookRev, radius, lit = true), gradient(look.cardLitTop, look.cardLitBottom)) else null
    val frosted = frost && card && glassActive()
    if (frosted) glass.add(v, radius.toFloat(), sheen)
    v.background = if (dark && card) rimCard(radius, false, frosted = frosted) else rest ?: GradientDrawable().apply { cornerRadius = radius.toFloat() }
    if (!dark && sheen) v.foreground = sheenLayer
    v.clipToOutline = true
    v.elevation = if (card) dp(2).toFloat() else 0f
    v.isFocusable = true
    v.isClickable = true
    v.defaultFocusHighlightEnabled = false
    v.setOnLongClickListener { if (!holdFired) fireHold(v); true }

    val motion = MaterialTileMeta(radius.toFloat(), lift, rise, top, shadow, frosted, card)
    TILE_MOTION_META[v] = motion

    // Focus can land before the first layout (cold start, re-render, recreation): finish the lift once measured.
    var pendingFocus: View.OnLayoutChangeListener? = null
    fun useMaterialMotion(): Boolean =
        glassActive() && look.glass.active == MATERIAL
    fun usesRowLens(parent: ViewGroup?): Boolean =
        useMaterialMotion() && parent != null && parent === homeApps.host && homeApps.items == Items.ROW && !isBannerStyle(homeApps.iconStyle())

    fun applyFocus(focused: Boolean) {
        if (focused && (v.width <= 0 || v.height <= 0)) {
            if (pendingFocus == null) {
                val onLayout = object : View.OnLayoutChangeListener {
                    override fun onLayoutChange(view: View, left: Int, top: Int, right: Int, bottom: Int,
                                                oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int) {
                        if (view.isFocused && view.width > 0 && view.height > 0) {
                            view.removeOnLayoutChangeListener(this)
                            pendingFocus = null
                            applyFocus(true)
                        } else if (!view.isFocused) {
                            view.removeOnLayoutChangeListener(this)
                            pendingFocus = null
                        }
                    }
                }
                pendingFocus = onLayout
                v.addOnLayoutChangeListener(onLayout)
            }
            return
        }
        pendingFocus?.let { v.removeOnLayoutChangeListener(it); pendingFocus = null }
        val parent = v.parent as? ViewGroup
        if (useMaterialMotion() && parent != null) {
            val driver = ROW_MOTION_DRIVERS.getOrPut(parent) { RowMotionDriver(this, parent) }
            driver.onTileFocus(v, focused)
            return
        }
        if (parent != null && parent === homeApps.host) {
            glass.releaseRowLens(parent)
        }
        val grow = if (focused) focusGrow(lift, dp(look.space.gridGap).toFloat(), v.width.toFloat(), dp(BLEED_SIDE).toFloat()) else 1f
        v.runTween(
            animate = homeApps.animationsAllowed(),
            force = homeApps.forceAnimationsOn(),
            durationMs = look.focus.duration,
            interpolator = DECELERATE,
            scaleX = grow,
            scaleY = grow,
            translationY = if (focused && rise) -focusRise(v.height.toFloat(), grow, dp(CLASSIC_RISE).toFloat(), look.focus.rise, dp(top).toFloat()) else 0f,
            translationZ = if (focused && shadow) dp(14).toFloat() else 0f,
        )
    }

    // Drive full-bump spring presses on touch/DPAD without intercepting clicks or navigation.
    v.setOnTouchListener { view, ev ->
        if (useMaterialMotion()) {
            val parent = view.parent as? ViewGroup
            val driver = parent?.let { ROW_MOTION_DRIVERS.getOrPut(it) { RowMotionDriver(this, it) } }
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> driver?.onTilePress(view, true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> driver?.onTilePress(view, false)
            }
        }
        false
    }
    v.setOnKeyListener { view, keyCode, ev ->
        if (useMaterialMotion() && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_BUTTON_A)) {
            val parent = view.parent as? ViewGroup
            val driver = parent?.let { ROW_MOTION_DRIVERS.getOrPut(it) { RowMotionDriver(this, it) } }
            when (ev.action) {
                KeyEvent.ACTION_DOWN -> if (ev.repeatCount == 0) driver?.onTilePress(view, true)
                KeyEvent.ACTION_UP -> driver?.onTilePress(view, false)
            }
        }
        false
    }

    // A tile built before the box width is known is laid out once at the fallback size before the row resizes it:
    // finish the lift against the size it finally has, not that transient one.
    v.addOnLayoutChangeListener { view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
        if (view.isFocused && (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)) applyFocus(true)
    }
    v.setOnFocusChangeListener { _, focused ->
        val rowLens = usesRowLens(v.parent as? ViewGroup)
        sheenLayer.alpha = if (focused && !rowLens) 255 else 0
        if (rowLens && card && v.backgroundTintList == null) {
            v.background = null
        } else if (card && dark) {
            v.background = rimCard(radius, focused, frosted = frosted)
        } else if (card) {
            v.background = if (focused) lit else rest
        }
        if (frosted) glass.kick(if (useMaterialMotion()) 480 else 260) // the lift or lens moves: its glass follows
        applyFocus(focused)
        onFocus?.invoke(focused)
    }
}

private class MaterialTileMeta(
    val restRadiusPx: Float,
    val lift: Float,
    val rise: Boolean,
    val topBleedDp: Int,
    val shadow: Boolean,
    val frosted: Boolean,
    val card: Boolean,
)

private class TileSpringRig(restRadiusPx: Float) {
    val scale = SpringState(1f, 0f)
    val squishX = SpringState(1f, 0f)
    val riseY = SpringState(0f, 0f)
    val shoveX = SpringState(0f, 0f)
    val cornerPx = SpringState(restRadiusPx, 0f)
    val focusAmt = SpringState(0f, 0f)
    val press = SpringState(0f, 0f)
    var pressing = false
    var pendingRelease = false
}

private val TILE_MOTION_META = WeakHashMap<View, MaterialTileMeta>()
private val ROW_MOTION_DRIVERS = WeakHashMap<ViewGroup, RowMotionDriver>()

/** Clears cached row-lens/spring state when a container's children are rebuilt (for example after refreshHome). */
internal fun resetRowMotion(parent: ViewGroup) {
    ROW_MOTION_DRIVERS[parent]?.reset()
}

/** Cancels any queued Connected Group launch (for example when Home is paused before the burst finishes). */
internal fun cancelPendingLaunch(parent: ViewGroup) {
    ROW_MOTION_DRIVERS[parent]?.cancelPendingLaunch()
}

/** Plays the Material Glass Connected Group burst (actor 1.12x + reactor neighbor shove/squish) before launching [after]. */
internal fun MainActivity.launchWithConnectedGroup(parent: ViewGroup, tile: View, after: () -> Unit) {
    val driver = ROW_MOTION_DRIVERS.getOrPut(parent) { RowMotionDriver(this, parent) }
    driver.launchWithBurst(tile, after)
}

/** Shows the Material Glass row lens on [v] in touch mode when DPAD requestFocus() cannot take focus. */
internal fun MainActivity.primeRowMotion(parent: ViewGroup, v: View) {
    val driver = ROW_MOTION_DRIVERS.getOrPut(parent) { RowMotionDriver(this, parent) }
    if (v.width > 0 && v.height > 0) {
        if (v.isInTouchMode) driver.primeTouch(v)
        return
    }
    v.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
        override fun onLayoutChange(view: View, left: Int, top: Int, right: Int, bottom: Int,
                                    oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int) {
            if (right > left && bottom > top) {
                view.removeOnLayoutChangeListener(this)
                if (view.parent === parent && view.isInTouchMode && parent.findFocus() == null) {
                    driver.primeTouch(view)
                }
            }
        }
    })
}

/**
 * Coordinates Material Glass spring physics across siblings in one parent:
 * - On the central TV apps row (non-banner), drives ONE traveling liquid glass lens (`glass.setRowLens`)
 *   while sibling icons stay calm and grounded in place.
 * - On other Material Glass containers (Continue Watching cards, Cue, All Apps), drives smooth actor
 *   springs, corner morphing, and full-bump press release without double-stacked travel bridges.
 */
private val SWEEP_WAKE_SPRING = SpringConfig(145f, 0.62f, 0.02f)
private val SWEEP_SQUISH_SPRING = SpringConfig(145f, 0.62f, 0.001f)

private class RowMotionDriver(private val activity: MainActivity, parent: ViewGroup) {
    private val parentRef = WeakReference(parent)
    private val frameMonitor by lazy {
        val am = activity.getSystemService(ActivityManager::class.java)
        GlassFrameMonitor(initialGlassQuality(am?.isLowRamDevice == true, am?.memoryClass ?: 192, Build.VERSION.SDK_INT))
    }
    private val rigs = WeakHashMap<View, TileSpringRig>()
    private var activeRef: WeakReference<View>? = null
    private var lensInitialized = false
    private var lensFromCx = 0f
    private var lensFromCy = 0f
    private var lensToCx = 0f
    private var lensToCy = 0f
    private var lensCurCx = 0f
    private var lensCurCy = 0f
    private var lensW = 0f
    private var lensH = 0f
    private var lensFromW = 0f
    private var lensFromH = 0f
    private var lensCurW = 0f
    private var lensCurH = 0f
    private var lensSweepDir = 1f
    private val lensTravel = SpringState(1f, 0f)
    private val lensAlpha = SpringState(0f, 0f)
    private val lensCornerPx = SpringState(0f, 0f)
    private val lensPress = SpringState(0f, 0f)
    private val lensLaunch = SpringState(0f, 0f)
    private var lensPressing = false
    private var lensPendingRelease = false
    private var pendingLaunch: (() -> Unit)? = null
    private var pendingLaunchAtMs = 0L
    private var running = false
    private var lastNs = 0L

    fun reset() {
        val parent = parentRef.get()
        if (parent != null) {
            parent.removeCallbacks(tick)
            activity.glass.releaseRowLens(parent)
            for (i in 0 until parent.childCount) {
                parent.getChildAt(i)?.let { c ->
                    c.translationX = 0f
                    c.scaleX = 1f
                    c.scaleY = 1f
                    c.alpha = 1f
                }
            }
        }
        running = false
        lastNs = 0L
        activeRef = null
        rigs.clear()
        lensInitialized = false
        lensPressing = false
        lensPendingRelease = false
        pendingLaunch = null
        pendingLaunchAtMs = 0L
        lensTravel.value = 1f
        lensTravel.velocity = 0f
        lensAlpha.value = 0f
        lensAlpha.velocity = 0f
        lensPress.value = 0f
        lensPress.velocity = 0f
        lensLaunch.value = 0f
        lensLaunch.velocity = 0f
        lensSweepDir = 1f
    }

    private fun isRowLensHost(parent: ViewGroup): Boolean =
        activity.glassActive() &&
            activity.look.glass.active == MATERIAL &&
            parent === activity.homeApps.host &&
            activity.homeApps.items == Items.ROW &&
            !isBannerStyle(activity.homeApps.iconStyle())

    private fun currentTargetGeometry(v: View): FloatArray =
        floatArrayOf(
            v.left + v.width * 0.5f,
            v.top + v.height * 0.5f,
            v.width.toFloat(),
            v.height.toFloat(),
        )

    private val tick = object : Runnable {
        override fun run() {
            running = false
            val parent = parentRef.get() ?: return
            if (!parent.isAttachedToWindow) {
                activity.glass.releaseRowLens(parent)
                return
            }
            val now = SystemClock.elapsedRealtimeNanos()
            val frameMs = if (lastNs == 0L) 0f else (now - lastNs) / 1_000_000f
            val dt = if (lastNs == 0L) 1f / 60f else (frameMs / 1000f).coerceIn(0.001f, 0.05f)
            lastNs = now

            val density = parent.resources.displayMetrics.density
            val rowLens = isRowLensHost(parent)
            val active = activeRef?.get()?.takeIf {
                it.parent === parent && (
                    it.isFocused || (
                        it.isInTouchMode && (
                            rowLens ||
                                rigs[it]?.pressing == true ||
                                rigs[it]?.pendingRelease == true
                            )
                        )
                    )
            }
            var anyMoving = false
            val animOn = activity.homeApps.animationsAllowed()

            if (rowLens) {
                val launch = pendingLaunch
                val launchElapsed = if (launch != null) SystemClock.uptimeMillis() - pendingLaunchAtMs else 0L
                val launchReady = launch != null && (!animOn || (lensPress.value >= 0.85f && launchElapsed >= 140L) || launchElapsed >= 200L)
                if (launchReady) {
                    pendingLaunch = null
                    pendingLaunchAtMs = 0L
                    lensPressing = false
                    lensPendingRelease = false
                    if (!activity.isDestroyed && !activity.isFinishing && activity.resumed) launch.invoke()
                } else if (lensPendingRelease && (!animOn || lensPress.value >= MaterialMotion.PRESS_RELEASE_THRESHOLD)) {
                    lensPressing = false
                    lensPendingRelease = false
                }
                val pressTarget = if (lensPressing || lensPendingRelease || pendingLaunch != null) 1f else 0f
                val launchTarget = if (pendingLaunch != null) 1f else 0f
                if (animOn) {
                    val pressCfg = if (pressTarget > 0.5f) MaterialMotion.ACTOR_SPRING else MaterialMotion.CORNER_SPRING
                    if (lensPress.step(pressTarget, pressCfg, dt)) anyMoving = true
                    if (lensLaunch.step(launchTarget, if (launchTarget > 0.5f) MaterialMotion.ACTOR_SPRING else MaterialMotion.CORNER_SPRING, dt)) anyMoving = true
                } else {
                    lensPress.value = pressTarget
                    lensPress.velocity = 0f
                    lensLaunch.value = launchTarget
                    lensLaunch.velocity = 0f
                }

                if (active != null && active.width > 0 && active.height > 0) {
                    val g = currentTargetGeometry(active)
                    lensToCx = g[0]
                    lensToCy = g[1]
                    lensW = g[2]
                    lensH = g[3]
                    if (!lensInitialized) {
                        lensInitialized = true
                        lensFromCx = lensToCx
                        lensFromCy = lensToCy
                        lensFromW = lensW
                        lensFromH = lensH
                        lensCurCx = lensToCx
                        lensCurCy = lensToCy
                        lensCurW = lensW
                        lensCurH = lensH
                        lensTravel.value = 1f
                        lensTravel.velocity = 0f
                        lensCornerPx.value = maxOf(TILE_MOTION_META[active]?.restRadiusPx ?: (18f * density), 18f * density)
                        lensCornerPx.velocity = 0f
                    }
                }

                val alphaTarget = if (active != null && lensInitialized) 1f else 0f
                if (animOn) {
                    if (lensAlpha.step(alphaTarget, MaterialMotion.ACTOR_SPRING, dt)) anyMoving = true
                    // Elastic Actor spring with subtle overshoot so hops feel unmistakably fluid and tactile.
                    if (lensTravel.step(1f, MaterialMotion.ACTOR_SPRING, dt)) anyMoving = true
                } else {
                    lensAlpha.value = alphaTarget
                    lensAlpha.velocity = 0f
                    lensFromCx = lensToCx
                    lensFromCy = lensToCy
                    lensFromW = lensW
                    lensFromH = lensH
                    lensTravel.value = 1f
                    lensTravel.velocity = 0f
                }

                val tRaw = lensTravel.value
                val tClamped = tRaw.coerceIn(0f, 1f)
                lensCurCx = lensFromCx + (lensToCx - lensFromCx) * tRaw
                lensCurCy = lensFromCy + (lensToCy - lensFromCy) * tRaw
                lensCurW = lensFromW + (lensW - lensFromW) * tClamped
                lensCurH = lensFromH + (lensH - lensFromH) * tClamped
                val distX = abs(lensToCx - lensFromCx)
                val distY = abs(lensToCy - lensFromCy)
                val horizontal = distX >= distY
                val stretch = if (animOn) sin(tClamped * PI).toFloat() else 0f
                val overshoot = if (animOn) (tRaw - 1f).coerceIn(0f, 0.16f) else 0f
                val sweepActive = animOn && horizontal && distX > 1f && stretch > 0.005f
                val sweepAmt = if (sweepActive) {
                    (stretch * (0.60f + 0.40f * minOf(distX / maxOf(lensW * 2f, 1f), 1f))).coerceIn(0f, 1f)
                } else 0f

                val pressAmt = lensPress.value.coerceAtLeast(0f)
                val launchAmt = lensLaunch.value.coerceAtLeast(0f)
                val pressScale = 1f + (MaterialMotion.PRESS_SCALE - 1f) * pressAmt + 0.08f * launchAmt
                val pad = 4f * density
                val stretchW = if (horizontal) {
                    minOf(distX * 0.28f, 42f * density) * stretch + lensCurW * 0.12f * overshoot
                } else {
                    -minOf(distY * 0.07f, 8f * density) * stretch
                }
                val stretchH = if (!horizontal) {
                    minOf(distY * 0.28f, 42f * density) * stretch
                } else {
                    -minOf(distX * 0.07f, 8f * density) * stretch - lensCurH * 0.07f * overshoot
                }
                val drawW = (lensCurW + pad * 2f + stretchW) * pressScale
                val drawH = (lensCurH + pad * 2f + stretchH) * pressScale

                val activeMeta = active?.let { TILE_MOTION_META[it] }
                val restR = maxOf(activeMeta?.restRadiusPx ?: (18f * density), 18f * density)
                val heightDp = if (lensCurH > 0f) lensCurH / density else 96f
                val pressMorph = maxOf(lensPress.value, lensLaunch.value).coerceIn(0f, 1f)
                val maxPill = minOf(drawW, drawH) * 0.48f
                val sweepTargetR = minOf(restR + 10f * density * sweepAmt, maxPill)
                val cornerTarget = if (pressMorph > 0.06f) {
                    val baseTarget = maxOf(materialPressedCornerDp(heightDp) * density, 24f * density) + 4f * density * launchAmt
                    val pressedR = maxOf(restR, minOf(baseTarget, maxPill))
                    maxOf(sweepTargetR, restR + (pressedR - restR) * pressMorph)
                } else sweepTargetR
                if (animOn) {
                    if (lensCornerPx.step(cornerTarget, MaterialMotion.CORNER_SPRING, dt)) anyMoving = true
                } else {
                    lensCornerPx.value = restR
                    lensCornerPx.velocity = 0f
                }

                val lensA = lensAlpha.value.coerceIn(0f, 1f)
                val actorIdx = if (active != null) parent.indexOfChild(active) else -1
                val hasLeft = actorIdx > 0
                val hasRight = actorIdx >= 0 && actorIdx < parent.childCount - 1
                val actorW = if (active != null && active.width > 0) active.width.toFloat() else 0f
                val gapPx = activity.dp(activity.look.space.gridGap).toFloat()
                // Split actor's growth across adjacent neighbors with extra Connected Group push during app launch.
                val totalGrowthX = actorW * (0.16f * pressAmt + 0.14f * launchAmt)
                val splitLeft = if (hasLeft) totalGrowthX * (if (hasRight) 0.62f else 1f) else 0f
                val splitRight = if (hasRight) totalGrowthX * (if (hasLeft) 0.62f else 1f) else 0f

                // Connected Group: lens sweeps with a gentle parting wake across siblings; press/launch swells and shoves harder.
                for (i in 0 until parent.childCount) {
                    val child = parent.getChildAt(i) ?: continue
                    val meta = TILE_MOTION_META[child] ?: continue
                    val rig = rigs.getOrPut(child) { TileSpringRig(meta.restRadiusPx) }
                    if (child.translationY != 0f) child.translationY = 0f
                    if (child.translationZ != 0f) child.translationZ = 0f
                    if (meta.card && child.backgroundTintList == null && child.background != null) {
                        child.background = null
                    }
                    val cx = child.left + child.width * 0.5f
                    val cy = child.top + child.height * 0.5f
                    val childW = child.width.toFloat().coerceAtLeast(1f)
                    val span = maxOf(child.width, child.height).toFloat().coerceAtLeast(1f)
                    val dx = cx - lensCurCx
                    val d = abs(dx) + abs(cy - lensCurCy)
                    // Smoothstep proximity eliminates midpoint kinks so icons hand off focus in a soft wave.
                    val u = (1f - d / (span * 1.15f)).coerceIn(0f, 1f)
                    val prox = u * u * (3f - 2f * u)

                    var targetShove = 0f
                    var targetSquish = 1f
                    val burstActive = actorIdx >= 0 && (pressAmt > 0.001f || launchAmt > 0.001f)
                    val wakeEnabled = activity.glass.quality != GlassQuality.FLUID
                    if (wakeEnabled && sweepActive && sweepAmt > 0.005f) {
                        val wakeRadius = maxOf(childW * 1.85f, span * 1.85f)
                        val wakePos = abs(dx) / wakeRadius
                        if (wakePos < 1f) {
                            val wave = sin(wakePos * PI).toFloat()
                            val sideSign = if (dx >= 0f) 1f else -1f
                            val leadBias = if (sideSign * lensSweepDir > 0f) 1.15f else 0.80f
                            val maxWakePx = minOf(childW * 0.09f, 9f * density, if (gapPx > 0f) gapPx * 0.48f else 0f)
                            targetShove += sideSign * maxWakePx * wave * leadBias * sweepAmt
                            targetSquish = (1f - 0.065f * wave * sweepAmt).coerceIn(0.90f, 1f)
                        }
                    }

                    if (burstActive) {
                        when (i) {
                            actorIdx - 1 -> {
                                targetShove = -splitLeft
                                targetSquish = (1f - (splitLeft * 0.55f) / childW).coerceIn(0.78f, 1f)
                            }
                            actorIdx + 1 -> {
                                targetShove = splitRight
                                targetSquish = (1f - (splitRight * 0.55f) / childW).coerceIn(0.78f, 1f)
                            }
                            actorIdx - 2 -> {
                                targetShove = -splitLeft * 0.42f
                                targetSquish = (1f - (splitLeft * 0.16f) / childW).coerceIn(0.90f, 1f)
                            }
                            actorIdx + 2 -> {
                                targetShove = splitRight * 0.42f
                                targetSquish = (1f - (splitRight * 0.16f) / childW).coerceIn(0.90f, 1f)
                            }
                        }
                    }

                    if (animOn) {
                        val shoveCfg = if (burstActive) MaterialMotion.REACTOR_SPRING else SWEEP_WAKE_SPRING
                        val squishCfg = if (burstActive) MaterialMotion.REACTOR_SPRING else SWEEP_SQUISH_SPRING
                        if (rig.shoveX.step(targetShove, shoveCfg, dt)) anyMoving = true
                        if (rig.squishX.step(targetSquish, squishCfg, dt)) anyMoving = true
                    } else {
                        rig.shoveX.value = 0f
                        rig.shoveX.velocity = 0f
                        rig.squishX.value = 1f
                        rig.squishX.velocity = 0f
                    }

                    val iconScale = 1f + (0.07f * prox + 0.07f * prox * pressAmt + 0.09f * prox * launchAmt) * lensA
                    child.translationX = rig.shoveX.value
                    child.scaleX = iconScale * rig.squishX.value
                    child.scaleY = iconScale
                    val dimAmt = (0.14f * launchAmt).coerceAtMost(0.14f)
                    child.alpha = 1f - dimAmt * lensA * (1f - prox)
                }

                if (lensA > 0.01f && drawW > 1f && drawH > 1f) {
                    activity.glass.setRowLens(parent, lensCurCx, lensCurCy, drawW, drawH, lensCornerPx.value, lensA, lensA, active, sweepAmt, lensSweepDir, tClamped)
                } else {
                    activity.glass.clearRowLens(parent)
                    if (active == null) lensInitialized = false
                }
            } else {
                if (parent === activity.homeApps.host) activity.glass.releaseRowLens(parent)
                val gapPx = activity.dp(activity.look.space.gridGap).toFloat()
                val sideBleedPx = activity.dp(BLEED_SIDE).toFloat()
                val floorRisePx = activity.dp(CLASSIC_RISE).toFloat()
                val shadowMax = activity.dp(14).toFloat()

                for (i in 0 until parent.childCount) {
                    val child = parent.getChildAt(i) ?: continue
                    val meta = TILE_MOTION_META[child] ?: continue
                    if (child.alpha != 1f) child.alpha = 1f
                    val rig = rigs.getOrPut(child) { TileSpringRig(meta.restRadiusPx) }
                    val focused = child === active

                    if (rig.pendingRelease && (!animOn || rig.press.value >= MaterialMotion.PRESS_RELEASE_THRESHOLD)) {
                        rig.pressing = false
                        rig.pendingRelease = false
                    }
                    val pressTarget = if (rig.pressing || rig.pendingRelease) 1f else 0f
                    if (animOn) {
                        val pressCfg = if (pressTarget > 0.5f) MaterialMotion.ACTOR_SPRING else MaterialMotion.CORNER_SPRING
                        if (rig.press.step(pressTarget, pressCfg, dt)) anyMoving = true
                    } else {
                        rig.press.value = pressTarget
                        rig.press.velocity = 0f
                    }

                    val grow = if (focused && child.width > 0) {
                        focusGrow(meta.lift, gapPx, child.width.toFloat(), sideBleedPx)
                    } else 1f
                    val scaleTarget = if (focused) maxOf(grow, 1f + (MaterialMotion.PRESS_SCALE - 1f) * rig.press.value) else 1f
                    val riseTarget = if (focused && meta.rise && child.height > 0) {
                        -focusRise(child.height.toFloat(), grow, floorRisePx, activity.look.focus.rise, activity.dp(meta.topBleedDp).toFloat())
                    } else 0f
                    val heightDp = if (child.height > 0) child.height / density else 96f
                    val cornerTarget = if (rig.press.value > 0.08f) {
                        val pressedR = materialPressedCornerDp(heightDp) * density
                        meta.restRadiusPx + (pressedR - meta.restRadiusPx) * rig.press.value.coerceIn(0f, 1f)
                    } else meta.restRadiusPx
                    val focusTarget = if (focused) 1f else 0f

                    if (animOn) {
                        val scaleCfg = if (focused) MaterialMotion.ACTOR_SPRING else MaterialMotion.REACTOR_SPRING
                        val riseCfg = if (focused) MaterialMotion.ACTOR_SPRING else MaterialMotion.REACTOR_SPRING
                        if (rig.scale.step(scaleTarget, scaleCfg, dt)) anyMoving = true
                        if (rig.riseY.step(riseTarget, riseCfg, dt)) anyMoving = true
                        if (rig.shoveX.step(0f, MaterialMotion.REACTOR_SPRING, dt)) anyMoving = true
                        if (rig.squishX.step(1f, MaterialMotion.REACTOR_SPRING, dt)) anyMoving = true
                        if (rig.cornerPx.step(cornerTarget, MaterialMotion.CORNER_SPRING, dt)) anyMoving = true
                        if (rig.focusAmt.step(focusTarget, MaterialMotion.ACTOR_SPRING, dt)) anyMoving = true
                    } else {
                        rig.scale.value = scaleTarget
                        rig.scale.velocity = 0f
                        rig.riseY.value = riseTarget
                        rig.riseY.velocity = 0f
                        rig.shoveX.value = 0f
                        rig.shoveX.velocity = 0f
                        rig.squishX.value = 1f
                        rig.squishX.velocity = 0f
                        rig.cornerPx.value = cornerTarget
                        rig.cornerPx.velocity = 0f
                        rig.focusAmt.value = focusTarget
                        rig.focusAmt.velocity = 0f
                    }

                    child.scaleX = rig.scale.value * rig.squishX.value
                    child.scaleY = rig.scale.value
                    child.translationX = rig.shoveX.value
                    child.translationY = rig.riseY.value
                    child.translationZ = if (meta.shadow) shadowMax * rig.focusAmt.value.coerceIn(0f, 1f) else 0f
                    if (meta.frosted) activity.glass.setTileMotion(child, rig.cornerPx.value, rig.focusAmt.value)
                }
            }

            if (anyMoving) {
                if (rowLens && frameMs > 0f) {
                    frameMonitor.record(activity.glass.quality, frameMs)?.let { next ->
                        activity.glass.quality = next
                        activity.prefs.edit().putInt("glass_quality_tier", next.level).apply()
                    }
                }
                activity.glass.postInvalidateOnAnimation()
                schedule()
            } else {
                lastNs = 0L
            }
        }
    }

    private fun activateTarget(v: View, rowLens: Boolean) {
        val parent = parentRef.get() ?: return
        if (rowLens && v.width > 0 && v.height > 0) {
            val g = currentTargetGeometry(v)
            if (lensInitialized && (lensAlpha.value > 0.05f || activity.glass.hasRowLens(parent))) {
                // Re-anchor smoothly from the lens's live geometry and carry forward same-direction momentum.
                val curVx = (lensToCx - lensFromCx) * lensTravel.velocity
                val newDx = g[0] - lensCurCx
                lensFromCx = lensCurCx
                lensFromCy = lensCurCy
                lensFromW = if (lensCurW > 0f) lensCurW else lensW
                lensFromH = if (lensCurH > 0f) lensCurH else lensH
                lensToCx = g[0]
                lensToCy = g[1]
                lensW = g[2]
                lensH = g[3]
                if (abs(newDx) > 0.5f) lensSweepDir = if (newDx > 0f) 1f else -1f
                lensTravel.value = 0f
                lensTravel.velocity = if (abs(newDx) > 1f && curVx * newDx > 0f) {
                    (curVx / newDx).coerceIn(0f, 3.2f)
                } else 0f
            } else {
                lensInitialized = true
                lensFromCx = g[0]
                lensFromCy = g[1]
                lensToCx = g[0]
                lensToCy = g[1]
                lensCurCx = g[0]
                lensCurCy = g[1]
                lensFromW = g[2]
                lensFromH = g[3]
                lensCurW = g[2]
                lensCurH = g[3]
                lensW = g[2]
                lensH = g[3]
                lensSweepDir = 1f
                lensTravel.value = 1f
                lensTravel.velocity = 0f
                val d = parent.resources.displayMetrics.density
                lensCornerPx.value = maxOf(TILE_MOTION_META[v]?.restRadiusPx ?: (18f * d), 18f * d)
                lensCornerPx.velocity = 0f
            }
        }
        activeRef = WeakReference(v)
    }

    fun primeTouch(v: View) {
        val parent = parentRef.get() ?: return
        if (!isRowLensHost(parent) || activeRef?.get() === v) return
        activateTarget(v, rowLens = true)
        schedule()
    }

    fun onTileFocus(v: View, focused: Boolean) {
        val parent = parentRef.get() ?: return
        val rowLens = isRowLensHost(parent)
        if (focused) {
            activateTarget(v, rowLens)
        } else if (activeRef?.get() === v) {
            activeRef = null
            lensPressing = false
            lensPendingRelease = false
            rigs[v]?.let {
                it.pressing = false
                it.pendingRelease = false
            }
        }
        schedule()
    }

    fun cancelPendingLaunch() {
        if (pendingLaunch == null && !lensPressing && !lensPendingRelease) return
        pendingLaunch = null
        pendingLaunchAtMs = 0L
        lensPressing = false
        lensPendingRelease = false
        schedule()
    }

    fun launchWithBurst(v: View, after: () -> Unit) {
        val parent = parentRef.get() ?: run { after(); return }
        if (!isRowLensHost(parent)) {
            after()
            return
        }
        if (pendingLaunch != null) return
        if (activeRef?.get() !== v) activateTarget(v, rowLens = true)
        pendingLaunch = after
        pendingLaunchAtMs = SystemClock.uptimeMillis()
        lensPressing = true
        lensPendingRelease = false
        schedule()
    }

    fun onTilePress(v: View, down: Boolean) {
        val parent = parentRef.get() ?: return
        if (isRowLensHost(parent)) {
            if (down) {
                if (v.isInTouchMode && activeRef?.get() !== v) activateTarget(v, rowLens = true)
                lensPressing = true
                lensPendingRelease = false
            } else if (lensPressing && pendingLaunch == null) {
                if (lensPress.value < MaterialMotion.PRESS_RELEASE_THRESHOLD) {
                    lensPendingRelease = true
                } else {
                    lensPressing = false
                }
            }
            schedule()
            return
        }
        val meta = TILE_MOTION_META[v] ?: return
        val rig = rigs.getOrPut(v) { TileSpringRig(meta.restRadiusPx) }
        if (down) {
            if (v.isInTouchMode) activeRef = WeakReference(v)
            rig.pressing = true
            rig.pendingRelease = false
        } else if (rig.pressing) {
            if (rig.press.value < MaterialMotion.PRESS_RELEASE_THRESHOLD) {
                rig.pendingRelease = true
            } else {
                rig.pressing = false
                if (v.isInTouchMode && !v.isFocused && activeRef?.get() === v) activeRef = null
            }
        }
        schedule()
    }

    private fun schedule() {
        val parent = parentRef.get() ?: return
        if (!running) {
            running = true
            parent.postOnAnimation(tick)
        }
    }
}

/**
 * A dark-mode card on true black: near-black glass with a hairline rim, brighter along the top edge as if
 * lit from above. [lit] is the focused look: brighter glass and rim. [solid]: no see-through, for menus and
 * dialogs, which sit over other things and have to stay readable (light mode's are solid too).
 */
internal fun MainActivity.rimCard(radius: Int, lit: Boolean, solid: Boolean = false, frosted: Boolean = false): Drawable {
    val style = if (frosted) look.glass.active ?: FROSTED else null
    val top = if (lit) look.cardLitTop else look.cardRestTop
    val bottom = if (lit) look.cardLitBottom else look.cardRestBottom
    val stops = when {
        solid -> (top or 0xFF000000.toInt()) to (bottom or 0xFF000000.toInt())
        style != null -> look.glass.tile(lit) to look.glass.tile(lit)
        else -> top to bottom
    }
    val body = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(stops.first, stops.second)).apply {
        cornerRadius = radius.toFloat()
        if (style == null) setStroke(1, if (lit) look.rimSideLit else look.rimSide) // 1px, not 1dp: a hairline stays crisp
        setDither(true) // near black the gradient has ~8 steps; dithered, they don't show as bands
    }
    // Glass has no outline (its sheen and shadow give its shape, see GlassLayer); a solid card keeps its rim.
    if (style != null) return Baked(baked, rimBakeKey(look, lookRev, radius, lit, solid, frosted = true), body)
    return Baked(baked, rimBakeKey(look, lookRev, radius, lit, solid, frosted = false), LayerDrawable(arrayOf(body, ColorDrawable(if (lit) look.rimTopLit else look.rimTop))).apply {
        setLayerGravity(1, Gravity.TOP or Gravity.FILL_HORIZONTAL)
        setLayerHeight(1, 1)
        setLayerInsetLeft(1, radius)
        setLayerInsetRight(1, radius)
    })
}

/**
 * Draws [src] once into a bitmap, then only copies that bitmap. Drawn in software, so the dithering is real
 * and free afterwards; dithered on the GPU it costs every pixel on every frame, which tripled app-row jank on
 * the TV. Same look and size share one bitmap, so a row of tiles costs one.
 */
/**
 * Baked bitmaps under a byte budget, oldest first out: a new bitmap evicts from the front until the total fits.
 * [bytes] is one value's size. See [Baked]: a tile whose bitmap was evicted just bakes again.
 */
internal class BakedCache<V>(private val budget: Int = BAKED_BUDGET, private val bytes: (V) -> Int) : LinkedHashMap<String, V>() {
    override fun put(key: String, value: V): V? {
        val old = super.put(key, value)
        while (size > 1 && values.sumOf { bytes(it) } > budget) {
            val oldest = keys.firstOrNull() ?: break
            remove(oldest)
        }
        return old
    }
}

internal class Baked(private val baked: MutableMap<String, Bitmap>, private val key: String, private val src: Drawable) : Drawable() {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var bmp: Bitmap? = null
    private var resizedAt = 0L
    override fun onBoundsChange(b: Rect) {
        src.setBounds(0, 0, b.width(), b.height())
        bmp = if (b.isEmpty) null else baked["$key ${b.width()}x${b.height()}"]
        resizedAt = SystemClock.uptimeMillis()
    }
    override fun draw(c: Canvas) {
        val b = bounds
        if (bmp == null && !b.isEmpty && SystemClock.uptimeMillis() - resizedAt > SETTLE_MS) {
            bmp = baked.getOrPut("$key ${b.width()}x${b.height()}") {
                Bitmap.createBitmap(b.width(), b.height(), Bitmap.Config.ARGB_8888).also { src.draw(Canvas(it)) }
            }
        }
        val m = bmp
        if (m != null) return c.drawBitmap(m, b.left.toFloat(), b.top.toFloat(), paint)
        // Still changing size (Cue opening): a new bitmap and texture upload per frame made every frame of the
        // shape change ~7 ms too long on the TV. Draw it live until the size holds, then bake that size.
        // This instance's alpha and tint go on src only for this draw: the baked bitmap is shared, so it must
        // hold the plain pixels (a sheen at alpha 0 would otherwise bake as a clear bitmap for every tile).
        src.alpha = paint.alpha
        src.colorFilter = paint.colorFilter
        c.save(); c.translate(b.left.toFloat(), b.top.toFloat()); src.draw(c); c.restore()
        src.alpha = 255
        src.colorFilter = null
        invalidateSelf()
    }
    override fun getOutline(o: Outline) { src.getOutline(o); o.offset(bounds.left, bounds.top) }
    override fun setAlpha(a: Int) { if (paint.alpha != a) { paint.alpha = a; invalidateSelf() } }
    override fun getAlpha() = paint.alpha
    override fun setColorFilter(f: ColorFilter?) { paint.colorFilter = f }
    // A tinted tile (Banner style, an app with no banner) is one solid colour in the card's shape.
    override fun setTintList(t: ColorStateList?) { paint.colorFilter = t?.let { PorterDuffColorFilter(it.defaultColor, PorterDuff.Mode.SRC_IN) }; invalidateSelf() }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

private const val SETTLE_MS = 300L // a size that holds this long is baked

/**
 * Colour mode tints for the bundled marks: Simple Icons' brand hex, except where that's too dark to
 * read on dark cards (PlayStation, Prime Video) or grey (Google Play), where the brand's brighter blue/green is used.
 */
internal val BRAND_COLOURS = mapOf(
    "playstation" to 0xFF0070D1.toInt(),
    "xbox" to 0xFF107C10.toInt(),
    "nintendoswitch" to 0xFFE60012.toInt(),
    "com.netflix.ninja" to 0xFFE50914.toInt(),
    "com.stremio.one" to 0xFF8D3DAF.toInt(),
    "io.gh.reisxd.tizentube.cobalt" to 0xFFFF0000.toInt(),
    "com.google.android.youtube.tv" to 0xFFFF0000.toInt(),
    "com.google.android.youtube.tvmusic" to 0xFFFF0000.toInt(),
    "com.amazon.amazonvideo.livingroom" to 0xFF00A8E1.toInt(),
    "com.spotify.tv.android" to 0xFF1DB954.toInt(),
    "org.videolan.vlc" to 0xFFFF8800.toInt(),
    "com.android.vending" to 0xFF01875F.toInt(),
)

/** Monochrome brand marks (Simple Icons, CC0). `true` = wordmark, shown without a label. */
internal val LOGOS = mapOf(
    "com.netflix.ninja" to (R.drawable.logo_netflix to false),
    "com.stremio.one" to (R.drawable.logo_stremio to false),
    "io.gh.reisxd.tizentube.cobalt" to (R.drawable.logo_youtube to false),
    "com.google.android.youtube.tv" to (R.drawable.logo_youtube to false),
    "com.google.android.youtube.tvmusic" to (R.drawable.logo_youtubemusic to false),
    "com.amazon.amazonvideo.livingroom" to (R.drawable.logo_primevideo to true),
    "com.spotify.tv.android" to (R.drawable.logo_spotify to false),
    "org.videolan.vlc" to (R.drawable.logo_vlcmediaplayer to false),
    "com.android.vending" to (R.drawable.logo_googleplay to false),
)
