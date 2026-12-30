package com.xennmap.data.session

import com.xennmap.data.local.entity.SessionEntity

/**
 * Pause-free trip time. Each ACTIVE stretch starts at [SessionEntity.activeSince];
 * when recording leaves ACTIVE (pause, stop, interruption) the stretch is banked
 * into the track's active total.
 */
internal object ActiveTime {
    private const val ACTIVE = "ACTIVE"

    data class Transition(val next: SessionEntity, val bankTrackId: Long?, val bankMillis: Long)

    fun transition(previous: SessionEntity, next: SessionEntity, now: Long): Transition {
        val wasActive = previous.recordingPhase == ACTIVE && previous.trackId != null && previous.activeSince > 0
        val isActive = next.recordingPhase == ACTIVE && next.trackId != null
        val sameTrack = previous.trackId == next.trackId
        return when {
            wasActive && (!isActive || !sameTrack) -> Transition(
                next.copy(activeSince = if (isActive) now else 0),
                previous.trackId,
                (now - previous.activeSince).coerceAtLeast(0),
            )
            isActive && (!wasActive || next.activeSince <= 0) ->
                Transition(next.copy(activeSince = now), null, 0)
            !isActive && next.activeSince != 0L -> Transition(next.copy(activeSince = 0), null, 0)
            else -> Transition(next, null, 0)
        }
    }
}
