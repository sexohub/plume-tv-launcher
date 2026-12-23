package dev.supergooey.materialglass.scenes

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.supergooey.materialglass.R
import dev.supergooey.materialglass.components.GlassFloatingToolbarDefaults
import dev.supergooey.materialglass.components.GlassToolbarItem
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.components.GlassRadialMenu
import dev.supergooey.materialglass.components.GlassRadialMenuDefaults
import dev.supergooey.materialglass.components.GlassRadialMenuItem
import dev.supergooey.materialglass.components.GlassRadialMenuState
import dev.supergooey.materialglass.components.glassRadialMenuSource
import dev.supergooey.materialglass.glass.GlassScope
import dev.supergooey.materialglass.ui.theme.SharedTheme
import dev.supergooey.materialglass.ui.theme.ThemeSettings

/** Gap between tiles, and at the grid's sides. */
private val TileGap = 4.dp
private val TileCorner = 12.dp

/** The toolbar above the nav bar. */
private val ToolbarBottomGap = 16.dp

/** How long the toolbar's and radial menu's glass takes to change tint for dark mode. */
private const val DarkModeFadeMillis = 400

/**
 * A Pinterest-style feed: a grid of uniform rounded photo tiles with the
 * glass floating toolbar at the bottom. Long-pressing a pin lifts it over a
 * scrim and opens a glass radial menu under the finger, while the toolbar
 * slides out of the way. The + toggles dark mode.
 */
@Composable
fun PinboardScene() {
    SharedTheme {
        Pinboard(dark = ThemeSettings.dark, onToggleDark = { ThemeSettings.dark = !ThemeSettings.dark })
    }
}

@Composable
private fun Pinboard(dark: Boolean, onToggleDark: () -> Unit) {
    val glass = glassTint(dark)
    val menu = remember { GlassRadialMenuState() }

    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // Scrolled all the way down, the last row ends at the toolbar's center
    // line, so there's always something under the glass to refract.
    val gridPadding = PaddingValues(
        start = TileGap,
        top = statusBar + TileGap,
        end = TileGap,
        bottom = navBar + ToolbarBottomGap + GlassFloatingToolbarDefaults.ContainerHeight / 2,
    )
    // Far enough down to take the toolbar all the way off screen.
    val toolbarExit = navBar + ToolbarBottomGap + GlassFloatingToolbarDefaults.ContainerHeight + 16.dp

    GlassScope(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Feed(menu = menu, contentPadding = gridPadding)

            GlassRadialMenu(
                state = menu,
                items = pinActions(),
                colors = GlassRadialMenuDefaults.colors(
                    containerColor = glass.container,
                    contentColor = glass.content,
                ),
            ) { key ->
                val index = key as Int
                PhotoTile(FeedImages[index], tint = index)
            }

            PinboardToolbar(
                glass = glass,
                onFabClick = onToggleDark,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    // Slides off the bottom while the radial menu's open:
                    // glass draws above the scrim, so it can't be dimmed.
                    .offset {
                        val p = menu.progress.value.coerceAtLeast(0f)
                        IntOffset(0, (p * toolbarExit.toPx()).roundToInt())
                    }
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = ToolbarBottomGap),
            )
        }
    }
}

/** The radial menu's actions, as in Pinterest's, in Phosphor Bold like the toolbar. Nothing happens yet. */
@Composable
private fun pinActions() = listOf(
    GlassRadialMenuItem(painterResource(R.drawable.radial_save), "Save") {},
    GlassRadialMenuItem(painterResource(R.drawable.radial_share), "Share") {},
    GlassRadialMenuItem(painterResource(R.drawable.radial_visual_search), "Visual search") {},
    GlassRadialMenuItem(painterResource(R.drawable.radial_send), "Send") {},
)

/** The unselected glass's tint and the content on it, for the toolbar and the radial menu. */
private class GlassTint(val container: Color, val content: Color)

/**
 * primaryContainer in light mode. In [dark] mode surfaceContainerHigh
 * instead: Expressive's dark primaryContainer is nearly as pale as primary,
 * so the toolbar's selection pill and the radial menu's selected item
 * would vanish against it. Faded alongside the theme's own switch, not jumped.
 */
@Composable
private fun glassTint(dark: Boolean): GlassTint {
    val darkness by animateFloatAsState(if (dark) 1f else 0f, tween(DarkModeFadeMillis))
    val scheme = MaterialTheme.colorScheme
    return GlassTint(
        container = lerp(scheme.primaryContainer, scheme.surfaceContainerHigh, darkness),
        content = lerp(scheme.onPrimaryContainer, scheme.onSurface, darkness),
    )
}

/** The toolbar's destinations, in order. Home, the first, is the only one with the +. */
private val Destinations = listOf(
    R.drawable.pin_home to "Home",
    R.drawable.pin_search to "Search",
    R.drawable.pin_chat to "Messages",
    R.drawable.pin_bell to "Notifications",
)

/**
 * The glass floating toolbar. Tapping a destination moves the selection pill
 * to it, as does dragging across them; Home starts selected. The + is out
 * only on Home, tucking into the pill on any other destination and coming
 * back out on returning. The glass is tinted [glass]; the + is [onFabClick],
 * in tertiary.
 */
@Composable
private fun GlassScope.PinboardToolbar(glass: GlassTint, onFabClick: () -> Unit, modifier: Modifier = Modifier) {
    var selected by remember { mutableIntStateOf(0) }
    GlassHorizontalFloatingToolbar(
        showFab = selected == 0,
        onFabClick = onFabClick,
        modifier = modifier,
        fabIcon = {
            Icon(painterResource(R.drawable.pin_add), contentDescription = "Add", modifier = Modifier.fillMaxSize())
        },
        // The + in tertiary, which flips with the mode like primary does:
        // deep with a light icon in light mode, pale with a dark one in dark.
        colors = GlassFloatingToolbarDefaults.colors(
            toolbarContainerColor = glass.container,
            toolbarContentColor = glass.content,
            fabContainerColor = MaterialTheme.colorScheme.tertiary,
            fabContentColor = MaterialTheme.colorScheme.onTertiary,
        ),
    ) {
        Destinations.forEachIndexed { index, (icon, label) ->
            GlassToolbarItem(
                selected = index == selected,
                onClick = { selected = index },
            ) {
                Icon(painterResource(icon), contentDescription = label)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Feed
// ---------------------------------------------------------------------------

// One Piece, Pokémon and Yu-Gi-Oh! fan art, for this prototype only.
private val OnePieceImages = listOf(
    R.drawable.chopper, R.drawable.luffy, R.drawable.nami, R.drawable.sanji, R.drawable.usopp, R.drawable.zoro,
)
private val PokemonImages = listOf(
    R.drawable.arcanine, R.drawable.dragonite, R.drawable.gengar, R.drawable.gyrados,
    R.drawable.lugia, R.drawable.meowth, R.drawable.totodile,
)

/** The feed: everything, then the same set once more. */
private val FeedImages = (OnePieceImages + PokemonImages + R.drawable.yugi).let { it + it }

/** Every tile's shape, width over height: a little portrait. */
private const val TileRatio = 0.8f

/**
 * The grid. Long-pressing a tile opens [menu] from it, and the tile hides
 * while the menu draws its lifted copy.
 */
@Composable
private fun Feed(menu: GlassRadialMenuState, contentPadding: PaddingValues) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = if (maxWidth < 600.dp) 2 else 3
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(TileGap),
            horizontalArrangement = Arrangement.spacedBy(TileGap),
        ) {
            itemsIndexed(FeedImages) { index, image ->
                PhotoTile(
                    image = image,
                    tint = index,
                    modifier = Modifier
                        .glassRadialMenuSource(menu, key = index)
                        .graphicsLayer { alpha = if (menu.sourceKey == index) 0f else 1f },
                )
            }
        }
    }
}

/** The loading placeholders cycle through the scheme's container roles. */
@Composable
private fun placeholderColor(index: Int): Color = with(MaterialTheme.colorScheme) {
    listOf(primaryContainer, secondaryContainer, tertiaryContainer, surfaceContainerHighest)
}.let { it[index % it.size] }

/** Just the photo, cropped to a rounded tile. */
@Composable
private fun PhotoTile(@DrawableRes image: Int, tint: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(TileRatio)
            .graphicsLayer {
                shape = RoundedCornerShape(TileCorner)
                clip = true
            }
            // Placeholder while the photo loads: a scheme container, not grey.
            .background(placeholderColor(tint)),
    ) {
        AsyncImage(
            model = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
