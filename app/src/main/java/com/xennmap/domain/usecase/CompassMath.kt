package com.xennmap.domain.usecase

import com.xennmap.utils.GeoUtils
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Pure helpers for turning noisy magnetic azimuths into a steady true heading. */
object CompassMath {

    /** True heading = magnetic heading + declination (east positive). */
    fun magneticToTrue(magneticDeg: Double, declinationDeg: Double): Double =
        GeoUtils.normalizeDegrees(magneticDeg + declinationDeg)

    /**
     * Circular (wrap-aware) exponential smoothing. Averaging 359° and 1° gives 0°,
     * never 180°. [timeConstantMillis] is how quickly the result follows the sensor.
     */
    class Smoother(private val timeConstantMillis: Double = 250.0) {
        private var sinSum = 0.0
        private var cosSum = 0.0
        private var lastMillis = -1L

        fun update(headingDeg: Double, nowMillis: Long): Double {
            val rad = Math.toRadians(headingDeg)
            if (lastMillis < 0) {
                sinSum = sin(rad); cosSum = cos(rad)
            } else {
                val dt = (nowMillis - lastMillis).coerceAtLeast(0).toDouble()
                val alpha = 1 - exp(-dt / timeConstantMillis)
                sinSum += alpha * (sin(rad) - sinSum)
                cosSum += alpha * (cos(rad) - cosSum)
            }
            lastMillis = nowMillis
            return GeoUtils.normalizeDegrees(Math.toDegrees(atan2(sinSum, cosSum)))
        }

        fun reset() { lastMillis = -1L }
    }

    /** True when [next] differs from [published] enough to be worth redrawing. */
    fun shouldPublish(published: Double?, next: Double, minChangeDeg: Double = 2.0): Boolean =
        published == null || abs(GeoUtils.angleDelta(published, next)) >= minChangeDeg
}
