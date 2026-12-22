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
    fun `automix caps blend duration at 15 percent of shortest track and disables beatmatch out of bounds`() {
        val decision = DspMathEngine.computeAutomixDecision(
            requestedBlendSec = 16,
            trackADurationMs = 40_000L,
            trackBDurationMs = 190_000L,
            bpmA = 110f,
            bpmB = 145f // 110/145 = 0.758 < 0.85
        )
        assertEquals(6_000L, decision.effectiveBlendMs)
        assertFalse(decision.beatmatchActive)
        assertEquals(1.0f, decision.deckBTempoRatio, 1e-4f)

        val nanDecision = DspMathEngine.computeAutomixDecision(
            requestedBlendSec = 12,
            trackADurationMs = 100_000L,
            trackBDurationMs = 100_000L,
            bpmA = Float.NaN,
            bpmB = 120f
        )
        assertEquals(12_000L, nanDecision.effectiveBlendMs)
        assertFalse(nanDecision.beatmatchActive)
        assertEquals(1.0f, nanDecision.deckBTempoRatio, 1e-4f)
    }

    @Test
    fun `soft limiter uses smooth tanh knee instead of hard clipping`() {
        // Transparent linear pass-through below knee
        assertEquals(0.5f, DspMathEngine.applySoftLimiter(0.5f), 1e-6f)
        assertEquals(-0.65f, DspMathEngine.applySoftLimiter(-0.65f), 1e-6f)

        // C1 continuity across knee
        val eps = 0.001f
        val below = DspMathEngine.applySoftLimiter(DspMathEngine.SOFT_LIMITER_KNEE - eps)
        val above = DspMathEngine.applySoftLimiter(DspMathEngine.SOFT_LIMITER_KNEE + eps)
        assertTrue("Discontinuity at soft-limiter knee: below=$below above=$above", kotlin.math.abs(above - below) < 0.003f)

        // Strictly monotonic soft compression above threshold (unlike hard clipping!)
        val midOver = DspMathEngine.applySoftLimiter(0.95f)
        val heavyOver = DspMathEngine.applySoftLimiter(1.4f)
        val extremeOver = DspMathEngine.applySoftLimiter(4.0f)
        assertTrue("Expected smooth compression above knee: $midOver < $heavyOver < $extremeOver", midOver < heavyOver && heavyOver < extremeOver)
        assertTrue("Expected output <= SOFT_LIMITER_CEILING", extremeOver <= DspMathEngine.SOFT_LIMITER_CEILING)
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    @Test
    fun `audio processor ReplayGain smoothing is time-based across different block sizes`() {
        fun runWithBlockSize(blockFrames: Int, numBlocks: Int): Float {
            val proc = SpofyAudioProcessor()
            val fmt = androidx.media3.common.audio.AudioProcessor.AudioFormat(
                44_100,
                2,
                androidx.media3.common.C.ENCODING_PCM_FLOAT
            )
            proc.configure(fmt)
            proc.flush()
            proc.setTrackLoudness(measuredLufs = -8.0f, peakLinear = 1.0f)
            proc.updateSettings(eqTenthsDb = listOf(0, 0, 0, 0, 0), loudnessNorm = true, dspBypass = false, vocalReductionPct = 0)
            var last = 1f
            repeat(numBlocks) {
                val input = java.nio.ByteBuffer.allocateDirect(blockFrames * 2 * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                repeat(blockFrames * 2) { input.putFloat(0.5f) }
                input.flip()
                proc.queueInput(input)
                val out = proc.output
                while (out.hasRemaining()) {
                    last = out.float
                }
            }
            return last
        }

        // Same elapsed duration (512 frames = 11.6 ms): 4 x 128 frames vs 1 x 512 frames
        val smallBlocksEnd = runWithBlockSize(blockFrames = 128, numBlocks = 4)
        val largeBlockEnd = runWithBlockSize(blockFrames = 512, numBlocks = 1)
        val diff = kotlin.math.abs(smallBlocksEnd - largeBlockEnd)
        assertTrue(
            "Expected time-based ReplayGain convergence regardless of block size (small=$smallBlocksEnd, large=$largeBlockEnd, diff=$diff)",
            diff < 0.04f
        )
    }

    @Test
    fun `cuepoint analyzer anti-aliased pcm16 stereo to mono 22050 preserves BPM`() {
        val sr = 44_100
        val seconds = 6
        val targetBpm = 124
        val beatPeriod = (sr * 60.0 / targetBpm).toInt()
        val stereo16 = ShortArray(sr * seconds * 2) { idx ->
            val frame = idx / 2
            val t = frame.toDouble() / sr
            val env = if (frame % beatPeriod < 2200) 0.90 else 0.04
            (env * sin(2.0 * PI * 220.0 * t) * 28_000.0).toInt().toShort()
        }
        val mono = CuepointBeatAnalyzer.downmixPcm16StereoToMono22050(stereo16)
        assertEquals((sr * seconds) / 2, mono.size)
        val result = CuepointBeatAnalyzer.analyze(mono, seconds * 1000L)
        assertTrue(
            "Expected ~124 BPM (+/-3), got ${result.estimatedBpmTenths / 10f}",
            kotlin.math.abs(result.estimatedBpmTenths / 10f - targetBpm) <= 3.0f
        )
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

    @Test
    fun `cuepoint analyzer scores beatGridConfidence high for rhythmic pulse and low for flat or random noise`() {
        val sr = CuepointBeatAnalyzer.ANALYSIS_SAMPLE_RATE
        // Short & silent inputs must return 0f confidence
        assertEquals(0f, CuepointBeatAnalyzer.analyze(FloatArray(1_000) { 0.2f }, 50L).beatGridConfidence, 1e-6f)
        assertEquals(0f, CuepointBeatAnalyzer.analyze(FloatArray(sr * 4), 4_000L).beatGridConfidence, 1e-6f)

        // Flat steady sine wave (no onset energy flux) must score below threshold
        val flatSine = FloatArray(sr * 6) { i ->
            (0.5 * sin(2.0 * PI * 440.0 * i / sr)).toFloat()
        }
        val flatConf = CuepointBeatAnalyzer.analyze(flatSine, 6_000L).beatGridConfidence
        assertTrue(
            "Expected flat sine confidence < ${CuepointBeatAnalyzer.MIN_CONFIDENT_BEATGRID}, got $flatConf",
            flatConf < CuepointBeatAnalyzer.MIN_CONFIDENT_BEATGRID
        )

        // Unstructured deterministic white noise must score below threshold
        val rng = kotlin.random.Random(42)
        val noise = FloatArray(sr * 6) { (rng.nextFloat() * 2f - 1f) * 0.5f }
        val noiseConf = CuepointBeatAnalyzer.analyze(noise, 6_000L).beatGridConfidence
        assertTrue(
            "Expected unstructured noise confidence < ${CuepointBeatAnalyzer.MIN_CONFIDENT_BEATGRID}, got $noiseConf",
            noiseConf < CuepointBeatAnalyzer.MIN_CONFIDENT_BEATGRID
        )

        // Steady 120 BPM rhythmic pulse must score high (>= 0.55f)
        val beatPeriod = sr / 2
        val rhythmic = FloatArray(sr * 6) { i ->
            val env = if (i % beatPeriod < 1_100) 0.90f else 0.04f
            env * sin(2.0 * PI * 220.0 * i / sr).toFloat()
        }
        val rhythmConf = CuepointBeatAnalyzer.analyze(rhythmic, 6_000L).beatGridConfidence
        assertTrue(
            "Expected steady 120 BPM confidence >= 0.55f, got $rhythmConf",
            rhythmConf >= 0.55f
        )

        // 55s irregular random bursts must stay locked (< 0.35f)
        val irregular55 = FloatArray(sr * 55)
        val burstStarts = List(126) { rng.nextDouble(0.1, 54.7) }.sorted()
        for (bs in burstStarts) {
            val s0 = (bs * sr).toInt()
            val len = minOf(1_100, irregular55.size - s0)
            for (k in 0 until len) {
                irregular55[s0 + k] = (0.8 * sin(2.0 * PI * 220.0 * (s0 + k) / sr)).toFloat()
            }
        }
        val irregularConf = CuepointBeatAnalyzer.analyze(irregular55, 55_000L).beatGridConfidence
        assertTrue(
            "Expected 55s irregular bursts confidence < ${CuepointBeatAnalyzer.MIN_CONFIDENT_BEATGRID}, got $irregularConf",
            irregularConf < CuepointBeatAnalyzer.MIN_CONFIDENT_BEATGRID
        )

        // 55s compressed real-world pop/acoustic style track (heavy sustained bed + fade-out + syncopation) must unlock (>= 0.35f)
        val realStyle55 = FloatArray(sr * 55)
        val beatSec = 60.0 / 124.7
        val beats = ArrayList<Pair<Double, Double>>()
        var tBeat = 0.0
        var bIdx = 0
        while (tBeat < 55.0) {
            beats.add((tBeat + rng.nextDouble(-0.012, 0.012)) to (if (bIdx % 2 == 0) 1.0 else 0.7))
            if (rng.nextDouble() < 0.35) {
                beats.add((tBeat + beatSec * 0.5 + rng.nextDouble(-0.01, 0.01)) to 0.5)
            }
            tBeat += beatSec
            bIdx++
        }
        var bi = 0
        for (i in realStyle55.indices) {
            val ts = i.toDouble() / sr
            val fade = if (ts > 40.0) kotlin.math.max(0.05, (55.0 - ts) / 15.0) else 1.0
            var env = 0.55 * (0.75 + 0.25 * sin(2.0 * PI * 0.35 * ts) + 0.15 * sin(2.0 * PI * 1.3 * ts))
            while (bi < beats.size && beats[bi].first + 0.12 < ts) bi++
            for (j in bi until minOf(beats.size, bi + 2)) {
                val dt = ts - beats[j].first
                if (dt >= 0.0 && dt < 0.09) {
                    env += 0.22 * beats[j].second * kotlin.math.exp(-dt * 28.0)
                }
            }
            realStyle55[i] = (fade * env * (rng.nextFloat() * 2f - 1f) * 0.5).toFloat()
        }
        val realStyleDiag = CuepointBeatAnalyzer.analyzeWithDiagnostics(realStyle55, 55_000L)
        assertTrue(
            "Expected compressed 55s song confidence >= ${CuepointBeatAnalyzer.MIN_CONFIDENT_BEATGRID}, got ${realStyleDiag.analysis.beatGridConfidence} (r=${realStyleDiag.acPeakCorr})",
            realStyleDiag.analysis.beatGridConfidence >= CuepointBeatAnalyzer.MIN_CONFIDENT_BEATGRID
        )
    }
}
