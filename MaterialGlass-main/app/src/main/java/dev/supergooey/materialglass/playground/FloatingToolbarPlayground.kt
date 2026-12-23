package dev.supergooey.materialglass.playground

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.supergooey.materialglass.R
import dev.supergooey.materialglass.components.GlassFabSize
import dev.supergooey.materialglass.components.GlassFloatingToolbarDefaults
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.components.GlassToolbarItem

private val SampleDestinations = listOf(
    R.drawable.ic_home to "Home",
    R.drawable.ic_person to "Profile",
    R.drawable.ic_search to "Search",
    R.drawable.ic_chat to "Chat",
)

/**
 * Sample toolbar buttons: tapping one, or dragging across them, moves the
 * selection pill to it, Home starting selected. Tapping Home also calls
 * [onHomeClick] (the samples toggle the FAB with it), even when it's already
 * selected.
 */
@Composable
internal fun SampleToolbarButtons(
    onHomeClick: () -> Unit,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    var selected by remember { mutableIntStateOf(0) }
    SampleDestinations.forEachIndexed { index, (icon, label) ->
        GlassToolbarItem(
            selected = index == selected,
            onClick = {
                selected = index
                if (index == 0) onHomeClick()
            },
            selectedContainerColor = selectedContainerColor,
            selectedContentColor = selectedContentColor,
        ) {
            Icon(painter = painterResource(icon), contentDescription = label)
        }
    }
}

@Composable
fun FloatingToolbarPlayground() {
    var showFab by remember { mutableStateOf(true) }
    var recenter by remember { mutableStateOf(true) }
    var fabSize by remember { mutableStateOf(GlassFabSize.Baseline) }
    var role by remember { mutableStateOf(ColorRole.Primary) }
    var travelMerge by remember { mutableStateOf(GlassFloatingToolbarDefaults.TravelMergeRadius) }
    var speed by remember { mutableStateOf(Speed.VeryLow) }

    ComponentPlayground(
        title = "Floating toolbar",
        hint = "Tap Home to tuck the FAB in and out.",
        defaultAppearance = GlassFloatingToolbarDefaults.appearance(fabSize),
        defaultTintAlpha = GlassFloatingToolbarDefaults.TintAlpha,
        alignment = StageAlignment.Bottom,
        controls = {
            SwitchControl("FAB out", showFab) { showFab = it }
            SwitchControl("Recenters as the FAB moves", recenter) { recenter = it }
            ChipsControl("FAB size", GlassFabSize.entries, fabSize, { it.name }) { fabSize = it }
            RoleControl(role) { role = it }
            DpControl("Travel merge", travelMerge, 0.dp..120.dp) { travelMerge = it }
            SpeedControl("Expansion spring", speed) { speed = it }
        },
    ) { tweaks ->
        val colors = role.colors()
        GlassHorizontalFloatingToolbar(
            showFab = showFab,
            onFabClick = {},
            colors = GlassFloatingToolbarDefaults.colors(
                toolbarContainerColor = colors.container,
                toolbarContentColor = colors.onContainer,
                fabContainerColor = colors.accent,
                fabContentColor = colors.onAccent,
            ),
            fabSize = fabSize,
            appearance = tweaks.appearance,
            tintAlpha = tweaks.tintAlpha,
            travelMergeRadius = travelMerge,
            expansionStiffness = speed.stiffness,
            recenter = recenter,
        ) {
            SampleToolbarButtons(
                onHomeClick = { showFab = !showFab },
                selectedContainerColor = colors.accent,
                selectedContentColor = colors.onAccent,
            )
        }
    }
}
