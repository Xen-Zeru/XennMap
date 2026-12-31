package com.xennmap.domain

import com.xennmap.domain.usecase.CompassMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompassMathTest {
    @Test fun `declination converts magnetic to true and wraps`() {
        assertEquals(12.0, CompassMath.magneticToTrue(10.0, 2.0), 1e-9)
        assertEquals(1.0, CompassMath.magneticToTrue(359.0, 2.0), 1e-9)
        assertEquals(358.0, CompassMath.magneticToTrue(1.0, -3.0), 1e-9)
    }

    @Test fun `smoothing across north never swings through south`() {
        val smoother = CompassMath.Smoother(250.0)
        var out = smoother.update(358.0, 0)
        listOf(2.0, 358.0, 2.0, 358.0, 2.0).forEachIndexed { i, h -> out = smoother.update(h, (i + 1) * 60L) }
        val distanceFromNorth = minOf(out, 360 - out)
        assertTrue("smoothed $out should stay near north", distanceFromNorth < 3.0)
    }

    @Test fun `smoothing converges to a new steady heading`() {
        val smoother = CompassMath.Smoother(250.0)
        smoother.update(0.0, 0)
        var out = 0.0
        for (t in 1..40) out = smoother.update(90.0, t * 60L)
        assertEquals(90.0, out, 0.5)
    }

    @Test fun `publishes only meaningful changes`() {
        assertTrue(CompassMath.shouldPublish(null, 10.0))
        assertFalse(CompassMath.shouldPublish(10.0, 11.0))
        assertTrue(CompassMath.shouldPublish(359.0, 1.5))
    }

    @Test fun `shortest delta crosses north the short way`() {
        assertEquals(20.0, CompassMath.shortestDelta(350.0, 10.0), 1e-9)
        assertEquals(-20.0, CompassMath.shortestDelta(10.0, 350.0), 1e-9)
        assertEquals(90.0, CompassMath.shortestDelta(0.0, 90.0), 1e-9)
        assertEquals(0.0, CompassMath.shortestDelta(725.0, 5.0), 1e-9)
        assertEquals(180.0, CompassMath.shortestDelta(0.0, 180.0), 1e-9)
        assertEquals(180.0, CompassMath.shortestDelta(180.0, 0.0), 1e-9)
    }
}
