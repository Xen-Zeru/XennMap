package com.xennmap.domain.model

/** One GPS sample from the device location engine. */
data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    /** Speed over ground in m/s (0 if unavailable). */
    val speedMps: Float,
    /** Course over ground in degrees clockwise from true north, or null while stationary. */
    val bearingDeg: Float?,
    val timestamp: Long,
    /** Monotonic device fix time; zero for older fixtures/providers. */
    val elapsedRealtimeNanos: Long = 0,
)

/** Below this speed over ground, GPS course is noise and the compass is used instead. */
const val MOVING_SPEED_MPS = 0.5f

/** Smoothed device-compass heading, already corrected to true north. */
data class CompassHeading(
    val trueDeg: Float,
    /** Magnetometer needs calibration (figure-eight) or is disturbed by nearby metal/engine. */
    val unreliable: Boolean = false,
)

/**
 * The heading to show for the vessel: GPS course over ground while moving,
 * otherwise the compass (which shows where the bow/phone points). Phones without a
 * magnetometer have no compass, so they fall back to [lastCourseDeg], the last GPS
 * course recorded while moving, instead of showing no heading at all.
 */
fun displayHeading(fix: GpsFix?, compass: CompassHeading?, lastCourseDeg: Float? = null): Float? =
    movingCourse(fix) ?: compass?.trueDeg ?: lastCourseDeg

/** GPS course over ground when the fix is moving fast enough for it to mean something. */
fun movingCourse(fix: GpsFix?): Float? = fix?.bearingDeg?.takeIf { fix.speedMps >= MOVING_SPEED_MPS }

enum class GpsSignalState(val label: String) {
    NO_FIX("No Signal"),
    ACQUIRING("Searching"),
    GOOD("Strong"),
    FAIR("Fair"),
    POOR("Weak"),
}

/** Everything the UI needs to know about the current GPS situation. */
data class GpsState(
    val fix: GpsFix? = null,
    val signal: GpsSignalState = GpsSignalState.NO_FIX,
    val satelliteCount: Int? = null,
    val isStarted: Boolean = false,
    /** True when location permission is missing — the engine cannot even start. */
    val permissionDenied: Boolean = false,
    val providerDisabled: Boolean = false,
    val error: String? = null,
    /** Retained across fresh fixes so conflation cannot hide a confirmed location loss. */
    val lossGeneration: Long = 0,
) {
    val hasFix: Boolean get() = fix != null && signal != GpsSignalState.NO_FIX && signal != GpsSignalState.ACQUIRING
}
