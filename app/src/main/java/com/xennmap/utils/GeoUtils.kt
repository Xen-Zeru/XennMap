package com.xennmap.utils

import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Geodesy helpers for marine navigation.
 *
 * Distances use the WGS-84 ellipsoid (Vincenty inverse formula), the same
 * datum as GPS. A spherical (haversine) model overstates north–south distances
 * by ~0.5 % at Philippine latitudes; Vincenty is accurate to millimetres.
 */
object GeoUtils {

    /** Mean earth radius, used only for the spherical fallback and pixel scales. */
    private const val EARTH_RADIUS_M = 6_371_008.8

    // WGS-84 ellipsoid
    private const val WGS84_A = 6_378_137.0
    private const val WGS84_F = 1 / 298.257223563
    private const val WGS84_B = WGS84_A * (1 - WGS84_F)

    /** Ellipsoidal (WGS-84) distance in metres between two coordinates. */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        if (lat1 == lat2 && lon1 == lon2) return 0.0
        return vincenty(lat1, lon1, lat2, lon2) ?: haversine(lat1, lon1, lat2, lon2)
    }

    /** Spherical great-circle distance; fallback for near-antipodal points where Vincenty diverges. */
    fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = (sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)).coerceIn(0.0, 1.0)
        return 2 * EARTH_RADIUS_M * atan2(sqrt(a), sqrt(1 - a))
    }

    private fun vincenty(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double? {
        val l = Math.toRadians(normalizeLongitudeDelta(lon2 - lon1))
        val u1 = atan((1 - WGS84_F) * tan(Math.toRadians(lat1)))
        val u2 = atan((1 - WGS84_F) * tan(Math.toRadians(lat2)))
        val sinU1 = sin(u1); val cosU1 = cos(u1)
        val sinU2 = sin(u2); val cosU2 = cos(u2)
        var lambda = l
        repeat(200) {
            val sinLambda = sin(lambda); val cosLambda = cos(lambda)
            val sinSigma = sqrt(
                (cosU2 * sinLambda) * (cosU2 * sinLambda) +
                    (cosU1 * sinU2 - sinU1 * cosU2 * cosLambda) * (cosU1 * sinU2 - sinU1 * cosU2 * cosLambda)
            )
            if (sinSigma == 0.0) return 0.0
            val cosSigma = sinU1 * sinU2 + cosU1 * cosU2 * cosLambda
            val sigma = atan2(sinSigma, cosSigma)
            val sinAlpha = cosU1 * cosU2 * sinLambda / sinSigma
            val cosSqAlpha = 1 - sinAlpha * sinAlpha
            val cos2SigmaM = if (cosSqAlpha != 0.0) cosSigma - 2 * sinU1 * sinU2 / cosSqAlpha else 0.0
            val c = WGS84_F / 16 * cosSqAlpha * (4 + WGS84_F * (4 - 3 * cosSqAlpha))
            val previous = lambda
            lambda = l + (1 - c) * WGS84_F * sinAlpha *
                (sigma + c * sinSigma * (cos2SigmaM + c * cosSigma * (-1 + 2 * cos2SigmaM * cos2SigmaM)))
            if (abs(lambda - previous) < 1e-12) {
                val uSq = cosSqAlpha * (WGS84_A * WGS84_A - WGS84_B * WGS84_B) / (WGS84_B * WGS84_B)
                val a = 1 + uSq / 16384 * (4096 + uSq * (-768 + uSq * (320 - 175 * uSq)))
                val b = uSq / 1024 * (256 + uSq * (-128 + uSq * (74 - 47 * uSq)))
                val deltaSigma = b * sinSigma * (cos2SigmaM + b / 4 * (cosSigma * (-1 + 2 * cos2SigmaM * cos2SigmaM) -
                    b / 6 * cos2SigmaM * (-3 + 4 * sinSigma * sinSigma) * (-3 + 4 * cos2SigmaM * cos2SigmaM)))
                return WGS84_B * a * (sigma - deltaSigma)
            }
        }
        return null
    }

    private fun normalizeLongitudeDelta(delta: Double): Double {
        var d = delta % 360.0
        if (d > 180) d -= 360
        if (d < -180) d += 360
        return d
    }

    /** Initial bearing from point 1 to point 2, degrees clockwise from true north [0..360). */
    fun initialBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val lat1Rad = Math.toRadians(lat1)
        val lat2Rad = Math.toRadians(lat2)
        val dLonRad = Math.toRadians(lon2 - lon1)
        val y = sin(dLonRad) * cos(lat2Rad)
        val x = cos(lat1Rad) * sin(lat2Rad) - sin(lat1Rad) * cos(lat2Rad) * cos(dLonRad)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    /**
     * Point reached by travelling [distanceMeters] from (lat, lon) along the great circle
     * that starts at [bearingDeg] (true). Returns (latitude, longitude).
     */
    fun destinationPoint(lat: Double, lon: Double, bearingDeg: Double, distanceMeters: Double): Pair<Double, Double> {
        val delta = distanceMeters / EARTH_RADIUS_M
        val theta = Math.toRadians(bearingDeg)
        val phi1 = Math.toRadians(lat)
        val lambda1 = Math.toRadians(lon)
        val sinPhi2 = sin(phi1) * cos(delta) + cos(phi1) * sin(delta) * cos(theta)
        val phi2 = kotlin.math.asin(sinPhi2.coerceIn(-1.0, 1.0))
        val lambda2 = lambda1 + atan2(sin(theta) * sin(delta) * cos(phi1), cos(delta) - sin(phi1) * sinPhi2)
        val lon2 = ((Math.toDegrees(lambda2) + 540.0) % 360.0) - 180.0
        return Math.toDegrees(phi2) to lon2
    }

    /** Normalises any angle to [0, 360). */
    fun normalizeDegrees(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    /** Signed smallest difference `to - from` in degrees, in (-180, 180]. */
    fun angleDelta(from: Double, to: Double): Double {
        val d = normalizeDegrees(to - from)
        return if (d > 180.0) d - 360.0 else d
    }

    private val COMPASS_POINTS = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")

    fun compassLabel(bearingDeg: Double): String {
        val index = (normalizeDegrees(bearingDeg) / 22.5).roundToInt().mod(16)
        return COMPASS_POINTS[index]
    }

    /** Arrow glyph pointing toward a bearing, using the 8 nearest principal directions. */
    fun directionArrow(bearingDeg: Double): String {
        val arrows = listOf("↑", "↗", "→", "↘", "↓", "↙", "←", "↖")
        return arrows[(normalizeDegrees(bearingDeg) / 45.0).roundToInt().mod(8)]
    }

    /** Ground resolution in meters per device-independent pixel at the given latitude/zoom. */
    fun metersPerPixel(latitudeDeg: Double, zoom: Double): Double {
        val lat = latitudeDeg.coerceIn(-85.0, 85.0)
        return 156_543.03392 * cos(Math.toRadians(lat)) / Math.pow(2.0, zoom)
    }

    fun formatLatitude(latitude: Double, decimals: Int = 4): String {
        val hemi = if (latitude >= 0) "N" else "S"
        return String.format(Locale.US, "%.${decimals}f° %s", abs(latitude), hemi)
    }

    fun formatLongitude(longitude: Double, decimals: Int = 4): String {
        val hemi = if (longitude >= 0) "E" else "W"
        return String.format(Locale.US, "%.${decimals}f° %s", abs(longitude), hemi)
    }

    /** One consistent "lat, lon" coordinate string used across every screen. */
    fun formatCoordinate(latitude: Double, longitude: Double, decimals: Int = 4): String =
        "${formatLatitude(latitude, decimals)}, ${formatLongitude(longitude, decimals)}"

    fun formatBearing(bearingDeg: Double): String = "${bearingDeg.roundToInt().mod(360)}°"
}
