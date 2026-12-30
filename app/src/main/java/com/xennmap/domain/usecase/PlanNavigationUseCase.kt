package com.xennmap.domain.usecase

import com.xennmap.domain.model.GpsFix
import com.xennmap.domain.model.MOVING_SPEED_MPS
import com.xennmap.domain.model.NavigationPlan
import com.xennmap.domain.model.SavedPlace
import com.xennmap.utils.FormatUtils
import com.xennmap.utils.GeoUtils
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Computes the live navigation assistance values toward a saved place.
 * Pure domain math — no Android dependencies.
 *
 * ETA uses velocity made good (the part of the speed actually closing on the
 * destination: SOG × cos(COG − bearing)), smoothed over ~30 s so it does not jump
 * with every GPS sample. Heading away gives no ETA ("—"). While stopped it
 * falls back to an assumed cruising speed, and the plan says so.
 */
@Singleton
class PlanNavigationUseCase @Inject constructor() {

    private var smoothedVmg: Double? = null
    private var lastTimestamp = 0L
    private var lastDestinationId: Long? = null

    @Synchronized
    operator fun invoke(fix: GpsFix?, destination: SavedPlace): NavigationPlan? {
        fix ?: return null
        val distance = GeoUtils.distanceMeters(
            fix.latitude, fix.longitude, destination.latitude, destination.longitude
        )
        val bearing = GeoUtils.initialBearing(
            fix.latitude, fix.longitude, destination.latitude, destination.longitude
        )
        if (destination.id != lastDestinationId) { smoothedVmg = null; lastDestinationId = destination.id }
        val moving = fix.speedMps >= MOVING_SPEED_MPS
        val vmg = if (!moving) null else smooth(velocityMadeGood(fix, bearing), fix.timestamp)
        if (!moving) smoothedVmg = null
        val estimate = estimate(distance, vmg)
        return NavigationPlan(
            destination = destination,
            distanceMeters = distance,
            bearingDeg = bearing,
            etaMinutes = estimate.minutes,
            speedUsedMps = estimate.speedMps.toFloat(),
            etaAssumed = estimate.assumed,
        )
    }

    private fun smooth(value: Double, timestamp: Long): Double {
        val previous = smoothedVmg
        val result = if (previous == null || timestamp <= lastTimestamp) {
            if (previous != null && timestamp == lastTimestamp) previous else value
        } else {
            val alpha = 1 - exp(-(timestamp - lastTimestamp) / SMOOTHING_TIME_CONSTANT_MS)
            previous + alpha * (value - previous)
        }
        if (timestamp > lastTimestamp) lastTimestamp = timestamp
        smoothedVmg = result
        return result
    }

    data class Estimate(val minutes: Int?, val speedMps: Double, val assumed: Boolean)

    companion object {
        /** Assumed cruising speed used only while stopped. */
        const val ASSUMED_SPEED_KNOTS = 8.0
        private const val SMOOTHING_TIME_CONSTANT_MS = 15_000.0
        /** Closing speeds below this (≈0.2 kn) are treated as not approaching. */
        private const val MIN_CLOSING_MPS = 0.1

        /** Speed component toward the destination; course unknown → full speed. */
        fun velocityMadeGood(fix: GpsFix, bearingToDestination: Double): Double {
            val course = fix.bearingDeg ?: return fix.speedMps.toDouble()
            return fix.speedMps * cos(Math.toRadians(GeoUtils.angleDelta(course.toDouble(), bearingToDestination)))
        }

        /** @param vmg smoothed velocity made good, or null while stopped. */
        fun estimate(distanceMeters: Double, vmg: Double?): Estimate = when {
            vmg == null -> {
                val assumed = ASSUMED_SPEED_KNOTS / FormatUtils.MPS_TO_KNOTS
                Estimate((distanceMeters / assumed / 60).roundToInt().coerceAtLeast(0), assumed, assumed = true)
            }
            vmg < MIN_CLOSING_MPS -> Estimate(null, vmg, assumed = false)
            else -> Estimate((distanceMeters / vmg / 60).roundToInt().coerceAtLeast(0), vmg, assumed = false)
        }
    }
}
