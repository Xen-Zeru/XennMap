package com.xennmap.domain.model

/** A recorded trip (breadcrumb trail). */
data class Track(
    val id: Long = 0,
    val name: String,
    val startedAt: Long,
    val endedAt: Long = 0,
    val pointCount: Int = 0,
    val distanceMeters: Double = 0.0,
    /** Recording time excluding pauses; 0 for legacy trips. */
    val activeMillis: Long = 0,
    /** Where this trip navigated to; null for free trips (and every trip before v1.0.7). */
    val destination: TrackDestination? = null,
) {
    val isNavigation: Boolean get() = destination != null

    /** Moving/recording duration: active time when known, otherwise wall-clock span (legacy trips). */
    val durationMillis: Long get() = if (activeMillis > 0) activeMillis else (endedAt - startedAt).coerceAtLeast(0)
}

/** Snapshot of a navigation destination, kept even if the saved place is later edited or deleted. */
data class TrackDestination(
    /** Saved place id, or null for an unsaved map point. */
    val placeId: Long?,
    val name: String,
    val latitude: Double,
    val longitude: Double,
) {
    companion object {
        fun of(place: SavedPlace) = TrackDestination(place.id.takeIf { it > 0 }, place.name, place.latitude, place.longitude)
    }
}

/** A single breadcrumb of a recorded trip. */
data class TrackPoint(
    val id: Long = 0,
    val trackId: Long,
    val latitude: Double,
    val longitude: Double,
    val speedMps: Float = 0f,
    val bearingDeg: Float = 0f,
    val accuracyMeters: Float = 0f,
    val timestamp: Long,
    /** Starts a new breadcrumb line after pause, recovery, or a rejected location gap. */
    val segmentId: Int = 0,
)
