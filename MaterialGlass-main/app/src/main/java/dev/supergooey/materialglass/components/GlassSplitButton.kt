package dev.supergooey.materialglass.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import dev.supergooey.materialglass.glass.GlassAppearance
import dev.supergooey.materialglass.glass.sizedFor
import dev.supergooey.materialglass.glass.GlassCorners
import dev.supergooey.materialglass.glass.GlassGroup
import dev.supergooey.materialglass.glass.GlassScope
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * The glass buttons' sizes, shared by the split button, button group and
 * icon button. M3 Expressive's split button sizes (`SplitButton{XSmall…XLarge}Tokens` in
 * material3 1.5.0-alpha27), except [innerCorner]: about double M3's (Medium
 * 8dp instead of 4dp), softer and more playful at the seam, and kinder to the
 * glass bevel.
 *
 * The press is [PressShape]'s, which started here: M3 presses only the inner
 * corners (4dp → 12dp at Medium); the glass press squishes the whole piece
 * to one even rounded rect, the same direction for the inner corners.
 */
enum class GlassButtonSize(
    val height: Dp,
    val leadingStartPadding: Dp,
    val leadingEndPadding: Dp,
    val trailingPadding: Dp,
    val leadingIconSize: Dp,
    val trailingIconSize: Dp,
    val iconLabelSpacing: Dp,
    val innerCorner: Dp,
) {
    ExtraSmall(32.dp, 12.dp, 10.dp, 13.dp, 20.dp, 22.dp, 4.dp, 6.dp),
    Small(40.dp, 16.dp, 12.dp, 13.dp, 20.dp, 22.dp, 8.dp, 6.dp),
    Medium(56.dp, 24.dp, 24.dp, 15.dp, 24.dp, 26.dp, 8.dp, 8.dp),
    Large(96.dp, 48.dp, 48.dp, 29.dp, 32.dp, 38.dp, 12.dp, 12.dp),
    ExtraLarge(136.dp, 64.dp, 64.dp, 43.dp, 40.dp, 50.dp, 16.dp, 16.dp),
}

/**
 * Container colors tint the glass; content colors go on top. The trailing
 * button changes to its checked pair while checked. A transparent container
 * leaves the glass clear.
 */
@Immutable
data class GlassSplitButtonColors(
    val leadingContainerColor: Color,
    val leadingContentColor: Color,
    val trailingContainerColor: Color,
    val trailingContentColor: Color,
    val checkedTrailingContainerColor: Color,
    val checkedTrailingContentColor: Color,
)

object GlassSplitButtonDefaults {
    /**
     * Twice M3's 2dp (`BetweenSpace`): still tight enough to read as one
     * split control, wide enough that the seam reads as a gap in the glass
     * rather than a crease.
     */
    val Gap = 4.dp

    /**
     * The other side's spring. Calmer than the media controls' and FAB
     * menu's (60 / 0.45): it still lags the press a little, so the seam
     * squeezes before it gives way, but it doesn't bounce back past its size.
     */
    val ShoveStiffness = 150f
    const val ShoveDamping = 0.9f

    /**
     * The split button's springs come from M3's standard motion scheme, not
     * the expressive one the theme uses: same timing, almost no overshoot.
     * It's a settled control that stays split, so it shouldn't wobble.
     */
    val MotionScheme: androidx.compose.material3.MotionScheme = androidx.compose.material3.MotionScheme.standard()

    /** How the trailing side's corners, tint and icon move into and out of checked. */
    const val CheckedDamping = 0.9f

    const val TintAlpha = 0.75f

    /**
     * How strongly the content color lays over the trailing container while
     * checked, like an M3 state layer. That's what the docs' selected
     * variants show: filled gets lighter, elevated and outlined a little
     * darker.
     */
    const val CheckedStateLayerAlpha = 0.12f

    /**
     * Gentler than the other components' glass. The default 20dp bevel was
     * tuned on the 96dp media buttons; on a 56dp button it eats much of the
     * shape and creases hard at the 4dp inner corners. This keeps about the
     * media controls' bevel-to-height ratio, with a lower, softer extrusion
     * and less aberration.
     */
    val Appearance = GlassAppearance(
        bevelWidth = 12.dp,
        extrusion = 4.dp,
        strength = 80f,
        aberration = 16f,
        blurRadius = 2.dp,
    )

    /**
     * [Appearance] with the bevel and extrusion sized for [size]'s height
     * ([sizedFor]): cut down below Medium, where 12dp would be nearly a third
     * of a Small button and wider than its 6dp inner corners, creasing into
     * hard lines; grown above it, where 12dp looks flat on a 96dp button.
     */
    fun appearance(size: GlassButtonSize): GlassAppearance = Appearance.sizedFor(size.height)

    /** Barely any overshoot either way. */
    fun checkedSpec(stiffness: Float = Spring.StiffnessMediumLow) = spring(
        dampingRatio = CheckedDamping,
        stiffness = stiffness,
        visibilityThreshold = 0.0001f,
    )

    /** M3's leading padding for a label (and optional icon). */
    fun leadingContentPadding(size: GlassButtonSize) =
        PaddingValues(start = size.leadingStartPadding, end = size.leadingEndPadding)

    /** How far the leading side reaches to blob into the trailing one, fully collapsed. See [GlassSplitButton]'s `collapse`. */
    val CollapseMergeRadius = 12.dp

    /** M3's trailing padding around its icon. */
    fun trailingContentPadding(size: GlassButtonSize) = PaddingValues(horizontal = size.trailingPadding)

    /** M3's chevron in its icon box, for [GlassSplitButton]'s trailing side. */
    fun chevron(size: GlassButtonSize): @Composable RowScope.(progress: () -> Float) -> Unit = { progress ->
        Box(Modifier.size(size.trailingIconSize), contentAlignment = Alignment.Center) {
            ChevronIcon(progress)
        }
    }

    /** M3's button label styles by size. */
    @Composable
    fun labelStyle(size: GlassButtonSize): TextStyle = with(MaterialTheme.typography) {
        when (size) {
            GlassButtonSize.ExtraSmall, GlassButtonSize.Small -> labelLarge
            GlassButtonSize.Medium -> titleMedium
            GlassButtonSize.Large -> headlineSmall
            GlassButtonSize.ExtraLarge -> headlineLarge
        }
    }

    /** M3's chevron: down, turning 180° to point up while checked. */
    val ChevronIcon: @Composable (progress: () -> Float) -> Unit = { progress ->
        Icon(
            Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            modifier = Modifier.graphicsLayer { rotationZ = 180f * progress() },
        )
    }

    private fun checked(container: Color, content: Color) =
        content.copy(alpha = CheckedStateLayerAlpha).compositeOver(container)

    // M3's four styles. Each checked trailing container is its container with
    // the content color laid over it.

    /**
     * The rest of the components' rule: one primary family, primaryContainer
     * pieces at rest and primary for the active one. Here the checked
     * trailing side deepens to primary, like the play button starting or the
     * FAB becoming the close button.
     */
    @Composable
    fun primaryColors() = with(MaterialTheme.colorScheme) {
        GlassSplitButtonColors(
            leadingContainerColor = primaryContainer,
            leadingContentColor = onPrimaryContainer,
            trailingContainerColor = primaryContainer,
            trailingContentColor = onPrimaryContainer,
            checkedTrailingContainerColor = primary,
            checkedTrailingContentColor = onPrimary,
        )
    }

    /** Elevated: a light surface with primary content. The closest to the frosted Google Photos look. */
    @Composable
    fun elevatedColors(
        containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor: Color = MaterialTheme.colorScheme.primary,
        checkedContainerColor: Color = checked(containerColor, contentColor),
        checkedContentColor: Color = contentColor,
    ) = GlassSplitButtonColors(containerColor, contentColor, containerColor, contentColor, checkedContainerColor, checkedContentColor)

    /** Filled: high emphasis, primary. */
    @Composable
    fun filledColors(
        containerColor: Color = MaterialTheme.colorScheme.primary,
        contentColor: Color = MaterialTheme.colorScheme.onPrimary,
        checkedContainerColor: Color = checked(containerColor, contentColor),
        checkedContentColor: Color = contentColor,
    ) = GlassSplitButtonColors(containerColor, contentColor, containerColor, contentColor, checkedContainerColor, checkedContentColor)

    /** Tonal: medium emphasis, secondary container. */
    @Composable
    fun tonalColors(
        containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
        checkedContainerColor: Color = checked(containerColor, contentColor),
        checkedContentColor: Color = contentColor,
    ) = GlassSplitButtonColors(containerColor, contentColor, containerColor, contentColor, checkedContainerColor, checkedContentColor)

    /** Outlined: clear glass with an outline. Pair with [outlinedBorder]. */
    @Composable
    fun outlinedColors(
        contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
        checkedContainerColor: Color = checked(Color.Transparent, contentColor),
        checkedContentColor: Color = contentColor,
    ) = GlassSplitButtonColors(Color.Transparent, contentColor, Color.Transparent, contentColor, checkedContainerColor, checkedContentColor)

    @Composable
    fun outlinedBorder() = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
}

/**
 * How presses trade space between pieces lined up along one axis, in px:
 * a pressed piece grows by its press, and each neighbor gives up its share of
 * that growth with the press's lagging shove. Until the shove catches up, the
 * growth eats into the gap between them. So the total never changes.
 *
 * [sizes] is each piece's change along the axis, and [gaps] each gap's (gap
 * k is between pieces k and k + 1).
 */
internal class PressTrade(val sizes: FloatArray, val gaps: FloatArray)

internal fun pressTrade(press: FloatArray, shove: FloatArray, growth: FloatArray): PressTrade {
    val n = press.size
    // Clamped: only presses take space. Shoves aren't: their dip below 0 on
    // release is the neighbors bouncing back past their resting size.
    val p = FloatArray(n) { press[it].coerceAtLeast(0f) }
    val share = FloatArray(n) { i ->
        val neighbors = (if (i > 0) 1 else 0) + (if (i < n - 1) 1 else 0)
        if (neighbors == 0) 0f else growth[i] / neighbors
    }
    val sizes = FloatArray(n) { i ->
        var s = p[i] * growth[i]
        if (i > 0) s -= shove[i - 1] * share[i - 1]
        if (i < n - 1) s -= shove[i + 1] * share[i + 1]
        s
    }
    val gaps = FloatArray((n - 1).coerceAtLeast(0)) { k ->
        -(p[k] - shove[k]) * share[k] - (p[k + 1] - shove[k + 1]) * share[k + 1]
    }
    return PressTrade(sizes, gaps)
}

/** The split button's springs, shared by its layout and its two sides. */
@Stable
internal class GlassSplitButtonState {
    /** 0 = unchecked, 1 = checked. Bouncy, so it overshoots past 1 checking. */
    val checked = Animatable(0f)

    val leadingPress = Animatable(0f)
    val leadingShove = Animatable(0f)
    val trailingPress = Animatable(0f)
    val trailingShove = Animatable(0f)

    /**
     * Each side's resting width, from the last layout: a press grows a side
     * by [PressShape.Scale] of it. Plain (not snapshot) state: it only
     * matters mid-press, when the press itself re-lays them out.
     */
    val restWidths = FloatArray(2)

    /** Piece 0 leading, piece 1 trailing. */
    fun trade() = pressTrade(
        press = floatArrayOf(leadingPress.value, trailingPress.value),
        shove = floatArrayOf(leadingShove.value, trailingShove.value),
        growth = FloatArray(2) { PressShape.growth(restWidths[it]) },
    )
}

/**
 * A liquid-glass M3 Expressive split button: a leading action and a trailing
 * toggle, two glass shapes a [gap] apart in one [GlassGroup], fully round on
 * the outside with small inner corners.
 *
 * - **Press** either side and it squishes into [PressShape]'s pressed corner
 *   for the size and scales up by [PressShape.Scale], taking the room from
 *   the other side on a softer, lagging spring. Both sides are the same
 *   height, so they grow equally tall. The growth runs ahead of the other
 *   side giving way, so it squeezes the seam, which opens back up as the
 *   other side catches up. The sides never merge.
 * - **Checked**, the trailing side's inner corners round off fully (a
 *   circle around M3's chevron, a pill around a label), its tint changes to
 *   the checked pair, and its content gets the progress to turn an icon.
 *
 * It's a permanent split, not a transition, so it moves calmly: M3's
 * standard springs and a reactor spring that doesn't bounce.
 *
 * The trailing side is a slot: M3's chevron by default, or a label that
 * carries the selected state (Google Photos' month pill), with an icon-only
 * leading side.
 *
 * Its size is the two sides' at rest; presses trade width between them, so
 * the total stays put.
 *
 * [collapse] folds it into its trailing side alone, as a [GlassIconButton]
 * of [GlassIconButtonWidth.Wide]: the leading side shrinks into the seam and
 * blobs into the trailing side as it goes, the gap closes, and the trailing
 * side rounds off and settles at the icon button's width. The trailing end
 * edge stays put. 0 is the split button, 1 the icon button; the trailing
 * content is the caller's to resize.
 */
@Composable
fun GlassScope.GlassSplitButton(
    onLeadingClick: () -> Unit,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    size: GlassButtonSize = GlassButtonSize.Medium,
    colors: GlassSplitButtonColors = GlassSplitButtonDefaults.primaryColors(),
    border: BorderStroke? = null,
    appearance: GlassAppearance = GlassSplitButtonDefaults.appearance(size),
    gap: Dp = GlassSplitButtonDefaults.Gap,
    tintAlpha: Float = GlassSplitButtonDefaults.TintAlpha,
    checkedStiffness: Float = Spring.StiffnessMediumLow,
    leadingContentPadding: PaddingValues = GlassSplitButtonDefaults.leadingContentPadding(size),
    trailingContentPadding: PaddingValues = GlassSplitButtonDefaults.trailingContentPadding(size),
    trailingContentDescription: String? = "More options",
    trailingStateDescription: (checked: Boolean) -> String = { if (it) "Expanded" else "Collapsed" },
    trailingContent: @Composable RowScope.(progress: () -> Float) -> Unit = GlassSplitButtonDefaults.chevron(size),
    collapse: () -> Float = { 0f },
    leadingContent: @Composable RowScope.() -> Unit,
) {
    val group = remember { GlassGroup(mergeRadius = 0.dp) }
    val state = remember { GlassSplitButtonState() }

    LaunchedEffect(checked) {
        state.checked.animateTo(if (checked) 1f else 0f, GlassSplitButtonDefaults.checkedSpec(checkedStiffness))
    }

    val gapPx = with(LocalDensity.current) { gap.toPx() }
    val full = size.height / 2
    val c = state.checked.value
    val cc = c.coerceIn(0f, 1f)
    val trailingTint = lerp(colors.trailingContainerColor, colors.checkedTrailingContainerColor, cc)
    val trailingContent = lerp(colors.trailingContentColor, colors.checkedTrailingContentColor, cc)
    // Unclamped: the bounce carries the corners a little past round and
    // back. The shader clamps radii to a stadium.
    val k = collapse().coerceIn(0f, 1f)
    val trailingInner = lerp(lerp(size.innerCorner, full, c), full, k)
    val collapsedWidthPx = with(LocalDensity.current) { size.iconButtonWidth(GlassIconButtonWidth.Wide).toPx() }

    Layout(
        modifier = modifier,
        content = {
            SplitSide(
                press = state.leadingPress,
                shove = state.leadingShove,
                widthDelta = { state.trade().sizes[0] },
                size = size,
                restCorners = GlassCorners(topStart = full, topEnd = size.innerCorner, bottomEnd = size.innerCorner, bottomStart = full),
                tint = colors.leadingContainerColor.withTint(tintAlpha),
                contentColor = colors.leadingContentColor,
                border = border,
                // Reaches for the trailing side as it shrinks away, so it
                // blobs into it instead of just vanishing beside it.
                mergeRadius = GlassSplitButtonDefaults.CollapseMergeRadius * k,
                group = group,
                appearance = appearance,
                onClick = onLeadingClick,
                enabled = k < 0.5f,
                glassScale = 1f - k,
                contentModifier = Modifier
                    .graphicsLayer {
                        alpha = (1f - k * 2f).coerceIn(0f, 1f)
                        scaleX = 1f - k
                        scaleY = 1f - k
                    }
                    .padding(leadingContentPadding),
                horizontalArrangement = Arrangement.spacedBy(size.iconLabelSpacing),
                content = leadingContent,
            )
            SplitSide(
                press = state.trailingPress,
                shove = state.trailingShove,
                widthDelta = { state.trade().sizes[1] },
                size = size,
                restCorners = GlassCorners(topStart = trailingInner, topEnd = full, bottomEnd = full, bottomStart = trailingInner),
                tint = trailingTint.withTint(tintAlpha),
                contentColor = trailingContent,
                border = border,
                mergeRadius = 0.dp,
                group = group,
                appearance = appearance,
                onClick = { onCheckedChange(!checked) },
                collapsedWidth = collapsedWidthPx,
                collapse = k,
                contentModifier = Modifier
                    .padding(trailingContentPadding)
                    .semantics {
                        trailingContentDescription?.let { contentDescription = it }
                        stateDescription = trailingStateDescription(checked)
                    },
                horizontalArrangement = Arrangement.spacedBy(size.iconLabelSpacing, Alignment.CenterHorizontally),
            ) {
                trailingContent { state.checked.value }
            }
        },
    ) { measurables, _ ->
        // The sides size themselves (content plus press delta), so a label
        // that animates its width carries the glass with it.
        val leading = measurables[0].measure(Constraints())
        val trailing = measurables[1].measure(Constraints())
        val trade = state.trade()
        val leadingRest = leading.width - trade.sizes[0]
        val trailingRest = trailing.width - trade.sizes[1]
        state.restWidths[0] = leadingRest
        state.restWidths[1] = trailingRest
        // Collapsing, the leading side's slot and the gap close up; the
        // leading side slides out past the start with its slot's end.
        val leadingSlot = leading.width * (1f - k)
        val gapSlot = gapPx * (1f - k)
        val restWidth = leadingRest * (1f - k) + gapSlot + trailingRest
        val height = size.height.toPx()
        val centerY = height / 2f
        layout(restWidth.roundToInt(), height.roundToInt()) {
            // About the row's center line. The leading start edge and the
            // trailing end edge stay put; presses move the seam.
            leading.placeRelative(round(leadingSlot - leading.width).toInt(), round(centerY - leading.height / 2f).toInt())
            val trailingX = leadingSlot + gapSlot + trade.gaps[0]
            trailing.placeRelative(round(trailingX).toInt(), round(centerY - trailing.height / 2f).toInt())
        }
    }
}

/** The glass tint for a container color: its own alpha (clear stays clear) scaled by [tintAlpha]. */
internal fun Color.withTint(tintAlpha: Float) = copy(alpha = alpha * tintAlpha)

/**
 * One side of the split button. Its glass hugs its content, which reports its
 * own width plus [widthDelta] (the press trade) and the size's height,
 * scaled up by its own press. So content that animates its width (a label
 * changing) carries the glass along.
 */
@Composable
internal fun GlassScope.SplitSide(
    press: Animatable<Float, *>,
    shove: Animatable<Float, *>,
    widthDelta: () -> Float,
    size: GlassButtonSize,
    restCorners: GlassCorners,
    tint: Color,
    contentColor: Color,
    border: BorderStroke?,
    mergeRadius: Dp,
    group: GlassGroup,
    appearance: GlassAppearance,
    onClick: () -> Unit,
    contentModifier: Modifier,
    horizontalArrangement: Arrangement.Horizontal,
    enabled: Boolean = true,
    glassScale: Float = 1f,
    collapsedWidth: Float = Float.NaN,
    collapse: Float = 0f,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressSpring(
        interactionSource = interactionSource,
        press = press,
        spatialSpec = GlassSplitButtonDefaults.MotionScheme.slowSpatialSpec(),
        shove = shove,
        shoveSpec = spring(GlassSplitButtonDefaults.ShoveDamping, GlassSplitButtonDefaults.ShoveStiffness),
    )
    val squish by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = GlassSplitButtonDefaults.MotionScheme.fastSpatialSpec(),
    )
    val corners = restCorners.lerpTo(GlassCorners(PressShape.corner(size.height)), squish)

    Box(
        modifier = Modifier
            .glass(
                corners = corners,
                tint = tint,
                group = group,
                scale = glassScale,
                appearance = appearance,
                mergeRadius = mergeRadius,
            )
            // After .glass, so the outline draws on the glass and follows its shape.
            .then(
                if (border != null) {
                    Modifier.border(
                        border,
                        RoundedCornerShape(
                            corners.topStart.coerceAtLeast(0.dp),
                            corners.topEnd.coerceAtLeast(0.dp),
                            corners.bottomEnd.coerceAtLeast(0.dp),
                            corners.bottomStart.coerceAtLeast(0.dp),
                        ),
                    )
                } else {
                    Modifier
                },
            )
            // No ripple: the squish, growth and seam fusing are the indication.
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalTextStyle provides GlassSplitButtonDefaults.labelStyle(size),
        ) {
            Row(
                modifier = Modifier
                    .layout { measurable, _ ->
                        val placeable = measurable.measure(Constraints())
                        var natural = placeable.width.toFloat().coerceAtLeast(1f)
                        if (!collapsedWidth.isNaN()) natural += (collapsedWidth - natural) * collapse
                        val w = (natural + widthDelta()).coerceAtLeast(0f)
                        val h = size.height.toPx() * PressShape.scale(press.value)
                        layout(w.roundToInt(), h.roundToInt()) {
                            // Centered, spilling past the glass when the
                            // other side's press squeezes it.
                            placeable.place(((w - placeable.width) / 2f).roundToInt(), ((h - placeable.height) / 2f).roundToInt())
                        }
                    }
                    .then(contentModifier),
                horizontalArrangement = horizontalArrangement,
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

internal fun GlassCorners.lerpTo(other: GlassCorners, t: Float) = GlassCorners(
    topStart = lerp(topStart, other.topStart, t),
    topEnd = lerp(topEnd, other.topEnd, t),
    bottomEnd = lerp(bottomEnd, other.bottomEnd, t),
    bottomStart = lerp(bottomStart, other.bottomStart, t),
)
