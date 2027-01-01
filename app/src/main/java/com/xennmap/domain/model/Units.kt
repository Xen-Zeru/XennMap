package com.xennmap.domain.model

enum class DistanceUnit(val label: String) {
    KILOMETERS("Kilometers"),
    NAUTICAL_MILES("Nautical Miles"),
}

enum class DepthUnit(val label: String) {
    METERS("Meters"),
    FEET("Feet"),
    FATHOMS("Fathoms"),
}

enum class SpeedUnit(val label: String) {
    KILOMETERS_PER_HOUR("km/h"),
    KNOTS("Knots"),
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light"),
    /** Maximum-contrast light theme for direct tropical sun on deck. */
    SUN("Sunlight"),
    /** Red-on-black theme that preserves night vision before dawn. */
    NIGHT("Night (red)");

    /** Whether the map and system bars should use their dark variant. */
    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        DARK, NIGHT -> true
        LIGHT, SUN -> false
    }
}

enum class LocationAccuracyMode(val label: String) {
    HIGH("High accuracy"),
    BALANCED("Battery saver"),
}

/** Toggles for optional map layers. */
data class MapLayers(
    val bathymetryEnabled: Boolean = true,
    val depthLabelsEnabled: Boolean = true,
    val savedPlacesVisible: Boolean = true,
)

/** All user preferences, persisted with DataStore. */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val distanceUnit: DistanceUnit = DistanceUnit.KILOMETERS,
    val depthUnit: DepthUnit = DepthUnit.METERS,
    val speedUnit: SpeedUnit = SpeedUnit.KILOMETERS_PER_HOUR,
    val layers: MapLayers = MapLayers(),
    val accuracyMode: LocationAccuracyMode = LocationAccuracyMode.HIGH,
    /** How often a breadcrumb point is written while tracking (seconds). */
    val trackingIntervalSec: Int = 1,
    /** Keep the screen on while XennMap is open (FLAG_KEEP_SCREEN_ON). */
    val sailMode: Boolean = true,
    val tileStyleUrl: String = DEFAULT_STYLE_URL,
    val lastCameraLat: Double = DEFAULT_CAMERA_LAT,
    val lastCameraLng: Double = DEFAULT_CAMERA_LNG,
    val lastCameraZoom: Double = DEFAULT_CAMERA_ZOOM,
) {
    companion object {
        /**
         * Default vector tile style used for online downloads of offline areas.
         * OpenFreeMap serves OpenStreetMap-based vector tiles without an API key.
         * Operators must respect the tile provider's usage policy and OSM licensing (ODbL).
         */
        const val DEFAULT_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

        // Initial camera over the Cebu / Bantayan coastal area.
        const val DEFAULT_CAMERA_LAT = 11.19
        const val DEFAULT_CAMERA_LNG = 123.86
        const val DEFAULT_CAMERA_ZOOM = 9.3
    }
}
