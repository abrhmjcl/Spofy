package com.loomplay.app.audio.dsp

import com.loomplay.app.data.db.CrossfadeCurve
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

data class AutomixDecision(
    val effectiveBlendMs: Long,
    val beatmatchActive: Boolean,
    val deckBTempoRatio: Float
)

/**
 * Pure Kotlin DSP math & invariant engine matching the C++ Oboe AudioBusEngine.
 * Enforces BR-05, BR-06, BR-07, BR-08, FR-06, FR-07, FR-11.
 */
object DspMathEngine {
    const val SOFT_LIMITER_CEILING = 0.966f // -0.3 dBFS
    const val MIN_MANUAL_TEMPO_RATIO = 0.75f
    const val MAX_MANUAL_TEMPO_RATIO = 1.35f
    const val MIN_AUTOMIX_TEMPO_RATIO = 0.85f
    const val MAX_AUTOMIX_TEMPO_RATIO = 1.18f

    /** BR-07: Equal-Power crossfade gains where gainA^2 + gainB^2 == 1.0 */
    fun equalPowerGains(crossfaderPos: Float): Pair<Float, Float> {
        val p = crossfaderPos.coerceIn(0f, 1f)
        val angle = p * (PI.toFloat() / 2f)
        return cos(angle) to sin(angle)
    }

    /** BR-07: EQ_BASS_SWAP low-shelf attenuation in dB (-24.0f..0.0f) across 0.35..0.65 */
    fun bassSwapLowShelfDb(crossfaderPos: Float): Pair<Float, Float> {
        val p = crossfaderPos.coerceIn(0f, 1f)
        return when {
            p <= 0.35f -> 0f to -24f
            p >= 0.65f -> -24f to 0f
            else -> {
                val t = (p - 0.35f) / 0.30f
                (-24f * t) to (-24f * (1f - t))
            }
        }
    }

    /** FR-06: Clamp 5-band EQ gains to [-12.0, +12.0] dB */
    fun clampEqBands(gainsDb: FloatArray): FloatArray =
        FloatArray(5) { i -> gainsDb.getOrElse(i) { 0f }.coerceIn(-12f, 12f) }

    /** BR-06: Enforce hard safety ceiling <= -0.3 dBFS (0.966f) */
    fun applySoftLimiter(sample: Float): Float {
        val absVal = abs(sample)
        if (absVal <= SOFT_LIMITER_CEILING) return sample
        val sign = if (sample >= 0f) 1f else -1f
        return sign * SOFT_LIMITER_CEILING
    }

    /** FR-11: Mid-Side vocal attenuation (disabled on Mono tracks) */
    fun applyMidSideVocalAttenuation(
        left: Float,
        right: Float,
        reductionLevel: Float,
        channels: Int
    ): Pair<Float, Float> {
        if (channels < 2) return left to right
        val atten = 1f - reductionLevel.coerceIn(0f, 1f)
        val mid = (left + right) * 0.5f * atten
        val side = (left - right) * 0.5f
        return applySoftLimiter(mid + side) to applySoftLimiter(mid - side)
    }

    /** BR-08 & FR-08: Automix blend duration cap (<= 25% of shortest track) + BPM ratio guard */
    fun computeAutomixDecision(
        requestedBlendSec: Int,
        trackADurationMs: Long,
        trackBDurationMs: Long,
        bpmA: Float?,
        bpmB: Float?
    ): AutomixDecision {
        val requestedMs = requestedBlendSec.coerceIn(4, 24) * 1000L
        val shortestMs = min(trackADurationMs, trackBDurationMs).coerceAtLeast(0L)
        val maxAllowedMs = (shortestMs * 0.25).toLong()
        val effectiveBlendMs = min(requestedMs, maxAllowedMs)

        if (bpmA == null || bpmB == null || bpmA <= 0f || bpmB <= 0f) {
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
        val deltaDb = (-14.0f - measuredLufs).coerceIn(-12f, 12f)
        val desiredGain = 10f.pow(deltaDb / 20f)
        val maxHeadroomGain = if (peakLinear > 0f) (0.891f / peakLinear) else 1f
        return min(desiredGain, max(0.1f, maxHeadroomGain))
    }

    fun mixStereoPair(
        aL: Float,
        aR: Float,
        bL: Float,
        bR: Float,
        crossfaderPos: Float,
        curve: CrossfadeCurve
    ): Pair<Float, Float> {
        val p = crossfaderPos.coerceIn(0f, 1f)
        val (gA, gB) = when (curve) {
            CrossfadeCurve.EQUAL_POWER, CrossfadeCurve.EQ_BASS_SWAP -> equalPowerGains(p)
            CrossfadeCurve.LINEAR -> (1f - p) to p
            CrossfadeCurve.HARD_CUT -> if (p < 0.5f) (1f to 0f) else (0f to 1f)
        }
        return applySoftLimiter(aL * gA + bL * gB) to applySoftLimiter(aR * gA + bR * gB)
    }
}
