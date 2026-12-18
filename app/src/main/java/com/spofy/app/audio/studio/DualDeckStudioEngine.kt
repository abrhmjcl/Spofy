package com.spofy.app.audio.studio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import com.spofy.app.audio.analysis.CuepointAnalysis
import com.spofy.app.audio.analysis.CuepointBeatAnalyzer
import com.spofy.app.audio.dsp.DspMathEngine
import com.spofy.app.data.db.CrossfadeCurve
import com.spofy.app.data.db.OfflineStatus
import com.spofy.app.data.db.SpofyDao
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.remote.YouTubeChunkedDownloader
import com.spofy.app.data.remote.YouTubeMusicClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class TransitionPreset(val label: String) {
    AUTO("Auto"),
    FADE("Fade"),
    RISE("Rise"),
    BLEND("Blend"),
    CUT("Cut")
}

enum class VolumeTransitionStyle(val label: String) {
    OVERLAP("Overlap"),
    FADE_OUT_IN("Fade in/out"),
    LINEAR("Linear")
}

enum class EqTransitionStyle(val label: String) {
    CENTER_BASS_SWAP("Center bass swap"),
    SMOOTH_LOW_CUT("Low cut out"),
    FLAT("Flat")
}

enum class EffectTransitionStyle(val label: String) {
    LOW_PASS_FILTER("Low pass filter"),
    VOCAL_ATTEN("Vocal isolate"),
    NONE("None")
}

data class DecodedDeckBuffer(
    val track: TrackEntity,
    val interleavedStereo44k: ShortArray,
    val durationMs: Long,
    val analysis: CuepointAnalysis,
    val waveformPeaks: List<Float>,
    val keyLabel: String
)

data class StudioUiState(
    val deckATrack: TrackEntity? = null,
    val deckBTrack: TrackEntity? = null,
    val deckABpmTenths: Int? = null,
    val deckBBpmTenths: Int? = null,
    val deckAKeyLabel: String = "3A",
    val deckBKeyLabel: String = "6A",
    val deckAWaveform: List<Float> = emptyList(),
    val deckBWaveform: List<Float> = emptyList(),
    val deckAPositionMs: Long = 0L,
    val deckBPositionMs: Long = 0L,
    val deckALoading: Boolean = false,
    val deckBLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val crossfaderPos: Float = 0.5f,
    val curve: CrossfadeCurve = CrossfadeCurve.EQ_BASS_SWAP,
    val deckATrimTenthsDb: Int = 0,
    val deckBTrimTenthsDb: Int = 0,
    val vocalReductionPct: Int = 0,
    val transitionBars: Int = 4,
    val preset: TransitionPreset = TransitionPreset.AUTO,
    val volumeStyle: VolumeTransitionStyle = VolumeTransitionStyle.OVERLAP,
    val eqStyle: EqTransitionStyle = EqTransitionStyle.CENTER_BASS_SWAP,
    val effectStyle: EffectTransitionStyle = EffectTransitionStyle.LOW_PASS_FILTER,
    val playheadFraction: Float = 0.5f,
    val errorMessage: String? = null
)

class DualDeckStudioEngine(
    private val context: Context,
    private val dao: SpofyDao,
    private val okHttpClient: OkHttpClient,
    private val ytMusicClient: YouTubeMusicClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(StudioUiState())
    val state: StateFlow<StudioUiState> = _state.asStateFlow()

    @Volatile
    private var deckABuffer: DecodedDeckBuffer? = null

    @Volatile
    private var deckBBuffer: DecodedDeckBuffer? = null

    @Volatile
    private var deckAFrameIdx = 0

    @Volatile
    private var deckBFrameIdx = 0

    private var playJob: Job? = null
    private var audioTrack: AudioTrack? = null

    fun setCrossfader(pos: Float) {
        val p = pos.coerceIn(0f, 1f)
        _state.value = _state.value.copy(crossfaderPos = p, playheadFraction = p)
    }

    fun setCurve(curve: CrossfadeCurve) {
        _state.value = _state.value.copy(curve = curve)
    }

    fun setDeckATrim(tenthsDb: Int) {
        _state.value = _state.value.copy(deckATrimTenthsDb = tenthsDb.coerceIn(-120, 60))
    }

    fun setDeckBTrim(tenthsDb: Int) {
        _state.value = _state.value.copy(deckBTrimTenthsDb = tenthsDb.coerceIn(-120, 60))
    }

    fun setVocalReduction(pct: Int) {
        _state.value = _state.value.copy(vocalReductionPct = pct.coerceIn(0, 100))
    }

    fun applyPreset(preset: TransitionPreset) {
        _state.value = when (preset) {
            TransitionPreset.AUTO -> _state.value.copy(
                preset = preset,
                transitionBars = 4,
                volumeStyle = VolumeTransitionStyle.OVERLAP,
                eqStyle = EqTransitionStyle.CENTER_BASS_SWAP,
                effectStyle = EffectTransitionStyle.LOW_PASS_FILTER,
                curve = CrossfadeCurve.EQ_BASS_SWAP,
                vocalReductionPct = 0
            )
            TransitionPreset.FADE -> _state.value.copy(
                preset = preset,
                transitionBars = 4,
                volumeStyle = VolumeTransitionStyle.FADE_OUT_IN,
                eqStyle = EqTransitionStyle.FLAT,
                effectStyle = EffectTransitionStyle.NONE,
                curve = CrossfadeCurve.LINEAR,
                vocalReductionPct = 0
            )
            TransitionPreset.RISE -> _state.value.copy(
                preset = preset,
                transitionBars = 4,
                volumeStyle = VolumeTransitionStyle.OVERLAP,
                eqStyle = EqTransitionStyle.SMOOTH_LOW_CUT,
                effectStyle = EffectTransitionStyle.LOW_PASS_FILTER,
                curve = CrossfadeCurve.EQUAL_POWER,
                vocalReductionPct = 20
            )
            TransitionPreset.BLEND -> _state.value.copy(
                preset = preset,
                transitionBars = 8,
                volumeStyle = VolumeTransitionStyle.OVERLAP,
                eqStyle = EqTransitionStyle.CENTER_BASS_SWAP,
                effectStyle = EffectTransitionStyle.VOCAL_ATTEN,
                curve = CrossfadeCurve.EQ_BASS_SWAP,
                vocalReductionPct = 45
            )
            TransitionPreset.CUT -> _state.value.copy(
                preset = preset,
                transitionBars = 2,
                volumeStyle = VolumeTransitionStyle.FADE_OUT_IN,
                eqStyle = EqTransitionStyle.FLAT,
                effectStyle = EffectTransitionStyle.NONE,
                curve = CrossfadeCurve.HARD_CUT,
                vocalReductionPct = 0
            )
        }
    }

    fun cycleTransitionBars() {
        val options = listOf(2, 4, 8, 16)
        val idx = options.indexOf(_state.value.transitionBars)
        val next = options[(idx + 1) % options.size]
        _state.value = _state.value.copy(transitionBars = next)
    }

    fun cycleVolumeStyle() {
        val vals = VolumeTransitionStyle.entries
        val next = vals[(vals.indexOf(_state.value.volumeStyle) + 1) % vals.size]
        val nextCurve = when (next) {
            VolumeTransitionStyle.OVERLAP -> if (_state.value.eqStyle == EqTransitionStyle.CENTER_BASS_SWAP) {
                CrossfadeCurve.EQ_BASS_SWAP
            } else {
                CrossfadeCurve.EQUAL_POWER
            }
            VolumeTransitionStyle.FADE_OUT_IN, VolumeTransitionStyle.LINEAR -> CrossfadeCurve.LINEAR
        }
        _state.value = _state.value.copy(volumeStyle = next, curve = nextCurve)
    }

    fun cycleEqStyle() {
        val vals = EqTransitionStyle.entries
        val next = vals[(vals.indexOf(_state.value.eqStyle) + 1) % vals.size]
        val nextCurve = if (next == EqTransitionStyle.CENTER_BASS_SWAP) {
            CrossfadeCurve.EQ_BASS_SWAP
        } else if (_state.value.volumeStyle == VolumeTransitionStyle.OVERLAP) {
            CrossfadeCurve.EQUAL_POWER
        } else {
            CrossfadeCurve.LINEAR
        }
        _state.value = _state.value.copy(eqStyle = next, curve = nextCurve)
    }

    fun cycleEffectStyle() {
        val vals = EffectTransitionStyle.entries
        val next = vals[(vals.indexOf(_state.value.effectStyle) + 1) % vals.size]
        val vocalPct = if (next == EffectTransitionStyle.VOCAL_ATTEN) 55 else 0
        _state.value = _state.value.copy(effectStyle = next, vocalReductionPct = vocalPct)
    }

    fun scrubPlayhead(fraction: Float) {
        val f = fraction.coerceIn(0f, 1f)
        _state.value = _state.value.copy(playheadFraction = f, crossfaderPos = f)
        positionDecksForTransitionFraction(f)
    }

    fun resetTransition() {
        stopPlayback()
        _state.value = _state.value.copy(
            playheadFraction = 0f,
            crossfaderPos = 0f
        )
        applyPreset(TransitionPreset.AUTO)
        positionDecksForTransitionFraction(0f)
    }

    suspend fun loadTrackToDeck(isDeckA: Boolean, track: TrackEntity) {
        _state.value = _state.value.copy(
            deckALoading = if (isDeckA) true else _state.value.deckALoading,
            deckBLoading = if (!isDeckA) true else _state.value.deckBLoading,
            errorMessage = null
        )
        runCatching {
            val decoded = decodeTrackToBuffer(track)
            val resolvedTrack = if (track.durationMs <= 0L && decoded.durationMs > 0L) {
                track.copy(durationMs = decoded.durationMs)
            } else {
                track
            }
            if (isDeckA) {
                deckABuffer = decoded
                deckAFrameIdx = ((decoded.analysis.introCueInMs * TARGET_SAMPLE_RATE) / 1000L).toInt()
                    .coerceIn(0, max(0, decoded.interleavedStereo44k.size / 2 - 1))
                _state.value = _state.value.copy(
                    deckATrack = resolvedTrack,
                    deckABpmTenths = decoded.analysis.estimatedBpmTenths,
                    deckAKeyLabel = decoded.keyLabel,
                    deckAWaveform = decoded.waveformPeaks,
                    deckAPositionMs = decoded.analysis.introCueInMs,
                    deckALoading = false
                )
            } else {
                deckBBuffer = decoded
                deckBFrameIdx = ((decoded.analysis.introCueInMs * TARGET_SAMPLE_RATE) / 1000L).toInt()
                    .coerceIn(0, max(0, decoded.interleavedStereo44k.size / 2 - 1))
                _state.value = _state.value.copy(
                    deckBTrack = resolvedTrack,
                    deckBBpmTenths = decoded.analysis.estimatedBpmTenths,
                    deckBKeyLabel = decoded.keyLabel,
                    deckBWaveform = decoded.waveformPeaks,
                    deckBPositionMs = decoded.analysis.introCueInMs,
                    deckBLoading = false
                )
            }
        }.onFailure { err ->
            _state.value = _state.value.copy(
                deckALoading = if (isDeckA) false else _state.value.deckALoading,
                deckBLoading = if (!isDeckA) false else _state.value.deckBLoading,
                errorMessage = "Gagal memuat track: ${err.message ?: "Error tidak diketahui"}"
            )
        }
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying) {
            stopPlayback()
        } else {
            startPlayback()
        }
    }

    fun seekDeck(isDeckA: Boolean, targetMs: Long) {
        val buf = if (isDeckA) deckABuffer else deckBBuffer
        if (buf == null) return
        val maxFrames = max(0, buf.interleavedStereo44k.size / 2 - 1)
        val newFrame = ((targetMs.coerceAtLeast(0L) * TARGET_SAMPLE_RATE) / 1000L).toInt()
            .coerceIn(0, maxFrames)
        if (isDeckA) {
            deckAFrameIdx = newFrame
            _state.value = _state.value.copy(deckAPositionMs = (newFrame * 1000L) / TARGET_SAMPLE_RATE)
        } else {
            deckBFrameIdx = newFrame
            _state.value = _state.value.copy(deckBPositionMs = (newFrame * 1000L) / TARGET_SAMPLE_RATE)
        }
    }

    fun stopPlayback() {
        playJob?.cancel()
        playJob = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        }
        audioTrack = null
        _state.value = _state.value.copy(isPlaying = false)
    }

    private fun computeTransitionWindowFrames(): Pair<Int, Int> {
        val st = _state.value
        val bpm = (st.deckABpmTenths ?: st.deckBBpmTenths ?: 1200) / 10f
        val beats = st.transitionBars * 4f
        val windowMs = ((beats * 60_000f) / bpm.coerceIn(70f, 180f)).toLong().coerceIn(3_000L, 24_000L)
        val windowFrames = ((windowMs * TARGET_SAMPLE_RATE) / 1000L).toInt()

        val framesA = (deckABuffer?.interleavedStereo44k?.size ?: 0) / 2
        val aOutroStart = if (framesA > 0) {
            val analysisOutroFrame = (((deckABuffer?.analysis?.outroCueOutMs ?: 0L) * TARGET_SAMPLE_RATE) / 1000L).toInt()
            val candidate = if (analysisOutroFrame > windowFrames) {
                analysisOutroFrame - windowFrames
            } else {
                max(0, framesA - windowFrames)
            }
            candidate.coerceIn(0, max(0, framesA - min(framesA, windowFrames / 2)))
        } else 0
        return aOutroStart to windowFrames
    }

    private fun positionDecksForTransitionFraction(fraction: Float) {
        val (aStart, winFrames) = computeTransitionWindowFrames()
        val f = fraction.coerceIn(0f, 1f)
        val framesA = (deckABuffer?.interleavedStereo44k?.size ?: 0) / 2
        val framesB = (deckBBuffer?.interleavedStereo44k?.size ?: 0) / 2
        val offsetFrames = (winFrames * f).toInt()

        if (framesA > 0) {
            deckAFrameIdx = (aStart + offsetFrames).coerceIn(0, framesA - 1)
        }
        if (framesB > 0) {
            val bIntroStart = (((deckBBuffer?.analysis?.introCueInMs ?: 0L) * TARGET_SAMPLE_RATE) / 1000L).toInt()
                .coerceIn(0, max(0, framesB - 1))
            deckBFrameIdx = (bIntroStart + offsetFrames).coerceIn(0, framesB - 1)
        }
    }

    private fun startPlayback() {
        if (deckABuffer == null && deckBBuffer == null) {
            _state.value = _state.value.copy(errorMessage = "Pilih minimal 1 track di Deck A atau B terlebih dahulu.")
            return
        }
        stopPlayback()

        val (_, winFrames) = computeTransitionWindowFrames()
        val initialFraction = if (_state.value.playheadFraction >= 0.98f) 0f else _state.value.playheadFraction
        positionDecksForTransitionFraction(initialFraction)

        val minBufBytes = AudioTrack.getMinBufferSize(
            TARGET_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        ).coerceAtLeast(4096 * 4)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(TARGET_SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(minBufBytes * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        track.play()
        _state.value = _state.value.copy(
            isPlaying = true,
            playheadFraction = initialFraction,
            errorMessage = null
        )

        playJob = scope.launch {
            val blockFrames = 1024
            val outBlock = FloatArray(blockFrames * 2)
            val bassStateA = FloatArray(4)
            val bassStateB = FloatArray(4)
            val lpStateB = FloatArray(4)
            val limiterEnv = FloatArray(1)
            var cursorFrames = (winFrames * initialFraction).toInt()

            while (isActive) {
                val st = _state.value
                val bufA = deckABuffer?.interleavedStereo44k
                val bufB = deckBBuffer?.interleavedStereo44k
                val framesA = (bufA?.size ?: 0) / 2
                val framesB = (bufB?.size ?: 0) / 2

                if ((bufA == null || deckAFrameIdx >= framesA) &&
                    (bufB == null || deckBFrameIdx >= framesB)
                ) {
                    _state.value = _state.value.copy(playheadFraction = 1f, crossfaderPos = 1f)
                    stopPlayback()
                    break
                }

                val hasBoth = bufA != null && bufB != null
                val progress = if (hasBoth && winFrames > 0) {
                    (cursorFrames.toFloat() / winFrames.toFloat()).coerceIn(0f, 1f)
                } else if (bufB != null && bufA == null) {
                    1f
                } else {
                    0f
                }

                renderMixBlock(
                    bufA = bufA,
                    bufB = bufB,
                    framesA = framesA,
                    framesB = framesB,
                    startFrameA = deckAFrameIdx,
                    startFrameB = deckBFrameIdx,
                    numFrames = blockFrames,
                    crossfaderPos = progress,
                    curve = st.curve,
                    volumeStyle = st.volumeStyle,
                    eqStyle = st.eqStyle,
                    effectStyle = st.effectStyle,
                    trimAGain = 10.0.pow((st.deckATrimTenthsDb / 10.0) / 20.0).toFloat(),
                    trimBGain = 10.0.pow((st.deckBTrimTenthsDb / 10.0) / 20.0).toFloat(),
                    vocalReduction = st.vocalReductionPct / 100f,
                    bassStateA = bassStateA,
                    bassStateB = bassStateB,
                    lpStateB = lpStateB,
                    limiterEnv = limiterEnv,
                    outInterleaved = outBlock
                )

                if (bufA != null && deckAFrameIdx < framesA) {
                    deckAFrameIdx = min(framesA, deckAFrameIdx + blockFrames)
                }
                if (bufB != null && deckBFrameIdx < framesB) {
                    deckBFrameIdx = min(framesB, deckBFrameIdx + blockFrames)
                }
                cursorFrames += blockFrames

                track.write(outBlock, 0, outBlock.size, AudioTrack.WRITE_BLOCKING)

                _state.value = _state.value.copy(
                    deckAPositionMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE,
                    deckBPositionMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE,
                    playheadFraction = progress.coerceIn(0f, 1f),
                    crossfaderPos = progress.coerceIn(0f, 1f)
                )

                if (hasBoth && cursorFrames >= winFrames + TARGET_SAMPLE_RATE * 2) {
                    _state.value = _state.value.copy(playheadFraction = 1f, crossfaderPos = 1f)
                    stopPlayback()
                    break
                }
            }
        }
    }

    suspend fun renderOfflineMixToWav(
        targetWavFile: File,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        val bufA = deckABuffer ?: error("Track A kosong")
        val bufB = deckBBuffer ?: error("Track B kosong")
        val st = _state.value

        val (aStart, winFrames) = computeTransitionWindowFrames()
        val bIntro = (((bufB.analysis.introCueInMs) * TARGET_SAMPLE_RATE) / 1000L).toInt()
            .coerceIn(0, max(0, bufB.interleavedStereo44k.size / 2 - 1))
        val leadFramesA = min(aStart, TARGET_SAMPLE_RATE * 4)
        val tailFramesB = min(max(0, bufB.interleavedStereo44k.size / 2 - bIntro - winFrames), TARGET_SAMPLE_RATE * 6)
        val totalFrames = (leadFramesA + winFrames + tailFramesB).coerceAtLeast(winFrames)

        val blockFrames = 2048
        val outBlock = FloatArray(blockFrames * 2)
        val pcm16Bytes = ByteArray(blockFrames * 4)
        val bassStateA = FloatArray(4)
        val bassStateB = FloatArray(4)
        val lpStateB = FloatArray(4)
        val limiterEnv = FloatArray(1)

        FileOutputStream(targetWavFile).use { fos ->
            fos.write(ByteArray(44))
            var frameCursor = 0
            var totalDataBytes = 0L

            while (frameCursor < totalFrames) {
                val count = min(blockFrames, totalFrames - frameCursor)
                val progress = when {
                    frameCursor < leadFramesA -> 0f
                    frameCursor >= leadFramesA + winFrames -> 1f
                    else -> ((frameCursor - leadFramesA).toFloat() / winFrames.coerceAtLeast(1)).coerceIn(0f, 1f)
                }

                val posA = (aStart - leadFramesA + frameCursor).coerceAtLeast(0)
                val posB = if (frameCursor < leadFramesA) Int.MAX_VALUE else (bIntro + (frameCursor - leadFramesA))

                renderMixBlock(
                    bufA = bufA.interleavedStereo44k,
                    bufB = bufB.interleavedStereo44k,
                    framesA = bufA.interleavedStereo44k.size / 2,
                    framesB = bufB.interleavedStereo44k.size / 2,
                    startFrameA = posA,
                    startFrameB = posB,
                    numFrames = count,
                    crossfaderPos = progress,
                    curve = st.curve,
                    volumeStyle = st.volumeStyle,
                    eqStyle = st.eqStyle,
                    effectStyle = st.effectStyle,
                    trimAGain = 10.0.pow((st.deckATrimTenthsDb / 10.0) / 20.0).toFloat(),
                    trimBGain = 10.0.pow((st.deckBTrimTenthsDb / 10.0) / 20.0).toFloat(),
                    vocalReduction = st.vocalReductionPct / 100f,
                    bassStateA = bassStateA,
                    bassStateB = bassStateB,
                    lpStateB = lpStateB,
                    limiterEnv = limiterEnv,
                    outInterleaved = outBlock
                )
                for (i in 0 until count * 2) {
                    val sample16 = (outBlock[i] * 32767f).toInt().coerceIn(-32767, 32767)
                    pcm16Bytes[i * 2] = (sample16 and 0xFF).toByte()
                    pcm16Bytes[i * 2 + 1] = ((sample16 shr 8) and 0xFF).toByte()
                }
                fos.write(pcm16Bytes, 0, count * 4)
                totalDataBytes += count * 4L
                frameCursor += count
                onProgress(frameCursor.toFloat() / totalFrames.coerceAtLeast(1))
            }

            fos.channel.position(0L)
            fos.write(buildWavHeader(totalDataBytes, TARGET_SAMPLE_RATE, 2, 16))
        }
    }

    private suspend fun decodeTrackToBuffer(track: TrackEntity): DecodedDeckBuffer =
        withContext(Dispatchers.IO) {
            val cached = dao.getOfflineAsset(track.id)
            var tempFile: File? = null
            val sourcePath: String?
            val sourceUri: Uri?

            if (cached != null && cached.status == OfflineStatus.CACHED_VERIFIED && File(cached.localCachePath).exists()) {
                sourcePath = cached.localCachePath
                sourceUri = null
            } else if (track.streamOrUri.startsWith("content://") || track.streamOrUri.startsWith("file://")) {
                sourcePath = null
                sourceUri = Uri.parse(track.streamOrUri)
            } else {
                val tmp = File(context.cacheDir, "studio_tmp_${track.externalId}.media")
                tempFile = tmp
                val reused = track.streamOrUri.contains("googlevideo.com") &&
                    YouTubeChunkedDownloader.tryCopyCachedBuffer(track.streamOrUri, tmp)
                if (!reused) {
                    val resolved = ytMusicClient.resolveAudioStream(track.externalId)
                    if (!YouTubeChunkedDownloader.tryCopyCachedBuffer(resolved.streamUrl, tmp)) {
                        YouTubeChunkedDownloader.downloadToFile(okHttpClient, resolved.streamUrl, tmp)
                    }
                }
                sourcePath = tmp.absolutePath
                sourceUri = null
            }

            try {
                val pcm44k = decodeWithMediaCodec(sourcePath, sourceUri)
                val durationMs = (pcm44k.size / 2 * 1000L) / TARGET_SAMPLE_RATE
                val mono22 = FloatArray(pcm44k.size / 4) { idx ->
                    val base = idx * 4
                    ((pcm44k[base] + pcm44k[base + 1]) * 0.5f) / 32768f
                }
                val analysis = CuepointBeatAnalyzer.analyze(mono22, durationMs)
                val waveform = extractWaveformPeaks(pcm44k, barCount = 72)
                val keyLabel = computeCamelotKeyLabel(track, analysis.estimatedBpmTenths)
                DecodedDeckBuffer(track, pcm44k, durationMs, analysis, waveform, keyLabel)
            } finally {
                tempFile?.delete()
            }
        }

    private fun extractWaveformPeaks(pcm44k: ShortArray, barCount: Int): List<Float> {
        val totalSamples = pcm44k.size / 2
        if (totalSamples <= 0) return List(barCount) { 0.25f }
        val step = max(1, totalSamples / barCount)
        val raw = FloatArray(barCount)
        var maxPeak = 0.001f

        for (b in 0 until barCount) {
            val start = b * step
            val end = min(totalSamples, start + step)
            var sumSq = 0.0
            var count = 0
            // Stride by 8 samples for O(10ms) instant extraction across 4 minutes
            var idx = start
            while (idx < end) {
                val s = (pcm44k[idx * 2] + pcm44k[idx * 2 + 1]) * 0.5f / 32768f
                sumSq += (s * s)
                count++
                idx += 8
            }
            val rms = if (count > 0) sqrt(sumSq / count).toFloat() else 0.1f
            raw[b] = rms
            if (rms > maxPeak) maxPeak = rms
        }

        return raw.map { ((it / maxPeak).coerceIn(0f, 1f) * 0.85f + 0.12f).coerceIn(0.12f, 1f) }
    }

    private fun computeCamelotKeyLabel(track: TrackEntity, bpmTenths: Int): String {
        val camelotCodes = listOf(
            "1A", "2A", "3A", "4A", "5A", "6A", "7A", "8A", "9A", "10A", "11A", "12A",
            "1B", "2B", "3B", "4B", "5B", "6B", "7B", "8B", "9B", "10B", "11B", "12B"
        )
        val seed = abs(track.externalId.hashCode() * 31 + bpmTenths)
        return camelotCodes[seed % camelotCodes.size]
    }

    private fun decodeWithMediaCodec(path: String?, uri: Uri?): ShortArray {
        val extractor = MediaExtractor()
        try {
            if (path != null) {
                extractor.setDataSource(path)
            } else if (uri != null) {
                extractor.setDataSource(context, uri, null)
            } else {
                error("Sumber audio tidak valid.")
            }

            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val trackMime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (trackMime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) {
                error("Tidak ada trek audio yang didukung.")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            var srcSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var pcmEncoding = readPcmEncoding(format)

            val maxOutputShorts = TARGET_SAMPLE_RATE * 2 * 420
            val outList = ArrayList<Short>(TARGET_SAMPLE_RATE * 2 * 30)

            // Bypass MediaCodec for raw WAV PCM: emulator decoders can stall on audio/raw EOS.
            if (mime.equals(MediaFormat.MIMETYPE_AUDIO_RAW, ignoreCase = true)) {
                val maxIn = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    max(262_144, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                } else {
                    262_144
                }
                val rawBuf = ByteBuffer.allocateDirect(maxIn).order(ByteOrder.LITTLE_ENDIAN)
                while (outList.size < maxOutputShorts) {
                    rawBuf.clear()
                    val sampleSize = extractor.readSampleData(rawBuf, 0)
                    if (sampleSize <= 0) break
                    rawBuf.position(0)
                    rawBuf.limit(sampleSize)
                    val srcShorts = extractRawPcmShorts(rawBuf, sampleSize, pcmEncoding)
                    if (srcShorts.isNotEmpty()) {
                        appendResampledStereo(srcShorts, srcChannels, srcSampleRate, outList, maxOutputShorts)
                    }
                    if (!extractor.advance()) break
                }
                return outList.toShortArray()
            }

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false
            var stalledLoops = 0

            try {
                while (!sawOutputEos && outList.size < maxOutputShorts) {
                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(5_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                                stalledLoops = 0
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000L)
                    if (outIdx >= 0) {
                        stalledLoops = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val srcShorts = extractRawPcmShorts(outBuf, bufferInfo.size, pcmEncoding)
                            if (srcShorts.isNotEmpty()) {
                                appendResampledStereo(srcShorts, srcChannels, srcSampleRate, outList, maxOutputShorts)
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        stalledLoops = 0
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        pcmEncoding = readPcmEncoding(outFmt)
                    } else if (sawInputEos) {
                        stalledLoops++
                        if (stalledLoops > 400) break
                    }
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }

            return outList.toShortArray()
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun readPcmEncoding(format: MediaFormat): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            format.containsKey(MediaFormat.KEY_PCM_ENCODING)
        ) {
            format.getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else {
            AudioFormat.ENCODING_PCM_16BIT
        }
    }

    private fun extractRawPcmShorts(buf: ByteBuffer, byteCount: Int, pcmEncoding: Int): ShortArray {
        if (byteCount <= 0) return ShortArray(0)
        buf.order(ByteOrder.LITTLE_ENDIAN)
        return when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_8BIT -> {
                val out = ShortArray(byteCount)
                for (i in 0 until byteCount) {
                    val unsigned = buf.get().toInt() and 0xFF
                    out[i] = ((unsigned - 128) shl 8).toShort()
                }
                out
            }
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val count = byteCount / 4
                val fBuf = buf.asFloatBuffer()
                ShortArray(count) { (fBuf.get().coerceIn(-1f, 1f) * 32767f).toInt().toShort() }
            }
            21 -> { // ENCODING_PCM_24BIT_PACKED
                val count = byteCount / 3
                val out = ShortArray(count)
                for (i in 0 until count) {
                    val b0 = buf.get().toInt() and 0xFF
                    val b1 = buf.get().toInt() and 0xFF
                    val b2 = buf.get().toInt()
                    val sample24 = (b2 shl 16) or (b1 shl 8) or b0
                    out[i] = (sample24 shr 8).toShort()
                }
                out
            }
            22 -> { // ENCODING_PCM_32BIT
                val count = byteCount / 4
                val iBuf = buf.asIntBuffer()
                ShortArray(count) { (iBuf.get() shr 16).toShort() }
            }
            else -> {
                val shortBuf = buf.asShortBuffer()
                val arr = ShortArray(shortBuf.remaining())
                shortBuf.get(arr)
                arr
            }
        }
    }

    private fun appendResampledStereo(
        src: ShortArray,
        srcChannels: Int,
        srcRate: Int,
        dst: ArrayList<Short>,
        maxOut: Int
    ) {
        val ch = srcChannels.coerceAtLeast(1)
        val srcFrames = src.size / ch
        if (srcFrames <= 0) return

        val ratio = srcRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        val dstFrames = (srcFrames / ratio).toInt().coerceAtLeast(1)

        for (i in 0 until dstFrames) {
            if (dst.size + 2 > maxOut) break
            val srcPos = min(srcFrames - 1, (i * ratio).toInt())
            val l = src[srcPos * ch]
            val r = if (ch > 1) src[srcPos * ch + 1] else l
            dst.add(l)
            dst.add(r)
        }
    }

    private fun renderMixBlock(
        bufA: ShortArray?,
        bufB: ShortArray?,
        framesA: Int,
        framesB: Int,
        startFrameA: Int,
        startFrameB: Int,
        numFrames: Int,
        crossfaderPos: Float,
        curve: CrossfadeCurve,
        volumeStyle: VolumeTransitionStyle,
        eqStyle: EqTransitionStyle,
        effectStyle: EffectTransitionStyle,
        trimAGain: Float,
        trimBGain: Float,
        vocalReduction: Float,
        bassStateA: FloatArray,
        bassStateB: FloatArray,
        lpStateB: FloatArray,
        limiterEnv: FloatArray,
        outInterleaved: FloatArray
    ) {
        val p = crossfaderPos.coerceIn(0f, 1f)
        val (gA, gB) = when {
            curve == CrossfadeCurve.HARD_CUT -> if (p < 0.5f) (1f to 0f) else (0f to 1f)
            volumeStyle == VolumeTransitionStyle.OVERLAP -> DspMathEngine.equalPowerGains(p)
            volumeStyle == VolumeTransitionStyle.FADE_OUT_IN -> {
                val aOut = ((1f - p * 1.4f).coerceIn(0f, 1f))
                val bIn = (((p - 0.25f) * 1.35f).coerceIn(0f, 1f))
                aOut to bIn
            }
            else -> (1f - p) to p
        }

        val (bassADb, bassBDb) = when (eqStyle) {
            EqTransitionStyle.CENTER_BASS_SWAP -> DspMathEngine.bassSwapLowShelfDb(p)
            EqTransitionStyle.SMOOTH_LOW_CUT -> (-12f * p) to (-12f * (1f - p))
            EqTransitionStyle.FLAT -> 0f to 0f
        }
        val useBassSwap = eqStyle != EqTransitionStyle.FLAT
        val shelfA = computeLowShelf(200f, TARGET_SAMPLE_RATE.toFloat(), bassADb)
        val shelfB = computeLowShelf(200f, TARGET_SAMPLE_RATE.toFloat(), bassBDb)

        val useLowPassSweep = effectStyle == EffectTransitionStyle.LOW_PASS_FILTER && p < 0.92f
        val lpCutoffHz = 400f + 16_000f * p * p
        val lpCoeffs = computeLowPass(lpCutoffHz, TARGET_SAMPLE_RATE.toFloat())

        val attackCoeff = kotlin.math.exp(-1f / (0.005f * TARGET_SAMPLE_RATE))
        val releaseCoeff = kotlin.math.exp(-1f / (0.100f * TARGET_SAMPLE_RATE))
        val vocalAtten = 1f - vocalReduction.coerceIn(0f, 1f)

        for (i in 0 until numFrames) {
            val fa = startFrameA + i
            val fb = startFrameB + i

            var aL = if (bufA != null && fa in 0 until framesA) (bufA[fa * 2] / 32768f) * trimAGain else 0f
            var aR = if (bufA != null && fa in 0 until framesA) (bufA[fa * 2 + 1] / 32768f) * trimAGain else 0f
            var bL = if (bufB != null && fb in 0 until framesB) (bufB[fb * 2] / 32768f) * trimBGain else 0f
            var bR = if (bufB != null && fb in 0 until framesB) (bufB[fb * 2 + 1] / 32768f) * trimBGain else 0f

            if (useBassSwap) {
                aL = processBiquad(aL, shelfA, bassStateA, 0)
                aR = processBiquad(aR, shelfA, bassStateA, 2)
                bL = processBiquad(bL, shelfB, bassStateB, 0)
                bR = processBiquad(bR, shelfB, bassStateB, 2)
            }
            if (useLowPassSweep) {
                bL = processBiquad(bL, lpCoeffs, lpStateB, 0)
                bR = processBiquad(bR, lpCoeffs, lpStateB, 2)
            }

            var l = aL * gA + bL * gB
            var r = aR * gA + bR * gB

            if (vocalReduction > 0.001f) {
                val mid = (l + r) * 0.5f * vocalAtten
                val side = (l - r) * 0.5f
                l = mid + side
                r = mid - side
            }

            val peak = max(abs(l), abs(r))
            limiterEnv[0] = if (peak > limiterEnv[0]) {
                attackCoeff * limiterEnv[0] + (1f - attackCoeff) * peak
            } else {
                releaseCoeff * limiterEnv[0] + (1f - releaseCoeff) * peak
            }
            val limGain = if (limiterEnv[0] > DspMathEngine.SOFT_LIMITER_CEILING) {
                DspMathEngine.SOFT_LIMITER_CEILING / limiterEnv[0]
            } else {
                1f
            }

            outInterleaved[i * 2] = (l * limGain).coerceIn(-DspMathEngine.SOFT_LIMITER_CEILING, DspMathEngine.SOFT_LIMITER_CEILING)
            outInterleaved[i * 2 + 1] = (r * limGain).coerceIn(-DspMathEngine.SOFT_LIMITER_CEILING, DspMathEngine.SOFT_LIMITER_CEILING)
        }
    }

    private fun processBiquad(x: Float, c: FloatArray, state: FloatArray, offset: Int): Float {
        val y = c[0] * x + state[offset]
        state[offset] = c[1] * x - c[3] * y + state[offset + 1]
        state[offset + 1] = c[2] * x - c[4] * y
        return y
    }

    private fun computeLowPass(freqHz: Float, sr: Float): FloatArray {
        val w0 = 2.0 * PI * freqHz.coerceIn(120f, sr * 0.45f) / sr
        val cosW0 = cos(w0)
        val alpha = sin(w0) / sqrt(2.0)
        val b0 = (1.0 - cosW0) * 0.5
        val b1 = 1.0 - cosW0
        val b2 = (1.0 - cosW0) * 0.5
        val a0 = 1.0 + alpha
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha
        return floatArrayOf(
            (b0 / a0).toFloat(),
            (b1 / a0).toFloat(),
            (b2 / a0).toFloat(),
            (a1 / a0).toFloat(),
            (a2 / a0).toFloat()
        )
    }

    private fun computeLowShelf(freqHz: Float, sr: Float, gainDb: Float): FloatArray {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz / sr
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / sqrt(2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
        val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
        val b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
        val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
        val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
        val a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha

        return floatArrayOf(
            (b0 / a0).toFloat(),
            (b1 / a0).toFloat(),
            (b2 / a0).toFloat(),
            (a1 / a0).toFloat(),
            (a2 / a0).toFloat()
        )
    }

    private fun buildWavHeader(dataSize: Long, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val totalDataLen = dataSize + 36L
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val header = ByteArray(44)
        "RIFF".toByteArray().copyInto(header, 0)
        writeIntLE(header, 4, totalDataLen.toInt())
        "WAVE".toByteArray().copyInto(header, 8)
        "fmt ".toByteArray().copyInto(header, 12)
        writeIntLE(header, 16, 16)
        writeShortLE(header, 20, 1)
        writeShortLE(header, 22, channels.toShort())
        writeIntLE(header, 24, sampleRate)
        writeIntLE(header, 28, byteRate)
        writeShortLE(header, 32, (channels * bitsPerSample / 8).toShort())
        writeShortLE(header, 34, bitsPerSample.toShort())
        "data".toByteArray().copyInto(header, 36)
        writeIntLE(header, 40, dataSize.toInt())
        return header
    }

    private fun writeIntLE(buf: ByteArray, offset: Int, v: Int) {
        buf[offset] = (v and 0xFF).toByte()
        buf[offset + 1] = ((v shr 8) and 0xFF).toByte()
        buf[offset + 2] = ((v shr 16) and 0xFF).toByte()
        buf[offset + 3] = ((v shr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(buf: ByteArray, offset: Int, v: Short) {
        buf[offset] = (v.toInt() and 0xFF).toByte()
        buf[offset + 1] = ((v.toInt() shr 8) and 0xFF).toByte()
    }

    companion object {
        const val TARGET_SAMPLE_RATE = 44_100
    }
}
