package com.spofy.app.audio.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitionCurveMathTest {

    @Test
    fun `all 10 volume styles stay bounded between 0 and 1 across bars`() {
        val barOptions = listOf(2, 4, 8, 16)
        for (bars in barOptions) {
            for (style in VolumeTransitionStyle.entries) {
                for (step in 0..20) {
                    val p = step / 20f
                    val (gA, gB) = TransitionCurveMath.evalVolumeGains(
                        style = style,
                        pRaw = p,
                        bars = bars,
                        midpointBias = 0.5f
                    )
                    assertTrue("gA out of range for $style @ p=$p: $gA", gA in 0f..1f)
                    assertTrue("gB out of range for $style @ p=$p: $gB", gB in 0f..1f)
                }
            }
        }
    }

    @Test
    fun `smooth crossfade uses equal power midpoint and 1-bar cut out transitions accurately`() {
        val (a0, b0) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.SMOOTH_CROSSFADE, 0f, 8)
        assertEquals(1f, a0, 1e-4f)
        assertEquals(0f, b0, 1e-4f)

        val (aMid, bMid) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.SMOOTH_CROSSFADE, 0.5f, 8)
        assertTrue("Equal-power midpoint gA must be >= 0.707f, got $aMid", aMid >= 0.707f)
        assertTrue("Equal-power midpoint gB must be >= 0.707f, got $bMid", bMid >= 0.707f)
        assertEquals(1f, aMid * aMid + bMid * bMid, 1e-4f)

        val (a1, b1) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.SMOOTH_CROSSFADE, 1f, 8)
        assertEquals(0f, a1, 1e-4f)
        assertEquals(1f, b1, 1e-4f)

        val (overlapA0, overlapB0) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.OVERLAP, 0f, 8)
        assertEquals(1f, overlapA0, 1e-4f)
        assertEquals(1f, overlapB0, 1e-4f)

        val (cutBeforeA, _) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.OVERLAP_1_BAR_CUT_OUT, 0.5f, 8)
        val (cutAfterA, _) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.OVERLAP_1_BAR_CUT_OUT, 0.92f, 8)
        assertEquals(1f, cutBeforeA, 1e-4f)
        assertEquals(0f, cutAfterA, 1e-4f)
    }

    @Test
    fun `all eq styles including vocal mid duck and centre bass swap bias stay valid`() {
        for (style in EqTransitionStyle.entries) {
            for (step in 0..20) {
                val p = step / 20f
                val eq = TransitionCurveMath.evalEq(style = style, pRaw = p, bars = 8, swapBias = 0.45f)
                assertTrue("curveA out of bounds for $style: ${eq.curveA}", eq.curveA in 0f..1f)
                assertTrue("curveB out of bounds for $style: ${eq.curveB}", eq.curveB in 0f..1f)
                assertTrue("midHighOutA out of bounds for $style", eq.midHighOutA in 0f..1f)
                assertTrue("midHighInB out of bounds for $style", eq.midHighInB in 0f..1f)
            }
        }
        val beforeSwap = TransitionCurveMath.evalEq(EqTransitionStyle.CENTRE_BASS_SWAP, 0.30f, 8, swapBias = 0.6f)
        val afterSwap = TransitionCurveMath.evalEq(EqTransitionStyle.CENTRE_BASS_SWAP, 0.70f, 8, swapBias = 0.6f)
        assertEquals(1f, beforeSwap.curveA, 1e-4f)
        assertEquals(0f, beforeSwap.curveB, 1e-4f)
        assertEquals(0f, afterSwap.curveA, 1e-4f)
        assertEquals(1f, afterSwap.curveB, 1e-4f)
    }

    @Test
    fun `all filter and effect styles including flanger and gate evaluate safely`() {
        for (style in FilterTransitionStyle.entries) {
            for (step in 0..20) {
                val pt = TransitionCurveMath.evalFilter(style = style, pRaw = step / 20f, intensity = 0.9f)
                assertTrue("normA out of bounds for $style", pt.normA in 0f..1f)
                assertTrue("normB out of bounds for $style", pt.normB in 0f..1f)
                assertTrue("noiseGain out of bounds for $style", pt.noiseGain in 0f..1f)
            }
        }
        val noiseEnd = TransitionCurveMath.evalFilter(FilterTransitionStyle.NOISE_OUT_END, 0.9f, 1.0f)
        assertTrue(noiseEnd.noiseGain > 0f)
        assertEquals(FilterBandMode.HIGH_PASS, noiseEnd.modeA)

        for (style in EffectTransitionStyle.entries) {
            for (step in 0..20) {
                val level = TransitionCurveMath.evalEffectCurveLevel(style, step / 20f)
                assertTrue("effect level out of bounds for $style", level in 0f..1f)
            }
        }
        assertEquals(0f, TransitionCurveMath.evalEffectCurveLevel(EffectTransitionStyle.NONE, 0.8f), 1e-5f)
    }

    @Test
    fun `all 12 presets resolve to valid spotify mix combinations`() {
        val base = StudioUiState(deckABpmTenths = 1280, deckBBpmTenths = 1300)
        for (preset in TransitionPreset.entries) {
            val snap = TransitionCurveMath.presetDefaults(preset, base)
            assertEquals(preset, snap.preset)
            assertTrue(snap.transitionBars in listOf(2, 4, 8, 16))
            assertTrue(
                "Preset $preset has contradicting bass=${snap.bassStyle} and eq=${snap.eqStyle}",
                snap.bassStyle == BassSwapStyle.NONE ||
                    snap.eqStyle == EqTransitionStyle.NONE ||
                    snap.eqStyle == EqTransitionStyle.THREE_BAND_FADE
            )
        }
        val rise = TransitionCurveMath.presetDefaults(TransitionPreset.RISE, base)
        assertEquals(VolumeTransitionStyle.OVERLAP, rise.volumeStyle)
        assertEquals(BassSwapStyle.END_BASS_SWAP, rise.bassStyle)
        assertEquals(EqTransitionStyle.NONE, rise.eqStyle)
        assertEquals(FilterTransitionStyle.LPF_IN_HPF_OUT, rise.filterStyle)

        val dissolve = TransitionCurveMath.presetDefaults(TransitionPreset.DISSOLVE, base)
        assertEquals(EffectTransitionStyle.ECHO_HALF_OUT_END, dissolve.effectStyle)

        val none = TransitionCurveMath.presetDefaults(TransitionPreset.NO_TRANSITION, base)
        assertEquals(2, none.transitionBars)
        assertEquals(VolumeTransitionStyle.CENTRE_CUT, none.volumeStyle)
        assertEquals(EqTransitionStyle.NONE, none.eqStyle)
        assertEquals(FilterTransitionStyle.NONE, none.filterStyle)
        assertEquals(EffectTransitionStyle.NONE, none.effectStyle)
    }

    @Test
    fun `three band fade transitions smoothly across swap point without hard step`() {
        val left = TransitionCurveMath.evalEq(EqTransitionStyle.THREE_BAND_FADE, 0.49f, 8, swapBias = 0.5f)
        val right = TransitionCurveMath.evalEq(EqTransitionStyle.THREE_BAND_FADE, 0.51f, 8, swapBias = 0.5f)
        assertTrue("Expected smooth bass A across swapX, diff=${kotlin.math.abs(left.curveA - right.curveA)}",
            kotlin.math.abs(left.curveA - right.curveA) < 0.25f)
        assertTrue("Expected smooth bass B across swapX, diff=${kotlin.math.abs(left.curveB - right.curveB)}",
            kotlin.math.abs(left.curveB - right.curveB) < 0.25f)
    }

    @Test
    fun `LPF sweeps exponentially from 18000 Hz down to 250 Hz`() {
        val f0 = TransitionDspKernel.computeLowPassCutoffHz(0f)
        val fMid = TransitionDspKernel.computeLowPassCutoffHz(0.5f)
        val f1 = TransitionDspKernel.computeLowPassCutoffHz(1f)
        assertEquals(18_000f, f0, 1f)
        assertTrue("Expected geometric midpoint near 2121 Hz, got $fMid", kotlin.math.abs(fMid - 2_121.3f) < 50f)
        assertTrue("Expected LPF floor <= 350 Hz (target 250 Hz), got $f1", f1 <= 350f)
        assertEquals(250f, f1, 1f)
        assertTrue("Expected finite NaN fallback", TransitionDspKernel.computeLowPassCutoffHz(Float.NaN).isFinite())
        assertTrue("FILTER_SAFE_Q must stay gentle (0.707..0.95)", DualDeckStudioEngine.FILTER_SAFE_Q in 0.707f..0.95f)
    }

    @Test
    fun `presetDefaults preserves valid transitionBars and user offsets across presets`() {
        val base = StudioUiState(
            transitionBars = 2,
            deckABpmTenths = 1200,
            deckBBpmTenths = 1240,
            deckAOffsetMs = -1_500L,
            deckBOffsetMs = 1_000L
        )
        for (preset in listOf(TransitionPreset.FADE, TransitionPreset.RISE, TransitionPreset.BLEND, TransitionPreset.AUTO)) {
            val snap = TransitionCurveMath.presetDefaults(preset, base)
            assertEquals("Preset $preset must keep user bar count", 2, snap.transitionBars)
            assertEquals("Preset $preset must keep Deck A offset", -1_500L, snap.deckAOffsetMs)
            assertEquals("Preset $preset must keep Deck B offset", 1_000L, snap.deckBOffsetMs)
        }
    }

    @Test
    fun `filter conflict warning covers both THREE_BAND_FADE and VOCAL_MID_DUCK`() {
        val vocalWarn = TransitionCurveMath.computeFilterEqConflictWarning(
            EqTransitionStyle.VOCAL_MID_DUCK,
            FilterTransitionStyle.LOW_PASS_OUT
        )
        assertTrue(vocalWarn != null && vocalWarn.contains("Vocal/Mid duck", ignoreCase = true))
        val unsoftened = TransitionCurveMath.evalEq(EqTransitionStyle.VOCAL_MID_DUCK, 0.5f, 8, 0.5f, filterStyle = FilterTransitionStyle.NONE)
        val softened = TransitionCurveMath.evalEq(EqTransitionStyle.VOCAL_MID_DUCK, 0.5f, 8, 0.5f, filterStyle = FilterTransitionStyle.HIGH_PASS_OUT)
        assertTrue(softened.midHighOutA > unsoftened.midHighOutA)
    }

    @Test
    fun `MixRenderWorker settings round-trip preserves preset bars styles offsets sliders and sanitizes NaN`() {
        val original = StudioUiState(
            preset = TransitionPreset.DISSOLVE,
            transitionBars = 16,
            volumeStyle = VolumeTransitionStyle.FADE_IN_CUT_OUT,
            bassStyle = BassSwapStyle.START_BASS_SWAP,
            eqStyle = EqTransitionStyle.VOCAL_MID_DUCK,
            filterStyle = FilterTransitionStyle.HIGH_PASS_HALF_OUT,
            effectStyle = EffectTransitionStyle.ECHO_3_4_OUT_END,
            loopingStyle = LoopingTransitionStyle.BEAT_4,
            loopTarget = LoopTarget.INTRO_B,
            beatmatchingEnabled = false,
            deckAOffsetMs = -3_500L,
            deckBOffsetMs = 2_000L,
            customVolumeMidpoint = 0.62f,
            customVolumeFloorB = 0.20f,
            customEqSwapPos = 0.35f,
            customFilterIntensity = 0.78f,
            customEffectMix = 0.88f,
            previewLoopEnabled = true
        )
        val data = MixRenderWorker.writeSettingsToData(androidx.work.Data.Builder(), original).build()
        val restored = MixRenderWorker.applySettingsFromData(StudioUiState(), data)
        assertEquals(original.preset, restored.preset)
        assertEquals(original.transitionBars, restored.transitionBars)
        assertEquals(original.volumeStyle, restored.volumeStyle)
        assertEquals(original.bassStyle, restored.bassStyle)
        assertEquals(original.eqStyle, restored.eqStyle)
        assertEquals(original.filterStyle, restored.filterStyle)
        assertEquals(original.effectStyle, restored.effectStyle)
        assertEquals(original.loopingStyle, restored.loopingStyle)
        assertEquals(original.loopTarget, restored.loopTarget)
        assertEquals(original.beatmatchingEnabled, restored.beatmatchingEnabled)
        assertEquals(original.deckAOffsetMs, restored.deckAOffsetMs)
        assertEquals(original.deckBOffsetMs, restored.deckBOffsetMs)
        assertEquals(original.customVolumeMidpoint, restored.customVolumeMidpoint, 1e-5f)
        assertEquals(original.customVolumeFloorB, restored.customVolumeFloorB, 1e-5f)
        assertEquals(original.customEqSwapPos, restored.customEqSwapPos, 1e-5f)
        assertEquals(original.customFilterIntensity, restored.customFilterIntensity, 1e-5f)
        assertEquals(original.customEffectMix, restored.customEffectMix, 1e-5f)
        assertEquals(original.previewLoopEnabled, restored.previewLoopEnabled)

        // NaN floats in Data must sanitize cleanly to defaults
        val nanData = androidx.work.Data.Builder()
            .putFloat(MixRenderWorker.KEY_CUSTOM_VOL_MIDPOINT, Float.NaN)
            .putFloat(MixRenderWorker.KEY_CUSTOM_VOL_FLOOR_B, Float.NaN)
            .putFloat(MixRenderWorker.KEY_CUSTOM_EQ_SWAP_POS, Float.NaN)
            .putFloat(MixRenderWorker.KEY_CUSTOM_FILTER_INTENSITY, Float.NaN)
            .putFloat(MixRenderWorker.KEY_CUSTOM_EFFECT_MIX, Float.NaN)
            .build()
        val sanitized = MixRenderWorker.applySettingsFromData(StudioUiState(), nanData)
        assertTrue(sanitized.customVolumeMidpoint.isFinite())
        assertTrue(sanitized.customVolumeFloorB.isFinite())
        assertTrue(sanitized.customEqSwapPos.isFinite())
        assertTrue(sanitized.customFilterIntensity.isFinite())
        assertTrue(sanitized.customEffectMix.isFinite())
    }

    @Test
    fun `opsi A pure math helpers separate transition window cap from scroll zone bounds`() {
        assertEquals(35_000L, TransitionCurveMath.computeMaxTransitionWindowMs(357_000L, 308_000L, 55_000L))
        assertEquals(22_000L, TransitionCurveMath.computeMaxTransitionWindowMs(357_000L, 308_000L, 22_000L))
        assertEquals(35_000L, TransitionCurveMath.computeMaxTransitionWindowMs(180_000L, 180_000L, 55_000L))
        assertEquals(7_500L, TransitionCurveMath.computeMaxTransitionWindowMs(30_000L, 30_000L, 30_000L))

        assertEquals(12_000L, TransitionCurveMath.computeTargetMaxScrollZoneMs(30_000L))
        assertEquals(72_000L, TransitionCurveMath.computeTargetMaxScrollZoneMs(180_000L))
        assertEquals(0L, TransitionCurveMath.computeTargetMaxScrollZoneMs(0L))

        assertEquals(55_000L, TransitionCurveMath.computeEffectiveScrollZoneMs(180_000L, 55_000L))
        assertEquals(12_000L, TransitionCurveMath.computeEffectiveScrollZoneMs(30_000L, 55_000L))

        val pctA = TransitionCurveMath.computeTrackPercentOfDuration(32_268L, 357_000L)
        val pctB = TransitionCurveMath.computeTrackPercentOfDuration(32_268L, 308_000L)
        assertEquals(9.04f, pctA!!, 0.05f)
        assertEquals(10.48f, pctB!!, 0.05f)
        assertEquals(null, TransitionCurveMath.computeTrackPercentOfDuration(10_000L, -1L))

        val avail119 = TransitionCurveMath.evaluateBarAvailability(
            StudioUiState(
                deckABpmTenths = 1190,
                deckBBpmTenths = 1110,
                deckADecodedDurationMs = 55_000L,
                deckBDecodedDurationMs = 55_000L
            )
        )
        assertEquals(listOf(2, 4, 8, 16), avail119.allowedBars)
        assertEquals(null, avail119.lockReason)

        val bounds = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = 16,
            durAMs = 357_000L,
            durBMs = 308_000L,
            bpmATenths = 1190,
            bpmBTenths = 1110,
            maxUsableZoneAMs = 55_000L,
            maxUsableZoneBMs = 55_000L
        )
        assertEquals(35_000L, bounds.maxTransitionWindowMs)
        assertEquals(55_000L, bounds.maxScrollZoneAMs)
        assertEquals(55_000L, bounds.maxScrollZoneBMs)
        assertEquals(142_800L, bounds.targetMaxScrollZoneAMs)
        assertEquals(123_200L, bounds.targetMaxScrollZoneBMs)
    }

    @Test
    fun `crossfade and fade-in-fade-out use smooth cosine curves without -3dB dip or -2_0 slope knee`() {
        assertEquals(256, DualDeckStudioEngine.AUDIO_BLOCK_FRAMES)

        val (cxA0, cxB0) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.CROSSFADE, 0f, 8)
        val (cxAM, cxBM) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.CROSSFADE, 0.5f, 8)
        val (cxA1, cxB1) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.CROSSFADE, 1f, 8)
        assertEquals(1f, cxA0, 1e-4f)
        assertEquals(0f, cxB0, 1e-4f)
        assertTrue("CROSSFADE midpoint energy must be >= 0.99, got ${cxAM * cxAM + cxBM * cxBM}", cxAM * cxAM + cxBM * cxBM >= 0.99f)
        assertEquals(0f, cxA1, 1e-4f)
        assertEquals(1f, cxB1, 1e-4f)

        val dp = 0.01f
        val (fa0, fb0) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.FADE_IN_FADE_OUT, 0.5f - dp, 8, midpointBias = 0.5f)
        val (fa1, fb1) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.FADE_IN_FADE_OUT, 0.5f, 8, midpointBias = 0.5f)
        val (fa2, fb2) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.FADE_IN_FADE_OUT, 0.5f + dp, 8, midpointBias = 0.5f)
        val jumpA = kotlin.math.abs(((fa2 - fa1) / dp) - ((fa1 - fa0) / dp))
        val jumpB = kotlin.math.abs(((fb2 - fb1) / dp) - ((fb1 - fb0) / dp))
        assertTrue("FADE_IN_FADE_OUT slope knee A must be < 0.15, got $jumpA", jumpA < 0.15f)
        assertTrue("FADE_IN_FADE_OUT slope knee B must be < 0.15, got $jumpB", jumpB < 0.15f)

        val (ovA98, _) = TransitionCurveMath.evalVolumeGains(VolumeTransitionStyle.OVERLAP, 0.98f, 8)
        assertEquals(0.5f, ovA98, 0.02f)
    }
}
