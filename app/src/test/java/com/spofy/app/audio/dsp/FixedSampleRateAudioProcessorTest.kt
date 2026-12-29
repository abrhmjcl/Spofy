package com.spofy.app.audio.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class FixedSampleRateAudioProcessorTest {

    private fun readShorts(buf: ByteBuffer): ShortArray {
        val dup = buf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val out = ShortArray(dup.remaining() / 2)
        for (i in out.indices) out[i] = dup.short
        return out
    }

    @Test
    fun passthroughAt48kCopiesSamplesExactly() {
        val proc = FixedSampleRateAudioProcessor(48_000)
        val fmt = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        val outFmt = proc.configure(fmt)
        assertEquals(48_000, outFmt.sampleRate)
        proc.flush()

        val input = ByteBuffer.allocateDirect(512 * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 512) {
            val s = (i * 17).toShort()
            input.putShort(s)
            input.putShort((-s).toShort())
        }
        input.flip()
        proc.queueInput(input)

        val out = readShorts(proc.output)
        assertEquals(512 * 2, out.size)
        assertEquals((123 * 17).toShort(), out[123 * 2])
        assertEquals((-(123 * 17)).toShort(), out[123 * 2 + 1])
    }

    @Test
    fun resamples44k1To48kAcrossChunksWithExactDurationAndSmoothWave() {
        val proc = FixedSampleRateAudioProcessor(48_000)
        val inRate = 44_100
        val outFmt = proc.configure(AudioProcessor.AudioFormat(inRate, 2, C.ENCODING_PCM_16BIT))
        assertEquals(48_000, outFmt.sampleRate)
        assertEquals(2, outFmt.channelCount)
        proc.flush()

        val freq = 440.0
        val chunkFrames = 4_410 // 100 ms chunks, total 10 chunks = 1.0 s
        val totalChunks = 10
        var totalOutFrames = 0
        var prevOutL = 0
        var maxStep = 0
        var sampleIdx = 0

        repeat(totalChunks) { chunkIdx ->
            val buf = ByteBuffer.allocateDirect(chunkFrames * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until chunkFrames) {
                val s = (sin(2.0 * PI * freq * sampleIdx / inRate) * 16_000.0).toInt().toShort()
                buf.putShort(s)
                buf.putShort(s)
                sampleIdx++
            }
            buf.flip()
            proc.queueInput(buf)
            val out = readShorts(proc.output)
            val frames = out.size / 2
            for (f in 0 until frames) {
                val cur = out[f * 2].toInt()
                if (chunkIdx > 0 || f > 0) {
                    val step = abs(cur - prevOutL)
                    if (step > maxStep) maxStep = step
                }
                prevOutL = cur
            }
            totalOutFrames += frames
        }

        // Exact duration match: 1 second @ 44.1 kHz => ~48,000 frames @ 48 kHz (within 2 frames).
        assertTrue("Expected ~48000 frames, got $totalOutFrames", abs(totalOutFrames - 48_000) <= 2)
        // Expected max step of 440 Hz @ 48 kHz (amp 16000) is ~922; assert no clicks across chunk boundaries.
        assertTrue("Detected discontinuity across chunk boundary: maxStep=$maxStep", maxStep < 1_100)
    }

    @Test
    fun flushResetsFractionalStateCleanly() {
        val proc = FixedSampleRateAudioProcessor(48_000)
        proc.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        proc.flush()

        val loud = ByteBuffer.allocateDirect(100 * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(200) { loud.putShort(20_000) }
        loud.flip()
        proc.queueInput(loud)
        proc.output

        proc.flush()
        val silent = ByteBuffer.allocateDirect(100 * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(200) { silent.putShort(0) }
        silent.flip()
        proc.queueInput(silent)
        val out = readShorts(proc.output)
        assertEquals(0.toShort(), out[0])
    }
}
