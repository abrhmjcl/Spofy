package com.spofy.app.audio.dsp

import com.spofy.app.audio.analysis.CuepointBeatAnalyzer
import com.spofy.app.data.db.CrossfadeCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class DspMathEngineTest {
    @Test
    fun `equal power crossfade preserves constant energy`() {
        for (i in 0..10) {
            val p = i / 10f
            val (gA, gB) = DspMathEngine.equalPowerGains(p)
            val energy = gA * gA + gB * gB
            assertEquals(1.0f, energy, 1e-4f)
        }
    }

    @Test
    fun `soft limiter caps worst-case dual-deck sum at -0_3 dBFS`() {
        val (outL, outR) = DspMathEngine.mixStereoPair(
            aL = 1.5f, aR = -1.5f,
            bL = 1.5f, bR = -1.5f,
            crossfaderPos = 0.5f,
            curve = CrossfadeCurve.EQUAL_POWER
        )
        assertTrue(kotlin.math.abs(outL) <= DspMathEngine.SOFT_LIMITER_CEILING)
        assertTrue(kotlin.math.abs(outR) <= DspMathEngine.SOFT_LIMITER_CEILING)
    }

    @Test
    fun `automix caps blend duration at 25 percent of shortest track and disables beatmatch out of bounds`() {
        val decision = DspMathEngine.computeAutomixDecision(
            requestedBlendSec = 16,
            trackADurationMs = 40_000L,
            trackBDurationMs = 190_000L,
            bpmA = 110f,
            bpmB = 145f // 110/145 = 0.758 < 0.85
        )
        assertEquals(10_000L, decision.effectiveBlendMs)
        assertFalse(decision.beatmatchActive)
        assertEquals(1.0f, decision.deckBTempoRatio, 1e-4f)
    }

    @Test
    fun `mono track bypasses mid-side vocal attenuation`() {
        val (l, r) = DspMathEngine.applyMidSideVocalAttenuation(
            left = 0.5f,
            right = 0.5f,
            reductionLevel = 1.0f,
            channels = 1
        )
        assertEquals(0.5f, l, 1e-5f)
        assertEquals(0.5f, r, 1e-5f)
    }

    @Test
    fun `cuepoint analyzer downmixes to 22050 Hz mono and estimates BPM`() {
        val sr = 44_100
        val seconds = 4
        val stereo = FloatArray(sr * seconds * 2) { idx ->
            val frame = idx / 2
            val t = frame.toFloat() / sr
            // 120 BPM = 2 Hz pulse
            val env = if ((frame % (sr / 2)) < 2000) 0.9f else 0.05f
            env * sin(2.0 * PI * 440.0 * t).toFloat()
        }
        val mono = CuepointBeatAnalyzer.downmixToMono22050(stereo, sr)
        assertEquals(22_050 * seconds, mono.size)
        val result = CuepointBeatAnalyzer.analyze(mono, seconds * 1000L)
        assertTrue(result.estimatedBpmTenths in 700..1750)
    }

    @Test
    fun `bass swap low shelf swaps across 0_35 to 0_65 crossfader window`() {
        val (leftA, leftB) = DspMathEngine.bassSwapLowShelfDb(0.20f)
        assertEquals(0f, leftA, 1e-4f)
        assertEquals(-24f, leftB, 1e-4f)

        val (midA, midB) = DspMathEngine.bassSwapLowShelfDb(0.50f)
        assertEquals(-12f, midA, 1e-3f)
        assertEquals(-12f, midB, 1e-3f)

        val (rightA, rightB) = DspMathEngine.bassSwapLowShelfDb(0.80f)
        assertEquals(-24f, rightA, 1e-4f)
        assertEquals(0f, rightB, 1e-4f)
    }

    @Test
    fun `non-finite inputs are sanitized to prevent NaN poisoning and clipping spikes`() {
        assertEquals(0f, DspMathEngine.applySoftLimiter(Float.NaN), 1e-6f)
        assertEquals(0f, DspMathEngine.applySoftLimiter(Float.POSITIVE_INFINITY), 1e-6f)
        assertEquals(0f, DspMathEngine.applySoftLimiter(Float.NEGATIVE_INFINITY), 1e-6f)

        val (gA, gB) = DspMathEngine.equalPowerGains(Float.NaN)
        assertTrue(gA.isFinite() && gB.isFinite())

        val (l, r) = DspMathEngine.applyMidSideVocalAttenuation(Float.NaN, Float.POSITIVE_INFINITY, Float.NaN, 2)
        assertEquals(0f, l, 1e-6f)
        assertEquals(0f, r, 1e-6f)

        assertEquals(1f, DspMathEngine.computeNormalizeGainLinear(Float.NaN, 1f), 1e-6f)
        assertTrue(DspMathEngine.computeNormalizeGainLinear(-18f, Float.NaN).isFinite())

        val (mixL, mixR) = DspMathEngine.mixStereoPair(
            aL = 0.8f,
            aR = -0.8f,
            bL = 0.6f,
            bR = -0.6f,
            crossfaderPos = Float.NaN,
            curve = CrossfadeCurve.LINEAR
        )
        assertTrue("mixStereoPair(NaN) must produce finite outputs", mixL.isFinite() && mixR.isFinite())
        assertTrue(kotlin.math.abs(mixL) <= DspMathEngine.SOFT_LIMITER_CEILING)
        assertTrue(kotlin.math.abs(mixR) <= DspMathEngine.SOFT_LIMITER_CEILING)
    }

    @Test
    fun `cuepoint analyzer resamples 48 kHz accurately to 22050 Hz`() {
        val sr = 48_000
        val seconds = 2
        val stereo = FloatArray(sr * seconds * 2) { 0.25f }
        val mono = CuepointBeatAnalyzer.downmixToMono22050(stereo, sr)
        val expected = (sr * seconds) * 22_050L / sr
        assertTrue("Expected ~$expected samples, got ${mono.size}", kotlin.math.abs(mono.size - expected) <= 2)
    }
}
