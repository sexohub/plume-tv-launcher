package dev.supergooey.materialglass.scenes

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import coil3.compose.AsyncImage
import com.materialkolor.PaletteStyle
import dev.supergooey.materialglass.R
import dev.supergooey.materialglass.components.GlassFabMenu
import dev.supergooey.materialglass.components.GlassFabMenuItem
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.components.GlassSplitButton
import dev.supergooey.materialglass.components.GlassSplitButtonDefaults
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.PressShape
import dev.supergooey.materialglass.components.PressSpring
import dev.supergooey.materialglass.glass.GlassCorners
import dev.supergooey.materialglass.glass.GlassScope
import kotlin.math.roundToInt
import dev.supergooey.materialglass.ui.theme.SharedTheme
import dev.supergooey.materialglass.ui.theme.ThemeSettings

/** The bar matches the other prototypes' top bars: Small glass, 16dp in, 8dp under the status bar. */
private val BarSize = GlassButtonSize.Small
private val BarMargin = 16.dp
private val BarTopGap = 8.dp
private val BarHeight = BarSize.height
private val CellSpacing = 2.dp
/** About three columns on a phone: fewer, bigger photos. */
private val MinCellSize = 128.dp

/** A selected photo shrinks into its cell and rounds off, as in Photos. */
private val SelectedInset = 10.dp
private val SelectedCorner = 16.dp
private val CheckBadgeSize = 24.dp

/** Icon-only leading side: a little wider than tall, like Photos' filter button. */
private val FilterPadding = PaddingValues(horizontal = 14.dp)

/** The month label: M3's Small leading padding, as the label side of a split button. */
private val MonthPadding = PaddingValues(horizontal = BarSize.leadingStartPadding)

/** The FAB menu's palette styles, nearest the FAB first: three that look far apart. */
private val PaletteStyles: List<Triple<PaletteStyle, ImageVector, String>> = listOf(
    Triple(PaletteStyle.TonalSpot, Icons.Rounded.Palette, "Tonal spot"),
    Triple(PaletteStyle.Expressive, Icons.Rounded.AutoAwesome, "Expressive"),
    Triple(PaletteStyle.Monochrome, Icons.Rounded.Contrast, "Monochrome"),
)

// Photos from Lorem Picsum (Unsplash license), shared with the music library.
private val Photos = listOf(
    R.drawable.album_turntable, R.drawable.album_blossom, R.drawable.album_peaks, R.drawable.album_concert,
    R.drawable.album_petunia, R.drawable.album_contrail, R.drawable.album_dunes, R.drawable.album_guitar,
    R.drawable.album_gull, R.drawable.album_bokeh, R.drawable.album_balloon, R.drawable.album_dandelion,
    R.drawable.album_golden, R.drawable.album_lanterns, R.drawable.album_branches, R.drawable.album_tide,
)

private val Months = listOf("December" to 9, "November" to 12, "October" to 9)

private sealed interface GridEntry {
    val month: Int

    data class Header(override val month: Int) : GridEntry
    data class Photo(override val month: Int, @DrawableRes val res: Int) : GridEntry
}

/**
 * Newest month first. The first month has no header row: the split button's
 * label is its header, and it follows the scroll.
 */
private val Entries: List<GridEntry> = buildList {
    Months.forEachIndexed { m, (_, count) ->
        if (m > 0) add(GridEntry.Header(m))
        repeat(count) { j -> add(GridEntry.Photo(m, Photos[(j * 7 + m * 5) % Photos.size])) }
    }
}

/**
 * A rebuild of the iOS Google Photos top bar: a filter button and a month
 * pill as one glass split button, centered, with "⋯" at the end.
 *
 * The month pill follows the scroll and is the split button's checked side:
 * tap it to select every photo in that month. It deepens from
 * primaryContainer to primary (the same container-plus-accent rule as the
 * other components), the photos shrink into their cells with check badges,
 * and a "× count" pill comes in at the start; tap it (or the month again)
 * to clear.
 *
 * For judging the glass over different palettes, the filter button steps
 * the seed to the next swatch, "⋯" switches light and dark (it keeps
 * Photos' overflow icon, to look the part), and the FAB menu picks how the
 * scheme is built from the seed (its palette style). Picking a style keeps
 * the menu open, so the colors change under its glass; the current style
 * wears a check.
 */
@Composable
fun PhotosScene() {
    var selectedMonth by remember { mutableStateOf<Int?>(null) }
    SharedTheme {
        PhotosScreen(
            selectedMonth = selectedMonth,
            onSelectedMonthChange = { selectedMonth = it },
            paletteStyle = ThemeSettings.style,
            onPaletteStyleChange = { ThemeSettings.style = it },
            onFilterClick = ThemeSettings::nextSeed,
            onOverflowClick = { ThemeSettings.dark = !ThemeSettings.dark },
            dark = ThemeSettings.dark,
        )
    }
}

/** The month the grid's scrolled to, as [PhotosScreen]'s split button shows it. */
private fun LazyGridState.photosMonth(): Int = Entries.getOrNull(firstVisibleItemIndex)?.month ?: 0

/** The Photos screen in the current theme, its state hoisted to the scene. */
@Composable
private fun PhotosScreen(
    selectedMonth: Int?,
    onSelectedMonthChange: (Int?) -> Unit,
    paletteStyle: PaletteStyle,
    onPaletteStyleChange: (PaletteStyle) -> Unit,
    onFilterClick: () -> Unit,
    onOverflowClick: () -> Unit,
    dark: Boolean,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val month by remember(gridState) { derivedStateOf { gridState.photosMonth() } }
    var menuExpanded by remember { mutableStateOf(false) }
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    GlassScope(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            // Runs under the status bar and the glass, like Photos, so
            // there's something to refract even at rest.
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(MinCellSize),
                contentPadding = PaddingValues(bottom = navBar),
                horizontalArrangement = Arrangement.spacedBy(CellSpacing),
                verticalArrangement = Arrangement.spacedBy(CellSpacing),
                modifier = Modifier.fillMaxSize(),
            ) {
                Entries.forEach { entry ->
                    when (entry) {
                        is GridEntry.Header -> item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = Months[entry.month].first,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(start = BarMargin, top = 24.dp, bottom = 12.dp),
                            )
                        }
                        is GridEntry.Photo -> item {
                            PhotoCell(entry.res, selected = entry.month == selectedMonth)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = statusBar + BarTopGap, start = BarMargin, end = BarMargin),
            ) {
                ClearSelectionPill(
                    count = selectedMonth?.let { Months[it].second },
                    onClick = { onSelectedMonthChange(null) },
                    modifier = Modifier.align(Alignment.CenterStart),
                )
                GlassSplitButton(
                    onLeadingClick = onFilterClick,
                    checked = selectedMonth == month,
                    onCheckedChange = { onSelectedMonthChange(if (it) month else null) },
                    size = BarSize,
                    colors = GlassSplitButtonDefaults.primaryColors(),
                    leadingContentPadding = FilterPadding,
                    trailingContentPadding = MonthPadding,
                    trailingContentDescription = null,
                    trailingStateDescription = { if (it) "Month selected" else "Month not selected" },
                    trailingContent = { MonthLabel(month) },
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Icon(
                        Icons.Filled.FilterList,
                        contentDescription = "Change theme color",
                        modifier = Modifier.size(BarSize.leadingIconSize),
                    )
                }
                GlassIconButton(
                    onClick = onOverflowClick,
                    size = BarSize,
                    width = GlassIconButtonWidth.Wide,
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    Icon(Icons.Filled.MoreHoriz, contentDescription = if (dark) "Light mode" else "Dark mode")
                }
            }

            GlassFabMenu(
                expanded = menuExpanded,
                onExpandedChange = { menuExpanded = it },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = BarMargin, bottom = navBar + BarMargin),
            ) {
                PaletteStyles.forEach { (style, icon, label) ->
                    GlassFabMenuItem(
                        onClick = { onPaletteStyleChange(style) },
                        icon = {
                            Icon(
                                if (style == paletteStyle) Icons.Rounded.Check else icon,
                                contentDescription = null,
                            )
                        },
                        text = { Text(label) },
                    )
                }
            }
        }
    }
}

/**
 * The month you've scrolled to, rolling up to an older month and down to a
 * newer one. Its size animates, and the glass follows it.
 */
@Composable
private fun MonthLabel(month: Int) {
    AnimatedContent(
        targetState = month,
        transitionSpec = {
            val older = targetState > initialState
            val enter = slideInVertically { if (older) it else -it } + fadeIn()
            val exit = slideOutVertically { if (older) -it else it } + fadeOut()
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        label = "Month",
    ) { m ->
        Text(Months[m].first)
    }
}

/** A square photo that, selected, shrinks into its cell, rounds off and gets a check badge. */
@Composable
private fun PhotoCell(@DrawableRes res: Int, selected: Boolean) {
    val t by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = GlassSplitButtonDefaults.MotionScheme.defaultSpatialSpec(),
        label = "Selected",
    )
    val tc = t.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        // Coil decodes at the cell's size (and caches it), instead of the
        // full-size JPEG for every cell.
        AsyncImage(
            model = res,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .padding(SelectedInset * tc)
                .clip(RoundedCornerShape(SelectedCorner * tc)),
        )
        if (tc > 0f) {
            Box(
                modifier = Modifier
                    .padding(4.dp)
                    .size(CheckBadgeSize)
                    .graphicsLayer {
                        alpha = tc
                        scaleX = t
                        scaleY = t
                    }
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * Photos' "× count" pill, in while there's a selection. It grows out of
 * nothing and shrinks back away (glass scale), keeping its last count while
 * it leaves.
 */
@Composable
private fun GlassScope.ClearSelectionPill(count: Int?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var lastCount by remember { mutableIntStateOf(0) }
    if (count != null) lastCount = count
    val visible = count != null
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = GlassSplitButtonDefaults.checkedSpec(),
        label = "Clear pill",
    )
    GlassPressable(
        onClick = onClick,
        enabled = visible,
        scale = scale,
        restCorner = BarHeight / 2,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = BarSize.leadingStartPadding),
            horizontalArrangement = Arrangement.spacedBy(BarSize.iconLabelSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Clear selection",
                modifier = Modifier.size(BarSize.leadingIconSize),
            )
            Text("$lastCount")
        }
    }
}

/**
 * A lone glass piece in the bar, pressing like the split button's sides:
 * squishes and scales up from its center as [PressShape] says, on the same
 * calm springs. [scale] shrinks the glass (and fades its content) away.
 */
@Composable
private fun GlassScope.GlassPressable(
    onClick: () -> Unit,
    restCorner: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    scale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val press = remember { Animatable(0f) }
    PressSpring(interactionSource, press, GlassSplitButtonDefaults.MotionScheme.slowSpatialSpec())
    val squish by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = GlassSplitButtonDefaults.MotionScheme.fastSpatialSpec(),
        label = "Squish",
    )

    Box(
        modifier = modifier
            .layout { measurable, _ ->
                // Measure the content at rest, then grow it about its center.
                val height = BarHeight.toPx()
                val natural = measurable.maxIntrinsicWidth(height.roundToInt())
                val p = press.value.coerceAtLeast(0f)
                val w = natural * PressShape.scale(p)
                val h = height * PressShape.scale(p)
                val placeable = measurable.measure(Constraints.fixed(w.roundToInt(), h.roundToInt()))
                layout(natural, height.roundToInt()) {
                    placeable.place(((natural - placeable.width) / 2f).roundToInt(), ((height - placeable.height) / 2f).roundToInt())
                }
            }
            .glass(
                corners = GlassCorners(lerp(restCorner, PressShape.corner(BarHeight), squish)),
                tint = MaterialTheme.colorScheme.primaryContainer.copy(alpha = GlassSplitButtonDefaults.TintAlpha),
                scale = scale.coerceAtLeast(0f),
                appearance = GlassSplitButtonDefaults.appearance(BarSize),
            )
            .graphicsLayer { alpha = scale.coerceIn(0f, 1f) }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides MaterialTheme.colorScheme.onPrimaryContainer,
            LocalTextStyle provides GlassSplitButtonDefaults.labelStyle(BarSize),
        ) {
            content()
        }
    }
}
