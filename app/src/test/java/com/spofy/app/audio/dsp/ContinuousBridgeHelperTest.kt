package com.spofy.app.audio.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class ContinuousBridgeHelperTest {

    private fun buildRichReference44k(frames44k: Int): ShortArray {
        val out = ShortArray(frames44k * 2)
        for (i in 0 until frames44k) {
            // Non-periodic multi-tone + transient envelope so lag correlation has a single crisp peak.
            val t = i / 44_100.0
            val env = if (i in 4_000..4_500 || i in 7_500..8_100) 0.9 else 0.35
            val v = env * (
                0.45 * sin(2.0 * PI * 173.0 * t) +
                    0.35 * sin(2.0 * PI * 419.0 * t) +
                    0.20 * sin(2.0 * PI * 997.0 * t)
                )
            val s = (v * 20_000.0).toInt().coerceIn(-32768, 32767).toShort()
            out[i * 2] = s
            out[i * 2 + 1] = s
        }
        return out
    }

    private fun extractLive48kWindow(ref44k: ShortArray, startPos48k: Int, len48k: Int): FloatArray {
        val step44k = 44_100.0 / 48_000.0
        val total44k = ref44k.size / 2
        val out = FloatArray(len48k)
        for (k in 0 until len48k) {
            val pair = BridgeCatchupMath.sampleLinearStereo(ref44k, total44k, (startPos48k + k) * step44k)
            out[k] = (pair.first + pair.second) * 0.5f
        }
        return out
    }

    @Test
    fun findBestLagDetectsNegativeAndPositiveShiftsAccurately() {
        val ref44k = buildRichReference44k(20_000)
        val nominalStart48k = 6_000
        val refPos44k = nominalStart48k * (44_100.0 / 48_000.0)

        // Live lags behind by 600 frames (-12.5 ms) => true sample sits at nominal - 600
        val delayedLive = extractLive48kWindow(ref44k, nominalStart48k - 600, 1_536)
        val negMatch = BridgeCatchupMath.findBestLagFrames48k(delayedLive, delayedLive.size, ref44k, 20_000, refPos44k)
        assertTrue("Expected lag near -600, got ${negMatch.lagFrames48k}", abs(negMatch.lagFrames48k + 600) <= 2)
        assertTrue("Expected high corr, got ${negMatch.correlation}", negMatch.correlation > 0.90f)

        // Live runs ahead by 480 frames (+10.0 ms) => true sample sits at nominal + 480
        val aheadLive = extractLive48kWindow(ref44k, nominalStart48k + 480, 1_536)
        val posMatch = BridgeCatchupMath.findBestLagFrames48k(aheadLive, aheadLive.size, ref44k, 20_000, refPos44k)
        assertTrue("Expected lag near +480, got ${posMatch.lagFrames48k}", abs(posMatch.lagFrames48k - 480) <= 2)
        assertTrue("Expected high corr, got ${posMatch.correlation}", posMatch.correlation > 0.90f)
    }

    @Test
    fun findBestLagRejectsSilenceAndWeakCorrelation() {
        val ref44k = buildRichReference44k(15_000)
        val silence = FloatArray(1_024)
        val silMatch = BridgeCatchupMath.findBestLagFrames48k(silence, silence.size, ref44k, 15_000, 5_000.0)
        assertEquals(0, silMatch.lagFrames48k)
        assertFalse(silMatch.measured)

        // Pure orthogonal high frequency yields near-zero correlation
        val uncorr = FloatArray(1_024) { i -> (0.5 * sin(2.0 * PI * 7_123.0 * i / 48_000.0)).toFloat() }
        val uncorrMatch = BridgeCatchupMath.findBestLagFrames48k(uncorr, uncorr.size, ref44k, 15_000, 5_000.0)
        assertEquals(0, uncorrMatch.lagFrames48k)
    }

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

    @Test
    fun findBestLagPrefersZeroLagOnPeriodicLowFreqBass() {
        val frames44k = 22_050
        val ref44k = ShortArray(frames44k * 2)
        for (i in 0 until frames44k) {
            val t = i / 44_100.0
            val v = 0.6 * sin(2.0 * PI * 60.0 * t) + 0.3 * sin(2.0 * PI * 180.0 * t)
            val s = (v * 20_000.0).toInt().coerceIn(-32768, 32767).toShort()
            ref44k[i * 2] = s
            ref44k[i * 2 + 1] = s
        }
        val nominalStart48k = 8_000
        val refPos44k = nominalStart48k * (44_100.0 / 48_000.0)
        val live = extractLive48kWindow(ref44k, nominalStart48k, 1_536)
        val match = BridgeCatchupMath.findBestLagFrames48k(live, live.size, ref44k, frames44k, refPos44k)
        assertTrue(
            "Expected periodic bass true lag=0 to prefer near-zero lag, got ${match.lagFrames48k} (corr=${match.correlation})",
            abs(match.lagFrames48k) <= 4
        )
    }

    @Test
    fun joinReadyFrameWaitsForMixTotalFramesWhenOvershootPositive() {
        assertEquals(
            529_200,
            BridgeCatchupMath.joinReadyFrame44k(clipStartFrame44k = 352_800, mixTotalFrames44k = 529_200)
        )
        assertEquals(
            352_800,
            BridgeCatchupMath.joinReadyFrame44k(clipStartFrame44k = 352_800, mixTotalFrames44k = 200_000)
        )
    }
}
