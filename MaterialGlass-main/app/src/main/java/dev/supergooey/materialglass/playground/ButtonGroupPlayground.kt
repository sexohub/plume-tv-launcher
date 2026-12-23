package dev.supergooey.materialglass.playground

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.supergooey.materialglass.components.GlassButtonGroup
import dev.supergooey.materialglass.components.GlassButtonGroupColors
import dev.supergooey.materialglass.components.GlassButtonGroupDefaults
import dev.supergooey.materialglass.components.GlassButtonSize

private val Labels = listOf("Day", "Week", "Month", "Year", "All")

private enum class Selection(val label: String) { Single("Single select"), Multi("Multi select") }

@Composable
fun ButtonGroupPlayground() {
    var size by remember { mutableStateOf(GlassButtonSize.Medium) }
    var count by remember { mutableIntStateOf(3) }
    var selection by remember { mutableStateOf(Selection.Single) }
    var role by remember { mutableStateOf(ColorRole.Primary) }
    var gap by remember { mutableStateOf(GlassButtonGroupDefaults.Gap) }
    var checkedSpeed by remember { mutableStateOf(Speed.MediumLow) }
    var checked by remember { mutableStateOf(setOf(0)) }

    ComponentPlayground(
        title = "Button group",
        hint = "Tap to select; press to squeeze the neighbors.",
        defaultAppearance = GlassButtonGroupDefaults.appearance(size),
        defaultTintAlpha = GlassButtonGroupDefaults.TintAlpha,
        controls = {
            ChipsControl("Size", GlassButtonSize.entries, size, { it.label }) { size = it }
            ChipsControl("Buttons", (2..Labels.size).toList(), count, { it.toString() }) { n ->
                count = n
                checked = checked.filter { it < n }.toSet().ifEmpty { setOf(0) }
            }
            ChipsControl("Selection", Selection.entries, selection, { it.label }) {
                selection = it
                if (it == Selection.Single) checked = setOf(checked.minOrNull() ?: 0)
            }
            RoleControl(role) { role = it }
            DpControl("Gap", gap, 0.dp..16.dp) { gap = it }
            SpeedControl("Checked spring", checkedSpeed) { checkedSpeed = it }
        },
    ) { tweaks ->
        val colors = role.colors()
        GlassButtonGroup(
            checked = List(count) { it in checked },
            onCheckedChange = { index, isChecked ->
                checked = when (selection) {
                    Selection.Single -> setOf(index)
                    Selection.Multi -> if (isChecked) checked + index else checked - index
                }
            },
            size = size,
            role = if (selection == Selection.Single) Role.RadioButton else Role.Checkbox,
            colors = GlassButtonGroupColors(
                containerColor = colors.container,
                contentColor = colors.onContainer,
                checkedContainerColor = colors.accent,
                checkedContentColor = colors.onAccent,
            ),
            appearance = tweaks.appearance,
            gap = gap,
            tintAlpha = tweaks.tintAlpha,
            checkedStiffness = checkedSpeed.stiffness,
        ) { index ->
            Text(Labels[index])
        }
    }
}
