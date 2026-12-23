package dev.supergooey.materialglass.scenes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A plain backdrop in theme colors: [background] with a regular grid of
 * [dotColor] dots, centered on the screen. Calm enough to compare glass
 * components on, and a regular grid shows exactly how the glass bends it.
 */
@Composable
internal fun DotGrid(
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.surface,
    dotColor: Color = MaterialTheme.colorScheme.primary,
    spacing: Dp = 24.dp,
    dotRadius: Dp = 2.dp,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(background)
                val step = spacing.toPx()
                val radius = dotRadius.toPx()
                // Centered, so the dots sit symmetrically under centered controls.
                val startX = (size.width / 2f) % step
                val startY = (size.height / 2f) % step
                var y = startY
                while (y < size.height) {
                    var x = startX
                    while (x < size.width) {
                        drawCircle(dotColor, radius, Offset(x, y))
                        x += step
                    }
                    y += step
                }
            },
    )
}
