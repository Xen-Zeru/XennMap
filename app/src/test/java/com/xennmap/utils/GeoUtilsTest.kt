package com.xennmap.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class GeoUtilsTest {

    @Test fun `one degree of longitude on the equator matches the WGS-84 semi-major axis`() {
        assertEquals(111_319.4908, GeoUtils.distanceMeters(0.0, 0.0, 0.0, 1.0), 0.01)
    }

    @Test fun `one degree of latitude from the equator matches the WGS-84 meridian arc`() {
        assertEquals(110_574.389, GeoUtils.distanceMeters(0.0, 0.0, 1.0, 0.0), 0.5)
    }

    @Test fun `Vincenty reference geodesic Flinders Peak to Buninyong`() {
        val d = GeoUtils.distanceMeters(-37.95103342, 144.42486789, -37.65282114, 143.92649554)
        assertEquals(54_972.271, d, 0.01)
    }

    @Test fun `ellipsoidal distance differs from the sphere at Philippine latitudes`() {
        // Cebu City to Bantayan Island, north–south leg: the sphere overstates it.
        val ellipsoid = GeoUtils.distanceMeters(10.30, 123.90, 11.17, 123.72)
        val sphere = GeoUtils.haversine(10.30, 123.90, 11.17, 123.72)
        assert(sphere > ellipsoid) { "sphere $sphere should exceed ellipsoid $ellipsoid" }
        assert((sphere - ellipsoid) / ellipsoid in 0.001..0.007)
    }

    @Test fun `identical points and antimeridian crossing`() {
        assertEquals(0.0, GeoUtils.distanceMeters(11.0, 123.0, 11.0, 123.0), 0.0)
        assertEquals(22_263.898, GeoUtils.distanceMeters(0.0, 179.9, 0.0, -179.9), 0.02)
    }

    @Test fun `near-antipodal points fall back without NaN`() {
        val d = GeoUtils.distanceMeters(0.0, 0.0, 0.5, 179.7)
        assert(d.isFinite() && d > 19_900_000)
    }

    @Test fun `destination point 50 km out lands 50 km away on the same bearing`() {
        val (lat, lon) = GeoUtils.destinationPoint(14.0, 121.0, 0.0, 50_000.0)
        assertEquals(14.0 + 50_000.0 / 6_371_008.8 * 180.0 / Math.PI, lat, 1e-9)
        assertEquals(121.0, lon, 1e-9)
        for (bearing in listOf(0.0, 45.0, 137.5, 270.0)) {
            val (la, lo) = GeoUtils.destinationPoint(14.0, 121.0, bearing, 50_000.0)
            assertEquals(50_000.0, GeoUtils.haversine(14.0, 121.0, la, lo), 1.0)
            assertEquals(0.0, GeoUtils.angleDelta(bearing, GeoUtils.initialBearing(14.0, 121.0, la, lo)), 0.01)
        }
    }

    @Test fun `destination point wraps across the antimeridian`() {
        val (_, lon) = GeoUtils.destinationPoint(0.0, 179.9, 90.0, 50_000.0)
        assertEquals(-179.65, lon, 0.01)
    }

    @Test fun `initial bearing cardinal directions`() {
        assertEquals(0.0, GeoUtils.initialBearing(0.0, 0.0, 1.0, 0.0), 1e-9)
        assertEquals(90.0, GeoUtils.initialBearing(0.0, 0.0, 0.0, 1.0), 1e-9)
        assertEquals(180.0, GeoUtils.initialBearing(1.0, 0.0, 0.0, 0.0), 1e-9)
        assertEquals(270.0, GeoUtils.initialBearing(0.0, 1.0, 0.0, 0.0), 1e-9)
    }

    @Test fun `compass label wraps and accepts negative angles`() {
        assertEquals("N", GeoUtils.compassLabel(0.0))
        assertEquals("N", GeoUtils.compassLabel(359.0))
        assertEquals("N", GeoUtils.compassLabel(-5.0))
        assertEquals("NNW", GeoUtils.compassLabel(-20.0))
        assertEquals("E", GeoUtils.compassLabel(450.0))
        assertEquals("WNW", GeoUtils.compassLabel(292.5))
    }

    @Test fun `direction arrow is symmetric`() {
        assertEquals("↑", GeoUtils.directionArrow(10.0))
        assertEquals("↗", GeoUtils.directionArrow(67.4))   // ENE
        assertEquals("↖", GeoUtils.directionArrow(292.6))  // WNW mirrors ENE
        assertEquals("←", GeoUtils.directionArrow(270.0))
    }

    @Test fun `angle delta takes the short way round`() {
        assertEquals(2.0, GeoUtils.angleDelta(359.0, 1.0), 1e-9)
        assertEquals(-2.0, GeoUtils.angleDelta(1.0, 359.0), 1e-9)
        assertEquals(180.0, GeoUtils.angleDelta(0.0, 180.0), 1e-9)
    }

    @Test fun `coordinates format with a dot even in comma-decimal locales`() {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("11.1900° N, 123.8600° E", GeoUtils.formatCoordinate(11.19, 123.86))
            assertEquals("0°", GeoUtils.formatBearing(359.9))
        } finally {
            Locale.setDefault(saved)
        }
    }
}
