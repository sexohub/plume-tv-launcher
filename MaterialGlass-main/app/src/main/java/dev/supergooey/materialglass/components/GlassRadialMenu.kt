package dev.supergooey.materialglass.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import dev.supergooey.materialglass.glass.GlassAppearance
import dev.supergooey.materialglass.glass.sizedFor
import dev.supergooey.materialglass.glass.GlassCorners
import dev.supergooey.materialglass.glass.GlassGroup
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/** One of the radial menu's actions: an icon-only glass button. */
@Immutable
data class GlassRadialMenuItem(
    val icon: Painter,
    val label: String,
    val onClick: () -> Unit,
)

/**
 * Container colors tint the glass; content colors go on top. The item under
 * the finger turns [selectedContainerColor]. The anchor under the finger is
 * a faint lens in [anchorColor]. [scrimColor] dims everything behind the
 * lifted content, at its own alpha when fully open.
 */
@Immutable
data class GlassRadialMenuColors(
    val containerColor: Color,
    val contentColor: Color,
    val selectedContainerColor: Color,
    val selectedContentColor: Color,
    val anchorColor: Color,
    val scrimColor: Color,
)

object GlassRadialMenuDefaults {
    val ItemSize = 56.dp
    val IconSize = 24.dp

    /** The lens under the finger that the items bead out of. */
    val AnchorSize = 44.dp

    /** From the anchor's center to each item's. */
    val Radius = 88.dp

    /**
     * Between neighboring items around the arc, in degrees. About as tight
     * as 56dp items go at [Radius] with a few dp between them.
     */
    const val AngleStep = 42f

    /**
     * How far the fan turns toward the middle of the screen at either edge,
     * in degrees: straight up from the middle, up and inward near the sides.
     */
    const val EdgeTilt = 55f

    /** The closest an item gets to the container's edges. */
    val EdgeMargin = 12.dp

    /** The finger this close to an item's resting center selects it... */
    val SelectRadius = 40.dp

    /** ...and has to get this far away again to let go of it. */
    val ReleaseRadius = 58.dp

    /** The selected item grows by this and squares off into [PressShape]'s corner. */
    const val SelectedScale = 1.2f

    /**
     * How far an item reaches to blob: at the midpoint of its trip out, and
     * for most of its trip back in. As in the FAB menu.
     */
    val TravelMergeRadius = 60.dp

    /**
     * The selected item's neighbors give way along the arc, like the FAB
     * menu's neighbors give way to a press: this many degrees for the next
     * one over, half that for the one after.
     */
    const val ShoveAngle = 6f

    /** How much a shoved neighbor squishes, as a fraction of its size. */
    const val ShoveSquish = 0.1f

    /** The neighbors giving way: softer than the selection, so they lag it, and bouncy. */
    val ShoveSpec: AnimationSpec<Float> = spring(dampingRatio = 0.45f, stiffness = 180f)

    /**
     * Heading out, an item stays shrunk for the first part of its trip,
     * full size by 65% of the way out.
     */
    const val ShrinkDelay = 0.35f

    /** Heading out, the icon fades in over the last of the trip. */
    const val ContentFadeEnd = 0.2f

    /** Between consecutive items heading out, left first. */
    const val StaggerDelayMillis = 30L

    /** Dismissing, the icon has faded out by this fraction of the shrink. */
    const val DismissContentFadeEnd = 0.6f

    const val TintAlpha = 0.75f
    const val AnchorTintAlpha = 0.3f

    /** How much the lifted content grows while the menu's open. */
    const val LiftScale = 1.18f

    /**
     * Sized ([sizedFor]) for the smallest piece, the 44dp anchor: the items
     * and anchor merge, so they share one appearance.
     */
    val Appearance = GlassAppearance().sizedFor(AnchorSize)

    /** Bouncy out; back in calm and fairly quick, slow enough to see the goo. */
    fun expansionSpec(expanding: Boolean): AnimationSpec<Float> = spring(
        dampingRatio = if (expanding) Spring.DampingRatioLowBouncy else Spring.DampingRatioNoBouncy,
        stiffness = if (expanding) Spring.StiffnessLow else 700f,
        visibilityThreshold = 0.0001f,
    )

    /** Closing: every item and the lens shrink away in place, together. */
    val DismissSpec: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 600f,
        visibilityThreshold = 0.0001f,
    )

    /** The scrim, the lift and the anchor: a little bounce up, none coming down. */
    fun progressSpec(opening: Boolean): AnimationSpec<Float> = spring(
        dampingRatio = if (opening) 0.65f else Spring.DampingRatioNoBouncy,
        stiffness = if (opening) 400f else Spring.StiffnessMediumLow,
        visibilityThreshold = 0.0001f,
    )


    /** The selected item's growth, shape and color. */
    val SelectionSpec: AnimationSpec<Float> = spring(dampingRatio = 0.55f, stiffness = 500f)

    @Composable
    fun colors(
        containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
        contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
        selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary,
        anchorColor: Color = containerColor,
        scrimColor: Color = Color.Black.copy(alpha = 0.85f),
    ) = GlassRadialMenuColors(
        containerColor = containerColor,
        contentColor = contentColor,
        selectedContainerColor = selectedContainerColor,
        selectedContentColor = selectedContentColor,
        anchorColor = anchorColor,
        scrimColor = scrimColor,
    )
}

/** Plenty for an arc; one expansion driver each. */
private const val MaxItems = 6

/** The defaults in px, set by the menu each composition. */
internal class RadialMetrics(
    val radius: Float,
    val itemSize: Float,
    val edgeMargin: Float,
    val topLimit: Float,
    val selectRadius: Float,
    val releaseRadius: Float,
)

/**
 * A [GlassRadialMenu]'s state, shared with the content that opens it via
 * [glassRadialMenuSource]. Read [sourceKey] to hide the source while it's
 * lifted, and [progress] to move other things out of the way.
 */
@Stable
class GlassRadialMenuState {
    /** Open from the long press until the finger lifts. */
    var isOpen by mutableStateOf(false)
        private set

    /** The lifted source's key, until the menu has finished closing. */
    var sourceKey by mutableStateOf<Any?>(null)
        private set

    /** Where the source sits, in the menu's coordinates. */
    var sourceBounds by mutableStateOf(Rect.Zero)
        private set

    /** Where the long press landed, in the menu's coordinates. */
    var anchor by mutableStateOf(Offset.Zero)
        private set

    /** The item under the finger, or -1. */
    var selected by mutableIntStateOf(-1)
        private set

    /** 0 closed, 1 open: the scrim and the lift. Overshoots a little opening. */
    val progress = Animatable(0f)

    /** The lens's size: pops out with [progress], shrinks away just behind the items. */
    internal val anchorScale = Animatable(0f)

    internal val expansions = List(MaxItems) { Animatable(0f) }

    /** 0 while open, 1 once every item has shrunk away in place. */
    internal val dismissal = Animatable(0f)

    /** Each item's resting center for the current opening, in the menu's coordinates. */
    internal var restCenters by mutableStateOf<List<Offset>>(emptyList())

    /** What the arc turns around (the anchor, shifted off the edges) and which way index runs around it. */
    internal var arcCenter = Offset.Zero
    internal var arcDirection = 1f

    /** Per item: how selected it is, and how far its neighbors have given way to it (lagging, bouncy). */
    internal val selections = List(MaxItems) { Animatable(0f) }
    internal val shoves = List(MaxItems) { Animatable(0f) }

    internal var containerCoordinates: LayoutCoordinates? = null
    internal var itemCount = 0
    internal var haptics: HapticFeedback? = null
    internal var onSelect: (Int) -> Unit = {}
    internal var metrics: RadialMetrics? = null

    internal fun open(key: Any, bounds: Rect, anchor: Offset) {
        val m = metrics ?: return
        val width = containerCoordinates?.size?.width?.toFloat() ?: return
        sourceKey = key
        sourceBounds = bounds
        this.anchor = anchor
        selected = -1
        restCenters = arc(anchor, width, m)
        isOpen = true
        haptics?.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    /**
     * Fans the items out around [anchor]: above it, turned inward near the
     * sides, or below it when there's no room above. Left to right either
     * way, then shifted to stay clear of the side edges.
     */
    private fun arc(anchor: Offset, width: Float, m: RadialMetrics): List<Offset> {
        val n = itemCount
        if (n == 0) return emptyList()
        val f = (anchor.x / width).coerceIn(0f, 1f)
        val tilt = (0.5f - f) * 2f * GlassRadialMenuDefaults.EdgeTilt
        val reach = m.radius + m.itemSize / 2f + m.edgeMargin
        val up = anchor.y - reach >= m.topLimit
        val center = if (up) -90f + tilt else 90f - tilt
        val direction = if (up) 1f else -1f
        val centers = List(n) { i ->
            val degrees = center + direction * (i - (n - 1) / 2f) * GlassRadialMenuDefaults.AngleStep
            val radians = Math.toRadians(degrees.toDouble())
            anchor + Offset(cos(radians).toFloat() * m.radius, sin(radians).toFloat() * m.radius)
        }
        val minX = m.edgeMargin + m.itemSize / 2f
        val maxX = width - minX
        val left = centers.minOf { it.x }
        val right = centers.maxOf { it.x }
        val shift = when {
            left < minX -> minX - left
            right > maxX -> maxX - right
            else -> 0f
        }
        arcCenter = anchor + Offset(shift, 0f)
        arcDirection = direction
        return centers.map { it + Offset(shift, 0f) }
    }

    internal fun moveTo(finger: Offset) {
        if (!isOpen) return
        val m = metrics ?: return
        val rests = restCenters
        var sel = selected
        // Sticky: the selected item holds on until the finger's well clear.
        if (sel in rests.indices && (finger - rests[sel]).getDistance() > m.releaseRadius) sel = -1
        var best = -1
        var bestDistance = m.selectRadius
        rests.forEachIndexed { i, rest ->
            val d = (finger - rest).getDistance()
            if (d < bestDistance) {
                best = i
                bestDistance = d
            }
        }
        if (best >= 0 && best != sel && (sel < 0 || bestDistance < (finger - rests[sel]).getDistance())) sel = best
        if (sel != selected) {
            selected = sel
            if (sel >= 0) haptics?.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    /** The finger lifted: runs the selected item's action, if any, and closes. */
    internal fun release() {
        if (!isOpen) return
        val sel = selected
        close()
        if (sel >= 0) {
            haptics?.performHapticFeedback(HapticFeedbackType.Confirm)
            onSelect(sel)
        }
    }

    /** Closes without running anything. */
    fun dismiss() {
        if (isOpen) close()
    }

    private fun close() {
        isOpen = false
    }

    internal fun finishClosing() {
        sourceKey = null
        selected = -1
    }
}

/**
 * Makes this content open [state]'s radial menu on a long press, keyed by
 * [key] (which the menu's `lifted` content gets back). The same press then
 * drives the menu: slide toward an item to select it, lift to run it, or
 * lift anywhere else to close. Until the long press, touches pass through,
 * so a scrolling parent still scrolls.
 */
@Composable
fun Modifier.glassRadialMenuSource(state: GlassRadialMenuState, key: Any): Modifier {
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return this
        .onGloballyPositioned { coordinates[0] = it }
        .pointerInput(state, key) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                if (state.isOpen) return@awaitEachGesture
                val source = coordinates[0]?.takeIf { it.isAttached } ?: return@awaitEachGesture
                val container = state.containerCoordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                state.open(
                    key = key,
                    bounds = container.localBoundingBoxOf(source, clipBounds = false),
                    anchor = container.localPositionOf(source, longPress.position),
                )
                longPress.consume()
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == longPress.id }
                        if (change == null) {
                            state.dismiss()
                            break
                        }
                        change.consume()
                        if (!change.pressed) {
                            state.release()
                            break
                        }
                        if (source.isAttached) state.moveTo(container.localPositionOf(source, change.position))
                    }
                } catch (e: CancellationException) {
                    state.dismiss()
                    throw e
                }
            }
        }
}

/**
 * A liquid-glass radial menu, like Pinterest's long-press menu. A long press
 * on a [glassRadialMenuSource] lifts it ([lifted] redraws it above a scrim,
 * growing a little) and drops a faint glass lens under the finger, and the
 * [items] bead out of the lens and fan out around it, bridged to it while
 * they travel, as in the FAB menu. Moving the finger close enough to an
 * item selects it: it grows, squares off and fills with the selected color. Lifting runs it; lifting anywhere else just closes.
 * Closing, every item shrinks away right where it is, the selected one
 * from its selected size, and the lens with them, while the scrim lifts
 * and the content settles back.
 *
 * Place it over the content it lifts from, filling the same space as the
 * [GlassScope]'s content: it draws the scrim and the lifted copy there, in
 * its own coordinates.
 */
@Composable
fun GlassScope.GlassRadialMenu(
    state: GlassRadialMenuState,
    items: List<GlassRadialMenuItem>,
    modifier: Modifier = Modifier,
    colors: GlassRadialMenuColors = GlassRadialMenuDefaults.colors(),
    appearance: GlassAppearance = GlassRadialMenuDefaults.Appearance,
    tintAlpha: Float = GlassRadialMenuDefaults.TintAlpha,
    lifted: @Composable (key: Any) -> Unit,
) {
    val d = GlassRadialMenuDefaults
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val topInset = WindowInsets.statusBars.getTop(density)
    val currentItems by rememberUpdatedState(items)
    SideEffect {
        state.haptics = haptics
        state.itemCount = items.size.coerceAtMost(MaxItems)
        state.onSelect = { i -> currentItems.getOrNull(i)?.onClick?.invoke() }
        state.metrics = with(density) {
            RadialMetrics(
                radius = d.Radius.toPx(),
                itemSize = d.ItemSize.toPx(),
                edgeMargin = d.EdgeMargin.toPx(),
                topLimit = topInset.toFloat(),
                selectRadius = d.SelectRadius.toPx(),
                releaseRadius = d.ReleaseRadius.toPx(),
            )
        }
    }
    val group = remember { GlassGroup(mergeRadius = 0.dp) }

    BackHandler(enabled = state.isOpen) { state.dismiss() }

    LaunchedEffect(state, state.isOpen) {
        val open = state.isOpen
        if (open) {
            // A fresh fan from the new anchor.
            state.expansions.forEach { it.snapTo(0f) }
            state.selections.forEach { it.snapTo(0f) }
            state.shoves.forEach { it.snapTo(0f) }
            state.anchorScale.snapTo(0f)
            state.dismissal.snapTo(0f)
        } else if (state.sourceKey == null) {
            return@LaunchedEffect
        }
        if (open) {
            launch { state.progress.animateTo(1f, d.progressSpec(true)) }
            launch { state.anchorScale.animateTo(1f, d.progressSpec(true)) }
            for (i in 0 until state.itemCount) {
                launch {
                    // Left first.
                    delay(i * d.StaggerDelayMillis)
                    state.expansions[i].animateTo(1f, d.expansionSpec(true))
                }
            }
        } else {
            // The items shrink away right where they are (any still heading
            // out stop where they got to), the lens with them, while the
            // scrim lifts and the pin settles back.
            listOf(
                launch { state.dismissal.animateTo(1f, d.DismissSpec) },
                launch { state.anchorScale.animateTo(0f, d.DismissSpec) },
                launch { state.progress.animateTo(0f, d.progressSpec(false)) },
            ).joinAll()
            state.finishClosing()
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.selected }.collect { selected ->
            for (i in 0 until MaxItems) {
                val target = if (i == selected) 1f else 0f
                launch { state.selections[i].animateTo(target, d.SelectionSpec) }
                launch { state.shoves[i].animateTo(target, d.ShoveSpec) }
            }
        }
    }

    Box(modifier.fillMaxSize().onPlaced { state.containerCoordinates = it }) {
        val key = state.sourceKey ?: return@Box
        // The scrim, then the lifted copy above it. The glass draws above both.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { drawRect(colors.scrimColor, alpha = state.progress.value.coerceIn(0f, 1f)) },
        )
        val bounds = state.sourceBounds
        with(density) {
            Box(
                Modifier
                    .offset { IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()) }
                    .size(bounds.width.toDp(), bounds.height.toDp())
                    .graphicsLayer {
                        val s = lerp(1f, d.LiftScale, state.progress.value)
                        scaleX = s
                        scaleY = s
                    },
            ) {
                lifted(key)
            }
        }
        RadialAnchor(state, colors, group, appearance)
        items.take(MaxItems).forEachIndexed { i, item ->
            RadialItem(state, i, item, colors, tintAlpha, group, appearance)
        }
    }
}

/** The faint lens under the finger: where the items come out of and go back into. */
@Composable
private fun GlassScope.RadialAnchor(
    state: GlassRadialMenuState,
    colors: GlassRadialMenuColors,
    group: GlassGroup,
    appearance: GlassAppearance,
) {
    val d = GlassRadialMenuDefaults
    Box(
        Modifier
            .offset {
                val half = d.AnchorSize.toPx() / 2f
                IntOffset((state.anchor.x - half).roundToInt(), (state.anchor.y - half).roundToInt())
            }
            .size(d.AnchorSize)
            .glass(
                cornerRadius = d.AnchorSize / 2,
                tint = colors.anchorColor.copy(alpha = d.AnchorTintAlpha),
                group = group,
                scale = state.anchorScale.value.coerceAtLeast(0f),
                appearance = appearance,
            ),
    )
}

@Composable
private fun GlassScope.RadialItem(
    state: GlassRadialMenuState,
    index: Int,
    item: GlassRadialMenuItem,
    colors: GlassRadialMenuColors,
    tintAlpha: Float,
    group: GlassGroup,
    appearance: GlassAppearance,
) {
    val d = GlassRadialMenuDefaults
    val rest = state.restCenters.getOrNull(index) ?: return
    val selection = state.selections[index].value
    val s = selection.coerceIn(0f, 1f)

    // Given way to the selected neighbors: turned away from them along the
    // arc and squished, the next one over fully, the one after by half.
    // Shoves aren't clamped: their dip below 0 is the bounce back.
    var turn = 0f
    var squish = 0f
    for (k in 0 until state.itemCount) {
        val apart = index - k
        val falloff = when (abs(apart)) {
            1 -> 1f
            2 -> 0.5f
            else -> 0f
        }
        if (falloff == 0f) continue
        val shove = state.shoves[k].value * falloff
        turn += sign(apart.toFloat()) * shove
        squish += shove
    }
    val turnRadians = Math.toRadians((state.arcDirection * turn * d.ShoveAngle).toDouble())
    val fromCenter = rest - state.arcCenter
    val turned = state.arcCenter + Offset(
        (fromCenter.x * cos(turnRadians) - fromCenter.y * sin(turnRadians)).toFloat(),
        (fromCenter.x * sin(turnRadians) + fromCenter.y * cos(turnRadians)).toFloat(),
    )

    val e = state.expansions[index].value
    val collapse = 1f - e
    val shrink = ((collapse - d.ShrinkDelay) / (1f - d.ShrinkDelay)).coerceIn(0f, 1f)
    val dismiss = state.dismissal.value.coerceIn(0f, 1f)
    val itemScale = (1f - shrink) * (1f - dismiss)
    val contentAlpha = (1f - collapse / d.ContentFadeEnd).coerceIn(0f, 1f) *
        (1f - dismiss / d.DismissContentFadeEnd).coerceIn(0f, 1f)
    // Out: swells mid-trip only, bridged to the lens while it travels,
    // separate at both ends. Selecting never merges it into its neighbors.
    // Dismissing, the reach goes with the size: a shape shrunk to nothing
    // still bulks up the blob by its reach.
    val travel = (4f * e * collapse).coerceIn(0f, 1f)
    val merge = d.TravelMergeRadius * travel * (1f - dismiss)

    // The bounce may overshoot the growth a little; never below rest size.
    val size: Dp = d.ItemSize *
        lerp(1f, d.SelectedScale, selection.coerceAtLeast(0f)) *
        (1f - d.ShoveSquish * squish).coerceIn(0.5f, 1.2f)
    val corner = lerp(size / 2, PressShape.corner(size), s)

    Box(
        modifier = Modifier
            .offset {
                val t = state.expansions[index].value
                val center = state.anchor + (turned - state.anchor) * t
                val half = size.toPx() / 2f
                IntOffset((center.x - half).roundToInt(), (center.y - half).roundToInt())
            }
            .size(size)
            .glass(
                corners = GlassCorners(corner),
                tint = lerp(colors.containerColor, colors.selectedContainerColor, s).copy(alpha = tintAlpha),
                group = group,
                scale = itemScale,
                appearance = appearance,
                mergeRadius = merge,
            )
            // After .glass, so it fades the icon drawn on the glass.
            .graphicsLayer { alpha = contentAlpha }
            .semantics { contentDescription = item.label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = item.icon,
            contentDescription = null,
            tint = lerp(colors.contentColor, colors.selectedContentColor, s),
            // The glass's scale is the shape's only: shrink the icon with it.
            modifier = Modifier
                .size(d.IconSize)
                .graphicsLayer {
                    scaleX = itemScale
                    scaleY = itemScale
                },
        )
    }
}
