package com.spofy.app.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * Normalizes decoded PCM output to a fixed sample rate (48 kHz by default) so ExoPlayer's
 * DefaultAudioSink can reuse the same AudioTrack across mixed AAC (44.1 kHz) and OPUS (48 kHz)
 * playlist transitions without draining, stopping, or recreating the hardware track.
 */
@OptIn(UnstableApi::class)
class FixedSampleRateAudioProcessor(
    private val targetSampleRateHz: Int = DEFAULT_TARGET_SAMPLE_RATE_HZ
) : BaseAudioProcessor() {

    private var passthrough: Boolean = true
    private var inStep: Double = 1.0
    private var srcPos: Double = 0.0
    private var hasLastFrame: Boolean = false
    private var lastFrame: FloatArray = FloatArray(2)
    private var scratchIn: FloatArray = FloatArray(2048)
    private var partialFrameBuf: ByteArray = ByteArray(64)
    private var partialFrameLen: Int = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val inRate = max(8_000, inputAudioFormat.sampleRate)
        val ch = max(1, inputAudioFormat.channelCount)
        val bps = if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameBytes = bps * ch
        if (partialFrameBuf.size < frameBytes) {
            partialFrameBuf = ByteArray(frameBytes)
        }
        if (lastFrame.size != ch) {
            lastFrame = FloatArray(ch)
        }
        partialFrameLen = 0
        srcPos = 0.0
        hasLastFrame = false
        passthrough = (inRate == targetSampleRateHz)
        inStep = inRate.toDouble() / targetSampleRateHz.toDouble()
        return if (passthrough) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat(targetSampleRateHz, ch, inputAudioFormat.encoding)
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val ch = max(1, inputAudioFormat.channelCount)
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val bps = if (isFloat) 4 else 2
        val frameBytes = bps * ch
        if (partialFrameBuf.size < frameBytes) {
            partialFrameBuf = ByteArray(frameBytes)
        }

        if (passthrough && partialFrameLen == 0) {
            val frames = remaining / frameBytes
            val alignedBytes = frames * frameBytes
            if (alignedBytes > 0) {
                val origLimit = inputBuffer.limit()
                val outBuf = replaceOutputBuffer(alignedBytes).order(ByteOrder.LITTLE_ENDIAN)
                inputBuffer.limit(inputBuffer.position() + alignedBytes)
                outBuf.put(inputBuffer)
                inputBuffer.limit(origLimit)
                outBuf.flip()
            }
            val leftover = inputBuffer.remaining()
            if (leftover > 0) {
                inputBuffer.get(partialFrameBuf, 0, leftover)
                partialFrameLen = leftover
            }
            return
        }

        val totalAvailable = partialFrameLen + remaining
        val totalFrames = totalAvailable / frameBytes
        if (totalFrames <= 0) {
            inputBuffer.get(partialFrameBuf, partialFrameLen, remaining)
            partialFrameLen += remaining
            return
        }

        val origOrder = inputBuffer.order()
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val carryPresent = partialFrameLen > 0
        if (carryPresent) {
            val needed = frameBytes - partialFrameLen
            inputBuffer.get(partialFrameBuf, partialFrameLen, needed)
            partialFrameLen = 0
        }

        if (passthrough) {
            val outBuf = replaceOutputBuffer(totalFrames * frameBytes).order(ByteOrder.LITTLE_ENDIAN)
            if (carryPresent) {
                outBuf.put(partialFrameBuf, 0, frameBytes)
            }
            val restBytes = (totalFrames - if (carryPresent) 1 else 0) * frameBytes
            if (restBytes > 0) {
                val origLimit = inputBuffer.limit()
                inputBuffer.limit(inputBuffer.position() + restBytes)
                outBuf.put(inputBuffer)
                inputBuffer.limit(origLimit)
            }
            outBuf.flip()
            inputBuffer.order(origOrder)
            val leftover = inputBuffer.remaining()
            if (leftover > 0) {
                inputBuffer.get(partialFrameBuf, 0, leftover)
                partialFrameLen = leftover
            }
            return
        }

        val neededSamples = totalFrames * ch
        if (scratchIn.size < neededSamples) {
            scratchIn = FloatArray(neededSamples)
        }
        var writeIdx = 0
        if (carryPresent) {
            var off = 0
            for (c in 0 until ch) {
                scratchIn[writeIdx++] = readSampleFromArray(partialFrameBuf, off, isFloat)
                off += bps
            }
        }
        val startFrame = if (carryPresent) 1 else 0
        for (i in startFrame until totalFrames) {
            for (c in 0 until ch) {
                scratchIn[writeIdx++] = if (isFloat) inputBuffer.float else inputBuffer.short / 32768f
            }
        }
        inputBuffer.order(origOrder)
        val leftover = inputBuffer.remaining()
        if (leftover > 0) {
            inputBuffer.get(partialFrameBuf, 0, leftover)
            partialFrameLen = leftover
        }

        // First buffer after flush/configure starts cleanly at frame 0.
        if (!hasLastFrame && srcPos < 0.0) {
            srcPos = 0.0
        }
        val maxP = (totalFrames - 1).toDouble()
        var p = srcPos
        var outFrames = 0
        while (p <= maxP) {
            outFrames++
            p += inStep
        }
        if (outFrames > 0) {
            val outBuf = replaceOutputBuffer(outFrames * frameBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (o in 0 until outFrames) {
                if (srcPos < 0.0 && hasLastFrame) {
                    val t = (srcPos + 1.0).toFloat().coerceIn(0f, 1f)
                    for (c in 0 until ch) {
                        val s0 = lastFrame[c]
                        val s1 = scratchIn[c]
                        writeSample(outBuf, s0 + t * (s1 - s0), isFloat)
                    }
                } else {
                    val clampedP = srcPos.coerceIn(0.0, maxP)
                    val i0 = clampedP.toInt()
                    val i1 = min(totalFrames - 1, i0 + 1)
                    val t = (clampedP - i0).toFloat()
                    val base0 = i0 * ch
                    val base1 = i1 * ch
                    for (c in 0 until ch) {
                        val s0 = scratchIn[base0 + c]
                        val s1 = scratchIn[base1 + c]
                        writeSample(outBuf, s0 + t * (s1 - s0), isFloat)
                    }
                }
                srcPos += inStep
            }
            outBuf.flip()
        }

        val lastBase = (totalFrames - 1) * ch
        for (c in 0 until ch) {
            lastFrame[c] = scratchIn[lastBase + c]
        }
        hasLastFrame = true
        srcPos -= totalFrames.toDouble()
    }

    override fun onFlush() {
        partialFrameLen = 0
        srcPos = 0.0
        hasLastFrame = false
    }

    override fun onReset() {
        partialFrameLen = 0
        srcPos = 0.0
        hasLastFrame = false
        passthrough = true
        inStep = 1.0
    }

    private fun readSampleFromArray(buf: ByteArray, offset: Int, isFloat: Boolean): Float {
        return if (isFloat) {
            val bits = (buf[offset].toInt() and 0xFF) or
                ((buf[offset + 1].toInt() and 0xFF) shl 8) or
                ((buf[offset + 2].toInt() and 0xFF) shl 16) or
                ((buf[offset + 3].toInt() and 0xFF) shl 24)
            java.lang.Float.intBitsToFloat(bits)
        } else {
            val lo = buf[offset].toInt() and 0xFF
            val hi = buf[offset + 1].toInt()
            ((hi shl 8) or lo).toShort() / 32768f
        }
    }

    private fun writeSample(buf: ByteBuffer, sample: Float, isFloat: Boolean) {
        val safe = if (sample.isFinite()) sample.coerceIn(-1f, 1f) else 0f
        if (isFloat) {
            buf.putFloat(safe)
        } else {
            val s = (safe * 32768f).toInt().coerceIn(-32768, 32767).toShort()
            buf.putShort(s)
        }
    }

    companion object {
        const val DEFAULT_TARGET_SAMPLE_RATE_HZ = 48_000
    }
}
