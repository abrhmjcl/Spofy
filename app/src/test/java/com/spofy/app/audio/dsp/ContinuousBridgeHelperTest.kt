package com.spofy.app.audio.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ContinuousBridgeHelperTest {

    @Test
    fun dryBFramesWrittenScalesAccuratelyFrom44k1To48k() {
        assertEquals(0L, BridgeCatchupMath.dryBFramesWritten48k(9_999.0, 10_000))
        assertEquals(0L, BridgeCatchupMath.dryBFramesWritten48k(10_000.0, 10_000))
        // Exactly 1 second (44,100 frames @ 44.1 kHz) past clipStart => 48,000 frames @ 48 kHz.
        assertEquals(48_000L, BridgeCatchupMath.dryBFramesWritten48k(54_100.0, 10_000))
    }

    @Test
    fun equalPowerBlendStartsAtBridgeEndsAtLiveWithConstantEnergy() {
        val start = BridgeCatchupMath.equalPowerBlend(0.8f, 0.2f, 0, 720)
        val end = BridgeCatchupMath.equalPowerBlend(0.8f, 0.2f, 720, 720)
        assertTrue("Expected start near 0.8, got $start", abs(start - 0.8f) < 0.005f)
        assertTrue("Expected end near 0.2, got $end", abs(end - 0.2f) < 0.005f)
        // Equal-power midpoint: (0.707 + 0.707) * 0.5 = 0.707 for identical signals (no dip!)
        val mid = BridgeCatchupMath.equalPowerBlend(0.5f, 0.5f, 360, 720)
        assertTrue("Expected constant-power midpoint near 0.707, got $mid", abs(mid - 0.707f) < 0.01f)
    }

    @Test
    fun linearStereoSamplingInterpolatesAndClampsSafely() {
        val pcm = shortArrayOf(0, 0, 16_384, -16_384)
        val mid = BridgeCatchupMath.sampleLinearStereo(pcm, 2, 0.5)
        assertTrue(abs(mid.first - 0.25f) < 0.002f)
        assertTrue(abs(mid.second + 0.25f) < 0.002f)
        val clampedHigh = BridgeCatchupMath.sampleLinearStereo(pcm, 2, 99.0)
        assertTrue(abs(clampedHigh.first - 0.5f) < 0.002f)
    }
}
