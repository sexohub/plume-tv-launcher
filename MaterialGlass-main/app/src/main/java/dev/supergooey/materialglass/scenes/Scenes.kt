package dev.supergooey.materialglass.scenes

import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallToAction
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SmartButton
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import dev.supergooey.materialglass.R
import dev.supergooey.materialglass.playground.ButtonGroupPlayground
import dev.supergooey.materialglass.playground.FabMenuPlayground
import dev.supergooey.materialglass.playground.FloatingToolbarPlayground
import dev.supergooey.materialglass.playground.IconButtonPlayground
import dev.supergooey.materialglass.playground.MediaControlsPlayground
import dev.supergooey.materialglass.playground.RadialMenuPlayground
import dev.supergooey.materialglass.playground.SplitButtonPlayground

/** A prototype: a whole screen built from the glass components, in an app's clothes. */
enum class Prototype(
    val title: String,
    val description: String,
    @DrawableRes val art: Int,
    val content: @Composable () -> Unit,
) {
    Pinboard(
        title = "Pinboard",
        description = "Glass toolbar; long-press a pin for the radial menu.",
        art = R.drawable.luffy,
        content = { PinboardScene() },
    ),
    Photos(
        title = "Photos",
        description = "Photo grid; the glass FAB menu swaps palette styles.",
        art = R.drawable.album_golden,
        content = { PhotosScene() },
    ),
    MediaPlayer(
        title = "Media Player",
        description = "Glass media controls over a looping video, with a wavy seek bar.",
        art = R.drawable.album_petunia,
        content = { MediaPlayerScene() },
    ),
    Camera(
        title = "Camera",
        description = "A viewfinder zoomed with a glass button group.",
        art = R.drawable.album_peaks,
        content = { CameraScene() },
    ),
}

/** A component page: one glass component, or all of them, with tweaks. */
enum class ComponentPage(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val content: @Composable () -> Unit,
) {
    Lineup(
        title = "All components",
        description = "Every component on one toggle, side by side.",
        icon = Icons.Rounded.Dashboard,
        content = { ComponentLineupScene() },
    ),
    SplitButton(
        title = "Split button",
        description = "Icon and label, in every size and style.",
        icon = Icons.Rounded.SmartButton,
        content = { SplitButtonPlayground() },
    ),
    ButtonGroup(
        title = "Button group",
        description = "Connected toggles, single or multi select.",
        icon = Icons.Rounded.ViewWeek,
        content = { ButtonGroupPlayground() },
    ),
    IconButton(
        title = "Icon button",
        description = "Sizes and widths.",
        icon = Icons.Rounded.TouchApp,
        content = { IconButtonPlayground() },
    ),
    FabMenu(
        title = "FAB menu",
        description = "Items bead out of the FAB.",
        icon = Icons.Rounded.Add,
        content = { FabMenuPlayground() },
    ),
    FloatingToolbar(
        title = "Floating toolbar",
        description = "A pill that tucks its FAB in and out.",
        icon = Icons.Rounded.CallToAction,
        content = { FloatingToolbarPlayground() },
    ),
    MediaControls(
        title = "Media controls",
        description = "Play shoots out replay and forward.",
        icon = Icons.Rounded.PlayArrow,
        content = { MediaControlsPlayground() },
    ),
    RadialMenu(
        title = "Radial menu",
        description = "Long-press menu that fans out under the finger.",
        icon = Icons.Rounded.DonutLarge,
        content = { RadialMenuPlayground() },
    ),
}

/**
 * The prototype or component page with this enum name. The landing screen
 * opens them by name, and so does `adb shell am start ... --es scene <name>`.
 */
fun sceneContent(name: String): (@Composable () -> Unit)? =
    Prototype.entries.firstOrNull { it.name == name }?.content
        ?: ComponentPage.entries.firstOrNull { it.name == name }?.content
