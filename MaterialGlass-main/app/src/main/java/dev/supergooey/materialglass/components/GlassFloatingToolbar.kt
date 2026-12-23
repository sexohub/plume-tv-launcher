package dev.supergooey.materialglass.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.FloatingToolbarColors
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import dev.supergooey.materialglass.R
import dev.supergooey.materialglass.glass.GlassAppearance
import dev.supergooey.materialglass.glass.sizedFor
import dev.supergooey.materialglass.glass.GlassCorners
import dev.supergooey.materialglass.glass.GlassGroup
import dev.supergooey.materialglass.glass.GlassScope
import kotlin.math.round

object GlassFloatingToolbarDefaults {
    // M3 FloatingToolbar metrics. Internal to material3, hence the copies.

    /**
     * The component's minimum height: a medium FAB's, so the pill sits
     * centered in it. A bigger FAB makes it taller.
     */
    val ContainerHeight = 80.dp
    val PillHeight = FloatingToolbarDefaults.ContainerSize
    val PillContentPadding = 4.dp

    /**
     * A [GlassToolbarItem]'s height, and so its selection pill's: the pill's
     * height less its content padding top and bottom, so the selection sits
     * concentric in it, close to the glass's edge.
     */
    val ItemHeight = 56.dp

    /**
     * The selected item is wider, so its pill is roomy, and the rest are
     * narrower, drawing their icons closer together. With one selected the
     * row's width is the same whichever it is.
     */
    val ItemWidth = 48.dp
    val SelectedItemWidth = 72.dp

    /**
     * Items widening and narrowing as the selection moves. All on the same
     * spring, so one grows exactly as much as another shrinks.
     */
    val ItemWidthSpec: AnimationSpec<Dp> = spring(dampingRatio = 0.8f, stiffness = 380f)

    /**
     * The selection pill's slide. The edge leading the way is on the stiffer
     * spring and the trailing edge catches up on the softer one, so the pill
     * stretches toward where it's going and settles back, like iOS's.
     */
    val SelectionLeadingSpec: AnimationSpec<Float> = spring(dampingRatio = 0.7f, stiffness = 700f)
    val SelectionTrailingSpec: AnimationSpec<Float> = spring(dampingRatio = 0.8f, stiffness = 300f)

    /** Pill to FAB. */
    val FabGap = 8.dp

    /** The pill giving way to a FAB press: softer and bouncier than the press. */
    val ShoveStiffness = 60f
    const val ShoveDamping = 0.45f

    /**
     * How far the FAB reaches to blob with the pill, at the midpoint of its
     * trip. 0 at both ends, so the two are separate shapes at rest. Same as
     * the media controls and the FAB menu.
     */
    val TravelMergeRadius = 60.dp

    /** The fraction of the tuck the FAB slides at full size before it shrinks away. */
    const val ShrinkDelay = 0.35f

    /** The fraction of the tuck over which the FAB's icon fades out, before any blobbing. */
    const val ContentFadeEnd = 0.2f

    const val TintAlpha = 0.75f

    /**
     * Sized ([sizedFor]) for the smaller of the pill and a [fabSize] FAB: the
     * Baseline FAB's 56dp, or the 64dp pill next to a bigger one. The pill
     * and FAB merge, so they share one appearance.
     */
    fun appearance(fabSize: GlassFabSize): GlassAppearance =
        GlassAppearance().sizedFor(minOf(PillHeight, fabSize.containerSize))

    /** Same as the media controls. */
    const val ExpansionStiffness = Spring.StiffnessVeryLow

    /** Bouncy coming out, calm tucking in. Same spring as the media controls. */
    fun expansionSpec(expanding: Boolean, stiffness: Float = ExpansionStiffness): AnimationSpec<Float> = spring(
        dampingRatio = if (expanding) Spring.DampingRatioLowBouncy else Spring.DampingRatioNoBouncy,
        stiffness = stiffness,
        visibilityThreshold = 0.0001f,
    )

    /**
     * The FAB menu's primary set, as in [GlassMediaControlsDefaults.colors]:
     * the pill in primaryContainer like the side buttons, the FAB in primary,
     * the accent, like the playing play button and the close button.
     */
    @Composable
    fun colors(
        toolbarContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
        toolbarContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
        fabContainerColor: Color = MaterialTheme.colorScheme.primary,
        fabContentColor: Color = MaterialTheme.colorScheme.onPrimary,
    ) = FloatingToolbarColors(
        toolbarContainerColor = toolbarContainerColor,
        toolbarContentColor = toolbarContentColor,
        fabContainerColor = fabContainerColor,
        fabContentColor = fabContentColor,
    )

    /** Fills the icon size the [GlassFabSize] gives it. */
    val FabIcon: @Composable () -> Unit = {
        Icon(
            painter = painterResource(R.drawable.ic_add),
            contentDescription = "Add",
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Glass remake of M3 Expressive's HorizontalFloatingToolbar with a trailing
 * FAB, moving like [GlassMediaControls]. The pill and the FAB share one
 * [GlassGroup] but are separate shapes at rest. When [showFab] changes, the
 * FAB shoots out of (or slides back into) the pill's trailing end, bridged to
 * it mid-trip and pinched off at both ends, like the media controls' side
 * buttons out of the play button.
 *
 * With [recenter] (the default) the component's width follows the FAB's
 * slide, so a centered parent keeps the whole toolbar centered and the pill
 * shifts over as the FAB comes and goes. Without it the pill never moves,
 * the way the play button stays put while the side buttons fly.
 *
 * Pressing the FAB squishes it and scales it up uniformly, and the pill gets
 * narrower and pushed on a softer spring, as in the media controls and the
 * FAB menu. The pill itself doesn't react to presses: its buttons do, with
 * [GlassToolbarItem]'s selection pill and ripples. The only merging is the
 * FAB's travel bell.
 *
 * @param colors container colors become the glass tints (at [tintAlpha]),
 * content colors go on top. Pass M3's vibrant or standard toolbar colors to
 * match a material3 toolbar.
 * @param content the pill's buttons, usually [GlassToolbarItem]s.
 */
@Composable
fun GlassScope.GlassHorizontalFloatingToolbar(
    showFab: Boolean,
    onFabClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: FloatingToolbarColors = GlassFloatingToolbarDefaults.colors(),
    fabSize: GlassFabSize = GlassFabSize.Baseline,
    appearance: GlassAppearance = GlassFloatingToolbarDefaults.appearance(fabSize),
    tintAlpha: Float = GlassFloatingToolbarDefaults.TintAlpha,
    travelMergeRadius: Dp = GlassFloatingToolbarDefaults.TravelMergeRadius,
    expansionStiffness: Float = GlassFloatingToolbarDefaults.ExpansionStiffness,
    recenter: Boolean = true,
    fabIcon: @Composable () -> Unit = GlassFloatingToolbarDefaults.FabIcon,
    content: @Composable RowScope.() -> Unit,
) {
    // Crisp at rest: the only merging is the FAB's own travel radius.
    val group = remember { GlassGroup(mergeRadius = 0.dp) }
    // 0 = tucked into the pill, 1 = out beside it. Bouncy, so it overshoots past 1.
    val expansion = remember { Animatable(if (showFab) 1f else 0f) }
    val press = remember { Animatable(0f) }
    val shove = remember { Animatable(0f) }

    LaunchedEffect(showFab) {
        expansion.animateTo(
            if (showFab) 1f else 0f,
            GlassFloatingToolbarDefaults.expansionSpec(showFab, expansionStiffness),
        )
    }

    Layout(
        modifier = modifier,
        content = {
            GlassToolbarFab(
                enabled = showFab,
                onClick = onFabClick,
                expansion = expansion,
                press = press,
                shove = shove,
                fabSize = fabSize,
                colors = colors,
                tintAlpha = tintAlpha,
                travelMergeRadius = travelMergeRadius,
                group = group,
                appearance = appearance,
                icon = fabIcon,
            )
            GlassToolbarPill(
                colors = colors,
                tintAlpha = tintAlpha,
                group = group,
                appearance = appearance,
                content = content,
            )
        },
    ) { measurables, _ ->
        val (fab, pill) = measurables
        val d = GlassFloatingToolbarDefaults
        val e = expansion.value
        val p = press.value.coerceAtLeast(0f)
        // Not clamped: its dip below 0 on release is the pill bouncing back
        // past its size.
        val s = shove.value
        val height = maxOf(d.ContainerHeight, fabSize.containerSize).roundToPx()
        val pillHeight = d.PillHeight.roundToPx()
        val fabSize = fabSize.containerSize.toPx()
        val gap = d.FabGap.toPx()
        val pillWidth = pill.maxIntrinsicWidth(pillHeight)
        // The FAB presses as PressShape says, scaling up uniformly about its
        // center. The pill has no press of its own: it just gives up the
        // FAB's growth toward it as the shove catches up (until then the
        // growth eats the gap), getting narrower, never shorter.
        val fabHalfGrowth = PressShape.growth(fabSize) / 2f
        val pillRight = pillWidth - s * fabHalfGrowth
        val pt = (height - pillHeight) / 2
        val pillPlaceable = pill.measure(
            Constraints.fixed(round(pillRight).toInt().coerceAtLeast(0), pillHeight),
        )

        // The FAB's trailing edge slides from the pill's trailing edge
        // (tucked, e = 0) out to its resting spot (e = 1; past 1 flings it a
        // little further). Pressed, it scales up uniformly from its center.
        val restRight = pillWidth + e * (gap + fabSize)
        val fabRight = restRight + p * fabHalfGrowth
        val fabLeft = restRight - fabSize - p * fabHalfGrowth
        val fabHeight = fabSize + p * 2f * fabHalfGrowth
        val fabTop = (height - fabHeight) / 2f
        // Rounds edges, not sizes, so the edges a press doesn't move never
        // wobble a pixel.
        val l = round(fabLeft).toInt()
        val t = round(fabTop).toInt()
        val fabPlaceable = fab.measure(
            Constraints.fixed(
                (round(fabRight).toInt() - l).coerceAtLeast(0),
                (round(fabTop + fabHeight).toInt() - t).coerceAtLeast(0),
            ),
        )

        // Recentering: follows the FAB's slide, so a centered parent keeps
        // the whole toolbar centered and the pill shifts over as the FAB
        // comes and goes. Otherwise always the FAB-out width, so the pill
        // never moves. Either way, presses and the bounce's overshoot just
        // place a little outside it.
        val width = if (recenter) {
            round(restRight).toInt().coerceAtLeast(pillWidth)
        } else {
            round(pillWidth + gap + fabSize).toInt()
        }
        layout(width, height) {
            fabPlaceable.placeRelative(l, t)
            // Last, so it's on top for touches while the FAB is tucked behind it.
            pillPlaceable.placeRelative(0, pt)
        }
    }
}

/** The toolbar's pill: plain glass that doesn't react to presses. Its buttons do. */
@Composable
private fun GlassScope.GlassToolbarPill(
    colors: FloatingToolbarColors,
    tintAlpha: Float,
    group: GlassGroup,
    appearance: GlassAppearance,
    content: @Composable RowScope.() -> Unit,
) {
    val d = GlassFloatingToolbarDefaults
    val selection = remember { ToolbarSelection() }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(selection) {
        // Wherever the selected item is, the pill goes: snapped there the
        // first time, sliding after that.
        snapshotFlow { selection.target }.filterNotNull().collect { target ->
            if (!selection.shown) {
                selection.left.snapTo(target.left)
                selection.right.snapTo(target.right)
                selection.shown = true
                return@collect
            }
            val rightward = selection.rightward
            launch {
                selection.left.animateTo(
                    target.left,
                    if (rightward) d.SelectionTrailingSpec else d.SelectionLeadingSpec,
                )
            }
            launch {
                selection.right.animateTo(
                    target.right,
                    if (rightward) d.SelectionLeadingSpec else d.SelectionTrailingSpec,
                )
            }
        }
    }
    Box(
        modifier = Modifier
            .glass(
                cornerRadius = d.PillHeight / 2,
                tint = colors.toolbarContainerColor.copy(alpha = tintAlpha),
                group = group,
                appearance = appearance,
            )
            // After .glass so it's recorded with the content the glass
            // overlay draws, keeping the buttons inside the pill when a FAB
            // press narrows it.
            .graphicsLayer {
                shape = RoundedCornerShape(d.PillHeight / 2)
                clip = true
            },
        contentAlignment = Alignment.Center,
    ) {
        // There's no Surface, so nothing else provides a content color.
        CompositionLocalProvider(
            LocalContentColor provides colors.toolbarContentColor,
            LocalToolbarSelection provides selection,
        ) {
            // Measured unbounded and centered: when a FAB press narrows the
            // pill, the buttons shift over a little instead of getting
            // squashed.
            Row(
                modifier = Modifier
                    .wrapContentWidth(Alignment.CenterHorizontally, unbounded = true)
                    .padding(horizontal = d.PillContentPadding)
                    .onPlaced { selection.rowCoordinates = it }
                    // Same space as the items' bounds: after the padding.
                    .pointerInput(selection) { sweepSelect(selection, haptics) }
                    // The selection pill: solid, not glass, behind the items.
                    .drawBehind {
                        val target = selection.target
                        if (!selection.shown || target == null) return@drawBehind
                        val left = selection.left.value
                        val width = selection.right.value - left
                        if (width <= 0f) return@drawBehind
                        drawRoundRect(
                            color = selection.color,
                            topLeft = Offset(left, target.top),
                            size = Size(width, target.height),
                            cornerRadius = CornerRadius(target.height / 2),
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

/**
 * Where the toolbar's selection pill is headed and where it is, in the
 * pill's row's coordinates. The selected [GlassToolbarItem] reports its
 * bounds and color; the pill slides there and draws it.
 */
@Stable
private class ToolbarSelection {
    var rowCoordinates: LayoutCoordinates? = null
    var target by mutableStateOf<Rect?>(null)
    var color by mutableStateOf(Color.Transparent)
    var shown by mutableStateOf(false)

    /**
     * Which way the pill is headed, set once when the selection changes:
     * the target keeps moving as the items resize on the way, which would
     * make comparing positions flip-flop.
     */
    var rightward = true
    val left = Animatable(0f)
    val right = Animatable(0f)

    /** The items in the row, for sweeping across them. */
    val items = mutableListOf<ToolbarItemEntry>()

    /**
     * The item under [x] in the row, or [current] off the ends: dragging
     * past either end, or above or below the row, keeps the last one.
     */
    fun itemAt(x: Float, current: ToolbarItemEntry?): ToolbarItemEntry? =
        items.firstOrNull { item -> item.bounds?.let { x >= it.left && x < it.right } == true } ?: current

    /** [item]'s bounds in the row, or null before both are laid out. */
    fun boundsOf(item: LayoutCoordinates): Rect? {
        val row = rowCoordinates ?: return null
        if (!row.isAttached || !item.isAttached) return null
        return row.localBoundingBoxOf(item, clipBounds = false)
    }
}

/** One [GlassToolbarItem], as the sweep sees it. */
private class ToolbarItemEntry {
    var bounds: Rect? = null
    var onClick: () -> Unit = {}
}

/**
 * Touch and drag across the toolbar's items, like the FAB menu's sweep:
 * crossing into another item selects it (its onClick) with a haptic tick,
 * and the pill slides along under the finger. It watches on the way in
 * (Initial pass) without consuming, so a plain tap is still the item's own
 * click; once the finger has crossed into another item it takes the rest
 * of the gesture, which cancels the click where it started.
 */
private suspend fun PointerInputScope.sweepSelect(selection: ToolbarSelection, haptics: HapticFeedback) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var current = selection.itemAt(down.position.x, null) ?: return@awaitEachGesture
        var sweeping = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (sweeping) change.consume()
                break
            }
            val hit = selection.itemAt(change.position.x, current)
            if (hit != null && hit !== current) {
                sweeping = true
                current = hit
                hit.onClick()
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            if (sweeping) change.consume()
        }
    }
}

private val LocalToolbarSelection = staticCompositionLocalOf<ToolbarSelection?> { null }

/**
 * One of the toolbar pill's buttons, for [GlassHorizontalFloatingToolbar]'s
 * content. The selected one sits on a solid pill (not glass) in
 * [selectedContainerColor], and the pill slides over to whichever item is
 * selected next, like iOS's tab bars. Icons are in [contentColor], turning
 * [selectedContentColor] as the pill covers them. Touching down and dragging
 * across the items selects each one the finger crosses into.
 *
 * @param content the icon, usually an [Icon] without its own tint.
 */
@Composable
fun GlassToolbarItem(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary,
    contentColor: Color = LocalContentColor.current,
    content: @Composable () -> Unit,
) {
    val d = GlassFloatingToolbarDefaults
    val selection = LocalToolbarSelection.current
    val width by animateDpAsState(if (selected) d.SelectedItemWidth else d.ItemWidth, d.ItemWidthSpec)
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val entry = remember { ToolbarItemEntry() }
    val currentOnClick by rememberUpdatedState(onClick)
    DisposableEffect(selection) {
        entry.onClick = { currentOnClick() }
        selection?.items?.add(entry)
        onDispose { selection?.items?.remove(entry) }
    }
    val wasSelected = remember { booleanArrayOf(false) }
    SideEffect {
        if (selected && selection != null) {
            selection.color = selectedContainerColor
            // Laid out as it was before the selection: right for telling
            // which way the pill has to go.
            val current = coordinates[0]?.let { selection.boundsOf(it) }
            if (!wasSelected[0] && current != null) {
                selection.rightward = current.center.x > (selection.left.value + selection.right.value) / 2f
            }
            // Also here: a selection change alone lays nothing out again.
            current?.let { selection.target = it }
        }
        wasSelected[0] = selected
    }
    // How much of this item the pill covers, 0 to 1.
    val coverage = if (selection == null || !selection.shown) {
        if (selected) 1f else 0f
    } else {
        bounds?.let { b ->
            val overlap = minOf(b.right, selection.right.value) - maxOf(b.left, selection.left.value)
            (overlap / b.width).coerceIn(0f, 1f)
        } ?: 0f
    }
    Box(
        modifier = modifier
            .size(width, d.ItemHeight)
            .onGloballyPositioned { item ->
                coordinates[0] = item
                val b = selection?.boundsOf(item) ?: return@onGloballyPositioned
                bounds = b
                entry.bounds = b
                if (selected) selection.target = b
            }
            .clip(CircleShape)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = null,
                indication = ripple(),
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides lerp(contentColor, selectedContentColor, coverage),
            content = content,
        )
    }
}

/**
 * The toolbar's FAB: plain glass, no ripple. It slides at full size for the
 * first [GlassFloatingToolbarDefaults.ShrinkDelay] of the tuck, then shrinks
 * away behind the pill, with its icon gone before any blobbing.
 */
@Composable
private fun GlassScope.GlassToolbarFab(
    enabled: Boolean,
    onClick: () -> Unit,
    expansion: Animatable<Float, *>,
    press: Animatable<Float, *>,
    shove: Animatable<Float, *>,
    fabSize: GlassFabSize,
    colors: FloatingToolbarColors,
    tintAlpha: Float,
    travelMergeRadius: Dp,
    group: GlassGroup,
    appearance: GlassAppearance,
    icon: @Composable () -> Unit,
) {
    val d = GlassFloatingToolbarDefaults
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressSpring(
        interactionSource = interactionSource,
        press = press,
        spatialSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        shove = shove,
        shoveSpec = spring(d.ShoveDamping, d.ShoveStiffness),
    )
    val squish by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    )

    val e = expansion.value
    val collapse = 1f - e
    val shrink = ((collapse - d.ShrinkDelay) / (1f - d.ShrinkDelay)).coerceIn(0f, 1f)
    // Swells mid-trip only: bridged to the pill while it slides, separate at
    // both ends.
    val travel = (4f * e * collapse).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .glass(
                corners = GlassCorners(lerp(fabSize.corner, PressShape.corner(fabSize.containerSize), squish)),
                tint = colors.fabContainerColor.copy(alpha = tintAlpha),
                group = group,
                scale = 1f - shrink,
                appearance = appearance,
                mergeRadius = travelMergeRadius * travel,
            )
            // After .glass, so it fades the icon drawn on the glass. Read in
            // the draw phase: gone in the first 20% of the tuck, back only in
            // the last 20% coming out.
            .graphicsLayer {
                alpha = (1f - (1f - expansion.value) / d.ContentFadeEnd).coerceIn(0f, 1f)
            }
            .then(if (enabled) Modifier else Modifier.clearAndSetSemantics {})
            .clickable(
                interactionSource = interactionSource,
                // No ripple: the squish, growth and blob are the indication.
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.fabContentColor) {
            Box(Modifier.size(fabSize.iconSize), contentAlignment = Alignment.Center) {
                icon()
            }
        }
    }
}
