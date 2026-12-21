package com.spofy.app.audio.analysis

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class CuepointAnalysis(
    val estimatedBpmTenths: Int,
    val introCueInMs: Long,
    val outroCueOutMs: Long
)

/**
 * On-device Cuepoint and Beat-Grid Analyzer using a 22,050 Hz mono RMS pipeline
 * with 220 ms onset refractory peak-picking, IOI histogram, and autocorrelation scoring.
 */
object CuepointBeatAnalyzer {
    const val ANALYSIS_SAMPLE_RATE = 22_050
    private const val MIN_BPM = 70
    private const val MAX_BPM = 175
    private const val ONSET_REFRACTORY_SEC = 0.220

    fun downmixToMono22050(interleavedStereo: FloatArray, sourceSampleRate: Int): FloatArray {
        if (interleavedStereo.isEmpty() || sourceSampleRate <= 0) return FloatArray(0)
        val numFrames = interleavedStereo.size / 2
        if (numFrames <= 0) return FloatArray(0)
        val ratio = sourceSampleRate.toDouble() / ANALYSIS_SAMPLE_RATE.toDouble()
        val outCount = (numFrames.toDouble() / ratio).toInt().coerceAtLeast(0)
        return FloatArray(outCount) { i ->
            val srcPos = i * ratio
            val f0 = srcPos.toInt().coerceIn(0, numFrames - 1)
            val f1 = (f0 + 1).coerceAtMost(numFrames - 1)
            val frac = (srcPos - f0).toFloat()
            val m0 = (interleavedStereo[f0 * 2] + interleavedStereo[f0 * 2 + 1]) * 0.5f
            val m1 = (interleavedStereo[f1 * 2] + interleavedStereo[f1 * 2 + 1]) * 0.5f
            m0 + (m1 - m0) * frac
        }
    }

    fun analyze(mono22050: FloatArray, totalDurationMs: Long): CuepointAnalysis {
        if (mono22050.size < ANALYSIS_SAMPLE_RATE) {
            return CuepointAnalysis(
                estimatedBpmTenths = 1200,
                introCueInMs = 0L,
                outroCueOutMs = max(0L, totalDurationMs - 12_000L)
            )
        }

        val frameSize = 1024
        val hopSize = 512
        val numFrames = (mono22050.size - frameSize) / hopSize
        if (numFrames < 8) {
            return CuepointAnalysis(
                estimatedBpmTenths = 1200,
                introCueInMs = 0L,
                outroCueOutMs = max(0L, totalDurationMs - 12_000L)
            )
        }

        val energies = FloatArray(numFrames)
        var maxEnergy = 0f
        var energySum = 0.0
        for (i in 0 until numFrames) {
            var sumSq = 0.0
            val base = i * hopSize
            for (j in 0 until frameSize) {
                val s = mono22050[base + j]
                if (s.isFinite()) {
                    sumSq += (s * s).toDouble()
                }
            }
            val rms = sqrt(sumSq / frameSize).toFloat()
            energies[i] = rms
            energySum += rms
            if (rms > maxEnergy) maxEnergy = rms
        }

        val avgEnergy = (energySum / numFrames).toFloat().coerceAtLeast(1e-4f)
        val bpmTenths = estimateBpmTenths(energies, hopSize, avgEnergy, maxEnergy)

        // Find first non-silent intro frame and trailing active outro frame
        val threshold = avgEnergy * 0.25f
        val firstActiveFrame = energies.indexOfFirst { it >= threshold }.coerceAtLeast(0)
        val lastActiveFrame = energies.indexOfLast { it >= threshold }.let {
            if (it >= 0) it else energies.lastIndex.coerceAtLeast(0)
        }
        val introMs = ((firstActiveFrame.toLong() * hopSize) * 1000L) / ANALYSIS_SAMPLE_RATE
        val analyzedTailMs = ((lastActiveFrame.toLong() * hopSize) * 1000L) / ANALYSIS_SAMPLE_RATE
        val defaultOutroMs = max(introMs, totalDurationMs - 12_000L)
        val outroMs = max(introMs, minOf(defaultOutroMs, analyzedTailMs))

        return CuepointAnalysis(
            estimatedBpmTenths = bpmTenths,
            introCueInMs = introMs,
            outroCueOutMs = outroMs
        )
    }

    private fun estimateBpmTenths(
        energies: FloatArray,
        hopSize: Int,
        avgEnergy: Float,
        maxEnergy: Float
    ): Int {
        val numFrames = energies.size
        if (numFrames < 8 || maxEnergy < 1e-4f) return 1200

        // Half-wave rectified energy flux (onset novelty curve)
        val novelty = FloatArray(numFrames)
        var maxNovelty = 0f
        for (i in 1 until numFrames) {
            val diff = energies[i] - energies[i - 1]
            if (diff > 0f) {
                novelty[i] = diff
                if (diff > maxNovelty) maxNovelty = diff
            }
        }
        if (maxNovelty < max(1e-4f, avgEnergy * 0.05f)) return 1200

        // Local peak-picking with adaptive threshold and 220 ms refractory period
        val minOnsetGapHops = ceil(ONSET_REFRACTORY_SEC * ANALYSIS_SAMPLE_RATE / hopSize.toDouble()).toInt()
        val halfWin = 16
        val onsetTimesSec = ArrayList<Double>()
        var lastOnsetHop = -minOnsetGapHops

        for (i in 1 until numFrames - 1) {
            val cur = novelty[i]
            if (cur <= 0f) continue
            val isPeak = cur > novelty[i - 1] && cur >= novelty[i + 1]
            if (!isPeak) continue

            val winStart = max(0, i - halfWin)
            val winEnd = min(numFrames - 1, i + halfWin)
            var localSum = 0f
            for (k in winStart..winEnd) localSum += novelty[k]
            val localMean = localSum / (winEnd - winStart + 1)
            val adaptiveThresh = max(localMean * 1.6f, max(maxNovelty * 0.15f, 1e-4f))

            if (cur > adaptiveThresh && (i - lastOnsetHop) >= minOnsetGapHops) {
                val denom = novelty[i - 1] - 2f * cur + novelty[i + 1]
                val subHop = if (abs(denom) > 1e-6f) {
                    (0.5f * (novelty[i - 1] - novelty[i + 1]) / denom).coerceIn(-0.5f, 0.5f)
                } else {
                    0f
                }
                val onsetSec = ((i + subHop) * hopSize.toDouble()) / ANALYSIS_SAMPLE_RATE.toDouble()
                onsetTimesSec.add(onsetSec)
                lastOnsetHop = i
            }
        }

        val numBins = MAX_BPM - MIN_BPM + 1
        val ioiScores = FloatArray(numBins)
        var maxIoi = 0f
        if (onsetTimesSec.size >= 2) {
            for (a in 0 until onsetTimesSec.size - 1) {
                val maxB = min(onsetTimesSec.lastIndex, a + 3)
                for (b in (a + 1)..maxB) {
                    val dt = onsetTimesSec[b] - onsetTimesSec[a]
                    if (dt <= 0.0) continue
                    val impliedBpm = 60.0 / dt
                    if (impliedBpm < (MIN_BPM - 2) || impliedBpm > (MAX_BPM + 2)) continue
                    val pairWeight = when (b - a) {
                        1 -> 1.0f
                        2 -> 0.45f
                        else -> 0.20f
                    }
                    for (idx in 0 until numBins) {
                        val bpm = MIN_BPM + idx
                        val delta = bpm - impliedBpm
                        val gauss = exp(-0.5 * delta * delta / 4.0).toFloat()
                        val updated = ioiScores[idx] + pairWeight * gauss
                        ioiScores[idx] = updated
                        if (updated > maxIoi) maxIoi = updated
                    }
                }
            }
        }

        // Lightly smoothed novelty curve for lag-interpolated autocorrelation
        val smoothNov = FloatArray(numFrames)
        smoothNov[0] = novelty[0]
        for (i in 1 until numFrames - 1) {
            smoothNov[i] = 0.25f * novelty[i - 1] + 0.5f * novelty[i] + 0.25f * novelty[i + 1]
        }
        smoothNov[numFrames - 1] = novelty[numFrames - 1]

        val acScores = FloatArray(numBins)
        var maxAc = 0f
        for (idx in 0 until numBins) {
            val bpm = MIN_BPM + idx
            val lagF = (60.0 * ANALYSIS_SAMPLE_RATE) / (hopSize.toDouble() * bpm.toDouble())
            val lag0 = lagF.toInt()
            if (lag0 < 1 || lag0 + 1 >= numFrames) continue
            val frac = (lagF - lag0).toFloat()
            val count = numFrames - lag0 - 1
            var sum = 0.0
            for (i in 0 until count) {
                val delayed = smoothNov[i + lag0] * (1f - frac) + smoothNov[i + lag0 + 1] * frac
                sum += (smoothNov[i] * delayed).toDouble()
            }
            val score = (sum / count).toFloat()
            acScores[idx] = score
            if (score > maxAc) maxAc = score
        }

        if (maxIoi <= 0f && maxAc <= 0f) return 1200

        var bestIdx = 50 // 120 BPM fallback
        var bestScore = -1f
        for (idx in 0 until numBins) {
            val bpm = MIN_BPM + idx
            val ioiNorm = if (maxIoi > 0f) ioiScores[idx] / maxIoi else 0f
            val acNorm = if (maxAc > 0f) acScores[idx] / maxAc else 0f
            val blended = if (maxIoi > 0f && maxAc > 0f) {
                0.65f * ioiNorm + 0.35f * acNorm
            } else if (maxIoi > 0f) {
                ioiNorm
            } else {
                acNorm
            }
            // Tiny tie-breaker keeping ambiguous harmonic pairs near typical tempo band
            val prior = 0.96f + 0.04f * (1f - abs(bpm - 120f) / 55f)
            val total = blended * prior
            if (total > bestScore) {
                bestScore = total
                bestIdx = idx
            }
        }

        val coarseBpm = (MIN_BPM + bestIdx).toDouble()
        var refinedBpm = coarseBpm

        // Sub-BPM refinement from adjacent IOIs agreeing with the winning tempo bin
        if (onsetTimesSec.size >= 2) {
            var dtSum = 0.0
            var dtCount = 0
            for (i in 0 until onsetTimesSec.size - 1) {
                val dt = onsetTimesSec[i + 1] - onsetTimesSec[i]
                if (dt <= 0.0) continue
                val instBpm = 60.0 / dt
                if (abs(instBpm - coarseBpm) <= 3.5) {
                    dtSum += dt
                    dtCount++
                }
            }
            if (dtCount > 0) {
                refinedBpm = (60.0 / (dtSum / dtCount)).coerceIn(MIN_BPM.toDouble(), MAX_BPM.toDouble())
            }
        }

        return (refinedBpm * 10.0).roundToInt().coerceIn(MIN_BPM * 10, MAX_BPM * 10)
    }
}
