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
}
