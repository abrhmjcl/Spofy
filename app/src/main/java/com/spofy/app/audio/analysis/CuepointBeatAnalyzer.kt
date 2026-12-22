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
    val outroCueOutMs: Long,
    val beatGridConfidence: Float = 1f
)

data class CuepointAnalysisDiagnostics(
    val analysis: CuepointAnalysis,
    val acPeakCorr: Float = 0f,
    val acNoiseFloor: Float = 0f,
    val acSignal: Float = 0f,
    val ioiDensity: Float = 0f,
    val acPeakClarity: Float = 0f,
    val onsetCount: Int = 0
)

/**
 * On-device Cuepoint and Beat-Grid Analyzer using a 22,050 Hz mono RMS pipeline
 * with 220 ms onset refractory peak-picking, IOI histogram, and autocorrelation scoring.
 */
object CuepointBeatAnalyzer {
    const val ANALYSIS_SAMPLE_RATE = 22_050
    const val MIN_CONFIDENT_BEATGRID = 0.35f
    private const val MIN_BPM = 70
    private const val MAX_BPM = 175
    private const val ONSET_REFRACTORY_SEC = 0.220

    private data class BpmEstimate(
        val bpmTenths: Int,
        val confidence: Float,
        val acPeakCorr: Float = 0f,
        val acNoiseFloor: Float = 0f,
        val acSignal: Float = 0f,
        val ioiDensity: Float = 0f,
        val acPeakClarity: Float = 0f,
        val onsetCount: Int = 0
    )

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

    /**
     * Anti-aliased 2:1 downmix from 44.1 kHz interleaved 16-bit stereo PCM to 22.05 kHz mono float
     * using a 3-tap [0.25, 0.5, 0.25] binomial low-pass kernel without allocating a 44.1k float buffer.
     */
    fun downmixPcm16StereoToMono22050(interleavedStereo44k: ShortArray): FloatArray {
        val totalFrames = interleavedStereo44k.size / 2
        if (totalFrames <= 0) return FloatArray(0)
        val outCount = max(1, totalFrames / 2)
        val invScale = 1f / (2f * 32_768f)
        return FloatArray(outCount) { i ->
            val center = i * 2
            val prev = (center - 1).coerceAtLeast(0)
            val next = (center + 1).coerceAtMost(totalFrames - 1)
            val mPrev = (interleavedStereo44k[prev * 2].toFloat() + interleavedStereo44k[prev * 2 + 1].toFloat()) * invScale
            val mCenter = (interleavedStereo44k[center * 2].toFloat() + interleavedStereo44k[center * 2 + 1].toFloat()) * invScale
            val mNext = (interleavedStereo44k[next * 2].toFloat() + interleavedStereo44k[next * 2 + 1].toFloat()) * invScale
            0.25f * mPrev + 0.5f * mCenter + 0.25f * mNext
        }
    }

    fun analyze(mono22050: FloatArray, totalDurationMs: Long): CuepointAnalysis =
        analyzeWithDiagnostics(mono22050, totalDurationMs).analysis

    fun analyzeWithDiagnostics(mono22050: FloatArray, totalDurationMs: Long): CuepointAnalysisDiagnostics {
        if (mono22050.size < ANALYSIS_SAMPLE_RATE) {
            return CuepointAnalysisDiagnostics(
                analysis = CuepointAnalysis(
                    estimatedBpmTenths = 1200,
                    introCueInMs = 0L,
                    outroCueOutMs = max(0L, totalDurationMs - 12_000L),
                    beatGridConfidence = 0f
                )
            )
        }

        val frameSize = 1024
        val hopSize = 512
        val numFrames = (mono22050.size - frameSize) / hopSize
        if (numFrames < 8) {
            return CuepointAnalysisDiagnostics(
                analysis = CuepointAnalysis(
                    estimatedBpmTenths = 1200,
                    introCueInMs = 0L,
                    outroCueOutMs = max(0L, totalDurationMs - 12_000L),
                    beatGridConfidence = 0f
                )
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
        val estimate = estimateBpmTenths(energies, hopSize, avgEnergy, maxEnergy)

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

        return CuepointAnalysisDiagnostics(
            analysis = CuepointAnalysis(
                estimatedBpmTenths = estimate.bpmTenths,
                introCueInMs = introMs,
                outroCueOutMs = outroMs,
                beatGridConfidence = estimate.confidence
            ),
            acPeakCorr = estimate.acPeakCorr,
            acNoiseFloor = estimate.acNoiseFloor,
            acSignal = estimate.acSignal,
            ioiDensity = estimate.ioiDensity,
            acPeakClarity = estimate.acPeakClarity,
            onsetCount = estimate.onsetCount
        )
    }

    private fun estimateBpmTenths(
        energies: FloatArray,
        hopSize: Int,
        avgEnergy: Float,
        maxEnergy: Float
    ): BpmEstimate {
        val numFrames = energies.size
        if (numFrames < 8 || maxEnergy < 1e-4f) return BpmEstimate(1200, 0f)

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
        if (maxNovelty < max(1e-4f, avgEnergy * 0.05f)) return BpmEstimate(1200, 0f)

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
        var acSum = 0.0
        var validAcCount = 0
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
            acSum += score.toDouble()
            validAcCount++
            if (score > maxAc) maxAc = score
        }

        if (maxIoi <= 0f && maxAc <= 0f) return BpmEstimate(1200, 0f)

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

        // Length-normalized centered Pearson autocorrelation at refined tempo lag + IOI histogram density.
        // Real compressed songs with vocals/fades show moderate raw r (~0.20..0.55) over 55s (~2340 frames),
        // which is strongly significant above the 2.8/sqrt(N) (~0.058) noise floor, unlike irregular bursts.
        var smoothSum = 0.0
        for (i in 0 until numFrames) smoothSum += smoothNov[i].toDouble()
        val smoothMean = smoothSum / numFrames
        val winLagF = (60.0 * ANALYSIS_SAMPLE_RATE) / (hopSize.toDouble() * refinedBpm)
        val winLag0 = winLagF.toInt()
        var validLagCount = 0
        val acPeakCorr = if (winLag0 >= 1 && winLag0 + 1 < numFrames) {
            val winFrac = (winLagF - winLag0).toFloat()
            val count = numFrames - winLag0 - 1
            validLagCount = count
            var num = 0.0
            var den0 = 0.0
            var den1 = 0.0
            for (i in 0 until count) {
                val a = smoothNov[i].toDouble() - smoothMean
                val b = (smoothNov[i + winLag0] * (1f - winFrac) + smoothNov[i + winLag0 + 1] * winFrac).toDouble() - smoothMean
                num += a * b
                den0 += a * a
                den1 += b * b
            }
            if (den0 > 1e-12 && den1 > 1e-12) {
                (num / sqrt(den0 * den1)).toFloat().coerceIn(0f, 1f)
            } else {
                0f
            }
        } else {
            0f
        }
        val acNoiseFloor = if (validLagCount > 0) {
            min(0.22f, 2.8f / sqrt(validLagCount.toFloat()))
        } else {
            0.22f
        }
        val acSignal = ((acPeakCorr - acNoiseFloor) / 0.25f).coerceIn(0f, 1f)
        val acPeakClarity = if (maxAc > 0f && validAcCount > 1) {
            val meanAc = (acSum / validAcCount).toFloat()
            (1f - (meanAc / maxAc)).coerceIn(0f, 1f)
        } else {
            0f
        }
        val ioiPairCount = (onsetTimesSec.size - 1).coerceAtLeast(0)
        val ioiDensity = if (ioiPairCount > 0) {
            val support = min(1f, ioiPairCount / 4f)
            ((ioiScores[bestIdx] / ioiPairCount.toFloat()) * support).coerceIn(0f, 1f)
        } else {
            0f
        }
        val rawConfidence = 0.50f * acSignal + 0.30f * ioiDensity + 0.20f * acPeakClarity
        val confidence = if (rawConfidence.isFinite()) rawConfidence.coerceIn(0f, 1f) else 0f

        return BpmEstimate(
            bpmTenths = (refinedBpm * 10.0).roundToInt().coerceIn(MIN_BPM * 10, MAX_BPM * 10),
            confidence = confidence,
            acPeakCorr = acPeakCorr,
            acNoiseFloor = acNoiseFloor,
            acSignal = acSignal,
            ioiDensity = ioiDensity,
            acPeakClarity = acPeakClarity,
            onsetCount = onsetTimesSec.size
        )
    }
}
