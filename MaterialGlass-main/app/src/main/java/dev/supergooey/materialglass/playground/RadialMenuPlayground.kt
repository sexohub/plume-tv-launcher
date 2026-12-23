package dev.supergooey.materialglass.playground

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.supergooey.materialglass.R
import dev.supergooey.materialglass.components.GlassRadialMenu
import dev.supergooey.materialglass.components.GlassRadialMenuDefaults
import dev.supergooey.materialglass.components.GlassRadialMenuItem
import dev.supergooey.materialglass.components.GlassRadialMenuState
import dev.supergooey.materialglass.components.glassRadialMenuSource
import kotlin.math.roundToInt

private val TileCorner = 12.dp

/** Room below the grid for the collapsed sheet. */
private val GridBottom = 180.dp

@Composable
fun RadialMenuPlayground() {
    var role by remember { mutableStateOf(ColorRole.Primary) }
    var scrim by remember { mutableFloatStateOf(0.85f) }
    val menu = remember { GlassRadialMenuState() }

    ComponentPlayground(
        title = "Radial menu",
        hint = "Long-press a tile, slide to an action, lift.",
        defaultAppearance = GlassRadialMenuDefaults.Appearance,
        defaultTintAlpha = GlassRadialMenuDefaults.TintAlpha,
        fullBleed = true,
        controls = {
            RoleControl(role) { role = it }
            FloatControl("Scrim", scrim, 0f..1f, { "${(it * 100).roundToInt()}%" }) { scrim = it }
        },
    ) { tweaks ->
        val colors = role.colors()
        Box(Modifier.fillMaxSize()) {
            Tiles(menu)
            GlassRadialMenu(
                state = menu,
                items = listOf(
                    GlassRadialMenuItem(painterResource(R.drawable.radial_save), "Save") {},
                    GlassRadialMenuItem(painterResource(R.drawable.radial_share), "Share") {},
                    GlassRadialMenuItem(painterResource(R.drawable.radial_visual_search), "Visual search") {},
                    GlassRadialMenuItem(painterResource(R.drawable.radial_send), "Send") {},
                ),
                colors = GlassRadialMenuDefaults.colors(
                    containerColor = colors.container,
                    contentColor = colors.onContainer,
                    selectedContainerColor = colors.accent,
                    selectedContentColor = colors.onAccent,
                    scrimColor = Color.Black.copy(alpha = scrim),
                ),
                appearance = tweaks.appearance,
                tintAlpha = tweaks.tintAlpha,
            ) { key ->
                Tile(AlbumArt[key as Int])
            }
        }
    }
}

/** The album art as long-pressable tiles; a lifted tile hides while the menu draws its copy. */
@Composable
private fun Tiles(menu: GlassRadialMenuState) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(start = 4.dp, top = statusBar + 4.dp, end = 4.dp, bottom = GridBottom),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(AlbumArt) { index, art ->
            Tile(
                art = art,
                modifier = Modifier
                    .glassRadialMenuSource(menu, key = index)
                    .graphicsLayer { alpha = if (menu.sourceKey == index) 0f else 1f },
            )
        }
    }
}

@Composable
private fun Tile(@DrawableRes art: Int, modifier: Modifier = Modifier) {
    AsyncImage(
        model = art,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.8f)
            .graphicsLayer {
                shape = RoundedCornerShape(TileCorner)
                clip = true
            }
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}
