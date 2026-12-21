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
        assertTrue(
            "Expected ~120.0 BPM (+/-3 BPM), got ${result.estimatedBpmTenths / 10f}",
            result.estimatedBpmTenths in 1170..1230
        )
    }

    @Test
    fun `cuepoint analyzer estimates 90 120 124 and 140 BPM within 3 BPM`() {
        val sr = 44_100
        val seconds = 8
        for (targetBpm in listOf(90, 120, 124, 140)) {
            val beatPeriodSamples = (sr * 60.0 / targetBpm).toInt()
            val stereo = FloatArray(sr * seconds * 2) { idx ->
                val frame = idx / 2
                val t = frame.toFloat() / sr
                val posInBeat = frame % beatPeriodSamples
                val env = if (posInBeat < 2200) 0.92f else 0.04f
                env * sin(2.0 * PI * 220.0 * t).toFloat()
            }
            val mono = CuepointBeatAnalyzer.downmixToMono22050(stereo, sr)
            val result = CuepointBeatAnalyzer.analyze(mono, seconds * 1000L)
            val estBpm = result.estimatedBpmTenths / 10f
            assertTrue(
                "Target $targetBpm BPM: expected within +/-3 BPM, got $estBpm",
                kotlin.math.abs(estBpm - targetBpm) <= 3.0f
            )
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    @Test
    fun `audio processor smooths gain back to unity instead of hard snapping`() {
        val processor = SpofyAudioProcessor()
        val format = androidx.media3.common.audio.AudioProcessor.AudioFormat(
            44_100,
            2,
            androidx.media3.common.C.ENCODING_PCM_FLOAT
        )
        processor.configure(format)
        processor.flush()
        // Drop loudness target to 0.5x linear (-6 dB) and run several blocks so smoothed gain converges down
        processor.setTrackLoudness(measuredLufs = -8.0f, peakLinear = 1.0f)
        processor.updateSettings(eqTenthsDb = listOf(0, 0, 0, 0, 0), loudnessNorm = true, dspBypass = false, vocalReductionPct = 0)
        val frames = 128
        fun feedConstantBlock(sampleVal: Float): FloatArray {
            val input = java.nio.ByteBuffer.allocateDirect(frames * 2 * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames * 2) input.putFloat(sampleVal)
            input.flip()
            processor.queueInput(input)
            val out = processor.output
            val result = FloatArray(out.remaining() / 4)
            var idx = 0
            while (out.hasRemaining()) {
                result[idx++] = out.float
            }
            return result
        }
        var lastBefore = FloatArray(0)
        repeat(15) { lastBefore = feedConstantBlock(0.5f) }
        val levelBeforeUnity = lastBefore.last()
        assertTrue("Expected attenuated level < 0.38f before returning to unity, got $levelBeforeUnity", levelBeforeUnity < 0.38f)

        // Now return target gain to unity (1.0f) — first block must ramp smoothly, NOT snap to 0.5f on frame 0
        processor.setTrackLoudness(measuredLufs = -14.0f, peakLinear = 0.5f)
        val transitionBlock = feedConstantBlock(0.5f)
        val firstSampleAfter = transitionBlock.first()
        val jump = kotlin.math.abs(firstSampleAfter - levelBeforeUnity)
        assertTrue(
            "Expected smooth return to unity (jump < 0.05f), got before=$levelBeforeUnity after=$firstSampleAfter jump=$jump",
            jump < 0.05f
        )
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
