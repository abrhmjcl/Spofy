package com.spofy.app.audio.dsp

import com.spofy.app.data.db.CrossfadeCurve
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

data class AutomixDecision(
    val effectiveBlendMs: Long,
    val beatmatchActive: Boolean,
    val deckBTempoRatio: Float
)

/**
 * Pure Kotlin DSP math and invariant engine matching the C++ AudioBusEngine.
 * Enforces BR-05, BR-06, BR-09, FR-04, FR-08, FR-09, FR-10.
 */
object DspMathEngine {
    const val SOFT_LIMITER_CEILING = 0.966f // -0.3 dBFS
    const val SOFT_LIMITER_KNEE = 0.70f
    const val MAX_AUTOMIX_BLEND_RATIO = 0.15
    const val MIN_MANUAL_TEMPO_RATIO = 0.75f
    const val MAX_MANUAL_TEMPO_RATIO = 1.35f
    const val MIN_AUTOMIX_TEMPO_RATIO = 0.85f
    const val MAX_AUTOMIX_TEMPO_RATIO = 1.18f

    /** BR-07: Equal-Power crossfade gains where gainA^2 + gainB^2 == 1.0 */
    fun equalPowerGains(crossfaderPos: Float): Pair<Float, Float> {
        val p = (if (crossfaderPos.isFinite()) crossfaderPos else 0.5f).coerceIn(0f, 1f)
        val angle = p * (PI.toFloat() / 2f)
        return cos(angle) to sin(angle)
    }

    /** FR-08: EQ_BASS_SWAP low-shelf attenuation in dB (-24.0f..0.0f) across 0.35..0.65 */
    fun bassSwapLowShelfDb(crossfaderPos: Float): Pair<Float, Float> {
        val p = (if (crossfaderPos.isFinite()) crossfaderPos else 0.5f).coerceIn(0f, 1f)
        return when {
            p <= 0.35f -> 0f to -24f
            p >= 0.65f -> -24f to 0f
            else -> {
                val t = (p - 0.35f) / 0.30f
                (-24f * t) to (-24f * (1f - t))
            }
        }
    }

    /** BR-05: Clamp 5-band EQ gains to [-12.0, +12.0] dB */
    fun clampEqBands(gainsDb: FloatArray): FloatArray =
        FloatArray(5) { i ->
            val v = gainsDb.getOrElse(i) { 0f }
            (if (v.isFinite()) v else 0f).coerceIn(-12f, 12f)
        }

    /** BR-06: Smooth soft-knee tanh limiter C1-continuous through threshold, bounded <= -0.3 dBFS (0.966f) */
    fun applySoftLimiter(sample: Float): Float {
        if (!sample.isFinite()) return 0f
        val absVal = abs(sample)
        if (absVal <= SOFT_LIMITER_KNEE) return sample
        val sign = if (sample >= 0f) 1f else -1f
        val headroom = SOFT_LIMITER_CEILING - SOFT_LIMITER_KNEE
        val excess = ((absVal - SOFT_LIMITER_KNEE) / headroom).toDouble()
        val shaped = SOFT_LIMITER_KNEE + headroom * tanh(excess).toFloat()
        return (sign * shaped).coerceIn(-SOFT_LIMITER_CEILING, SOFT_LIMITER_CEILING)
    }

    /** FR-10: Mid-Side vocal attenuation (disabled on Mono tracks) */
    fun applyMidSideVocalAttenuation(
        left: Float,
        right: Float,
        reductionLevel: Float,
        channels: Int
    ): Pair<Float, Float> {
        val safeL = if (left.isFinite()) left else 0f
        val safeR = if (right.isFinite()) right else 0f
        if (channels < 2) return safeL to safeR
        val safeRed = (if (reductionLevel.isFinite()) reductionLevel else 0f).coerceIn(0f, 1f)
        val atten = 1f - safeRed
        val mid = (safeL + safeR) * 0.5f * atten
        val side = (safeL - safeR) * 0.5f
        return applySoftLimiter(mid + side) to applySoftLimiter(mid - side)
    }

    /** BR-09 & FR-09: Automix blend duration cap (<= 15% of shortest track, matching MAX_MIX_RATIO) + BPM ratio guard */
    fun computeAutomixDecision(
        requestedBlendSec: Int,
        trackADurationMs: Long,
        trackBDurationMs: Long,
        bpmA: Float?,
        bpmB: Float?
    ): AutomixDecision {
        val requestedMs = requestedBlendSec.coerceIn(4, 24) * 1000L
        val shortestMs = min(trackADurationMs, trackBDurationMs).coerceAtLeast(0L)
        val maxAllowedMs = (shortestMs * MAX_AUTOMIX_BLEND_RATIO).toLong()
        val effectiveBlendMs = min(requestedMs, maxAllowedMs)

        if (bpmA == null || bpmB == null || !bpmA.isFinite() || !bpmB.isFinite() || bpmA <= 0f || bpmB <= 0f) {
            return AutomixDecision(effectiveBlendMs, beatmatchActive = false, deckBTempoRatio = 1.0f)
        }
        val ratio = bpmA / bpmB
        val inBounds = ratio in MIN_AUTOMIX_TEMPO_RATIO..MAX_AUTOMIX_TEMPO_RATIO
        return AutomixDecision(
            effectiveBlendMs = effectiveBlendMs,
            beatmatchActive = inBounds,
            deckBTempoRatio = if (inBounds) ratio else 1.0f
        )
    }

    /** BR-05: ReplayGain -14.0 LUFS preamp clamped for -1.0 dBTP headroom */
    fun computeNormalizeGainLinear(measuredLufs: Float, peakLinear: Float): Float {
        if (!measuredLufs.isFinite()) return 1f
        val safePeak = if (peakLinear.isFinite() && peakLinear > 0f) peakLinear else 0f
        val deltaDb = (-14.0f - measuredLufs).coerceIn(-12f, 12f)
        val desiredGain = 10f.pow(deltaDb / 20f)
        val maxHeadroomGain = if (safePeak > 0f) (0.891f / safePeak) else 1f
        val out = min(desiredGain, max(0.1f, maxHeadroomGain))
        return if (out.isFinite()) out else 1f
    }

    fun mixStereoPair(
        aL: Float,
        aR: Float,
        bL: Float,
        bR: Float,
        crossfaderPos: Float,
        curve: CrossfadeCurve
    ): Pair<Float, Float> {
        val p = (if (crossfaderPos.isFinite()) crossfaderPos else 0.5f).coerceIn(0f, 1f)
        val (gA, gB) = when (curve) {
            CrossfadeCurve.EQUAL_POWER, CrossfadeCurve.EQ_BASS_SWAP -> equalPowerGains(p)
            CrossfadeCurve.LINEAR -> (1f - p) to p
            CrossfadeCurve.HARD_CUT -> if (p < 0.5f) (1f to 0f) else (0f to 1f)
        }
        return applySoftLimiter(aL * gA + bL * gB) to applySoftLimiter(aR * gA + bR * gB)
    }
}
