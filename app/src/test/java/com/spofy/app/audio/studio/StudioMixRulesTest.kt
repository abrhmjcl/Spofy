package com.spofy.app.audio.studio

import android.content.ContextWrapper
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.SpofyDao
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.remote.YouTubeMusicClient
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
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

    @Test
    fun `spec 1 window cap enforces D_max 13_5s safety floor and 45s ceiling`() {
        val dMax = TransitionCurveMath.computeTransitionWindowMs(
            bars = 16,
            durAMs = 90_000L,
            durBMs = 300_000L,
            bpmATenths = 1200,
            bpmBTenths = 1200
        )
        assertEquals(13_500L, dMax)

        // 4s track -> D_max = 600ms; floor 2_000ms MUST be capped to 600ms
        val tiny4s = TransitionCurveMath.computeTransitionWindowMs(
            bars = 8,
            durAMs = 4_000L,
            durBMs = 20_000L,
            bpmATenths = 1200,
            bpmBTenths = 1200
        )
        assertEquals(600L, tiny4s)

        // 400s tracks, 16 bars @ 70 BPM = 54.8s -> capped at 45s ceiling
        val ceil45s = TransitionCurveMath.computeTransitionWindowMs(
            bars = 16,
            durAMs = 400_000L,
            durBMs = 400_000L,
            bpmATenths = 700,
            bpmBTenths = 700
        )
        assertEquals(45_000L, ceil45s)

        // Static fallback on 20s track (bars=2 -> 3% = 600ms) lifts to 2_000ms floor (<= D_max 3_000ms)
        val floor2s = TransitionCurveMath.computeTransitionWindowMs(
            bars = 2,
            durAMs = 20_000L,
            durBMs = 20_000L,
            bpmATenths = null,
            bpmBTenths = null
        )
        assertEquals(2_000L, floor2s)
    }

    @Test
    fun `loopRepeatCount enforces loopBars times k less than or equal to transitionBars`() {
        assertEquals(4, DualDeckStudioEngine.loopRepeatCount(LoopingTransitionStyle.BEAT_2, 8))
        assertEquals(2, DualDeckStudioEngine.loopRepeatCount(LoopingTransitionStyle.BEAT_4, 8))
        assertEquals(1, DualDeckStudioEngine.loopRepeatCount(LoopingTransitionStyle.BEAT_4, 4))
        assertEquals(0, DualDeckStudioEngine.loopRepeatCount(LoopingTransitionStyle.BEAT_8, 4))
        assertEquals(0, DualDeckStudioEngine.loopRepeatCount(LoopingTransitionStyle.NONE, 8))
    }

    @Test
    fun `echo to none and resetCrossfadeWrap leave zero stale FX bleed`() {
        val sr = DualDeckStudioEngine.TARGET_SAMPLE_RATE
        val sineA = ShortArray(sr * 2 * 2) { idx ->
            val frame = idx / 2
            (sin(2.0 * PI * 440.0 * frame / sr) * 20_000.0).toInt().toShort()
        }
        val block = 1024
        val out = FloatArray(block * 2)

        val dsp = TransitionDspKernel.TransitionDspState(sr)
        val echoState = StudioUiState(
            volumeStyle = VolumeTransitionStyle.SMOOTH_CROSSFADE,
            bassStyle = BassSwapStyle.NONE,
            eqStyle = EqTransitionStyle.NONE,
            filterStyle = FilterTransitionStyle.NONE,
            effectStyle = EffectTransitionStyle.ECHO_HALF_OUT_END,
            customEffectMix = 0.9f,
            deckABpmTenths = 1200,
            deckBBpmTenths = 1200
        )
        for (step in 0 until 24) {
            TransitionDspKernel.renderMixBlock(
                bufA = sineA, bufB = null, framesA = sineA.size / 2, framesB = 0,
                startFrameA = step * block, startFrameB = 0, tempoRatioB = 1f,
                numFrames = block, progress = 0.85f, st = echoState, dsp = dsp, outInterleaved = out
            )
        }
        // Switch ECHO -> NONE with silent input: output must be strictly 0.0f
        val noneState = echoState.copy(effectStyle = EffectTransitionStyle.NONE)
        TransitionDspKernel.renderMixBlock(
            bufA = null, bufB = null, framesA = 0, framesB = 0,
            startFrameA = 0, startFrameB = 0, tempoRatioB = 1f,
            numFrames = block, progress = 1f, st = noneState, dsp = dsp,
            outInterleaved = out, inFxTail = true, fxTailGain = 1f
        )
        val bleedAfterNone = out.maxOf { abs(it) }
        assertEquals("Expected zero bleed after ECHO -> NONE, got $bleedAfterNone", 0f, bleedAfterNone, 1e-6f)

        // Prime reverb + delay + flanger + noise + limiter, then resetCrossfadeWrap() and assert zero bleed
        val revState = echoState.copy(effectStyle = EffectTransitionStyle.REVERB_OUT_END)
        for (step in 0 until 12) {
            TransitionDspKernel.renderMixBlock(
                bufA = sineA, bufB = null, framesA = sineA.size / 2, framesB = 0,
                startFrameA = step * block, startFrameB = 0, tempoRatioB = 1f,
                numFrames = block, progress = 0.85f, st = revState, dsp = dsp, outInterleaved = out
            )
        }
        dsp.noiseLp = 0.4f
        dsp.limiterEnv[0] = 0.9f
        dsp.flangerBufL[0] = 0.5f
        dsp.resetCrossfadeWrap()
        assertEquals(0f, dsp.noiseLp, 0f)
        assertEquals(0f, dsp.limiterEnv[0], 0f)
        assertEquals(0, dsp.delayWriteIdx)
        assertEquals(0, dsp.flangerWriteIdx)
        assertTrue(dsp.delayLineL.all { it == 0f })
        assertTrue(dsp.flangerBufL.all { it == 0f })
        assertTrue(dsp.combBufsL.all { c -> c.all { it == 0f } })
        assertTrue(dsp.combLpL.all { it == 0f })

        TransitionDspKernel.renderMixBlock(
            bufA = null, bufB = null, framesA = 0, framesB = 0,
            startFrameA = 0, startFrameB = 0, tempoRatioB = 1f,
            numFrames = block, progress = 1f, st = revState, dsp = dsp,
            outInterleaved = out, inFxTail = true, fxTailGain = 1f
        )
        val bleedAfterWrap = out.maxOf { abs(it) }
        assertEquals("Expected zero bleed after resetCrossfadeWrap, got $bleedAfterWrap", 0f, bleedAfterWrap, 1e-6f)
    }

    @Test
    fun `loop wrap crossfade stays smooth when loop end equals buffer end`() {
        val sr = DualDeckStudioEngine.TARGET_SAMPLE_RATE
        val freq = 220.0
        val frames = 16_000
        val sine = ShortArray(frames * 2) { idx ->
            val f = idx / 2
            (sin(2.0 * PI * freq * f / sr) * 20_000.0).toInt().toShort()
        }
        val normalMaxDelta = (2.0 * PI * freq / sr * (20_000.0 / 32_768.0)).toFloat()
        val loopStart = 4_000
        val loopSpan = frames - loopStart // exact boundary: loopStart + loopSpan == frames
        val st = StudioUiState(
            volumeStyle = VolumeTransitionStyle.OVERLAP,
            bassStyle = BassSwapStyle.NONE,
            eqStyle = EqTransitionStyle.NONE,
            filterStyle = FilterTransitionStyle.NONE,
            effectStyle = EffectTransitionStyle.NONE
        )

        // Check OUTRO_A wrap
        val dspA = TransitionDspKernel.TransitionDspState(sr)
        val renderedA = FloatArray(frames * 2)
        TransitionDspKernel.renderMixBlock(
            bufA = sine, bufB = null, framesA = frames, framesB = 0,
            startFrameA = loopStart, startFrameB = 0, tempoRatioB = 1f,
            numFrames = frames, progress = 0.2f, st = st, dsp = dspA,
            outInterleaved = renderedA, loopStartFrameA = loopStart, loopSpanFramesA = loopSpan
        )
        var maxDeltaA = 0f
        for (i in 1 until frames) {
            val d = abs(renderedA[i * 2] - renderedA[(i - 1) * 2])
            if (d > maxDeltaA) maxDeltaA = d
        }
        assertTrue(
            "OUTRO_A wrap click detected: maxDelta=$maxDeltaA > 2x normal ($normalMaxDelta)",
            maxDeltaA <= normalMaxDelta * 2f
        )

        // Check INTRO_B wrap
        val dspB = TransitionDspKernel.TransitionDspState(sr)
        val renderedB = FloatArray(frames * 2)
        TransitionDspKernel.renderMixBlock(
            bufA = null, bufB = sine, framesA = 0, framesB = frames,
            startFrameA = 0, startFrameB = loopStart, tempoRatioB = 1f,
            numFrames = frames, progress = 0.8f, st = st, dsp = dspB,
            outInterleaved = renderedB, loopStartFrameB = loopStart, loopSpanFramesB = loopSpan
        )
        var maxDeltaB = 0f
        for (i in 1 until frames) {
            val d = abs(renderedB[i * 2] - renderedB[(i - 1) * 2])
            if (d > maxDeltaB) maxDeltaB = d
        }
        assertTrue(
            "INTRO_B wrap click detected: maxDelta=$maxDeltaB > 2x normal ($normalMaxDelta)",
            maxDeltaB <= normalMaxDelta * 2f
        )
    }

    @Test
    fun `bars 2 bass swap never collapses to edges and quick bass cut blackout stays within 25 percent`() {
        for (customPos in listOf(0.25f, 0.4f, 0.6f, 0.75f)) {
            val (startA, startB) = TransitionCurveMath.evalBassGains(BassSwapStyle.CENTRE_BASS_SWAP, 0.01f, 2, customPos)
            val (endA, endB) = TransitionCurveMath.evalBassGains(BassSwapStyle.CENTRE_BASS_SWAP, 0.99f, 2, customPos)
            assertEquals("Expected A active at start for customPos=$customPos", 1f, startA, 1e-5f)
            assertEquals(0f, startB, 1e-5f)
            assertEquals("Expected B active at end for customPos=$customPos", 0f, endA, 1e-5f)
            assertEquals(1f, endB, 1e-5f)
        }
        for (bars in listOf(2, 4, 8, 16)) {
            var silentSteps = 0
            val totalSteps = 1_000
            for (i in 0 until totalSteps) {
                val p = i.toFloat() / totalSteps.toFloat()
                val (gA, gB) = TransitionCurveMath.evalBassGains(BassSwapStyle.QUICK_BASS_CUT, p, bars, 0.5f)
                if (gA == 0f && gB == 0f) silentSteps++
            }
            val blackoutFrac = silentSteps.toFloat() / totalSteps.toFloat()
            assertTrue(
                "QUICK_BASS_CUT blackout exceeded 25% for bars=$bars: $blackoutFrac",
                blackoutFrac <= 0.251f
            )
            assertTrue("Expected non-zero blackout for bars=$bars", blackoutFrac > 0.01f)
        }
    }

    @Test
    fun `NaN inputs to fxTailGain evalFilter and evalEffectCurveLevel never poison DSP state`() {
        val sr = DualDeckStudioEngine.TARGET_SAMPLE_RATE
        val dsp = TransitionDspKernel.TransitionDspState(sr)
        val out = FloatArray(512 * 2)
        val sine = ShortArray(512 * 2) { idx ->
            (sin(2.0 * PI * 330.0 * (idx / 2) / sr) * 16_000.0).toInt().toShort()
        }
        val st = StudioUiState(effectStyle = EffectTransitionStyle.ECHO_HALF_OUT_END)
        TransitionDspKernel.renderMixBlock(
            bufA = sine, bufB = sine, framesA = 512, framesB = 512,
            startFrameA = 0, startFrameB = 0, tempoRatioB = 1f,
            numFrames = 512, progress = 0.5f, st = st, dsp = dsp,
            outInterleaved = out, inFxTail = true, fxTailGain = Float.NaN
        )
        assertTrue("limiterEnv poisoned by NaN fxTailGain", dsp.limiterEnv[0].isFinite())
        assertTrue("output poisoned by NaN fxTailGain", out.all { it.isFinite() })

        for (flt in FilterTransitionStyle.entries) {
            val pt = TransitionCurveMath.evalFilter(flt, Float.NaN, Float.NaN)
            assertTrue(pt.normA.isFinite() && pt.normA in 0f..1f)
            assertTrue(pt.normB.isFinite() && pt.normB in 0f..1f)
            assertTrue(pt.noiseGain.isFinite() && pt.noiseGain in 0f..1f)
        }
        for (fx in EffectTransitionStyle.entries) {
            val lvl = TransitionCurveMath.evalEffectCurveLevel(fx, Float.NaN)
            assertTrue(lvl.isFinite() && lvl in 0f..1f)
        }
    }

    @Test
    fun `decode helpers ignore extra pipe tokens and AUTO preset checks automix ratio`() {
        assertEquals(
            EqTransitionStyle.THREE_BAND_FADE to BassSwapStyle.START_BASS_SWAP,
            DualDeckStudioEngine.decodeEqAndBass("THREE_BAND_FADE|START_BASS_SWAP|EXTRA")
        )
        assertEquals(
            LoopingTransitionStyle.BEAT_4 to LoopTarget.INTRO_B,
            DualDeckStudioEngine.decodeLoopAndTarget("BEAT_4|INTRO_B|EXTRA")
        )

        // 80 vs 95 BPM: diff is only 15 BPM, but ratio 80/95 = 0.842 < 0.85 -> MUST pick FADE
        val lowRatio = TransitionCurveMath.presetDefaults(
            TransitionPreset.AUTO,
            StudioUiState(deckABpmTenths = 800, deckBBpmTenths = 950)
        )
        assertEquals(VolumeTransitionStyle.SMOOTH_CROSSFADE, lowRatio.volumeStyle)
        assertEquals(BassSwapStyle.NONE, lowRatio.bassStyle)
        assertEquals(FilterTransitionStyle.NONE, lowRatio.filterStyle)

        // 160 vs 180 BPM: diff is 20 BPM (> 15), but ratio 160/180 = 0.889 in 0.85..1.15 -> MUST pick RISE/SMOOTH_CROSSFADE
        val okRatio = TransitionCurveMath.presetDefaults(
            TransitionPreset.AUTO,
            StudioUiState(deckABpmTenths = 1600, deckBBpmTenths = 1800)
        )
        assertEquals(VolumeTransitionStyle.SMOOTH_CROSSFADE, okRatio.volumeStyle)
        assertEquals(BassSwapStyle.END_BASS_SWAP, okRatio.bassStyle)
    }

    @Test
    fun `audition mode stops once after post roll and loops when enabled with smooth fades`() {
        val wrapFrames = 100_000
        assertEquals(AuditionStepAction.CONTINUE, DualDeckStudioEngine.computeAuditionEndBehavior(false, 99_999, wrapFrames))
        assertEquals(AuditionStepAction.STOP_AND_RESET, DualDeckStudioEngine.computeAuditionEndBehavior(false, wrapFrames, wrapFrames))
        assertEquals(AuditionStepAction.LOOP_WRAP, DualDeckStudioEngine.computeAuditionEndBehavior(true, wrapFrames, wrapFrames))

        val fadeStartGain = DualDeckStudioEngine.computeEdgeFadeGain(
            sampleOffsetInBlock = 0, cursorFrames = 0, wrapFrames = wrapFrames,
            tailFadeFrames = 1_323, fadeInRemainingFrames = 661, fadeInTotalFrames = 661
        )
        val fadeEndGain = DualDeckStudioEngine.computeEdgeFadeGain(
            sampleOffsetInBlock = 0, cursorFrames = wrapFrames, wrapFrames = wrapFrames,
            tailFadeFrames = 1_323, fadeInRemainingFrames = 0, fadeInTotalFrames = 661
        )
        assertEquals(0f, fadeStartGain, 1e-4f)
        assertEquals(0f, fadeEndGain, 1e-4f)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `openEdgePair hits trackId cache on Track B selectPreset restarts only when playing and disposePreview cancels`() {
        val daoProxy = Proxy.newProxyInstance(
            SpofyDao::class.java.classLoader,
            arrayOf(SpofyDao::class.java)
        ) { _, method, _ ->
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        } as SpofyDao
        val okHttp = OkHttpClient()
        val engine = DualDeckStudioEngine(
            context = ContextWrapper(null),
            dao = daoProxy,
            okHttpClient = okHttp,
            ytMusicClient = YouTubeMusicClient(okHttp)
        )
        fun fakeTrack(id: String) = TrackEntity(
            id = id,
            sourceType = SourceType.LOCAL_SAF,
            externalId = id,
            title = "Track $id",
            artist = "Artist",
            durationMs = 180_000L,
            codec = "WAV",
            sampleRateHz = 44_100,
            bitDepth = 16,
            bitrateKbps = 1411,
            isLossless = true,
            streamOrUri = "file:///tmp/$id.wav",
            bpmTenths = 1200,
            camelotKey = "8A",
            updatedAtMs = 1L
        )
        fun fakeBuf(t: TrackEntity) = DecodedDeckBuffer(
            track = t,
            interleavedStereo44k = ShortArray(44_100 * 2),
            durationMs = 1_000L,
            analysis = com.spofy.app.audio.analysis.CuepointAnalysis(1200, 0L, 1_000L),
            waveformPeaks = List(8) { RgbWaveformBin(0.5f, 0.5f, 0.5f) },
            keyLabel = "8A"
        )
        val tA = fakeTrack("track-A")
        val tB = fakeTrack("track-B")
        val tC = fakeTrack("track-C")
        engine.seedDeckCacheForTest(tA.id, fakeBuf(tA))
        engine.seedDeckCacheForTest(tB.id, fakeBuf(tB))

        val scope = TestScope(StandardTestDispatcher())
        val edgeAB = MixEdgeKey("pl-1", "item-1", "item-2")
        engine.openEdgePair(scope, edgeAB, tA, tB, null)
        assertEquals(edgeAB, engine.state.value.activeEdgeKey)
        assertFalse(engine.state.value.deckALoading)
        assertFalse(engine.state.value.deckBLoading)
        assertFalse(engine.hasActivePairLoadJobForTest())

        // Navigating (A, B) -> (B, C) hits trackId cache on Track B immediately; only Track C loads
        val edgeBC = MixEdgeKey("pl-1", "item-2", "item-3")
        engine.openEdgePair(scope, edgeBC, tB, tC, null)
        assertEquals(edgeBC, engine.state.value.activeEdgeKey)
        assertEquals("track-B", engine.state.value.deckATrack?.id)
        assertEquals("track-C", engine.state.value.deckBTrack?.id)
        assertFalse("Track B must hit cache instantly", engine.state.value.deckALoading)
        assertTrue("Track C must enter loading state", engine.state.value.deckBLoading)
        assertTrue(engine.hasActivePairLoadJobForTest())
        assertTrue(engine.cachedBufferKeysForTest().contains("track-B"))
        assertTrue(engine.cachedMetaKeysForTest().contains("track-B"))

        // disposePreview cancels pending load job and hard-resets playback state
        engine.disposePreview("unit_test_unmount")
        assertFalse(engine.hasActivePairLoadJobForTest())
        assertFalse(engine.state.value.isPlaying)
        assertEquals(0f, engine.state.value.playheadFraction, 1e-5f)

        // selectPreset stays paused when paused, restarts (increments restartSeq) only when playing
        val seq0 = engine.currentRestartSeqForTest()
        engine.selectPreset(TransitionPreset.DISSOLVE)
        assertFalse(engine.state.value.isPlaying)
        assertEquals(seq0, engine.currentRestartSeqForTest())
        assertEquals(TransitionPreset.DISSOLVE, engine.state.value.preset)

        engine.setPlayingStateForTest(true)
        engine.selectPreset(TransitionPreset.MELT)
        assertEquals(seq0 + 1L, engine.currentRestartSeqForTest())
        assertEquals(0f, engine.state.value.playheadFraction, 1e-5f)
        // Custom parameter hot-swap MUST NOT trigger restart
        engine.setCustomVolumeMidpoint(0.65f)
        engine.setCustomEffectMix(0.8f)
        assertEquals(seq0 + 1L, engine.currentRestartSeqForTest())

        // Beat-grid snap in drag commit helper
        assertEquals(-1_000L, DualDeckStudioEngine.snapOffsetToBeatGridMs(-1_120L, 1200, -10_000L, 0L))
        assertEquals(1_500L, DualDeckStudioEngine.snapOffsetToBeatGridMs(1_260L, 1200, 0L, 10_000L))
    }
}
