package com.xennmap.presentation

import com.xennmap.domain.model.SpeedUnit
import com.xennmap.presentation.map.MeasurePoint
import com.xennmap.presentation.map.Measurement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MeasurementTest {
    // One nautical mile due north along a meridian (≈1852 m on WGS-84 near 11°N is ~1843 m; use the computed distance).
    private val base = Measurement(a = MeasurePoint(11.0, 124.0), b = MeasurePoint(11.0 + 10.0 / 60.0, 124.0))

    @Test fun `planned speed in knots converts before computing duration`() {
        val d = base.distance!!
        val knots = base.copy(speed = "10", speedUnit = SpeedUnit.KNOTS)
        assertEquals(18.52, knots.speedKmh!!, 1e-9)
        assertEquals(d / (10 * 1852.0 / 3600.0) * 1000, knots.durationMillis!!.toDouble(), 1.0)
    }

    @Test fun `km per hour stays the default`() {
        val kmh = base.copy(speed = "18.52")
        val knots = base.copy(speed = "10", speedUnit = SpeedUnit.KNOTS)
        assertEquals(kmh.durationMillis!!.toDouble(), knots.durationMillis!!.toDouble(), 2.0)
    }

    @Test fun `invalid speeds give no duration in either unit`() {
        for (unit in SpeedUnit.entries) for (s in listOf("", "0", "-3", "abc")) {
            assertNull(base.copy(speed = s, speedUnit = unit).durationMillis)
        }
    }
}
