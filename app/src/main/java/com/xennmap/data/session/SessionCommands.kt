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
)
