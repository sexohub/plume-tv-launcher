package dev.supergooey.materialglass.playground

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import dev.supergooey.materialglass.components.GlassMediaControls
import dev.supergooey.materialglass.components.GlassMediaControlsDefaults

@Composable
fun MediaControlsPlayground() {
    var role by remember { mutableStateOf(ColorRole.Primary) }
    var travelMerge by remember { mutableStateOf(GlassMediaControlsDefaults.TravelMergeRadius) }
    var speed by remember { mutableStateOf(Speed.VeryLow) }
    var playing by remember { mutableStateOf(false) }

    ComponentPlayground(
        title = "Media controls",
        hint = "Play to shoot the side buttons out.",
        defaultAppearance = GlassMediaControlsDefaults.Appearance,
        defaultTintAlpha = GlassMediaControlsDefaults.TintAlpha,
        controls = {
            RoleControl(role) { role = it }
            DpControl("Travel merge", travelMerge, 0.dp..120.dp) { travelMerge = it }
            SpeedControl("Expansion spring", speed) { speed = it }
        },
    ) { tweaks ->
        val colors = role.colors()
        GlassMediaControls(
            playing = playing,
            onPlayingChange = { playing = it },
            onReplay = {},
            onForward = {},
            colors = GlassMediaControlsDefaults.colors(
                sideContainerColor = colors.container,
                sideContentColor = colors.onContainer,
                pausedContainerColor = colors.container,
                pausedContentColor = colors.onContainer,
                playingContainerColor = colors.accent,
                playingContentColor = colors.onAccent,
            ),
            appearance = tweaks.appearance,
            travelMergeRadius = travelMerge,
            tintAlpha = tweaks.tintAlpha,
            expansionStiffness = speed.stiffness,
        )
    }
}
