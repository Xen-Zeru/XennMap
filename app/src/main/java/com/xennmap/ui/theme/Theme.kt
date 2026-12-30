package com.xennmap.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.xennmap.domain.model.PlaceCategory

/** The four visual modes. SUN and NIGHT are marine modes for glare and night vision. */
enum class XennPalette(val isDark: Boolean) { DARK(true), LIGHT(false), SUN(false), NIGHT(true) }

/**
 * Semantic colors that live outside the Material scheme but are used across
 * the app: safety states and map-specific surfaces.
 * Safety states are never communicated by color alone (labels accompany them).
 */
@Immutable
data class ExtendedColors(
    val safe: Color,
    val warning: Color,
    val danger: Color,
    val textSecondary: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val water: Color,
    /** Saved-place category colors with ≥3:1 contrast on this theme's surfaces. */
    val categories: Map<PlaceCategory, Color> = DarkCategoryColors,
)

private val DarkCategoryColors = mapOf(
    PlaceCategory.FISHING_SPOT to CategoryColorFishing,
    PlaceCategory.HOME_PORT to CategoryColorHome,
    PlaceCategory.DOCK to CategoryColorDock,
    PlaceCategory.DANGER to CategoryColorDanger,
    PlaceCategory.WAYPOINT to CategoryColorWaypoint,
    PlaceCategory.FAVORITE to CategoryColorFavorite,
    PlaceCategory.OTHER to CategoryColorOther,
)

/** Darker versions of the category hues so they stay visible on white cards. */
private val LightCategoryColors = mapOf(
    PlaceCategory.FISHING_SPOT to Color(0xFF00796E),
    PlaceCategory.HOME_PORT to Color(0xFF0B5FAD),
    PlaceCategory.DOCK to Color(0xFF3D5FC4),
    PlaceCategory.DANGER to Color(0xFFC62828),
    PlaceCategory.WAYPOINT to Color(0xFF9A5A00),
    PlaceCategory.FAVORITE to Color(0xFFB0306A),
    PlaceCategory.OTHER to Color(0xFF52626D),
)

/** Night vision: only reds/ambers, varied by brightness. */
private val NightCategoryColors = mapOf(
    PlaceCategory.FISHING_SPOT to Color(0xFFFF7A5C),
    PlaceCategory.HOME_PORT to Color(0xFFFF9E6B),
    PlaceCategory.DOCK to Color(0xFFE06A4F),
    PlaceCategory.DANGER to Color(0xFFFF3B30),
    PlaceCategory.WAYPOINT to Color(0xFFFFB37A),
    PlaceCategory.FAVORITE to Color(0xFFFF8A80),
    PlaceCategory.OTHER to Color(0xFFB35A4A),
)

val LocalExtendedColors = staticCompositionLocalOf {
    ExtendedColors(
        safe = Safe,
        warning = Warning,
        danger = Danger,
        textSecondary = TextSecondary,
        glassSurface = OceanSurfaceGlass,
        glassBorder = OutlineDark,
        water = MapWaterDark,
    )
}

val LocalHelmTypography = staticCompositionLocalOf { HelmTypography() }
val LocalXennPalette = staticCompositionLocalOf { XennPalette.DARK }

private val DarkColorScheme = darkColorScheme(
    primary = Primary,
    onPrimary = Color(0xFF04121F),
    primaryContainer = Color(0xFF14486F),
    onPrimaryContainer = Color(0xFFCFE9FF),
    inversePrimary = LightPrimary,
    secondary = Secondary,
    onSecondary = Color(0xFF04211E),
    secondaryContainer = Color(0xFF0E4A44),
    onSecondaryContainer = Color(0xFFC8F3EC),
    tertiary = Safe,
    onTertiary = Color(0xFF032316),
    tertiaryContainer = Color(0xFF0F4D33),
    onTertiaryContainer = Color(0xFFC6F2DC),
    background = OceanBackground,
    onBackground = TextPrimary,
    surface = OceanSurface,
    onSurface = TextPrimary,
    surfaceVariant = OceanSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceTint = Primary,
    inverseSurface = Color(0xFFE3EEF6),
    inverseOnSurface = Color(0xFF0B1E2A),
    error = Danger,
    onError = Color(0xFF2B0505),
    errorContainer = Color(0xFF5C1616),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = OutlineDark,
    outlineVariant = Color(0xFF14324A),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF183D57),
    surfaceDim = OceanBackground,
    surfaceContainerLowest = Color(0xFF040E15),
    surfaceContainerLow = Color(0xFF0A1A25),
    surfaceContainer = OceanSurfaceHigh,
    surfaceContainerHigh = Color(0xFF14334A),
    surfaceContainerHighest = Color(0xFF183D57),
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFE9FF),
    onPrimaryContainer = Color(0xFF052B47),
    inversePrimary = Primary,
    secondary = LightSecondary,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC8F3EC),
    onSecondaryContainer = Color(0xFF053B36),
    tertiary = Color(0xFF1C7A55),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC6F2DC),
    onTertiaryContainer = Color(0xFF032316),
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = LightTextSecondary,
    surfaceTint = LightPrimary,
    inverseSurface = Color(0xFF1B2F3D),
    inverseOnSurface = Color(0xFFEEF4F9),
    error = Color(0xFFC63B3B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = LightOutline,
    outlineVariant = Color(0xFFDCE7F0),
    scrim = Color(0xFF000000),
    surfaceBright = LightSurface,
    surfaceDim = Color(0xFFD8E3EC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F9FC),
    surfaceContainer = LightSurfaceHigh,
    surfaceContainerHigh = Color(0xFFD5E3EF),
    surfaceContainerHighest = Color(0xFFC9DAE9),
)

/** Sunlight: pure white surfaces, near-black ink, saturated deep accents, no pale greys. */
private val SunColorScheme = lightColorScheme(
    primary = Color(0xFF003F8F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF003F8F),
    onPrimaryContainer = Color(0xFFFFFFFF),
    inversePrimary = Primary,
    secondary = Color(0xFF00574F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB8EDE5),
    onSecondaryContainer = Color(0xFF00201C),
    tertiary = Color(0xFF0D5C3A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFB9EFD3),
    onTertiaryContainer = Color(0xFF00210F),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFE9EEF2),
    onSurfaceVariant = Color(0xFF1A242B),
    surfaceTint = Color(0xFF003F8F),
    inverseSurface = Color(0xFF000000),
    inverseOnSurface = Color(0xFFFFFFFF),
    error = Color(0xFFB00020),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF2B3A44),
    outlineVariant = Color(0xFF7D8B95),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE0E6EB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF1F4F6),
    surfaceContainerHigh = Color(0xFFE9EEF2),
    surfaceContainerHighest = Color(0xFFDDE4E9),
)

/** Night: red/amber on black. No blue or white light, so dark-adapted eyes are preserved. */
private val NightColorScheme = darkColorScheme(
    primary = Color(0xFFFF5A47),
    onPrimary = Color(0xFF1A0000),
    primaryContainer = Color(0xFF4A0E08),
    onPrimaryContainer = Color(0xFFFFB4A8),
    inversePrimary = Color(0xFF8C1D12),
    secondary = Color(0xFFFF9E6B),
    onSecondary = Color(0xFF1A0800),
    secondaryContainer = Color(0xFF3D1A0A),
    onSecondaryContainer = Color(0xFFFFC9A8),
    tertiary = Color(0xFFE0A050),
    onTertiary = Color(0xFF1A0E00),
    tertiaryContainer = Color(0xFF3A2405),
    onTertiaryContainer = Color(0xFFFFD8A8),
    background = Color(0xFF000000),
    onBackground = Color(0xFFE8786A),
    surface = Color(0xFF0E0302),
    onSurface = Color(0xFFE8786A),
    surfaceVariant = Color(0xFF1C0705),
    onSurfaceVariant = Color(0xFFB0574C),
    surfaceTint = Color(0xFFFF5A47),
    inverseSurface = Color(0xFF3A0D08),
    inverseOnSurface = Color(0xFFFFB4A8),
    error = Color(0xFFFF3B30),
    onError = Color(0xFF1A0000),
    errorContainer = Color(0xFF5C0A05),
    onErrorContainer = Color(0xFFFFB4A8),
    outline = Color(0xFF5A1D16),
    outlineVariant = Color(0xFF2E0C08),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2A0B07),
    surfaceDim = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0A0201),
    surfaceContainer = Color(0xFF140504),
    surfaceContainerHigh = Color(0xFF1C0705),
    surfaceContainerHighest = Color(0xFF260A07),
)

private fun schemeFor(palette: XennPalette): ColorScheme = when (palette) {
    XennPalette.DARK -> DarkColorScheme
    XennPalette.LIGHT -> LightColorScheme
    XennPalette.SUN -> SunColorScheme
    XennPalette.NIGHT -> NightColorScheme
}

private fun extendedFor(palette: XennPalette): ExtendedColors = when (palette) {
    XennPalette.DARK -> ExtendedColors(
        safe = Safe, warning = Warning, danger = Danger, textSecondary = TextSecondary,
        glassSurface = OceanSurfaceGlass, glassBorder = OutlineDark, water = MapWaterDark,
        categories = DarkCategoryColors,
    )
    XennPalette.LIGHT -> ExtendedColors(
        safe = Color(0xFF1C7A55), warning = Color(0xFF8F5A00), danger = Color(0xFFC63B3B),
        textSecondary = LightTextSecondary, glassSurface = Color(0xF2FFFFFF), glassBorder = LightOutline,
        water = MapWaterLight, categories = LightCategoryColors,
    )
    XennPalette.SUN -> ExtendedColors(
        safe = Color(0xFF0D5C3A), warning = Color(0xFF7A4500), danger = Color(0xFFB00020),
        textSecondary = Color(0xFF1A242B), glassSurface = Color(0xFFFFFFFF), glassBorder = Color(0xFF2B3A44),
        water = MapWaterLight, categories = LightCategoryColors,
    )
    XennPalette.NIGHT -> ExtendedColors(
        safe = Color(0xFFE0A050), warning = Color(0xFFFFB37A), danger = Color(0xFFFF3B30),
        textSecondary = Color(0xFFB0574C), glassSurface = Color(0xF00E0302), glassBorder = Color(0xFF5A1D16),
        water = Color(0xFF000000), categories = NightCategoryColors,
    )
}

@Composable
fun XennTheme(
    darkTheme: Boolean = true,
    palette: XennPalette = if (darkTheme) XennPalette.DARK else XennPalette.LIGHT,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalExtendedColors provides extendedFor(palette),
        LocalHelmTypography provides HelmTypography(),
        LocalXennPalette provides palette,
    ) {
        MaterialTheme(
            colorScheme = schemeFor(palette),
            typography = if (palette == XennPalette.SUN) XennSunTypography else XennTypography,
            shapes = XennShapes,
            content = content,
        )
    }
}

object XennThemeExtended {
    val colors: ExtendedColors
        @Composable get() = LocalExtendedColors.current
    val helm: HelmTypography
        @Composable get() = LocalHelmTypography.current
    val palette: XennPalette
        @Composable get() = LocalXennPalette.current
}

/** Resolves the user's theme setting to a palette. */
fun com.xennmap.domain.model.ThemeMode.palette(systemDark: Boolean): XennPalette = when (this) {
    com.xennmap.domain.model.ThemeMode.SYSTEM -> if (systemDark) XennPalette.DARK else XennPalette.LIGHT
    com.xennmap.domain.model.ThemeMode.DARK -> XennPalette.DARK
    com.xennmap.domain.model.ThemeMode.LIGHT -> XennPalette.LIGHT
    com.xennmap.domain.model.ThemeMode.SUN -> XennPalette.SUN
    com.xennmap.domain.model.ThemeMode.NIGHT -> XennPalette.NIGHT
}
