package com.xennmap.domain

import com.xennmap.domain.model.GpsFix
import com.xennmap.domain.model.PlaceCategory
import com.xennmap.domain.model.SavedPlace
import com.xennmap.domain.usecase.PlanNavigationUseCase
import com.xennmap.utils.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationMathTest {
    private val destination = SavedPlace(id = 1, name = "Dock", latitude = 11.10, longitude = 123.86,
        category = PlaceCategory.DOCK, createdAt = 0, updatedAt = 0)

    private fun fix(speed: Float, course: Float?, t: Long = 1_000) = GpsFix(11.19, 123.86, 5f, speed, course, t)

    @Test fun `heading straight at the destination uses full speed`() {
        val plan = PlanNavigationUseCase()(fix(5f, 180f), destination)!!
        assertFalse(plan.etaAssumed)
        assertEquals(5f, plan.speedUsedMps, 0.01f)
        assertEquals((plan.distanceMeters / 5 / 60).toInt().toFloat(), plan.etaMinutes!!.toFloat(), 1f)
    }

    @Test fun `heading away gives no ETA`() {
        val plan = PlanNavigationUseCase()(fix(5f, 0f), destination)!!
        assertNull(plan.etaMinutes)
        assertEquals("—", FormatUtils.eta(plan.etaMinutes, plan.etaAssumed))
    }

    @Test fun `crossing at 60 degrees closes at half speed`() {
        assertEquals(2.5, PlanNavigationUseCase.velocityMadeGood(fix(5f, 120f), 180.0), 1e-6)
    }

    @Test fun `stopped boat falls back to the assumed 8 knots and says so`() {
        val plan = PlanNavigationUseCase()(fix(0.1f, null), destination)!!
        assertTrue(plan.etaAssumed)
        val text = FormatUtils.eta(plan.etaMinutes, plan.etaAssumed)
        assertTrue(text.startsWith("~") && !text.contains("kn"))
    }

    @Test fun `ETA is smoothed against a single speed spike`() {
        val planner = PlanNavigationUseCase()
        repeat(30) { planner(fix(4f, 180f, 1_000L + it * 1_000), destination) }
        val spiked = planner(fix(20f, 180f, 31_000), destination)!!
        assertTrue("smoothed speed ${spiked.speedUsedMps} should stay near 4 m/s", spiked.speedUsedMps < 6f)
    }

    @Test fun `previewing another place does not reset the active route smoothing`() {
        val planner = PlanNavigationUseCase()
        val other = destination.copy(id = 2, name = "Reef", latitude = 11.30)
        repeat(30) {
            planner(fix(4f, 180f, 1_000L + it * 1_000), destination)
            planner(fix(4f, 180f, 1_000L + it * 1_000), other)
        }
        val spiked = planner(fix(20f, 180f, 31_000), destination)!!
        assertTrue("smoothed speed ${spiked.speedUsedMps} should stay near 4 m/s", spiked.speedUsedMps < 6f)
    }

    @Test fun `ETA formatting uses hours and days`() {
        assertEquals("45 min", FormatUtils.eta(45))
        assertEquals("7 h 10 min", FormatUtils.eta(430))
        assertEquals("2 h", FormatUtils.eta(120))
        assertEquals("1 d 2 h", FormatUtils.eta(1_560))
        assertEquals("—", FormatUtils.eta(null))
    }

    @Test fun `unit conversions`() {
        assertEquals("10.0 kn", FormatUtils.speed((10 / FormatUtils.MPS_TO_KNOTS).toFloat(), com.xennmap.domain.model.SpeedUnit.KNOTS))
        assertEquals("36.0 km/h", FormatUtils.speed(10f, com.xennmap.domain.model.SpeedUnit.KILOMETERS_PER_HOUR))
        assertEquals("33 ft", FormatUtils.depth(10.0, com.xennmap.domain.model.DepthUnit.FEET))
        assertEquals("5.5 fm", FormatUtils.depth(10.0, com.xennmap.domain.model.DepthUnit.FATHOMS))
        assertEquals("1.00 nmi", FormatUtils.distance(1852.0, com.xennmap.domain.model.DistanceUnit.NAUTICAL_MILES))
        assertEquals("1.0 km", FormatUtils.distance(999.6, com.xennmap.domain.model.DistanceUnit.KILOMETERS))
        assertEquals("999 m", FormatUtils.distance(999.4, com.xennmap.domain.model.DistanceUnit.KILOMETERS))
    }
}
