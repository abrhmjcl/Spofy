package com.spofy.app.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time Media3 AudioProcessor with zero-allocation steady-state hot path:
 * - Zero-allocation direct buffer copy when bypassed or flat (no active EQ/vocal/norm)
 * - Pre-allocated biquad coefficient arrays & scratch buffers per band/channel
 * - Cached EQ coefficients recomputed only when smoothed dB delta > 1e-4
 * - 5-Band Biquad Peaking EQ (60 Hz, 230 Hz, 910 Hz, 3.6 kHz, 14 kHz) with 15 ms gain smoothing
 * - -14.0 LUFS ReplayGain normalization (-1.0 dBTP headroom guard)
 * - 250..4000 Hz Mid-Side vocal attenuation (auto-bypassed on Mono)
 * - -0.3 dBFS look-ahead envelope Soft Limiter
 */
@OptIn(UnstableApi::class)
class SpofyAudioProcessor : BaseAudioProcessor() {

    private val bandFreqsHz = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)

    @Volatile
    private var bypass: Boolean = false

    @Volatile
    private var loudnessNormEnabled: Boolean = true

    @Volatile
    private var targetEqDb: FloatArray = FloatArray(5)

    @Volatile
    private var vocalReductionLevel: Float = 0f

    @Volatile
    var activeSampleRateHz: Int = 44_100
        private set

    @Volatile
    var activeChannelCount: Int = 2
        private set

    @Volatile
    var activeEncodingName: String = "Idle"
        private set

    // Pre-allocated biquad states [band][channel]
    private var z1 = Array(5) { FloatArray(2) }
    private var z2 = Array(5) { FloatArray(2) }
    private val smoothedDb = FloatArray(5)
    private val lastCoeffDb = FloatArray(5) { Float.NaN }
    // Pre-allocated coefficients [b0, b1, b2, a1, a2] per EQ band
    private val eqCoeffs = Array(5) { floatArrayOf(1f, 0f, 0f, 0f, 0f) }
    // Pre-allocated vocal bandpass coefficients & format-cached parameters
    private val vocalLpCoeffs = floatArrayOf(1f, 0f, 0f, 0f, 0f)
    private val vocalHpCoeffs = floatArrayOf(1f, 0f, 0f, 0f, 0f)
    private var cachedSampleRateHz: Int = -1
    @Volatile
    private var targetNormGain: Float = 1.0f
    private var smoothedNormGain: Float = 1.0f
    private var wasActiveDsp: Boolean = false
    private var cachedAttackCoeff: Float = 0f
    private var cachedReleaseCoeff: Float = 0f
    private var frameSamples = FloatArray(2)
    private var partialFrameBuf = ByteArray(64)
    private var partialFrameLen = 0
    private var singleFrameBuf: ByteBuffer = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN)

    // Mid-channel vocal bandpass filter states (250..4000 Hz)
    private var vocalLpZ1 = 0f
    private var vocalLpZ2 = 0f
    private var vocalHpZ1 = 0f
    private var vocalHpZ2 = 0f

    // Envelope soft limiter state
    private var envelope = 0f

    fun updateSettings(
        eqTenthsDb: List<Int>,
        loudnessNorm: Boolean,
        dspBypass: Boolean,
        vocalReductionPct: Int
    ) {
        val clamped = FloatArray(5) { idx ->
            (eqTenthsDb.getOrElse(idx) { 0 } / 10f).coerceIn(-12f, 12f)
        }
        targetEqDb = clamped
        loudnessNormEnabled = loudnessNorm
        bypass = dspBypass
        vocalReductionLevel = (vocalReductionPct / 100f).coerceIn(0f, 1f)
    }

    /**
     * Updates dynamic track loudness target (BS.1770 integrated LUFS + linear true peak)
     * so ReplayGain normalization actually adapts per track instead of a frozen constant.
     */
    fun setTrackLoudness(measuredLufs: Float, peakLinear: Float) {
        if (!measuredLufs.isFinite() || !peakLinear.isFinite()) {
            targetNormGain = 1.0f
            return
        }
        val gain = DspMathEngine.computeNormalizeGainLinear(measuredLufs, peakLinear)
        targetNormGain = if (gain.isFinite()) gain.coerceIn(0.25f, 2.5f) else 1.0f
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        activeSampleRateHz = inputAudioFormat.sampleRate
        activeChannelCount = inputAudioFormat.channelCount
        activeEncodingName = if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            "Float32 PCM"
        } else {
            "16-bit PCM"
        }
        val channels = max(1, inputAudioFormat.channelCount)
        val bytesPerFrame = (if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) 4 else 2) * channels
        if (partialFrameBuf.size < bytesPerFrame) {
            partialFrameBuf = ByteArray(bytesPerFrame)
            singleFrameBuf = ByteBuffer.allocate(bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
        }
        partialFrameLen = 0
        if (z1[0].size != channels) {
            z1 = Array(5) { FloatArray(channels) }
            z2 = Array(5) { FloatArray(channels) }
            frameSamples = FloatArray(channels)
        } else {
            onFlush()
        }
        updateFormatCoefficients(max(8000, inputAudioFormat.sampleRate))
        return inputAudioFormat
    }

    private fun updateFormatCoefficients(sampleRateHz: Int) {
        if (cachedSampleRateHz == sampleRateHz) return
        cachedSampleRateHz = sampleRateHz
        val sr = sampleRateHz.toFloat()
        computeLowPassInto(4000f, sr, vocalLpCoeffs)
        computeHighPassInto(250f, sr, vocalHpCoeffs)
        cachedAttackCoeff = exp(-1f / (0.005f * sr))
        cachedReleaseCoeff = exp(-1f / (0.100f * sr))
        for (b in 0 until 5) {
            lastCoeffDb[b] = Float.NaN
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val ch = max(1, inputAudioFormat.channelCount)
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val bytesPerSample = if (isFloat) 4 else 2
        val frameBytes = bytesPerSample * ch
        if (partialFrameBuf.size < frameBytes) {
            partialFrameBuf = ByteArray(frameBytes)
            singleFrameBuf = ByteBuffer.allocate(frameBytes).order(ByteOrder.LITTLE_ENDIAN)
        }
        val origLimit = inputBuffer.limit()
        val origOrder = inputBuffer.order()
        val totalAvailable = partialFrameLen + remaining
        val totalFrames = totalAvailable / frameBytes
        if (totalFrames <= 0) {
            inputBuffer.get(partialFrameBuf, partialFrameLen, remaining)
            partialFrameLen += remaining
            return
        }
        val carryFramePresent = partialFrameLen > 0
        val bytesNeededFromInputForCarry = if (carryFramePresent) frameBytes - partialFrameLen else 0
        if (carryFramePresent) {
            inputBuffer.get(partialFrameBuf, partialFrameLen, bytesNeededFromInputForCarry)
            partialFrameLen = 0
            singleFrameBuf.clear()
            singleFrameBuf.put(partialFrameBuf, 0, frameBytes)
            singleFrameBuf.flip()
        }
        val remainingFramesInInput = (inputBuffer.remaining()) / frameBytes
        val remainingAlignedBytes = remainingFramesInInput * frameBytes
        val alignedBytes = totalFrames * frameBytes

        val outBuffer = replaceOutputBuffer(alignedBytes).order(ByteOrder.LITTLE_ENDIAN)

        val targets = targetEqDb
        val vocalRed = if (ch >= 2) vocalReductionLevel else 0f
        var anyEqActive = false
        for (b in 0 until 5) {
            if (abs(targets[b]) >= 0.05f || abs(smoothedDb[b]) >= 0.05f) {
                anyEqActive = true
                break
            }
        }
        val normEnabled = loudnessNormEnabled
        val rawDesired = if (normEnabled) targetNormGain else 1.0f
        val desiredNorm = if (rawDesired.isFinite()) rawDesired else 1.0f
        // Keep smoothing active while returning to unity (1.0f) so gain never hard-snaps
        val normDiffers = abs(desiredNorm - 1.0f) > 0.005f ||
            (smoothedNormGain.isFinite() && abs(smoothedNormGain - desiredNorm) > 1e-4f)

        // Zero-allocation transparent fast-path when bypassed or completely flat with no FX/norm
        if (bypass || (!anyEqActive && vocalRed <= 0.001f && !normDiffers)) {
            if (wasActiveDsp) {
                onFlush()
                smoothedDb.fill(0f)
                lastCoeffDb.fill(Float.NaN)
                smoothedNormGain = 1.0f
                wasActiveDsp = false
            }
            if (carryFramePresent) {
                outBuffer.put(singleFrameBuf)
            }
            if (remainingAlignedBytes > 0) {
                inputBuffer.limit(inputBuffer.position() + remainingAlignedBytes)
                outBuffer.put(inputBuffer)
                inputBuffer.limit(origLimit)
            }
            val leftover = inputBuffer.remaining()
            if (leftover > 0) {
                inputBuffer.get(partialFrameBuf, 0, leftover)
                partialFrameLen = leftover
            }
            outBuffer.flip()
            return
        }
        wasActiveDsp = true

        if (z1[0].size != ch) {
            z1 = Array(5) { FloatArray(ch) }
            z2 = Array(5) { FloatArray(ch) }
            frameSamples = FloatArray(ch)
        }

        val srInt = max(8000, inputAudioFormat.sampleRate)
        if (cachedSampleRateHz != srInt) {
            updateFormatCoefficients(srInt)
        }
        val sr = srInt.toFloat()

        // 15 ms smoothing factor per frame block; only recompute biquad coeffs when dB actually moved
        if (anyEqActive) {
            val blockSec = totalFrames / sr
            val alpha = (1f - exp(-blockSec / 0.015f)).coerceIn(0.05f, 1f)
            for (b in 0 until 5) {
                val nextDb = smoothedDb[b] + (targets[b] - smoothedDb[b]) * alpha
                smoothedDb[b] = if (abs(targets[b] - nextDb) < 1e-4f) targets[b] else nextDb
                if (lastCoeffDb[b].isNaN() || abs(smoothedDb[b] - lastCoeffDb[b]) > 1e-4f) {
                    computePeakingBiquadInto(bandFreqsHz[b], sr, smoothedDb[b], eqCoeffs[b])
                    lastCoeffDb[b] = smoothedDb[b]
                }
            }
        }

        val startNormGain = if (smoothedNormGain.isFinite()) smoothedNormGain else desiredNorm
        val normBlockSec = totalFrames / sr
        val normAlpha = (1f - exp(-normBlockSec / 0.015f)).coerceIn(0.02f, 1f)
        val nextSmoothed = startNormGain + (desiredNorm - startNormGain) * normAlpha
        val endNormGain = when {
            !nextSmoothed.isFinite() -> 1.0f
            abs(desiredNorm - nextSmoothed) <= 1e-4f -> desiredNorm
            else -> nextSmoothed
        }
        smoothedNormGain = endNormGain
        val invFrames = if (totalFrames > 1) 1f / (totalFrames - 1).toFloat() else 1f
        val attackCoeff = cachedAttackCoeff
        val releaseCoeff = cachedReleaseCoeff
        val useVocal = ch >= 2 && vocalRed > 0.001f
        val inOrdered = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val samples = frameSamples
        try {
            for (frame in 0 until totalFrames) {
            val srcBuf = if (carryFramePresent && frame == 0) singleFrameBuf else inOrdered
            val normGain = startNormGain + (endNormGain - startNormGain) * (frame * invFrames)
            for (c in 0 until ch) {
                val raw = if (isFloat) {
                    srcBuf.float * normGain
                } else {
                    (srcBuf.short / 32768f) * normGain
                }
                samples[c] = if (raw.isFinite()) raw else 0f
            }

            if (anyEqActive) {
                for (b in 0 until 5) {
                    if (abs(smoothedDb[b]) < 0.05f) continue
                    val coef = eqCoeffs[b]
                    val z1b = z1[b]
                    val z2b = z2[b]
                    val b0 = coef[0]
                    val b1 = coef[1]
                    val b2 = coef[2]
                    val a1 = coef[3]
                    val a2 = coef[4]
                    for (c in 0 until ch) {
                        val x = samples[c]
                        val y = b0 * x + z1b[c]
                        if (!y.isFinite()) {
                            z1b[c] = 0f
                            z2b[c] = 0f
                            samples[c] = 0f
                        } else {
                            val nextZ1 = b1 * x - a1 * y + z2b[c]
                            val nextZ2 = b2 * x - a2 * y
                            z1b[c] = if (nextZ1.isFinite()) nextZ1 else 0f
                            z2b[c] = if (nextZ2.isFinite()) nextZ2 else 0f
                            samples[c] = y
                        }
                    }
                }
            }

            if (useVocal) {
                val l = samples[0]
                val r = samples[1]
                val mid = (l + r) * 0.5f
                val side = (l - r) * 0.5f

                val hpOutRaw = vocalHpCoeffs[0] * mid + vocalHpZ1
                val hpOut = if (hpOutRaw.isFinite()) {
                    val nextHpZ1 = vocalHpCoeffs[1] * mid - vocalHpCoeffs[3] * hpOutRaw + vocalHpZ2
                    val nextHpZ2 = vocalHpCoeffs[2] * mid - vocalHpCoeffs[4] * hpOutRaw
                    vocalHpZ1 = if (nextHpZ1.isFinite()) nextHpZ1 else 0f
                    vocalHpZ2 = if (nextHpZ2.isFinite()) nextHpZ2 else 0f
                    hpOutRaw
                } else {
                    vocalHpZ1 = 0f
                    vocalHpZ2 = 0f
                    0f
                }

                val bandVocalRaw = vocalLpCoeffs[0] * hpOut + vocalLpZ1
                val bandVocal = if (bandVocalRaw.isFinite()) {
                    val nextLpZ1 = vocalLpCoeffs[1] * hpOut - vocalLpCoeffs[3] * bandVocalRaw + vocalLpZ2
                    val nextLpZ2 = vocalLpCoeffs[2] * hpOut - vocalLpCoeffs[4] * bandVocalRaw
                    vocalLpZ1 = if (nextLpZ1.isFinite()) nextLpZ1 else 0f
                    vocalLpZ2 = if (nextLpZ2.isFinite()) nextLpZ2 else 0f
                    bandVocalRaw
                } else {
                    vocalLpZ1 = 0f
                    vocalLpZ2 = 0f
                    0f
                }

                val reducedMid = mid - bandVocal * vocalRed
                val outL = reducedMid + side
                val outR = reducedMid - side
                samples[0] = if (outL.isFinite()) outL else 0f
                samples[1] = if (outR.isFinite()) outR else 0f
            }

            // Envelope soft limiter <= -0.3 dBFS (0.966f)
            var framePeak = 0f
            for (c in 0 until ch) {
                val s = samples[c]
                val absS = if (s.isFinite()) abs(s) else 0f
                if (absS > framePeak) framePeak = absS
            }
            if (!envelope.isFinite()) envelope = 0f
            envelope = if (framePeak > envelope) {
                attackCoeff * envelope + (1f - attackCoeff) * framePeak
            } else {
                releaseCoeff * envelope + (1f - releaseCoeff) * framePeak
            }
            if (!envelope.isFinite()) envelope = 0f
            val limiterGain = if (envelope > DspMathEngine.SOFT_LIMITER_CEILING) {
                DspMathEngine.SOFT_LIMITER_CEILING / envelope
            } else {
                1.0f
            }

            for (c in 0 until ch) {
                val prod = samples[c] * limiterGain
                val limited = (if (prod.isFinite()) prod else 0f).coerceIn(
                    -DspMathEngine.SOFT_LIMITER_CEILING,
                    DspMathEngine.SOFT_LIMITER_CEILING
                )
                if (isFloat) {
                    outBuffer.putFloat(limited)
                } else {
                    val s = (limited * 32767f).toInt().coerceIn(-32767, 32767).toShort()
                    outBuffer.putShort(s)
                }
            }
        }
            val leftover = inputBuffer.remaining()
            if (leftover > 0) {
                inputBuffer.get(partialFrameBuf, 0, leftover)
                partialFrameLen = leftover
            }
        } finally {
            inputBuffer.order(origOrder)
        }
        outBuffer.flip()
    }

    override fun onFlush() {
        for (b in z1.indices) {
            z1[b].fill(0f)
            z2[b].fill(0f)
        }
        vocalLpZ1 = 0f
        vocalLpZ2 = 0f
        vocalHpZ1 = 0f
        vocalHpZ2 = 0f
        envelope = 0f
        partialFrameLen = 0
    }

    override fun onReset() {
        onFlush()
        smoothedDb.fill(0f)
        lastCoeffDb.fill(Float.NaN)
        smoothedNormGain = 1.0f
        wasActiveDsp = false
    }

    private fun computePeakingBiquadInto(
        freqHz: Float,
        sampleRateHz: Float,
        gainDb: Float,
        out: FloatArray
    ) {
        val safeFreq = min(freqHz, sampleRateHz * 0.45f)
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * safeFreq / sampleRateHz
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val q = 1.2
        val alpha = sinW0 / (2.0 * q)

        val b0 = 1.0 + alpha * a
        val b1 = -2.0 * cosW0
        val b2 = 1.0 - alpha * a
        val a0 = 1.0 + alpha / a
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha / a

        out[0] = (b0 / a0).toFloat()
        out[1] = (b1 / a0).toFloat()
        out[2] = (b2 / a0).toFloat()
        out[3] = (a1 / a0).toFloat()
        out[4] = (a2 / a0).toFloat()
    }

    private fun computeLowPassInto(freqHz: Float, sampleRateHz: Float, out: FloatArray) {
        val safeFreq = min(freqHz, sampleRateHz * 0.45f)
        val w0 = 2.0 * PI * safeFreq / sampleRateHz
        val cosW0 = cos(w0)
        val alpha = sin(w0) / sqrt(2.0)
        val a0 = 1.0 + alpha
        out[0] = (((1.0 - cosW0) / 2.0) / a0).toFloat()
        out[1] = ((1.0 - cosW0) / a0).toFloat()
        out[2] = (((1.0 - cosW0) / 2.0) / a0).toFloat()
        out[3] = ((-2.0 * cosW0) / a0).toFloat()
        out[4] = ((1.0 - alpha) / a0).toFloat()
    }

    private fun computeHighPassInto(freqHz: Float, sampleRateHz: Float, out: FloatArray) {
        val safeFreq = min(freqHz, sampleRateHz * 0.45f)
        val w0 = 2.0 * PI * safeFreq / sampleRateHz
        val cosW0 = cos(w0)
        val alpha = sin(w0) / sqrt(2.0)
        val a0 = 1.0 + alpha
        out[0] = (((1.0 + cosW0) / 2.0) / a0).toFloat()
        out[1] = ((-(1.0 + cosW0)) / a0).toFloat()
        out[2] = (((1.0 + cosW0) / 2.0) / a0).toFloat()
        out[3] = ((-2.0 * cosW0) / a0).toFloat()
        out[4] = ((1.0 - alpha) / a0).toFloat()
    }
}
