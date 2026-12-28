package com.spofy.app.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pitch-preserving time-stretcher wrapping Media3's [SonicAudioProcessor].
 * Scales playback speed without shifting pitch so Deck B tempo-matching avoids
 * out-of-tune artifacts and pitch snaps across the ExoPlayer handoff seam.
 */
@OptIn(UnstableApi::class)
internal object PitchPreservingTimeStretcher {
    private const val CHUNK_FRAMES = 4096
    private const val MAX_DRAIN_ITERATIONS = 512

    data class StretchedDeckBSlice(
        val pcm44kStereo: ShortArray,
        val frames: Int,
        val introStartFrame: Int,
        val loopSpanFrames: Int
    )

    fun stretchPcm16Stereo(
        pcm: ShortArray,
        startFrame: Int,
        frameCount: Int,
        speed: Float,
        sampleRateHz: Int = 44_100
    ): ShortArray {
        val totalFrames = pcm.size / 2
        if (totalFrames <= 0 || frameCount <= 0) return ShortArray(0)
        val safeStart = startFrame.coerceIn(0, totalFrames)
        val safeEnd = (safeStart.toLong() + frameCount.toLong()).coerceAtMost(totalFrames.toLong()).toInt()
        val safeCount = safeEnd - safeStart
        if (safeCount <= 0) return ShortArray(0)

        if (!speed.isFinite() || abs(speed - 1f) < 0.0005f) {
            return pcm.copyOfRange(safeStart * 2, safeEnd * 2)
        }

        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        val proc = SonicAudioProcessor()
        proc.setSpeed(safeSpeed)
        proc.setPitch(1.0f)
        proc.configure(AudioProcessor.AudioFormat(sampleRateHz, 2, C.ENCODING_PCM_16BIT))
        proc.flush()

        val estimatedOutFrames = (safeCount.toDouble() / safeSpeed.toDouble()).roundToInt() + 4096
        var outShorts = ShortArray(max(2048, estimatedOutFrames * 2))
        var outLen = 0

        fun appendOutput(buf: ByteBuffer) {
            val availShorts = buf.remaining() / 2
            if (availShorts <= 0) return
            if (outLen + availShorts > outShorts.size) {
                val nextSize = max(outShorts.size * 2, outLen + availShorts)
                outShorts = outShorts.copyOf(nextSize)
            }
            val sb = buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            sb.get(outShorts, outLen, availShorts)
            buf.position(buf.position() + availShorts * 2)
            outLen += availShorts
        }

        fun drainAvailable() {
            var guard = 0
            while (guard < MAX_DRAIN_ITERATIONS) {
                val o = proc.getOutput()
                if (!o.hasRemaining()) break
                appendOutput(o)
                guard++
            }
        }

        val chunkBytes = ByteArray(CHUNK_FRAMES * 4)
        var frameOffset = 0
        while (frameOffset < safeCount) {
            val nFrames = min(CHUNK_FRAMES, safeCount - frameOffset)
            val byteBuf = ByteBuffer.wrap(chunkBytes, 0, nFrames * 4).order(ByteOrder.LITTLE_ENDIAN)
            byteBuf.asShortBuffer().put(pcm, (safeStart + frameOffset) * 2, nFrames * 2)
            byteBuf.position(0)
            byteBuf.limit(nFrames * 4)
            proc.queueInput(byteBuf)
            drainAvailable()
            frameOffset += nFrames
        }

        proc.queueEndOfStream()
        var eosGuard = 0
        while (!proc.isEnded && eosGuard < MAX_DRAIN_ITERATIONS) {
            val o = proc.getOutput()
            if (o.hasRemaining()) {
                appendOutput(o)
            } else {
                break
            }
            eosGuard++
        }
        proc.reset()
        return if (outLen == outShorts.size) outShorts else outShorts.copyOf(outLen)
    }

    fun prepareStretchedDeckBSlice(
        bufB: ShortArray,
        bIntroStart: Int,
        neededOutputFrames: Int,
        tempoRatioB: Float,
        rawLoopSpanB: Int,
        loopFadeMargin: Int,
        sampleRateHz: Int = 44_100,
        fxTailFrames: Int = 0
    ): StretchedDeckBSlice {
        val framesB = bufB.size / 2
        if (framesB <= 0 || !tempoRatioB.isFinite() || abs(tempoRatioB - 1f) < 0.0005f) {
            return StretchedDeckBSlice(
                pcm44kStereo = bufB,
                frames = framesB,
                introStartFrame = bIntroStart.coerceIn(0, max(0, framesB - 1)),
                loopSpanFrames = rawLoopSpanB.coerceAtLeast(0)
            )
        }
        val safeMargin = loopFadeMargin.coerceAtLeast(0)
        val safeIntro = bIntroStart.coerceIn(0, max(0, framesB - 1))
        val sliceStart = (safeIntro - safeMargin).coerceAtLeast(0)
        val tailSrcNeeded = ceil(fxTailFrames.coerceAtLeast(0).toDouble() * tempoRatioB.toDouble()).toInt()
        val srcNeeded = if (rawLoopSpanB > 0) {
            rawLoopSpanB + tailSrcNeeded + safeMargin * 2 + if (fxTailFrames > 0) 2048 else 0
        } else {
            ceil(neededOutputFrames.coerceAtLeast(0).toDouble() * tempoRatioB.toDouble()).toInt() +
                safeMargin * 2 + 2048
        }
        val sliceEnd = min(framesB, safeIntro + srcNeeded)
        val frameCount = (sliceEnd - sliceStart).coerceAtLeast(0)
        val stretched = stretchPcm16Stereo(
            pcm = bufB,
            startFrame = sliceStart,
            frameCount = frameCount,
            speed = tempoRatioB,
            sampleRateHz = sampleRateHz
        )
        val stretchedFrames = stretched.size / 2
        if (stretchedFrames <= 0) {
            return StretchedDeckBSlice(
                pcm44kStereo = bufB,
                frames = framesB,
                introStartFrame = safeIntro,
                loopSpanFrames = rawLoopSpanB.coerceAtLeast(0)
            )
        }
        val stretchedIntroStart = ((safeIntro - sliceStart).toDouble() / tempoRatioB.toDouble())
            .roundToInt()
            .coerceIn(0, max(0, stretchedFrames - 1))
        val stretchedLoopSpan = if (rawLoopSpanB > 0) {
            (rawLoopSpanB.toDouble() / tempoRatioB.toDouble())
                .roundToInt()
                .coerceIn(0, max(0, stretchedFrames - stretchedIntroStart))
        } else {
            0
        }
        return StretchedDeckBSlice(
            pcm44kStereo = stretched,
            frames = stretchedFrames,
            introStartFrame = stretchedIntroStart,
            loopSpanFrames = stretchedLoopSpan
        )
    }
}
