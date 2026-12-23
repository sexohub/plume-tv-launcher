package dev.supergooey.materialglass.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.supergooey.materialglass.glass.GlassAppearance
import dev.supergooey.materialglass.glass.sizedFor
import dev.supergooey.materialglass.glass.GlassCorners
import dev.supergooey.materialglass.glass.GlassGroup
import dev.supergooey.materialglass.glass.GlassScope
import kotlin.math.roundToInt

object GlassMediaControlsDefaults {
    // Fixed size, 272dp wide in all: 64 + 8 + 128 + 8 + 64.
    val Height = 96.dp
    val SideWidth = 64.dp
    val PlayWidth = 128.dp
    val Spacing = 8.dp

    // Play button: a pill while paused, a rounded rect while playing.
    val PausedCorner = Height / 2
    val PlayingCorner = 24.dp

    // Side buttons: tall pills at rest.
    val SideCorner = Height / 2

    val SideIconSize = 32.dp
    val PlayIconSize = 40.dp

    /**
     * Drives a pressed button's neighbors. Softer than the pressed button's
     * own spring, so they lag it: the growing button squeezes the gap (and
     * blobs into them) before they're shoved clear. Bouncy, so they overshoot
     * a little when shoved, and again when they come back on release.
     */
    val ShoveStiffness = 60f
    const val ShoveDamping = 0.45f

    /**
     * How far the group reaches to blob while the side buttons travel, at the
     * midpoint of the trip. Like the toolbar's FAB, they bridge to the play
     * button on the way in and pinch off on the way out.
     */
    val TravelMergeRadius = 60.dp

    /**
     * The fraction of the collapse spent sliding before the side buttons
     * start shrinking, so they're still full-size when they blob into the
     * play button. Same as the toolbar's FAB.
     */
    const val ShrinkDelay = 0.35f

    /**
     * The fraction of the collapse over which the side icons fade out: gone
     * before the containers start blobbing into the play button. Expanding,
     * they fade in only once the containers have pinched off.
     */
    const val IconFadeEnd = 0.2f

    /** How strongly the container colors tint the glass, as in the floating toolbar. */
    const val TintAlpha = 0.75f

    /** The GlassScope default, its bevel and extrusion sized for the buttons' [Height]: 20dp and 6dp, as tuned. */
    val Appearance = GlassAppearance().sizedFor(Height)


    /**
     * The FAB menu's primary set: primaryContainer side buttons, and a play
     * button that's primaryContainer while paused and deepens to primary
     * while playing, like the FAB turning into the close button.
     */
    @Composable
    fun colors(
        sideContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
        sideContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
        pausedContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
        pausedContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
        playingContainerColor: Color = MaterialTheme.colorScheme.primary,
        playingContentColor: Color = MaterialTheme.colorScheme.onPrimary,
    ) = GlassMediaControlsColors(
        sideContainerColor,
        sideContentColor,
        pausedContainerColor,
        pausedContentColor,
        playingContainerColor,
        playingContentColor,
    )
}

/** Container colors tint the glass; content colors go to the icons on top. */
@Immutable
data class GlassMediaControlsColors(
    val sideContainerColor: Color,
    val sideContentColor: Color,
    val pausedContainerColor: Color,
    val pausedContentColor: Color,
    val playingContainerColor: Color,
    val playingContentColor: Color,
)

/**
 * Glass media controls: a large play/pause button between replay-10 and
 * forward-10, all in one [GlassGroup] so they blob together.
 *
 * While paused, only the play button shows: a lightly tinted pill, with the side
 * buttons tucked behind it. Playing tints it and shoots the side buttons out;
 * pausing slides them back in, where they blob into the play button and
 * shrink away, like the glass floating toolbar's FAB. The whole thing changes
 * width as they travel, so a centered parent keeps it centered.
 *
 * Presses trade space between the buttons. Every pressed button presses as
 * [PressShape] says: into the small-cornered rect for its height, scaled up
 * uniformly. Neighbors only get narrower and pushed. The pressed button grows ahead of its
 * neighbors giving way, so it squeezes the gap, then shoves them clear: held,
 * the gaps are back to [GlassMediaControlsDefaults.Spacing]. Presses never
 * merge the buttons; only traveling does.
 * - A pressed side button takes its room from the play button.
 * - A pressed play button squeezes both side buttons (or, with them tucked
 *   away, just grows).
 */
@Composable
fun GlassScope.GlassMediaControls(
    playing: Boolean,
    onPlayingChange: (Boolean) -> Unit,
    onReplay: () -> Unit,
    onForward: () -> Unit,
    modifier: Modifier = Modifier,
    colors: GlassMediaControlsColors = GlassMediaControlsDefaults.colors(),
    appearance: GlassAppearance = GlassMediaControlsDefaults.Appearance,
    travelMergeRadius: Dp = GlassMediaControlsDefaults.TravelMergeRadius,
    tintAlpha: Float = GlassMediaControlsDefaults.TintAlpha,
    expansionStiffness: Float = Spring.StiffnessVeryLow,
) {
    val spatialSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val sidePressGrowth = PressShape.growth(GlassMediaControlsDefaults.SideWidth)
    val playPressGrowth = PressShape.growth(GlassMediaControlsDefaults.PlayWidth)
    val pressedCorner = PressShape.corner(GlassMediaControlsDefaults.Height)
    val group = remember { GlassGroup(mergeRadius = 0.dp) }
    // 0 = at rest, 1 = fully pressed. Read only during measure, so a press
    // re-lays out the row without recomposing it.
    val replayPress = remember { Animatable(0f) }
    val playPress = remember { Animatable(0f) }
    val forwardPress = remember { Animatable(0f) }
    // The same presses on a softer spring: how far each one has shoved its
    // neighbors so far. The gap a press squeezes is (press - shove) * growth.
    val replayShove = remember { Animatable(0f) }
    val playShove = remember { Animatable(0f) }
    val forwardShove = remember { Animatable(0f) }
    val shoveSpec = spring<Float>(
        dampingRatio = GlassMediaControlsDefaults.ShoveDamping,
        stiffness = GlassMediaControlsDefaults.ShoveStiffness,
    )

    // 0 = side buttons tucked behind play, 1 = out. Out, a bouncy spring
    // shoots them past their spots and they settle back; in, an unbouncy one
    // merges them into the play button smoothly.
    val expansion by animateFloatAsState(
        targetValue = if (playing) 1f else 0f,
        animationSpec = spring(
            dampingRatio = if (playing) {
                Spring.DampingRatioLowBouncy
            } else {
                Spring.DampingRatioNoBouncy
            },
            stiffness = expansionStiffness,
            visibilityThreshold = 0.0001f,
        ),
    )
    val collapse = 1f - expansion
    val shrink = ((collapse - GlassMediaControlsDefaults.ShrinkDelay) /
        (1f - GlassMediaControlsDefaults.ShrinkDelay)).coerceIn(0f, 1f)
    val sideIconAlpha = (1f - collapse / GlassMediaControlsDefaults.IconFadeEnd).coerceIn(0f, 1f)
    // Swells mid-trip only, so the buttons blob while traveling but sit
    // crisp (merging only under a press) once out.
    val travel = (4f * expansion * collapse).coerceIn(0f, 1f)
    SideEffect { group.mergeRadius = travelMergeRadius * travel }

    val sideTint = colors.sideContainerColor.copy(alpha = tintAlpha)
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val playTint by animateColorAsState(
        targetValue = if (playing) {
            colors.playingContainerColor.copy(alpha = tintAlpha)
        } else {
            colors.pausedContainerColor.copy(alpha = tintAlpha)
        },
        animationSpec = effectsSpec,
    )
    val playIconColor by animateColorAsState(
        targetValue = if (playing) colors.playingContentColor else colors.pausedContentColor,
        animationSpec = effectsSpec,
    )

    Layout(
        modifier = modifier,
        content = {
            MediaButton(
                press = replayPress,
                shove = replayShove,
                spatialSpec = spatialSpec,
                shoveSpec = shoveSpec,
                restCorner = GlassMediaControlsDefaults.SideCorner,
                pressedCorner = pressedCorner,
                enabled = playing,
                scale = 1f - shrink,
                contentAlpha = sideIconAlpha,
                tint = sideTint,
                group = group,
                appearance = appearance,
                onClick = onReplay,
            ) {
                MediaIcon(Icons.Filled.Replay10, "Replay 10 seconds", GlassMediaControlsDefaults.SideIconSize, colors.sideContentColor)
            }
            MediaButton(
                press = playPress,
                shove = playShove,
                spatialSpec = spatialSpec,
                shoveSpec = shoveSpec,
                restCorner = if (playing) {
                    GlassMediaControlsDefaults.PlayingCorner
                } else {
                    GlassMediaControlsDefaults.PausedCorner
                },
                pressedCorner = pressedCorner,
                tint = playTint,
                group = group,
                appearance = appearance,
                onClick = { onPlayingChange(!playing) },
            ) {
                Crossfade(playing, animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()) { isPlaying ->
                    MediaIcon(
                        icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        size = GlassMediaControlsDefaults.PlayIconSize,
                        tint = playIconColor,
                    )
                }
            }
            MediaButton(
                press = forwardPress,
                shove = forwardShove,
                spatialSpec = spatialSpec,
                shoveSpec = shoveSpec,
                restCorner = GlassMediaControlsDefaults.SideCorner,
                pressedCorner = pressedCorner,
                enabled = playing,
                scale = 1f - shrink,
                contentAlpha = sideIconAlpha,
                tint = sideTint,
                group = group,
                appearance = appearance,
                onClick = onForward,
            ) {
                MediaIcon(Icons.Filled.Forward10, "Forward 10 seconds", GlassMediaControlsDefaults.SideIconSize, colors.sideContentColor)
            }
        },
    ) { measurables, constraints ->
        val height = GlassMediaControlsDefaults.Height.roundToPx()
        val spacing = GlassMediaControlsDefaults.Spacing.roundToPx()
        val side = GlassMediaControlsDefaults.SideWidth.toPx()
        val growth = sidePressGrowth.toPx()
        val playGrowth = playPressGrowth.toPx()

        // Springs can undershoot below 0; only let presses take space. A
        // pressed button grows with its press; its neighbors give up the room
        // with its (lagging) shove. Until the shove catches up, the growth
        // eats into the gaps instead, so the total width never changes.
        val r = replayPress.value.coerceAtLeast(0f)
        val p = playPress.value.coerceAtLeast(0f)
        val f = forwardPress.value.coerceAtLeast(0f)
        // Shoves aren't clamped: their overshoot below 0 on release is the
        // neighbors bouncing back past their resting size.
        val rs = replayShove.value
        val ps = playShove.value
        val fs = forwardShove.value
        val playBase = GlassMediaControlsDefaults.PlayWidth.toPx()
        val replayWidth = (side + r * growth - ps * playGrowth / 2f).roundToInt()
        val forwardWidth = (side + f * growth - ps * playGrowth / 2f).roundToInt()
        val playWidth = (playBase + p * playGrowth - (rs + fs) * growth)
            .roundToInt().coerceAtLeast(0)
        // Each gap shrinks by however far its neighbors' growth is ahead of
        // their shove. Negative overlaps the shapes, and the merge blobs them.
        val leftGap = spacing - ((r - rs) * growth + (p - ps) * playGrowth / 2f).roundToInt()
        val rightGap = spacing - ((f - fs) * growth + (p - ps) * playGrowth / 2f).roundToInt()

        val widths = intArrayOf(replayWidth, playWidth, forwardWidth)
        // Uniform scaling for the pressed button only: taller by the same
        // factor its own press widens it, about the row's center line. A
        // squeezed neighbor just gets narrower (and pushed), never shorter.
        val ownScale = floatArrayOf(PressShape.scale(r), PressShape.scale(p), PressShape.scale(f))
        val tops = IntArray(3)
        val (replay, play, forward) = measurables.mapIndexed { i, measurable ->
            val h = height * ownScale[i]
            tops[i] = ((height - h) / 2f).roundToInt()
            val bottom = ((height + h) / 2f).roundToInt()
            measurable.measure(
                constraints.copy(
                    minWidth = widths[i],
                    maxWidth = widths[i],
                    minHeight = (bottom - tops[i]).coerceAtLeast(0),
                    maxHeight = (bottom - tops[i]).coerceAtLeast(0),
                )
            )
        }

        // Out (e = 1): replay, gap, play, gap, forward. Tucked (e = 0): each
        // side button just inside the play button's matching edge. The
        // bounce can carry e past 1, flinging them a little further out.
        val e = expansion.coerceAtLeast(0f)
        val playX = (e * (replay.width + leftGap)).roundToInt()
        val forwardX = playX + play.width - forward.width +
            (e * (forward.width + rightGap)).roundToInt()
        val width = maxOf(playX + play.width, forwardX + forward.width)
        layout(width, height) {
            replay.placeRelative(0, tops[0])
            forward.placeRelative(forwardX, tops[2])
            // Placed last so it's on top for touches while the others are
            // tucked behind it.
            play.placeRelative(playX, tops[1])
        }
    }
}

@Composable
private fun GlassScope.MediaButton(
    press: Animatable<Float, *>,
    shove: Animatable<Float, *>,
    spatialSpec: AnimationSpec<Float>,
    shoveSpec: AnimationSpec<Float>,
    restCorner: Dp,
    pressedCorner: Dp,
    tint: Color,
    group: GlassGroup,
    appearance: GlassAppearance,
    onClick: () -> Unit,
    enabled: Boolean = true,
    scale: Float = 1f,
    contentAlpha: Float = 1f,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressSpring(interactionSource, press, spatialSpec, shove, shoveSpec)

    // The spring can overshoot below 0; the shader clamps each radius.
    val corner by animateDpAsState(
        targetValue = if (pressed) pressedCorner else restCorner,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    )

    Box(
        modifier = Modifier
            .glass(
                corners = GlassCorners(corner),
                tint = tint,
                group = group,
                scale = scale,
                appearance = appearance,
            )
            // After .glass, so it fades the content drawn on the glass.
            .graphicsLayer { alpha = contentAlpha }
            // No ripple: the shape morph, resize and blobbing are the indication.
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun MediaIcon(
    icon: ImageVector,
    contentDescription: String,
    size: Dp,
    tint: Color,
) {
    Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(size), tint = tint)
}
