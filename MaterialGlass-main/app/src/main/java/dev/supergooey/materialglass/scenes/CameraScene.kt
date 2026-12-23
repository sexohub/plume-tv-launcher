package dev.supergooey.materialglass.scenes

import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import dev.supergooey.materialglass.components.GlassButtonGroup
import dev.supergooey.materialglass.components.GlassButtonGroupDefaults
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassSplitButtonDefaults
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.glass.GlassScope
import dev.supergooey.materialglass.ui.theme.SharedTheme

/** The "lens": a portrait 1080p clip of flowers against the sky, from Mixkit's free stock library. */
private const val ViewfinderUrl = "https://assets.mixkit.co/videos/1186/1186-1080.mp4"

/**
 * The zoom stops, and how far each one scales the viewfinder. The clip is
 * only 1080 wide, so the scales stay modest: much past 3× and it goes soft.
 */
private val ZoomStops = listOf("0.5×" to 1f, "1×" to 1.35f, "2×" to 1.9f, "5×" to 2.8f)
private const val StartZoom = 1

private val ZoomSize = GlassButtonSize.Small

/** This scene's glass: sharp, so the viewfinder reads through it. */
private val ZoomAppearance = GlassButtonGroupDefaults.appearance(ZoomSize).copy(blurRadius = 1.dp)

private val Modes = listOf("Video", "Photo", "Portrait")
private const val SelectedMode = 1

private val LabelShadow = Shadow(color = Color.Black.copy(alpha = 0.6f), blurRadius = 8f)

private val ShutterSize = GlassButtonSize.Large
private val ShutterAppearance = GlassSplitButtonDefaults.appearance(ShutterSize).copy(blurRadius = 1.dp)

/**
 * A camera's viewfinder: a looping video fills the screen as the live view,
 * with a glass zoom button group over it, above the mode labels and a
 * glass shutter in tertiary. Picking a zoom stop scales the viewfinder on the same spatial
 * spring the group's selection rides, so the image under the glass moves
 * as the selection does.
 *
 * The video renders into a TextureView so it draws into the GlassScope's
 * backdrop and the glass refracts it.
 */
@OptIn(UnstableApi::class)
@Composable
fun CameraScene() {
    val player = rememberLoopingVideoPlayer(ViewfinderUrl)
    var zoom by remember { mutableIntStateOf(StartZoom) }
    val scale by animateFloatAsState(
        targetValue = ZoomStops[zoom].second,
        animationSpec = GlassSplitButtonDefaults.MotionScheme.slowSpatialSpec(),
        label = "Zoom",
    )
    SharedTheme {
        GlassScope(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds(),
                ) {
                    ContentFrame(
                        player = player,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            },
                        surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                        contentScale = ContentScale.Crop,
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    GlassButtonGroup(
                        checked = ZoomStops.indices.map { it == zoom },
                        onCheckedChange = { index, _ -> zoom = index },
                        size = ZoomSize,
                        role = Role.RadioButton,
                        appearance = ZoomAppearance,
                    ) { index ->
                        Text(ZoomStops[index].first, textAlign = TextAlign.Center)
                    }
                    ModeLabels()
                    Shutter()
                }
            }
        }
    }
}

/** The camera modes, Photo picked. Just labels for now. */
@Composable
private fun ModeLabels() {
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Modes.forEachIndexed { index, mode ->
            val selected = index == SelectedMode
            Text(
                text = mode,
                // A soft shadow keeps them legible over a bright frame.
                style = MaterialTheme.typography.labelLarge.copy(shadow = LabelShadow),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.7f),
            )
        }
    }
}

/**
 * A Large glass circle in tertiary, pressing like every glass piece. Takes
 * no pictures.
 */
@Composable
private fun GlassScope.Shutter() {
    GlassIconButton(
        onClick = {},
        size = ShutterSize,
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        appearance = ShutterAppearance,
    ) {}
}
