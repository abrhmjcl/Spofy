package com.spofy.app.audio.studio

import android.content.ContextWrapper
import com.spofy.app.data.db.PlaylistTransitionEntity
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
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class StudioMixRulesTest {

    @Test
    fun `25 percent max zone clamp applies to both hybrid BPM and static fallback`() {
        // Hybrid BPM: 200s tracks -> 25% cap = 50,000 ms, ceiling 35,000 ms. 16 bars @ 120 BPM = 32,000 ms (unclipped!).
        val hybrid16 = TransitionCurveMath.computeTransitionWindowMs(
            bars = 16,
            durAMs = 200_000L,
            durBMs = 220_000L,
            bpmATenths = 1200,
            bpmBTenths = 1200
        )
        assertEquals(32_000L, hybrid16)

        // Hybrid BPM: 8 bars @ 120 BPM = 16,000 ms <= 35,000 ms.
        val hybrid8 = TransitionCurveMath.computeTransitionWindowMs(8, 200_000L, 200_000L, 1200, 1200)
        assertEquals(16_000L, hybrid8)

        // Track 10s -> 25% cap = 2,500 ms (above 2,000 ms floor).
        val short10s = TransitionCurveMath.computeTransitionWindowMs(16, 10_000L, 12_000L, 1200, 1200)
        assertEquals(2_500L, short10s)

        // Track 5s -> 25% cap = 1,250 ms; MUST NOT exceed 25% (caps 2,000 ms floor!).
        val tiny5s = TransitionCurveMath.computeTransitionWindowMs(8, 5_000L, 20_000L, 1200, 1200)
        assertEquals(1_250L, tiny5s)

        // Static fallback ratios when BPM unavailable: 2->0.03, 4->0.06, 8->0.09, 16->0.25 (capped by 35s ceiling)
        assertEquals(6_000L, TransitionCurveMath.computeTransitionWindowMs(2, 200_000L, 200_000L, null, null))
        assertEquals(12_000L, TransitionCurveMath.computeTransitionWindowMs(4, 200_000L, 200_000L, null, null))
        assertEquals(18_000L, TransitionCurveMath.computeTransitionWindowMs(8, 200_000L, 200_000L, null, null))
        assertEquals(35_000L, TransitionCurveMath.computeTransitionWindowMs(16, 200_000L, 200_000L, null, null))
    }

    @Test
    fun `deck A and B scroll bounds decouple from 25 percent window cap`() {
        val bounds4 = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = 4,
            durAMs = 200_000L, // target scroll zone = min(80s, 200s-30s) = 80s (40%)
            durBMs = 120_000L, // target scroll zone = min(48s, 120s-30s) = 48s (40%)
            bpmATenths = 1200,
            bpmBTenths = 1200
        )
        // window = 8s (capped by 25% of 120s = 30s)
        assertEquals(8_000L, bounds4.windowMs)
        assertEquals(30_000L, bounds4.maxTransitionWindowMs)
        assertEquals(80_000L, bounds4.targetMaxScrollZoneAMs)
        assertEquals(48_000L, bounds4.targetMaxScrollZoneBMs)
        assertEquals(80_000L, bounds4.maxScrollZoneAMs)
        assertEquals(48_000L, bounds4.maxScrollZoneBMs)
        assertEquals(-72_000L, bounds4.deckAMinOffsetMs)
        assertEquals(0L, bounds4.deckAMaxOffsetMs)
        assertEquals(0L, bounds4.deckBMinOffsetMs)
        assertEquals(40_000L, bounds4.deckBMaxOffsetMs)

        // Expanding bars to 16 clamps window to min(32s, 30s) = 30s while keeping 40% scroll room open
        val bounds16 = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = 16,
            durAMs = 200_000L,
            durBMs = 120_000L,
            bpmATenths = 1200,
            bpmBTenths = 1200
        )
        assertEquals(30_000L, bounds16.windowMs)
        assertEquals(-50_000L, bounds16.deckAMinOffsetMs)
        assertEquals(18_000L, bounds16.deckBMaxOffsetMs)

        // Out-of-range Deck B offset of +50_000ms auto-clamps back to +18_000ms
        val clampedB = 50_000L.coerceIn(bounds16.deckBMinOffsetMs, bounds16.deckBMaxOffsetMs)
        assertEquals(18_000L, clampedB)
    }

    @Test
    fun `allowedTransitionBars soft-decouples 8 and 16 bars on wide BPM ratio or missing BPM`() {
        val matched = StudioUiState(deckABpmTenths = 1200, deckBBpmTenths = 1280)
        assertEquals(listOf(2, 4, 8, 16), DualDeckStudioEngine.allowedTransitionBars(matched))
        assertTrue(TransitionCurveMath.evaluateBarAvailability(matched).beatmatchAvailable)

        // 100 / 145 = 0.69 < 0.85 -> still allows 8/16 bars without beatmatch
        val wideDiff = StudioUiState(deckABpmTenths = 1000, deckBBpmTenths = 1450)
        val wideAvail = TransitionCurveMath.evaluateBarAvailability(wideDiff)
        assertEquals(listOf(2, 4, 8, 16), wideAvail.allowedBars)
        assertFalse(wideAvail.beatmatchAvailable)
        assertNotNull(wideAvail.beatmatchAdvisory)

        val missingBpm = StudioUiState(deckABpmTenths = null, deckBBpmTenths = 1200)
        val missingAvail = TransitionCurveMath.evaluateBarAvailability(missingBpm)
        assertEquals(listOf(2, 4, 8, 16), missingAvail.allowedBars)
        assertFalse(missingAvail.beatmatchAvailable)
        assertNotNull(missingAvail.beatmatchAdvisory)

        val outOfRangeBpm = StudioUiState(deckABpmTenths = 500, deckBBpmTenths = 1200)
        val oorAvail = TransitionCurveMath.evaluateBarAvailability(outOfRangeBpm)
        assertEquals(listOf(2, 4, 8, 16), oorAvail.allowedBars)
        assertFalse(oorAvail.beatmatchAvailable)
        assertNotNull(oorAvail.beatmatchAdvisory)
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
    fun `spec 1 window cap enforces D_max 22_5s safety floor and 35s ceiling`() {
        val dMax = TransitionCurveMath.computeTransitionWindowMs(
            bars = 16,
            durAMs = 90_000L,
            durBMs = 300_000L,
            bpmATenths = 1200,
            bpmBTenths = 1200
        )
        assertEquals(22_500L, dMax)

        // 4s track -> D_max = 1_000ms; floor 2_000ms MUST be capped to 1_000ms
        val tiny4s = TransitionCurveMath.computeTransitionWindowMs(
            bars = 8,
            durAMs = 4_000L,
            durBMs = 20_000L,
            bpmATenths = 1200,
            bpmBTenths = 1200
        )
        assertEquals(1_000L, tiny4s)

        // 400s tracks, 16 bars @ 70 BPM = 54.8s -> capped at 35s Opsi A ceiling
        val ceil35s = TransitionCurveMath.computeTransitionWindowMs(
            bars = 16,
            durAMs = 400_000L,
            durBMs = 400_000L,
            bpmATenths = 700,
            bpmBTenths = 700
        )
        assertEquals(35_000L, ceil35s)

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
        DualDeckStudioEngine.clearSharedDeckCacheForTest()
        try {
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
            assertTrue(engine.cachedBufferKeysForTest().contains(MixTransitionKeys.deckCacheKey("track-B", isDeckA = true)))
            assertTrue(engine.cachedBufferKeysForTest().contains("track-B_OUTRO"))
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
            // 124 BPM beat grid = 483.87 ms -> rounds to 484 ms (NOT hardcoded 500 ms)
            assertEquals(484L, DualDeckStudioEngine.snapOffsetToBeatGridMs(500L, 1240, 0L, 10_000L))
            assertEquals(-484L, DualDeckStudioEngine.snapOffsetToBeatGridMs(-500L, 1240, -10_000L, 0L))
        } finally {
            DualDeckStudioEngine.clearSharedDeckCacheForTest()
        }
    }

    @Test
    fun `TrailingShortRingBuffer retains final outro samples and stereo alignment on early seek`() {
        val windowFrames = 2_000
        val totalFrames = 5_000 // Simulates SEEK_TO_PREVIOUS_SYNC landing 3000 frames early
        val ring = TrailingShortRingBuffer(windowFrames * 2)
        for (f in 0 until totalFrames) {
            ring.addStereoFrame(f.toShort(), (-f).toShort())
        }
        val out = ring.toShortArray()
        assertEquals(windowFrames * 2, out.size)
        val firstRetainedFrame = totalFrames - windowFrames
        for (i in 0 until windowFrames) {
            val expected = firstRetainedFrame + i
            assertEquals("Left frame mismatch at $i", expected.toShort(), out[i * 2])
            assertEquals("Right frame mismatch at $i", (-expected).toShort(), out[i * 2 + 1])
        }
    }

    @Test
    fun `StereoResampler 48k to 44_1k suppresses 10 kHz aliasing spur below -35 dB`() {
        val srcRate = 48_000
        val dstRate = DualDeckStudioEngine.TARGET_SAMPLE_RATE
        val freq = 10_000.0
        val totalSrcFrames = 24_000
        val resampler = StereoResampler(dstRate)
        val sink = PrimitiveShortBuffer(totalSrcFrames * 2)
        val chunkFrames = 1_024
        var cursor = 0
        while (cursor < totalSrcFrames) {
            val count = minOf(chunkFrames, totalSrcFrames - cursor)
            val chunk = ShortArray(count * 2)
            for (i in 0 until count) {
                val sample = (sin(2.0 * PI * freq * (cursor + i) / srcRate) * 24_000.0).toInt().toShort()
                chunk[i * 2] = sample
                chunk[i * 2 + 1] = sample
            }
            resampler.processChunk(chunk, chunk.size, srcChannels = 2, srcRate = srcRate, dst = sink)
            cursor += count
        }
        val pcm = sink.toShortArray()
        val numFrames = pcm.size / 2
        val n = 4_096
        val start = (numFrames / 2) - (n / 2)
        val hann = DoubleArray(n) { i -> 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1))) }
        fun magAt(targetHz: Double): Double {
            var re = 0.0
            var im = 0.0
            for (i in 0 until n) {
                val x = (pcm[(start + i) * 2] / 32_768.0) * hann[i]
                val ang = 2.0 * PI * targetHz * i / dstRate
                re += x * cos(ang)
                im -= x * sin(ang)
            }
            return hypot(re, im)
        }
        val m10k = magAt(10_000.0)
        val m61k = magAt(6_100.0)
        val spurDb = 20.0 * log10((m61k / m10k).coerceAtLeast(1e-9))
        assertTrue("Expected fundamental 10 kHz tone present, got mag=$m10k", m10k > 200.0)
        assertTrue("Expected 6.1 kHz aliasing spur < -35 dB (was -11.41 dB), got $spurDb dB", spurDb < -35.0)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `selectPreset while playing captures old preset for fade-out preserves bars and offsets and handles zero-delta drag`() {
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
        fun fakeTrack(id: String, durMs: Long = 180_000L, bpm: Int? = 1200) = TrackEntity(
            id = id,
            sourceType = SourceType.LOCAL_SAF,
            externalId = id,
            title = "Track $id",
            artist = "Artist",
            durationMs = durMs,
            codec = "WAV",
            sampleRateHz = 44_100,
            bitDepth = 16,
            bitrateKbps = 1411,
            isLossless = true,
            streamOrUri = "file:///tmp/$id.wav",
            bpmTenths = bpm,
            camelotKey = "8A",
            updatedAtMs = 1L
        )
        fun fakeBuf(t: TrackEntity, decodedMs: Long = 55_000L, bpm: Int = 1200) = DecodedDeckBuffer(
            track = t,
            interleavedStereo44k = ShortArray(44_100 * 2),
            durationMs = decodedMs,
            analysis = com.spofy.app.audio.analysis.CuepointAnalysis(bpm, 0L, decodedMs),
            waveformPeaks = List(8) { RgbWaveformBin(0.5f, 0.5f, 0.5f) },
            keyLabel = "8A"
        )
        val tA = fakeTrack("a-long", durMs = 600_000L, bpm = 1200)
        val tB = fakeTrack("b-long", durMs = 600_000L, bpm = 1200)
        engine.seedDeckCacheForTest(tA.id, fakeBuf(tA, decodedMs = 55_000L, bpm = 1200))
        engine.seedDeckCacheForTest(tB.id, fakeBuf(tB, decodedMs = 55_000L, bpm = 1200))

        val scope = TestScope(StandardTestDispatcher())
        engine.openEdgePair(scope, MixEdgeKey("pl", "1", "2"), tA, tB, null)
        // Effective scroll zone MUST clamp 600s*40% (240s) down to decoded 55s while window cap stays 35s
        assertEquals(55_000L, engine.state.value.effectiveMaxZoneMs)
        assertEquals(35_000L, engine.state.value.maxTransitionWindowMs)
        assertEquals(240_000L, engine.state.value.targetMaxScrollZoneAMs)
        assertEquals(55_000L, engine.state.value.maxScrollZoneAMs)
        assertTrue(engine.state.value.deckAMinOffsetMs >= -55_000L)

        engine.setTransitionBars(2)
        engine.commitWaveformDrag(isDeckA = true, targetOffsetMs = -1_000L, resumeIfWasPlaying = false)
        engine.commitWaveformDrag(isDeckA = false, targetOffsetMs = 1_000L, resumeIfWasPlaying = false)
        engine.selectPreset(TransitionPreset.DISSOLVE)
        assertEquals(2, engine.state.value.transitionBars)
        assertEquals(-1_000L, engine.state.value.deckAOffsetMs)
        assertEquals(1_000L, engine.state.value.deckBOffsetMs)

        // Switching while playing captures OLD preset (DISSOLVE) for fade-out before applying FADE
        engine.setPlayingStateForTest(true)
        engine.selectPreset(TransitionPreset.FADE)
        assertEquals(TransitionPreset.DISSOLVE, engine.peekPendingFadeOutStateForTest()?.preset)
        assertEquals(TransitionPreset.FADE, engine.state.value.preset)
        assertEquals(2, engine.state.value.transitionBars)
        assertEquals(-1_000L, engine.state.value.deckAOffsetMs)
        assertEquals(1_000L, engine.state.value.deckBOffsetMs)

        // Zero-delta drag commit must preserve playheadFraction (not reset to 0f)
        engine.setPlayingStateForTest(false)
        engine.scrubPlayhead(0.4f)
        engine.commitWaveformDrag(isDeckA = true, targetOffsetMs = -1_000L, resumeIfWasPlaying = false)
        assertEquals(0.4f, engine.state.value.playheadFraction, 1e-5f)

        // Cold openEdgePair with saved bars=16, offset=-4000, looping=BEAT_2 restores once real BPM/dur decode
        val coldA = fakeTrack("cold-a", durMs = 0L, bpm = null)
        val coldB = fakeTrack("cold-b", durMs = 0L, bpm = null)
        val saved = com.spofy.app.data.db.PlaylistTransitionEntity(
            id = "pl|cold-a|cold-b",
            playlistId = "pl",
            fromTrackId = "cold-a",
            toTrackId = "cold-b",
            presetName = TransitionPreset.BLEND.name,
            transitionBars = 16,
            volumeStyle = VolumeTransitionStyle.OVERLAP.name,
            eqStyle = DualDeckStudioEngine.encodeEqAndBass(EqTransitionStyle.THREE_BAND_FADE, BassSwapStyle.CENTRE_BASS_SWAP),
            filterStyle = FilterTransitionStyle.NONE.name,
            effectStyle = EffectTransitionStyle.NONE.name,
            loopingStyle = DualDeckStudioEngine.encodeLoopAndTarget(LoopingTransitionStyle.BEAT_2, LoopTarget.OUTRO_A),
            beatmatchingEnabled = true,
            deckAOffsetMs = -4_000L,
            deckBOffsetMs = 0L,
            customVolumeMidpoint = Float.NaN, // Also verifies NaN sanitization!
            customVolumeFloorB = Float.NaN,
            customEqSwapPos = Float.NaN,
            customFilterIntensity = Float.NaN,
            customEffectMix = Float.NaN,
            isCustom = true,
            updatedAtMs = 1L
        )
        val coldEdge = MixEdgeKey("pl", "c1", "c2")
        engine.openEdgePair(scope, coldEdge, coldA, coldB, saved)
        engine.resolvePendingPostDecodeForTest(
            coldEdge,
            fakeBuf(coldA.copy(durationMs = 240_000L), decodedMs = 55_000L, bpm = 1200),
            fakeBuf(coldB.copy(durationMs = 240_000L), decodedMs = 55_000L, bpm = 1240)
        )
        assertEquals(TransitionPreset.BLEND, engine.state.value.preset)
        assertEquals(16, engine.state.value.transitionBars)
        assertEquals(-4_000L, engine.state.value.deckAOffsetMs)
        assertEquals(LoopingTransitionStyle.BEAT_2, engine.state.value.loopingStyle)
        assertTrue(engine.state.value.customVolumeMidpoint.isFinite())
        assertTrue(engine.state.value.customVolumeFloorB.isFinite())
        assertTrue(engine.state.value.customEqSwapPos.isFinite())
        assertTrue(engine.state.value.customFilterIntensity.isFinite())
        assertTrue(engine.state.value.customEffectMix.isFinite())

        // disposePreview clears loading spinners cleanly
        val coldEdge2 = MixEdgeKey("pl", "c3", "c4")
        engine.openEdgePair(scope, coldEdge2, fakeTrack("x1"), fakeTrack("x2"), null)
        assertTrue(engine.state.value.deckALoading || engine.state.value.deckBLoading)
        engine.disposePreview("test_cancel")
        assertFalse(engine.state.value.deckALoading)
        assertFalse(engine.state.value.deckBLoading)
    }

    @Test
    fun `loop wrap effective span keeps zero drift across 4 plus repeats and BLEND avoids bass hole`() {
        val sr = DualDeckStudioEngine.TARGET_SAMPLE_RATE
        val loopStart = 4_000
        val loopSpan = 12_000
        val totalFrames = loopStart + loopSpan // EOF equals loop end
        val effSpan = TransitionDspKernel.computeEffectiveLoopSpan(loopStart, loopSpan, totalFrames, isDeckB = false)
        assertEquals("Pre-head crossfade must preserve exact musical loopSpan (0 drift across 4+ repeats)", loopSpan, effSpan)
        val after4Repeats = (loopStart + 4 * effSpan) - loopStart
        assertEquals(4 * loopSpan, after4Repeats)

        // BLEND midHighScale uses high-shelf @ 280 Hz so 60 Hz bass is NOT double-cut by ~-5..-7 dB
        val frames = 16_384
        val bass60 = ShortArray(frames * 2) { idx ->
            (sin(2.0 * PI * 60.0 * (idx / 2) / sr) * 18_000.0).toInt().toShort()
        }
        fun measureRms(st: StudioUiState): Double {
            val dsp = TransitionDspKernel.TransitionDspState(sr)
            val block = 1_024
            val out = FloatArray(block * 2)
            var sumSq = 0.0
            var count = 0
            for (step in 0 until 8) {
                TransitionDspKernel.renderMixBlock(
                    bufA = bass60, bufB = null, framesA = frames, framesB = 0,
                    startFrameA = step * block, startFrameB = 0, tempoRatioB = 1f,
                    numFrames = block, progress = 0.45f, st = st, dsp = dsp, outInterleaved = out
                )
                if (step >= 4) {
                    for (s in out) {
                        sumSq += s * s
                        count++
                    }
                }
            }
            return sqrt(sumSq / count)
        }
        val refOverlap = measureRms(
            StudioUiState(
                volumeStyle = VolumeTransitionStyle.OVERLAP,
                bassStyle = BassSwapStyle.CENTRE_BASS_SWAP,
                eqStyle = EqTransitionStyle.NONE,
                filterStyle = FilterTransitionStyle.NONE
            )
        )
        val blendMidDuck = measureRms(
            StudioUiState(
                volumeStyle = VolumeTransitionStyle.OVERLAP,
                bassStyle = BassSwapStyle.CENTRE_BASS_SWAP,
                eqStyle = EqTransitionStyle.THREE_BAND_FADE,
                filterStyle = FilterTransitionStyle.NONE
            )
        )
        val diffDb = 20.0 * log10((blendMidDuck / refOverlap).coerceAtLeast(1e-6))
        assertTrue("Expected BLEND 60 Hz bass within 2.5 dB of dry bass (got $diffDb dB)", abs(diffDb) < 2.5)
    }

    @Test
    fun `writeFloatsWithRetry delivers 100 percent of floats across 50 percent partial AudioTrack writes`() {
        val totalFloats = 2_048 // 1024 stereo frames
        var calls = 0
        var partials = 0
        val offsets = ArrayList<Int>()
        val written = DualDeckStudioEngine.writeFloatsWithRetry(
            totalFloats = totalFloats,
            shouldAbort = { false },
            writeFn = { off, req ->
                calls++
                offsets.add(off)
                // Simulate emulator partial write returning exactly 1024 floats (50%) when req > 1024
                if (req > 1_024) 1_024 else req
            },
            onPartialWrite = { _, _, _ -> partials++ }
        )
        assertEquals(totalFloats, written)
        assertEquals(2, calls)
        assertEquals(1, partials)
        assertEquals(listOf(0, 1_024), offsets)

        // Error propagates immediately without spinning
        val err = DualDeckStudioEngine.writeFloatsWithRetry(
            totalFloats = totalFloats,
            shouldAbort = { false },
            writeFn = { _, _ -> -3 }
        )
        assertEquals(-3, err)
    }

    private fun newTestEngine(): DualDeckStudioEngine {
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
        return DualDeckStudioEngine(
            context = ContextWrapper(null),
            dao = daoProxy,
            okHttpClient = okHttp,
            ytMusicClient = YouTubeMusicClient(okHttp)
        )
    }

    private fun fakeStudioTrack(id: String, durMs: Long, bpm: Int? = 1200) = TrackEntity(
        id = id,
        sourceType = SourceType.LOCAL_SAF,
        externalId = id,
        title = "Track $id",
        artist = "Artist",
        durationMs = durMs,
        codec = "WAV",
        sampleRateHz = 44_100,
        bitDepth = 16,
        bitrateKbps = 1411,
        isLossless = true,
        streamOrUri = "file:///tmp/$id.wav",
        bpmTenths = bpm,
        camelotKey = "8A",
        updatedAtMs = 1L
    )

    private fun fakeStudioBuf(
        t: TrackEntity,
        decodedMs: Long,
        bpm: Int = 1200,
        confidence: Float = 0.9f,
        pcm: ShortArray = ShortArray(44_100 * 2)
    ) = DecodedDeckBuffer(
        track = t,
        interleavedStereo44k = pcm,
        durationMs = decodedMs,
        analysis = com.spofy.app.audio.analysis.CuepointAnalysis(bpm, 0L, decodedMs, beatGridConfidence = confidence),
        waveformPeaks = List(8) { RgbWaveformBin(0.5f, 0.5f, 0.5f) },
        keyLabel = "8A"
    )

    @Test
    fun `opsi A short 30s track unlocks 4_5s scroll room and locks redundant 8 and 16 bars with reason`() {
        val bounds4 = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = 4,
            durAMs = 30_000L,
            durBMs = 30_000L,
            bpmATenths = 1200,
            bpmBTenths = 1200,
            maxUsableZoneAMs = 30_000L,
            maxUsableZoneBMs = 30_000L
        )
        assertEquals(7_500L, bounds4.maxTransitionWindowMs)
        assertEquals(7_500L, bounds4.windowMs)
        assertEquals(12_000L, bounds4.targetMaxScrollZoneAMs)
        assertEquals(12_000L, bounds4.maxScrollZoneAMs)
        assertEquals(-4_500L, bounds4.deckAMinOffsetMs)
        assertEquals(4_500L, bounds4.deckBMaxOffsetMs)

        val shortTrack = fakeStudioTrack("short-30s", durMs = 30_000L, bpm = 1200)
        val avail = TransitionCurveMath.evaluateBarAvailability(
            StudioUiState(
                deckATrack = shortTrack,
                deckBTrack = shortTrack,
                deckABpmTenths = 1200,
                deckBBpmTenths = 1200,
                deckADecodedDurationMs = 30_000L,
                deckBDecodedDurationMs = 30_000L
            )
        )
        assertEquals(listOf(2, 4), avail.allowedBars)
        assertNotNull(avail.lockReason)
        assertTrue(avail.lockReason!!.contains("7.5"))
        assertTrue(avail.lockReason!!.contains("terkunci", ignoreCase = true))
    }

    @Test
    fun `opsi A normal 3 to 6 min tracks decouple 35s window cap from 55s buffer and report distinct percentages`() {
        // 180s @ 120 BPM 16 bars -> full 32s window (unclipped!), scroll zone 55s, scroll room 23s
        val bounds180 = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = 16,
            durAMs = 180_000L,
            durBMs = 180_000L,
            bpmATenths = 1200,
            bpmBTenths = 1200,
            maxUsableZoneAMs = 55_000L,
            maxUsableZoneBMs = 55_000L
        )
        assertEquals(35_000L, bounds180.maxTransitionWindowMs)
        assertEquals(32_000L, bounds180.windowMs)
        assertEquals(72_000L, bounds180.targetMaxScrollZoneAMs)
        assertEquals(55_000L, bounds180.maxScrollZoneAMs)
        assertEquals(-23_000L, bounds180.deckAMinOffsetMs)
        assertEquals(23_000L, bounds180.deckBMaxOffsetMs)

        // 357s vs 308s @ 119/111 BPM 16 bars -> maxWin 35s, window 32.268s, ALL bars unlocked
        val tA = fakeStudioTrack("t357", durMs = 357_000L, bpm = 1190)
        val tB = fakeStudioTrack("t308", durMs = 308_000L, bpm = 1110)
        val boundsLong = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = 16,
            durAMs = 357_000L,
            durBMs = 308_000L,
            bpmATenths = 1190,
            bpmBTenths = 1110,
            maxUsableZoneAMs = 55_000L,
            maxUsableZoneBMs = 55_000L
        )
        assertEquals(35_000L, boundsLong.maxTransitionWindowMs)
        assertEquals(32_268L, boundsLong.windowMs)
        assertEquals(142_800L, boundsLong.targetMaxScrollZoneAMs)
        assertEquals(123_200L, boundsLong.targetMaxScrollZoneBMs)
        assertEquals(55_000L, boundsLong.maxScrollZoneAMs)
        assertEquals(55_000L, boundsLong.maxScrollZoneBMs)
        assertEquals(-22_732L, boundsLong.deckAMinOffsetMs)
        assertEquals(22_732L, boundsLong.deckBMaxOffsetMs)

        val availLong = TransitionCurveMath.evaluateBarAvailability(
            StudioUiState(
                deckATrack = tA,
                deckBTrack = tB,
                deckABpmTenths = 1190,
                deckBBpmTenths = 1110,
                deckADecodedDurationMs = 55_000L,
                deckBDecodedDurationMs = 55_000L
            )
        )
        assertEquals(listOf(2, 4, 8, 16), availLong.allowedBars)
        assertNull(availLong.lockReason)

        val pctA = TransitionCurveMath.computeTrackPercentOfDuration(boundsLong.windowMs, 357_000L)
        val pctB = TransitionCurveMath.computeTrackPercentOfDuration(boundsLong.windowMs, 308_000L)
        assertNotNull(pctA)
        assertNotNull(pctB)
        assertEquals(9.04f, pctA!!, 0.05f)
        assertEquals(10.48f, pctB!!, 0.05f)
        assertNull(TransitionCurveMath.computeTrackPercentOfDuration(8_000L, 0L))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `opsi A bar switch auto-snaps offset clamps partial 22s buffer and locks unstable beatgrid`() {
        val engine = newTestEngine()
        val tA = fakeStudioTrack("snap-a", durMs = 357_000L, bpm = 1190)
        val tB = fakeStudioTrack("snap-b", durMs = 308_000L, bpm = 1110)
        val bufA = fakeStudioBuf(tA, decodedMs = 55_000L, bpm = 1190, confidence = 0.85f)
        val bufB = fakeStudioBuf(tB, decodedMs = 55_000L, bpm = 1110, confidence = 0.85f)
        engine.seedDeckCacheForTest(tA.id, bufA)
        engine.seedDeckCacheForTest(tB.id, bufB)

        val scope = TestScope(StandardTestDispatcher())
        engine.openEdgePair(scope, MixEdgeKey("pl", "s1", "s2"), tA, tB, null)
        assertEquals(listOf(2, 4, 8, 16), engine.state.value.allowedBars)
        assertNull(engine.state.value.barLockReason)

        // Start at 2 bars with a deep -40s scroll offset, then switch to 16 bars -> auto-snap onto exact 119 BPM beat
        engine.setTransitionBars(2)
        engine.commitWaveformDrag(isDeckA = true, targetOffsetMs = -40_000L, resumeIfWasPlaying = false)
        assertTrue(engine.state.value.deckAOffsetMs < -30_000L)
        engine.setTransitionBars(16)
        val snappedA = engine.state.value.deckAOffsetMs
        assertTrue("Expected snappedA inside [-22_732, 0], got $snappedA", snappedA in -22_732L..0L)
        val beatMs = 600_000.0 / 1190.0
        val nearestBeat = kotlin.math.round(snappedA / beatMs) * beatMs
        assertTrue("Expected offset snapped to 119 BPM beatgrid (off by ${abs(snappedA - nearestBeat)} ms)", abs(snappedA - nearestBeat) <= 1.0)

        // Partial 22s decoded buffer clamps both maxTransitionWindowMs and scroll zones 1:1
        val partialBufA = fakeStudioBuf(tA, decodedMs = 22_000L, bpm = 1190, confidence = 0.85f)
        val partialBufB = fakeStudioBuf(tB, decodedMs = 22_000L, bpm = 1110, confidence = 0.85f)
        val partialState = engine.normalizeStateForBuffers(
            engine.state.value.copy(transitionBars = 16, deckAOffsetMs = -30_000L),
            partialBufA,
            partialBufB
        )
        assertEquals(22_000L, partialState.maxTransitionWindowMs)
        assertEquals(22_000L, partialState.maxScrollZoneAMs)
        assertEquals(22_000L, partialState.maxScrollZoneBMs)
        assertEquals(22_000L, partialState.transitionWindowMs)
        assertEquals(0L, partialState.deckAOffsetMs)

        // Low beatgrid confidence soft-decouples: 8/16 stay unlocked with advisory & beatmatch disabled
        val lowConfBufA = fakeStudioBuf(tA, decodedMs = 55_000L, bpm = 1190, confidence = 0.20f)
        val lowConfAvail = TransitionCurveMath.evaluateBarAvailability(
            StudioUiState(deckATrack = tA, deckBTrack = tB, deckABpmTenths = 1190, deckBBpmTenths = 1110),
            lowConfBufA,
            bufB
        )
        assertEquals(listOf(2, 4, 8, 16), lowConfAvail.allowedBars)
        assertFalse(lowConfAvail.beatmatchAvailable)
        assertTrue(lowConfAvail.beatmatchAdvisory?.contains("Beatgrid", ignoreCase = true) == true)

        // Wide BPM ratio unlocks 8/16 bars (no duration cap) with advisory naming both BPMs
        val ratioAvail = TransitionCurveMath.evaluateBarAvailability(
            StudioUiState(deckABpmTenths = 1000, deckBBpmTenths = 1450)
        )
        assertEquals(listOf(2, 4, 8, 16), ratioAvail.allowedBars)
        assertFalse(ratioAvail.beatmatchAvailable)
        assertTrue(ratioAvail.beatmatchAdvisory?.contains("100") == true && ratioAvail.beatmatchAdvisory?.contains("145") == true)

        // Missing BPM unlocks 8/16 bars with detection advisory
        val missingAvail = TransitionCurveMath.evaluateBarAvailability(
            StudioUiState(deckABpmTenths = null, deckBBpmTenths = 1200)
        )
        assertEquals(listOf(2, 4, 8, 16), missingAvail.allowedBars)
        assertFalse(missingAvail.beatmatchAvailable)
        assertTrue(missingAvail.beatmatchAdvisory?.contains("BPM belum terdeteksi", ignoreCase = true) == true)
    }

    @Test
    fun `opsi A wider -28s and +28s offsets map 1 to 1 into renderMixBlock PCM frames inside 55s buffer`() {
        val sr = DualDeckStudioEngine.TARGET_SAMPLE_RATE
        val frames55s = sr * 55
        val bufAPcm = ShortArray(frames55s * 2)
        val bufBPcm = ShortArray(frames55s * 2)
        // Deck A marker tone (440 Hz) strictly at 11.0s..12.0s (aStart when offsetA = -28s, win = 16s)
        val aMarkerStart = sr * 11
        val aMarkerEnd = sr * 12
        for (f in aMarkerStart until aMarkerEnd) {
            val s = (sin(2.0 * PI * 440.0 * f / sr) * 16_000.0).toInt().toShort()
            bufAPcm[f * 2] = s
            bufAPcm[f * 2 + 1] = s
        }
        // Deck B marker tone (660 Hz) strictly at 28.0s..29.0s (bIntro when offsetB = +28s)
        val bMarkerStart = sr * 28
        val bMarkerEnd = sr * 29
        for (f in bMarkerStart until bMarkerEnd) {
            val s = (sin(2.0 * PI * 660.0 * f / sr) * 16_000.0).toInt().toShort()
            bufBPcm[f * 2] = s
            bufBPcm[f * 2 + 1] = s
        }

        val tA = fakeStudioTrack("pcm-a", durMs = 240_000L, bpm = 1200)
        val tB = fakeStudioTrack("pcm-b", durMs = 240_000L, bpm = 1200)
        val bufA = fakeStudioBuf(tA, decodedMs = 55_000L, bpm = 1200, pcm = bufAPcm)
        val bufB = fakeStudioBuf(tB, decodedMs = 55_000L, bpm = 1200, pcm = bufBPcm)
        val st = StudioUiState(
            deckATrack = tA,
            deckBTrack = tB,
            deckABpmTenths = 1200,
            deckBBpmTenths = 1200,
            deckADecodedDurationMs = 55_000L,
            deckBDecodedDurationMs = 55_000L,
            transitionBars = 8, // 16s window -> offset bounds [-39s..0] and [0..+39s]
            deckAOffsetMs = -28_000L,
            deckBOffsetMs = 28_000L,
            volumeStyle = VolumeTransitionStyle.SMOOTH_CROSSFADE,
            bassStyle = BassSwapStyle.NONE,
            eqStyle = EqTransitionStyle.NONE,
            filterStyle = FilterTransitionStyle.NONE,
            effectStyle = EffectTransitionStyle.NONE
        )
        val engine = newTestEngine()
        val (aStart, winFrames) = engine.computeTransitionWindowFrames(st, bufA, bufB)
        val bIntro = engine.computeDeckBIntroStartFrame(st, bufA, bufB)
        assertEquals(sr * 16, winFrames)
        assertEquals(aMarkerStart, aStart)
        assertEquals(bMarkerStart, bIntro)

        val block = 512
        val out = FloatArray(block * 2)
        // Progress 0f -> pure Deck A marker at exact frame aStart
        val dspA = TransitionDspKernel.TransitionDspState(sr)
        TransitionDspKernel.renderMixBlock(
            bufA = bufAPcm, bufB = bufBPcm, framesA = frames55s, framesB = frames55s,
            startFrameA = aStart, startFrameB = bIntro, tempoRatioB = 1f,
            numFrames = block, progress = 0f, st = st, dsp = dspA, outInterleaved = out
        )
        for (i in 0 until block) {
            val expected = bufAPcm[(aStart + i) * 2] / 32_768f
            assertEquals("Deck A PCM mismatch at frame $i", expected, out[i * 2], 1e-4f)
        }

        // Progress 1f -> pure Deck B marker at exact frame bIntro
        val dspB = TransitionDspKernel.TransitionDspState(sr)
        TransitionDspKernel.renderMixBlock(
            bufA = bufAPcm, bufB = bufBPcm, framesA = frames55s, framesB = frames55s,
            startFrameA = aStart, startFrameB = bIntro, tempoRatioB = 1f,
            numFrames = block, progress = 1f, st = st, dsp = dspB, outInterleaved = out
        )
        for (i in 0 until block) {
            val expected = bufBPcm[(bMarkerStart + i) * 2] / 32_768f
            assertEquals("Deck B PCM mismatch at frame $i", expected, out[i * 2], 1e-4f)
        }

        // Edge safety: tempo-stretched Deck B past 55s EOF stays finite and bounded
        val dspEdge = TransitionDspKernel.TransitionDspState(sr)
        TransitionDspKernel.renderMixBlock(
            bufA = bufAPcm, bufB = bufBPcm, framesA = frames55s, framesB = frames55s,
            startFrameA = sr * 54, startFrameB = frames55s - 100, tempoRatioB = 1.15f,
            numFrames = block, progress = 0.9f, st = st, dsp = dspEdge, outInterleaved = out
        )
        assertTrue(out.all { it.isFinite() && abs(it) <= 0.892f })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `sourceDurationMs preserves real 313s and 235s track durations when caller passes 0ms and resets stale offset on track swap`() = kotlinx.coroutines.test.runTest {
        val engine = newTestEngine()
        // Callers from Home/Search often pass durationMs = 0L; decoded buffer retains only 55s PCM slice
        val passedA = fakeStudioTrack("ytm:negoro", durMs = 0L, bpm = 1247)
        val passedB = fakeStudioTrack("ytm:iqro", durMs = 0L, bpm = 1326)
        val bufA = DecodedDeckBuffer(
            track = passedA.copy(durationMs = 313_000L),
            interleavedStereo44k = ShortArray(44_100 * 2),
            durationMs = 55_000L,
            analysis = com.spofy.app.audio.analysis.CuepointAnalysis(1247, 0L, 55_000L, beatGridConfidence = 0.65f),
            waveformPeaks = List(8) { RgbWaveformBin(0.5f, 0.5f, 0.5f) },
            keyLabel = "12B",
            sourceDurationMs = 313_000L
        )
        val bufB = DecodedDeckBuffer(
            track = passedB.copy(durationMs = 235_000L),
            interleavedStereo44k = ShortArray(44_100 * 2),
            durationMs = 55_000L,
            analysis = com.spofy.app.audio.analysis.CuepointAnalysis(1326, 0L, 55_000L, beatGridConfidence = 0.62f),
            waveformPeaks = List(8) { RgbWaveformBin(0.5f, 0.5f, 0.5f) },
            keyLabel = "8B",
            sourceDurationMs = 235_000L
        )

        // Preload short 30s pair with non-zero offset, then replace decks via loadTrackToDeck(durMs = 0L)
        val shortA = fakeStudioTrack("short-a", durMs = 30_000L, bpm = 1200)
        val shortB = fakeStudioTrack("short-b", durMs = 30_000L, bpm = 1240)
        engine.seedDeckCacheForTest(shortA.id, fakeStudioBuf(shortA, decodedMs = 30_000L, bpm = 1200))
        engine.seedDeckCacheForTest(shortB.id, fakeStudioBuf(shortB, decodedMs = 30_000L, bpm = 1240))
        engine.openEdgePair(this, MixEdgeKey("pl", "1", "2"), shortA, shortB, null)
        engine.commitWaveformDrag(isDeckA = true, targetOffsetMs = -10_500L, resumeIfWasPlaying = false)
        engine.commitWaveformDrag(isDeckA = false, targetOffsetMs = 10_500L, resumeIfWasPlaying = false)

        engine.seedDeckCacheForTest(passedA.id, bufA)
        engine.seedDeckCacheForTest(passedB.id, bufB)
        engine.loadTrackToDeck(isDeckA = true, track = passedA)
        engine.loadTrackToDeck(isDeckA = false, track = passedB)

        val st = engine.state.value
        assertEquals(313_000L, st.deckATrack?.durationMs)
        assertEquals(235_000L, st.deckBTrack?.durationMs)
        assertEquals(55_000L, st.deckADecodedDurationMs)
        assertEquals(55_000L, st.deckBDecodedDurationMs)
        assertEquals(125_200L, st.targetMaxScrollZoneAMs)
        assertEquals(94_000L, st.targetMaxScrollZoneBMs)
        assertEquals(55_000L, st.maxScrollZoneAMs)
        assertEquals(55_000L, st.maxScrollZoneBMs)
        assertEquals(35_000L, st.maxTransitionWindowMs)
        assertEquals(listOf(2, 4, 8, 16), st.allowedBars)
        assertNull(st.barLockReason)
        assertEquals(0L, st.deckAOffsetMs)
        assertEquals(0L, st.deckBOffsetMs)

        // Distinct per-track percentages at 16 bars @ 124.7 BPM (~30.79s)
        val win16 = TransitionCurveMath.computeTransitionWindowMs(16, 313_000L, 235_000L, 1247, 1326, 55_000L)
        val pctA = TransitionCurveMath.computeTrackPercentOfDuration(win16, st.deckATrack!!.durationMs)!!
        val pctB = TransitionCurveMath.computeTrackPercentOfDuration(win16, st.deckBTrack!!.durationMs)!!
        assertTrue("Expected distinct A/B percentages: A=$pctA B=$pctB", abs(pctA - pctB) >= 2.0f)
    }

    @Test
    fun `computePlaylistTransitionTiming matches trigger handoff loop and NO_TRANSITION rules`() {
        val engine = newTestEngine()
        val sr = DualDeckStudioEngine.TARGET_SAMPLE_RATE
        val shortA = fakeStudioTrack("pl-a", durMs = 30_000L, bpm = 1200)
        val shortB = fakeStudioTrack("pl-b", durMs = 30_000L, bpm = 1200)
        val bufA = fakeStudioBuf(shortA, decodedMs = 30_000L, bpm = 1200, pcm = ShortArray(sr * 30 * 2))
        val bufB = fakeStudioBuf(shortB, decodedMs = 30_000L, bpm = 1200, pcm = ShortArray(sr * 30 * 2))

        // 4 bars @ 120 BPM on 30s track -> maxCap 4.5s, win = 4.5s, offA = -4s -> trigger = 21.5s, offB = +2s -> handoff = 6.5s
        val stFade = StudioUiState(
            deckATrack = shortA,
            deckBTrack = shortB,
            deckABpmTenths = 1200,
            deckBBpmTenths = 1200,
            deckADecodedDurationMs = 30_000L,
            deckBDecodedDurationMs = 30_000L,
            preset = TransitionPreset.FADE,
            transitionBars = 4,
            beatmatchingEnabled = false,
            deckAOffsetMs = -4_000L,
            deckBOffsetMs = 2_000L,
            effectStyle = EffectTransitionStyle.NONE,
            loopingStyle = LoopingTransitionStyle.NONE
        )
        val tFade = engine.computePlaylistTransitionTiming(stFade, bufA, bufB)
        assertFalse(tFade.skipTransition)
        assertEquals(7_500L, tFade.transitionWindowMs)
        assertEquals(0L, tFade.fxTailMs)
        assertEquals(18_500L, tFade.triggerPosAMs)
        assertEquals(9_500L, tFade.handoffPosBMs)

        // INTRO_B 1-bar loop (2s @ 120 BPM) with REVERB_OUT tail -> handoff advances by loopSpan + fxTail, NOT full win + fxTail
        val longA = fakeStudioTrack("pl-la", durMs = 180_000L, bpm = 1200)
        val longB = fakeStudioTrack("pl-lb", durMs = 180_000L, bpm = 1200)
        val bufLA = fakeStudioBuf(longA, decodedMs = 55_000L, bpm = 1200, pcm = ShortArray(sr * 20 * 2))
        val bufLB = fakeStudioBuf(longB, decodedMs = 55_000L, bpm = 1200, pcm = ShortArray(sr * 20 * 2))
        val stLoopFx = StudioUiState(
            deckATrack = longA,
            deckBTrack = longB,
            deckABpmTenths = 1200,
            deckBBpmTenths = 1200,
            deckADecodedDurationMs = 55_000L,
            deckBDecodedDurationMs = 55_000L,
            preset = TransitionPreset.CUSTOM,
            transitionBars = 4,
            beatmatchingEnabled = false,
            deckAOffsetMs = 0L,
            deckBOffsetMs = 1_000L,
            effectStyle = EffectTransitionStyle.REVERB_OUT_END,
            loopingStyle = LoopingTransitionStyle.BEAT_1,
            loopTarget = LoopTarget.INTRO_B
        )
        val tLoopFx = engine.computePlaylistTransitionTiming(stLoopFx, bufLA, bufLB)
        assertEquals(8_000L, tLoopFx.transitionWindowMs)
        assertTrue("Expected positive FX tail for REVERB_OUT, got ${tLoopFx.fxTailMs}", tLoopFx.fxTailMs > 0L)
        assertTrue(
            "Expected handoff ~${1_000L + 2_000L + tLoopFx.fxTailMs}ms, got ${tLoopFx.handoffPosBMs}ms",
            abs(tLoopFx.handoffPosBMs - (1_000L + 2_000L + tLoopFx.fxTailMs)) <= 10L
        )

        // NO_TRANSITION skips bridge completely
        val tSkip = engine.computePlaylistTransitionTiming(stFade.copy(preset = TransitionPreset.NO_TRANSITION), bufA, bufB)
        assertTrue(tSkip.skipTransition)
    }

    @Test
    fun `A3 shared deck cache separates INTRO and OUTRO over 55s and cross-reuses at or under 55s`() {
        DualDeckStudioEngine.clearSharedDeckCacheForTest()
        try {
            val longTrack = fakeStudioTrack("a3-long", durMs = 180_000L, bpm = 1200)
            val longIntroBuf = fakeStudioBuf(longTrack, decodedMs = 55_000L, bpm = 1200).copy(sourceDurationMs = 180_000L)
            DualDeckStudioEngine.cacheDecodedBuffer(longTrack.id, isDeckA = false, buf = longIntroBuf)

            assertEquals("a3-long_INTRO", MixTransitionKeys.deckCacheKey(longTrack.id, isDeckA = false))
            assertEquals("a3-long_OUTRO", MixTransitionKeys.deckCacheKey(longTrack.id, isDeckA = true))
            assertSameBuffer(longIntroBuf, DualDeckStudioEngine.getCachedDeckBuffer(longTrack.id, isDeckA = false))
            assertNull(
                "Long track (>55s) cached for INTRO must NOT satisfy OUTRO Deck A lookup",
                DualDeckStudioEngine.getCachedDeckBuffer(longTrack.id, isDeckA = true)
            )

            val shortTrack = fakeStudioTrack("a3-short", durMs = 30_000L, bpm = 1240)
            val shortIntroBuf = fakeStudioBuf(shortTrack, decodedMs = 30_000L, bpm = 1240).copy(sourceDurationMs = 30_000L)
            DualDeckStudioEngine.cacheDecodedBuffer(shortTrack.id, isDeckA = false, buf = shortIntroBuf)
            assertSameBuffer(shortIntroBuf, DualDeckStudioEngine.getCachedDeckBuffer(shortTrack.id, isDeckA = true))

            val exact55s = fakeStudioTrack("a3-55s", durMs = 55_000L, bpm = 1200)
            val exact55sBuf = fakeStudioBuf(exact55s, decodedMs = 55_000L, bpm = 1200).copy(sourceDurationMs = 55_000L)
            DualDeckStudioEngine.cacheDecodedBuffer(exact55s.id, isDeckA = false, buf = exact55sBuf)
            assertSameBuffer(exact55sBuf, DualDeckStudioEngine.getCachedDeckBuffer(exact55s.id, isDeckA = true))
        } finally {
            DualDeckStudioEngine.clearSharedDeckCacheForTest()
        }
    }

    private fun assertSameBuffer(expected: DecodedDeckBuffer, actual: DecodedDeckBuffer?) {
        assertNotNull(actual)
        assertTrue("Expected cached buffer instance reuse", expected === actual)
    }

    @Test
    fun `A2 resolveEffectiveTrackDurationMs ignores stale larger dbDurationMs and obeys priority order`() {
        val engine = newTestEngine()
        val baseTrack = fakeStudioTrack("a2-track", durMs = 195_000L, bpm = 1200)

        // 1. decoded.sourceDurationMs wins even when dbDurationMs and track.durationMs are larger
        val bufWithSource = fakeStudioBuf(baseTrack, decodedMs = 55_000L, bpm = 1200).copy(sourceDurationMs = 180_000L)
        assertEquals(180_000L, engine.resolveEffectiveTrackDurationMs(baseTrack, bufWithSource, dbDurationMs = 999_000L))

        // 2. track.durationMs wins over stale larger dbDurationMs when sourceDurationMs == 0
        val bufNoSource = bufWithSource.copy(sourceDurationMs = 0L)
        assertEquals(195_000L, engine.resolveEffectiveTrackDurationMs(baseTrack, bufNoSource, dbDurationMs = 999_000L))

        // 3. dbDurationMs used when sourceDurationMs == 0 and track.durationMs == 0
        val zeroTrack = baseTrack.copy(durationMs = 0L)
        val bufZeroTrack = bufNoSource.copy(track = zeroTrack)
        assertEquals(210_000L, engine.resolveEffectiveTrackDurationMs(zeroTrack, bufZeroTrack, dbDurationMs = 210_000L))

        // 4. decoded.track.durationMs used next
        val bufWithInnerDur = bufNoSource.copy(track = baseTrack.copy(durationMs = 160_000L))
        assertEquals(160_000L, engine.resolveEffectiveTrackDurationMs(zeroTrack, bufWithInnerDur, dbDurationMs = 0L))

        // 5. decoded.durationMs is last fallback
        assertEquals(55_000L, engine.resolveEffectiveTrackDurationMs(zeroTrack, bufZeroTrack, dbDurationMs = 0L))
    }

    @Test
    fun `A4 computePlaylistHandoffPosBMs enforces anti-rewind INTRO_B completion and duration clamp`() {
        val sr = DualDeckStudioEngine.TARGET_SAMPLE_RATE
        // Normal anti-rewind at 1.0x: initial 1s + played 2s = 3,000ms
        assertEquals(
            3_000L,
            DualDeckStudioEngine.computePlaylistHandoffPosBMs(
                initialBFrame = sr,
                playedFrames = (sr * 2).toLong(),
                tempoB = 1.0f,
                durBMs = 180_000L,
                isIntroBLoopCleanComplete = false,
                bIntroStart = 0,
                rawLoopSpanB = 0,
                fxTailFrames = 0
            )
        )

        // Tempo-scaled anti-rewind at 1.25x: 1s + round(2s * 1.25) = 3,500ms
        assertEquals(
            3_500L,
            DualDeckStudioEngine.computePlaylistHandoffPosBMs(
                initialBFrame = sr,
                playedFrames = (sr * 2).toLong(),
                tempoB = 1.25f,
                durBMs = 180_000L,
                isIntroBLoopCleanComplete = false,
                bIntroStart = 0,
                rawLoopSpanB = 0,
                fxTailFrames = 0
            )
        )

        // INTRO_B clean loop completion advances by bIntroStart + rawLoopSpanB + round(fxTail * tempoB)
        assertEquals(
            4_000L,
            DualDeckStudioEngine.computePlaylistHandoffPosBMs(
                initialBFrame = sr * 10, // ignored on clean INTRO_B loop completion
                playedFrames = (sr * 8).toLong(),
                tempoB = 1.0f,
                durBMs = 180_000L,
                isIntroBLoopCleanComplete = true,
                bIntroStart = sr,
                rawLoopSpanB = sr * 2,
                fxTailFrames = sr
            )
        )

        // Clamped to durBMs - 500L
        assertEquals(
            3_500L,
            DualDeckStudioEngine.computePlaylistHandoffPosBMs(
                initialBFrame = 0,
                playedFrames = (sr * 10).toLong(),
                tempoB = 1.0f,
                durBMs = 4_000L,
                isIntroBLoopCleanComplete = false,
                bIntroStart = 0,
                rawLoopSpanB = 0,
                fxTailFrames = 0
            )
        )

        // Non-finite tempoB safely falls back to 1.0f
        assertEquals(
            2_000L,
            DualDeckStudioEngine.computePlaylistHandoffPosBMs(
                initialBFrame = sr,
                playedFrames = sr.toLong(),
                tempoB = Float.NaN,
                durBMs = 180_000L,
                isIntroBLoopCleanComplete = false,
                bIntroStart = 0,
                rawLoopSpanB = 0,
                fxTailFrames = 0
            )
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `E2 isDirty tracks divergence from saved entity even when resetTransition clears undo stack`() = kotlinx.coroutines.test.runTest {
        DualDeckStudioEngine.clearSharedDeckCacheForTest()
        try {
            val engine = newTestEngine()
            val tA = fakeStudioTrack("e2-a", durMs = 30_000L, bpm = 1200)
            val tB = fakeStudioTrack("e2-b", durMs = 30_000L, bpm = 1200)
            engine.seedDeckCacheForTest(tA.id, fakeStudioBuf(tA, decodedMs = 30_000L, bpm = 1200))
            engine.seedDeckCacheForTest(tB.id, fakeStudioBuf(tB, decodedMs = 30_000L, bpm = 1200))

            val savedFade = PlaylistTransitionEntity(
                id = "pl-e2|e2-a|e2-b",
                playlistId = "pl-e2",
                fromTrackId = tA.id,
                toTrackId = tB.id,
                presetName = TransitionPreset.FADE.name,
                transitionBars = 4,
                volumeStyle = VolumeTransitionStyle.SMOOTH_CROSSFADE.name,
                eqStyle = DualDeckStudioEngine.encodeEqAndBass(EqTransitionStyle.NONE, BassSwapStyle.NONE),
                filterStyle = FilterTransitionStyle.NONE.name,
                effectStyle = EffectTransitionStyle.NONE.name,
                loopingStyle = DualDeckStudioEngine.encodeLoopAndTarget(LoopingTransitionStyle.NONE, LoopTarget.OUTRO_A),
                beatmatchingEnabled = true,
                deckAOffsetMs = 0L,
                deckBOffsetMs = 0L,
                isCustom = true,
                updatedAtMs = 1L
            )

            engine.openEdgePair(this, MixEdgeKey("pl-e2", "i1", "i2"), tA, tB, savedFade)
            assertFalse("Clean saved open must have isDirty=false", engine.state.value.isDirty)
            assertFalse(engine.state.value.canUndo)

            // Normal edit sets isDirty=true; undo reverts back to saved -> isDirty=false
            engine.selectPreset(TransitionPreset.MELT)
            assertTrue(engine.state.value.canUndo)
            assertTrue(engine.state.value.isDirty)
            engine.undo()
            assertFalse("Undoing back to saved entity must reset isDirty=false", engine.state.value.isDirty)

            // resetTransition() clears undo stack yet diverges from saved FADE/4-bar -> isDirty MUST stay true
            engine.resetTransition()
            assertFalse("resetTransition clears undoStack", engine.state.value.canUndo)
            assertTrue("resetTransition diverging from saved entity must set isDirty=true", engine.state.value.isDirty)

            // Reverting parameters back to saved entity clears isDirty=false
            engine.applyTransitionEntity(savedFade)
            assertFalse(engine.state.value.isDirty)
        } finally {
            DualDeckStudioEngine.clearSharedDeckCacheForTest()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `E1 playlist transition context pins activeEdgeKey and preserves entity pairing`() = kotlinx.coroutines.test.runTest {
        DualDeckStudioEngine.clearSharedDeckCacheForTest()
        try {
            val engine = newTestEngine()
            val tA = fakeStudioTrack("e1-a", durMs = 30_000L, bpm = 1200)
            val tB = fakeStudioTrack("e1-b", durMs = 30_000L, bpm = 1200)
            engine.seedDeckCacheForTest(tA.id, fakeStudioBuf(tA, decodedMs = 30_000L, bpm = 1200))
            engine.seedDeckCacheForTest(tB.id, fakeStudioBuf(tB, decodedMs = 30_000L, bpm = 1200))

            val edge = MixEdgeKey("pl-e1", "item-1", "item-2")
            engine.openEdgePair(this, edge, tA, tB, null)
            assertEquals(edge, engine.state.value.activeEdgeKey)
            val entity = engine.toPlaylistTransitionEntity("pl-e1", tA.id, tB.id, isCustom = true)
            assertEquals("pl-e1|e1-a|e1-b", entity.id)
            assertEquals(tA.id, entity.fromTrackId)
            assertEquals(tB.id, entity.toTrackId)
            // Note: SpofyViewModel.loadStudioDeck early-return and StudioScreen(onLoadDeck = null)
            // require Android/Room/Compose runtime and are verified via code inspection + live emulator QA.
        } finally {
            DualDeckStudioEngine.clearSharedDeckCacheForTest()
        }
    }

    @Test
    fun `MixTransitionKeys preserves exact wire formats and delegated MixEdgeKey properties`() {
        val edge = MixEdgeKey(playlistId = "pl-42", outgoingItemId = "row-1", incomingItemId = "row-2")
        assertEquals("row-1__row-2", MixTransitionKeys.pairKey("row-1", "row-2"))
        assertEquals("row-1__row-2", edge.pairKey)
        assertEquals("pl-42:row-1__row-2", MixTransitionKeys.stageKey("pl-42", "row-1", "row-2"))
        assertEquals("pl-42:row-1__row-2", MixTransitionKeys.stageKey(edge))
        assertEquals("pl-42:row-1__row-2", edge.stageKey)
        assertEquals("row-1->row-2", MixTransitionKeys.itemEdgeKey("row-1", "row-2"))
        assertEquals("row-1->row-2", edge.itemEdgeKey)
        assertEquals("trk-A->trk-B", MixTransitionKeys.legacyTrackEdgeKey("trk-A", "trk-B"))
        assertEquals("pl-42:row-1->row-2", MixTransitionKeys.edgeId("pl-42", "row-1", "row-2"))
        assertEquals("pl-42:row-1->row-2", MixTransitionKeys.edgeId(edge))
        assertEquals("pl-42:row-1->row-2", edge.edgeId)
        assertEquals("pl-42|trk-A|trk-B", MixTransitionKeys.legacyEntityId("pl-42", "trk-A", "trk-B"))
        assertTrue(MixTransitionKeys.isItemScopedEdgeId("pl-42:row-1->row-2"))
        assertTrue(MixTransitionKeys.isItemScopedEdgeId("pl-42:row-1->row-2", "pl-42"))
        assertFalse(MixTransitionKeys.isItemScopedEdgeId("pl-42:row-1->row-2", "pl-99"))
        assertFalse(MixTransitionKeys.isItemScopedEdgeId("pl-42|trk-A|trk-B"))
        assertFalse(MixTransitionKeys.isItemScopedEdgeId("pl-1|trk->a|trk-b"))
        assertFalse(MixTransitionKeys.isItemScopedEdgeId("pl-1|local:a->b|local:c", "pl-1"))
        assertEquals("row-1->row-2", MixTransitionKeys.extractItemEdgeKey("pl-42", "pl-42:row-1->row-2"))
        assertNull(MixTransitionKeys.extractItemEdgeKey("pl-42", "pl-99:row-1->row-2"))
        assertNull(MixTransitionKeys.extractItemEdgeKey("pl-42", "pl-42|trk-A|trk-B"))
        assertNull(MixTransitionKeys.extractItemEdgeKey("pl-1", "pl-1:not-an-edge"))
        assertNull(MixTransitionKeys.extractItemEdgeKey("pl-1", "pl-1:->b"))
        assertNull(MixTransitionKeys.extractItemEdgeKey("pl-1", "pl-1:a->"))
        assertEquals("trk-A_OUTRO", MixTransitionKeys.deckCacheKey("trk-A", isDeckA = true))
        assertEquals("trk-A_INTRO", MixTransitionKeys.deckCacheKey("trk-A", isDeckA = false))
    }

    @Test
    fun `MixTransitionKeys lookupTransition enforces precedence fallback and duplicate disambiguation`() {
        val legacy = PlaylistTransitionEntity(
            id = MixTransitionKeys.legacyEntityId("pl-1", "dup", "dup"),
            playlistId = "pl-1",
            fromTrackId = "dup",
            toTrackId = "dup",
            presetName = TransitionPreset.FADE.name,
            updatedAtMs = 1L
        )
        val itemFirst = legacy.copy(
            id = MixTransitionKeys.edgeId("pl-1", "e1", "e2"),
            presetName = TransitionPreset.RISE.name,
            updatedAtMs = 2L
        )
        val itemSecond = legacy.copy(
            id = MixTransitionKeys.edgeId("pl-1", "e2", "e3"),
            presetName = TransitionPreset.MELT.name,
            updatedAtMs = 3L
        )
        val itemOnly = legacy.copy(
            id = MixTransitionKeys.edgeId("pl-1", "e4", "e5"),
            presetName = TransitionPreset.WAVE.name,
            updatedAtMs = 4L
        )

        val map = mapOf(
            "pl-1:e1->e2" to itemFirst,
            "e1->e2" to itemOnly,
            "pl-1:e2->e3" to itemSecond,
            "e4->e5" to itemOnly,
            "dup->dup" to legacy
        )

        // Exact edgeId wins over itemEdgeKey and legacyTrackEdgeKey
        assertEquals(
            itemFirst,
            MixTransitionKeys.lookupTransition(map, "pl-1", "e1", "e2", "dup", "dup")
        )
        // Duplicate track IDs resolve to distinct transition entities by entryId
        assertEquals(
            itemSecond,
            MixTransitionKeys.lookupTransition(map, "pl-1", "e2", "e3", "dup", "dup")
        )
        // Falls back to itemEdgeKey when full edgeId is absent
        assertEquals(
            itemOnly,
            MixTransitionKeys.lookupTransition(map, "pl-1", "e4", "e5", "dup", "dup")
        )
        // Falls back to legacyTrackEdgeKey when item keys are missing or null
        assertEquals(
            legacy,
            MixTransitionKeys.lookupTransition(map, "pl-1", "e9", "e10", "dup", "dup")
        )
        assertEquals(
            legacy,
            MixTransitionKeys.lookupTransition(map, "pl-1", null, "e2", "dup", "dup")
        )
        assertEquals(
            legacy,
            MixTransitionKeys.lookupTransition(map, "pl-1", "e1", null, "dup", "dup")
        )
        assertNull(
            MixTransitionKeys.lookupTransition(map, "pl-1", "e9", "e10", "other-a", "other-b")
        )
    }

    @Test
    fun `computeUiTakeoverFraction returns immediate switch for overlap styles and bounded midpoint for blends`() {
        val base = StudioUiState(preset = TransitionPreset.CUSTOM, bassStyle = BassSwapStyle.CENTRE_BASS_SWAP)

        assertEquals(1f, DualDeckStudioEngine.computeUiTakeoverFraction(base.copy(preset = TransitionPreset.NO_TRANSITION)), 0.0001f)
        assertEquals(0f, DualDeckStudioEngine.computeUiTakeoverFraction(base.copy(volumeStyle = VolumeTransitionStyle.SMOOTH_CROSSFADE, bassStyle = BassSwapStyle.START_BASS_SWAP)), 0.0001f)

        assertEquals(0f, DualDeckStudioEngine.computeUiTakeoverFraction(base.copy(volumeStyle = VolumeTransitionStyle.OVERLAP)), 0.0001f)
        assertEquals(0f, DualDeckStudioEngine.computeUiTakeoverFraction(base.copy(volumeStyle = VolumeTransitionStyle.CUT_IN_FADE_OUT)), 0.0001f)
        assertEquals(0f, DualDeckStudioEngine.computeUiTakeoverFraction(base.copy(volumeStyle = VolumeTransitionStyle.OVERLAP_1_BAR_CUT_OUT)), 0.0001f)

        assertEquals(0.40f, DualDeckStudioEngine.computeUiTakeoverFraction(base.copy(volumeStyle = VolumeTransitionStyle.SMOOTH_CROSSFADE, customVolumeMidpoint = 0.85f)), 0.0001f)
        assertEquals(0.40f, DualDeckStudioEngine.computeUiTakeoverFraction(base.copy(volumeStyle = VolumeTransitionStyle.CROSSFADE, customVolumeMidpoint = 0.22f)), 0.0001f)

        assertEquals(0.20f, DualDeckStudioEngine.computeUiTakeoverFraction(base.copy(volumeStyle = VolumeTransitionStyle.FADE_IN_FADE_OUT, customVolumeMidpoint = 0.05f)), 0.0001f)
        assertEquals(0.50f, DualDeckStudioEngine.computeUiTakeoverFraction(base.copy(volumeStyle = VolumeTransitionStyle.CENTRE_CUT, customVolumeMidpoint = 0.85f)), 0.0001f)
        assertEquals(0.32f, DualDeckStudioEngine.computeUiTakeoverFraction(base.copy(volumeStyle = VolumeTransitionStyle.FADE_IN_CUT_OUT, customVolumeMidpoint = 0.32f)), 0.0001f)
        assertEquals(0.45f, DualDeckStudioEngine.computeUiTakeoverFraction(base.copy(volumeStyle = VolumeTransitionStyle.FADE_IN_FAST_OUT, customVolumeMidpoint = Float.NaN)), 0.0001f)
        assertEquals(0.38f, DualDeckStudioEngine.computeUiTakeoverFraction(base.copy(volumeStyle = VolumeTransitionStyle.FADE_IN_1_BAR_CUT_OUT, customVolumeMidpoint = 0.38f)), 0.0001f)
    }

    @Test
    fun `MixTransitionKeys rejects pl-uuid legacy IDs blank IDs malformed arrows and double arrows`() {
        val realPlId = "pl:550e8400-e29b-41d4-a716-446655440000"
        val legacyArrow = "$realPlId|trk->a|trk-b"
        val legacyLocal = "$realPlId|local:a->b|local:c"
        assertFalse(MixTransitionKeys.isItemScopedEdgeId(legacyArrow))
        assertFalse(MixTransitionKeys.isItemScopedEdgeId(legacyArrow, realPlId))
        assertFalse(MixTransitionKeys.isItemScopedEdgeId(legacyLocal))
        assertFalse(MixTransitionKeys.isItemScopedEdgeId(legacyLocal, realPlId))
        assertTrue(MixTransitionKeys.isItemScopedEdgeId("$realPlId:e1->e2"))
        assertTrue(MixTransitionKeys.isItemScopedEdgeId("$realPlId:e1->e2", realPlId))
        assertNull(MixTransitionKeys.extractItemEdgeKey(" ", " :a->b"))
        assertNull(MixTransitionKeys.extractItemEdgeKey("pl:1", "pl:1: -> "))
        assertNull(MixTransitionKeys.extractItemEdgeKey("pl:1", "pl:1:a->->"))
        assertNull(MixTransitionKeys.extractItemEdgeKey("pl:1", "pl:1:a->b->c"))
        assertNull(MixTransitionKeys.extractItemEdgeKey("pl:1", "pl:1:a|b->c"))
        assertFalse(MixTransitionKeys.isItemScopedEdgeId("pl:1: -> "))
        assertFalse(MixTransitionKeys.isItemScopedEdgeId("pl:1:a->->"))
        assertFalse(MixTransitionKeys.isItemScopedEdgeId("pl:1:a->->", "pl:1"))
        assertFalse(MixTransitionKeys.isItemScopedEdgeId("pl:1:a->b->c"))
    }

    @Test
    fun `A3 getCachedDeckBuffer rejects truncated or capped cross-deck reuse`() {
        DualDeckStudioEngine.clearSharedDeckCacheForTest()
        try {
            val underreported = fakeStudioTrack("a3-under", durMs = 180_000L, bpm = 1200)
            val cappedIntro = fakeStudioBuf(underreported, decodedMs = 55_000L, bpm = 1200).copy(sourceDurationMs = 50_000L)
            DualDeckStudioEngine.cacheDecodedBuffer(underreported.id, isDeckA = false, buf = cappedIntro)
            assertNull(
                "Capped 55s INTRO slice with shorter sourceDurationMs must NOT satisfy OUTRO",
                DualDeckStudioEngine.getCachedDeckBuffer(underreported.id, isDeckA = true)
            )

            val truncated = fakeStudioTrack("a3-trunc", durMs = 55_000L, bpm = 1200)
            val truncatedIntro = fakeStudioBuf(truncated, decodedMs = 30_000L, bpm = 1200).copy(sourceDurationMs = 55_000L)
            DualDeckStudioEngine.cacheDecodedBuffer(truncated.id, isDeckA = false, buf = truncatedIntro)
            assertNull(
                "Truncated 30s INTRO slice of a 55s track must NOT satisfy OUTRO",
                DualDeckStudioEngine.getCachedDeckBuffer(truncated.id, isDeckA = true)
            )

            val complete = fakeStudioTrack("a3-full", durMs = 55_000L, bpm = 1200)
            val completeIntro = fakeStudioBuf(complete, decodedMs = 55_000L, bpm = 1200).copy(sourceDurationMs = 55_000L)
            DualDeckStudioEngine.cacheDecodedBuffer(complete.id, isDeckA = false, buf = completeIntro)
            assertSameBuffer(completeIntro, DualDeckStudioEngine.getCachedDeckBuffer(complete.id, isDeckA = true))
        } finally {
            DualDeckStudioEngine.clearSharedDeckCacheForTest()
        }
    }

    @Test
    fun `A2 openEdgePair meta-only hit and resolvePreferredDurationMs obey anchor priority`() {
        DualDeckStudioEngine.clearSharedDeckCacheForTest()
        try {
            assertEquals(180_000L, DualDeckStudioEngine.resolvePreferredDurationMs(180_000L, 300_000L, 250_000L, 55_000L))
            assertEquals(300_000L, DualDeckStudioEngine.resolvePreferredDurationMs(0L, 300_000L, 250_000L, 55_000L))
            assertEquals(250_000L, DualDeckStudioEngine.resolvePreferredDurationMs(0L, -10L, 250_000L, 55_000L))
            assertEquals(55_000L, DualDeckStudioEngine.resolvePreferredDurationMs(0L, 0L, 0L, 55_000L))
            assertEquals(0L, DualDeckStudioEngine.resolvePreferredDurationMs(0L, -5L, 0L, -1L))

            val tA = fakeStudioTrack("meta-a", durMs = 300_000L, bpm = 1200)
            val tB = fakeStudioTrack("meta-b", durMs = 240_000L, bpm = 1240)
            // Seed 8 more buffers to evict meta-a from deckBufferCache (cap 8) while keeping trackMetaCache (cap 64)
            DualDeckStudioEngine.cacheDecodedBuffer(
                tA.id,
                isDeckA = true,
                buf = fakeStudioBuf(tA, decodedMs = 55_000L, bpm = 1200).copy(sourceDurationMs = 180_000L)
            )
            for (i in 0 until 8) {
                val filler = fakeStudioTrack("meta-fill-$i", durMs = 30_000L, bpm = 1200)
                DualDeckStudioEngine.cacheDecodedBuffer(
                    filler.id,
                    isDeckA = true,
                    buf = fakeStudioBuf(filler, decodedMs = 30_000L, bpm = 1200).copy(sourceDurationMs = 30_000L)
                )
            }
            assertNull(DualDeckStudioEngine.getCachedDeckBuffer(tA.id, isDeckA = true))

            val engine = newTestEngine()
            val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Job())
            try {
                engine.openEdgePair(scope, MixEdgeKey("pl-meta", "e1", "e2"), tA, tB, null)
                assertEquals(180_000L, engine.state.value.deckATrack?.durationMs)
            } finally {
                engine.disposePreview("test")
            }
        } finally {
            DualDeckStudioEngine.clearSharedDeckCacheForTest()
        }
    }

    @Test
    fun `E2 openEdgePair uncached preserves initialConfigSnapshot so resetTransition sets isDirty true`() {
        DualDeckStudioEngine.clearSharedDeckCacheForTest()
        try {
            val engine = newTestEngine()
            val tA = fakeStudioTrack("e2u-a", durMs = 180_000L, bpm = 1200)
            val tB = fakeStudioTrack("e2u-b", durMs = 180_000L, bpm = 1200)
            val savedFade = PlaylistTransitionEntity(
                id = "pl-e2u:i1->i2",
                playlistId = "pl-e2u",
                fromTrackId = tA.id,
                toTrackId = tB.id,
                presetName = TransitionPreset.FADE.name,
                transitionBars = 4,
                volumeStyle = VolumeTransitionStyle.SMOOTH_CROSSFADE.name,
                eqStyle = DualDeckStudioEngine.encodeEqAndBass(EqTransitionStyle.NONE, BassSwapStyle.NONE),
                filterStyle = FilterTransitionStyle.NONE.name,
                effectStyle = EffectTransitionStyle.NONE.name,
                loopingStyle = DualDeckStudioEngine.encodeLoopAndTarget(LoopingTransitionStyle.NONE, LoopTarget.OUTRO_A),
                beatmatchingEnabled = true,
                deckAOffsetMs = 0L,
                deckBOffsetMs = 0L,
                isCustom = true,
                updatedAtMs = 1L
            )
            val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Job())
            try {
                engine.openEdgePair(scope, MixEdgeKey("pl-e2u", "i1", "i2"), tA, tB, savedFade)
                assertFalse("Fresh uncached saved open must start clean", engine.state.value.isDirty)
                engine.selectPreset(TransitionPreset.MELT)
                assertTrue(engine.state.value.isDirty)
                engine.resetTransition()
                assertFalse(engine.state.value.canUndo)
                assertTrue(
                    "resetTransition diverging from uncached saved FADE/4 must keep isDirty=true",
                    engine.state.value.isDirty
                )
            } finally {
                engine.disposePreview("test")
            }
        } finally {
            DualDeckStudioEngine.clearSharedDeckCacheForTest()
        }
    }

    @Test
    fun `shouldResetAutomixOnSeek resets NO_TRANSITION seek to zero and respects active window bounds`() {
        assertTrue(com.spofy.app.ui.SpofyViewModel.shouldResetAutomixOnSeek(180_000L, 0L, 0L, skipFade = true))
        assertTrue(com.spofy.app.ui.SpofyViewModel.shouldResetAutomixOnSeek(180_000L, 120_000L, 0L, skipFade = true))
        assertFalse(com.spofy.app.ui.SpofyViewModel.shouldResetAutomixOnSeek(180_000L, 179_500L, 0L, skipFade = true))
        assertFalse(com.spofy.app.ui.SpofyViewModel.shouldResetAutomixOnSeek(180_000L, 0L, 0L, skipFade = false))
        assertTrue(com.spofy.app.ui.SpofyViewModel.shouldResetAutomixOnSeek(180_000L, 0L, 8_000L, skipFade = false))
        assertFalse(com.spofy.app.ui.SpofyViewModel.shouldResetAutomixOnSeek(180_000L, 175_000L, 8_000L, skipFade = false))
        assertFalse(com.spofy.app.ui.SpofyViewModel.shouldResetAutomixOnSeek(6_000L, 0L, 4_000L, skipFade = false))
        assertTrue(com.spofy.app.ui.SpofyViewModel.shouldResetAutomixOnSeek(0L, 0L, 0L, skipFade = true))
    }

    @Test
    fun `PitchPreservingTimeStretcher preserves 440Hz pitch across 0_88x and 1_12x speed scaling`() {
        val sr = 44_100
        val frames = sr * 2
        val f0 = 440.0
        val input = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val s = (22_000.0 * kotlin.math.sin(2.0 * Math.PI * f0 * i / sr)).toInt().toShort()
            input[i * 2] = s
            input[i * 2 + 1] = s
        }
        fun estFreqHz(stereo: ShortArray): Double {
            val n = stereo.size / 2
            val start = n / 6
            val end = n - n / 6
            var zc = 0
            for (i in start + 1 until end) {
                val prev = stereo[(i - 1) * 2]
                val cur = stereo[i * 2]
                if ((prev < 0 && cur >= 0) || (prev > 0 && cur <= 0)) zc++
            }
            return (zc / 2.0) / ((end - start).toDouble() / sr.toDouble())
        }

        // Exact 1.0x passthrough returns identical samples
        val pass = com.spofy.app.audio.dsp.PitchPreservingTimeStretcher.stretchPcm16Stereo(input, 0, frames, 1.0f, sr)
        assertEquals(input.size, pass.size)
        assertEquals(input[100], pass[100])

        // NaN / 0-frame safety
        assertEquals(0, com.spofy.app.audio.dsp.PitchPreservingTimeStretcher.stretchPcm16Stereo(input, 0, 0, Float.NaN, sr).size)

        for (speed in listOf(0.88f, 1.12f)) {
            val out = com.spofy.app.audio.dsp.PitchPreservingTimeStretcher.stretchPcm16Stereo(input, 0, frames, speed, sr)
            val outFrames = out.size / 2
            val actualRatio = frames.toDouble() / outFrames.toDouble()
            assertTrue("Expected tempo ratio ~$speed, got $actualRatio", kotlin.math.abs(actualRatio - speed) < 0.04)
            val hz = estFreqHz(out)
            val cents = 1200.0 * kotlin.math.log2(hz / f0)
            assertTrue("Pitch drifted $cents cents at speed=$speed (freq=$hz Hz)", kotlin.math.abs(cents) <= 15.0)
        }
    }

    @Test
    fun `renderPlaylistTransitionSplice preserves Deck B 440Hz pitch across 120 to 124 BPM splice and dry seam`() {
        DualDeckStudioEngine.clearSharedDeckCacheForTest()
        try {
            val sr = DualDeckStudioEngine.TARGET_SAMPLE_RATE
            val frames30s = sr * 30
            val pcmA = ShortArray(frames30s * 2) // silent Deck A so Deck B pitch is measured cleanly
            val pcmB = ShortArray(frames30s * 2)
            val f0 = 440.0
            for (i in 0 until frames30s) {
                val s = (20_000.0 * kotlin.math.sin(2.0 * Math.PI * f0 * i / sr)).toInt().toShort()
                pcmB[i * 2] = s
                pcmB[i * 2 + 1] = s
            }
            val tA = fakeStudioTrack("pitch-a", durMs = 30_000L, bpm = 1200)
            val tB = fakeStudioTrack("pitch-b", durMs = 30_000L, bpm = 1240)
            val bufA = fakeStudioBuf(tA, decodedMs = 30_000L, bpm = 1200, confidence = 0.9f).copy(interleavedStereo44k = pcmA, sourceDurationMs = 30_000L)
            val bufB = fakeStudioBuf(tB, decodedMs = 30_000L, bpm = 1240, confidence = 0.9f).copy(interleavedStereo44k = pcmB, sourceDurationMs = 30_000L)
            val engine = newTestEngine()
            engine.seedDeckCacheForTest(tA.id, bufA)
            engine.seedDeckCacheForTest(tB.id, bufB)
            val edge = MixEdgeKey("pl-pitch", "p1", "p2")
            engine.openEdgePair(TestScope(StandardTestDispatcher()), edge, tA, tB, null)
            engine.selectPreset(TransitionPreset.FADE)
            engine.setTransitionBars(2)
            val plan = engine.renderPlaylistTransitionSplice(
                edgeKey = edge,
                toMediaUri = "file:///tmp/b.wav",
                fullDurAMs = 30_000L
            )
            assertNotNull(plan)
            val mixFrames = plan!!.mixTotalFrames44k
            val start = (mixFrames * 0.55).toInt()
            val end = (mixFrames * 0.90).toInt()
            var zc = 0
            for (i in start + 1 until end) {
                val prev = plan.pcm44kStereo[(i - 1) * 2]
                val cur = plan.pcm44kStereo[i * 2]
                if ((prev < 0 && cur >= 0) || (prev > 0 && cur <= 0)) zc++
            }
            val hz = (zc / 2.0) / ((end - start).toDouble() / sr.toDouble())
            val cents = 1200.0 * kotlin.math.log2(hz / f0)
            assertTrue("Expected Deck B pitch within ±15 cents in 120->124 BPM splice, got $cents cents ($hz Hz)", kotlin.math.abs(cents) <= 15.0)
        } finally {
            DualDeckStudioEngine.clearSharedDeckCacheForTest()
        }
    }

    @Test
    fun `soft decouple disables beatmatch ratio on wide BPM or low confidence and keeps 8 16 bars open`() {
        val engine = newTestEngine()
        val tA = fakeStudioTrack("sd-a", durMs = 240_000L, bpm = 1000)
        val tB = fakeStudioTrack("sd-b", durMs = 240_000L, bpm = 1450)
        val bufA = fakeStudioBuf(tA, decodedMs = 55_000L, bpm = 1000, confidence = 0.9f)
        val bufB = fakeStudioBuf(tB, decodedMs = 55_000L, bpm = 1450, confidence = 0.9f)
        val wideSt = StudioUiState(deckATrack = tA, deckBTrack = tB, deckABpmTenths = 1000, deckBBpmTenths = 1450, beatmatchingEnabled = true)
        assertEquals(1.0f, engine.computeDeckBTempoRatio(wideSt, bufA, bufB), 1e-5f)

        val lowConfA = fakeStudioBuf(tA, decodedMs = 55_000L, bpm = 1200, confidence = 0.2f)
        val okB = fakeStudioBuf(tB, decodedMs = 55_000L, bpm = 1240, confidence = 0.9f)
        val closeSt = StudioUiState(deckABpmTenths = 1200, deckBBpmTenths = 1240, beatmatchingEnabled = true)
        assertEquals(1.0f, engine.computeDeckBTempoRatio(closeSt, lowConfA, okB), 1e-5f)

        assertEquals(
            AuditionStepAction.CONTINUE_DECK_B,
            DualDeckStudioEngine.computeAuditionEndBehavior(previewLoopEnabled = false, cursorFrames = 1000, wrapFrames = 1000, continueSongB = true)
        )
        assertEquals(
            AuditionStepAction.LOOP_WRAP,
            DualDeckStudioEngine.computeAuditionEndBehavior(previewLoopEnabled = true, cursorFrames = 1000, wrapFrames = 1000, continueSongB = true)
        )
    }

    @Test
    fun `style and bar changes trigger auto re-seek when playing while custom sliders do not`() {
        val engine = newTestEngine()
        val seq0 = engine.currentRestartSeqForTest()
        engine.selectVolumeStyle(VolumeTransitionStyle.FADE_IN_FADE_OUT)
        engine.selectEqStyle(EqTransitionStyle.THREE_BAND_FADE)
        assertEquals("Must not restart while paused", seq0, engine.currentRestartSeqForTest())

        engine.setPlayingStateForTest(true)
        engine.selectVolumeStyle(VolumeTransitionStyle.CROSSFADE)
        assertEquals(seq0 + 1L, engine.currentRestartSeqForTest())
        engine.selectEqStyle(EqTransitionStyle.VOCAL_MID_DUCK)
        assertEquals(seq0 + 2L, engine.currentRestartSeqForTest())
        engine.selectFilterStyle(FilterTransitionStyle.LPF_IN_HPF_OUT)
        assertEquals(seq0 + 3L, engine.currentRestartSeqForTest())
        engine.selectEffectStyle(EffectTransitionStyle.ECHO_HALF_OUT_END)
        assertEquals(seq0 + 4L, engine.currentRestartSeqForTest())
        engine.setTransitionBars(4)
        assertEquals(seq0 + 5L, engine.currentRestartSeqForTest())
        engine.setCustomVolumeMidpoint(0.6f)
        engine.setCustomEffectMix(0.75f)
        assertEquals("Custom sliders must NOT trigger restart", seq0 + 5L, engine.currentRestartSeqForTest())
    }

    @Test
    fun `shouldHandoffPreviewDeckBToExo skips short complete tracks and hands off capped buffers`() {
        assertEquals(false, TransitionCurveMath.shouldHandoffPreviewDeckBToExo(30_000L, 30_000L))
        assertEquals(false, TransitionCurveMath.shouldHandoffPreviewDeckBToExo(29_600L, 30_000L))
        assertEquals(false, TransitionCurveMath.shouldHandoffPreviewDeckBToExo(55_000L, 0L))
        assertEquals(true, TransitionCurveMath.shouldHandoffPreviewDeckBToExo(55_000L, 180_000L))
    }

    @Test
    fun `prepareStretchedDeckBSlice preserves full fxTailFrames after INTRO_B loop when tempoRatioB differs`() {
        val sr = 44_100
        val bufB = ShortArray(sr * 30 * 2) { 10_000 }
        val rawLoopSpanB = sr * 2
        val fxTailFrames = sr * 2
        val slice = com.spofy.app.audio.dsp.PitchPreservingTimeStretcher.prepareStretchedDeckBSlice(
            bufB = bufB,
            bIntroStart = sr,
            neededOutputFrames = sr * 6,
            tempoRatioB = 1.05f,
            rawLoopSpanB = rawLoopSpanB,
            loopFadeMargin = 308,
            sampleRateHz = sr,
            fxTailFrames = fxTailFrames
        )
        val remainingAfterLoop = slice.frames - (slice.introStartFrame + slice.loopSpanFrames)
        assertTrue(
            "Expected >= $fxTailFrames frames after INTRO_B loop for FX tail, got $remainingAfterLoop",
            remainingAfterLoop >= fxTailFrames
        )
    }

    @Test
    fun `renderPlaylistTransitionSplice appends safety frames even when overshootMs is positive`() {
        val engine = newTestEngine()
        val tA = fakeStudioTrack("os-a", durMs = 60_000L, bpm = 1200)
        val tB = fakeStudioTrack("os-b", durMs = 60_000L, bpm = 1200)
        val bufA = fakeStudioBuf(tA, decodedMs = 60_000L, bpm = 1200, confidence = 0.9f, pcm = ShortArray(44_100 * 20 * 2))
        val bufB = fakeStudioBuf(tB, decodedMs = 60_000L, bpm = 1200, confidence = 0.9f, pcm = ShortArray(44_100 * 20 * 2))
        val edge = MixEdgeKey("pl", tA.id, tB.id)
        engine.resolvePendingPostDecodeForTest(edge, bufA, bufB)
        engine.selectEffectStyle(EffectTransitionStyle.REVERB_OUT_END)
        engine.setTransitionBars(4)
        // winMs = 8000, fxTailMs = 4000, fullDurAMs = 10000 => trigger = 2000, mixEnd = 14000, overshoot = 4000 <= handoffPosBMs (8000).
        val plan = engine.renderPlaylistTransitionSplice(
            edgeKey = edge,
            toMediaUri = "file:///tmp/b.m4a",
            fullDurAMs = 10_000L,
            activeClipOffsetMsA = 0L
        )
        assertNotNull(plan)
        assertTrue("Expected positive overshootMs=${plan!!.overshootMs}", plan.overshootMs > 0L)
        assertTrue(
            "Expected safety frames beyond mixTotalFrames44k (${plan.mixTotalFrames44k}), got totalFrames44k=${plan.totalFrames44k}",
            plan.totalFrames44k > plan.mixTotalFrames44k
        )
    }

    @Test
    fun `opsi A 40 percent scroll zone preserves 20 percent chain safe core and 25 percent ratio keeps 16 bars unclipped`() {
        val zone60 = TransitionCurveMath.computeTargetMaxScrollZoneMs(60_000L)
        assertEquals(24_000L, zone60)
        assertEquals(12_000L, 60_000L - zone60 * 2L) // 20% safe core

        val zone100 = TransitionCurveMath.computeTargetMaxScrollZoneMs(100_000L)
        assertEquals(40_000L, zone100)
        assertEquals(20_000L, 100_000L - zone100 * 2L) // 20% safe core

        val bars16At120 = TransitionCurveMath.computeTransitionWindowMs(
            bars = 16,
            durAMs = 180_000L,
            durBMs = 180_000L,
            bpmATenths = 1200,
            bpmBTenths = 1200,
            maxUsableZoneMs = 55_000L
        )
        assertEquals(32_000L, bars16At120)

        val bars16At128 = TransitionCurveMath.computeTransitionWindowMs(
            bars = 16,
            durAMs = 180_000L,
            durBMs = 180_000L,
            bpmATenths = 1280,
            bpmBTenths = 1280,
            maxUsableZoneMs = 55_000L
        )
        assertEquals(30_000L, bars16At128)
    }
}
