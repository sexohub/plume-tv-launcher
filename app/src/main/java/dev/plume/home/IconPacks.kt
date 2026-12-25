package dev.plume.home

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.math.sqrt

internal fun iconComponent(value: String?): String? {
    if (value != null && (value.startsWith("ComponentInfo{") != value.endsWith('}'))) return null
    val text = value?.removePrefix("ComponentInfo{")?.removeSuffix("}") ?: return null
    val parts = text.split('/')
    if (parts.size != 2 || !ICON_PACKAGE.matches(parts[0])) return null
    val activity = if (parts[1].startsWith('.')) parts[0] + parts[1] else parts[1]
    if (!ICON_ACTIVITY.matches(activity)) return null
    return "${parts[0]}/$activity"
}

private val ICON_PACKAGE = Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")
private val ICON_ACTIVITY = Regex("[A-Za-z0-9_$]+(?:\\.[A-Za-z0-9_$]+)*")
private val ICON_DRAWABLE = Regex("[A-Za-z_][A-Za-z0-9_]*")

/** Keep only installed packages; package fallback requires a single unambiguous drawable. */
internal class IconPackIndex(private val packages: Set<String>) {
    private val exact = LinkedHashMap<String, String>()
    private val byPackage = HashMap<String, MutableSet<String>>()
    var entries = 0
        private set

    fun add(component: String?, drawable: String?) {
        val key = iconComponent(component) ?: return
        val name = drawable?.removePrefix("@drawable/")?.takeIf { ICON_DRAWABLE.matches(it) } ?: return
        entries++
        val pkg = key.substringBefore('/')
        if (pkg !in packages) return
        exact.putIfAbsent(key, name)
        byPackage.getOrPut(pkg) { HashSet() }.add(name)
    }

    fun resolve(component: String): String? {
        val key = iconComponent(component) ?: return null
        return exact[key] ?: byPackage[key.substringBefore('/')]?.singleOrNull()
    }
}

/**
 * Per-icon pixel cap for raster pack artwork: 768×432 (about 1.3 MB in ARGB), enough for a 16:9 banner at the
 * largest 4K row tile. Each icon targets its own display size, so a pack matching more apps does not lower them.
 */
internal const val MAX_PACK_ICON_PIXELS = 768 * 432
internal const val MAX_PACK_BITMAP_SIDE = 768
private const val MAX_PACK_ICON_DP = 102f // largest mark box (~86 dp at gap 32) plus the strongest focus growth

/**
 * Pixels needed by one raster pack icon at this display: square marks at the Largest tile size, wide artwork at
 * the largest row tile. Never upscales past the source and caps one icon at [MAX_PACK_ICON_PIXELS].
 */
internal fun iconPackTargetArea(width: Int, height: Int, density: Float, displayWidthPx: Int): Int {
    if (width <= 0 || height <= 0) return 0
    val d = density.takeIf { it > 0f } ?: 1f
    val area = if (width.toLong() * 10 >= height.toLong() * 14) {
        val displayW = displayWidthPx.takeIf { it > 0 } ?: (960f * d).toInt()
        val gridW = (displayW.toFloat() - 96f * d).coerceAtLeast(1f)
        val maxTile = ((gridW - 3f * 16f * d) / 4f).toInt().coerceAtLeast(1)
        val targetW = minOf(width, maxTile, MAX_PACK_BITMAP_SIDE)
        targetW.toLong() * targetW * height / width
    } else {
        val side = (MAX_PACK_ICON_DP * d).toInt().coerceAtLeast(32)
        val maxSide = maxOf(width, height)
        if (maxSide <= side) width.toLong() * height
        else {
            val factor = side.toDouble() / maxSide
            (width.toDouble() * height.toDouble() * factor * factor).toLong()
        }
    }
    return area.coerceIn(1L, MAX_PACK_ICON_PIXELS.toLong()).toInt()
}

private data class RasterArt(val id: Int, val width: Int, val height: Int)

private fun bitmapTone(bitmap: Bitmap): Pair<Double, Double> {
    var light = 0.0
    var weight = 0.0
    for (y in 0 until bitmap.height step 4) for (x in 0 until bitmap.width step 4) {
        val c = bitmap.getPixel(x, y)
        val alpha = Color.alpha(c) / 255.0
        light += (Color.red(c) * .2126 + Color.green(c) * .7152 + Color.blue(c) * .0722) / 255 * alpha
        weight += alpha
    }
    return light to weight
}

private fun drawableTone(art: Drawable): Pair<Double, Double> {
    val size = 32
    val sample = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val oldBounds = Rect()
    art.copyBounds(oldBounds)
    try {
        art.filterBitmap()
        art.setBounds(0, 0, size, size)
        art.draw(Canvas(sample))
        return bitmapTone(sample)
    } finally {
        art.setBounds(oldBounds)
        sample.recycle()
    }
}

/** Static ADW-style packs share one reader. No pack-specific packages or launch intents. */
@SuppressLint("DiscouragedApi")
internal object IconPacks {
    private const val XML_LIMIT = 8 * 1024 * 1024
    data class Choice(val pkg: String, val label: String)
    class Pack internal constructor(
        val pkg: String,
        val label: String,
        /** Raster artwork only, one entry per resolved component; scalable art stays in constant states. */
        val icons: Map<String, Bitmap>,
        private val scalable: Map<String, Drawable.ConstantState>,
        private val tones: Map<String, Pair<Double, Double>>,
    ) {
        fun icon(resources: Resources, component: String): Drawable? {
            val state = scalable[component]
            if (state != null) {
                val art = state.newDrawable(resources)?.filterBitmap() ?: return null
                return withBacking(resources, art, tones[component] ?: drawableTone(art))
            }
            val bitmap = icons[component] ?: return null
            return withBacking(resources, BitmapDrawable(resources, bitmap).filterBitmap(), tones[component] ?: bitmapTone(bitmap))
        }

        /** Pack art that is already banner-shaped (wide), drawn as is; null for square icons. */
        fun banner(resources: Resources, component: String): Drawable? {
            val state = scalable[component]
            if (state != null) {
                val art = state.newDrawable(resources)?.filterBitmap() ?: return null
                return art.takeIf { it.intrinsicWidth > 0 && it.intrinsicHeight > 0 && it.intrinsicWidth.toLong() * 10 >= it.intrinsicHeight.toLong() * 14 }
            }
            val bitmap = icons[component] ?: return null
            return bitmap.takeIf { it.width.toLong() * 10 >= it.height.toLong() * 14 }
                ?.let { BitmapDrawable(resources, it).filterBitmap() }
        }

        /** Thin white or black symbols need a contrasting backing on both light and glass tiles. */
        private fun withBacking(resources: Resources, art: Drawable, tone: Pair<Double, Double>): Drawable {
            val (light, weight) = tone
            if (weight == 0.0 || light / weight in 0.2..0.8) return art
            val w = art.intrinsicWidth.takeIf { it > 0 } ?: (108 * resources.displayMetrics.density).toInt().coerceAtLeast(1)
            val h = art.intrinsicHeight.takeIf { it > 0 } ?: w
            val back = GradientDrawable().apply {
                setColor(if (light / weight > .8) 0xFF202124.toInt() else 0xFFF1F3F4.toInt())
                cornerRadius = minOf(w, h) * .12f
                setSize(w, h)
            }
            return LayerDrawable(arrayOf(back, art)).filterBitmap()
        }
    }

    fun intents() = listOf("org.adw.launcher.THEMES", "org.adw.ActivityStarter.THEMES", "com.novalauncher.THEME",
        "ch.deletescape.lawnchair.ICONPACK").map { Intent(it) } +
        Intent(Intent.ACTION_MAIN).addCategory("com.anddoes.launcher.THEME")

    fun discover(context: Context): List<Choice> {
        val pm = context.packageManager
        return intents().flatMap { pm.queryIntentActivities(it, 0) }.distinctBy { it.activityInfo.packageName }
            .mapNotNull { info ->
                val pkg = info.activityInfo.packageName
                try {
                    read(pm.getResourcesForApplication(pkg), pkg, emptySet())
                    Choice(pkg, info.loadLabel(pm).toString())
                } catch (_: Exception) { null }
            }.sortedBy { it.label.lowercase() }
    }

    fun stamp(context: Context, pkg: String?): String {
        if (pkg == null) return ""
        return try {
            val pm = context.packageManager
            if (!pm.getApplicationInfo(pkg, 0).enabled) "$pkg:unavailable"
            else "$pkg:${pm.getPackageInfo(pkg, 0).lastUpdateTime}:${context.resources.displayMetrics.densityDpi}"
        } catch (_: Exception) { "$pkg:unavailable" }
    }

    /** IO thread only. Vector/adaptive art stays scalable; raster art gets its display resolution per icon. */
    fun load(context: Context, pkg: String, components: List<String>): Pack {
        val pm = context.packageManager
        require(pm.getApplicationInfo(pkg, 0).enabled)
        val resources = pm.getResourcesForApplication(pkg)
        val index = read(resources, pkg, components.map { it.substringBefore('/') }.toSet())
        val matched = components.distinct().mapNotNull { component -> index.resolve(component)?.let { component to it } }
        val resolved = LinkedHashMap<String, Int>()
        val checked = HashSet<Int>()
        val scalableById = LinkedHashMap<Int, Drawable.ConstantState>()
        val rasterById = LinkedHashMap<Int, RasterArt>()
        val toneById = HashMap<Int, Pair<Double, Double>>()
        for ((component, name) in matched) {
            try {
                val id = resources.getIdentifier(name, "drawable", pkg)
                if (id == 0) continue
                if (checked.add(id)) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
                    BitmapFactory.decodeResource(resources, id, bounds)
                    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                        if (bounds.outWidth > 8192 || bounds.outHeight > 8192 || bounds.outWidth.toLong() * bounds.outHeight > 32_000_000) continue
                        rasterById[id] = RasterArt(id, bounds.outWidth, bounds.outHeight)
                    } else {
                        val drawable = resources.getDrawable(id, null)
                        val state = drawable?.constantState
                        if (drawable != null && state != null && drawable !is BitmapDrawable) {
                            scalableById[id] = state
                            try {
                                toneById[id] = drawableTone(state.newDrawable(resources) ?: drawable)
                            } catch (_: Exception) { /* Pack.icon() samples it on demand. */ }
                        } else if (drawable != null) {
                            val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 256
                            val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 256
                            if (w <= 8192 && h <= 8192 && w.toLong() * h <= 32_000_000) rasterById[id] = RasterArt(id, w, h)
                        }
                    }
                }
                resolved[component] = id
            } catch (_: Exception) { /* Skip one unreadable resource; the app keeps its own icon. */ }
        }
        val metrics = context.resources.displayMetrics
        val decoded = HashMap<Int, Bitmap?>()
        for ((id, art) in rasterById) {
            val bitmap = try {
                raster(resources, id, iconPackTargetArea(art.width, art.height, metrics.density, metrics.widthPixels), metrics.densityDpi)
            } catch (_: Exception) { null }
            decoded[id] = bitmap
            if (bitmap != null) toneById[id] = bitmapTone(bitmap)
        }
        val icons = LinkedHashMap<String, Bitmap>()
        val scalable = LinkedHashMap<String, Drawable.ConstantState>()
        val tones = HashMap<String, Pair<Double, Double>>()
        for ((component, id) in resolved) {
            scalableById[id]?.let { scalable[component] = it }
            decoded[id]?.let { icons[component] = it }
            toneById[id]?.let { tones[component] = it }
        }
        return Pack(pkg, pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(), icons, scalable, tones)
    }

    /** Rasterizes one bitmap; non-bitmap drawable resources fall back to drawing at the target area. */
    private fun raster(resources: Resources, id: Int, area: Int, densityDpi: Int): Bitmap? {
        if (area <= 0) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
        BitmapFactory.decodeResource(resources, id, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW > 0 && srcH > 0) {
            if (srcW > 8192 || srcH > 8192 || srcW.toLong() * srcH > 32_000_000) return null
            var sample = 1
            while ((srcW / sample).toLong() * (srcH / sample) > area * 4L) sample *= 2
            val decoded = BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply {
                inSampleSize = sample
                inScaled = false
            }) ?: return null
            try {
                val w = decoded.width
                val h = decoded.height
                val scale = minOf(sqrt(area.toDouble() / (w.toLong() * h)).toFloat(), MAX_PACK_BITMAP_SIDE.toFloat() / maxOf(w, h), 1f)
                val outW = maxOf(1, (w * scale).toInt())
                val outH = maxOf(1, (h * scale).toInt())
                val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                out.setDensity(densityDpi)
                Canvas(out).drawBitmap(decoded, null, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
                return out
            } finally { decoded.recycle() }
        }
        val drawable = resources.getDrawable(id, null)?.filterBitmap() ?: return null
        val fallback = sqrt(area.toDouble()).toInt().coerceAtLeast(1)
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: fallback
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: fallback
        val scale = minOf(sqrt(area.toDouble() / (w.toLong() * h)).toFloat(), MAX_PACK_BITMAP_SIDE.toFloat() / maxOf(w, h), 1f)
        val out = Bitmap.createBitmap(maxOf(1, (w * scale).toInt()), maxOf(1, (h * scale).toInt()), Bitmap.Config.ARGB_8888)
        out.setDensity(densityDpi)
        drawable.setBounds(0, 0, out.width, out.height)
        drawable.draw(Canvas(out))
        return out
    }

    private fun read(resources: Resources, pkg: String, packages: Set<String>): IconPackIndex {
        for (type in listOf("xml", "raw", "assets")) try {
            if (type == "assets") return resources.assets.open("appfilter.xml").use { parse(it, packages) }
            val id = resources.getIdentifier("appfilter", type, pkg)
            if (id == 0) continue
            if (type == "xml") return resources.getXml(id).use { parse(it, packages) }
            return resources.openRawResource(id).use { parse(it, packages) }
        } catch (_: Exception) { /* Another supported location can contain a valid mapping. */ }
        throw IllegalArgumentException("No readable static appfilter")
    }

    internal fun parse(input: InputStream, packages: Set<String>): IconPackIndex {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(bytes.size() + count <= XML_LIMIT) { "Icon mapping is too large" }
            bytes.write(buffer, 0, count)
        }
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setInput(ByteArrayInputStream(bytes.toByteArray()), null)
        return parse(parser, packages)
    }

    internal fun parse(parser: XmlPullParser, packages: Set<String>): IconPackIndex {
        val index = IconPackIndex(packages)
        var tokens = 0
        var root = false
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            require(++tokens <= 300_000 && parser.depth <= 16) { "Icon mapping is too complex" }
            require(parser.eventType != XmlPullParser.DOCDECL) { "Document declarations are not supported" }
            if (parser.eventType == XmlPullParser.START_TAG) {
                require(parser.attributeCount <= 32)
                for (i in 0 until parser.attributeCount) require(parser.getAttributeValue(i).length <= 2048)
                if (parser.depth == 1) { require(parser.name == "resources"); root = true }
                if (parser.depth == 2 && parser.name == "item") {
                    index.add(parser.getAttributeValue(null, "component"), parser.getAttributeValue(null, "drawable"))
                    require(index.entries <= 100_000)
                }
            }
            parser.nextToken()
        }
        require(root && index.entries > 0) { "No static icon mappings" }
        return index
    }
}
