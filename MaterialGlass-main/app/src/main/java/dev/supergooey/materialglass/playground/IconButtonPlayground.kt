package dev.supergooey.materialglass.playground

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.components.GlassSplitButtonDefaults
import dev.supergooey.materialglass.components.GlassButtonSize

private val SampleIcons = listOf(
    Icons.AutoMirrored.Rounded.ArrowBack to "Back",
    Icons.Rounded.FavoriteBorder to "Favorite",
    Icons.Rounded.MoreVert to "More options",
)

@Composable
fun IconButtonPlayground() {
    var size by remember { mutableStateOf(GlassButtonSize.Medium) }
    var width by remember { mutableStateOf(GlassIconButtonWidth.Default) }
    var role by remember { mutableStateOf(ColorRole.Primary) }

    ComponentPlayground(
        title = "Icon button",
        hint = "Press one; three in a row to compare.",
        defaultAppearance = GlassSplitButtonDefaults.appearance(size),
        defaultTintAlpha = GlassSplitButtonDefaults.TintAlpha,
        controls = {
            ChipsControl("Size", GlassButtonSize.entries, size, { it.label }) { size = it }
            ChipsControl("Width", GlassIconButtonWidth.entries, width, { it.name }) { width = it }
            RoleControl(role) { role = it }
        },
    ) { tweaks ->
        val colors = role.colors()
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SampleIcons.forEach { (icon, label) ->
                GlassIconButton(
                    onClick = {},
                    size = size,
                    width = width,
                    containerColor = colors.container,
                    contentColor = colors.onContainer,
                    tintAlpha = tweaks.tintAlpha,
                    appearance = tweaks.appearance,
                ) {
                    Icon(icon, contentDescription = label)
                }
            }
        }
    }
}
