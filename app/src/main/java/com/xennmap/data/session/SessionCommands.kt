package com.xennmap.data.session

/** Explicit notification commands; all mutations run through the coordinator's queue. */
enum class SessionCommand {
    PAUSE_GUIDANCE, RESUME_GUIDANCE, STOP_GUIDANCE,
    PAUSE_RECORDING, RESUME_RECORDING, STOP_RECORDING,
}

data class RuntimeRecording(
    val trackId: Long,
    val startedAt: Long,
    val isPaused: Boolean,
    val pointCount: Int,
    val distanceMeters: Double,
    val interrupted: Boolean = false,
    /** Banked recording time excluding pauses. */
    val activeMillis: Long = 0,
    /** Start of the current active stretch (wall clock), 0 while paused. */
    val activeSince: Long = 0,
    /** Part of a Navigate Record: it follows the guidance's pause/resume/end. */
    val linked: Boolean = false,
    /** Destination name for a Navigate Record; null for a free trip. */
    val destinationName: String? = null,
) {
    fun elapsedMillis(now: Long): Long = activeMillis + if (activeSince > 0 && !isPaused) (now - activeSince).coerceAtLeast(0) else 0
}
