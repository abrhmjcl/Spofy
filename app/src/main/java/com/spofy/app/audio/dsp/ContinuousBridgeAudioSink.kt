package com.spofy.app.audio.dsp

import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat as PlatformAudioFormat
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin

internal object BridgeCatchupMath {
    fun dryBFramesWritten48k(bridgeSrcPos44k: Double, clipStartFrame44k: Int): Long {
        val delta44k = bridgeSrcPos44k - clipStartFrame44k.toDouble()
        if (delta44k <= 0.0) return 0L
        return ((delta44k * 48_000.0) / 44_100.0).roundToLong().coerceAtLeast(0L)
    }

    fun sampleLinearStereo(pcm44kStereo: ShortArray, totalFrames44k: Int, pos44k: Double): Pair<Float, Float> {
        if (totalFrames44k <= 0 || pcm44kStereo.size < 2) return 0f to 0f
        val maxIdx = max(0, min(totalFrames44k - 1, (pcm44kStereo.size / 2) - 1))
        val clamped = pos44k.coerceIn(0.0, maxIdx.toDouble())
        val i0 = clamped.toInt()
        val i1 = min(maxIdx, i0 + 1)
        val frac = (clamped - i0).toFloat()
        val l0 = pcm44kStereo[i0 * 2] / 32768f
        val r0 = pcm44kStereo[i0 * 2 + 1] / 32768f
        val l1 = pcm44kStereo[i1 * 2] / 32768f
        val r1 = pcm44kStereo[i1 * 2 + 1] / 32768f
        return (l0 + frac * (l1 - l0)) to (r0 + frac * (r1 - r0))
    }

    fun equalPowerBlend(bridgeSample: Float, liveSample: Float, frameIdx: Int, totalFrames: Int): Float {
        val t = (frameIdx.toFloat() / max(1, totalFrames).toFloat()).coerceIn(0f, 1f)
        val wOld = cos(t * (PI.toFloat() * 0.5f))
        val wNew = sin(t * (PI.toFloat() * 0.5f))
        return bridgeSample * wOld + liveSample * wNew
    }
}

/**
 * Single-AudioTrack Media3 AudioSink that stays continuously open (48 kHz stereo PCM16)
 * across MediaItem transitions, codec swaps (AAC <-> OPUS), and clipped starts.
 *
 * When a Mix splice hits Song A's EOS, this sink seamlessly pumps the remainder of
 * [MixSplicePlan.pcm44kStereo] (plus up to 5 s of dry Song B starting at `clipStartBMs`)
 * on a dedicated audio thread while ExoPlayer swaps decoders and seeks Song B in parallel,
 * then fast-drops Song B's already-played lead frames and executes a 15 ms equal-power
 * crossfade straight into live Song B on the exact same AudioTrack.
 */
@OptIn(UnstableApi::class)
class ContinuousBridgeAudioSink(
    private val mixBridgeProcessor: MixBridgeAudioProcessor,
    private val outputResampler: FixedSampleRateAudioProcessor,
    private val dspProcessor: SpofyAudioProcessor,
    private val isPlayWhenReadyProvider: () -> Boolean = { true },
    private val onBridgeFinished: ((MixSplicePlan) -> Unit)? = null
) : AudioSink {

    private enum class BridgeState {
        IDLE,
        ACTIVE,
        XFADE_TO_LIVE
    }

    private val audioTrackWriteLock = Any()
    private val stateLock = Any()

    private var listener: AudioSink.Listener? = null
    private var audioAttributes: AudioAttributes = AudioAttributes.DEFAULT
    private var audioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var preferredDevice: AudioDeviceInfo? = null
    private var playbackParameters: PlaybackParameters = PlaybackParameters.DEFAULT
    private var skipSilenceEnabled: Boolean = false
    private var volume: Float = 1f
    private var isPlaying: Boolean = false
    private var eosSubmitted: Boolean = false

    private var audioTrack: AudioTrack? = null
    private var audioTrackBufferBytes: Int = 0
    private var configuredInEncoding: Int = C.ENCODING_PCM_16BIT
    private var configuredInChannels: Int = 2
    private var dspConfigured: Boolean = false

    // 48 kHz stereo PCM16 write tracking & monotonic 64-bit playback head
    private var totalFramesWritten48k: Long = 0L
    private var lastPlaybackHeadRaw: Long = 0L
    private var headWrapCount: Long = 0L
    private var anchorPtsUs: Long = C.TIME_UNSET
    private var anchorPlaybackHead48k: Long = 0L

    // Pending partial write buffer for non-blocking handleBuffer() drains
    private var pendingPcm16Bytes: ByteArray = ByteArray(0)
    private var pendingPcm16Offset: Int = 0
    private var pendingPcm16Length: Int = 0

    // Bridge continuation state (lock ordering: always audioTrackWriteLock outside stateLock)
    @Volatile
    private var bridgeState: BridgeState = BridgeState.IDLE
    private var bridgePlan: MixSplicePlan? = null
    private var bridgeSrcPos44k: Double = 0.0
    private var bridgeLastL: Float = 0f
    private var bridgeLastR: Float = 0f
    private var bridgeExhausted: Boolean = false
    private var liveBFramesConsumed48k: Long = 0L
    private var xfadeFramesDone: Int = 0
    private var bridgeStopRequested: Boolean = false
    private var bridgeThread: Thread? = null
    private var bridgePcmOutBuf: ByteArray = ByteArray(BRIDGE_CHUNK_FRAMES * 4)
    private var bridgeDspInBuf: ByteBuffer = ByteBuffer.allocateDirect(BRIDGE_CHUNK_FRAMES * 4).order(ByteOrder.LITTLE_ENDIAN)

    private var normStereoBuf: ByteBuffer = ByteBuffer.allocateDirect(8_192).order(ByteOrder.LITTLE_ENDIAN)
    private var workWriteBytes: ByteArray = ByteArray(8_192)
    private var released: Boolean = false

    private val outputDspFormat = AudioProcessor.AudioFormat(
        OUTPUT_SAMPLE_RATE_HZ,
        2,
        C.ENCODING_PCM_16BIT
    )

    init {
        mixBridgeProcessor.useExternalBridgeSink = true
    }

    override fun setListener(listener: AudioSink.Listener) {
        this.listener = listener
    }

    override fun supportsFormat(format: Format): Boolean =
        getFormatSupport(format) != AudioSink.SINK_FORMAT_UNSUPPORTED

    override fun getFormatSupport(format: Format): Int {
        if (format.sampleMimeType != MimeTypes.AUDIO_RAW) {
            return AudioSink.SINK_FORMAT_UNSUPPORTED
        }
        val enc = format.pcmEncoding
        return if (enc == C.ENCODING_PCM_16BIT || enc == C.ENCODING_PCM_FLOAT) {
            AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
        } else {
            AudioSink.SINK_FORMAT_UNSUPPORTED
        }
    }

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        val enc = inputFormat.pcmEncoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) {
            throw AudioSink.ConfigurationException("Unsupported PCM encoding: $enc", inputFormat)
        }
        val ch = max(1, inputFormat.channelCount)
        val sr = max(8_000, inputFormat.sampleRate)
        configuredInEncoding = enc
        configuredInChannels = ch

        val bridgingNow = synchronized(stateLock) { bridgeState != BridgeState.IDLE }
        val inAudioFmt = AudioProcessor.AudioFormat(sr, ch, enc)
        if (!bridgingNow) {
            try {
                mixBridgeProcessor.configure(inAudioFmt)
                mixBridgeProcessor.flush()
            } catch (t: AudioProcessor.UnhandledAudioFormatException) {
                throw AudioSink.ConfigurationException(t, inputFormat)
            }
        }
        try {
            outputResampler.configure(inAudioFmt)
            outputResampler.flush()
            if (!dspConfigured) {
                dspProcessor.configure(outputDspFormat)
                dspProcessor.flush()
                dspConfigured = true
            }
        } catch (t: AudioProcessor.UnhandledAudioFormatException) {
            throw AudioSink.ConfigurationException(t, inputFormat)
        }

        synchronized(audioTrackWriteLock) {
            ensureAudioTrackLocked()
        }
        eosSubmitted = false
    }

    private fun ensureAudioTrackLocked() {
        if (audioTrack != null || released) return
        val minBuf = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE_HZ,
            PlatformAudioFormat.CHANNEL_OUT_STEREO,
            PlatformAudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(16_384)
        // ~200 ms hardware buffer: smooth against CPU spikes while keeping handoff/pause snappy.
        audioTrackBufferBytes = max(minBuf * 3, (OUTPUT_SAMPLE_RATE_HZ * 4) / 5)
        val platAttrs = PlatformAudioAttributes.Builder()
            .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
            .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val platFmt = PlatformAudioFormat.Builder()
            .setSampleRate(OUTPUT_SAMPLE_RATE_HZ)
            .setChannelMask(PlatformAudioFormat.CHANNEL_OUT_STEREO)
            .setEncoding(PlatformAudioFormat.ENCODING_PCM_16BIT)
            .build()
        val builder = AudioTrack.Builder()
            .setAudioAttributes(platAttrs)
            .setAudioFormat(platFmt)
            .setBufferSizeInBytes(audioTrackBufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
        if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
            builder.setSessionId(audioSessionId)
        }
        val track = builder.build()
        track.setVolume(volume.coerceIn(0f, 1f))
        preferredDevice?.let { runCatching { track.setPreferredDevice(it) } }
        applyPlaybackParams(track, playbackParameters)
        if (isPlaying) {
            runCatching { track.play() }
        }
        audioTrack = track
        lastPlaybackHeadRaw = 0L
        headWrapCount = 0L
        totalFramesWritten48k = 0L
        anchorPlaybackHead48k = 0L
        anchorPtsUs = C.TIME_UNSET
    }

    private fun applyPlaybackParams(track: AudioTrack, params: PlaybackParameters) {
        if (params.speed == 1f && params.pitch == 1f) return
        runCatching {
            track.playbackParams = track.playbackParams
                .setSpeed(params.speed.coerceIn(0.25f, 4f))
                .setPitch(params.pitch.coerceIn(0.25f, 4f))
        }
    }

    private fun getMonotonicPlaybackHeadLocked(): Long {
        val track = audioTrack ?: return 0L
        if (track.state != AudioTrack.STATE_INITIALIZED) return 0L
        val raw = track.playbackHeadPosition.toLong() and 0xFFFF_FFFFL
        if (raw < lastPlaybackHeadRaw && (lastPlaybackHeadRaw - raw) > 0x7FFF_FFFFL) {
            headWrapCount++
        }
        lastPlaybackHeadRaw = raw
        return (headWrapCount shl 32) + raw
    }

    override fun play() {
        synchronized(stateLock) {
            isPlaying = true
        }
        synchronized(audioTrackWriteLock) {
            ensureAudioTrackLocked()
            audioTrack?.let { tr ->
                if (tr.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    runCatching { tr.play() }
                }
            }
        }
    }

    override fun pause() {
        val preserveBridge = synchronized(stateLock) {
            bridgeState != BridgeState.IDLE && isPlayWhenReadyProvider()
        }
        if (preserveBridge) {
            // ExoPlayer calls MediaCodecAudioRenderer.onStopped()->pause() while swapping decoders
            // between MediaItem[1] and MediaItem[2]; keep AudioTrack & bridge running seamlessly.
            return
        }
        synchronized(stateLock) {
            isPlaying = false
        }
        synchronized(audioTrackWriteLock) {
            audioTrack?.let { tr ->
                if (tr.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    runCatching { tr.pause() }
                }
            }
        }
    }

    override fun handleDiscontinuity() {
        listener?.onPositionDiscontinuity()
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int
    ): Boolean {
        if (pendingPcm16Offset < pendingPcm16Length) {
            if (!drainPendingBytes()) return false
        }

        val stateSnapshot = synchronized(stateLock) { bridgeState }
        if (stateSnapshot != BridgeState.IDLE) {
            return handleBufferDuringBridge(buffer, presentationTimeUs)
        }

        if (anchorPtsUs == C.TIME_UNSET && buffer.hasRemaining()) {
            synchronized(audioTrackWriteLock) {
                anchorPtsUs = presentationTimeUs
                anchorPlaybackHead48k = totalFramesWritten48k
            }
        }

        mixBridgeProcessor.queueInput(buffer)
        pumpNormalChain()
        if (pendingPcm16Offset < pendingPcm16Length) {
            drainPendingBytes()
        }
        return !buffer.hasRemaining() && pendingPcm16Offset >= pendingPcm16Length
    }

    private fun handleBufferDuringBridge(buffer: ByteBuffer, presentationTimeUs: Long): Boolean {
        val plan = synchronized(stateLock) { bridgePlan } ?: run {
            synchronized(stateLock) { bridgeState = BridgeState.IDLE }
            return handleBuffer(buffer, presentationTimeUs, 1)
        }
        val clipStart44k = plan.clipStartFrame44k.toDouble()

        // If MediaItem[2] arrives before the bridge reaches clipStartBMs, hold it cleanly.
        val curBridgePos = synchronized(stateLock) { bridgeSrcPos44k }
        if (curBridgePos < clipStart44k) {
            return false
        }

        val origPos = buffer.position()
        val resampOut = if (buffer.hasRemaining()) {
            outputResampler.queueInput(buffer)
            outputResampler.output
        } else {
            AudioProcessor.EMPTY_BUFFER
        }
        if (!resampOut.hasRemaining()) {
            return !buffer.hasRemaining()
        }

        val isFloatIn = configuredInEncoding == C.ENCODING_PCM_FLOAT
        val inBps = if (isFloatIn) 4 else 2
        val inCh = max(1, configuredInChannels)
        val inFrameBytes = inBps * inCh
        val incomingFrames48k = resampOut.remaining() / inFrameBytes
        if (incomingFrames48k <= 0) {
            return !buffer.hasRemaining()
        }

        val estWrittenDryB48k = BridgeCatchupMath.dryBFramesWritten48k(curBridgePos, plan.clipStartFrame44k)
        val curConsumed = synchronized(stateLock) { liveBFramesConsumed48k }
        val curState = synchronized(stateLock) { bridgeState }

        // Fast-drop frames strictly behind the live bridge cursor (~15-25 ms catch-up).
        if (curState == BridgeState.ACTIVE && curConsumed + incomingFrames48k < estWrittenDryB48k - 240L) {
            resampOut.position(resampOut.position() + incomingFrames48k * inFrameBytes)
            synchronized(stateLock) {
                liveBFramesConsumed48k += incomingFrames48k.toLong()
            }
            return !buffer.hasRemaining()
        }

        var finishedPlan: MixSplicePlan? = null
        var liveFramesAfterFinish = 0L
        synchronized(audioTrackWriteLock) {
            val stopPlan: MixSplicePlan?
            val skipFrames: Int
            var doXfade = false
            synchronized(stateLock) {
                stopPlan = bridgePlan
                if (bridgeState == BridgeState.ACTIVE && stopPlan != null) {
                    bridgeStopRequested = true
                    val exactDryB48k = BridgeCatchupMath.dryBFramesWritten48k(bridgeSrcPos44k, stopPlan.clipStartFrame44k)
                    val remainingToDrop = (exactDryB48k - liveBFramesConsumed48k).coerceAtLeast(0L)
                    if (remainingToDrop >= incomingFrames48k) {
                        bridgeStopRequested = false
                        liveBFramesConsumed48k += incomingFrames48k.toLong()
                        resampOut.position(resampOut.position() + incomingFrames48k * inFrameBytes)
                        return !buffer.hasRemaining()
                    }
                    skipFrames = remainingToDrop.toInt()
                    liveBFramesConsumed48k += skipFrames.toLong()
                    bridgeState = BridgeState.XFADE_TO_LIVE
                    xfadeFramesDone = 0
                    doXfade = true
                } else if (bridgeState == BridgeState.XFADE_TO_LIVE && stopPlan != null) {
                    skipFrames = 0
                    doXfade = true
                } else {
                    skipFrames = 0
                }
            }

            if (skipFrames > 0) {
                resampOut.position(resampOut.position() + skipFrames * inFrameBytes)
            }
            val liveFrames = (resampOut.remaining() / inFrameBytes).coerceAtLeast(0)
            if (liveFrames <= 0 || !doXfade || stopPlan == null) {
                return !buffer.hasRemaining()
            }

            // Normalize to 48 kHz stereo PCM16 and run through dspProcessor so timbre matches bridge frames 1:1.
            val stereoLive = normalizeToStereoPcm16(resampOut, liveFrames, isFloatIn, inCh)
            dspProcessor.queueInput(stereoLive)
            val dspOut = dspProcessor.output
            dspOut.order(ByteOrder.LITTLE_ENDIAN)
            val outFrames = dspOut.remaining() / 4
            if (workWriteBytes.size < outFrames * 4) {
                workWriteBytes = ByteArray(outFrames * 4)
            }
            var outByteIdx = 0

            val step44k = 44_100.0 / OUTPUT_SAMPLE_RATE_HZ.toDouble()
            synchronized(stateLock) {
                val p = bridgePlan ?: stopPlan
                val total44k = min(p.totalFrames44k, p.pcm44kStereo.size / 2)
                for (f in 0 until outFrames) {
                    val liveL = dspOut.short / 32768f
                    val liveR = dspOut.short / 32768f
                    val finalL: Float
                    val finalR: Float
                    if (xfadeFramesDone < XFADE_TOTAL_FRAMES_48K) {
                        val (brL, brR) = BridgeCatchupMath.sampleLinearStereo(p.pcm44kStereo, total44k, bridgeSrcPos44k)
                        finalL = BridgeCatchupMath.equalPowerBlend(brL, liveL, xfadeFramesDone, XFADE_TOTAL_FRAMES_48K)
                        finalR = BridgeCatchupMath.equalPowerBlend(brR, liveR, xfadeFramesDone, XFADE_TOTAL_FRAMES_48K)
                        bridgeSrcPos44k += step44k
                        xfadeFramesDone++
                    } else {
                        finalL = liveL
                        finalR = liveR
                    }
                    val sL = (finalL * 32768f).toInt().coerceIn(-32768, 32767).toShort()
                    val sR = (finalR * 32768f).toInt().coerceIn(-32768, 32767).toShort()
                    workWriteBytes[outByteIdx++] = (sL.toInt() and 0xFF).toByte()
                    workWriteBytes[outByteIdx++] = ((sL.toInt() shr 8) and 0xFF).toByte()
                    workWriteBytes[outByteIdx++] = (sR.toInt() and 0xFF).toByte()
                    workWriteBytes[outByteIdx++] = ((sR.toInt() shr 8) and 0xFF).toByte()
                }
                liveBFramesConsumed48k += outFrames.toLong()
                if (xfadeFramesDone >= XFADE_TOTAL_FRAMES_48K) {
                    finishedPlan = bridgePlan
                    liveFramesAfterFinish = liveBFramesConsumed48k
                    bridgeState = BridgeState.IDLE
                    bridgePlan = null
                    bridgeStopRequested = false
                    bridgeSrcPos44k = 0.0
                    bridgeExhausted = false
                }
            }

            if (finishedPlan != null) {
                val skipUs = (skipFrames.toLong() * 1_000_000L) / OUTPUT_SAMPLE_RATE_HZ
                anchorPtsUs = presentationTimeUs + skipUs
                anchorPlaybackHead48k = totalFramesWritten48k
            }

            writeBytesToTrackOrQueueLocked(workWriteBytes, 0, outByteIdx)
        }

        if (finishedPlan != null) {
            stopBridgeThreadRef()
            // Re-configure mixBridgeProcessor cleanly for MediaItem[2]'s decoded format now that bridge is done.
            runCatching {
                val newFmt = AudioProcessor.AudioFormat(
                    OUTPUT_SAMPLE_RATE_HZ,
                    configuredInChannels,
                    configuredInEncoding
                )
                mixBridgeProcessor.configure(newFmt)
                mixBridgeProcessor.flush()
            }
            Log.d(
                "SpofyMixAudit",
                "continuousBridgeFinished pairKey=${finishedPlan!!.edgeKey.pairKey} " +
                    "clipStartBMs=${finishedPlan!!.clipStartBMs} liveFrames=$liveFramesAfterFinish"
            )
            onBridgeFinished?.invoke(finishedPlan!!)
        }
        return origPos < buffer.position() || !buffer.hasRemaining()
    }

    private fun normalizeToStereoPcm16(
        src: ByteBuffer,
        frames: Int,
        isFloat: Boolean,
        ch: Int
    ): ByteBuffer {
        val neededBytes = frames * 4
        if (normStereoBuf.capacity() < neededBytes) {
            normStereoBuf = ByteBuffer.allocateDirect(neededBytes).order(ByteOrder.LITTLE_ENDIAN)
        }
        normStereoBuf.clear()
        val origOrder = src.order()
        src.order(ByteOrder.LITTLE_ENDIAN)
        val bps = if (isFloat) 4 else 2
        if (!isFloat && ch == 2) {
            val origLimit = src.limit()
            src.limit(src.position() + neededBytes)
            normStereoBuf.put(src)
            src.limit(origLimit)
        } else {
            for (i in 0 until frames) {
                val l = if (isFloat) (src.float.coerceIn(-1f, 1f) * 32767f).toInt().toShort() else src.short
                val r = if (ch >= 2) {
                    if (isFloat) (src.float.coerceIn(-1f, 1f) * 32767f).toInt().toShort() else src.short
                } else l
                if (ch > 2) {
                    src.position(src.position() + (ch - 2) * bps)
                }
                normStereoBuf.putShort(l)
                normStereoBuf.putShort(r)
            }
        }
        src.order(origOrder)
        normStereoBuf.flip()
        return normStereoBuf
    }

    private fun pumpNormalChain() {
        val mOut = mixBridgeProcessor.output
        if (mOut.hasRemaining()) {
            outputResampler.queueInput(mOut)
        }
        val rOut = outputResampler.output
        if (rOut.hasRemaining()) {
            val isFloat = configuredInEncoding == C.ENCODING_PCM_FLOAT
            val ch = max(1, configuredInChannels)
            val bps = if (isFloat) 4 else 2
            val frames = rOut.remaining() / (bps * ch)
            if (frames > 0) {
                val stereoBuf = normalizeToStereoPcm16(rOut, frames, isFloat, ch)
                dspProcessor.queueInput(stereoBuf)
            }
        }
        val dOut = dspProcessor.output
        if (dOut.hasRemaining()) {
            synchronized(audioTrackWriteLock) {
                ensureAudioTrackLocked()
                val byteCount = dOut.remaining()
                if (workWriteBytes.size < byteCount) {
                    workWriteBytes = ByteArray(byteCount)
                }
                dOut.get(workWriteBytes, 0, byteCount)
                writeBytesToTrackOrQueueLocked(workWriteBytes, 0, byteCount)
            }
        }
    }

    private fun writeBytesToTrackOrQueueLocked(bytes: ByteArray, offset: Int, length: Int) {
        val track = audioTrack ?: return
        val written = runCatching {
            track.write(bytes, offset, length, AudioTrack.WRITE_NON_BLOCKING)
        }.getOrDefault(0).coerceAtLeast(0)
        if (written > 0) {
            totalFramesWritten48k += (written / 4).toLong()
        }
        val remaining = length - written
        if (remaining > 0) {
            if (pendingPcm16Bytes.size < remaining) {
                pendingPcm16Bytes = ByteArray(remaining)
            }
            System.arraycopy(bytes, offset + written, pendingPcm16Bytes, 0, remaining)
            pendingPcm16Offset = 0
            pendingPcm16Length = remaining
        } else {
            pendingPcm16Offset = 0
            pendingPcm16Length = 0
        }
    }

    private fun drainPendingBytes(): Boolean {
        synchronized(audioTrackWriteLock) {
            val track = audioTrack ?: return true
            val rem = pendingPcm16Length - pendingPcm16Offset
            if (rem <= 0) return true
            val written = runCatching {
                track.write(pendingPcm16Bytes, pendingPcm16Offset, rem, AudioTrack.WRITE_NON_BLOCKING)
            }.getOrDefault(0).coerceAtLeast(0)
            if (written > 0) {
                pendingPcm16Offset += written
                totalFramesWritten48k += (written / 4).toLong()
            }
            if (pendingPcm16Offset >= pendingPcm16Length) {
                pendingPcm16Offset = 0
                pendingPcm16Length = 0
                return true
            }
            return false
        }
    }

    override fun playToEndOfStream() {
        mixBridgeProcessor.queueEndOfStream()
        pumpNormalChain()
        if (pendingPcm16Offset < pendingPcm16Length) {
            drainPendingBytes()
        }
        val handoff = mixBridgeProcessor.takeBridgeHandoff()
        if (handoff != null) {
            startBridge(handoff)
            eosSubmitted = true
            return
        }
        outputResampler.queueEndOfStream()
        val rOut = outputResampler.output
        if (rOut.hasRemaining()) {
            val isFloat = configuredInEncoding == C.ENCODING_PCM_FLOAT
            val ch = max(1, configuredInChannels)
            val bps = if (isFloat) 4 else 2
            val frames = rOut.remaining() / (bps * ch)
            if (frames > 0) {
                val stereoBuf = normalizeToStereoPcm16(rOut, frames, isFloat, ch)
                dspProcessor.queueInput(stereoBuf)
            }
        }
        dspProcessor.queueEndOfStream()
        val dOut = dspProcessor.output
        if (dOut.hasRemaining()) {
            synchronized(audioTrackWriteLock) {
                ensureAudioTrackLocked()
                val byteCount = dOut.remaining()
                if (workWriteBytes.size < byteCount) {
                    workWriteBytes = ByteArray(byteCount)
                }
                dOut.get(workWriteBytes, 0, byteCount)
                writeBytesToTrackOrQueueLocked(workWriteBytes, 0, byteCount)
            }
        }
        eosSubmitted = true
    }

    private fun startBridge(handoff: BridgeHandoff) {
        synchronized(stateLock) {
            bridgePlan = handoff.plan
            bridgeSrcPos44k = handoff.resumeSrcPos44k.coerceAtLeast(0.0)
            bridgeLastL = 0f
            bridgeLastR = 0f
            bridgeExhausted = false
            liveBFramesConsumed48k = 0L
            xfadeFramesDone = 0
            bridgeStopRequested = false
            bridgeState = BridgeState.ACTIVE
        }
        Log.d(
            "SpofyMixAudit",
            "continuousBridgeStart pairKey=${handoff.plan.edgeKey.pairKey} " +
                "resumeSrc44k=${handoff.resumeSrcPos44k.toInt()} clipStart44k=${handoff.plan.clipStartFrame44k} " +
                "total44k=${handoff.plan.totalFrames44k}"
        )
        startBridgeThread()
    }

    private fun startBridgeThread() {
        stopBridgeThreadRef()
        val t = Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
            bridgeWriterLoop()
        }, "SpofyBridgeAudio").apply { isDaemon = true }
        synchronized(stateLock) {
            bridgeStopRequested = false
            bridgeThread = t
        }
        t.start()
    }

    private fun stopBridgeThreadRef() {
        val t = synchronized(stateLock) {
            bridgeStopRequested = true
            val cur = bridgeThread
            bridgeThread = null
            cur
        }
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(40L) }
        }
    }

    private fun bridgeWriterLoop() {
        val step44k = 44_100.0 / OUTPUT_SAMPLE_RATE_HZ.toDouble()
        while (true) {
            var sleepMs = 0L
            var shouldExit = false
            synchronized(audioTrackWriteLock) {
                val track = audioTrack
                val activePlan: MixSplicePlan?
                val playingNow: Boolean
                synchronized(stateLock) {
                    shouldExit = released || bridgeStopRequested || bridgeState != BridgeState.ACTIVE || bridgePlan == null
                    activePlan = bridgePlan
                    playingNow = isPlaying
                }
                if (shouldExit || activePlan == null) return@synchronized
                if (!playingNow || track == null) {
                    sleepMs = 10L
                    return@synchronized
                }
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    runCatching { track.play() }
                }
                val remPending = pendingPcm16Length - pendingPcm16Offset
                if (remPending > 0) {
                    val flushed = runCatching {
                        track.write(pendingPcm16Bytes, pendingPcm16Offset, remPending, AudioTrack.WRITE_BLOCKING)
                    }.getOrDefault(0).coerceAtLeast(0)
                    if (flushed > 0) {
                        pendingPcm16Offset += flushed
                        totalFramesWritten48k += (flushed / 4).toLong()
                    }
                    if (pendingPcm16Offset >= pendingPcm16Length) {
                        pendingPcm16Offset = 0
                        pendingPcm16Length = 0
                    }
                    return@synchronized
                }
                val head = getMonotonicPlaybackHeadLocked()
                val aheadFrames = (totalFramesWritten48k - head).coerceAtLeast(0L)
                // Keep AudioTrack ~90-180 ms full so there are zero underruns and quick catch-up.
                if (aheadFrames >= 8_640L) {
                    sleepMs = 8L
                    return@synchronized
                }

                val total44k = min(activePlan.totalFrames44k, activePlan.pcm44kStereo.size / 2)
                bridgeDspInBuf.clear()
                synchronized(stateLock) {
                    if (bridgeState != BridgeState.ACTIVE || bridgeStopRequested) {
                        shouldExit = true
                        return@synchronized
                    }
                    for (f in 0 until BRIDGE_CHUNK_FRAMES) {
                        val sL: Float
                        val sR: Float
                        if (bridgeSrcPos44k <= max(0, total44k - 1).toDouble()) {
                            val pair = BridgeCatchupMath.sampleLinearStereo(activePlan.pcm44kStereo, total44k, bridgeSrcPos44k)
                            sL = pair.first
                            sR = pair.second
                            bridgeLastL = sL
                            bridgeLastR = sR
                            bridgeSrcPos44k += step44k
                        } else {
                            if (!bridgeExhausted) {
                                bridgeExhausted = true
                                Log.w("SpofyMixAudit", "continuousBridgeExhausted pairKey=${activePlan.edgeKey.pairKey}")
                            }
                            bridgeLastL *= 0.995f
                            bridgeLastR *= 0.995f
                            sL = bridgeLastL
                            sR = bridgeLastR
                        }
                        bridgeDspInBuf.putShort((sL * 32768f).toInt().coerceIn(-32768, 32767).toShort())
                        bridgeDspInBuf.putShort((sR * 32768f).toInt().coerceIn(-32768, 32767).toShort())
                    }
                }
                if (shouldExit) return@synchronized
                bridgeDspInBuf.flip()
                dspProcessor.queueInput(bridgeDspInBuf)
                val dspOut = dspProcessor.output
                val outLen = min(dspOut.remaining(), bridgePcmOutBuf.size)
                if (outLen > 0) {
                    dspOut.get(bridgePcmOutBuf, 0, outLen)
                    val written = runCatching {
                        track.write(bridgePcmOutBuf, 0, outLen, AudioTrack.WRITE_BLOCKING)
                    }.getOrDefault(0).coerceAtLeast(0)
                    if (written > 0) {
                        totalFramesWritten48k += (written / 4).toLong()
                    }
                }
            }
            if (shouldExit) return
            if (sleepMs > 0L) {
                runCatching { Thread.sleep(sleepMs) }
            }
        }
    }

    fun isBridgeActive(): Boolean = bridgeState != BridgeState.IDLE

    fun getBridgeProgressSnapshot(): SpliceProgressSnapshot? {
        synchronized(stateLock) {
            val p = bridgePlan ?: return null
            if (bridgeState == BridgeState.IDLE) return null
            val winF = max(1, p.winFrames44k).toDouble()
            val posF = bridgeSrcPos44k.coerceAtLeast(0.0)
            val progress = (posF / winF).toFloat().coerceIn(0f, 1f)
            val mixPosAMs = p.triggerPosAMs + ((posF * 1000.0) / 44_100.0).roundToLong()
            val deltaDry44k = (posF - p.clipStartFrame44k.toDouble()).coerceAtLeast(0.0)
            val deckBPosMs = p.clipStartBMs + ((deltaDry44k * 1000.0) / 44_100.0).roundToLong()
            return SpliceProgressSnapshot(
                plan = p,
                phase = MixBridgeAudioProcessor.SplicePhase.MICRO_XFADE_TO_B,
                mixProgress = progress,
                deckBPosMs = deckBPosMs,
                mixPosAMs = mixPosAMs
            )
        }
    }

    fun cancelBridge() {
        val had = synchronized(stateLock) {
            val wasActive = bridgeState != BridgeState.IDLE || bridgePlan != null
            bridgeStopRequested = true
            bridgeState = BridgeState.IDLE
            bridgePlan = null
            bridgeSrcPos44k = 0.0
            bridgeExhausted = false
            liveBFramesConsumed48k = 0L
            xfadeFramesDone = 0
            wasActive
        }
        if (had) {
            stopBridgeThreadRef()
        }
    }

    override fun isEnded(): Boolean {
        if (bridgeState != BridgeState.IDLE) return true
        if (!eosSubmitted) return false
        if (pendingPcm16Offset < pendingPcm16Length) return false
        synchronized(audioTrackWriteLock) {
            val head = getMonotonicPlaybackHeadLocked()
            return head >= totalFramesWritten48k - 240L
        }
    }

    override fun hasPendingData(): Boolean {
        if (bridgeState != BridgeState.IDLE) return true
        if (pendingPcm16Offset < pendingPcm16Length) return true
        synchronized(audioTrackWriteLock) {
            return getMonotonicPlaybackHeadLocked() < totalFramesWritten48k
        }
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        if (bridgeState != BridgeState.IDLE) {
            return AudioSink.CURRENT_POSITION_NOT_SET
        }
        synchronized(audioTrackWriteLock) {
            val base = anchorPtsUs
            if (base == C.TIME_UNSET || audioTrack == null) return AudioSink.CURRENT_POSITION_NOT_SET
            val head = getMonotonicPlaybackHeadLocked()
            val playedSinceAnchor = (head - anchorPlaybackHead48k).coerceAtLeast(0L)
            return base + (playedSinceAnchor * 1_000_000L) / OUTPUT_SAMPLE_RATE_HZ
        }
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        this.playbackParameters = playbackParameters
        synchronized(audioTrackWriteLock) {
            audioTrack?.let { applyPlaybackParams(it, playbackParameters) }
        }
    }

    override fun getPlaybackParameters(): PlaybackParameters = playbackParameters

    override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) {
        this.skipSilenceEnabled = skipSilenceEnabled
    }

    override fun getSkipSilenceEnabled(): Boolean = skipSilenceEnabled

    override fun setAudioAttributes(audioAttributes: AudioAttributes) {
        this.audioAttributes = audioAttributes
    }

    override fun getAudioAttributes(): AudioAttributes = audioAttributes

    override fun setAudioSessionId(audioSessionId: Int) {
        this.audioSessionId = audioSessionId
    }

    override fun setAuxEffectInfo(auxEffectInfo: AuxEffectInfo) = Unit

    override fun setPreferredDevice(audioDeviceInfo: AudioDeviceInfo?) {
        preferredDevice = audioDeviceInfo
        synchronized(audioTrackWriteLock) {
            audioTrack?.let { runCatching { it.setPreferredDevice(audioDeviceInfo) } }
        }
    }

    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) = Unit

    override fun enableTunnelingV21() = Unit
    override fun disableTunneling() = Unit

    override fun setVolume(volume: Float) {
        this.volume = volume.coerceIn(0f, 1f)
        synchronized(audioTrackWriteLock) {
            audioTrack?.setVolume(this.volume)
        }
    }

    fun pauseForExplicitUserStop() {
        synchronized(stateLock) {
            isPlaying = false
        }
        synchronized(audioTrackWriteLock) {
            audioTrack?.let { tr ->
                if (tr.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    runCatching { tr.pause() }
                }
            }
        }
    }

    override fun flush() {
        val preserveBridge = synchronized(stateLock) {
            bridgeState != BridgeState.IDLE && isPlayWhenReadyProvider()
        }
        if (preserveBridge) {
            // Internal MediaCodecAudioRenderer flush during automatic decoder swap: preserve bridge & AudioTrack.
            eosSubmitted = false
            return
        }
        cancelBridge()
        mixBridgeProcessor.clearPendingBridgeHandoff()
        mixBridgeProcessor.flush()
        outputResampler.flush()
        dspProcessor.flush()
        pendingPcm16Offset = 0
        pendingPcm16Length = 0
        eosSubmitted = false
        synchronized(audioTrackWriteLock) {
            audioTrack?.let { tr ->
                runCatching { tr.pause() }
                runCatching { tr.flush() }
                if (isPlaying) {
                    runCatching { tr.play() }
                }
            }
            lastPlaybackHeadRaw = 0L
            headWrapCount = 0L
            totalFramesWritten48k = 0L
            anchorPlaybackHead48k = 0L
            anchorPtsUs = C.TIME_UNSET
        }
    }

    override fun reset() {
        val preserveBridge = synchronized(stateLock) {
            bridgeState != BridgeState.IDLE && isPlayWhenReadyProvider()
        }
        if (preserveBridge) {
            return
        }
        flush()
        mixBridgeProcessor.reset()
        outputResampler.reset()
        dspProcessor.reset()
        dspConfigured = false
    }

    override fun release() {
        released = true
        cancelBridge()
        synchronized(audioTrackWriteLock) {
            audioTrack?.let { tr ->
                runCatching { tr.pause() }
                runCatching { tr.flush() }
                runCatching { tr.release() }
            }
            audioTrack = null
        }
    }

    companion object {
        const val OUTPUT_SAMPLE_RATE_HZ = 48_000
        private const val BRIDGE_CHUNK_FRAMES = 480 // 10 ms @ 48 kHz
        private const val XFADE_TOTAL_FRAMES_48K = 720 // 15 ms equal-power crossfade
    }
}
