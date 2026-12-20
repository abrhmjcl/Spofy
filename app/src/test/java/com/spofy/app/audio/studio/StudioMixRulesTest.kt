package com.spofy.app.audio.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class StudioMixRulesTest {

    @Test
    fun `15 percent max zone clamp applies to both hybrid BPM and static fallback`() {
        // Hybrid BPM: 200s tracks -> 15% cap = 30,000 ms. 16 bars @ 120 BPM = 32,000 ms -> clamped to 30,000 ms.
        val hybrid16 = TransitionCurveMath.computeTransitionWindowMs(
            bars = 16,
            durAMs = 200_000L,
            durBMs = 220_000L,
            bpmATenths = 1200,
            bpmBTenths = 1200
        )
        assertEquals(30_000L, hybrid16)

        // Hybrid BPM: 8 bars @ 120 BPM = 16,000 ms <= 30,000 ms.
        val hybrid8 = TransitionCurveMath.computeTransitionWindowMs(8, 200_000L, 200_000L, 1200, 1200)
        assertEquals(16_000L, hybrid8)

        // Track > 7s (10s) -> 15% cap = 1,500 ms, floor 1,000 ms applies.
        val short10s = TransitionCurveMath.computeTransitionWindowMs(16, 10_000L, 12_000L, 1200, 1200)
        assertEquals(1_500L, short10s)

        // Track <= 7s (5s) -> 15% cap = 750 ms; MUST NOT exceed 15% (no 1,000 ms floor!).
        val tiny5s = TransitionCurveMath.computeTransitionWindowMs(8, 5_000L, 20_000L, 1200, 1200)
        assertEquals(750L, tiny5s)

        // Static fallback ratios when BPM unavailable: 2->0.03, 4->0.06, 8->0.09, 16->0.15
        assertEquals(6_000L, TransitionCurveMath.computeTransitionWindowMs(2, 200_000L, 200_000L, null, null))
        assertEquals(12_000L, TransitionCurveMath.computeTransitionWindowMs(4, 200_000L, 200_000L, null, null))
        assertEquals(18_000L, TransitionCurveMath.computeTransitionWindowMs(8, 200_000L, 200_000L, null, null))
        assertEquals(30_000L, TransitionCurveMath.computeTransitionWindowMs(16, 200_000L, 200_000L, null, null))
    }

    @Test
    fun `deck A and B hard scroll bounds clamp strictly inside 15 percent zones`() {
        val bounds4 = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = 4,
            durAMs = 200_000L, // 15% = 30s
            durBMs = 120_000L, // 15% = 18s
            bpmATenths = 1200,
            bpmBTenths = 1200
        )
        // window = 8s
        assertEquals(8_000L, bounds4.windowMs)
        assertEquals(-22_000L, bounds4.deckAMinOffsetMs)
        assertEquals(0L, bounds4.deckAMaxOffsetMs)
        assertEquals(0L, bounds4.deckBMinOffsetMs)
        assertEquals(10_000L, bounds4.deckBMaxOffsetMs)

        // Expanding bars to 16 clamps window to min(32s, 18s) = 18s -> Deck B slack shrinks to 0ms
        val bounds16 = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = 16,
            durAMs = 200_000L,
            durBMs = 120_000L,
            bpmATenths = 1200,
            bpmBTenths = 1200
        )
        assertEquals(18_000L, bounds16.windowMs)
        assertEquals(-12_000L, bounds16.deckAMinOffsetMs)
        assertEquals(0L, bounds16.deckBMaxOffsetMs)

        // Old Deck B offset of +8_000ms auto-clamps back to 0ms
        val clampedB = 8_000L.coerceIn(bounds16.deckBMinOffsetMs, bounds16.deckBMaxOffsetMs)
        assertEquals(0L, clampedB)
    }

    @Test
    fun `allowedTransitionBars restricts to 2 and 4 on wide BPM ratio or unstable beatgrid`() {
        val matched = StudioUiState(deckABpmTenths = 1200, deckBBpmTenths = 1280)
        assertEquals(listOf(2, 4, 8, 16), DualDeckStudioEngine.allowedTransitionBars(matched))

        // 100 / 145 = 0.69 < 0.85
        val wideDiff = StudioUiState(deckABpmTenths = 1000, deckBBpmTenths = 1450)
        assertEquals(listOf(2, 4), DualDeckStudioEngine.allowedTransitionBars(wideDiff))

        val missingBpm = StudioUiState(deckABpmTenths = null, deckBBpmTenths = 1200)
        assertEquals(listOf(2, 4), DualDeckStudioEngine.allowedTransitionBars(missingBpm))

        val outOfRangeBpm = StudioUiState(deckABpmTenths = 500, deckBBpmTenths = 1200)
        assertEquals(listOf(2, 4), DualDeckStudioEngine.allowedTransitionBars(outOfRangeBpm))
    }

    @Test
    fun `bass swap quantizes to downbeat enforces single active bass and overrides EQ low`() {
        // 0.43 * 8 = 3.44 -> rounds to 3/8 = 0.375f
        assertEquals(0.375f, TransitionCurveMath.quantizeToDownbeat(0.43f, 8), 1e-5f)
        val (beforeA, beforeB) = TransitionCurveMath.evalBassGains(BassSwapStyle.CENTRE_BASS_SWAP, 0.37f, 8, 0.43f)
        val (afterA, afterB) = TransitionCurveMath.evalBassGains(BassSwapStyle.CENTRE_BASS_SWAP, 0.38f, 8, 0.43f)
        assertEquals(1f, beforeA, 1e-5f)
        assertEquals(0f, beforeB, 1e-5f)
        assertEquals(0f, afterA, 1e-5f)
        assertEquals(1f, afterB, 1e-5f)

        // Single Active Bass invariant for every non-NONE style
        for (style in BassSwapStyle.entries) {
            if (style == BassSwapStyle.NONE) continue
            for (step in 0..40) {
                val p = step / 40f
                val (gA, gB) = TransitionCurveMath.evalBassGains(style, p, 8, 0.5f)
                assertTrue("Both decks active at $style p=$p: ($gA, $gB)", gA + gB <= 1.0001f)
            }
        }

        // Bass overrides THREE_BAND_FADE Low band (no double-cut)
        val eqWithBass = TransitionCurveMath.evalEq(
            style = EqTransitionStyle.THREE_BAND_FADE,
            pRaw = 0.25f,
            bars = 8,
            swapBias = 0.5f,
            bassStyle = BassSwapStyle.CENTRE_BASS_SWAP
        )
        assertEquals(1f, eqWithBass.curveA, 1e-5f)
        assertEquals(0f, eqWithBass.curveB, 1e-5f)
        assertTrue("Mid curve stays smooth", eqWithBass.midHighOutA in 0.1f..0.9f)

        // VOCAL_MID_DUCK ducks Deck A mid band to 0 by p = 0.5f
        val duckMid = TransitionCurveMath.evalEq(EqTransitionStyle.VOCAL_MID_DUCK, 0.5f, 8, 0.5f)
        assertEquals(0f, duckMid.midHighOutA, 1e-4f)
        assertEquals(1f, duckMid.midHighInB, 1e-4f)
    }

    @Test
    fun `looping enforces barLength less than or equal to transitionBars and beatgrid availability`() {
        assertEquals(
            LoopingTransitionStyle.BEAT_4,
            TransitionCurveMath.sanitizeLoopingStyle(
                style = LoopingTransitionStyle.BEAT_8,
                transitionBars = 4,
                loopTarget = LoopTarget.OUTRO_A,
                bpmATenths = 1200,
                bpmBTenths = 1200
            )
        )
        assertEquals(
            LoopingTransitionStyle.NONE,
            TransitionCurveMath.sanitizeLoopingStyle(
                style = LoopingTransitionStyle.BEAT_2,
                transitionBars = 8,
                loopTarget = LoopTarget.OUTRO_A,
                bpmATenths = null,
                bpmBTenths = 1200
            )
        )
        assertEquals(
            LoopingTransitionStyle.NONE,
            TransitionCurveMath.sanitizeLoopingStyle(
                style = LoopingTransitionStyle.BEAT_2,
                transitionBars = 8,
                loopTarget = LoopTarget.INTRO_B,
                bpmATenths = 1200,
                bpmBTenths = null
            )
        )
        assertEquals(1, LoopingTransitionStyle.BEAT_1.barLength)
        assertEquals("1 bar", LoopingTransitionStyle.BEAT_1.label)
        assertEquals(8, LoopingTransitionStyle.BEAT_8.barLength)
        assertEquals("8 bar", LoopingTransitionStyle.BEAT_8.label)
    }

    @Test
    fun `filter and three band fade set conflict warning and soften mid high attenuation`() {
        val warning = TransitionCurveMath.computeFilterEqConflictWarning(
            EqTransitionStyle.THREE_BAND_FADE,
            FilterTransitionStyle.LPF_IN_HPF_OUT
        )
        assertNotNull(warning)
        assertTrue(warning!!.contains("tipis", ignoreCase = true))

        assertNull(
            TransitionCurveMath.computeFilterEqConflictWarning(
                EqTransitionStyle.THREE_BAND_FADE,
                FilterTransitionStyle.NONE
            )
        )
        assertNull(
            TransitionCurveMath.computeFilterEqConflictWarning(
                EqTransitionStyle.CENTRE_BASS_SWAP,
                FilterTransitionStyle.LOW_PASS_OUT
            )
        )

        val unsoftened = TransitionCurveMath.evalEq(
            EqTransitionStyle.THREE_BAND_FADE,
            0.9f,
            8,
            0.5f,
            filterStyle = FilterTransitionStyle.NONE
        )
        val softened = TransitionCurveMath.evalEq(
            EqTransitionStyle.THREE_BAND_FADE,
            0.9f,
            8,
            0.5f,
            filterStyle = FilterTransitionStyle.HIGH_PASS_OUT
        )
        assertTrue(softened.midHighOutA > unsoftened.midHighOutA)
        assertTrue(softened.highOutA > unsoftened.highOutA)
    }

    @Test
    fun `equal power midpoint holds energy and auto preset uses smooth equal power crossfade`() {
        val autoMatched = TransitionCurveMath.presetDefaults(
            TransitionPreset.AUTO,
            StudioUiState(deckABpmTenths = 1200, deckBBpmTenths = 1240)
        )
        assertEquals(VolumeTransitionStyle.SMOOTH_CROSSFADE, autoMatched.volumeStyle)

        val (gA, gB) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.SMOOTH_CROSSFADE, 0.5f, 8)
        assertTrue("Expected equal-power midpoint >= 0.707f, got gA=$gA gB=$gB", gA >= 0.707f && gB >= 0.707f)

        // CUT_IN_FADE_OUT activates Deck B immediately at p = 0
        val (_, cutInB0) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.CUT_IN_FADE_OUT, 0f, 8)
        assertEquals(1f, cutInB0, 1e-5f)

        // customVolumeFloorB lifts fade-in start point and clamps to 0.35f
        val (_, flooredB0) = TransitionCurveMath.evalVolumeGains(
            style = VolumeTransitionStyle.FADE_IN_FADE_OUT,
            pRaw = 0f,
            bars = 8,
            midpointBias = 0.5f,
            customVolumeFloorB = 0.9f
        )
        assertEquals(0.35f, flooredB0, 1e-5f)
    }

    @Test
    fun `encode and decode helpers stay backward compatible with legacy room strings`() {
        val encodedEq = DualDeckStudioEngine.encodeEqAndBass(EqTransitionStyle.THREE_BAND_FADE, BassSwapStyle.START_BASS_SWAP)
        assertEquals("THREE_BAND_FADE|START_BASS_SWAP", encodedEq)
        assertEquals(
            EqTransitionStyle.THREE_BAND_FADE to BassSwapStyle.START_BASS_SWAP,
            DualDeckStudioEngine.decodeEqAndBass(encodedEq)
        )
        // Legacy rows without pipe
        assertEquals(
            EqTransitionStyle.END_BASS_SWAP to BassSwapStyle.END_BASS_SWAP,
            DualDeckStudioEngine.decodeEqAndBass("END_BASS_SWAP")
        )
        assertEquals(
            EqTransitionStyle.THREE_BAND_FADE to BassSwapStyle.NONE,
            DualDeckStudioEngine.decodeEqAndBass("THREE_BAND_FADE")
        )

        val encodedLoop = DualDeckStudioEngine.encodeLoopAndTarget(LoopingTransitionStyle.BEAT_4, LoopTarget.INTRO_B)
        assertEquals("BEAT_4|INTRO_B", encodedLoop)
        assertEquals(
            LoopingTransitionStyle.BEAT_4 to LoopTarget.INTRO_B,
            DualDeckStudioEngine.decodeLoopAndTarget(encodedLoop)
        )
        assertEquals(
            LoopingTransitionStyle.BEAT_2 to LoopTarget.OUTRO_A,
            DualDeckStudioEngine.decodeLoopAndTarget("BEAT_2")
        )
    }

    @Test
    fun `echo and reverb FX tail continue outputting decaying energy past volA zero`() {
        val sr = DualDeckStudioEngine.TARGET_SAMPLE_RATE
        val sineA = ShortArray(sr * 2 * 2) { idx ->
            val frame = idx / 2
            (sin(2.0 * PI * 440.0 * frame / sr) * 20_000.0).toInt().toShort()
        }
        val block = 1024
        val out = FloatArray(block * 2)

        for (fx in listOf(EffectTransitionStyle.ECHO_HALF_OUT_END, EffectTransitionStyle.REVERB_OUT_END)) {
            val dsp = TransitionDspKernel.TransitionDspState(sr)
            val st = StudioUiState(
                volumeStyle = VolumeTransitionStyle.SMOOTH_CROSSFADE,
                bassStyle = BassSwapStyle.NONE,
                eqStyle = EqTransitionStyle.NONE,
                filterStyle = FilterTransitionStyle.NONE,
                effectStyle = fx,
                customEffectMix = 0.8f,
                deckABpmTenths = 1200,
                deckBBpmTenths = 1200
            )
            // Prime FX buffer across late transition window (p = 0.7 -> 0.99)
            for (step in 0 until 24) {
                val p = 0.70f + (step / 24f) * 0.29f
                TransitionDspKernel.renderMixBlock(
                    bufA = sineA,
                    bufB = null,
                    framesA = sineA.size / 2,
                    framesB = 0,
                    startFrameA = step * block,
                    startFrameB = 0,
                    tempoRatioB = 1f,
                    numFrames = block,
                    progress = p,
                    st = st,
                    dsp = dsp,
                    outInterleaved = out
                )
            }
            // Now enter FX tail: Deck A dry is silent (inFxTail = true, volA = 0f), Deck B absent
            var tailRmsSum = 0.0
            var totalSamples = 0
            for (tailBlock in 0 until 12) {
                TransitionDspKernel.renderMixBlock(
                    bufA = sineA,
                    bufB = null,
                    framesA = sineA.size / 2,
                    framesB = 0,
                    startFrameA = 0,
                    startFrameB = 0,
                    tempoRatioB = 1f,
                    numFrames = block,
                    progress = 1f,
                    st = st,
                    dsp = dsp,
                    outInterleaved = out,
                    inFxTail = true,
                    fxTailGain = 1f
                )
                for (s in out) {
                    tailRmsSum += s * s
                    totalSamples++
                }
            }
            val rms = sqrt(tailRmsSum / totalSamples)
            assertTrue("Expected audible wet FX tail for $fx past volA==0f, got rms=$rms", rms > 0.01)
        }
    }

    @Test
    fun `flanger sweep and gate stutter modulate audio cleanly within ceiling`() {
        val sr = DualDeckStudioEngine.TARGET_SAMPLE_RATE
        val sineA = ShortArray(sr * 2 * 2) { idx ->
            val frame = idx / 2
            (sin(2.0 * PI * 330.0 * frame / sr) * 18_000.0).toInt().toShort()
        }
        val block = 1024
        val out = FloatArray(block * 2)

        for (fx in listOf(EffectTransitionStyle.FLANGER_SWEEP, EffectTransitionStyle.GATE_STUTTER)) {
            val dsp = TransitionDspKernel.TransitionDspState(sr)
            val st = StudioUiState(
                volumeStyle = VolumeTransitionStyle.OVERLAP,
                bassStyle = BassSwapStyle.NONE,
                eqStyle = EqTransitionStyle.NONE,
                filterStyle = FilterTransitionStyle.NONE,
                effectStyle = fx,
                customEffectMix = 0.9f,
                deckABpmTenths = 1200,
                deckBBpmTenths = 1200
            )
            var minBlockPeak = Float.MAX_VALUE
            var maxBlockPeak = 0f
            for (step in 0 until 32) {
                TransitionDspKernel.renderMixBlock(
                    bufA = sineA,
                    bufB = null,
                    framesA = sineA.size / 2,
                    framesB = 0,
                    startFrameA = step * block,
                    startFrameB = 0,
                    tempoRatioB = 1f,
                    numFrames = block,
                    progress = 0.75f,
                    st = st,
                    dsp = dsp,
                    outInterleaved = out
                )
                var peak = 0f
                for (s in out) {
                    assertTrue("Non-finite output for $fx", s.isFinite())
                    assertTrue("Exceeded -1 dBTP ceiling for $fx: $s", abs(s) <= 0.892f)
                    if (abs(s) > peak) peak = abs(s)
                }
                if (peak < minBlockPeak) minBlockPeak = peak
                if (peak > maxBlockPeak) maxBlockPeak = peak
            }
            assertTrue("Expected audible signal for $fx", maxBlockPeak > 0.1f)
            if (fx == EffectTransitionStyle.GATE_STUTTER) {
                assertTrue("Expected gate modulation contrast (min=$minBlockPeak, max=$maxBlockPeak)", minBlockPeak < maxBlockPeak * 0.85f)
            }
        }
    }
}
