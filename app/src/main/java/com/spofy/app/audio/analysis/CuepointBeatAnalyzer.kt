package com.spofy.app.audio.analysis

import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class CuepointAnalysis(
    val estimatedBpmTenths: Int,
    val introCueInMs: Long,
    val outroCueOutMs: Long
)

/**
 * On-device Cuepoint and Beat-Grid Analyzer using a 22,050 Hz mono RMS pipeline.
 */
object CuepointBeatAnalyzer {
    const val ANALYSIS_SAMPLE_RATE = 22_050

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
        val energies = FloatArray(numFrames)

        for (i in 0 until numFrames) {
            var sumSq = 0f
            val base = i * hopSize
            for (j in 0 until frameSize) {
                val s = mono22050[base + j]
                sumSq += s * s
            }
            energies[i] = sqrt(sumSq / frameSize)
        }

        // Simple onset peak counting for BPM estimation in 70..175 BPM range
        var onsets = 0
        val avgEnergy = energies.average().toFloat().coerceAtLeast(1e-4f)
        for (i in 1 until energies.size) {
            if (energies[i] > avgEnergy * 1.45f && energies[i] > energies[i - 1] * 1.15f) {
                onsets++
            }
        }
        val analyzedSec = mono22050.size.toFloat() / ANALYSIS_SAMPLE_RATE
        val rawBpm = ((onsets / analyzedSec) * 60f).coerceIn(70f, 175f)
        val bpmTenths = (rawBpm * 10f).roundToInt()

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
}
