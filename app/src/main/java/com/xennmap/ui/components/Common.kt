package com.xennmap.ui.components

import com.xennmap.ui.icons.XennIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xennmap.domain.model.PlaceCategory
import com.xennmap.ui.theme.CategoryColorDanger
import com.xennmap.ui.theme.CategoryColorDock
import com.xennmap.ui.theme.CategoryColorFishing
import com.xennmap.ui.theme.CategoryColorFavorite
import com.xennmap.ui.theme.CategoryColorHome
import com.xennmap.ui.theme.CategoryColorOther
import com.xennmap.ui.theme.CategoryColorWaypoint
import com.xennmap.ui.theme.XennPalette
import com.xennmap.ui.theme.XennSpacing
import com.xennmap.ui.theme.XennThemeExtended
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.TextStyle

/** Translucent "glass" panel used for floating map chrome. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val ext = XennThemeExtended.colors
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = ext.glassSurface,
        border = BorderStroke(1.dp, ext.glassBorder),
        shadowElevation = 6.dp,
        content = content,
    )
}

enum class StatusTone { SAFE, INFO, WARNING, DANGER, NEUTRAL }

@Composable
private fun toneColor(tone: StatusTone): Color = when (tone) {
    StatusTone.SAFE -> XennThemeExtended.colors.safe
    StatusTone.INFO -> MaterialTheme.colorScheme.primary
    StatusTone.WARNING -> XennThemeExtended.colors.warning
    StatusTone.DANGER -> XennThemeExtended.colors.danger
    StatusTone.NEUTRAL -> XennThemeExtended.colors.textSecondary
}

/** Small pill with a status dot + label. Never relies on color alone: label is required. */
@Composable
fun StatusChip(
    label: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
) {
    val color = toneColor(tone)
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(color, CircleShape)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = XennThemeExtended.colors.textSecondary,
        modifier = modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = XennThemeExtended.colors.textSecondary,
            modifier = Modifier.size(44.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = XennThemeExtended.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    isBusy: Boolean = false,
    errorMessage: String? = null,
    dismissOnConfirm: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message)
                errorMessage?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isBusy,
                onClick = { onConfirm(); if (dismissOnConfirm) onDismiss() },
            ) {
                Text(if (isBusy) "Deleting…" else confirmLabel, color = XennThemeExtended.colors.danger)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel") }
        },
    )
}

/** Category color tuned for the active theme (legible on light cards and in Night mode). */
@Composable
fun categoryColor(category: PlaceCategory): Color =
    XennThemeExtended.colors.categories[category] ?: rawCategoryColor(category)

/** Theme-independent category hue (map bitmaps drawn outside composition). */
fun rawCategoryColor(category: PlaceCategory): Color = when (category) {
    PlaceCategory.FISHING_SPOT -> CategoryColorFishing
    PlaceCategory.HOME_PORT -> CategoryColorHome
    PlaceCategory.DOCK -> CategoryColorDock
    PlaceCategory.DANGER -> CategoryColorDanger
    PlaceCategory.WAYPOINT -> CategoryColorWaypoint
    PlaceCategory.FAVORITE -> CategoryColorFavorite
    PlaceCategory.OTHER -> CategoryColorOther
}

/** Standard card surface used by every screen. */
@Composable
fun XennCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: androidx.compose.ui.unit.Dp = XennSpacing.card,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val border = if (XennThemeExtended.palette == XennPalette.SUN) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, colors = colors, border = border) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    } else {
        Card(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, colors = colors, border = border) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    }
}

/** A value with its caption underneath: the building block of every readout. */
@Composable
fun StatValue(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = XennThemeExtended.helm.stat,
    valueColor: Color = Color.Unspecified,
) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = valueStyle, color = valueColor, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** Large, glanceable helm number (distance, bearing, speed) with an uppercase caption. */
@Composable
fun HelmValue(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    valueColor: Color = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    /** Smaller numbers for the compact map cards. */
    compact: Boolean = false,
) {
    val helm = XennThemeExtended.helm
    val style = when {
        primary && compact -> helm.display.copy(fontSize = 34.sp, lineHeight = 38.sp)
        primary -> helm.display
        compact -> helm.large.copy(fontSize = 24.sp, lineHeight = 28.sp)
        else -> helm.large
    }
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label.uppercase(), style = helm.caption, color = XennThemeExtended.colors.textSecondary, maxLines = 1)
        Text(value, style = style, color = valueColor, maxLines = 1)
    }
}

/** Search box with a search icon and a clear button. */
@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(XennIcons.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            { IconButton(onClick = { onQueryChange("") }) { Icon(XennIcons.Close, contentDescription = "Clear search") } }
        } else null,
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth(),
    )
}

/** The single safety disclaimer, worded identically everywhere. */
@Composable
fun Disclaimer(modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = XennIcons.Warning,
            contentDescription = null,
            tint = XennThemeExtended.colors.warning,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = DISCLAIMER_TEXT,
            style = MaterialTheme.typography.bodySmall,
            color = XennThemeExtended.colors.textSecondary,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

const val DISCLAIMER_TEXT = "Navigation assistance only — not a substitute for official charts or safe watchkeeping."

/**
 * One-line label that shrinks its font (down to 70 %) instead of being cut off, so
 * "Navigate" never shows as "Naviga" on narrow phones or with large system text.
 */
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = androidx.compose.material3.LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    val base = style.fontSize.takeIf { it != androidx.compose.ui.unit.TextUnit.Unspecified } ?: 14.sp
    var scale by androidx.compose.runtime.remember(text, base) { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var ready by androidx.compose.runtime.remember(text, base) { androidx.compose.runtime.mutableStateOf(false) }
    Text(
        text = text,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        style = style.copy(fontSize = base * scale),
        color = color,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { result ->
            if (result.didOverflowWidth && scale > 0.7f) scale = (scale * 0.92f).coerceAtLeast(0.7f)
            else ready = true
        },
    )
}
