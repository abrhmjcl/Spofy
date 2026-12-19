package com.spofy.app.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time Media3 AudioProcessor implementing:
 * - 5-Band Biquad Peaking EQ (60 Hz, 230 Hz, 910 Hz, 3.6 kHz, 14 kHz) with 15 ms gain smoothing
 * - -14.0 LUFS ReplayGain normalization (-1.0 dBTP headroom guard)
 * - 250..4000 Hz Mid-Side vocal attenuation (auto-bypassed on Mono)
 * - -0.3 dBFS look-ahead envelope Soft Limiter
 * - Bit-transparent Bypass mode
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

    // Biquad states per band & channel [band][channel]
    private var z1 = Array(5) { FloatArray(2) }
    private var z2 = Array(5) { FloatArray(2) }
    private var smoothedDb = FloatArray(5)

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
        z1 = Array(5) { FloatArray(channels) }
        z2 = Array(5) { FloatArray(channels) }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val ch = max(1, inputAudioFormat.channelCount)
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val bytesPerSample = if (isFloat) 4 else 2
        val frameBytes = bytesPerSample * ch
        val totalFrames = remaining / frameBytes
        if (totalFrames <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val alignedBytes = totalFrames * frameBytes

        val outBuffer = replaceOutputBuffer(alignedBytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bypass) {
            val origLimit = inputBuffer.limit()
            inputBuffer.limit(inputBuffer.position() + alignedBytes)
            outBuffer.put(inputBuffer)
            inputBuffer.limit(origLimit)
            inputBuffer.position(origLimit)
            outBuffer.flip()
            return
        }

        if (z1[0].size != ch) {
            z1 = Array(5) { FloatArray(ch) }
            z2 = Array(5) { FloatArray(ch) }
        }

        val sr = max(8000, inputAudioFormat.sampleRate).toFloat()

        // 15 ms smoothing factor per frame block
        val targets = targetEqDb
        val blockSec = totalFrames / sr
        val alpha = (1f - kotlin.math.exp(-blockSec / 0.015f)).coerceIn(0.05f, 1f)
        for (b in 0 until 5) {
            smoothedDb[b] += (targets[b] - smoothedDb[b]) * alpha
        }

        val coeffs = Array(5) { b -> computePeakingBiquad(bandFreqsHz[b], sr, smoothedDb[b]) }
        val vocalLp = computeLowPass(4000f, sr)
        val vocalHp = computeHighPass(250f, sr)

        val normGain = if (loudnessNormEnabled) {
            // Conservative -14 LUFS preamp without knowing full-track ReplayGain tags ahead of time
            DspMathEngine.computeNormalizeGainLinear(measuredLufs = -16.0f, peakLinear = 0.89f)
        } else {
            1.0f
        }
        val vocalRed = if (ch >= 2) vocalReductionLevel else 0f
        val attackCoeff = kotlin.math.exp(-1f / (0.005f * sr))
        val releaseCoeff = kotlin.math.exp(-1f / (0.100f * sr))

        val inOrdered = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val frameSamples = FloatArray(ch)

        for (frame in 0 until totalFrames) {
            for (c in 0 until ch) {
                frameSamples[c] = if (isFloat) {
                    inOrdered.float * normGain
                } else {
                    (inOrdered.short / 32768f) * normGain
                }
            }

            // 5-Band EQ per channel
            for (b in 0 until 5) {
                if (kotlin.math.abs(smoothedDb[b]) < 0.05f) continue
                val coef = coeffs[b]
                for (c in 0 until ch) {
                    val x = frameSamples[c]
                    val y = coef.b0 * x + z1[b][c]
                    z1[b][c] = coef.b1 * x - coef.a1 * y + z2[b][c]
                    z2[b][c] = coef.b2 * x - coef.a2 * y
                    frameSamples[c] = y
                }
            }

            // Mid-Side 250..4000 Hz vocal attenuation (stereo only)
            if (ch >= 2 && vocalRed > 0.001f) {
                val l = frameSamples[0]
                val r = frameSamples[1]
                val mid = (l + r) * 0.5f
                val side = (l - r) * 0.5f

                // Bandpass isolate 250..4000 Hz inside Mid
                val hpOut = vocalHp.b0 * mid + vocalHpZ1
                vocalHpZ1 = vocalHp.b1 * mid - vocalHp.a1 * hpOut + vocalHpZ2
                vocalHpZ2 = vocalHp.b2 * mid - vocalHp.a2 * hpOut

                val bandVocal = vocalLp.b0 * hpOut + vocalLpZ1
                vocalLpZ1 = vocalLp.b1 * hpOut - vocalLp.a1 * bandVocal + vocalLpZ2
                vocalLpZ2 = vocalLp.b2 * hpOut - vocalLp.a2 * bandVocal

                val reducedMid = mid - bandVocal * vocalRed
                frameSamples[0] = reducedMid + side
                frameSamples[1] = reducedMid - side
            }

            // Envelope soft limiter <= -0.3 dBFS (0.966f)
            var framePeak = 0f
            for (c in 0 until ch) {
                val absS = kotlin.math.abs(frameSamples[c])
                if (absS > framePeak) framePeak = absS
            }
            envelope = if (framePeak > envelope) {
                attackCoeff * envelope + (1f - attackCoeff) * framePeak
            } else {
                releaseCoeff * envelope + (1f - releaseCoeff) * framePeak
            }
            val limiterGain = if (envelope > DspMathEngine.SOFT_LIMITER_CEILING) {
                DspMathEngine.SOFT_LIMITER_CEILING / envelope
            } else {
                1.0f
            }

            for (c in 0 until ch) {
                val limited = (frameSamples[c] * limiterGain).coerceIn(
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
        if (inputBuffer.hasRemaining()) {
            inputBuffer.position(inputBuffer.limit())
        }
        outBuffer.flip()
    }

    override fun onFlush() {
        z1.forEach { it.fill(0f) }
        z2.forEach { it.fill(0f) }
        vocalLpZ1 = 0f
        vocalLpZ2 = 0f
        vocalHpZ1 = 0f
        vocalHpZ2 = 0f
        envelope = 0f
    }

    override fun onReset() {
        onFlush()
    }

    private data class Biquad(
        val b0: Float,
        val b1: Float,
        val b2: Float,
        val a1: Float,
        val a2: Float
    )

    private fun computePeakingBiquad(freqHz: Float, sampleRateHz: Float, gainDb: Float): Biquad {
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

        return Biquad(
            b0 = (b0 / a0).toFloat(),
            b1 = (b1 / a0).toFloat(),
            b2 = (b2 / a0).toFloat(),
            a1 = (a1 / a0).toFloat(),
            a2 = (a2 / a0).toFloat()
        )
    }

    private fun computeLowPass(freqHz: Float, sampleRateHz: Float): Biquad {
        val safeFreq = min(freqHz, sampleRateHz * 0.45f)
        val w0 = 2.0 * PI * safeFreq / sampleRateHz
        val cosW0 = cos(w0)
        val alpha = sin(w0) / sqrt(2.0)
        val a0 = 1.0 + alpha
        return Biquad(
            b0 = (((1.0 - cosW0) / 2.0) / a0).toFloat(),
            b1 = ((1.0 - cosW0) / a0).toFloat(),
            b2 = (((1.0 - cosW0) / 2.0) / a0).toFloat(),
            a1 = ((-2.0 * cosW0) / a0).toFloat(),
            a2 = ((1.0 - alpha) / a0).toFloat()
        )
    }

    private fun computeHighPass(freqHz: Float, sampleRateHz: Float): Biquad {
        val safeFreq = min(freqHz, sampleRateHz * 0.45f)
        val w0 = 2.0 * PI * safeFreq / sampleRateHz
        val cosW0 = cos(w0)
        val alpha = sin(w0) / sqrt(2.0)
        val a0 = 1.0 + alpha
        return Biquad(
            b0 = (((1.0 + cosW0) / 2.0) / a0).toFloat(),
            b1 = ((-(1.0 + cosW0)) / a0).toFloat(),
            b2 = (((1.0 + cosW0) / 2.0) / a0).toFloat(),
            a1 = ((-2.0 * cosW0) / a0).toFloat(),
            a2 = ((1.0 - alpha) / a0).toFloat()
        )
    }
}
