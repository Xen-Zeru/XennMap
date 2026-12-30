package com.xennmap.domain.usecase

import com.xennmap.utils.GeoUtils
import kotlin.math.max

/**
 * Decides whether a GPS fix becomes a breadcrumb and how much distance it adds.
 *
 * Without filtering, a boat at anchor "walks" several metres every few seconds
 * because of normal GPS noise (10–20 m accuracy on a small boat), adding
 * kilometres of phantom distance over a long stop. This filter:
 *  - rejects fixes whose reported accuracy is worse than [MAX_ACCURACY_M];
 *  - requires each step to exceed both [MIN_STEP_M] and the combined
 *    uncertainty of the two fixes (the sum of both accuracy radii);
 *  - rejects physically implausible jumps above [MAX_SPEED_MPS], but after
 *    [MAX_CONSECUTIVE_JUMPS] in a row it accepts the new position as the start of a
 *    new segment (zero distance) so one bad anchor point can never stall recording.
 *
 * Distance is always measured from the last *accepted* point, so slow movement
 * still accumulates once it clears the threshold.
 */
class TrackPointFilter {

    data class Sample(
        val latitude: Double,
        val longitude: Double,
        /** Reported horizontal accuracy in metres; 0 or less means unknown. */
        val accuracyMeters: Float,
    )

    sealed interface Decision {
        /** Record the fix. [distanceDelta] is added to the trip; [newSegment] starts a new line. */
        data class Accept(val distanceDelta: Double, val newSegment: Boolean = false) : Decision
        data class Reject(val reason: Reason) : Decision
    }

    enum class Reason { POOR_ACCURACY, TOO_SOON, TOO_CLOSE, IMPLAUSIBLE_JUMP }

    private var consecutiveJumps = 0

    /**
     * @param previous last accepted point of the current segment, or null to start a segment.
     * @param elapsedMillis time since [previous] was recorded.
     * @param minIntervalMillis configured recording interval.
     */
    fun evaluate(previous: Sample?, next: Sample, elapsedMillis: Long, minIntervalMillis: Long): Decision {
        if (next.accuracyMeters > MAX_ACCURACY_M) return Decision.Reject(Reason.POOR_ACCURACY)
        if (previous == null) {
            consecutiveJumps = 0
            return Decision.Accept(0.0)
        }
        if (elapsedMillis < minIntervalMillis) return Decision.Reject(Reason.TOO_SOON)
        val distance = GeoUtils.distanceMeters(previous.latitude, previous.longitude, next.latitude, next.longitude)
        if (distance < minimumStep(previous, next)) return Decision.Reject(Reason.TOO_CLOSE)
        val seconds = elapsedMillis.coerceAtLeast(1) / 1000.0
        if (distance / seconds > MAX_SPEED_MPS) {
            consecutiveJumps++
            if (consecutiveJumps >= MAX_CONSECUTIVE_JUMPS) {
                consecutiveJumps = 0
                return Decision.Accept(0.0, newSegment = true)
            }
            return Decision.Reject(Reason.IMPLAUSIBLE_JUMP)
        }
        consecutiveJumps = 0
        return Decision.Accept(distance)
    }

    fun reset() { consecutiveJumps = 0 }

    companion object {
        const val MAX_ACCURACY_M = 30f
        const val MIN_STEP_M = 4.0
        const val ACCURACY_FACTOR = 1.0
        /** ~49 kn; well above any fishing banca or small motorboat. */
        const val MAX_SPEED_MPS = 25.0
        const val MAX_CONSECUTIVE_JUMPS = 5

        fun minimumStep(previous: Sample, next: Sample): Double {
            val uncertainty = previous.accuracyMeters.coerceAtLeast(0f) + next.accuracyMeters.coerceAtLeast(0f)
            return max(MIN_STEP_M, ACCURACY_FACTOR * uncertainty)
        }
    }
}
