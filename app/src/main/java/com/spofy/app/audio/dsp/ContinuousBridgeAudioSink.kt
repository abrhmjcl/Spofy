package com.spofy.app.audio.dsp

import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat as PlatformAudioFormat
import android.media.AudioTrack
import android.os.Process
import android.os.SystemClock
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

internal data class LagMatch(
    val lagFrames48k: Int,
    val correlation: Float,
    val measured: Boolean = true
)

internal object BridgeCatchupMath {
    const val MAX_LAG_SEARCH_FRAMES_48K = 2_880 // +/- 60 ms @ 48 kHz
    const val MIN_LAG_PROBE_FRAMES_48K = 512

    /**
     * Earliest source frame in [MixSplicePlan.pcm44kStereo] where live Song B may join.
     * Never start XFADE_TO_LIVE before [mixTotalFrames44k] so overshoot FX tails ring out fully.
     */
    fun joinReadyFrame44k(clipStartFrame44k: Int, mixTotalFrames44k: Int): Int =
        max(clipStartFrame44k, mixTotalFrames44k)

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

    private fun sampleLinearMono(pcm44kStereo: ShortArray, maxIdx: Int, pos44k: Double): Float {
        val i0 = pos44k.toInt().coerceIn(0, maxIdx)
        val i1 = min(maxIdx, i0 + 1)
        val frac = (pos44k - i0).toFloat()
        val m0 = (pcm44kStereo[i0 * 2] + pcm44kStereo[i0 * 2 + 1]) * (0.5f / 32768f)
        val m1 = (pcm44kStereo[i1 * 2] + pcm44kStereo[i1 * 2 + 1]) * (0.5f / 32768f)
        return m0 + frac * (m1 - m0)
    }

    /**
     * Finds the lag (in 48 kHz frames) such that `liveMono48k[k]` best matches
     * `pcm44kStereo` at `refPos44k + (k + lag) * (44100 / 48000)`.
     * Negative lag means live lags behind the bridge (drop `-lag` live frames);
     * positive lag means live is ahead (hold live while bridge catches up `lag` frames).
     */
    fun findBestLagFrames48k(
        liveMono48k: FloatArray,
        liveLen: Int,
        pcm44kStereo: ShortArray,
        totalFrames44k: Int,
        refPos44k: Double,
        maxLagFrames48k: Int = MAX_LAG_SEARCH_FRAMES_48K,
        minCorrelation: Float = 0.40f
    ): LagMatch {
        val n = min(liveLen, min(liveMono48k.size, 1_024))
        val safeTotal44k = min(totalFrames44k, pcm44kStereo.size / 2)
        if (n < MIN_LAG_PROBE_FRAMES_48K || safeTotal44k < 64) {
            return LagMatch(0, 0f, measured = false)
        }
        val maxIdx = safeTotal44k - 1
        val coarseStride = 8
        var coarseLiveE = 0.0
        var coarseCount = 0
        var k = 0
        while (k < n) {
            val s = liveMono48k[k].toDouble()
            coarseLiveE += s * s
            coarseCount++
            k += coarseStride
        }
        if (coarseCount == 0 || sqrt(coarseLiveE / coarseCount) < 0.004) {
            return LagMatch(0, 0f, measured = false)
        }
        val step44k = 44_100.0 / 48_000.0
        val minLag = -maxLagFrames48k.coerceAtLeast(0)
        val maxLag = maxLagFrames48k.coerceAtLeast(0)

        var bestCoarseLag = 0
        var bestCoarseCorr = -1f
        var bestCoarseScore = -2f
        var lag = minLag
        while (lag <= maxLag) {
            val start44k = refPos44k + lag * step44k
            val end44k = refPos44k + (lag + n - 1) * step44k
            if (start44k >= 0.0 && end44k <= maxIdx.toDouble()) {
                var dot = 0.0
                var refE = 0.0
                var idx = 0
                while (idx < n) {
                    val lv = liveMono48k[idx].toDouble()
                    val rv = sampleLinearMono(pcm44kStereo, maxIdx, start44k + idx * step44k).toDouble()
                    dot += lv * rv
                    refE += rv * rv
                    idx += coarseStride
                }
                if (refE > 1e-6) {
                    val corr = (dot / sqrt(coarseLiveE * refE)).toFloat()
                    val score = corr - abs(lag) * 1e-6f
                    if (score > bestCoarseScore || (abs(corr - bestCoarseCorr) < 1e-4f && abs(lag) < abs(bestCoarseLag))) {
                        bestCoarseCorr = corr
                        bestCoarseScore = score
                        bestCoarseLag = lag
                    }
                }
            }
            lag += coarseStride
        }
        if (bestCoarseCorr < minCorrelation * 0.65f) {
            return LagMatch(0, bestCoarseCorr.coerceAtLeast(0f), measured = true)
        }

        var fullLiveE = 0.0
        for (idx in 0 until n) {
            val s = liveMono48k[idx].toDouble()
            fullLiveE += s * s
        }
        val fineMin = max(minLag, bestCoarseLag - coarseStride)
        val fineMax = min(maxLag, bestCoarseLag + coarseStride)
        var bestLag = bestCoarseLag
        var bestCorr = -1f
        var bestScore = -2f
        for (fineLag in fineMin..fineMax) {
            val start44k = refPos44k + fineLag * step44k
            val end44k = refPos44k + (fineLag + n - 1) * step44k
            if (start44k < 0.0 || end44k > maxIdx.toDouble()) continue
            var dot = 0.0
            var refE = 0.0
            for (idx in 0 until n) {
                val lv = liveMono48k[idx].toDouble()
                val rv = sampleLinearMono(pcm44kStereo, maxIdx, start44k + idx * step44k).toDouble()
                dot += lv * rv
                refE += rv * rv
            }
            if (refE > 1e-6) {
                val corr = (dot / sqrt(fullLiveE * refE)).toFloat()
                val score = corr - abs(fineLag) * 1e-6f
                if (score > bestScore || (abs(corr - bestCorr) < 1e-4f && abs(fineLag) < abs(bestLag))) {
                    bestCorr = corr
                    bestScore = score
                    bestLag = fineLag
                }
            }
        }
        // On periodic low-frequency audio where lag=0 correlates identically, prefer zero shift.
        if (minLag <= 0 && maxLag >= 0 && bestLag != 0 && bestCorr >= minCorrelation) {
            val start0 = refPos44k
            val end0 = refPos44k + (n - 1) * step44k
            if (start0 >= 0.0 && end0 <= maxIdx.toDouble()) {
                var dot0 = 0.0
                var refE0 = 0.0
                for (idx in 0 until n) {
                    val lv = liveMono48k[idx].toDouble()
                    val rv = sampleLinearMono(pcm44kStereo, maxIdx, start0 + idx * step44k).toDouble()
                    dot0 += lv * rv
                    refE0 += rv * rv
                }
                if (refE0 > 1e-6) {
                    val corr0 = (dot0 / sqrt(fullLiveE * refE0)).toFloat()
                    if (corr0 >= bestCorr - 1e-3f) {
                        bestLag = 0
                        bestCorr = corr0
                    }
                }
            }
        }
        return if (bestCorr >= minCorrelation) {
            LagMatch(bestLag, bestCorr, measured = true)
        } else {
            LagMatch(0, bestCorr.coerceAtLeast(0f), measured = true)
        }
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
 * then fast-drops Song B's already-played lead frames, aligns decoder priming lag via
 * normalized cross-correlation, and executes a 35 ms equal-power crossfade straight
 * into live Song B on the exact same AudioTrack.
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
    private var configuredInSampleRate: Int = OUTPUT_SAMPLE_RATE_HZ
    private var dspConfigured: Boolean = false
    @Volatile
    private var mixProcessorNeedsReconfig: Boolean = false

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
    private var bridgeLagMeasured: Boolean = false
    private var bridgeLagOffsetFrames48k: Int = 0
    private var bridgeHoldStartMs: Long = 0L
    private val lagProbeMonoBuf = FloatArray(2_048)
    private var bridgeStopToken: AtomicBoolean? = null
    private var bridgeThread: Thread? = null
    private var bridgePcmOutBuf: ByteArray = ByteArray(BRIDGE_CHUNK_FRAMES * 4)
    private var bridgeDspInBuf: ByteBuffer = ByteBuffer.allocateDirect(BRIDGE_CHUNK_FRAMES * 4).order(ByteOrder.LITTLE_ENDIAN)

    private var normStereoBuf: ByteBuffer = ByteBuffer.allocateDirect(8_192).order(ByteOrder.LITTLE_ENDIAN)
    private var workBlendBuf: ByteBuffer = ByteBuffer.allocateDirect(8_192).order(ByteOrder.LITTLE_ENDIAN)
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
        configuredInSampleRate = sr

        val bridgingNow = synchronized(stateLock) { bridgeState != BridgeState.IDLE }
        val inAudioFmt = AudioProcessor.AudioFormat(sr, ch, enc)
        if (!bridgingNow) {
            mixProcessorNeedsReconfig = false
            try {
                mixBridgeProcessor.configure(inAudioFmt)
                mixBridgeProcessor.flush()
            } catch (t: AudioProcessor.UnhandledAudioFormatException) {
                throw AudioSink.ConfigurationException(t, inputFormat)
            }
        } else {
            mixProcessorNeedsReconfig = true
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
        val joinReady44k = BridgeCatchupMath.joinReadyFrame44k(plan.clipStartFrame44k, plan.mixTotalFrames44k).toDouble()

        // Hold MediaItem[2] until both clipStart and the full overshoot FX tail finish playing.
        val curBridgePos = synchronized(stateLock) { bridgeSrcPos44k }
        if (curBridgePos < joinReady44k) {
            return false
        }

        val isFloatIn = configuredInEncoding == C.ENCODING_PCM_FLOAT
        val inBps = if (isFloatIn) 4 else 2
        val inCh = max(1, configuredInChannels)
        val inFrameBytes = inBps * inCh
        val rawBufferFrames = buffer.remaining() / inFrameBytes
        val estIncoming48k = if (configuredInSampleRate == OUTPUT_SAMPLE_RATE_HZ) {
            rawBufferFrames
        } else {
            ((rawBufferFrames.toLong() * OUTPUT_SAMPLE_RATE_HZ) / max(1, configuredInSampleRate)).toInt()
        }
        val estWrittenDryB48k = BridgeCatchupMath.dryBFramesWritten48k(curBridgePos, plan.clipStartFrame44k)

        // Probe decoder priming/pre-skip lag read-only before consuming `buffer` into outputResampler
        // so positive lag can hold `buffer` cleanly while the bridge catches up without dropping audio.
        val consumedPreLong: Long
        val statePreEnum: BridgeState
        var lagMeasuredNow: Boolean
        var lagOffsetNow: Int
        val exhaustedNow: Boolean
        val holdStartNow: Long
        synchronized(stateLock) {
            consumedPreLong = liveBFramesConsumed48k
            statePreEnum = bridgeState
            lagMeasuredNow = bridgeLagMeasured
            lagOffsetNow = bridgeLagOffsetFrames48k
            exhaustedNow = bridgeExhausted
            holdStartNow = bridgeHoldStartMs
        }

        val refPosForProbe44k = plan.clipStartFrame44k.toDouble() +
            ((consumedPreLong.toDouble() * 44_100.0) / OUTPUT_SAMPLE_RATE_HZ.toDouble())
        if (statePreEnum == BridgeState.ACTIVE &&
            !lagMeasuredNow &&
            !exhaustedNow &&
            refPosForProbe44k >= joinReady44k &&
            rawBufferFrames >= 256 &&
            consumedPreLong + estIncoming48k >= estWrittenDryB48k - 3_360L &&
            consumedPreLong <= estWrittenDryB48k + 3_360L
        ) {
            val probeLen = extractLiveMono48kReadOnly(buffer, configuredInSampleRate, inCh, isFloatIn, lagProbeMonoBuf)
            if (probeLen >= BridgeCatchupMath.MIN_LAG_PROBE_FRAMES_48K) {
                val total44k = min(plan.totalFrames44k, plan.pcm44kStereo.size / 2)
                val match = BridgeCatchupMath.findBestLagFrames48k(
                    liveMono48k = lagProbeMonoBuf,
                    liveLen = probeLen,
                    pcm44kStereo = plan.pcm44kStereo,
                    totalFrames44k = total44k,
                    refPos44k = refPosForProbe44k
                )
                if (match.measured) {
                    lagMeasuredNow = true
                    lagOffsetNow = match.lagFrames48k
                    synchronized(stateLock) {
                        bridgeLagMeasured = true
                        bridgeLagOffsetFrames48k = match.lagFrames48k
                    }
                    val lagMs = (match.lagFrames48k * 1000f) / OUTPUT_SAMPLE_RATE_HZ.toFloat()
                    Log.d(
                        "SpofyMixAudit",
                        "continuousBridgeLagAlign pairKey=${plan.edgeKey.pairKey} " +
                            "lagFrames=${match.lagFrames48k} lagMs=${"%.1f".format(lagMs)} corr=${"%.2f".format(match.correlation)}"
                    )
                }
            }
        }

        if (statePreEnum == BridgeState.ACTIVE &&
            lagMeasuredNow &&
            !exhaustedNow &&
            (estWrittenDryB48k - lagOffsetNow) < consumedPreLong
        ) {
            if (!synchronized(stateLock) { isPlaying }) {
                synchronized(stateLock) { bridgeHoldStartMs = 0L }
                return false
            }
            val nowMs = SystemClock.elapsedRealtime()
            val startMs = if (holdStartNow > 0L) holdStartNow else nowMs.also {
                synchronized(stateLock) { bridgeHoldStartMs = it }
            }
            if (nowMs - startMs < MAX_LAG_HOLD_MS) {
                return false
            }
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

        val incomingFrames48k = resampOut.remaining() / inFrameBytes
        if (incomingFrames48k <= 0) {
            return !buffer.hasRemaining()
        }

        val curConsumed = synchronized(stateLock) { liveBFramesConsumed48k }
        val curState = synchronized(stateLock) { bridgeState }
        val adjustedEstDryB48k = (estWrittenDryB48k - lagOffsetNow).coerceAtLeast(0L)

        // Fast-drop frames strictly behind the lag-aligned bridge cursor.
        if (curState == BridgeState.ACTIVE && curConsumed + incomingFrames48k < adjustedEstDryB48k - 240L) {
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
                    bridgeStopToken?.set(true)
                    val exactDryB48k = (BridgeCatchupMath.dryBFramesWritten48k(bridgeSrcPos44k, stopPlan.clipStartFrame44k) -
                        bridgeLagOffsetFrames48k).coerceAtLeast(0L)
                    val remainingToDrop = (exactDryB48k - liveBFramesConsumed48k).coerceAtLeast(0L)
                    if (remainingToDrop >= incomingFrames48k) {
                        bridgeStopToken?.set(false)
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

            // Blend bridge & live PRE-DSP so both signals share identical EQ/norm/limiter state at frame 0.
            val stereoLive = normalizeToStereoPcm16(resampOut, liveFrames, isFloatIn, inCh)
            stereoLive.order(ByteOrder.LITTLE_ENDIAN)
            val neededBlendBytes = liveFrames * 4
            if (workBlendBuf.capacity() < neededBlendBytes) {
                workBlendBuf = ByteBuffer.allocateDirect(neededBlendBytes).order(ByteOrder.LITTLE_ENDIAN)
            }
            workBlendBuf.clear()

            val step44k = 44_100.0 / OUTPUT_SAMPLE_RATE_HZ.toDouble()
            synchronized(stateLock) {
                val p = bridgePlan ?: stopPlan
                val total44k = min(p.totalFrames44k, p.pcm44kStereo.size / 2)
                for (f in 0 until liveFrames) {
                    val liveL = stereoLive.short / 32768f
                    val liveR = stereoLive.short / 32768f
                    val finalL: Float
                    val finalR: Float
                    if (xfadeFramesDone < XFADE_TOTAL_FRAMES_48K) {
                        val brL: Float
                        val brR: Float
                        if (bridgeExhausted || bridgeSrcPos44k > max(0, total44k - 1).toDouble()) {
                            bridgeExhausted = true
                            bridgeLastL *= 0.995f
                            bridgeLastR *= 0.995f
                            brL = bridgeLastL
                            brR = bridgeLastR
                        } else {
                            val pair = BridgeCatchupMath.sampleLinearStereo(p.pcm44kStereo, total44k, bridgeSrcPos44k)
                            brL = pair.first
                            brR = pair.second
                            bridgeLastL = brL
                            bridgeLastR = brR
                            bridgeSrcPos44k += step44k
                        }
                        finalL = BridgeCatchupMath.equalPowerBlend(brL, liveL, xfadeFramesDone, XFADE_TOTAL_FRAMES_48K)
                        finalR = BridgeCatchupMath.equalPowerBlend(brR, liveR, xfadeFramesDone, XFADE_TOTAL_FRAMES_48K)
                        xfadeFramesDone++
                    } else {
                        finalL = liveL
                        finalR = liveR
                    }
                    workBlendBuf.putShort((finalL * 32768f).toInt().coerceIn(-32768, 32767).toShort())
                    workBlendBuf.putShort((finalR * 32768f).toInt().coerceIn(-32768, 32767).toShort())
                }
                liveBFramesConsumed48k += liveFrames.toLong()
                if (xfadeFramesDone >= XFADE_TOTAL_FRAMES_48K) {
                    finishedPlan = bridgePlan
                    liveFramesAfterFinish = liveBFramesConsumed48k
                    bridgeState = BridgeState.IDLE
                    bridgePlan = null
                    bridgeSrcPos44k = 0.0
                    bridgeExhausted = false
                    bridgeLagMeasured = false
                    bridgeLagOffsetFrames48k = 0
                    bridgeHoldStartMs = 0L
                }
            }

            workBlendBuf.flip()
            dspProcessor.queueInput(workBlendBuf)
            val dspOut = dspProcessor.output
            dspOut.order(ByteOrder.LITTLE_ENDIAN)
            val outByteLen = dspOut.remaining()
            if (outByteLen > 0) {
                if (workWriteBytes.size < outByteLen) {
                    workWriteBytes = ByteArray(outByteLen)
                }
                dspOut.get(workWriteBytes, 0, outByteLen)
                if (finishedPlan != null) {
                    val skipUs = (skipFrames.toLong() * 1_000_000L) / OUTPUT_SAMPLE_RATE_HZ
                    anchorPtsUs = presentationTimeUs + skipUs
                    anchorPlaybackHead48k = totalFramesWritten48k
                }
                writeBytesToTrackOrQueueLocked(workWriteBytes, 0, outByteLen)
            } else if (finishedPlan != null) {
                val skipUs = (skipFrames.toLong() * 1_000_000L) / OUTPUT_SAMPLE_RATE_HZ
                anchorPtsUs = presentationTimeUs + skipUs
                anchorPlaybackHead48k = totalFramesWritten48k
            }
        }

        if (finishedPlan != null) {
            stopBridgeThreadRef()
            val posAfterBridgeMs = (liveFramesAfterFinish * 1000L) / OUTPUT_SAMPLE_RATE_HZ
            // Re-configure mixBridgeProcessor with MediaItem[2]'s real decoded sample rate and preserve
            // the live frame anchor so Song 2 -> Song 3 triggers stay exact even on 44.1 kHz AAC.
            reconfigureMixProcessorForInputFormat(posAfterBridgeMs = posAfterBridgeMs)
            Log.d(
                "SpofyMixAudit",
                "continuousBridgeFinished pairKey=${finishedPlan!!.edgeKey.pairKey} " +
                    "clipStartBMs=${finishedPlan!!.clipStartBMs} liveFrames=$liveFramesAfterFinish " +
                    "sr=$configuredInSampleRate posAfterBridgeMs=$posAfterBridgeMs"
            )
            onBridgeFinished?.invoke(finishedPlan!!)
        }
        return origPos < buffer.position() || !buffer.hasRemaining()
    }

    private fun extractLiveMono48kReadOnly(
        src: ByteBuffer,
        inSampleRateHz: Int,
        ch: Int,
        isFloat: Boolean,
        dst: FloatArray
    ): Int {
        val bps = if (isFloat) 4 else 2
        val frameBytes = bps * max(1, ch)
        val availBytes = src.remaining()
        val inFrames = availBytes / frameBytes
        if (inFrames <= 0) return 0
        val outFrames = min(
            dst.size,
            if (inSampleRateHz == OUTPUT_SAMPLE_RATE_HZ) inFrames
            else ((inFrames.toLong() * OUTPUT_SAMPLE_RATE_HZ) / max(1, inSampleRateHz)).toInt()
        )
        if (outFrames <= 0) return 0
        val basePos = src.position()
        val origOrder = src.order()
        src.order(ByteOrder.LITTLE_ENDIAN)
        try {
            val step = inSampleRateHz.toDouble() / OUTPUT_SAMPLE_RATE_HZ.toDouble()
            val maxIdx = inFrames - 1
            for (o in 0 until outFrames) {
                val srcPos = (o * step).coerceIn(0.0, maxIdx.toDouble())
                val i0 = srcPos.toInt()
                val i1 = min(maxIdx, i0 + 1)
                val frac = (srcPos - i0).toFloat()
                val m0 = readMonoFrameAt(src, basePos + i0 * frameBytes, ch, isFloat, bps)
                val m1 = if (i1 == i0) m0 else readMonoFrameAt(src, basePos + i1 * frameBytes, ch, isFloat, bps)
                dst[o] = m0 + frac * (m1 - m0)
            }
        } finally {
            src.order(origOrder)
        }
        return outFrames
    }

    private fun readMonoFrameAt(src: ByteBuffer, byteOffset: Int, ch: Int, isFloat: Boolean, bps: Int): Float {
        val l = if (isFloat) src.getFloat(byteOffset) else src.getShort(byteOffset) / 32768f
        if (ch < 2) return l
        val r = if (isFloat) src.getFloat(byteOffset + bps) else src.getShort(byteOffset + bps) / 32768f
        return (l + r) * 0.5f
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

    private fun reconfigureMixProcessorForInputFormat(posAfterBridgeMs: Long? = null) {
        mixProcessorNeedsReconfig = false
        runCatching {
            val newFmt = AudioProcessor.AudioFormat(
                configuredInSampleRate,
                configuredInChannels,
                configuredInEncoding
            )
            mixBridgeProcessor.configure(newFmt)
            if (posAfterBridgeMs != null) {
                mixBridgeProcessor.onNewMediaItem(posAfterBridgeMs)
            }
            mixBridgeProcessor.flush()
        }
    }

    private fun writeBytesToTrackOrQueueLocked(bytes: ByteArray, offset: Int, length: Int) {
        val track = audioTrack ?: return
        val rawWritten = runCatching {
            track.write(bytes, offset, length, AudioTrack.WRITE_NON_BLOCKING)
        }.getOrDefault(-1)
        if (rawWritten < 0) {
            pendingPcm16Offset = 0
            pendingPcm16Length = 0
            Log.w("SpofyMixAudit", "audioTrackWriteError code=$rawWritten mode=nonblock")
            return
        }
        val written = rawWritten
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
            val rawWritten = runCatching {
                track.write(pendingPcm16Bytes, pendingPcm16Offset, rem, AudioTrack.WRITE_NON_BLOCKING)
            }.getOrDefault(-1)
            if (rawWritten < 0) {
                pendingPcm16Offset = 0
                pendingPcm16Length = 0
                Log.w("SpofyMixAudit", "audioTrackWriteError code=$rawWritten mode=drain")
                return true
            }
            if (rawWritten > 0) {
                pendingPcm16Offset += rawWritten
                totalFramesWritten48k += (rawWritten / 4).toLong()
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
        synchronized(audioTrackWriteLock) {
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
            bridgeLagMeasured = false
            bridgeLagOffsetFrames48k = 0
            bridgeHoldStartMs = 0L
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
        val token = AtomicBoolean(false)
        val t = Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
            bridgeWriterLoop(token)
        }, "SpofyBridgeAudio").apply { isDaemon = true }
        synchronized(stateLock) {
            bridgeStopToken = token
            bridgeThread = t
        }
        t.start()
    }

    private fun stopBridgeThreadRef() {
        val t = synchronized(stateLock) {
            bridgeStopToken?.set(true)
            bridgeStopToken = null
            val cur = bridgeThread
            bridgeThread = null
            cur
        }
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(40L) }
        }
    }

    private fun bridgeWriterLoop(stopToken: AtomicBoolean) {
        val step44k = 44_100.0 / OUTPUT_SAMPLE_RATE_HZ.toDouble()
        var consecutiveWriteErrors = 0
        while (true) {
            var sleepMs = 0L
            var shouldExit = false
            synchronized(audioTrackWriteLock) {
                val track = audioTrack
                val activePlan: MixSplicePlan?
                val playingNow: Boolean
                synchronized(stateLock) {
                    shouldExit = released || stopToken.get() || bridgeState != BridgeState.ACTIVE || bridgePlan == null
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
                    val rawFlushed = runCatching {
                        track.write(pendingPcm16Bytes, pendingPcm16Offset, remPending, AudioTrack.WRITE_BLOCKING)
                    }.getOrDefault(-1)
                    if (rawFlushed < 0) {
                        pendingPcm16Offset = 0
                        pendingPcm16Length = 0
                        consecutiveWriteErrors++
                        Log.w("SpofyMixAudit", "audioTrackWriteError code=$rawFlushed mode=bridgePending err=$consecutiveWriteErrors")
                        if (consecutiveWriteErrors >= 5) {
                            shouldExit = true
                        } else {
                            sleepMs = 20L
                        }
                        return@synchronized
                    }
                    consecutiveWriteErrors = 0
                    if (rawFlushed > 0) {
                        pendingPcm16Offset += rawFlushed
                        totalFramesWritten48k += (rawFlushed / 4).toLong()
                    } else {
                        sleepMs = 10L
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
                    if (bridgeState != BridgeState.ACTIVE || stopToken.get()) {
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
                    val rawWritten = runCatching {
                        track.write(bridgePcmOutBuf, 0, outLen, AudioTrack.WRITE_BLOCKING)
                    }.getOrDefault(-1)
                    if (rawWritten < 0) {
                        pendingPcm16Offset = 0
                        pendingPcm16Length = 0
                        consecutiveWriteErrors++
                        Log.w("SpofyMixAudit", "audioTrackWriteError code=$rawWritten mode=bridge err=$consecutiveWriteErrors")
                        if (consecutiveWriteErrors >= 5) {
                            shouldExit = true
                        } else {
                            sleepMs = 20L
                        }
                        return@synchronized
                    }
                    consecutiveWriteErrors = 0
                    val written = rawWritten
                    if (written > 0) {
                        totalFramesWritten48k += (written / 4).toLong()
                    }
                    // Queue any partial/unwritten tail so it drains before the next chunk or handoff.
                    val leftover = outLen - written
                    if (leftover > 0) {
                        if (pendingPcm16Bytes.size < leftover) {
                            pendingPcm16Bytes = ByteArray(leftover)
                        }
                        System.arraycopy(bridgePcmOutBuf, written, pendingPcm16Bytes, 0, leftover)
                        pendingPcm16Offset = 0
                        pendingPcm16Length = leftover
                        if (written == 0) {
                            sleepMs = 10L
                        }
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
            val deckBPosMs = if (posF < p.mixTotalFrames44k.toDouble()) {
                p.clipStartBMs + ((deltaDry44k * 1000.0) / 44_100.0).roundToLong()
            } else {
                val pastMix44k = (posF - p.mixTotalFrames44k.toDouble()).coerceAtLeast(0.0)
                p.handoffPosBMs + ((pastMix44k * 1000.0) / 44_100.0).roundToLong()
            }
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
            bridgeStopToken?.set(true)
            bridgeState = BridgeState.IDLE
            bridgePlan = null
            bridgeSrcPos44k = 0.0
            bridgeExhausted = false
            liveBFramesConsumed48k = 0L
            xfadeFramesDone = 0
            bridgeLagMeasured = false
            bridgeLagOffsetFrames48k = 0
            bridgeHoldStartMs = 0L
            wasActive
        }
        if (had) {
            stopBridgeThreadRef()
            if (mixProcessorNeedsReconfig) {
                synchronized(audioTrackWriteLock) {
                    reconfigureMixProcessorForInputFormat()
                }
            }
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
            bridgeHoldStartMs = 0L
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
        synchronized(audioTrackWriteLock) {
            audioTrack?.let { tr ->
                runCatching { tr.pause() }
                runCatching { tr.flush() }
            }
        }
        cancelBridge()
        synchronized(audioTrackWriteLock) {
            mixBridgeProcessor.clearPendingBridgeHandoff()
            if (mixProcessorNeedsReconfig) {
                reconfigureMixProcessorForInputFormat()
            } else {
                mixBridgeProcessor.flush()
            }
            outputResampler.flush()
            dspProcessor.flush()
            pendingPcm16Offset = 0
            pendingPcm16Length = 0
            eosSubmitted = false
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
        synchronized(audioTrackWriteLock) {
            mixBridgeProcessor.reset()
            outputResampler.reset()
            dspProcessor.reset()
            dspConfigured = false
        }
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
        private const val XFADE_TOTAL_FRAMES_48K = 1_680 // 35 ms equal-power crossfade
        private const val MAX_LAG_HOLD_MS = 250L
    }
}
