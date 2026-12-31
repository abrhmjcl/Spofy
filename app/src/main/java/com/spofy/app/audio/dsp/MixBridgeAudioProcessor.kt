package com.spofy.app.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.spofy.app.audio.studio.MixEdgeKey
import com.spofy.app.data.db.TrackEntity
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * Self-contained plan for a sample-accurate single-sink playlist Mix splice.
 *
 * `pcm44kStereo` holds the pre-rendered Mix transition (`0 until mixTotalFrames44k`)
 * immediately followed by any dry Deck B continuation needed to reach the natural
 * end of ExoPlayer's active `MediaItem` (`mixTotalFrames44k until totalFrames44k`).
 */
data class MixSplicePlan(
    val edgeKey: MixEdgeKey,
    val fromTrackId: String,
    val toTrack: TrackEntity,
    val toMediaUri: String,
    val pcm44kStereo: ShortArray,
    val mixTotalFrames44k: Int,
    val winFrames44k: Int,
    val totalFrames44k: Int,
    val triggerPosAMs: Long,
    val mixEndInAMs: Long,
    val fullDurAMs: Long,
    val overshootMs: Long,
    val handoffPosBMs: Long,
    val clipStartBMs: Long,
    val deckBStartPosMs: Long,
    val deckBTempoRatio: Float,
    val uiTakeoverFrac: Float,
    val activeClipOffsetMsA: Long,
    val fromDurationMs: Long,
    val presetName: String,
    val transitionBars: Int,
    val isIntroBLoopCleanComplete: Boolean,
    val bIntroStartFrame44k: Int,
    val rawLoopSpanB44k: Int,
    val fxTailFrames44k: Int,
    val pinnedMediaPath: String? = null,
    val artworkPromoteFrac: Float = 0.62f,
    val clipStartFrame44k: Int = 0
)

data class BridgeHandoff(
    val plan: MixSplicePlan,
    val resumeSrcPos44k: Double
)

data class SpliceProgressSnapshot(
    val plan: MixSplicePlan,
    val phase: MixBridgeAudioProcessor.SplicePhase,
    val mixProgress: Float,
    val deckBPosMs: Long,
    val mixPosAMs: Long
)

/**
 * Single-sink zero-gap splice processor placed directly ahead of [SpofyAudioProcessor].
 *
 * - Idle: zero-allocation transparent passthrough.
 * - Armed: tracks exact input frame count inside ExoPlayer's active `MediaItem` and
 *   switches seamlessly into the pre-rendered 44.1 kHz stereo Mix + Deck B tail at
 *   `triggerPosAMs` with zero IPC, zero second AudioTrack, and zero AudioFocus churn.
 * - Boundary: carries any FX tail overshoot straight across `MediaItem[0] -> MediaItem[1]`
 *   and closes with a 10 ms equal-power micro-crossfade into the live clipped `MediaItem[1]`.
 */
@OptIn(UnstableApi::class)
class MixBridgeAudioProcessor : BaseAudioProcessor() {

    enum class SplicePhase {
        IDLE,
        ARMED,
        SPLICING_A,
        SPLICING_B_OVERFLOW,
        MICRO_XFADE_TO_B
    }

    private val lock = Any()

    @Volatile
    private var activePlan: MixSplicePlan? = null

    @Volatile
    private var phase: SplicePhase = SplicePhase.IDLE

    @Volatile
    private var onSpliceStarted: ((MixSplicePlan) -> Unit)? = null

    @Volatile
    private var onSpliceFinished: ((MixSplicePlan) -> Unit)? = null

    @Volatile
    private var onDiagnostic: ((event: String, detail: String) -> Unit)? = null

    @Volatile
    var useExternalBridgeSink: Boolean = false

    private var pendingBridgeHandoff: BridgeHandoff? = null
    // Preserves the handed-off edgeKey after ContinuousBridgeAudioSink consumes pendingBridgeHandoff
    // so ExoPlayer's delayed onMediaItemTransition(AUTO) still applies clipStartBMs instead of resetting to 0.
    private var lastExternalBridgeEdgeKey: MixEdgeKey? = null

    // Guarded by lock when transitioning; read/updated on audio thread in steady state.
    private var anchorFrameOffset: Long = 0L
    private var framesProcessedSinceAnchor: Long = 0L
    private var pendingAnchorPosMs: Long? = null
    private var awaitingNextItem: Boolean = false
    private var srcPos44k: Double = 0.0
    private var lastOutL: Float = 0f
    private var lastOutR: Float = 0f
    private var xfadeFramesDone: Int = 0
    private var xfadeTotalFrames: Int = 882
    private var entryXfadeFramesDone: Int = 0
    private var entryXfadeTotalFrames: Int = 1_103
    private var partialFrameBuf = ByteArray(64)
    private var partialFrameLen = 0
    private var cachedSampleRateHz: Int = 44_100
    private var safetyExhaustedLogged: Boolean = false

    fun setCallbacks(
        started: ((MixSplicePlan) -> Unit)?,
        finished: ((MixSplicePlan) -> Unit)?
    ) {
        onSpliceStarted = started
        onSpliceFinished = finished
    }

    fun setDiagnosticCallback(callback: ((event: String, detail: String) -> Unit)?) {
        onDiagnostic = callback
    }

    fun takeBridgeHandoff(): BridgeHandoff? = synchronized(lock) {
        val h = pendingBridgeHandoff
        pendingBridgeHandoff = null
        if (h != null) {
            lastExternalBridgeEdgeKey = h.plan.edgeKey
        }
        h
    }

    fun clearPendingBridgeHandoff() {
        synchronized(lock) {
            pendingBridgeHandoff = null
        }
    }

    fun armPlan(plan: MixSplicePlan, currentFallbackPosMs: Long? = null) {
        var resyncDiag: String? = null
        synchronized(lock) {
            if (phase == SplicePhase.SPLICING_A ||
                phase == SplicePhase.SPLICING_B_OVERFLOW ||
                phase == SplicePhase.MICRO_XFADE_TO_B
            ) {
                return
            }
            activePlan = plan
            phase = SplicePhase.ARMED
            lastExternalBridgeEdgeKey = null
            awaitingNextItem = false
            safetyExhaustedLogged = false
            srcPos44k = 0.0
            xfadeFramesDone = 0
            entryXfadeFramesDone = entryXfadeTotalFrames
            lastOutL = 0f
            lastOutR = 0f
            if (currentFallbackPosMs != null && pendingAnchorPosMs == null) {
                val safeFallback = currentFallbackPosMs.coerceAtLeast(0L)
                val trackedMs = ((anchorFrameOffset + framesProcessedSinceAnchor) * 1000L) / max(1, cachedSampleRateHz)
                val isUnanchored = anchorFrameOffset == 0L && framesProcessedSinceAnchor == 0L
                // ExoPlayer's currentPosition lags AudioProcessor.queueInput() by ~450-600 ms of AudioTrack
                // hardware buffering. Never pull trackedMs backward for normal decode-ahead latency, and
                // allow up to 350 ms forward jitter from AudioTrack.getTimestamp() interpolation.
                val isDriftedBehind = trackedMs + 350L < safeFallback
                val isWildlyAhead = trackedMs - safeFallback > 2_500L
                val isDrifted = isDriftedBehind || isWildlyAhead
                if (isUnanchored || isDrifted) {
                    anchorFrameOffset = msToFrames(safeFallback, cachedSampleRateHz)
                    framesProcessedSinceAnchor = 0L
                    if (isDrifted && !isUnanchored) {
                        resyncDiag = "pairKey=${plan.edgeKey.pairKey} trackedMs=$trackedMs fallbackMs=$safeFallback"
                    }
                }
            }
        }
        resyncDiag?.let { onDiagnostic?.invoke("singleSinkAnchorResync", it) }
    }

    /**
     * Disarms an armed or in-flight splice. Returns true if a splice was actually active/armed.
     */
    fun clearPlan(): Boolean {
        synchronized(lock) {
            val had = activePlan != null || phase != SplicePhase.IDLE
            activePlan = null
            phase = SplicePhase.IDLE
            lastExternalBridgeEdgeKey = null
            awaitingNextItem = false
            srcPos44k = 0.0
            xfadeFramesDone = 0
            entryXfadeFramesDone = entryXfadeTotalFrames
            lastOutL = 0f
            lastOutR = 0f
            return had
        }
    }

    fun onNewMediaItem(startPositionMs: Long) {
        synchronized(lock) {
            activePlan = null
            phase = SplicePhase.IDLE
            awaitingNextItem = false
            safetyExhaustedLogged = false
            srcPos44k = 0.0
            xfadeFramesDone = 0
            entryXfadeFramesDone = entryXfadeTotalFrames
            lastOutL = 0f
            lastOutR = 0f
            pendingAnchorPosMs = startPositionMs.coerceAtLeast(0L)
            anchorFrameOffset = msToFrames(startPositionMs, cachedSampleRateHz)
            framesProcessedSinceAnchor = 0L
        }
    }

    /**
     * Updates the seek anchor. Returns true if the armed/active splice must be cancelled
     * because the user jumped inside/past the splice window or into another item.
     */
    fun onUserSeek(targetLocalPosMs: Long, isSameItem: Boolean): Boolean {
        synchronized(lock) {
            val safeMs = targetLocalPosMs.coerceAtLeast(0L)
            pendingAnchorPosMs = safeMs
            anchorFrameOffset = msToFrames(safeMs, cachedSampleRateHz)
            framesProcessedSinceAnchor = 0L
            val plan = activePlan
            if (plan == null || phase == SplicePhase.IDLE) {
                return false
            }
            val fullTargetMs = plan.activeClipOffsetMsA + safeMs
            val keepArmed = isSameItem &&
                phase == SplicePhase.ARMED &&
                fullTargetMs < plan.triggerPosAMs - 200L
            if (keepArmed) {
                return false
            }
            activePlan = null
            phase = SplicePhase.IDLE
            awaitingNextItem = false
            safetyExhaustedLogged = false
            srcPos44k = 0.0
            xfadeFramesDone = 0
            entryXfadeFramesDone = entryXfadeTotalFrames
            lastOutL = 0f
            lastOutR = 0f
            return true
        }
    }

    /**
     * Called when ExoPlayer reports an automatic boundary transition into `MediaItem[1]`.
     * Keeps any tail overshoot or 10 ms micro-crossfade running seamlessly.
     * Returns `true` only when the transition was actively spliced/overflowing/micro-xfading
     * (or already handed off to the external bridge sink for [expectedEdgeKey]);
     * returns `false` if aborted from [SplicePhase.ARMED] or [SplicePhase.IDLE].
     */
    fun onAutoTransitionIntoNextItem(expectedEdgeKey: MixEdgeKey? = null): Boolean {
        var earlyEofDiag: String? = null
        val wasSpliced: Boolean
        synchronized(lock) {
            val p = activePlan
            if (p == null) {
                val bridgedMatch = expectedEdgeKey != null && (
                    lastExternalBridgeEdgeKey == expectedEdgeKey ||
                        pendingBridgeHandoff?.plan?.edgeKey == expectedEdgeKey
                    )
                if (bridgedMatch) {
                    lastExternalBridgeEdgeKey = null
                    return true
                }
                return false
            }
            pendingAnchorPosMs = null
            when (phase) {
                SplicePhase.SPLICING_A -> {
                    wasSpliced = true
                    awaitingNextItem = false
                    val remainingMix = p.mixTotalFrames44k.toDouble() - srcPos44k
                    if (remainingMix > 4.0) {
                        phase = SplicePhase.SPLICING_B_OVERFLOW
                        if (p.overshootMs == 0L) {
                            earlyEofDiag = "pairKey=${p.edgeKey.pairKey} remainingMixFrames=${remainingMix.toInt()}"
                        }
                    } else {
                        phase = SplicePhase.MICRO_XFADE_TO_B
                        xfadeFramesDone = 0
                    }
                    anchorFrameOffset = 0L
                    framesProcessedSinceAnchor = 0L
                }
                SplicePhase.SPLICING_B_OVERFLOW,
                SplicePhase.MICRO_XFADE_TO_B -> {
                    wasSpliced = true
                    if (awaitingNextItem) {
                        awaitingNextItem = false
                        anchorFrameOffset = 0L
                        framesProcessedSinceAnchor = 0L
                    }
                }
                SplicePhase.ARMED -> {
                    // Song A ended before our frame counter hit trigger (e.g. shortened stream).
                    wasSpliced = pendingBridgeHandoff != null || (expectedEdgeKey != null && lastExternalBridgeEdgeKey == expectedEdgeKey)
                    if (wasSpliced) lastExternalBridgeEdgeKey = null
                    activePlan = null
                    phase = SplicePhase.IDLE
                    awaitingNextItem = false
                    safetyExhaustedLogged = false
                    anchorFrameOffset = 0L
                    framesProcessedSinceAnchor = 0L
                }
                SplicePhase.IDLE -> {
                    wasSpliced = pendingBridgeHandoff != null || (expectedEdgeKey != null && lastExternalBridgeEdgeKey == expectedEdgeKey)
                    if (wasSpliced) lastExternalBridgeEdgeKey = null
                }
            }
        }
        earlyEofDiag?.let { onDiagnostic?.invoke("singleSinkEarlyEof", it) }
        return wasSpliced
    }

    fun getCurrentPhase(): SplicePhase = phase

    fun getActivePlan(): MixSplicePlan? = activePlan

    fun isSplicingNow(): Boolean = when (phase) {
        SplicePhase.SPLICING_A,
        SplicePhase.SPLICING_B_OVERFLOW,
        SplicePhase.MICRO_XFADE_TO_B -> true
        else -> false
    }

    fun getProgressSnapshot(): SpliceProgressSnapshot? {
        synchronized(lock) {
            val p = activePlan ?: return null
            if (phase == SplicePhase.IDLE || phase == SplicePhase.ARMED) return null
            val winF = max(1, p.winFrames44k).toDouble()
            val posF = srcPos44k.coerceAtLeast(0.0)
            val progress = (posF / winF).toFloat().coerceIn(0f, 1f)
            val mixPosAMs = p.triggerPosAMs + ((posF * 1000.0) / SOURCE_SAMPLE_RATE).roundToLong()
            val deckBPosMs = computeDeckBPosMs(p, posF)
            return SpliceProgressSnapshot(
                plan = p,
                phase = phase,
                mixProgress = progress,
                deckBPosMs = deckBPosMs,
                mixPosAMs = mixPosAMs
            )
        }
    }

    private fun computeDeckBPosMs(plan: MixSplicePlan, srcFrame44k: Double): Long {
        val advB = srcFrame44k * plan.deckBTempoRatio.toDouble()
        val rawFrame = if (plan.rawLoopSpanB44k > 0 && srcFrame44k < plan.winFrames44k.toDouble()) {
            plan.bIntroStartFrame44k.toDouble() + (advB % plan.rawLoopSpanB44k.toDouble())
        } else if (plan.rawLoopSpanB44k > 0) {
            val postWin = (srcFrame44k - plan.winFrames44k.toDouble()).coerceAtLeast(0.0) * plan.deckBTempoRatio.toDouble()
            plan.bIntroStartFrame44k.toDouble() + plan.rawLoopSpanB44k.toDouble() + postWin
        } else {
            plan.bIntroStartFrame44k.toDouble() + advB
        }
        return ((rawFrame * 1000.0) / SOURCE_SAMPLE_RATE).roundToLong().coerceAtLeast(0L)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val sr = max(8_000, inputAudioFormat.sampleRate)
        val ch = max(1, inputAudioFormat.channelCount)
        val bps = if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameBytes = bps * ch
        if (partialFrameBuf.size < frameBytes) {
            partialFrameBuf = ByteArray(frameBytes)
        }
        synchronized(lock) {
            if (cachedSampleRateHz != sr && anchorFrameOffset > 0L) {
                val anchorMs = (anchorFrameOffset * 1000L) / max(1, cachedSampleRateHz)
                anchorFrameOffset = msToFrames(anchorMs, sr)
            }
            cachedSampleRateHz = sr
            xfadeTotalFrames = max(64, (sr * 20) / 1000) // 20 ms moving-audio crossfade into live Song B
            entryXfadeTotalFrames = max(64, (sr * 25) / 1000) // 25 ms Song A -> Mix smoothstep crossfade
            partialFrameLen = 0
        }
        return inputAudioFormat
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

        // Fast zero-alloc passthrough when idle (and no partial carry bytes).
        val snapPhase = phase
        val snapPlan = activePlan
        if ((snapPhase == SplicePhase.IDLE || snapPlan == null) && partialFrameLen == 0) {
            val frames = remaining / frameBytes
            val alignedBytes = frames * frameBytes
            if (alignedBytes > 0) {
                val origLimit = inputBuffer.limit()
                val outBuf = replaceOutputBuffer(alignedBytes).order(ByteOrder.LITTLE_ENDIAN)
                inputBuffer.limit(inputBuffer.position() + alignedBytes)
                outBuf.put(inputBuffer)
                inputBuffer.limit(origLimit)
                outBuf.flip()
                synchronized(lock) {
                    framesProcessedSinceAnchor += frames.toLong()
                }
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
        val sr = max(8_000, inputAudioFormat.sampleRate)
        val step44k = SOURCE_SAMPLE_RATE.toDouble() / sr.toDouble()
        val outBuf = replaceOutputBuffer(totalFrames * frameBytes).order(ByteOrder.LITTLE_ENDIAN)
        val origOrder = inputBuffer.order()
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val carryPresent = partialFrameLen > 0
        if (carryPresent) {
            val needed = frameBytes - partialFrameLen
            inputBuffer.get(partialFrameBuf, partialFrameLen, needed)
            partialFrameLen = 0
        }

        var startedCallbackPlan: MixSplicePlan? = null
        var finishedCallbackPlan: MixSplicePlan? = null
        var safetyDiagDetail: String? = null

        synchronized(lock) {
            if (awaitingNextItem &&
                (phase == SplicePhase.SPLICING_B_OVERFLOW || phase == SplicePhase.MICRO_XFADE_TO_B)
            ) {
                awaitingNextItem = false
                anchorFrameOffset = 0L
                framesProcessedSinceAnchor = 0L
            }
            val p = activePlan
            val triggerFrameInItem = if (p != null) {
                msToFrames((p.triggerPosAMs - p.activeClipOffsetMsA).coerceAtLeast(0L), sr)
            } else Long.MAX_VALUE
            var curFrame = anchorFrameOffset + framesProcessedSinceAnchor

            for (i in 0 until totalFrames) {
                var inL: Float
                var inR: Float
                if (carryPresent && i == 0) {
                    inL = readSampleFromArray(partialFrameBuf, 0, isFloat)
                    inR = if (ch >= 2) readSampleFromArray(partialFrameBuf, bps, isFloat) else inL
                } else {
                    inL = readSampleFromBuffer(inputBuffer, isFloat)
                    inR = if (ch >= 2) readSampleFromBuffer(inputBuffer, isFloat) else inL
                    if (ch > 2) {
                        inputBuffer.position(inputBuffer.position() + (ch - 2) * bps)
                    }
                }

                if (p != null && phase == SplicePhase.ARMED && curFrame >= triggerFrameInItem) {
                    phase = SplicePhase.SPLICING_A
                    srcPos44k = 0.0
                    entryXfadeFramesDone = 0
                    startedCallbackPlan = p
                }

                val outL: Float
                val outR: Float
                when (phase) {
                    SplicePhase.SPLICING_A,
                    SplicePhase.SPLICING_B_OVERFLOW -> {
                        if (p == null) {
                            outL = inL
                            outR = inR
                        } else {
                            val pcm = p.pcm44kStereo
                            val maxIdx = max(0, p.totalFrames44k - 1)
                            if (srcPos44k <= maxIdx.toDouble()) {
                                val idx0 = srcPos44k.toInt().coerceIn(0, maxIdx)
                                val idx1 = min(maxIdx, idx0 + 1)
                                val frac = (srcPos44k - idx0).toFloat()
                                val l0 = pcm[idx0 * 2] / 32768f
                                val r0 = pcm[idx0 * 2 + 1] / 32768f
                                val l1 = pcm[idx1 * 2] / 32768f
                                val r1 = pcm[idx1 * 2 + 1] / 32768f
                                val mixL = l0 + frac * (l1 - l0)
                                val mixR = r0 + frac * (r1 - r0)
                                if (phase == SplicePhase.SPLICING_A && entryXfadeFramesDone < entryXfadeTotalFrames) {
                                    val t = (entryXfadeFramesDone.toFloat() / max(1, entryXfadeTotalFrames).toFloat()).coerceIn(0f, 1f)
                                    val s = t * t * (3f - 2f * t)
                                    outL = inL * (1f - s) + mixL * s
                                    outR = inR * (1f - s) + mixR * s
                                    entryXfadeFramesDone++
                                } else {
                                    outL = mixL
                                    outR = mixR
                                }
                                lastOutL = outL
                                lastOutR = outR
                                srcPos44k += step44k
                                if (phase == SplicePhase.SPLICING_B_OVERFLOW && srcPos44k >= p.mixTotalFrames44k.toDouble()) {
                                    phase = SplicePhase.MICRO_XFADE_TO_B
                                    xfadeFramesDone = 0
                                }
                            } else {
                                if (phase == SplicePhase.SPLICING_B_OVERFLOW) {
                                    phase = SplicePhase.MICRO_XFADE_TO_B
                                    xfadeFramesDone = 0
                                    outL = lastOutL
                                    outR = lastOutR
                                } else {
                                    // Safety tail exhausted before boundary: decay gently instead of holding DC.
                                    if (!safetyExhaustedLogged) {
                                        safetyExhaustedLogged = true
                                        safetyDiagDetail = "pairKey=${p.edgeKey.pairKey} srcFrames=${srcPos44k.toInt()} totalFrames=${p.totalFrames44k}"
                                    }
                                    lastOutL *= 0.995f
                                    lastOutR *= 0.995f
                                    outL = lastOutL
                                    outR = lastOutR
                                }
                            }
                        }
                    }
                    SplicePhase.MICRO_XFADE_TO_B -> {
                        val t = (xfadeFramesDone.toFloat() / max(1, xfadeTotalFrames).toFloat()).coerceIn(0f, 1f)
                        val wOld = cos(t * (PI.toFloat() * 0.5f))
                        val wNew = sin(t * (PI.toFloat() * 0.5f))
                        val tailL: Float
                        val tailR: Float
                        val maxIdx = if (p != null) max(0, p.totalFrames44k - 1) else -1
                        if (p != null && srcPos44k <= maxIdx.toDouble()) {
                            val pcm = p.pcm44kStereo
                            val idx0 = srcPos44k.toInt().coerceIn(0, maxIdx)
                            val idx1 = min(maxIdx, idx0 + 1)
                            val frac = (srcPos44k - idx0).toFloat()
                            tailL = pcm[idx0 * 2] / 32768f + frac * ((pcm[idx1 * 2] - pcm[idx0 * 2]) / 32768f)
                            tailR = pcm[idx0 * 2 + 1] / 32768f + frac * ((pcm[idx1 * 2 + 1] - pcm[idx0 * 2 + 1]) / 32768f)
                            lastOutL = tailL
                            lastOutR = tailR
                            srcPos44k += step44k
                        } else {
                            // wOld = cos(t * pi/2) already ramps cleanly to 0 across the crossfade.
                            tailL = lastOutL
                            tailR = lastOutR
                        }
                        outL = tailL * wOld + inL * wNew
                        outR = tailR * wOld + inR * wNew
                        xfadeFramesDone++
                        if (xfadeFramesDone >= xfadeTotalFrames) {
                            finishedCallbackPlan = activePlan
                            activePlan = null
                            phase = SplicePhase.IDLE
                            srcPos44k = 0.0
                            xfadeFramesDone = 0
                        }
                    }
                    SplicePhase.IDLE,
                    SplicePhase.ARMED -> {
                        outL = inL
                        outR = inR
                    }
                }

                writeSample(outBuf, outL, isFloat)
                if (ch >= 2) {
                    writeSample(outBuf, outR, isFloat)
                    for (extra in 2 until ch) {
                        writeSample(outBuf, 0f, isFloat)
                    }
                }
                curFrame++
            }
            framesProcessedSinceAnchor += totalFrames.toLong()
        }

        inputBuffer.order(origOrder)
        val leftover = inputBuffer.remaining()
        if (leftover > 0) {
            inputBuffer.get(partialFrameBuf, 0, leftover)
            partialFrameLen = leftover
        }
        outBuf.flip()

        startedCallbackPlan?.let { onSpliceStarted?.invoke(it) }
        finishedCallbackPlan?.let { onSpliceFinished?.invoke(it) }
        safetyDiagDetail?.let { onDiagnostic?.invoke("singleSinkSafetyExhausted", it) }
    }

    override fun onQueueEndOfStream() {
        var earlyEofDiag: String? = null
        synchronized(lock) {
            val p = activePlan
            if (p != null && (phase == SplicePhase.SPLICING_A || phase == SplicePhase.SPLICING_B_OVERFLOW)) {
                if (useExternalBridgeSink) {
                    val remainingMix = p.mixTotalFrames44k.toDouble() - srcPos44k
                    if (remainingMix > 4.0 && p.overshootMs == 0L) {
                        earlyEofDiag = "pairKey=${p.edgeKey.pairKey} remainingMixFrames=${remainingMix.toInt()}"
                    }
                    pendingBridgeHandoff = BridgeHandoff(p, srcPos44k)
                    lastExternalBridgeEdgeKey = p.edgeKey
                    activePlan = null
                    phase = SplicePhase.IDLE
                    awaitingNextItem = false
                    safetyExhaustedLogged = false
                    srcPos44k = 0.0
                    xfadeFramesDone = 0
                    entryXfadeFramesDone = entryXfadeTotalFrames
                    lastOutL = 0f
                    lastOutR = 0f
                    anchorFrameOffset = 0L
                    framesProcessedSinceAnchor = 0L
                    pendingAnchorPosMs = null
                } else if (phase == SplicePhase.SPLICING_A) {
                    awaitingNextItem = true
                    val remainingMix = p.mixTotalFrames44k.toDouble() - srcPos44k
                    if (remainingMix > 4.0) {
                        phase = SplicePhase.SPLICING_B_OVERFLOW
                        if (p.overshootMs == 0L) {
                            earlyEofDiag = "pairKey=${p.edgeKey.pairKey} remainingMixFrames=${remainingMix.toInt()}"
                        }
                    } else {
                        phase = SplicePhase.MICRO_XFADE_TO_B
                        xfadeFramesDone = 0
                    }
                }
            }
        }
        earlyEofDiag?.let { onDiagnostic?.invoke("singleSinkEarlyEof", it) }
    }

    override fun onFlush() {
        synchronized(lock) {
            partialFrameLen = 0
            framesProcessedSinceAnchor = 0L
            pendingAnchorPosMs?.let { pendingMs ->
                anchorFrameOffset = msToFrames(pendingMs, cachedSampleRateHz)
                pendingAnchorPosMs = null
            }
            if (awaitingNextItem) {
                // Keep SPLICING_B_OVERFLOW or MICRO_XFADE_TO_B alive seamlessly across MediaItem[0]->[1].
                awaitingNextItem = false
                anchorFrameOffset = 0L
            }
        }
    }

    override fun onReset() {
        synchronized(lock) {
            partialFrameLen = 0
            framesProcessedSinceAnchor = 0L
            anchorFrameOffset = 0L
            pendingAnchorPosMs = null
            awaitingNextItem = false
            safetyExhaustedLogged = false
            activePlan = null
            phase = SplicePhase.IDLE
            srcPos44k = 0.0
            xfadeFramesDone = 0
            entryXfadeFramesDone = entryXfadeTotalFrames
            lastOutL = 0f
            lastOutR = 0f
        }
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

    private fun readSampleFromBuffer(buf: ByteBuffer, isFloat: Boolean): Float {
        return if (isFloat) {
            buf.float
        } else {
            buf.short / 32768f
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

    private fun msToFrames(ms: Long, sampleRateHz: Int): Long =
        (ms.coerceAtLeast(0L) * sampleRateHz.toLong()) / 1000L

    companion object {
        const val SOURCE_SAMPLE_RATE = 44_100
    }
}

/**
 * In-process coordinator linking [SpofyViewModel] with [SpofyMediaSessionService]'s
 * local ExoPlayer instance so Mix splice queueing never travels over lossy Binder IPC.
 */
class MixBridgeCoordinator(val processor: MixBridgeAudioProcessor) {
    @Volatile var armedPlan: MixSplicePlan? = null
    @Volatile var activeClipOffsetMs: Long = 0L
    @Volatile var lastExternalSeekMediaId: String? = null
    @Volatile var lastExternalSeekWallMs: Long = 0L

    @Volatile var onArmRequested: ((MixSplicePlan) -> Boolean)? = null
    @Volatile var onCancelRequested: ((removeQueuedItem: Boolean) -> Unit)? = null
    @Volatile var onAutoTransitionToSplice: ((MixSplicePlan) -> Unit)? = null
    @Volatile var onSpliceStartedMain: ((MixSplicePlan) -> Unit)? = null
    @Volatile var onSpliceFinishedMain: ((MixSplicePlan) -> Unit)? = null
    @Volatile var onServiceAutoTransition: ((MixSplicePlan) -> Unit)? = null
    @Volatile var externalProgressProvider: (() -> SpliceProgressSnapshot?)? = null
    @Volatile var externalActiveCheck: (() -> Boolean)? = null
    @Volatile var onCancelBridgeSink: (() -> Unit)? = null

    fun arm(plan: MixSplicePlan): Boolean {
        val handler = onArmRequested ?: return false
        val ok = handler(plan)
        if (ok) {
            armedPlan = plan
        }
        return ok
    }

    fun cancel(removeQueuedItem: Boolean = true): Boolean {
        val hadPlan = armedPlan != null || processor.getActivePlan() != null || (externalActiveCheck?.invoke() == true)
        armedPlan = null
        processor.clearPlan()
        processor.clearPendingBridgeHandoff()
        onCancelBridgeSink?.invoke()
        onCancelRequested?.invoke(removeQueuedItem)
        return hadPlan
    }

    fun isArmedFor(edgeKey: MixEdgeKey): Boolean =
        armedPlan?.edgeKey == edgeKey || processor.getActivePlan()?.edgeKey == edgeKey

    fun isSpliceActiveOrSplicing(): Boolean =
        processor.isSplicingNow() || (externalActiveCheck?.invoke() == true)

    fun getProgressSnapshot(): SpliceProgressSnapshot? =
        processor.getProgressSnapshot() ?: externalProgressProvider?.invoke()

    companion object {
        const val SPLICE_TAG = "spofy_mix_splice_item"
    }
}
