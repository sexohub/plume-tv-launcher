package dev.supergooey.materialglass.playground

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.supergooey.materialglass.components.GlassSplitButton
import dev.supergooey.materialglass.components.GlassSplitButtonColors
import dev.supergooey.materialglass.components.GlassSplitButtonDefaults
import dev.supergooey.materialglass.components.GlassButtonSize

private enum class SplitContent(val label: String) { Label("Icon + label"), Icon("Icon") }

/** M3's button color styles, from [GlassSplitButtonDefaults]. */
private enum class SplitStyle { Primary, Tonal, Filled, Elevated, Outlined }

@Composable
private fun SplitStyle.colors(): GlassSplitButtonColors = when (this) {
    SplitStyle.Primary -> GlassSplitButtonDefaults.primaryColors()
    SplitStyle.Tonal -> GlassSplitButtonDefaults.tonalColors()
    SplitStyle.Filled -> GlassSplitButtonDefaults.filledColors()
    SplitStyle.Elevated -> GlassSplitButtonDefaults.elevatedColors()
    SplitStyle.Outlined -> GlassSplitButtonDefaults.outlinedColors()
}

private val SizeLabels = mapOf(
    GlassButtonSize.ExtraSmall to "XS",
    GlassButtonSize.Small to "S",
    GlassButtonSize.Medium to "M",
    GlassButtonSize.Large to "L",
    GlassButtonSize.ExtraLarge to "XL",
)

internal val GlassButtonSize.label: String get() = SizeLabels.getValue(this)

@Composable
fun SplitButtonPlayground() {
    var content by remember { mutableStateOf(SplitContent.Label) }
    var size by remember { mutableStateOf(GlassButtonSize.Medium) }
    var style by remember { mutableStateOf(SplitStyle.Primary) }
    var gap by remember { mutableStateOf(GlassSplitButtonDefaults.Gap) }
    var checkedSpeed by remember { mutableStateOf(Speed.MediumLow) }
    var checked by remember { mutableStateOf(false) }

    ComponentPlayground(
        title = "Split button",
        hint = "Press either side; the trailing side toggles.",
        defaultAppearance = GlassSplitButtonDefaults.appearance(size),
        defaultTintAlpha = GlassSplitButtonDefaults.TintAlpha,
        controls = {
            ChipsControl("Content", SplitContent.entries, content, { it.label }) { content = it }
            ChipsControl("Size", GlassButtonSize.entries, size, { it.label }) { size = it }
            ChipsControl("Style", SplitStyle.entries, style, { it.name }) { style = it }
            DpControl("Gap", gap, 0.dp..16.dp) { gap = it }
            SpeedControl("Checked spring", checkedSpeed) { checkedSpeed = it }
        },
    ) { tweaks ->
        GlassSplitButton(
            onLeadingClick = {},
            checked = checked,
            onCheckedChange = { checked = it },
            size = size,
            colors = style.colors(),
            border = if (style == SplitStyle.Outlined) GlassSplitButtonDefaults.outlinedBorder() else null,
            appearance = tweaks.appearance,
            gap = gap,
            tintAlpha = tweaks.tintAlpha,
            checkedStiffness = checkedSpeed.stiffness,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Send,
                contentDescription = if (content == SplitContent.Icon) "Send" else null,
                modifier = Modifier.size(size.leadingIconSize),
            )
            if (content == SplitContent.Label) Text("Send")
        }
    }
}
