package dev.supergooey.materialglass.scenes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.supergooey.materialglass.ui.theme.MaterialGlassTheme

private val ScreenMargin = 16.dp

/** M3 Expressive's segmented list: big corners on the group's outside, small between rows. */
private val OuterCorner = 24.dp
private val InnerCorner = 6.dp
private val RowGap = 2.dp

private val LeadingSize = 40.dp

/**
 * The main screen: the prototypes, then the component pages, each as one
 * segmented list. Opens either by its enum name.
 */
@Composable
fun LandingScreen(onOpen: (name: String) -> Unit) {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = ScreenMargin,
                end = ScreenMargin,
                top = insets.calculateTopPadding() + 40.dp,
                bottom = insets.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item(key = "header") { Header() }

            section("Prototypes", Prototype.entries) { prototype, first, last ->
                SegmentedRow(
                    title = prototype.title,
                    description = prototype.description,
                    first = first,
                    last = last,
                    onClick = { onOpen(prototype.name) },
                ) {
                    AsyncImage(
                        model = prototype.art,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(LeadingSize)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    )
                }
            }

            section("Components", ComponentPage.entries) { page, first, last ->
                SegmentedRow(
                    title = page.title,
                    description = page.description,
                    first = first,
                    last = last,
                    onClick = { onOpen(page.name) },
                ) {
                    Box(
                        modifier = Modifier
                            .size(LeadingSize)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = page.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

/** A header, then [entries] as one segmented list, its rows [RowGap] apart. */
private fun <T> LazyListScope.section(
    title: String,
    entries: List<T>,
    row: @Composable (entry: T, first: Boolean, last: Boolean) -> Unit,
) {
    item(key = title) { SectionHeader(title) }
    entries.forEachIndexed { i, entry ->
        item(key = "$title/$i") {
            Box(Modifier.padding(top = if (i == 0) 0.dp else RowGap)) {
                row(entry, i == 0, i == entries.lastIndex)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Header() {
    Column(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp)) {
        Text(
            text = "Material Glass",
            style = MaterialTheme.typography.displayMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Liquid glass for Material 3 Expressive: prototypes, and every component on its own to tune.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 28.dp, bottom = 12.dp),
    )
}

/** One row of a segmented list: [leading], title and description, and a chevron. */
@Composable
private fun SegmentedRow(
    title: String,
    description: String,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(
        topStart = if (first) OuterCorner else InnerCorner,
        topEnd = if (first) OuterCorner else InnerCorner,
        bottomStart = if (last) OuterCorner else InnerCorner,
        bottomEnd = if (last) OuterCorner else InnerCorner,
    )
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading()
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

@Preview
@Composable
private fun LandingScreenPreview() {
    MaterialGlassTheme {
        LandingScreen(onOpen = {})
    }
}
