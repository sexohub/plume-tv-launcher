package dev.supergooey.materialglass.playground

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.supergooey.materialglass.R
import dev.supergooey.materialglass.glass.GlassAppearance
import dev.supergooey.materialglass.glass.GlassScope
import dev.supergooey.materialglass.scenes.DotGrid
import dev.supergooey.materialglass.ui.theme.SharedTheme
import dev.supergooey.materialglass.ui.theme.ThemeSettings
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The glass settings every page shares: the appearance, and how strongly the container color tints it. */
internal data class GlassTweaks(val appearance: GlassAppearance, val tintAlpha: Float)

/** Where the component sits in the space above the sheet. */
internal enum class StageAlignment { Center, Bottom, BottomEnd }

/** What the glass refracts. */
internal enum class Backdrop(val label: String) {
    Dots("Dots"),
    Stripes("Stripes"),
    Photo("Photo"),
    Gallery("Gallery"),
}

/** The sheet's title row, visible with the sheet collapsed. */
private val HeaderHeight = 64.dp

/** Space kept between the component and the sheet (and the status bar). */
private val StageMargin = 24.dp

/** The tallest the sheet's tweaks get, as a share of the screen, so the component stays in view. */
private const val SheetMaxFraction = 0.55f

/**
 * One component on its own, over a backdrop of your choice, with a tweaks
 * sheet: [controls] for the component's own parameters on top, then the
 * glass (shared by every page's sheet, reset per page), the color settings
 * (shared across pages, see [ThemeSettings]) and the backdrop.
 *
 * The component ([stage]) stays in view as the sheet's dragged, placed by
 * [alignment] in whatever space is left above it. A [fullBleed] page draws
 * its own backdrop in [stage], filling the screen, and gets no backdrop
 * picker.
 *
 * @param defaultAppearance the component's own glass, which the sliders start
 * from and reset to. May change with the component's parameters (e.g. split
 * button size); untouched, the sliders follow it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ComponentPlayground(
    title: String,
    hint: String,
    defaultAppearance: GlassAppearance,
    defaultTintAlpha: Float = 0.75f,
    alignment: StageAlignment = StageAlignment.Center,
    fullBleed: Boolean = false,
    controls: @Composable ColumnScope.() -> Unit,
    stage: @Composable GlassScope.(GlassTweaks) -> Unit,
) {
    var appearanceOverride by remember { mutableStateOf<GlassAppearance?>(null) }
    var tintOverride by remember { mutableStateOf<Float?>(null) }
    var backdrop by remember { mutableStateOf(Backdrop.Dots) }
    val tweaks = GlassTweaks(
        appearance = appearanceOverride ?: defaultAppearance,
        tintAlpha = tintOverride ?: defaultTintAlpha,
    )

    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val peekHeight = DragHandleHeight + HeaderHeight + navBar
    val scaffoldState = rememberBottomSheetScaffoldState()

    SharedTheme {
        BottomSheetScaffold(
            scaffoldState = scaffoldState,
            sheetPeekHeight = peekHeight,
            sheetContent = {
                TweaksSheet(
                    title = title,
                    hint = hint,
                    navBar = navBar,
                    controls = controls,
                    tweaks = tweaks,
                    glassChanged = appearanceOverride != null || tintOverride != null,
                    onAppearanceChange = { appearanceOverride = it },
                    onTintChange = { tintOverride = it },
                    onResetGlass = {
                        appearanceOverride = null
                        tintOverride = null
                    },
                    backdrop = backdrop.takeUnless { fullBleed },
                    onBackdropChange = { backdrop = it },
                )
            },
        ) {
            GlassScope(modifier = Modifier.fillMaxSize()) {
                val scope = this
                Box(Modifier.fillMaxSize()) {
                    if (fullBleed) {
                        scope.stage(tweaks)
                    } else {
                        BackdropContent(backdrop, top = statusBar, bottom = peekHeight)
                        Stage(
                            top = statusBar + StageMargin,
                            alignment = alignment,
                            sheetTop = {
                                runCatching { scaffoldState.bottomSheetState.requireOffset() }.getOrNull()
                            },
                        ) {
                            scope.stage(tweaks)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Places [content] by [alignment] between [top] and [StageMargin] above the
 * sheet's top. Reads the sheet's position while placing, so dragging the
 * sheet moves the component without recomposing it.
 */
@Composable
private fun Stage(
    top: Dp,
    alignment: StageAlignment,
    sheetTop: () -> Float?,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val topPx = top.toPx()
            val bottomPx = (sheetTop() ?: constraints.maxHeight.toFloat()) - StageMargin.toPx()
            val margin = StageMargin.roundToPx()
            placeables.forEach { p ->
                val x = when (alignment) {
                    StageAlignment.BottomEnd -> constraints.maxWidth - margin - p.width
                    else -> (constraints.maxWidth - p.width) / 2
                }
                val y = when (alignment) {
                    StageAlignment.Center -> topPx + (bottomPx - topPx - p.height) / 2
                    else -> bottomPx - p.height
                }
                p.place(x, y.coerceAtLeast(topPx).roundToInt())
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Backdrops
// ---------------------------------------------------------------------------

internal val AlbumArt = listOf(
    R.drawable.album_turntable, R.drawable.album_blossom, R.drawable.album_peaks, R.drawable.album_concert,
    R.drawable.album_petunia, R.drawable.album_contrail, R.drawable.album_dunes, R.drawable.album_guitar,
    R.drawable.album_gull, R.drawable.album_bokeh, R.drawable.album_balloon, R.drawable.album_dandelion,
    R.drawable.album_golden, R.drawable.album_lanterns, R.drawable.album_branches, R.drawable.album_tide,
)

/** [top] and [bottom] pad scrolling backdrops clear of the status bar and the collapsed sheet. */
@Composable
private fun BackdropContent(backdrop: Backdrop, top: Dp, bottom: Dp) {
    when (backdrop) {
        Backdrop.Dots -> DotGrid()
        Backdrop.Stripes -> Stripes()
        Backdrop.Photo -> AsyncImage(
            model = R.drawable.album_lanterns,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
        )
        Backdrop.Gallery -> Gallery(top = top, bottom = bottom)
    }
}

/**
 * Diagonal bands of the scheme's accent roles: shows how the palette reads
 * under the glass, and the straight edges show how the glass bends them.
 */
@Composable
private fun Stripes(width: Dp = 36.dp) {
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(
        scheme.primary, scheme.primaryContainer, scheme.secondary,
        scheme.secondaryContainer, scheme.tertiary, scheme.tertiaryContainer,
    )
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val band = width.toPx()
                val diagonal = sqrt(size.width * size.width + size.height * size.height)
                rotate(-30f) {
                    var x = center.x - diagonal / 2
                    var i = 0
                    while (x < center.x + diagonal / 2) {
                        drawRect(
                            color = colors[i % colors.size],
                            topLeft = Offset(x, center.y - diagonal / 2),
                            size = Size(band + 1f, diagonal),
                        )
                        x += band
                        i++
                    }
                }
            },
    )
}

/** A scrolling grid of photos: scroll it under the glass. */
@Composable
private fun Gallery(top: Dp, bottom: Dp) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(start = 2.dp, top = top + 2.dp, end = 2.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(AlbumArt + AlbumArt + AlbumArt) { art ->
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// The sheet
// ---------------------------------------------------------------------------

@Composable
private fun TweaksSheet(
    title: String,
    hint: String,
    navBar: Dp,
    controls: @Composable ColumnScope.() -> Unit,
    tweaks: GlassTweaks,
    glassChanged: Boolean,
    onAppearanceChange: (GlassAppearance) -> Unit,
    onTintChange: (Float) -> Unit,
    onResetGlass: () -> Unit,
    backdrop: Backdrop?,
    onBackdropChange: (Backdrop) -> Unit,
) {
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * SheetMaxFraction
    Column(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .height(HeaderHeight)
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Collapsed, this is what's behind the nav bar: empty sheet.
        Spacer(Modifier.height(navBar))
        Column(
            modifier = Modifier
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Section("Component") { controls() }
            Section(
                title = "Glass",
                action = {
                    TextButton(onClick = onResetGlass, enabled = glassChanged) { Text("Reset") }
                },
            ) {
                GlassControls(tweaks, onAppearanceChange, onTintChange)
            }
            Section("Color") { ColorControls() }
            if (backdrop != null) {
                Section("Backdrop") {
                    ChipsControl(null, Backdrop.entries, backdrop, { it.label }, onBackdropChange)
                }
            }
        }
    }
}

@Composable
private fun Section(
    title: String,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            action?.invoke()
        }
        content()
    }
}

@Composable
private fun GlassControls(
    tweaks: GlassTweaks,
    onAppearanceChange: (GlassAppearance) -> Unit,
    onTintChange: (Float) -> Unit,
) {
    val a = tweaks.appearance
    FloatControl("Tint", tweaks.tintAlpha, 0f..1f, { "${(it * 100).roundToInt()}%" }, onTintChange)
    DpControl("Bevel width", a.bevelWidth, 0.dp..40.dp) { onAppearanceChange(a.copy(bevelWidth = it)) }
    DpControl("Extrusion", a.extrusion, 0.dp..16.dp, decimals = 1) { onAppearanceChange(a.copy(extrusion = it)) }
    FloatControl("Refraction", a.strength, 0f..200f, { it.roundToInt().toString() }) {
        onAppearanceChange(a.copy(strength = it))
    }
    FloatControl("Chromatic aberration", a.aberration, 0f..64f, { "${it.roundToInt()}px" }) {
        onAppearanceChange(a.copy(aberration = it))
    }
    DpControl("Blur", a.blurRadius, 0.dp..8.dp, decimals = 1) { onAppearanceChange(a.copy(blurRadius = it)) }
}

@Composable
private fun ColorControls() {
    val colors = ThemeSettings
    SwitchControl("Dark theme", colors.dark) { colors.dark = it }
    SeedSelector(seed = colors.seed, dark = colors.dark) { colors.seed = it }
    ChipsControl("Palette style", PaletteStyles, colors.style, { it.label }) { colors.style = it }
    Text(
        text = colors.style.description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    RoleSwatches()
}

/** The accent roles side by side, to see what the palette style does to them. */
@Composable
private fun RoleSwatches() {
    val s = MaterialTheme.colorScheme
    val roles = listOf(
        "Primary" to (s.primary to s.primaryContainer),
        "Secondary" to (s.secondary to s.secondaryContainer),
        "Tertiary" to (s.tertiary to s.tertiaryContainer),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        roles.forEach { (label, pair) ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp)),
                ) {
                    Box(Modifier.weight(1f).fillMaxSize().background(pair.first))
                    Box(Modifier.weight(1f).fillMaxSize().background(pair.second))
                }
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

