package com.royalshield.app.ui.orb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GoldenOrbMathTest {

    @Test
    fun particleDistributionAndCanvasMatchOrbeHtml() {
        assertEquals(96, GoldenOrbMath.LAT_STEPS)
        assertEquals(192, GoldenOrbMath.LON_STEPS)
        assertEquals(18_432, GoldenOrbMath.PARTICLE_COUNT)
        assertEquals(660.0, GoldenOrbMath.VIEW_EXTENT, 0.0)
        assertEquals(8.0, GoldenOrbMath.CYCLE_SECONDS, 0.0)
    }

    @Test
    fun radialDeformationAndBrightnessArePeriodicOverEightSecondCycle() {
        val x = 0.42
        val y = -0.31
        val z = 0.85

        val r0 = GoldenOrbMath.radialDeformation(x, y, z, GoldenOrbMath.phaseForSeconds(0.0))
        val r8 = GoldenOrbMath.radialDeformation(x, y, z, GoldenOrbMath.phaseForSeconds(8.0))
        assertEquals(r0, r8, 1e-9)

        val l0 = GoldenOrbMath.brightness(x, y, z, GoldenOrbMath.phaseForSeconds(0.0))
        val l8 = GoldenOrbMath.brightness(x, y, z, GoldenOrbMath.phaseForSeconds(8.0))
        assertEquals(l0, l8, 1e-9)
    }

    @Test
    fun radialDeformationChangesSmoothlyAcrossSampleSeconds() {
        val x = 0.5
        val y = 0.5
        val z = 0.7071
        val samples = listOf(0.0, 2.0, 4.0, 6.0).map { sec ->
            GoldenOrbMath.radialDeformation(x, y, z, GoldenOrbMath.phaseForSeconds(sec))
        }
        assertTrue(samples.all { it in 170.0..305.0 })
        assertTrue(abs(samples[0] - samples[1]) > 1.0)
        assertTrue(abs(samples[1] - samples[2]) > 1.0)
        assertTrue(abs(samples[2] - samples[3]) > 1.0)
    }

    @Test
    fun colorRampDepthAlphaRadiusAndLevitationMatchOrbeHtml() {
        val low = GoldenOrbMath.colorRgb(0)
        val high = GoldenOrbMath.colorRgb(15)
        assertEquals(1.0, low.first, 1e-9)
        assertEquals(136.0 / 255.0, low.second, 1e-9)
        assertEquals(15.0 / 255.0, low.third, 1e-9)
        assertEquals(241.0 / 255.0, high.second, 1e-9)
        assertEquals((15.0 + 225.0 * 0.63) / 255.0, high.third, 1e-9)

        assertEquals(0.105, GoldenOrbMath.particleAlpha(-0.2), 1e-9)
        assertEquals(0.99, GoldenOrbMath.particleAlpha(1.0), 1e-9)
        assertEquals(1.43, GoldenOrbMath.particleRadius(-0.2), 1e-9)
        assertEquals(2.25, GoldenOrbMath.particleRadius(1.0), 1e-9)

        assertEquals(0.0, GoldenOrbMath.levitationY(GoldenOrbMath.phaseForSeconds(0.0)), 1e-9)
        assertEquals(10.0, GoldenOrbMath.levitationY(GoldenOrbMath.phaseForSeconds(2.0)), 1e-9)
        assertEquals(0.0, GoldenOrbMath.levitationY(GoldenOrbMath.phaseForSeconds(4.0)), 1e-9)
        assertEquals(-10.0, GoldenOrbMath.levitationY(GoldenOrbMath.phaseForSeconds(6.0)), 1e-9)
    }
}
