package dev.supergooey.materialglass.scenes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/** A 1080p clip of sunlit branches from Mixkit's free stock video library. */
internal const val StockVideoUrl = "https://assets.mixkit.co/videos/1173/1173-1080.mp4"

/**
 * A player looping [url] from the start, playing as soon as it can, and
 * released when it leaves the composition. Draw it with a TextureView
 * ContentFrame so the glass can refract it.
 */
@Composable
internal fun rememberLoopingVideoPlayer(url: String = StockVideoUrl): ExoPlayer {
    val context = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    return player
}
