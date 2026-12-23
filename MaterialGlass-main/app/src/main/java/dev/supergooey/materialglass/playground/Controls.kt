package dev.supergooey.materialglass.playground

import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.materialkolor.PaletteStyle
import dev.supergooey.materialglass.ui.theme.Seeds
import kotlin.math.roundToInt

// The tweaks sheet's controls, shared by every component page (and the
// seed swatches, which the media player shows too).

/** M3's default drag handle: 4dp tall with 22dp above and below. */
internal val DragHandleHeight = 48.dp

/** M3's named spring stiffnesses, for the springs' speed chips. */
internal enum class Speed(val label: String, val stiffness: Float) {
    VeryLow("Very low", Spring.StiffnessVeryLow),
    Low("Low", Spring.StiffnessLow),
    MediumLow("Medium low", Spring.StiffnessMediumLow),
    Medium("Medium", Spring.StiffnessMedium),
}

/** Which family of color roles a component takes its tint from. */
internal enum class ColorRole { Primary, Secondary, Tertiary }

/**
 * The components' color rule, for [role]: [container] tints the resting
 * glass with [onContainer] on it, and [accent] (with [onAccent]) marks the
 * active piece, like a checked button or an open FAB.
 */
internal class RoleColors(val container: Color, val onContainer: Color, val accent: Color, val onAccent: Color)

@Composable
internal fun ColorRole.colors(): RoleColors = with(MaterialTheme.colorScheme) {
    when (this@colors) {
        ColorRole.Primary -> RoleColors(primaryContainer, onPrimaryContainer, primary, onPrimary)
        ColorRole.Secondary -> RoleColors(secondaryContainer, onSecondaryContainer, secondary, onSecondary)
        ColorRole.Tertiary -> RoleColors(tertiaryContainer, onTertiaryContainer, tertiary, onTertiary)
    }
}

/**
 * Material's ways of building a scheme from one seed, calmest first. Tonal
 * spot is what Android runs on the wallpaper.
 */
internal val PaletteStyles = listOf(
    PaletteStyle.Monochrome,
    PaletteStyle.Neutral,
    PaletteStyle.TonalSpot,
    PaletteStyle.Content,
    PaletteStyle.Fidelity,
    PaletteStyle.Vibrant,
    PaletteStyle.Expressive,
    PaletteStyle.Rainbow,
    PaletteStyle.FruitSalad,
)

internal val PaletteStyle.label: String
    get() = when (this) {
        PaletteStyle.TonalSpot -> "Tonal spot"
        PaletteStyle.FruitSalad -> "Fruit salad"
        else -> name
    }

internal val PaletteStyle.description: String
    get() = when (this) {
        PaletteStyle.Monochrome -> "Grayscale. The seed is ignored."
        PaletteStyle.Neutral -> "Near-grayscale, a hint of the seed."
        PaletteStyle.TonalSpot -> "Material You's default: calm, secondary and tertiary close to primary."
        PaletteStyle.Content -> "Primary is the seed itself; the rest follow its hue."
        PaletteStyle.Fidelity -> "Like Content, keeping the seed's chroma in the containers too."
        PaletteStyle.Vibrant -> "Higher chroma, hues pushed a little apart."
        PaletteStyle.Expressive -> "Hues rotated well away from the seed: playful accents."
        PaletteStyle.Rainbow -> "Colorful accents over neutral surfaces."
        PaletteStyle.FruitSalad -> "Primary and secondary rotated off the seed: loud and fruity."
    }

/** A labeled row of filter chips, one of [options] selected. */
@Composable
internal fun <T> ChipsControl(
    label: String?,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label != null) Text(text = label, style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach {
                FilterChip(selected = it == selected, onClick = { onSelect(it) }, label = { Text(optionLabel(it)) })
            }
        }
    }
}

@Composable
internal fun SwitchControl(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun FloatControl(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row {
            Text(text = label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(text = format(value), style = MaterialTheme.typography.bodyMedium)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
internal fun DpControl(
    label: String,
    value: Dp,
    range: ClosedRange<Dp>,
    decimals: Int = 0,
    onValueChange: (Dp) -> Unit,
) {
    FloatControl(
        label = label,
        value = value.value,
        range = range.start.value..range.endInclusive.value,
        format = { if (decimals == 0) "${it.roundToInt()}dp" else "%.${decimals}fdp".format(it) },
        onValueChange = { onValueChange(it.dp) },
    )
}

@Composable
internal fun SpeedControl(label: String, speed: Speed, onSpeedChange: (Speed) -> Unit) {
    ChipsControl(label, Speed.entries, speed, { it.label }, onSpeedChange)
}

@Composable
internal fun RoleControl(role: ColorRole, onRoleChange: (ColorRole) -> Unit) {
    ChipsControl("Color", ColorRole.entries, role, { it.name }, onRoleChange)
}

private val SwatchSize = 40.dp

/**
 * A row of [Seeds] swatches. The first is the wallpaper's dynamic primary,
 * marked with a wallpaper icon. The selected swatch gets an outline ring.
 */
@Composable
internal fun SeedSelector(
    seed: Color?,
    dark: Boolean,
    onSeedChange: (Color?) -> Unit,
) {
    val context = LocalContext.current
    val wallpaper = remember(dark) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Seeds.forEach { color ->
            val selected = color == seed
            Box(
                modifier = Modifier
                    .size(SwatchSize)
                    .clip(CircleShape)
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onSeedChange(color) },
                    )
                    .semantics {
                        contentDescription = if (color == null) "Wallpaper colors" else "Seed color"
                    }
                    .then(
                        if (selected) {
                            Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    .padding(if (selected) 6.dp else 0.dp)
                    .background(color ?: wallpaper.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (color == null) {
                    Icon(
                        Icons.Filled.Wallpaper,
                        contentDescription = null,
                        tint = wallpaper.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
