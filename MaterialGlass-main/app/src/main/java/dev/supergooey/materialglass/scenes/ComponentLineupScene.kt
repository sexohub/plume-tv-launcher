package dev.supergooey.materialglass.scenes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.supergooey.materialglass.components.GlassButtonGroup
import dev.supergooey.materialglass.components.GlassFabMenu
import dev.supergooey.materialglass.components.GlassFabMenuItem
import dev.supergooey.materialglass.components.GlassFabSize
import dev.supergooey.materialglass.components.GlassFloatingToolbarDefaults
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.components.GlassMediaControls
import dev.supergooey.materialglass.components.GlassMediaControlsDefaults
import dev.supergooey.materialglass.components.GlassSplitButton
import dev.supergooey.materialglass.components.GlassSplitButtonDefaults
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.glass.GlassScope
import dev.supergooey.materialglass.ui.theme.SharedTheme
import dev.supergooey.materialglass.ui.theme.ThemeSettings
import dev.supergooey.materialglass.playground.SampleToolbarButtons

private val GroupLabels = listOf("Day", "Week", "Month")

private val ControlsSpacing = 32.dp

/** From the status bar to the split button. */
private val TopGap = 48.dp

/** From the bottom of the group to the nav bar. */
private val BottomGap = 64.dp

/**
 * The glass FAB menu, media controls and floating toolbar stacked near the
 * bottom of a themed dot grid, driven by one state so they animate together:
 * the play button, the toolbar's Home button and the menu's FAB all toggle
 * it. Side buttons out of the play button, FAB out of the pill, items out of
 * the FAB, for comparing all three side by side, with the split button and
 * button group up top.
 */
@Composable
fun ComponentLineupScene() {
    var out by remember { mutableStateOf(false) }
    val navBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var contentSize by remember { mutableStateOf(IntSize.Zero) }

    SharedTheme {
        GlassScope(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .onSizeChanged { contentSize = it },
            ) {
                DotGrid()

                // Up top. Its trailing side toggles the shared state:
                // a circle while everything else is out.
                GlassSplitButton(
                    onLeadingClick = {},
                    checked = out,
                    onCheckedChange = { out = it },
                    // Same family as the others: checked deepens to primary,
                    // like the play button and the FAB menu's close button.
                    colors = GlassSplitButtonDefaults.primaryColors(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = statusBarHeight + TopGap),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                    Text("Send")
                }

                // Under it, the button group in the split button's
                // look, single-select.
                var selected by remember { mutableIntStateOf(0) }
                GlassButtonGroup(
                    checked = GroupLabels.indices.map { it == selected },
                    onCheckedChange = { index, _ -> selected = index },
                    role = Role.RadioButton,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = statusBarHeight + TopGap + GlassButtonSize.Medium.height + ControlsSpacing),
                ) { index ->
                    Text(GroupLabels[index])
                }

                // The resting group, FAB over media controls over
                // toolbar, bottom-aligned with a roomy gap above the nav
                // bar. The FAB's small, to compare with the toolbar's.
                val fabSize = GlassFabSize.Baseline
                val controlsBottom = navBarHeight + BottomGap

                // Above the media controls, its FAB centered over them:
                // end-aligned (its items hang off the FAB's trailing
                // edge), with whatever end margin centers the FAB. The
                // items open up into empty space instead of over the others.
                val fabEndMargin = with(LocalDensity.current) {
                    ((contentSize.width.toDp() - fabSize.containerSize) / 2).coerceAtLeast(0.dp)
                }
                GlassFabMenu(
                    expanded = out,
                    fabSize = fabSize,
                    onExpandedChange = { out = it },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = fabEndMargin,
                            bottom = controlsBottom + GlassFloatingToolbarDefaults.ContainerHeight +
                                ControlsSpacing + GlassMediaControlsDefaults.Height + ControlsSpacing,
                        ),
                ) {
                    // Nearest the FAB first. Theme color cycles the seed
                    // swatches and keeps the menu open, so you can flip
                    // through palettes under the glass.
                    GlassFabMenuItem(
                        onClick = {},
                        icon = { Icon(Icons.Filled.Radio, contentDescription = null) },
                        text = { Text("New station") },
                    )
                    GlassFabMenuItem(
                        onClick = ThemeSettings::nextSeed,
                        icon = { Icon(Icons.Filled.Palette, contentDescription = null) },
                        text = { Text("Theme color") },
                    )
                    GlassFabMenuItem(
                        onClick = {},
                        icon = { Icon(Icons.Filled.MusicNote, contentDescription = null) },
                        text = { Text("New playlist") },
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = controlsBottom),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(ControlsSpacing),
                ) {
                    GlassMediaControls(
                        playing = out,
                        onPlayingChange = { out = it },
                        onReplay = {},
                        onForward = {},
                    )
                    GlassHorizontalFloatingToolbar(
                        showFab = out,
                        onFabClick = {},
                    ) {
                        SampleToolbarButtons(onHomeClick = { out = !out })
                    }
                }
            }
        }
    }
}
