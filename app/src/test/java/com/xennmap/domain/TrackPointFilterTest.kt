package com.xennmap.domain

import com.xennmap.domain.usecase.TrackPointFilter
import com.xennmap.domain.usecase.TrackPointFilter.Decision
import com.xennmap.domain.usecase.TrackPointFilter.Reason
import com.xennmap.domain.usecase.TrackPointFilter.Sample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sqrt

class TrackPointFilterTest {
    private val baseLat = 11.19
    private val baseLon = 123.86
    private val metersPerDegLat = 110_600.0
    private val metersPerDegLon = 111_320.0 * cos(Math.toRadians(baseLat))

    private fun at(northM: Double, eastM: Double, accuracy: Float) =
        Sample(baseLat + northM / metersPerDegLat, baseLon + eastM / metersPerDegLon, accuracy)

    /** Records like SessionCoordinator: distance accumulates from the last accepted point. */
    private fun record(samples: List<Sample>, intervalMs: Long, filter: (Sample?, Sample) -> Decision): Double {
        var last: Sample? = null
        var total = 0.0
        samples.forEach { s ->
            when (val d = filter(last, s)) {
                is Decision.Accept -> { total += d.distanceDelta; last = s }
                is Decision.Reject -> Unit
            }
        }
        return total
    }

    /** Realistic GPS wander: correlated (AR(1)) error, ~60 s time constant, ~7 m per axis. */
    private fun anchoredDrift(fixes: Int, stepMs: Long, accuracy: Float, seed: Long): List<Sample> {
        val random = Random(seed)
        val phi = exp(-stepMs / 60_000.0)
        val sigma = 7.0
        val innovation = sigma * sqrt(1 - phi * phi)
        var n = 0.0; var e = 0.0
        return List(fixes) {
            n = phi * n + innovation * random.nextGaussian()
            e = phi * e + innovation * random.nextGaussian()
            at(n, e, accuracy)
        }
    }

    @Test fun `two hours at anchor adds almost no distance`() {
        val samples = anchoredDrift(fixes = 2 * 3600 / 3, stepMs = 3_000, accuracy = 15f, seed = 42)
        val filter = TrackPointFilter()
        val filtered = record(samples, 3_000) { prev, next -> filter.evaluate(prev, next, 3_000, 3_000) }
        // The previous rule (accept any 4 m step) for comparison.
        val legacy = record(samples, 3_000) { prev, next ->
            if (prev == null) Decision.Accept(0.0) else {
                val d = com.xennmap.utils.GeoUtils.distanceMeters(prev.latitude, prev.longitude, next.latitude, next.longitude)
                if (d >= 4.0) Decision.Accept(d) else Decision.Reject(Reason.TOO_CLOSE)
            }
        }
        assertTrue("filtered anchor drift $filtered m should be < 60 m", filtered < 60.0)
        assertTrue("legacy rule should show the phantom-distance bug ($legacy m)", legacy > 1_000.0)
    }

    @Test fun `straight run at 3 mps is measured within 2 percent`() {
        val random = Random(7)
        val samples = List(201) { i -> at(3.0 * 3 * i + random.nextGaussian() * 2, random.nextGaussian() * 2, 5f) }
        val filter = TrackPointFilter()
        val total = record(samples, 3_000) { prev, next -> filter.evaluate(prev, next, 3_000, 3_000) }
        assertEquals(1_800.0, total, 36.0)
    }

    @Test fun `poor accuracy fixes are rejected`() {
        val d = TrackPointFilter().evaluate(at(0.0, 0.0, 5f), at(100.0, 0.0, 45f), 10_000, 3_000)
        assertEquals(Decision.Reject(Reason.POOR_ACCURACY), d)
    }

    @Test fun `first fix starts a segment with zero distance`() {
        assertEquals(Decision.Accept(0.0), TrackPointFilter().evaluate(null, at(0.0, 0.0, 5f), 0, 3_000))
    }

    @Test fun `fixes inside the interval are rejected`() {
        val d = TrackPointFilter().evaluate(at(0.0, 0.0, 5f), at(50.0, 0.0, 5f), 1_000, 3_000)
        assertEquals(Decision.Reject(Reason.TOO_SOON), d)
    }

    @Test fun `step must exceed the combined accuracy radii`() {
        val filter = TrackPointFilter()
        assertEquals(Decision.Reject(Reason.TOO_CLOSE), filter.evaluate(at(0.0, 0.0, 10f), at(18.0, 0.0, 10f), 10_000, 3_000))
        assertTrue(filter.evaluate(at(0.0, 0.0, 10f), at(22.0, 0.0, 10f), 10_000, 3_000) is Decision.Accept)
        // Good fixes still use the 4 m floor.
        assertTrue(filter.evaluate(at(0.0, 0.0, 1f), at(5.0, 0.0, 1f), 10_000, 3_000) is Decision.Accept)
    }

    @Test fun `moving boats keep tighter spacing so turns are not cut`() {
        val filter = TrackPointFilter()
        // 10 m accuracy each: stopped needs 20 m, moving at 3 m/s needs only 10 m.
        assertEquals(Decision.Reject(Reason.TOO_CLOSE), filter.evaluate(at(0.0, 0.0, 10f), at(12.0, 0.0, 10f), 1_000, 1_000))
        assertTrue(filter.evaluate(at(0.0, 0.0, 10f), at(12.0, 0.0, 10f).copy(speedMps = 3f), 1_000, 1_000) is Decision.Accept)
        assertEquals(Decision.Reject(Reason.TOO_CLOSE), filter.evaluate(at(0.0, 0.0, 10f), at(8.0, 0.0, 10f).copy(speedMps = 3f), 1_000, 1_000))
    }

    @Test fun `a 90 degree turn at 1 second fixes keeps its corner`() {
        val filter = TrackPointFilter()
        // 4 m/s east for 30 s, then north for 30 s, 6 m accuracy, Doppler speed reported.
        val path = List(31) { at(0.0, 4.0 * it, 6f).copy(speedMps = 4f) } + List(30) { at(4.0 * (it + 1), 120.0, 6f).copy(speedMps = 4f) }
        var last: TrackPointFilter.Sample? = null
        val kept = mutableListOf<TrackPointFilter.Sample>()
        path.forEach { p -> if (filter.evaluate(last, p, 1_000, 1_000) is Decision.Accept) { kept += p; last = p } }
        // Corner point (120 m east, 0 north) must be within 8 m of a kept point.
        val c = path[30]
        val corner = kept.minOf { com.xennmap.utils.GeoUtils.distanceMeters(c.latitude, c.longitude, it.latitude, it.longitude) }
        assertTrue("corner missed by $corner m", corner <= 8.0)
    }

    @Test fun `a single GPS spike is rejected and does not stall recording`() {
        val filter = TrackPointFilter()
        val anchor = at(0.0, 0.0, 5f)
        assertEquals(Decision.Reject(Reason.IMPLAUSIBLE_JUMP), filter.evaluate(anchor, at(500.0, 0.0, 5f), 3_000, 3_000))
        assertTrue(filter.evaluate(anchor, at(30.0, 0.0, 5f), 6_000, 3_000) is Decision.Accept)
    }

    @Test fun `repeated jumps re-anchor as a new zero-distance segment`() {
        val filter = TrackPointFilter()
        val badAnchor = at(0.0, 0.0, 5f)
        repeat(TrackPointFilter.MAX_CONSECUTIVE_JUMPS - 1) {
            assertTrue(filter.evaluate(badAnchor, at(2_000.0, 0.0, 5f), 3_000, 3_000) is Decision.Reject)
        }
        assertEquals(Decision.Accept(0.0, newSegment = true), filter.evaluate(badAnchor, at(2_000.0, 0.0, 5f), 3_000, 3_000))
    }
}
