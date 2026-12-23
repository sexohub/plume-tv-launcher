package dev.supergooey.materialglass.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.materialkolor.DynamicMaterialExpressiveTheme
import com.materialkolor.PaletteStyle

private val SeedGreen = Color(0xFF4CAF50)

/** The seed colors to pick from. Null uses the wallpaper's. */
val Seeds: List<Color?> = listOf(
    null,
    Color(0xFF3F6FD8), // blue
    Color(0xFF009688), // teal
    SeedGreen,
    Color(0xFFFFC107), // amber
    Color(0xFFFF7043), // coral
    Color(0xFFE91E63), // pink
    Color(0xFF7E57C2), // purple
)

/**
 * The app's one theme state. Every prototype and component page reads it
 * through [SharedTheme], and their controls write it, so a palette set in
 * one carries into the next. Lives as long as the app's process does.
 */
object ThemeSettings {
    /** Null seeds from the wallpaper. */
    var seed: Color? by mutableStateOf(SeedGreen)
    var dark: Boolean by mutableStateOf(false)
    var style: PaletteStyle by mutableStateOf(PaletteStyle.TonalSpot)

    /** Steps [seed] to the next of [Seeds], wrapping around. */
    fun nextSeed() {
        seed = Seeds[(Seeds.indexOf(seed) + 1) % Seeds.size]
    }
}

/**
 * @param seedColor builds the color scheme from this color, in
 * [paletteStyle]. Null uses the wallpaper's dynamic colors. With a seed, changing it or
 * [darkTheme] animates every color role to the new scheme.
 * @param paletteStyle how the scheme is built from [seedColor]. TonalSpot,
 * the default, is what Android runs on the wallpaper: calm, with secondary
 * and tertiary close to primary. Expressive moves their hues further apart.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MaterialGlassTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    seedColor: Color? = null,
    paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
    content: @Composable () -> Unit
) {
    if (seedColor != null) {
        // Material Kolor's theme builds the same scheme and, with `animate`,
        // tweens every color role when the seed or dark mode changes.
        DynamicMaterialExpressiveTheme(
            seedColor = seedColor,
            isDark = darkTheme,
            style = paletteStyle,
            motionScheme = MotionScheme.expressive(),
            typography = Typography,
            animate = true,
            content = content,
        )
    } else {
        val context = LocalContext.current
        MaterialExpressiveTheme(
            colorScheme = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context),
            motionScheme = MotionScheme.expressive(),
            typography = Typography,
            content = content,
        )
    }
}

/**
 * [ThemeSettings] as a theme, with system bar icons to match and
 * `onSurface` content. Always built from a seed, so changing any setting
 * animates every color role rather than swapping the scheme and resetting
 * the content: with no seed picked, it seeds from the wallpaper's primary,
 * which in Tonal spot comes out nearly identical to the wallpaper's own scheme.
 */
@Composable
fun SharedTheme(content: @Composable () -> Unit) {
    SystemBarIcons(dark = ThemeSettings.dark)
    val context = LocalContext.current
    val wallpaperSeed = remember(context) { dynamicLightColorScheme(context).primary }
    MaterialGlassTheme(
        darkTheme = ThemeSettings.dark,
        seedColor = ThemeSettings.seed ?: wallpaperSeed,
        paletteStyle = ThemeSettings.style,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
    }
}

/**
 * Dark status and nav bar icons on the light theme, light ones on the dark,
 * whatever the system theme. Restores the previous look on leaving.
 */
@Composable
private fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    val controller = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    DisposableEffect(controller) {
        val status = controller.isAppearanceLightStatusBars
        val nav = controller.isAppearanceLightNavigationBars
        onDispose {
            controller.isAppearanceLightStatusBars = status
            controller.isAppearanceLightNavigationBars = nav
        }
    }
    SideEffect {
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
}
