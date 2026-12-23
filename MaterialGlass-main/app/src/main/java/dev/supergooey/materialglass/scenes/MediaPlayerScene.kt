package dev.supergooey.materialglass.scenes

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.components.GlassMediaControls
import dev.supergooey.materialglass.components.GlassMediaControlsDefaults
import dev.supergooey.materialglass.components.GlassSplitButtonDefaults
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.glass.GlassScope
import dev.supergooey.materialglass.ui.theme.SharedTheme
import dev.supergooey.materialglass.ui.theme.ThemeSettings
import dev.supergooey.materialglass.playground.SeedSelector

/** This scene's glass: sharper than the default. */
private val GlassBlur = 1.dp
private val SceneAppearance = GlassMediaControlsDefaults.Appearance.copy(blurRadius = GlassBlur)

private val ScreenMargin = 24.dp

/** The video's bottom corners round off into the controls below; its top runs under the status bar. */
private val VideoShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)

/** M3 Expressive slider's handle: a 4dp bar with a 6dp gap on each side. */
private val ThumbSize = DpSize(4.dp, 44.dp)
private val ThumbTrackGap = 6.dp

/**
 * A looping video, cropped (aspect ratio kept) into all of the screen but
 * the bottom controls' room, with the glass media controls centered on it and glass back and
 * overflow buttons along its top; the overflow switches light and dark.
 * Below it, a wavy seek bar with its times, and the theme's seed
 * swatches (the wallpaper's first). The video renders into a
 * TextureView, not a SurfaceView, so it draws into the GlassScope's
 * backdrop and the glass refracts it. A SurfaceView would sit in its own
 * window layer the glass can't see.
 */
@OptIn(UnstableApi::class)
@Composable
fun MediaPlayerScene() {
    val player = rememberLoopingVideoPlayer()
    val playPause = rememberPlayPauseButtonState(player)
    val playing = !playPause.showPlay

    // The player doesn't report its position as it plays, so read it every frame.
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(player) {
        while (true) {
            withFrameMillis { }
            positionMs = player.currentPosition
            durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        }
    }

    val dark = ThemeSettings.dark
    SharedTheme {
        GlassScope(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // The video takes whatever the bottom section leaves, from
                // the top edge: the header's glass refracts it too.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    // Cropped to its box: the TextureView draws its whole
                    // scaled frame otherwise, past the box's bottom.
                    ContentFrame(
                        player = player,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(VideoShape),
                        surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                        contentScale = ContentScale.Crop,
                    )
                    GlassMediaControls(
                        playing = playing,
                        onPlayingChange = { playPause.onClick() },
                        // No-ops for now, so pressing doesn't jump the video.
                        onReplay = {},
                        onForward = {},
                        appearance = SceneAppearance,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    TopBar(
                        dark = dark,
                        onDarkChange = { ThemeSettings.dark = it },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }

                // Just tall enough for the seek bar and the theme's seed
                // swatches, on the surface so the times read.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = ScreenMargin, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PlaybackProgress(
                        player = player,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        playing = playing,
                    )
                    SeedSelector(seed = ThemeSettings.seed, dark = dark, onSeedChange = { ThemeSettings.seed = it })
                }
            }
        }
    }
}

/**
 * Two glass icon buttons, Small and wide: back at the start, overflow at the
 * end. The overflow just toggles dark mode.
 */
@Composable
private fun GlassScope.TopBar(
    dark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val size = GlassButtonSize.Small
    val appearance = GlassSplitButtonDefaults.appearance(size).copy(blurRadius = GlassBlur)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassIconButton(
            onClick = { backDispatcher?.onBackPressed() },
            size = size,
            width = GlassIconButtonWidth.Wide,
            appearance = appearance,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }
        GlassIconButton(
            onClick = { onDarkChange(!dark) },
            size = size,
            width = GlassIconButtonWidth.Wide,
            appearance = appearance,
        ) {
            Icon(
                Icons.Rounded.MoreVert,
                contentDescription = if (dark) "Switch to light theme" else "Switch to dark theme",
            )
        }
    }
}

/**
 * The wavy seek bar and the times under it. Dragging previews by seeking to
 * the nearest keyframe as the handle moves (quick on a streamed file), and
 * lands exactly where it's let go. The handle follows the finger, not the
 * player, until then.
 */
@OptIn(UnstableApi::class)
@Composable
private fun PlaybackProgress(
    player: ExoPlayer,
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val dragging by interaction.collectIsDraggedAsState()
    val pressing by interaction.collectIsPressedAsState()
    val scrubbing = dragging || pressing
    var scrub by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(scrubbing) {
        if (!scrubbing) {
            scrub?.let {
                player.setSeekParameters(SeekParameters.EXACT)
                player.seekTo((it * durationMs).toLong())
            }
            scrub = null
        }
    }

    val playerFraction = if (durationMs <= 0L) 0f else positionMs.toFloat() / durationMs
    val fraction = scrub ?: playerFraction
    Column(modifier) {
        WavySeekBar(
            fraction = fraction,
            onFractionChange = {
                scrub = it
                player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                player.seekTo((it * durationMs).toLong())
            },
            wavy = playing && !scrubbing,
            interactionSource = interaction,
        )
        TimeRow(positionMs = (fraction * durationMs).toLong(), durationMs = durationMs)
    }
}

/**
 * M3's slider with Expressive's bar handle, and the stock wavy progress
 * indicator as its track. The wave flattens while paused or scrubbing, and
 * the indicator animates that itself.
 *
 * The slider lays its track out between the thumb's centers at either end,
 * so the thumb's center is at `fraction * width`. The indicator's active
 * part ends a gap short of the thumb, and its track starts a gap past it.
 */
@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WavySeekBar(
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    wavy: Boolean,
    interactionSource: MutableInteractionSource,
) {
    val colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary)
    val halfGap = with(LocalDensity.current) { (ThumbSize.width / 2 + ThumbTrackGap).toPx() }
    // Material 3 1.5's custom thumb and track need a SliderState. It follows
    // playback; a drag reports through onValueChange and comes back as
    // [fraction].
    val state = remember { SliderState(value = fraction.coerceIn(0f, 1f)) }
    SideEffect { state.value = fraction.coerceIn(0f, 1f) }
    Slider(
        state = state,
        onValueChange = onFractionChange,
        interactionSource = interactionSource,
        colors = colors,
        thumb = {
            SliderDefaults.Thumb(
                interactionSource = interactionSource,
                colors = colors,
                thumbSize = ThumbSize,
            )
        },
        track = { state ->
            var widthPx by remember { mutableFloatStateOf(0f) }
            LinearWavyProgressIndicator(
                progress = {
                    if (widthPx == 0f) 0f
                    else ((state.value * widthPx - halfGap) / widthPx).coerceIn(0f, 1f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { widthPx = it.width.toFloat() },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.secondaryContainer,
                gapSize = ThumbSize.width + ThumbTrackGap * 2,
                amplitude = { if (wavy) 1f else 0f },
            )
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TimeRow(positionMs: Long, durationMs: Long) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val style = MaterialTheme.typography.labelLarge
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(formatTime(positionMs), style = style, color = color)
        Text("-" + formatTime(durationMs - positionMs), style = style, color = color)
    }
}

private fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
