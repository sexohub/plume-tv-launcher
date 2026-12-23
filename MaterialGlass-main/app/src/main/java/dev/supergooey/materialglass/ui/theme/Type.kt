package dev.supergooey.materialglass.ui.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.supergooey.materialglass.R

val plex = FontFamily(
    Font(resId = R.font.plex_mono_regular, weight = FontWeight.Normal),
    Font(resId = R.font.plex_mono_light, weight = FontWeight.Light),
    Font(resId = R.font.plex_mono_extralight, weight = FontWeight.ExtraLight),
)

private val GoogleSansWeights = listOf(
    FontWeight.Light,
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.SemiBold,
    FontWeight.Bold,
)

/**
 * Google Sans Flex (variable, OFL) at one optical size. Each weight is the same
 * file with its `wght` axis set; `opsz` tracks the point size, so display
 * text gets the tighter large-size cuts and small labels the open ones.
 */
private fun googleSans(opticalSize: Float) = FontFamily(
    GoogleSansWeights.map { weight ->
        Font(
            resId = R.font.google_sans_flex,
            weight = weight,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight.weight),
                FontVariation.Setting("opsz", opticalSize.coerceIn(6f, 144f)),
            ),
        )
    }
)

private val familiesByOpticalSize = mutableMapOf<Float, FontFamily>()

private fun TextStyle.inGoogleSans(): TextStyle {
    val size = fontSize.value
    return copy(fontFamily = familiesByOpticalSize.getOrPut(size) { googleSans(size) })
}

private val Baseline = Typography()

/** M3's type scale, sizes and weights unchanged, set in Google Sans Flex. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val Typography = with(Baseline) {
    Typography(
        displayLarge = displayLarge.inGoogleSans(),
        displayMedium = displayMedium.inGoogleSans(),
        displaySmall = displaySmall.inGoogleSans(),
        headlineLarge = headlineLarge.inGoogleSans(),
        headlineMedium = headlineMedium.inGoogleSans(),
        headlineSmall = headlineSmall.inGoogleSans(),
        titleLarge = titleLarge.inGoogleSans(),
        titleMedium = titleMedium.inGoogleSans(),
        titleSmall = titleSmall.inGoogleSans(),
        bodyLarge = bodyLarge.inGoogleSans(),
        bodyMedium = bodyMedium.inGoogleSans(),
        bodySmall = bodySmall.inGoogleSans(),
        labelLarge = labelLarge.inGoogleSans(),
        labelMedium = labelMedium.inGoogleSans(),
        // The landing screen's monospace captions.
        labelSmall = TextStyle(
            fontFamily = plex,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 20.sp,
        ),
        displayLargeEmphasized = displayLargeEmphasized.inGoogleSans(),
        displayMediumEmphasized = displayMediumEmphasized.inGoogleSans(),
        displaySmallEmphasized = displaySmallEmphasized.inGoogleSans(),
        headlineLargeEmphasized = headlineLargeEmphasized.inGoogleSans(),
        headlineMediumEmphasized = headlineMediumEmphasized.inGoogleSans(),
        headlineSmallEmphasized = headlineSmallEmphasized.inGoogleSans(),
        titleLargeEmphasized = titleLargeEmphasized.inGoogleSans(),
        titleMediumEmphasized = titleMediumEmphasized.inGoogleSans(),
        titleSmallEmphasized = titleSmallEmphasized.inGoogleSans(),
        bodyLargeEmphasized = bodyLargeEmphasized.inGoogleSans(),
        bodyMediumEmphasized = bodyMediumEmphasized.inGoogleSans(),
        bodySmallEmphasized = bodySmallEmphasized.inGoogleSans(),
        labelLargeEmphasized = labelLargeEmphasized.inGoogleSans(),
        labelMediumEmphasized = labelMediumEmphasized.inGoogleSans(),
        labelSmallEmphasized = labelSmallEmphasized.inGoogleSans(),
    )
}
