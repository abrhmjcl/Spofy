package com.spofy.app.audio.studio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.compose.runtime.Immutable
import com.spofy.app.audio.analysis.CuepointAnalysis
import com.spofy.app.audio.analysis.CuepointBeatAnalyzer
import com.spofy.app.audio.dsp.DspMathEngine
import com.spofy.app.core.security.SecurityGuard
import com.spofy.app.data.db.CrossfadeCurve
import com.spofy.app.data.db.OfflineStatus
import com.spofy.app.data.db.PlaylistTransitionEntity
import com.spofy.app.data.db.SpofyDao
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.remote.YouTubeChunkedDownloader
import com.spofy.app.data.remote.YouTubeMusicClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class TransitionParamTab(
    val title: String,
    val isBeta: Boolean,
    val hasCustomise: Boolean
) {
    VOLUME("Volume", isBeta = false, hasCustomise = true),
    BASS("Bass", isBeta = false, hasCustomise = true),
    EQ("EQ", isBeta = false, hasCustomise = true),
    FILTER("Filter", isBeta = false, hasCustomise = true),
    EFFECTS("Effects", isBeta = true, hasCustomise = true),
    LOOPING("Looping", isBeta = true, hasCustomise = false)
}

enum class BassSwapStyle(val label: String) {
    CENTRE_BASS_SWAP("Center bass swap"),
    START_BASS_SWAP("Start bass swap"),
    END_BASS_SWAP("End bass swap"),
    QUICK_BASS_CUT("Quick bass cut"),
    NONE("None")
}

enum class LoopTarget(val label: String) {
    OUTRO_A("Outro (Lagu 1)"),
    INTRO_B("Intro (Lagu 2)")
}

enum class MixPlaybackMode {
    AUDITION_ONCE,
    AUDITION_LOOP,
    PLAYLIST_PLAYBACK
}

internal enum class AuditionStepAction {
    CONTINUE,
    LOOP_WRAP,
    STOP_AND_RESET
}

@Immutable
data class MixEdgeKey(
    val playlistId: String,
    val outgoingItemId: String,
    val incomingItemId: String
) {
    val pairKey: String get() = "${outgoingItemId}__${incomingItemId}"
}

@Immutable
data class CachedTrackMeta(
    val durationMs: Long,
    val bpmTenths: Int,
    val keyLabel: String,
    val waveformPeaks: List<RgbWaveformBin>
)

enum class TransitionPreset(val label: String) {
    AUTO("Auto"),
    CUSTOM("Custom"),
    FADE("Fade"),
    RISE("Rise"),
    BLEND("Blend"),
    WAVE("Wave"),
    MELT("Melt"),
    SLAM("Slam"),
    DISSOLVE("Dissolve"),
    SURGE("Surge"),
    AFTERGLOW("Afterglow"),
    NO_TRANSITION("No transition")
}

enum class VolumeTransitionStyle(val label: String) {
    SMOOTH_CROSSFADE("Smooth crossfade"),
    OVERLAP("Overlap"),
    FADE_IN_FADE_OUT("Fade in fade out"),
    CUT_IN_FADE_OUT("Cut in fade out"),
    FADE_IN_CUT_OUT("Fade in cut out"),
    CENTRE_CUT("Centre cut"),
    CROSSFADE("Crossfade"),
    FADE_IN_FAST_OUT("Fade in fast out"),
    FADE_IN_1_BAR_CUT_OUT("Fade in 1 bar cut-out"),
    OVERLAP_1_BAR_CUT_OUT("Overlap 1 bar cut-out")
}

enum class EqTransitionStyle(val label: String) {
    CENTRE_BASS_SWAP("Centre bass swap"),
    END_BASS_SWAP("End bass swap"),
    START_BASS_SWAP("Start bass swap"),
    THREE_BAND_FADE("3-band fade"),
    VOCAL_MID_DUCK("Vocal/Mid duck"),
    QUICK_BASS_CUT("Quick bass cut"),
    LONG_BASS_CUT("Long bass cut"),
    BASS_FADE_OUT("Bass fade out"),
    NONE("None")
}

enum class FilterTransitionStyle(val label: String) {
    NONE("None"),
    LOW_PASS_OUT("Low-pass filter out"),
    LOW_PASS_IN("Low-pass filter in"),
    LPF_IN_LPF_OUT("Low-pass filter in low-pass filter out"),
    LPF_IN_HPF_OUT("Low-pass filter in high-pass filter out"),
    HIGH_PASS_OUT("High-pass filter out"),
    HIGH_PASS_IN("High-pass filter in"),
    HPF_IN_HPF_OUT("High-pass filter in high-pass filter out"),
    HPF_IN_LPF_OUT("High-pass filter in low-pass filter out"),
    HIGH_PASS_HALF_OUT("High-pass filter half-out"),
    NOISE_OUT_END("Noise out end")
}

enum class EffectTransitionStyle(
    val label: String,
    val beatFraction: Float,
    val isReverb: Boolean,
    val isCutEnd: Boolean
) {
    NONE("None", 0f, false, false),
    REVERB_OUT_CENTRE("Reverb out centre", 0.5f, true, false),
    REVERB_CUT_END("Reverb cut end", 0.5f, true, true),
    REVERB_OUT_END("Reverb out end", 0.5f, true, false),
    ECHO_HALF_CUT_END("Echo ½ cut end", 0.5f, false, true),
    ECHO_HALF_OUT_END("Echo ½ out end", 0.5f, false, false),
    ECHO_3_4_CUT_END("Echo ¾ cut end", 0.75f, false, true),
    ECHO_3_4_OUT_END("Echo ¾ out end", 0.75f, false, false),
    ECHO_1_CUT_END("Echo 1 cut end", 1.0f, false, true),
    ECHO_1_OUT_END("Echo 1 out end", 1.0f, false, false),
    DELAY_HALF_CUT_END("Delay ½ cut end", 0.5f, false, true),
    DELAY_3_4_CUT_END("Delay ¾ cut end", 0.75f, false, true),
    FLANGER_SWEEP("Flanger sweep", 0.5f, false, false),
    GATE_STUTTER("Gate stutter", 0.5f, false, false)
}

enum class LoopingTransitionStyle(
    val label: String,
    val beats: Int,
    val barLength: Int
) {
    NONE("None", 0, 0),
    BEAT_1("1 bar", 4, 1),
    BEAT_2("2 bar", 8, 2),
    BEAT_4("4 bar", 16, 4),
    BEAT_8("8 bar", 32, 8)
}

@Immutable
data class RgbWaveformBin(
    val low: Float,
    val mid: Float,
    val high: Float
)

@Immutable
data class TransitionConfigSnapshot(
    val preset: TransitionPreset = TransitionPreset.RISE,
    val transitionBars: Int = 8,
    val volumeStyle: VolumeTransitionStyle = VolumeTransitionStyle.OVERLAP,
    val bassStyle: BassSwapStyle = BassSwapStyle.END_BASS_SWAP,
    val eqStyle: EqTransitionStyle = EqTransitionStyle.NONE,
    val filterStyle: FilterTransitionStyle = FilterTransitionStyle.LPF_IN_HPF_OUT,
    val effectStyle: EffectTransitionStyle = EffectTransitionStyle.NONE,
    val loopingStyle: LoopingTransitionStyle = LoopingTransitionStyle.NONE,
    val loopTarget: LoopTarget = LoopTarget.OUTRO_A,
    val beatmatchingEnabled: Boolean = true,
    val customVolumeMidpoint: Float = 0.5f,
    val customVolumeFloorB: Float = 0f,
    val customEqSwapPos: Float = 0.5f,
    val customFilterIntensity: Float = 1.0f,
    val customEffectMix: Float = 0.65f,
    val deckAOffsetMs: Long = 0L,
    val deckBOffsetMs: Long = 0L,
    val allowedBars: List<Int> = listOf(2, 4, 8, 16),
    val deckAMinOffsetMs: Long = 0L,
    val deckBMaxOffsetMs: Long = 0L,
    val transitionWindowMs: Long = 8_000L,
    val filterEqConflictWarning: String? = null
)

@Immutable
data class StudioPlayheadState(
    val isPlaying: Boolean = false,
    val playheadFraction: Float = 0f,
    val deckAPositionMs: Long = 0L,
    val deckBPositionMs: Long = 0L
)

data class DecodedDeckBuffer(
    val track: TrackEntity,
    val interleavedStereo44k: ShortArray,
    val durationMs: Long,
    val analysis: CuepointAnalysis,
    val waveformPeaks: List<RgbWaveformBin>,
    val keyLabel: String
)

@Immutable
data class StudioUiState(
    val deckATrack: TrackEntity? = null,
    val deckBTrack: TrackEntity? = null,
    val deckABpmTenths: Int? = null,
    val deckBBpmTenths: Int? = null,
    val deckAKeyLabel: String = "3A",
    val deckBKeyLabel: String = "6A",
    val deckAWaveform: List<RgbWaveformBin> = emptyList(),
    val deckBWaveform: List<RgbWaveformBin> = emptyList(),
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
    val transitionBars: Int = 8,
    val preset: TransitionPreset = TransitionPreset.RISE,
    val volumeStyle: VolumeTransitionStyle = VolumeTransitionStyle.OVERLAP,
    val bassStyle: BassSwapStyle = BassSwapStyle.END_BASS_SWAP,
    val eqStyle: EqTransitionStyle = EqTransitionStyle.NONE,
    val filterStyle: FilterTransitionStyle = FilterTransitionStyle.LPF_IN_HPF_OUT,
    val effectStyle: EffectTransitionStyle = EffectTransitionStyle.NONE,
    val loopingStyle: LoopingTransitionStyle = LoopingTransitionStyle.NONE,
    val loopTarget: LoopTarget = LoopTarget.OUTRO_A,
    val beatmatchingEnabled: Boolean = true,
    val customVolumeMidpoint: Float = 0.5f,
    val customVolumeFloorB: Float = 0f,
    val customEqSwapPos: Float = 0.5f,
    val customFilterIntensity: Float = 1.0f,
    val customEffectMix: Float = 0.65f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val playheadFraction: Float = 0f,
    val deckAOffsetMs: Long = 0L,
    val deckBOffsetMs: Long = 0L,
    val allowedBars: List<Int> = listOf(2, 4, 8, 16),
    val deckAMinOffsetMs: Long = 0L,
    val deckBMaxOffsetMs: Long = 0L,
    val transitionWindowMs: Long = 8_000L,
    val filterEqConflictWarning: String? = null,
    val previewLoopEnabled: Boolean = false,
    val activeEdgeKey: MixEdgeKey? = null,
    val errorMessage: String? = null
)

enum class FilterBandMode { NONE, LOW_PASS, HIGH_PASS }

data class EvaluatedFilterPoint(
    val modeA: FilterBandMode,
    val normA: Float,
    val modeB: FilterBandMode,
    val normB: Float,
    val noiseGain: Float
)

data class EvaluatedEqPoint(
    val curveA: Float,
    val curveB: Float,
    val midHighOutA: Float = 1f,
    val midHighInB: Float = 1f,
    val highOutA: Float = 1f,
    val highInB: Float = 1f
)

data class DeckOffsetBoundsMs(
    val deckAMinOffsetMs: Long,
    val deckAMaxOffsetMs: Long,
    val deckBMinOffsetMs: Long,
    val deckBMaxOffsetMs: Long,
    val windowMs: Long
)

/**
 * Shared pure automation curve evaluator driving BOTH real-time Canvas curves and PCM Audio DSP
 * so visual envelopes and actual rendered audio remain strictly identical.
 */
object TransitionCurveMath {

    val ALL_BAR_OPTIONS: List<Int> = listOf(2, 4, 8, 16)
    val SHORT_BAR_OPTIONS: List<Int> = listOf(2, 4)

    fun staticFallbackRatioForBars(bars: Int): Float = when {
        bars <= 2 -> 0.03f
        bars <= 4 -> 0.06f
        bars <= 8 -> 0.09f
        else -> DualDeckStudioEngine.MAX_MIX_RATIO
    }

    fun computeTransitionWindowMs(
        bars: Int,
        durAMs: Long,
        durBMs: Long,
        bpmATenths: Int?,
        bpmBTenths: Int?
    ): Long {
        val safeBars = bars.coerceIn(2, 16)
        val minDurMs = when {
            durAMs > 0L && durBMs > 0L -> min(durAMs, durBMs)
            durAMs > 0L -> durAMs
            durBMs > 0L -> durBMs
            else -> 0L
        }
        val validBpmA = bpmATenths != null && bpmATenths in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
        val validBpmB = bpmBTenths != null && bpmBTenths in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
        val bpm = when {
            validBpmA -> bpmATenths!! / 10f
            validBpmB -> bpmBTenths!! / 10f
            else -> null
        }

        val maxCapMs = if (minDurMs > 0L) (minDurMs * DualDeckStudioEngine.MAX_MIX_RATIO).toLong() else 45_000L
        val rawMs = if (bpm != null) {
            (safeBars * 4f * 60_000f / bpm).toLong()
        } else if (minDurMs > 0L) {
            (minDurMs * staticFallbackRatioForBars(safeBars)).toLong()
        } else {
            (safeBars * 4f * 60_000f / 120f).toLong()
        }

        val bounded = rawMs.coerceIn(2_000L, 45_000L)
        if (minDurMs <= 0L) {
            return bounded
        }
        val floorMs = min(2_000L, maxCapMs)
        return bounded.coerceIn(floorMs, maxCapMs)
    }

    fun loopRepeatCount(loopStyle: LoopingTransitionStyle, transitionBars: Int): Int =
        if (loopStyle.barLength > 0 && loopStyle.barLength <= transitionBars) {
            transitionBars / loopStyle.barLength
        } else {
            0
        }

    fun snapOffsetToBeatGridMs(
        rawMs: Long,
        bpmTenths: Int?,
        minMs: Long,
        maxMs: Long
    ): Long {
        val clamped = rawMs.coerceIn(minMs, maxMs)
        if (bpmTenths == null || bpmTenths !in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS) {
            return clamped
        }
        val beatMs = 600_000.0 / bpmTenths.toDouble()
        val snapped = (round(clamped.toDouble() / beatMs) * beatMs).toLong()
        return snapped.coerceIn(minMs, maxMs)
    }

    fun allowedTransitionBars(
        state: StudioUiState,
        bufA: DecodedDeckBuffer? = null,
        bufB: DecodedDeckBuffer? = null
    ): List<Int> {
        val bpmATenths = state.deckABpmTenths ?: bufA?.analysis?.estimatedBpmTenths
        val bpmBTenths = state.deckBBpmTenths ?: bufB?.analysis?.estimatedBpmTenths
        val validA = bpmATenths != null && bpmATenths in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
        val validB = bpmBTenths != null && bpmBTenths in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
        if (!validA || !validB) return SHORT_BAR_OPTIONS
        val ratio = bpmATenths!!.toFloat() / bpmBTenths!!.toFloat()
        return if (ratio in DspMathEngine.MIN_AUTOMIX_TEMPO_RATIO..DspMathEngine.MAX_AUTOMIX_TEMPO_RATIO) {
            ALL_BAR_OPTIONS
        } else {
            SHORT_BAR_OPTIONS
        }
    }

    fun computeDeckOffsetBoundsMs(
        bars: Int,
        durAMs: Long,
        durBMs: Long,
        bpmATenths: Int?,
        bpmBTenths: Int?,
        maxUsableZoneAMs: Long = Long.MAX_VALUE,
        maxUsableZoneBMs: Long = Long.MAX_VALUE
    ): DeckOffsetBoundsMs {
        val windowMs = computeTransitionWindowMs(bars, durAMs, durBMs, bpmATenths, bpmBTenths)
        val rawZoneA = if (durAMs > 0L) (durAMs * DualDeckStudioEngine.MAX_MIX_RATIO).toLong() else 0L
        val rawZoneB = if (durBMs > 0L) (durBMs * DualDeckStudioEngine.MAX_MIX_RATIO).toLong() else 0L
        val maxZoneA = if (durAMs > 0L) min(rawZoneA, maxUsableZoneAMs) else 0L
        val maxZoneB = if (durBMs > 0L) min(rawZoneB, maxUsableZoneBMs) else 0L
        val deckAMin = -(maxZoneA - windowMs).coerceAtLeast(0L)
        val deckBMax = (maxZoneB - windowMs).coerceAtLeast(0L)
        return DeckOffsetBoundsMs(
            deckAMinOffsetMs = deckAMin,
            deckAMaxOffsetMs = 0L,
            deckBMinOffsetMs = 0L,
            deckBMaxOffsetMs = deckBMax,
            windowMs = windowMs
        )
    }

    fun sanitizeLoopingStyle(
        style: LoopingTransitionStyle,
        transitionBars: Int,
        loopTarget: LoopTarget,
        bpmATenths: Int?,
        bpmBTenths: Int?
    ): LoopingTransitionStyle {
        if (style == LoopingTransitionStyle.NONE) return LoopingTransitionStyle.NONE
        val targetBpm = if (loopTarget == LoopTarget.OUTRO_A) bpmATenths else bpmBTenths
        if (targetBpm == null || targetBpm !in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS) {
            return LoopingTransitionStyle.NONE
        }
        if (style.barLength <= transitionBars) return style
        return LoopingTransitionStyle.entries
            .filter { it != LoopingTransitionStyle.NONE && it.barLength <= transitionBars }
            .maxByOrNull { it.barLength }
            ?: LoopingTransitionStyle.NONE
    }

    fun computeFilterEqConflictWarning(
        eqStyle: EqTransitionStyle,
        filterStyle: FilterTransitionStyle
    ): String? = if (eqStyle == EqTransitionStyle.THREE_BAND_FADE && filterStyle != FilterTransitionStyle.NONE) {
        DualDeckStudioEngine.FILTER_EQ_CONFLICT_MESSAGE
    } else {
        null
    }

    fun encodeEqAndBass(eqStyle: EqTransitionStyle, bassStyle: BassSwapStyle): String =
        "${eqStyle.name}|${bassStyle.name}"

    fun decodeEqAndBass(raw: String): Pair<EqTransitionStyle, BassSwapStyle> {
        val parts = raw.split('|')
        val eq = EqTransitionStyle.entries.firstOrNull { it.name == parts.getOrNull(0)?.trim() }
            ?: EqTransitionStyle.CENTRE_BASS_SWAP
        val bass = parts.getOrNull(1)?.trim()?.let { token ->
            BassSwapStyle.entries.firstOrNull { it.name == token }
        } ?: when (eq) {
            EqTransitionStyle.CENTRE_BASS_SWAP -> BassSwapStyle.CENTRE_BASS_SWAP
            EqTransitionStyle.START_BASS_SWAP -> BassSwapStyle.START_BASS_SWAP
            EqTransitionStyle.END_BASS_SWAP -> BassSwapStyle.END_BASS_SWAP
            EqTransitionStyle.QUICK_BASS_CUT -> BassSwapStyle.QUICK_BASS_CUT
            else -> BassSwapStyle.NONE
        }
        return eq to bass
    }

    fun encodeLoopAndTarget(loopStyle: LoopingTransitionStyle, target: LoopTarget): String =
        "${loopStyle.name}|${target.name}"

    fun decodeLoopAndTarget(raw: String): Pair<LoopingTransitionStyle, LoopTarget> {
        val parts = raw.split('|')
        val loop = LoopingTransitionStyle.entries.firstOrNull { it.name == parts.getOrNull(0)?.trim() }
            ?: LoopingTransitionStyle.NONE
        val target = parts.getOrNull(1)?.trim()?.let { token ->
            LoopTarget.entries.firstOrNull { it.name == token }
        } ?: LoopTarget.OUTRO_A
        return loop to target
    }

    fun quantizeToDownbeat(rawPos: Float, transitionBars: Int): Float {
        val bars = transitionBars.coerceAtLeast(1)
        val safeRaw = (if (rawPos.isFinite()) rawPos else 0.5f).coerceIn(0f, 1f)
        return (round(safeRaw * bars) / bars.toFloat()).coerceIn(0f, 1f)
    }

    fun evalBassGains(
        bassStyle: BassSwapStyle,
        pRaw: Float,
        transitionBars: Int,
        customSwapPos: Float = 0.5f
    ): Pair<Float, Float> {
        val p = (if (pRaw.isFinite()) pRaw else 0f).coerceIn(0f, 1f)
        val bars = transitionBars.coerceAtLeast(2)
        return when (bassStyle) {
            BassSwapStyle.NONE -> 1f to 1f
            BassSwapStyle.CENTRE_BASS_SWAP -> {
                val safeCustom = (if (customSwapPos.isFinite()) customSwapPos else 0.5f).coerceIn(0.25f, 0.75f)
                val swapX = if (bars <= 2) {
                    0.5f
                } else {
                    quantizeToDownbeat(safeCustom, bars).coerceIn(1f / bars.toFloat(), (bars - 1f) / bars.toFloat())
                }
                if (p < swapX) 1f to 0f else 0f to 1f
            }
            BassSwapStyle.START_BASS_SWAP -> {
                val swapX = if (bars <= 2) {
                    0.04f
                } else {
                    quantizeToDownbeat(1f / bars.toFloat(), bars).coerceIn(1f / bars.toFloat(), (bars - 1f) / bars.toFloat())
                }
                if (p < swapX) 1f to 0f else 0f to 1f
            }
            BassSwapStyle.END_BASS_SWAP -> {
                val swapX = if (bars <= 2) {
                    0.96f
                } else {
                    quantizeToDownbeat((bars - 1f) / bars.toFloat(), bars).coerceIn(1f / bars.toFloat(), (bars - 1f) / bars.toFloat())
                }
                if (p < swapX) 1f to 0f else 0f to 1f
            }
            BassSwapStyle.QUICK_BASS_CUT -> {
                val blackoutFrac = min(0.5f / bars.toFloat(), 0.25f)
                val cutA = quantizeToDownbeat((bars - 1f) / bars.toFloat(), bars)
                    .coerceIn(0.5f, 1f - blackoutFrac)
                val enterB = min(1f, cutA + blackoutFrac)
                when {
                    p < cutA -> 1f to 0f
                    p < enterB -> 0f to 0f
                    else -> 0f to 1f
                }
            }
        }
    }

    fun evalVolumeGains(
        style: VolumeTransitionStyle,
        pRaw: Float,
        bars: Int,
        midpointBias: Float = 0.5f,
        customVolumeFloorB: Float = 0f
    ): Pair<Float, Float> {
        val p = (if (pRaw.isFinite()) pRaw else 0f).coerceIn(0f, 1f)
        val oneBarFrac = (1f / bars.coerceAtLeast(2).toFloat()).coerceIn(0.06f, 0.45f)
        val mid = (if (midpointBias.isFinite()) midpointBias else 0.5f).coerceIn(0.2f, 0.8f)
        val floorB = (if (customVolumeFloorB.isFinite()) customVolumeFloorB else 0f).coerceIn(0f, 0.35f)
        return when (style) {
            VolumeTransitionStyle.SMOOTH_CROSSFADE -> {
                val angle = p * (PI.toFloat() * 0.5f)
                cos(angle).coerceIn(0f, 1f) to sin(angle).coerceIn(0f, 1f)
            }
            VolumeTransitionStyle.OVERLAP -> {
                val outEndCut = if (p >= 0.96f) 1f - (p - 0.96f) / 0.04f else 1f
                outEndCut.coerceIn(0f, 1f) to 1f
            }
            VolumeTransitionStyle.FADE_IN_FADE_OUT -> {
                val gA = if (p <= mid) 1f else 1f - ((p - mid) / (1f - mid)).coerceIn(0f, 1f)
                val rawIn = if (p >= mid) 1f else (p / mid).coerceIn(0f, 1f)
                val gB = if (p >= mid) 1f else (floorB + (1f - floorB) * rawIn).coerceIn(0f, 1f)
                gA to gB
            }
            VolumeTransitionStyle.CUT_IN_FADE_OUT -> {
                val gA = if (p <= mid) 1f else 1f - ((p - mid) / (1f - mid)).coerceIn(0f, 1f)
                gA to 1f
            }
            VolumeTransitionStyle.FADE_IN_CUT_OUT -> {
                val gA = if (p >= 0.97f) 1f - (p - 0.97f) / 0.03f else 1f
                val rawIn = if (p >= mid) 1f else (p / mid).coerceIn(0f, 1f)
                val gB = if (p >= mid) 1f else (floorB + (1f - floorB) * rawIn).coerceIn(0f, 1f)
                gA to gB
            }
            VolumeTransitionStyle.CENTRE_CUT -> {
                if (p < mid) (1f to 0f) else (0f to 1f)
            }
            VolumeTransitionStyle.CROSSFADE -> {
                (1f - p) to p
            }
            VolumeTransitionStyle.FADE_IN_FAST_OUT -> {
                val dropStart = (1f - oneBarFrac * 1.15f).coerceIn(0.65f, 0.92f)
                val gA = if (p < dropStart) 1f else 1f - ((p - dropStart) / (1f - dropStart)).coerceIn(0f, 1f)
                val rawIn = if (p >= mid) 1f else (p / mid).coerceIn(0f, 1f)
                val gB = if (p >= mid) 1f else (floorB + (1f - floorB) * rawIn).coerceIn(0f, 1f)
                gA to gB
            }
            VolumeTransitionStyle.FADE_IN_1_BAR_CUT_OUT -> {
                val cutX = (1f - oneBarFrac).coerceIn(0.55f, 0.94f)
                val gA = if (p < cutX) 1f else 0f
                val rawIn = if (p >= mid) 1f else (p / mid).coerceIn(0f, 1f)
                val gB = if (p >= mid) 1f else (floorB + (1f - floorB) * rawIn).coerceIn(0f, 1f)
                gA to gB
            }
            VolumeTransitionStyle.OVERLAP_1_BAR_CUT_OUT -> {
                val cutX = (1f - oneBarFrac).coerceIn(0.55f, 0.94f)
                val gA = if (p < cutX) 1f else 0f
                gA to 1f
            }
        }
    }

    fun evalEq(
        style: EqTransitionStyle,
        pRaw: Float,
        bars: Int,
        swapBias: Float = 0.5f,
        bassStyle: BassSwapStyle = BassSwapStyle.NONE,
        filterStyle: FilterTransitionStyle = FilterTransitionStyle.NONE
    ): EvaluatedEqPoint {
        val p = (if (pRaw.isFinite()) pRaw else 0f).coerceIn(0f, 1f)
        val oneBarFrac = (1f / bars.coerceAtLeast(2).toFloat()).coerceIn(0.06f, 0.4f)
        val swapX = (if (swapBias.isFinite()) swapBias else 0.5f).coerceIn(0.25f, 0.75f)
        val base = when (style) {
            EqTransitionStyle.CENTRE_BASS_SWAP -> {
                if (p < swapX) EvaluatedEqPoint(1f, 0f) else EvaluatedEqPoint(0f, 1f)
            }
            EqTransitionStyle.END_BASS_SWAP -> {
                val cutX = 0.96f
                if (p < cutX) EvaluatedEqPoint(1f, 0f) else EvaluatedEqPoint(0f, 1f)
            }
            EqTransitionStyle.START_BASS_SWAP -> {
                val cutX = 0.04f
                if (p < cutX) EvaluatedEqPoint(1f, 0f) else EvaluatedEqPoint(0f, 1f)
            }
            EqTransitionStyle.THREE_BAND_FADE -> {
                val halfWidth = 0.12f
                val t = ((p - (swapX - halfWidth)) / (halfWidth * 2f)).coerceIn(0f, 1f)
                val bassA = (0.5f * (1f + cos(PI.toFloat() * t))).coerceIn(0f, 1f)
                val bassB = (0.5f * (1f - cos(PI.toFloat() * t))).coerceIn(0f, 1f)
                val rawMidA = (0.5f * (1f + cos(PI.toFloat() * p))).coerceIn(0f, 1f)
                val rawMidB = (0.5f * (1f - cos(PI.toFloat() * p))).coerceIn(0f, 1f)
                val rawHiA = (1f - p).coerceIn(0f, 1f)
                val rawHiB = p.coerceIn(0f, 1f)
                val soften = filterStyle != FilterTransitionStyle.NONE
                val midA = if (soften) 0.30f + 0.70f * rawMidA else rawMidA
                val midB = if (soften) 0.30f + 0.70f * rawMidB else rawMidB
                val hiA = if (soften) 0.30f + 0.70f * rawHiA else rawHiA
                val hiB = if (soften) 0.30f + 0.70f * rawHiB else rawHiB
                EvaluatedEqPoint(bassA, bassB, midA, midB, hiA, hiB)
            }
            EqTransitionStyle.VOCAL_MID_DUCK -> {
                val midT = (p / 0.5f).coerceIn(0f, 1f)
                val midA = (0.5f * (1f + cos(PI.toFloat() * midT))).coerceIn(0f, 1f)
                val midB = (0.5f * (1f - cos(PI.toFloat() * midT))).coerceIn(0f, 1f)
                val hiA = (1f - p * 0.4f).coerceIn(0f, 1f)
                val hiB = (0.6f + p * 0.4f).coerceIn(0f, 1f)
                val bassA = if (p < swapX) 1f else 0f
                val bassB = if (p < swapX) 0f else 1f
                EvaluatedEqPoint(bassA, bassB, midA, midB, hiA, hiB)
            }
            EqTransitionStyle.QUICK_BASS_CUT -> {
                val cutX = (1f - oneBarFrac * 1.1f).coerceIn(0.65f, 0.95f)
                val a = if (p < cutX) 1f else 0f
                val b = if (p < 0.96f) 0f else 1f
                EvaluatedEqPoint(a, b)
            }
            EqTransitionStyle.LONG_BASS_CUT -> {
                val a = if (p < 0.04f) 1f else 0f
                val b = if (p < 0.96f) 0f else 1f
                EvaluatedEqPoint(a, b)
            }
            EqTransitionStyle.BASS_FADE_OUT -> {
                val a = if (p < 0.15f) 1f else if (p < 0.50f) {
                    val t = (p - 0.15f) / 0.35f
                    0.5f * (1f + cos(PI.toFloat() * t))
                } else 0f
                EvaluatedEqPoint(a.coerceIn(0f, 1f), 1f)
            }
            EqTransitionStyle.NONE -> EvaluatedEqPoint(1f, 1f)
        }
        return if (bassStyle != BassSwapStyle.NONE) {
            val (bassA, bassB) = evalBassGains(bassStyle, p, bars, swapBias)
            base.copy(curveA = bassA, curveB = bassB)
        } else {
            base
        }
    }

    fun evalFilter(
        style: FilterTransitionStyle,
        pRaw: Float,
        intensity: Float = 1.0f
    ): EvaluatedFilterPoint {
        val p = (if (pRaw.isFinite()) pRaw else 0f).coerceIn(0f, 1f)
        val amt = (if (intensity.isFinite()) intensity else 1.0f).coerceIn(0.2f, 1.0f)
        val halfA = if (p <= 0.5f) 0f else ((p - 0.5f) / 0.5f) * amt
        val halfB = if (p >= 0.5f) 0f else ((0.5f - p) / 0.5f) * amt
        return when (style) {
            FilterTransitionStyle.NONE -> EvaluatedFilterPoint(FilterBandMode.NONE, 0f, FilterBandMode.NONE, 0f, 0f)
            FilterTransitionStyle.LOW_PASS_OUT -> EvaluatedFilterPoint(FilterBandMode.LOW_PASS, halfA, FilterBandMode.NONE, 0f, 0f)
            FilterTransitionStyle.LOW_PASS_IN -> EvaluatedFilterPoint(FilterBandMode.NONE, 0f, FilterBandMode.LOW_PASS, halfB, 0f)
            FilterTransitionStyle.LPF_IN_LPF_OUT -> EvaluatedFilterPoint(FilterBandMode.LOW_PASS, halfA, FilterBandMode.LOW_PASS, halfB, 0f)
            FilterTransitionStyle.LPF_IN_HPF_OUT -> EvaluatedFilterPoint(FilterBandMode.HIGH_PASS, halfA, FilterBandMode.LOW_PASS, halfB, 0f)
            FilterTransitionStyle.HIGH_PASS_OUT -> EvaluatedFilterPoint(FilterBandMode.HIGH_PASS, halfA, FilterBandMode.NONE, 0f, 0f)
            FilterTransitionStyle.HIGH_PASS_IN -> EvaluatedFilterPoint(FilterBandMode.NONE, 0f, FilterBandMode.HIGH_PASS, halfB, 0f)
            FilterTransitionStyle.HPF_IN_HPF_OUT -> EvaluatedFilterPoint(FilterBandMode.HIGH_PASS, halfA, FilterBandMode.HIGH_PASS, halfB, 0f)
            FilterTransitionStyle.HPF_IN_LPF_OUT -> EvaluatedFilterPoint(FilterBandMode.LOW_PASS, halfA, FilterBandMode.HIGH_PASS, halfB, 0f)
            FilterTransitionStyle.HIGH_PASS_HALF_OUT -> EvaluatedFilterPoint(FilterBandMode.HIGH_PASS, halfA * 0.65f, FilterBandMode.NONE, 0f, 0f)
            FilterTransitionStyle.NOISE_OUT_END -> EvaluatedFilterPoint(
                FilterBandMode.HIGH_PASS,
                halfA * 0.45f,
                FilterBandMode.NONE,
                0f,
                halfA * 0.28f
            )
        }
    }

    fun evalEffectCurveLevel(style: EffectTransitionStyle, pRaw: Float): Float {
        if (style == EffectTransitionStyle.NONE) return 0f
        val p = (if (pRaw.isFinite()) pRaw else 0f).coerceIn(0f, 1f)
        return when (style) {
            EffectTransitionStyle.REVERB_OUT_CENTRE -> (p / 0.5f).coerceIn(0f, 1f)
            EffectTransitionStyle.REVERB_CUT_END,
            EffectTransitionStyle.ECHO_HALF_CUT_END,
            EffectTransitionStyle.ECHO_3_4_CUT_END,
            EffectTransitionStyle.ECHO_1_CUT_END,
            EffectTransitionStyle.DELAY_HALF_CUT_END,
            EffectTransitionStyle.DELAY_3_4_CUT_END -> {
                if (p < 0.5f) 0f else if (p >= 0.97f) 0f else ((p - 0.5f) / 0.47f).coerceIn(0f, 1f)
            }
            EffectTransitionStyle.REVERB_OUT_END,
            EffectTransitionStyle.ECHO_HALF_OUT_END,
            EffectTransitionStyle.ECHO_3_4_OUT_END,
            EffectTransitionStyle.ECHO_1_OUT_END -> {
                if (p < 0.5f) 0f else ((p - 0.5f) / 0.5f).coerceIn(0f, 1f)
            }
            EffectTransitionStyle.FLANGER_SWEEP -> {
                if (p <= 0.85f) (p / 0.85f).coerceIn(0f, 1f) else (1f - (p - 0.85f) / 0.15f).coerceIn(0f, 1f)
            }
            EffectTransitionStyle.GATE_STUTTER -> {
                if (p < 0.4f) 0f else ((p - 0.4f) / 0.6f).coerceIn(0f, 1f)
            }
            EffectTransitionStyle.NONE -> 0f
        }
    }

    fun presetDefaults(preset: TransitionPreset, current: StudioUiState): TransitionConfigSnapshot {
        val bars = if (current.transitionBars in ALL_BAR_OPTIONS) current.transitionBars else 8
        return when (preset) {
            TransitionPreset.AUTO -> {
                val bpmA = current.deckABpmTenths
                val bpmB = current.deckBBpmTenths
                val validA = bpmA != null && bpmA in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
                val validB = bpmB != null && bpmB in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
                val ratioOk = if (validA && validB) {
                    val ratio = bpmA!!.toFloat() / bpmB!!.toFloat()
                    ratio in DspMathEngine.MIN_AUTOMIX_TEMPO_RATIO..DspMathEngine.MAX_AUTOMIX_TEMPO_RATIO
                } else {
                    false
                }
                if (!ratioOk) {
                    presetDefaults(TransitionPreset.FADE, current).copy(preset = TransitionPreset.AUTO)
                } else {
                    presetDefaults(TransitionPreset.RISE, current).copy(
                        preset = TransitionPreset.AUTO,
                        transitionBars = 8,
                        volumeStyle = VolumeTransitionStyle.SMOOTH_CROSSFADE
                    )
                }
            }
            TransitionPreset.CUSTOM -> TransitionConfigSnapshot(
                preset = TransitionPreset.CUSTOM,
                transitionBars = bars,
                volumeStyle = current.volumeStyle,
                bassStyle = current.bassStyle,
                eqStyle = current.eqStyle,
                filterStyle = current.filterStyle,
                effectStyle = current.effectStyle,
                loopingStyle = current.loopingStyle,
                loopTarget = current.loopTarget,
                beatmatchingEnabled = current.beatmatchingEnabled,
                customVolumeMidpoint = current.customVolumeMidpoint,
                customVolumeFloorB = current.customVolumeFloorB,
                customEqSwapPos = current.customEqSwapPos,
                customFilterIntensity = current.customFilterIntensity,
                customEffectMix = current.customEffectMix,
                deckAOffsetMs = current.deckAOffsetMs,
                deckBOffsetMs = current.deckBOffsetMs
            )
            TransitionPreset.FADE -> TransitionConfigSnapshot(
                preset = TransitionPreset.FADE,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.SMOOTH_CROSSFADE,
                bassStyle = BassSwapStyle.NONE,
                eqStyle = EqTransitionStyle.NONE,
                filterStyle = FilterTransitionStyle.NONE,
                effectStyle = EffectTransitionStyle.NONE,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.RISE -> TransitionConfigSnapshot(
                preset = TransitionPreset.RISE,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.OVERLAP,
                bassStyle = BassSwapStyle.END_BASS_SWAP,
                eqStyle = EqTransitionStyle.NONE,
                filterStyle = FilterTransitionStyle.LPF_IN_HPF_OUT,
                effectStyle = EffectTransitionStyle.NONE,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.BLEND -> TransitionConfigSnapshot(
                preset = TransitionPreset.BLEND,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.OVERLAP,
                bassStyle = BassSwapStyle.CENTRE_BASS_SWAP,
                eqStyle = EqTransitionStyle.THREE_BAND_FADE,
                filterStyle = FilterTransitionStyle.NONE,
                effectStyle = EffectTransitionStyle.NONE,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.WAVE -> TransitionConfigSnapshot(
                preset = TransitionPreset.WAVE,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.OVERLAP,
                bassStyle = BassSwapStyle.CENTRE_BASS_SWAP,
                eqStyle = EqTransitionStyle.NONE,
                filterStyle = FilterTransitionStyle.LPF_IN_LPF_OUT,
                effectStyle = EffectTransitionStyle.NONE,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.MELT -> TransitionConfigSnapshot(
                preset = TransitionPreset.MELT,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.FADE_IN_FADE_OUT,
                bassStyle = BassSwapStyle.CENTRE_BASS_SWAP,
                eqStyle = EqTransitionStyle.NONE,
                filterStyle = FilterTransitionStyle.HPF_IN_HPF_OUT,
                effectStyle = EffectTransitionStyle.NONE,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.SLAM -> TransitionConfigSnapshot(
                preset = TransitionPreset.SLAM,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.CENTRE_CUT,
                bassStyle = BassSwapStyle.NONE,
                eqStyle = EqTransitionStyle.NONE,
                filterStyle = FilterTransitionStyle.NONE,
                effectStyle = EffectTransitionStyle.NONE,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.DISSOLVE -> TransitionConfigSnapshot(
                preset = TransitionPreset.DISSOLVE,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.FADE_IN_CUT_OUT,
                bassStyle = BassSwapStyle.END_BASS_SWAP,
                eqStyle = EqTransitionStyle.NONE,
                filterStyle = FilterTransitionStyle.HIGH_PASS_HALF_OUT,
                effectStyle = EffectTransitionStyle.ECHO_HALF_OUT_END,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.SURGE -> TransitionConfigSnapshot(
                preset = TransitionPreset.SURGE,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.FADE_IN_CUT_OUT,
                bassStyle = BassSwapStyle.END_BASS_SWAP,
                eqStyle = EqTransitionStyle.NONE,
                filterStyle = FilterTransitionStyle.HIGH_PASS_HALF_OUT,
                effectStyle = EffectTransitionStyle.REVERB_OUT_END,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.AFTERGLOW -> TransitionConfigSnapshot(
                preset = TransitionPreset.AFTERGLOW,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.SMOOTH_CROSSFADE,
                bassStyle = BassSwapStyle.CENTRE_BASS_SWAP,
                eqStyle = EqTransitionStyle.NONE,
                filterStyle = FilterTransitionStyle.NONE,
                effectStyle = EffectTransitionStyle.REVERB_OUT_CENTRE,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.NO_TRANSITION -> TransitionConfigSnapshot(
                preset = TransitionPreset.NO_TRANSITION,
                transitionBars = 2,
                volumeStyle = VolumeTransitionStyle.CENTRE_CUT,
                bassStyle = BassSwapStyle.NONE,
                eqStyle = EqTransitionStyle.NONE,
                filterStyle = FilterTransitionStyle.NONE,
                effectStyle = EffectTransitionStyle.NONE,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = false,
                customVolumeMidpoint = 0.8f
            )
        }
    }
}

/**
 * Primitive chunked Short buffer to avoid ArrayList<Short> object boxing OOM crashes (~12x less RAM).
 */
private class PrimitiveShortBuffer(private val maxCapacityShorts: Int) {
    private val chunkSize = 65_536
    private val chunks = ArrayList<ShortArray>()
    private var tailOffset = 0
    var size: Int = 0
        private set

    fun add(sample: Short) {
        if (size >= maxCapacityShorts) return
        if (chunks.isEmpty() || tailOffset >= chunkSize) {
            chunks.add(ShortArray(chunkSize))
            tailOffset = 0
        }
        chunks[chunks.lastIndex][tailOffset++] = sample
        size++
    }

    fun toShortArray(): ShortArray {
        val result = ShortArray(size)
        var cursor = 0
        for (idx in 0 until chunks.size) {
            val block = chunks[idx]
            val count = if (idx == chunks.lastIndex) tailOffset else block.size
            block.copyInto(result, destinationOffset = cursor, startIndex = 0, endIndex = count)
            cursor += count
        }
        return result
    }
}

class DualDeckStudioEngine(
    private val context: Context,
    private val dao: SpofyDao,
    private val okHttpClient: OkHttpClient,
    private val ytMusicClient: YouTubeMusicClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val playbackLock = Any()

    private val _state = MutableStateFlow(StudioUiState())
    val state: StateFlow<StudioUiState> = _state.asStateFlow()

    private val _playheadState = MutableStateFlow(StudioPlayheadState())
    val playheadState: StateFlow<StudioPlayheadState> = _playheadState.asStateFlow()

    private var playThread: Thread? = null

    private val undoStack = ArrayDeque<TransitionConfigSnapshot>()
    private val redoStack = ArrayDeque<TransitionConfigSnapshot>()

    @Volatile
    private var deckABuffer: DecodedDeckBuffer? = null

    @Volatile
    private var deckBBuffer: DecodedDeckBuffer? = null

    @Volatile
    private var deckAFrameIdx = 0

    @Volatile
    private var deckBFrameIdx = 0

    @Volatile
    private var stopRequested = false

    private val playTokenSeq = AtomicLong(0L)
    private val restartSeq = AtomicLong(0L)
    private val pendingSeekFraction = AtomicReference<Float?>(null)
    private val pendingFxFlush = AtomicBoolean(false)
    private val pairSessionSeq = AtomicLong(0L)
    private val deckALoadSeq = AtomicLong(0L)
    private val deckBLoadSeq = AtomicLong(0L)
    private var pairLoadJob: Job? = null
    private var playJob: Job? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeTrackReleased: AtomicBoolean? = null
    private val audioManager: AudioManager? = runCatching {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }.getOrNull()
    private val audioFocusLock = Any()
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus: Boolean = false
    private var noisyReceiverRegistered: Boolean = false
    private var focusOwnerToken: Long = 0L
    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            stopRequested = true
            scope.launch { stopPlayback() }
        }
    }
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                stopRequested = true
                scope.launch { stopPlayback() }
            }
        }
    }

    private val cacheLock = Any()
    private val deckBufferCache = object : LinkedHashMap<String, DecodedDeckBuffer>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DecodedDeckBuffer>?): Boolean = size > 4
    }
    private val trackMetaCache = object : LinkedHashMap<String, CachedTrackMeta>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedTrackMeta>?): Boolean = size > 64
    }
    private val studioMediaLock = Any()
    private val activeDecodePathCounts = HashMap<String, Int>()
    private val studioMediaDir: File by lazy {
        File(context.cacheDir, "studio_media").apply { mkdirs() }
    }
    private val allowedDecodeRoots: List<File> by lazy {
        listOf(
            File(context.filesDir, "offline_cache"),
            File(context.cacheDir, "yt_stream_buf"),
            studioMediaDir
        )
    }

    private fun currentSnapshot(s: StudioUiState = _state.value) = TransitionConfigSnapshot(
        preset = s.preset,
        transitionBars = s.transitionBars,
        volumeStyle = s.volumeStyle,
        bassStyle = s.bassStyle,
        eqStyle = s.eqStyle,
        filterStyle = s.filterStyle,
        effectStyle = s.effectStyle,
        loopingStyle = s.loopingStyle,
        loopTarget = s.loopTarget,
        beatmatchingEnabled = s.beatmatchingEnabled,
        customVolumeMidpoint = s.customVolumeMidpoint,
        customVolumeFloorB = s.customVolumeFloorB,
        customEqSwapPos = s.customEqSwapPos,
        customFilterIntensity = s.customFilterIntensity,
        customEffectMix = s.customEffectMix,
        deckAOffsetMs = s.deckAOffsetMs,
        deckBOffsetMs = s.deckBOffsetMs,
        allowedBars = s.allowedBars,
        deckAMinOffsetMs = s.deckAMinOffsetMs,
        deckBMaxOffsetMs = s.deckBMaxOffsetMs,
        transitionWindowMs = s.transitionWindowMs,
        filterEqConflictWarning = s.filterEqConflictWarning
    )

    internal fun normalizeStateForBuffers(
        cur: StudioUiState,
        bufA: DecodedDeckBuffer?,
        bufB: DecodedDeckBuffer?
    ): StudioUiState {
        val allowed = TransitionCurveMath.allowedTransitionBars(cur, bufA, bufB)
        val clampedBars = if (cur.transitionBars in allowed) {
            cur.transitionBars
        } else {
            allowed.filter { it <= cur.transitionBars }.maxOrNull() ?: allowed.first()
        }
        val durAMs = max(bufA?.track?.durationMs ?: cur.deckATrack?.durationMs ?: 0L, bufA?.durationMs ?: 0L)
        val durBMs = max(bufB?.track?.durationMs ?: cur.deckBTrack?.durationMs ?: 0L, bufB?.durationMs ?: 0L)
        val maxUsableA = bufA?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
        val maxUsableB = bufB?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
        val bounds = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = clampedBars,
            durAMs = durAMs,
            durBMs = durBMs,
            bpmATenths = cur.deckABpmTenths ?: bufA?.analysis?.estimatedBpmTenths,
            bpmBTenths = cur.deckBBpmTenths ?: bufB?.analysis?.estimatedBpmTenths,
            maxUsableZoneAMs = maxUsableA,
            maxUsableZoneBMs = maxUsableB
        )
        val safeLoop = TransitionCurveMath.sanitizeLoopingStyle(
            style = cur.loopingStyle,
            transitionBars = clampedBars,
            loopTarget = cur.loopTarget,
            bpmATenths = cur.deckABpmTenths ?: bufA?.analysis?.estimatedBpmTenths,
            bpmBTenths = cur.deckBBpmTenths ?: bufB?.analysis?.estimatedBpmTenths
        )
        val conflict = TransitionCurveMath.computeFilterEqConflictWarning(cur.eqStyle, cur.filterStyle)
        val safeFloorB = (if (cur.customVolumeFloorB.isFinite()) cur.customVolumeFloorB else 0f).coerceIn(0f, 0.35f)
        return cur.copy(
            transitionBars = clampedBars,
            loopingStyle = safeLoop,
            customVolumeFloorB = safeFloorB,
            deckAOffsetMs = cur.deckAOffsetMs.coerceIn(bounds.deckAMinOffsetMs, 0L),
            deckBOffsetMs = cur.deckBOffsetMs.coerceIn(0L, bounds.deckBMaxOffsetMs),
            allowedBars = allowed,
            deckAMinOffsetMs = bounds.deckAMinOffsetMs,
            deckBMaxOffsetMs = bounds.deckBMaxOffsetMs,
            transitionWindowMs = bounds.windowMs,
            filterEqConflictWarning = conflict
        )
    }

    private fun applySnapshotWithHistory(next: TransitionConfigSnapshot, recordHistory: Boolean = true) {
        synchronized(playbackLock) {
            val cur = _state.value
            val candidateState = cur.copy(
                preset = next.preset,
                transitionBars = next.transitionBars,
                volumeStyle = next.volumeStyle,
                bassStyle = next.bassStyle,
                eqStyle = next.eqStyle,
                filterStyle = next.filterStyle,
                effectStyle = next.effectStyle,
                loopingStyle = next.loopingStyle,
                loopTarget = next.loopTarget,
                beatmatchingEnabled = next.beatmatchingEnabled,
                customVolumeMidpoint = next.customVolumeMidpoint,
                customVolumeFloorB = next.customVolumeFloorB,
                customEqSwapPos = next.customEqSwapPos,
                customFilterIntensity = next.customFilterIntensity,
                customEffectMix = next.customEffectMix,
                deckAOffsetMs = next.deckAOffsetMs,
                deckBOffsetMs = next.deckBOffsetMs
            )
            val normalizedState = normalizeStateForBuffers(candidateState, deckABuffer, deckBBuffer)
            val normalizedSnap = currentSnapshot(normalizedState)
            if (recordHistory) {
                val prev = currentSnapshot(cur)
                if (prev != normalizedSnap) {
                    undoStack.addLast(prev)
                    while (undoStack.size > MAX_UNDO_STEPS) undoStack.removeFirst()
                    redoStack.clear()
                }
            }
            val legacyCurve = when {
                normalizedState.volumeStyle == VolumeTransitionStyle.CENTRE_CUT -> CrossfadeCurve.HARD_CUT
                normalizedState.eqStyle != EqTransitionStyle.NONE || normalizedState.bassStyle != BassSwapStyle.NONE -> CrossfadeCurve.EQ_BASS_SWAP
                normalizedState.volumeStyle == VolumeTransitionStyle.CROSSFADE -> CrossfadeCurve.LINEAR
                else -> CrossfadeCurve.EQUAL_POWER
            }
            _state.value = normalizedState.copy(
                curve = legacyCurve,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun applyTransitionEntity(entity: PlaylistTransitionEntity?) {
        if (entity == null) {
            val autoSnap = TransitionCurveMath.presetDefaults(TransitionPreset.AUTO, _state.value).copy(
                deckAOffsetMs = 0L,
                deckBOffsetMs = 0L
            )
            applySnapshotWithHistory(autoSnap, recordHistory = false)
            return
        }
        val preset = TransitionPreset.entries.firstOrNull { it.name == entity.presetName }
            ?: TransitionPreset.AUTO
        val vol = VolumeTransitionStyle.entries.firstOrNull { it.name == entity.volumeStyle }
            ?: VolumeTransitionStyle.SMOOTH_CROSSFADE
        val (eq, bass) = TransitionCurveMath.decodeEqAndBass(entity.eqStyle)
        val flt = FilterTransitionStyle.entries.firstOrNull { it.name == entity.filterStyle }
            ?: FilterTransitionStyle.NONE
        val fx = EffectTransitionStyle.entries.firstOrNull { it.name == entity.effectStyle }
            ?: EffectTransitionStyle.NONE
        val (loop, target) = TransitionCurveMath.decodeLoopAndTarget(entity.loopingStyle)
        applySnapshotWithHistory(
            TransitionConfigSnapshot(
                preset = preset,
                transitionBars = entity.transitionBars.coerceIn(2, 16),
                volumeStyle = vol,
                bassStyle = bass,
                eqStyle = eq,
                filterStyle = flt,
                effectStyle = fx,
                loopingStyle = loop,
                loopTarget = target,
                beatmatchingEnabled = entity.beatmatchingEnabled,
                customVolumeMidpoint = entity.customVolumeMidpoint.coerceIn(0f, 1f),
                customVolumeFloorB = entity.customVolumeFloorB.coerceIn(0f, 0.35f),
                customEqSwapPos = entity.customEqSwapPos.coerceIn(0f, 1f),
                customFilterIntensity = entity.customFilterIntensity.coerceIn(0f, 1f),
                customEffectMix = entity.customEffectMix.coerceIn(0f, 1f),
                deckAOffsetMs = entity.deckAOffsetMs,
                deckBOffsetMs = entity.deckBOffsetMs
            ),
            recordHistory = false
        )
    }

    fun toPlaylistTransitionEntity(
        playlistId: String,
        fromTrackId: String,
        toTrackId: String,
        isCustom: Boolean = true
    ): PlaylistTransitionEntity {
        val st = _state.value
        val effectivePreset = if (isCustom && st.preset == TransitionPreset.AUTO) {
            TransitionPreset.CUSTOM
        } else {
            st.preset
        }
        return PlaylistTransitionEntity(
            id = "${playlistId}|${fromTrackId}|${toTrackId}",
            playlistId = playlistId,
            fromTrackId = fromTrackId,
            toTrackId = toTrackId,
            presetName = effectivePreset.name,
            transitionBars = st.transitionBars.coerceIn(2, 16),
            volumeStyle = st.volumeStyle.name,
            eqStyle = TransitionCurveMath.encodeEqAndBass(st.eqStyle, st.bassStyle),
            filterStyle = st.filterStyle.name,
            effectStyle = st.effectStyle.name,
            loopingStyle = TransitionCurveMath.encodeLoopAndTarget(st.loopingStyle, st.loopTarget),
            beatmatchingEnabled = st.beatmatchingEnabled,
            deckAOffsetMs = st.deckAOffsetMs,
            deckBOffsetMs = st.deckBOffsetMs,
            customVolumeMidpoint = st.customVolumeMidpoint.coerceIn(0f, 1f),
            customVolumeFloorB = st.customVolumeFloorB.coerceIn(0f, 0.35f),
            customEqSwapPos = st.customEqSwapPos.coerceIn(0f, 1f),
            customFilterIntensity = st.customFilterIntensity.coerceIn(0f, 1f),
            customEffectMix = st.customEffectMix.coerceIn(0f, 1f),
            isCustom = isCustom || effectivePreset != TransitionPreset.AUTO,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun undo() {
        synchronized(playbackLock) {
            val prev = undoStack.removeLastOrNull() ?: return
            redoStack.addLast(currentSnapshot())
            applySnapshotWithHistory(prev, recordHistory = false)
        }
    }

    fun redo() {
        synchronized(playbackLock) {
            val next = redoStack.removeLastOrNull() ?: return
            undoStack.addLast(currentSnapshot())
            applySnapshotWithHistory(next, recordHistory = false)
        }
    }

    fun setPreviewLoopEnabled(enabled: Boolean) {
        _state.update { it.copy(previewLoopEnabled = enabled) }
    }

    fun selectPreset(preset: TransitionPreset) {
        val wasPlaying = _state.value.isPlaying
        val snap = TransitionCurveMath.presetDefaults(preset, _state.value).copy(
            deckAOffsetMs = _state.value.deckAOffsetMs,
            deckBOffsetMs = _state.value.deckBOffsetMs
        )
        applySnapshotWithHistory(snap)
        if (wasPlaying) {
            // Trigger clean restart in worker: 20 ms fade-out -> flush FX -> t = 0 -> 15 ms fade-in
            restartSeq.incrementAndGet()
            _state.update { it.copy(playheadFraction = 0f, crossfaderPos = 0f) }
            _playheadState.update { it.copy(playheadFraction = 0f) }
        }
    }

    fun applyPreset(preset: TransitionPreset) {
        selectPreset(preset)
    }

    fun setTransitionBars(bars: Int) {
        if (bars !in TransitionCurveMath.ALL_BAR_OPTIONS) return
        val allowed = TransitionCurveMath.allowedTransitionBars(_state.value, deckABuffer, deckBBuffer)
        val clampedBars = if (bars in allowed) {
            bars
        } else {
            allowed.filter { it <= bars }.maxOrNull() ?: allowed.first()
        }
        applySnapshotWithHistory(currentSnapshot().copy(transitionBars = clampedBars))
        val frac = _state.value.playheadFraction
        if (_state.value.isPlaying) {
            pendingSeekFraction.set(frac)
        } else {
            positionDecksForTransitionFraction(frac)
        }
    }

    fun cycleTransitionBars() {
        val options = TransitionCurveMath.allowedTransitionBars(_state.value, deckABuffer, deckBBuffer)
        val idx = options.indexOf(_state.value.transitionBars)
        setTransitionBars(options[(idx + 1) % options.size])
    }

    fun selectVolumeStyle(style: VolumeTransitionStyle) {
        applySnapshotWithHistory(currentSnapshot().copy(preset = TransitionPreset.CUSTOM, volumeStyle = style))
    }

    fun selectBassStyle(style: BassSwapStyle) {
        applySnapshotWithHistory(currentSnapshot().copy(preset = TransitionPreset.CUSTOM, bassStyle = style))
    }

    fun selectEqStyle(style: EqTransitionStyle) {
        applySnapshotWithHistory(currentSnapshot().copy(preset = TransitionPreset.CUSTOM, eqStyle = style))
    }

    fun selectFilterStyle(style: FilterTransitionStyle) {
        applySnapshotWithHistory(currentSnapshot().copy(preset = TransitionPreset.CUSTOM, filterStyle = style))
    }

    fun selectEffectStyle(style: EffectTransitionStyle) {
        applySnapshotWithHistory(currentSnapshot().copy(preset = TransitionPreset.CUSTOM, effectStyle = style))
        if (style == EffectTransitionStyle.NONE) {
            pendingFxFlush.set(true)
        }
    }

    fun selectLoopingStyle(style: LoopingTransitionStyle) {
        applySnapshotWithHistory(currentSnapshot().copy(preset = TransitionPreset.CUSTOM, loopingStyle = style))
    }

    fun selectLoopTarget(target: LoopTarget) {
        applySnapshotWithHistory(currentSnapshot().copy(preset = TransitionPreset.CUSTOM, loopTarget = target))
    }

    fun setBeatmatchingEnabled(enabled: Boolean) {
        applySnapshotWithHistory(currentSnapshot().copy(beatmatchingEnabled = enabled))
    }

    fun setCustomVolumeMidpoint(midpoint: Float) {
        val safe = (if (midpoint.isFinite()) midpoint else 0.5f).coerceIn(0.2f, 0.8f)
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customVolumeMidpoint = safe
            )
        )
    }

    fun setCustomVolumeFloorB(floor: Float) {
        val safe = (if (floor.isFinite()) floor else 0f).coerceIn(0f, 0.35f)
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customVolumeFloorB = safe
            )
        )
    }

    fun setCustomEqSwapPos(pos: Float) {
        val safe = (if (pos.isFinite()) pos else 0.5f).coerceIn(0.25f, 0.75f)
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customEqSwapPos = safe
            )
        )
    }

    fun setCustomFilterIntensity(intensity: Float) {
        val safe = (if (intensity.isFinite()) intensity else 1f).coerceIn(0.2f, 1.0f)
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customFilterIntensity = safe
            )
        )
    }

    fun setCustomEffectMix(mix: Float) {
        val safe = (if (mix.isFinite()) mix else 0.65f).coerceIn(0.15f, 1.0f)
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customEffectMix = safe
            )
        )
    }

    fun scrubPlayhead(fraction: Float) {
        val f = (if (fraction.isFinite()) fraction else 0f).coerceIn(0f, 1f)
        _state.update { it.copy(playheadFraction = f, crossfaderPos = f) }
        _playheadState.update { it.copy(playheadFraction = f) }
        if (_state.value.isPlaying) {
            pendingSeekFraction.set(f)
        } else {
            positionDecksForTransitionFraction(f)
        }
    }

    fun beginWaveformDrag(): Boolean {
        val wasPlaying = _state.value.isPlaying
        if (wasPlaying) {
            stopPlayback()
        }
        return wasPlaying
    }

    fun commitWaveformDrag(
        isDeckA: Boolean,
        targetOffsetMs: Long,
        resumeIfWasPlaying: Boolean
    ) {
        runCatching {
            Log.d("SpofyMixAudit", "onDragEnd isDeckA=$isDeckA targetMs=$targetOffsetMs resume=$resumeIfWasPlaying")
        }
        val st = _state.value
        val durAMs = max(deckABuffer?.track?.durationMs ?: st.deckATrack?.durationMs ?: 0L, deckABuffer?.durationMs ?: 0L)
        val durBMs = max(deckBBuffer?.track?.durationMs ?: st.deckBTrack?.durationMs ?: 0L, deckBBuffer?.durationMs ?: 0L)
        val maxUsableA = deckABuffer?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
        val maxUsableB = deckBBuffer?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
        val bounds = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = st.transitionBars,
            durAMs = durAMs,
            durBMs = durBMs,
            bpmATenths = st.deckABpmTenths ?: deckABuffer?.analysis?.estimatedBpmTenths,
            bpmBTenths = st.deckBBpmTenths ?: deckBBuffer?.analysis?.estimatedBpmTenths,
            maxUsableZoneAMs = maxUsableA,
            maxUsableZoneBMs = maxUsableB
        )
        val minBound = if (isDeckA) bounds.deckAMinOffsetMs else 0L
        val maxBound = if (isDeckA) 0L else bounds.deckBMaxOffsetMs
        val targetBpmTenths = if (isDeckA) {
            st.deckABpmTenths ?: deckABuffer?.analysis?.estimatedBpmTenths
        } else {
            st.deckBBpmTenths ?: deckBBuffer?.analysis?.estimatedBpmTenths
        }
        val snappedOffset = TransitionCurveMath.snapOffsetToBeatGridMs(
            rawMs = targetOffsetMs,
            bpmTenths = targetBpmTenths,
            minMs = minBound,
            maxMs = maxBound
        )
        val snap = currentSnapshot(st)
        val updated = if (isDeckA) {
            snap.copy(deckAOffsetMs = snappedOffset)
        } else {
            snap.copy(deckBOffsetMs = snappedOffset)
        }
        applySnapshotWithHistory(updated)
        pendingSeekFraction.set(0f)
        _state.update { it.copy(playheadFraction = 0f, crossfaderPos = 0f) }
        _playheadState.update { it.copy(playheadFraction = 0f) }
        positionDecksForTransitionFraction(0f)
        if (resumeIfWasPlaying) {
            startPlayback()
        }
    }

    fun shiftDeckOffset(isDeckA: Boolean, deltaMs: Long) {
        val st = _state.value
        val durAMs = max(deckABuffer?.track?.durationMs ?: st.deckATrack?.durationMs ?: 0L, deckABuffer?.durationMs ?: 0L)
        val durBMs = max(deckBBuffer?.track?.durationMs ?: st.deckBTrack?.durationMs ?: 0L, deckBBuffer?.durationMs ?: 0L)
        val maxUsableA = deckABuffer?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
        val maxUsableB = deckBBuffer?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
        val bounds = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = st.transitionBars,
            durAMs = durAMs,
            durBMs = durBMs,
            bpmATenths = st.deckABpmTenths,
            bpmBTenths = st.deckBBpmTenths,
            maxUsableZoneAMs = maxUsableA,
            maxUsableZoneBMs = maxUsableB
        )
        val snap = currentSnapshot(st)
        val updated = if (isDeckA) {
            snap.copy(deckAOffsetMs = (st.deckAOffsetMs + deltaMs).coerceIn(bounds.deckAMinOffsetMs, 0L))
        } else {
            snap.copy(deckBOffsetMs = (st.deckBOffsetMs + deltaMs).coerceIn(0L, bounds.deckBMaxOffsetMs))
        }
        applySnapshotWithHistory(updated)
        val frac = _state.value.playheadFraction
        if (_state.value.isPlaying) {
            pendingSeekFraction.set(frac)
        } else {
            positionDecksForTransitionFraction(frac)
        }
    }

    fun resetDeckOffsets() {
        val st = _state.value
        applySnapshotWithHistory(currentSnapshot(st).copy(deckAOffsetMs = 0L, deckBOffsetMs = 0L))
        val frac = _state.value.playheadFraction
        if (_state.value.isPlaying) {
            pendingSeekFraction.set(frac)
        } else {
            positionDecksForTransitionFraction(frac)
        }
    }

    fun resetTransition() {
        stopPlayback()
        synchronized(playbackLock) {
            undoStack.clear()
            redoStack.clear()
            pendingSeekFraction.set(null)
        }
        val def = TransitionCurveMath.presetDefaults(TransitionPreset.RISE, _state.value.copy(transitionBars = 8))
            .copy(deckAOffsetMs = 0L, deckBOffsetMs = 0L)
        applySnapshotWithHistory(def, recordHistory = false)
        _state.update { it.copy(playheadFraction = 0f, crossfaderPos = 0f, errorMessage = null) }
        _playheadState.update { it.copy(isPlaying = false, playheadFraction = 0f) }
        positionDecksForTransitionFraction(0f)
    }

    private fun cacheDecodedBuffer(trackId: String, buf: DecodedDeckBuffer) {
        val meta = CachedTrackMeta(
            durationMs = buf.durationMs,
            bpmTenths = buf.analysis.estimatedBpmTenths,
            keyLabel = buf.keyLabel,
            waveformPeaks = buf.waveformPeaks
        )
        synchronized(cacheLock) {
            deckBufferCache[trackId] = buf
            trackMetaCache[trackId] = meta
        }
    }

    private fun resolveTrackWithDecoded(track: TrackEntity, decoded: DecodedDeckBuffer): TrackEntity =
        if (track.durationMs <= 0L && decoded.durationMs > 0L) {
            track.copy(
                durationMs = decoded.durationMs,
                bpmTenths = decoded.analysis.estimatedBpmTenths,
                camelotKey = decoded.keyLabel
            )
        } else {
            track.copy(
                bpmTenths = decoded.analysis.estimatedBpmTenths,
                camelotKey = decoded.keyLabel
            )
        }

    fun openEdgePair(
        scope: CoroutineScope,
        edgeKey: MixEdgeKey,
        fromTrack: TrackEntity,
        toTrack: TrackEntity,
        savedEntity: PlaylistTransitionEntity?,
        region: String = "ID"
    ) {
        runCatching {
            Log.d("SpofyMixAudit", "onPairChange pairKey=${edgeKey.pairKey} from=${fromTrack.id} to=${toTrack.id}")
        }
        val sessionSeq = pairSessionSeq.incrementAndGet()
        val reqSeqA = deckALoadSeq.incrementAndGet()
        val reqSeqB = deckBLoadSeq.incrementAndGet()
        val prevJob: Job?
        synchronized(playbackLock) {
            prevJob = pairLoadJob
            pairLoadJob = null
            pendingSeekFraction.set(null)
        }
        prevJob?.cancel()
        stopPlayback()

        val cachedBufA: DecodedDeckBuffer?
        val cachedBufB: DecodedDeckBuffer?
        val cachedMetaA: CachedTrackMeta?
        val cachedMetaB: CachedTrackMeta?
        synchronized(cacheLock) {
            cachedBufA = deckBufferCache[fromTrack.id]
            cachedBufB = deckBufferCache[toTrack.id]
            cachedMetaA = trackMetaCache[fromTrack.id]
            cachedMetaB = trackMetaCache[toTrack.id]
        }

        val resolvedTrackA = when {
            cachedBufA != null -> resolveTrackWithDecoded(fromTrack, cachedBufA)
            cachedMetaA != null -> fromTrack.copy(
                durationMs = if (fromTrack.durationMs > 0L) fromTrack.durationMs else cachedMetaA.durationMs,
                bpmTenths = cachedMetaA.bpmTenths,
                camelotKey = cachedMetaA.keyLabel
            )
            else -> fromTrack
        }
        val resolvedTrackB = when {
            cachedBufB != null -> resolveTrackWithDecoded(toTrack, cachedBufB)
            cachedMetaB != null -> toTrack.copy(
                durationMs = if (toTrack.durationMs > 0L) toTrack.durationMs else cachedMetaB.durationMs,
                bpmTenths = cachedMetaB.bpmTenths,
                camelotKey = cachedMetaB.keyLabel
            )
            else -> toTrack
        }

        val posAMs: Long
        val posBMs: Long
        synchronized(playbackLock) {
            undoStack.clear()
            redoStack.clear()
            deckABuffer = cachedBufA
            deckBBuffer = cachedBufB
            val cur = _state.value
            _state.value = normalizeStateForBuffers(
                cur.copy(
                    activeEdgeKey = edgeKey,
                    deckATrack = resolvedTrackA,
                    deckBTrack = resolvedTrackB,
                    deckABpmTenths = cachedBufA?.analysis?.estimatedBpmTenths ?: cachedMetaA?.bpmTenths ?: fromTrack.bpmTenths,
                    deckBBpmTenths = cachedBufB?.analysis?.estimatedBpmTenths ?: cachedMetaB?.bpmTenths ?: toTrack.bpmTenths,
                    deckAKeyLabel = cachedBufA?.keyLabel ?: cachedMetaA?.keyLabel ?: fromTrack.camelotKey ?: cur.deckAKeyLabel,
                    deckBKeyLabel = cachedBufB?.keyLabel ?: cachedMetaB?.keyLabel ?: toTrack.camelotKey ?: cur.deckBKeyLabel,
                    deckAWaveform = cachedBufA?.waveformPeaks ?: cachedMetaA?.waveformPeaks ?: emptyList(),
                    deckBWaveform = cachedBufB?.waveformPeaks ?: cachedMetaB?.waveformPeaks ?: emptyList(),
                    deckALoading = cachedBufA == null,
                    deckBLoading = cachedBufB == null,
                    isPlaying = false,
                    playheadFraction = 0f,
                    crossfaderPos = 0f,
                    errorMessage = null
                ),
                cachedBufA,
                cachedBufB
            )
            applyTransitionEntity(savedEntity)
            positionDecksForTransitionFraction(0f)
            posAMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE
            posBMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE
            _state.value = _state.value.copy(deckAPositionMs = posAMs, deckBPositionMs = posBMs)
        }
        _playheadState.value = StudioPlayheadState(
            isPlaying = false,
            playheadFraction = 0f,
            deckAPositionMs = posAMs,
            deckBPositionMs = posBMs
        )

        if (cachedBufA != null && cachedBufB != null) {
            return
        }

        val job = scope.launch {
            if (cachedBufA == null) {
                try {
                    val freshA = decodeTrackToBuffer(
                        isDeckA = true,
                        track = fromTrack,
                        shouldCancel = { pairSessionSeq.get() != sessionSeq || deckALoadSeq.get() != reqSeqA },
                        region = region
                    )
                    if (pairSessionSeq.get() != sessionSeq || deckALoadSeq.get() != reqSeqA) return@launch
                    cacheDecodedBuffer(fromTrack.id, freshA)
                    val finalTrackA = resolveTrackWithDecoded(fromTrack, freshA)
                    try {
                        dao.updateTrackBpmAndKey(fromTrack.id, freshA.analysis.estimatedBpmTenths, freshA.keyLabel)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                    }
                    if (pairSessionSeq.get() != sessionSeq || deckALoadSeq.get() != reqSeqA) return@launch
                    synchronized(playbackLock) {
                        if (pairSessionSeq.get() != sessionSeq || deckALoadSeq.get() != reqSeqA) return@launch
                        val cur = _state.value
                        if (cur.activeEdgeKey == edgeKey) {
                            deckABuffer = freshA
                            _state.value = normalizeStateForBuffers(
                                cur.copy(
                                    deckATrack = finalTrackA,
                                    deckABpmTenths = freshA.analysis.estimatedBpmTenths,
                                    deckAKeyLabel = freshA.keyLabel,
                                    deckAWaveform = freshA.waveformPeaks,
                                    deckALoading = false,
                                    errorMessage = null
                                ),
                                freshA,
                                deckBBuffer
                            )
                            positionDecksForTransitionFraction(_state.value.playheadFraction)
                            _state.value = _state.value.copy(
                                deckAPositionMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE,
                                deckBPositionMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE
                            )
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (err: Throwable) {
                    if (pairSessionSeq.get() != sessionSeq || deckALoadSeq.get() != reqSeqA) return@launch
                    _state.update { cur ->
                        if (cur.activeEdgeKey != edgeKey) cur else cur.copy(
                            deckALoading = false,
                            errorMessage = "Gagal memuat Deck A: ${err.message ?: "Error tidak diketahui"}"
                        )
                    }
                }
            }
            if (cachedBufB == null) {
                try {
                    val freshB = decodeTrackToBuffer(
                        isDeckA = false,
                        track = toTrack,
                        shouldCancel = { pairSessionSeq.get() != sessionSeq || deckBLoadSeq.get() != reqSeqB },
                        region = region
                    )
                    if (pairSessionSeq.get() != sessionSeq || deckBLoadSeq.get() != reqSeqB) return@launch
                    cacheDecodedBuffer(toTrack.id, freshB)
                    val finalTrackB = resolveTrackWithDecoded(toTrack, freshB)
                    try {
                        dao.updateTrackBpmAndKey(toTrack.id, freshB.analysis.estimatedBpmTenths, freshB.keyLabel)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                    }
                    if (pairSessionSeq.get() != sessionSeq || deckBLoadSeq.get() != reqSeqB) return@launch
                    synchronized(playbackLock) {
                        if (pairSessionSeq.get() != sessionSeq || deckBLoadSeq.get() != reqSeqB) return@launch
                        val cur = _state.value
                        if (cur.activeEdgeKey == edgeKey) {
                            deckBBuffer = freshB
                            _state.value = normalizeStateForBuffers(
                                cur.copy(
                                    deckBTrack = finalTrackB,
                                    deckBBpmTenths = freshB.analysis.estimatedBpmTenths,
                                    deckBKeyLabel = freshB.keyLabel,
                                    deckBWaveform = freshB.waveformPeaks,
                                    deckBLoading = false,
                                    errorMessage = null
                                ),
                                deckABuffer,
                                freshB
                            )
                            positionDecksForTransitionFraction(_state.value.playheadFraction)
                            _state.value = _state.value.copy(
                                deckAPositionMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE,
                                deckBPositionMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE
                            )
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (err: Throwable) {
                    if (pairSessionSeq.get() != sessionSeq || deckBLoadSeq.get() != reqSeqB) return@launch
                    _state.update { cur ->
                        if (cur.activeEdgeKey != edgeKey) cur else cur.copy(
                            deckBLoading = false,
                            errorMessage = "Gagal memuat Deck B: ${err.message ?: "Error tidak diketahui"}"
                        )
                    }
                }
            }
        }
        synchronized(playbackLock) {
            if (pairSessionSeq.get() == sessionSeq) {
                pairLoadJob = job
            } else {
                job.cancel()
            }
        }
    }

    suspend fun loadTrackToDeck(isDeckA: Boolean, track: TrackEntity, region: String = "ID") {
        val prevPairJob: Job?
        synchronized(playbackLock) {
            pairSessionSeq.incrementAndGet()
            prevPairJob = pairLoadJob
            pairLoadJob = null
        }
        prevPairJob?.cancel()
        val reqSeq = if (isDeckA) deckALoadSeq.incrementAndGet() else deckBLoadSeq.incrementAndGet()
        val cachedDecoded = synchronized(cacheLock) { deckBufferCache[track.id] }
        _state.update { cur ->
            cur.copy(
                deckALoading = if (isDeckA) cachedDecoded == null else cur.deckALoading,
                deckBLoading = if (!isDeckA) cachedDecoded == null else cur.deckBLoading,
                errorMessage = null
            )
        }

        try {
            val decoded = cachedDecoded ?: decodeTrackToBuffer(
                isDeckA = isDeckA,
                track = track,
                shouldCancel = { (if (isDeckA) deckALoadSeq else deckBLoadSeq).get() != reqSeq },
                region = region
            ).also { fresh ->
                cacheDecodedBuffer(track.id, fresh)
            }
            val latestSeq = if (isDeckA) deckALoadSeq.get() else deckBLoadSeq.get()
            if (latestSeq != reqSeq) return

            val resolvedTrack = resolveTrackWithDecoded(track, decoded)
            // Persist real analyzed BPM + Camelot key for Mixed Playlist badges
            try {
                dao.updateTrackBpmAndKey(track.id, decoded.analysis.estimatedBpmTenths, decoded.keyLabel)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Non-fatal metadata persistence error
            }
            synchronized(playbackLock) {
                val curSeq = if (isDeckA) deckALoadSeq.get() else deckBLoadSeq.get()
                if (curSeq != reqSeq) return
                val cur = _state.value
                if (isDeckA) {
                    deckABuffer = decoded
                    _state.value = normalizeStateForBuffers(
                        cur.copy(
                            deckATrack = resolvedTrack,
                            deckABpmTenths = decoded.analysis.estimatedBpmTenths,
                            deckAKeyLabel = decoded.keyLabel,
                            deckAWaveform = decoded.waveformPeaks,
                            deckALoading = false,
                            errorMessage = null
                        ),
                        decoded,
                        deckBBuffer
                    )
                } else {
                    deckBBuffer = decoded
                    _state.value = normalizeStateForBuffers(
                        cur.copy(
                            deckBTrack = resolvedTrack,
                            deckBBpmTenths = decoded.analysis.estimatedBpmTenths,
                            deckBKeyLabel = decoded.keyLabel,
                            deckBWaveform = decoded.waveformPeaks,
                            deckBLoading = false,
                            errorMessage = null
                        ),
                        deckABuffer,
                        decoded
                    )
                }
                positionDecksForTransitionFraction(_state.value.playheadFraction)
                _state.value = _state.value.copy(
                    deckAPositionMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE,
                    deckBPositionMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            val latestSeq = if (isDeckA) deckALoadSeq.get() else deckBLoadSeq.get()
            if (latestSeq != reqSeq) return
            _state.update { cur ->
                cur.copy(
                    deckALoading = if (isDeckA) false else cur.deckALoading,
                    deckBLoading = if (!isDeckA) false else cur.deckBLoading,
                    errorMessage = "Gagal memuat track: ${err.message ?: "Error tidak diketahui"}"
                )
            }
        }
    }

    fun disposePreview(reason: String = "unmount") {
        runCatching { Log.d("SpofyMixAudit", "onEditorUnmount reason=$reason") }
        pairSessionSeq.incrementAndGet()
        deckALoadSeq.incrementAndGet()
        deckBLoadSeq.incrementAndGet()
        val jobToCancel: Job?
        synchronized(playbackLock) {
            jobToCancel = pairLoadJob
            pairLoadJob = null
            pendingSeekFraction.set(null)
            pendingFxFlush.set(false)
        }
        jobToCancel?.cancel()
        stopPlayback()
        positionDecksForTransitionFraction(0f)
        _state.update { it.copy(isPlaying = false, playheadFraction = 0f, crossfaderPos = 0f) }
        _playheadState.update { it.copy(isPlaying = false, playheadFraction = 0f) }
    }

    internal fun currentRestartSeqForTest(): Long = restartSeq.get()

    internal fun setPlayingStateForTest(playing: Boolean) {
        _state.update { it.copy(isPlaying = playing) }
    }

    internal fun seedDeckCacheForTest(trackId: String, buffer: DecodedDeckBuffer) {
        cacheDecodedBuffer(trackId, buffer)
    }

    internal fun cachedBufferKeysForTest(): Set<String> = synchronized(cacheLock) {
        deckBufferCache.keys.toSet()
    }

    internal fun cachedMetaKeysForTest(): Set<String> = synchronized(cacheLock) {
        trackMetaCache.keys.toSet()
    }

    internal fun hasActivePairLoadJobForTest(): Boolean = synchronized(playbackLock) {
        pairLoadJob?.isActive == true
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying) {
            stopPlayback()
        } else {
            startPlayback()
        }
    }

    private fun releaseAudioTrackSafely(track: AudioTrack, releasedFlag: AtomicBoolean) {
        if (releasedFlag.compareAndSet(false, true)) {
            synchronized(track) {
                runCatching {
                    if (track.state == AudioTrack.STATE_INITIALIZED) {
                        track.pause()
                        track.flush()
                    }
                    track.release()
                }
            }
        }
    }

    private fun acquireAudioFocusAndNoisyReceiver(ownerToken: Long): Boolean = synchronized(audioFocusLock) {
        val am = audioManager
        if (am != null) {
            val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
                .also { audioFocusRequest = it }
            val result = runCatching { am.requestAudioFocus(req) }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
            if (result != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                return@synchronized false
            }
            hasAudioFocus = true
            focusOwnerToken = ownerToken
        }
        if (!noisyReceiverRegistered) {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            val registered = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    context.registerReceiver(noisyReceiver, filter)
                }
            }.isSuccess
            if (registered) {
                noisyReceiverRegistered = true
            }
        }
        true
    }

    private fun releaseAudioFocusAndNoisyReceiver(ownerToken: Long? = null) = synchronized(audioFocusLock) {
        if (ownerToken != null && ownerToken != focusOwnerToken) return@synchronized
        if (noisyReceiverRegistered) {
            noisyReceiverRegistered = false
            runCatching { context.unregisterReceiver(noisyReceiver) }
        }
        if (hasAudioFocus) {
            hasAudioFocus = false
            audioFocusRequest?.let { req ->
                runCatching { audioManager?.abandonAudioFocusRequest(req) }
            }
        }
    }

    fun stopPlayback() {
        val threadToJoin: Thread?
        val trackToUnblock: AudioTrack?
        val releasedFlagToUse: AtomicBoolean?
        synchronized(playbackLock) {
            stopRequested = true
            playJob?.cancel()
            playJob = null
            threadToJoin = playThread
            playThread = null
            trackToUnblock = activeAudioTrack
            releasedFlagToUse = activeTrackReleased
        }
        // Unblock AudioTrack.WRITE_BLOCKING immediately before joining worker thread
        if (trackToUnblock != null) {
            synchronized(trackToUnblock) {
                runCatching {
                    if (trackToUnblock.state == AudioTrack.STATE_INITIALIZED) {
                        trackToUnblock.pause()
                        trackToUnblock.flush()
                    }
                }
            }
        }
        runCatching { threadToJoin?.interrupt() }
        if (threadToJoin != null && Thread.currentThread() !== threadToJoin) {
            runCatching { threadToJoin.join(350L) }
        }
        val trackToRelease: AudioTrack?
        val releaseFlag: AtomicBoolean?
        synchronized(playbackLock) {
            if (threadToJoin == null || !threadToJoin.isAlive) {
                trackToRelease = activeAudioTrack
                releaseFlag = activeTrackReleased
                activeAudioTrack = null
                activeTrackReleased = null
            } else {
                trackToRelease = null
                releaseFlag = null
            }
        }
        if (trackToRelease != null && releaseFlag != null) {
            releaseAudioTrackSafely(trackToRelease, releaseFlag)
        }
        releaseAudioFocusAndNoisyReceiver()
        _state.update { it.copy(isPlaying = false) }
        _playheadState.update { it.copy(isPlaying = false) }
    }

    internal fun computeTransitionWindowFrames(
        st: StudioUiState,
        bufA: DecodedDeckBuffer?,
        bufB: DecodedDeckBuffer?
    ): Pair<Int, Int> {
        val durAMs = max(bufA?.track?.durationMs ?: st.deckATrack?.durationMs ?: 0L, bufA?.durationMs ?: 0L)
        val durBMs = max(bufB?.track?.durationMs ?: st.deckBTrack?.durationMs ?: 0L, bufB?.durationMs ?: 0L)
        val maxUsableA = bufA?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
        val maxUsableB = bufB?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
        val bounds = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = st.transitionBars,
            durAMs = durAMs,
            durBMs = durBMs,
            bpmATenths = st.deckABpmTenths ?: bufA?.analysis?.estimatedBpmTenths,
            bpmBTenths = st.deckBBpmTenths ?: bufB?.analysis?.estimatedBpmTenths,
            maxUsableZoneAMs = maxUsableA,
            maxUsableZoneBMs = maxUsableB
        )
        val windowFrames = ((bounds.windowMs * TARGET_SAMPLE_RATE) / 1000L).toInt().coerceAtLeast(1)

        val framesA = (bufA?.interleavedStereo44k?.size ?: 0) / 2
        val aOutroStart = if (framesA > 0) {
            val safeWinA = min(framesA, windowFrames)
            val clampedOffsetMs = st.deckAOffsetMs.coerceIn(bounds.deckAMinOffsetMs, 0L)
            val slipFramesA = ((clampedOffsetMs * TARGET_SAMPLE_RATE) / 1000L).toInt()
            // Default window ends at durA (100% end); sliding left pulls more of Deck A's last 15% into the box.
            val baseStart = max(0, framesA - safeWinA)
            (baseStart + slipFramesA).coerceIn(0, max(0, framesA - safeWinA))
        } else 0
        return aOutroStart to windowFrames
    }

    internal fun computeDeckBIntroStartFrame(
        st: StudioUiState,
        bufA: DecodedDeckBuffer?,
        bufB: DecodedDeckBuffer?
    ): Int {
        val framesB = (bufB?.interleavedStereo44k?.size ?: 0) / 2
        if (framesB <= 0) return 0
        val durAMs = max(bufA?.track?.durationMs ?: st.deckATrack?.durationMs ?: 0L, bufA?.durationMs ?: 0L)
        val durBMs = max(bufB?.track?.durationMs ?: st.deckBTrack?.durationMs ?: 0L, bufB?.durationMs ?: 0L)
        val maxUsableA = bufA?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
        val maxUsableB = bufB?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
        val bounds = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = st.transitionBars,
            durAMs = durAMs,
            durBMs = durBMs,
            bpmATenths = st.deckABpmTenths ?: bufA?.analysis?.estimatedBpmTenths,
            bpmBTenths = st.deckBBpmTenths ?: bufB?.analysis?.estimatedBpmTenths,
            maxUsableZoneAMs = maxUsableA,
            maxUsableZoneBMs = maxUsableB
        )
        // Default window starts at 0ms (00:00); sliding right moves deeper into Deck B's first 15%.
        val clampedOffsetMs = st.deckBOffsetMs.coerceIn(0L, bounds.deckBMaxOffsetMs)
        return ((clampedOffsetMs * TARGET_SAMPLE_RATE) / 1000L).toInt().coerceIn(0, max(0, framesB - 1))
    }

    internal fun computeDeckBTempoRatio(
        st: StudioUiState,
        bufA: DecodedDeckBuffer? = null,
        bufB: DecodedDeckBuffer? = null
    ): Float {
        if (!st.beatmatchingEnabled) return 1.0f
        val bpmA = (st.deckABpmTenths ?: bufA?.analysis?.estimatedBpmTenths)?.toFloat() ?: return 1.0f
        val bpmB = (st.deckBBpmTenths ?: bufB?.analysis?.estimatedBpmTenths)?.toFloat() ?: return 1.0f
        if (bpmA <= 0f || bpmB <= 0f) return 1.0f
        val ratio = bpmA / bpmB
        return if (ratio in DspMathEngine.MIN_AUTOMIX_TEMPO_RATIO..DspMathEngine.MAX_AUTOMIX_TEMPO_RATIO) {
            ratio
        } else {
            1.0f
        }
    }

    internal fun computeLoopSpanFrames(
        st: StudioUiState,
        bufA: DecodedDeckBuffer?,
        bufB: DecodedDeckBuffer?
    ): Int {
        val bpmATenths = st.deckABpmTenths ?: bufA?.analysis?.estimatedBpmTenths
        val bpmBTenths = st.deckBBpmTenths ?: bufB?.analysis?.estimatedBpmTenths
        val effectiveLoop = TransitionCurveMath.sanitizeLoopingStyle(
            style = st.loopingStyle,
            transitionBars = st.transitionBars,
            loopTarget = st.loopTarget,
            bpmATenths = bpmATenths,
            bpmBTenths = bpmBTenths
        )
        if (effectiveLoop == LoopingTransitionStyle.NONE) return 0
        val targetBpmTenths = if (st.loopTarget == LoopTarget.OUTRO_A) bpmATenths else bpmBTenths
        if (targetBpmTenths == null || targetBpmTenths !in MIN_VALID_BPM_TENTHS..MAX_VALID_BPM_TENTHS) return 0
        val bpm = targetBpmTenths / 10f
        val rawFrames = ((effectiveLoop.barLength * 4f * 60f / bpm) * TARGET_SAMPLE_RATE).toInt()
        val targetBuf = if (st.loopTarget == LoopTarget.OUTRO_A) bufA else bufB
        val targetTrack = if (st.loopTarget == LoopTarget.OUTRO_A) st.deckATrack else st.deckBTrack
        val targetDurMs = max(targetBuf?.track?.durationMs ?: targetTrack?.durationMs ?: 0L, targetBuf?.durationMs ?: 0L)
        val targetBufFrames = (targetBuf?.interleavedStereo44k?.size ?: 0) / 2
        val maxZoneFrames = if (targetDurMs > 0L) {
            ((targetDurMs * MAX_MIX_RATIO * TARGET_SAMPLE_RATE) / 1000.0).toInt()
        } else {
            rawFrames
        }
        val capFrames = if (targetBufFrames > 0) min(maxZoneFrames, targetBufFrames) else maxZoneFrames
        val clamped = rawFrames.coerceAtMost(capFrames)
        return if (clamped >= LOOP_CROSSFADE_MIN_SAMPLES * 2) clamped else 0
    }

    internal fun computeFxTailFrames(
        st: StudioUiState,
        bufA: DecodedDeckBuffer? = null,
        bufB: DecodedDeckBuffer? = null
    ): Int {
        val fx = st.effectStyle
        if (fx == EffectTransitionStyle.NONE ||
            fx.isCutEnd ||
            fx == EffectTransitionStyle.FLANGER_SWEEP ||
            fx == EffectTransitionStyle.GATE_STUTTER
        ) {
            return 0
        }
        val bars = if (fx.isReverb) 2 else 1
        val rawBpmTenths = st.deckABpmTenths ?: bufA?.analysis?.estimatedBpmTenths
            ?: st.deckBBpmTenths ?: bufB?.analysis?.estimatedBpmTenths
        val bpm = if (rawBpmTenths != null && rawBpmTenths in MIN_VALID_BPM_TENTHS..MAX_VALID_BPM_TENTHS) {
            rawBpmTenths / 10f
        } else {
            120f
        }
        val frames = ((bars * 4f * 60f / bpm) * TARGET_SAMPLE_RATE).toInt()
        return frames.coerceIn(TARGET_SAMPLE_RATE / 2, TARGET_SAMPLE_RATE * 6)
    }

    private fun positionDecksForTransitionFraction(fraction: Float) {
        val st = _state.value
        val bufA = deckABuffer
        val bufB = deckBBuffer
        val (aStart, winFrames) = computeTransitionWindowFrames(st, bufA, bufB)
        val f = fraction.coerceIn(0f, 1f)
        val framesA = (bufA?.interleavedStereo44k?.size ?: 0) / 2
        val framesB = (bufB?.interleavedStereo44k?.size ?: 0) / 2
        val offsetFrames = (winFrames * f).toInt()

        if (framesA > 0) {
            deckAFrameIdx = (aStart + offsetFrames).coerceIn(0, framesA - 1)
        }
        if (framesB > 0) {
            val bIntroStart = computeDeckBIntroStartFrame(st, bufA, bufB)
            val tempoB = computeDeckBTempoRatio(st, bufA, bufB)
            deckBFrameIdx = (bIntroStart + (offsetFrames * tempoB).roundToInt()).coerceIn(0, framesB - 1)
        }
    }

    private fun startPlayback() {
        if (deckABuffer == null && deckBBuffer == null) {
            _state.value = _state.value.copy(errorMessage = "Pilih minimal 1 track di Deck A atau B terlebih dahulu.")
            return
        }
        stopPlayback()
        val myToken = playTokenSeq.incrementAndGet()
        if (!acquireAudioFocusAndNoisyReceiver(myToken)) {
            _state.value = _state.value.copy(
                isPlaying = false,
                errorMessage = "Tidak dapat memutar preview saat audio lain sedang aktif."
            )
            return
        }

        val startState = _state.value
        val (_, initialWinFrames) = computeTransitionWindowFrames(startState, deckABuffer, deckBBuffer)
        val initialFraction = if (startState.playheadFraction >= 0.98f) 0f else startState.playheadFraction
        positionDecksForTransitionFraction(initialFraction)

        val minBufBytes = AudioTrack.getMinBufferSize(
            TARGET_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        ).coerceAtLeast(4096 * 4)

        val track = runCatching {
            AudioTrack.Builder()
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
        }.getOrNull()

        if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track?.release() }
            releaseAudioFocusAndNoisyReceiver(myToken)
            _state.value = _state.value.copy(
                isPlaying = false,
                errorMessage = "Audio output tidak dapat diinisialisasi. Coba tutup sheet lalu putar ulang."
            )
            return
        }

        val trackReleased = AtomicBoolean(false)
        val startPlayOk = runCatching {
            synchronized(playbackLock) {
                stopRequested = false
                activeAudioTrack = track
                activeTrackReleased = trackReleased
                track.play()
            }
        }.isSuccess

        if (!startPlayOk) {
            releaseAudioTrackSafely(track, trackReleased)
            synchronized(playbackLock) {
                if (activeAudioTrack === track) {
                    activeAudioTrack = null
                    activeTrackReleased = null
                }
            }
            releaseAudioFocusAndNoisyReceiver(myToken)
            _state.value = _state.value.copy(isPlaying = false, errorMessage = "Gagal memulai AudioTrack.")
            return
        }

        _state.value = _state.value.copy(
            isPlaying = true,
            playheadFraction = initialFraction,
            errorMessage = null
        )
        _playheadState.value = _playheadState.value.copy(
            isPlaying = true,
            playheadFraction = initialFraction
        )

        val worker = Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
            val blockFrames = 1024
            val outBlock = FloatArray(blockFrames * 2)
            val dspState = TransitionDspKernel.TransitionDspState(TARGET_SAMPLE_RATE)
            val endFadeOnceFrames = (TARGET_SAMPLE_RATE * 0.030f).toInt()
            val wrapFadeLoopFrames = (TARGET_SAMPLE_RATE * 0.040f).toInt()
            val presetFadeOutFrames = (TARGET_SAMPLE_RATE * 0.020f).toInt()
            val presetFadeInFrames = (TARGET_SAMPLE_RATE * 0.015f).toInt()
            var cursorFrames = (initialWinFrames * initialFraction).toInt()
            var lastRestartSeen = restartSeq.get()
            var fadeInRemaining = presetFadeInFrames
            var lastEmitNs = 0L

            try {
                while (!Thread.currentThread().isInterrupted && !stopRequested && playTokenSeq.get() == myToken) {
                    val st = _state.value
                    val decA = deckABuffer
                    val decB = deckBBuffer
                    val bufA = decA?.interleavedStereo44k
                    val bufB = decB?.interleavedStereo44k
                    val framesA = (bufA?.size ?: 0) / 2
                    val framesB = (bufB?.size ?: 0) / 2

                    val (aWinStart, winFrames) = computeTransitionWindowFrames(st, decA, decB)
                    val bIntroStart = computeDeckBIntroStartFrame(st, decA, decB)
                    val fxTailFrames = if (bufA != null && bufB != null) computeFxTailFrames(st, decA, decB) else 0
                    val hasBoth = bufA != null && bufB != null
                    val wrapFrames = winFrames + max(fxTailFrames, TARGET_SAMPLE_RATE * 2)

                    val seenSeq = restartSeq.get()
                    if (seenSeq != lastRestartSeen) {
                        lastRestartSeen = seenSeq
                        pendingSeekFraction.set(null)
                        // 20 ms micro-fade-out before flushing FX and restarting from t = 0
                        val fadeFrames = min(blockFrames, presetFadeOutFrames)
                        val prevProgress = if (winFrames > 0) (cursorFrames.toFloat() / winFrames.toFloat()).coerceIn(0f, 1f) else 0f
                        val prevTempoB = computeDeckBTempoRatio(st, decA, decB)
                        TransitionDspKernel.renderMixBlock(
                            bufA = bufA,
                            bufB = bufB,
                            framesA = framesA,
                            framesB = framesB,
                            startFrameA = deckAFrameIdx,
                            startFrameB = deckBFrameIdx,
                            tempoRatioB = prevTempoB,
                            numFrames = fadeFrames,
                            progress = prevProgress,
                            st = st,
                            dsp = dspState,
                            outInterleaved = outBlock,
                            inFxTail = hasBoth && fxTailFrames > 0 && cursorFrames >= winFrames && cursorFrames < winFrames + fxTailFrames,
                            fxTailGain = 1f
                        )
                        val fadeDenom = max(1, fadeFrames - 1).toFloat()
                        for (i in 0 until fadeFrames) {
                            val g = (0.5f * (1f + cos(PI.toFloat() * (i.toFloat() / fadeDenom)))).coerceIn(0f, 1f)
                            outBlock[i * 2] *= g
                            outBlock[i * 2 + 1] *= g
                        }
                        if (!stopRequested && !Thread.currentThread().isInterrupted) {
                            runCatching {
                                track.write(outBlock, 0, fadeFrames * 2, AudioTrack.WRITE_BLOCKING)
                            }
                        }
                        dspState.resetCrossfadeWrap()
                        cursorFrames = 0
                        positionDecksForTransitionFraction(0f)
                        fadeInRemaining = presetFadeInFrames
                        lastEmitNs = 0L
                        _playheadState.value = _playheadState.value.copy(
                            playheadFraction = 0f,
                            deckAPositionMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE,
                            deckBPositionMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE
                        )
                        continue
                    }

                    val seekFrac = pendingSeekFraction.getAndSet(null)
                    if (seekFrac != null) {
                        val safeF = seekFrac.coerceIn(0f, 1f)
                        cursorFrames = (winFrames * safeF).roundToInt().coerceIn(0, winFrames)
                        positionDecksForTransitionFraction(safeF)
                        dspState.resetCrossfadeWrap()
                        fadeInRemaining = presetFadeInFrames
                        lastEmitNs = 0L
                    }

                    if (pendingFxFlush.getAndSet(false)) {
                        dspState.flushFxTailBuffers()
                    }

                    val inFxTail = hasBoth && fxTailFrames > 0 && cursorFrames >= winFrames && cursorFrames < winFrames + fxTailFrames
                    val preLoopSpan = if (cursorFrames < winFrames) computeLoopSpanFrames(st, decA, decB) else 0
                    val preLoopSpanA = if (st.loopTarget == LoopTarget.OUTRO_A && preLoopSpan > 0 && framesA > aWinStart) {
                        min(preLoopSpan, framesA - aWinStart)
                    } else 0
                    val preLoopSpanB = if (st.loopTarget == LoopTarget.INTRO_B && preLoopSpan > 0 && framesB > bIntroStart) {
                        min(preLoopSpan, framesB - bIntroStart)
                    } else 0
                    val aExhausted = bufA == null || (preLoopSpanA <= 0 && deckAFrameIdx >= framesA)
                    val bExhausted = bufB == null || (preLoopSpanB <= 0 && deckBFrameIdx >= framesB)

                    if (!inFxTail && aExhausted && bExhausted) {
                        dspState.resetCrossfadeWrap()
                        positionDecksForTransitionFraction(0f)
                        _playheadState.value = _playheadState.value.copy(isPlaying = false, playheadFraction = 0f)
                        _state.value = _state.value.copy(isPlaying = false, playheadFraction = 0f, crossfaderPos = 0f)
                        break
                    }

                    val renderFrames = if (hasBoth) {
                        min(blockFrames, (wrapFrames - cursorFrames).coerceAtLeast(1))
                    } else {
                        blockFrames
                    }

                    val progress = when {
                        hasBoth && winFrames > 0 -> (cursorFrames.toFloat() / winFrames.toFloat()).coerceIn(0f, 1f)
                        bufB != null && bufA == null -> 1f
                        else -> (cursorFrames.toFloat() / winFrames.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    }

                    val loopSpanA = preLoopSpanA
                    val loopSpanB = preLoopSpanB
                    val tempoB = computeDeckBTempoRatio(st, decA, decB)
                    val fxTailGain = if (!inFxTail || fxTailFrames <= 0) {
                        if (fxTailFrames > 0 && hasBoth && cursorFrames >= winFrames + fxTailFrames) 0f else 1f
                    } else {
                        val tailPos = (cursorFrames - winFrames).toFloat() / fxTailFrames.toFloat()
                        if (tailPos < 0.8f) 1f else (0.5f * (1f + cos(PI.toFloat() * ((tailPos - 0.8f) / 0.2f)))).coerceIn(0f, 1f)
                    }

                    TransitionDspKernel.renderMixBlock(
                        bufA = bufA,
                        bufB = bufB,
                        framesA = framesA,
                        framesB = framesB,
                        startFrameA = deckAFrameIdx,
                        startFrameB = deckBFrameIdx,
                        tempoRatioB = tempoB,
                        numFrames = renderFrames,
                        progress = progress,
                        st = st,
                        dsp = dspState,
                        outInterleaved = outBlock,
                        loopStartFrameA = if (loopSpanA > 0) aWinStart else -1,
                        loopSpanFramesA = loopSpanA,
                        loopStartFrameB = if (loopSpanB > 0) bIntroStart else -1,
                        loopSpanFramesB = loopSpanB,
                        inFxTail = inFxTail,
                        fxTailGain = fxTailGain
                    )

                    val tailFadeFrames = if (st.previewLoopEnabled) wrapFadeLoopFrames else endFadeOnceFrames
                    val applyFadeIn = fadeInRemaining > 0
                    val applyFadeOut = hasBoth && (cursorFrames + renderFrames >= wrapFrames - tailFadeFrames)
                    if (applyFadeIn || applyFadeOut) {
                        for (i in 0 until renderFrames) {
                            val g = computeEdgeFadeGain(
                                sampleOffsetInBlock = i,
                                cursorFrames = cursorFrames,
                                wrapFrames = wrapFrames,
                                tailFadeFrames = if (hasBoth) tailFadeFrames else 0,
                                fadeInRemainingFrames = fadeInRemaining,
                                fadeInTotalFrames = presetFadeInFrames
                            )
                            outBlock[i * 2] *= g
                            outBlock[i * 2 + 1] *= g
                        }
                    }
                    if (fadeInRemaining > 0) {
                        fadeInRemaining = (fadeInRemaining - renderFrames).coerceAtLeast(0)
                    }

                    if (bufA != null && !inFxTail && (loopSpanA > 0 || deckAFrameIdx < framesA)) {
                        deckAFrameIdx = if (loopSpanA > 0) deckAFrameIdx + renderFrames else min(framesA, deckAFrameIdx + renderFrames)
                    }
                    if (bufB != null && (loopSpanB > 0 || deckBFrameIdx < framesB)) {
                        val advB = (renderFrames * tempoB).roundToInt().coerceAtLeast(1)
                        deckBFrameIdx = if (loopSpanB > 0) deckBFrameIdx + advB else min(framesB, deckBFrameIdx + advB)
                    }
                    cursorFrames += renderFrames

                    if (stopRequested || Thread.currentThread().isInterrupted) break
                    val written = runCatching {
                        track.write(outBlock, 0, renderFrames * 2, AudioTrack.WRITE_BLOCKING)
                    }.getOrElse { -1 }
                    if (written < 0 || stopRequested || Thread.currentThread().isInterrupted) break

                    // Throttle playhead StateFlow to ~30 Hz without touching root StudioUiState
                    val nowNs = System.nanoTime()
                    if (nowNs - lastEmitNs >= 33_000_000L) {
                        lastEmitNs = nowNs
                        val effectiveFrameA = if (loopSpanA > 0) {
                            aWinStart + ((deckAFrameIdx - aWinStart).coerceAtLeast(0) % loopSpanA)
                        } else {
                            deckAFrameIdx
                        }
                        val effectiveFrameB = if (loopSpanB > 0) {
                            bIntroStart + ((deckBFrameIdx - bIntroStart).coerceAtLeast(0) % loopSpanB)
                        } else {
                            deckBFrameIdx
                        }
                        _playheadState.value = StudioPlayheadState(
                            isPlaying = true,
                            playheadFraction = progress.coerceIn(0f, 1f),
                            deckAPositionMs = (effectiveFrameA * 1000L) / TARGET_SAMPLE_RATE,
                            deckBPositionMs = (effectiveFrameB * 1000L) / TARGET_SAMPLE_RATE
                        )
                    }

                    if (hasBoth) {
                        when (computeAuditionEndBehavior(st.previewLoopEnabled, cursorFrames, wrapFrames)) {
                            AuditionStepAction.CONTINUE -> Unit
                            AuditionStepAction.LOOP_WRAP -> {
                                cursorFrames = 0
                                positionDecksForTransitionFraction(0f)
                                dspState.resetCrossfadeWrap()
                                fadeInRemaining = presetFadeInFrames
                                _playheadState.value = _playheadState.value.copy(playheadFraction = 0f)
                                continue
                            }
                            AuditionStepAction.STOP_AND_RESET -> {
                                dspState.resetCrossfadeWrap()
                                positionDecksForTransitionFraction(0f)
                                _playheadState.value = _playheadState.value.copy(
                                    isPlaying = false,
                                    playheadFraction = 0f,
                                    deckAPositionMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE,
                                    deckBPositionMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE
                                )
                                _state.value = _state.value.copy(
                                    isPlaying = false,
                                    playheadFraction = 0f,
                                    crossfaderPos = 0f
                                )
                                break
                            }
                        }
                    }
                }
            } finally {
                val isCurrentOwner: Boolean
                synchronized(playbackLock) {
                    if (activeAudioTrack === track) {
                        activeAudioTrack = null
                        activeTrackReleased = null
                    }
                    isCurrentOwner = playTokenSeq.get() == myToken
                    if (isCurrentOwner) {
                        playThread = null
                        _state.value = _state.value.copy(isPlaying = false)
                        _playheadState.value = _playheadState.value.copy(isPlaying = false)
                    }
                }
                releaseAudioTrackSafely(track, trackReleased)
                releaseAudioFocusAndNoisyReceiver(myToken)
            }
        }, "spofy-studio-audio").apply { isDaemon = true }
        synchronized(playbackLock) {
            playThread = worker
        }
        worker.start()
    }

    fun estimateExportDurationMs(
        leadSeconds: Int = DEFAULT_EXPORT_LEAD_SECONDS,
        tailSeconds: Int = DEFAULT_EXPORT_TAIL_SECONDS
    ): Long {
        val snap = captureRenderSnapshot() ?: return 0L
        return estimateExportDurationMs(snap, leadSeconds, tailSeconds)
    }

    fun estimateExportDurationMs(
        snapshot: OfflineRenderSnapshot,
        leadSeconds: Int = DEFAULT_EXPORT_LEAD_SECONDS,
        tailSeconds: Int = DEFAULT_EXPORT_TAIL_SECONDS
    ): Long {
        val spec = computeExportRenderSpec(snapshot, leadSeconds, tailSeconds)
        return (spec.totalFrames.toLong() * 1000L) / TARGET_SAMPLE_RATE
    }

    private data class ExportRenderSpec(
        val aStart: Int,
        val winFrames: Int,
        val bIntro: Int,
        val leadFramesA: Int,
        val tailFramesB: Int,
        val fxTailFrames: Int,
        val totalFrames: Int,
        val tempoB: Float
    )

    private fun computeExportRenderSpec(
        snapshot: OfflineRenderSnapshot,
        leadSeconds: Int,
        tailSeconds: Int
    ): ExportRenderSpec {
        val st = snapshot.uiState
        val bufA = snapshot.bufA
        val bufB = snapshot.bufB
        val (aStart, winFrames) = computeTransitionWindowFrames(st, bufA, bufB)
        val framesB = bufB.interleavedStereo44k.size / 2
        val bIntro = computeDeckBIntroStartFrame(st, bufA, bufB)
        val safeLeadSec = leadSeconds.coerceIn(0, MAX_EXPORT_LEAD_SECONDS)
        val safeTailSec = tailSeconds.coerceIn(0, MAX_EXPORT_TAIL_SECONDS)
        val leadFramesA = min(aStart, TARGET_SAMPLE_RATE * safeLeadSec)
        val tempoB = computeDeckBTempoRatio(st, bufA, bufB)
        val consumedFramesB = (winFrames * tempoB).roundToInt()
        val fxTailFrames = computeFxTailFrames(st, bufA, bufB)
        val rawTailFramesB = min(max(0, framesB - bIntro - consumedFramesB), TARGET_SAMPLE_RATE * safeTailSec)
        val tailFramesB = max(rawTailFramesB, fxTailFrames)
        val totalFrames = (leadFramesA + winFrames + tailFramesB).coerceAtLeast(winFrames)
        return ExportRenderSpec(aStart, winFrames, bIntro, leadFramesA, tailFramesB, fxTailFrames, totalFrames, tempoB)
    }

    data class OfflineRenderSnapshot(
        val bufA: DecodedDeckBuffer,
        val bufB: DecodedDeckBuffer,
        val uiState: StudioUiState
    )

    fun captureRenderSnapshot(): OfflineRenderSnapshot? = synchronized(playbackLock) {
        val a = deckABuffer ?: return null
        val b = deckBBuffer ?: return null
        OfflineRenderSnapshot(a, b, _state.value)
    }

    suspend fun decodeTrackForWorker(
        isDeckA: Boolean,
        track: TrackEntity,
        shouldCancel: () -> Boolean = { false },
        region: String = "ID"
    ): DecodedDeckBuffer = decodeTrackToBuffer(isDeckA, track, shouldCancel, region)

    suspend fun renderOfflineMixToWav(
        targetWavFile: File,
        leadSeconds: Int = DEFAULT_EXPORT_LEAD_SECONDS,
        tailSeconds: Int = DEFAULT_EXPORT_TAIL_SECONDS,
        snapshot: OfflineRenderSnapshot? = null,
        isCancelled: () -> Boolean = { false },
        onProgress: suspend (Float) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val renderSnap = snapshot ?: captureRenderSnapshot() ?: error("Track A/B kosong")
        val bufA = renderSnap.bufA
        val bufB = renderSnap.bufB
        val st = renderSnap.uiState

        val spec = computeExportRenderSpec(renderSnap, leadSeconds, tailSeconds)
        val aStart = spec.aStart
        val winFrames = spec.winFrames
        val bIntro = spec.bIntro
        val leadFramesA = spec.leadFramesA
        val fxTailFrames = spec.fxTailFrames
        val totalFrames = spec.totalFrames
        val tempoB = spec.tempoB
        val loopSpan = computeLoopSpanFrames(st, bufA, bufB)
        val framesA = bufA.interleavedStereo44k.size / 2
        val framesB = bufB.interleavedStereo44k.size / 2
        val loopSpanA = if (st.loopTarget == LoopTarget.OUTRO_A && loopSpan > 0 && framesA > aStart) {
            min(loopSpan, framesA - aStart)
        } else 0
        val loopSpanB = if (st.loopTarget == LoopTarget.INTRO_B && loopSpan > 0 && framesB > bIntro) {
            min(loopSpan, framesB - bIntro)
        } else 0

        val blockFrames = 2048
        val outBlock = FloatArray(blockFrames * 2)
        val pcm16Bytes = ByteArray(blockFrames * 4)
        val dsp = TransitionDspKernel.TransitionDspState(TARGET_SAMPLE_RATE)

        FileOutputStream(targetWavFile).use { fos ->
            fos.write(ByteArray(44))
            var frameCursor = 0
            var totalDataBytes = 0L

            while (frameCursor < totalFrames) {
                if (isCancelled() || !isActive) {
                    throw CancellationException("Mix render cancelled")
                }
                // Split blocks straddling exact phase boundaries so Deck B entry & FX tail start sample-accurately
                val winEndCursor = leadFramesA + winFrames
                val fxEndCursor = winEndCursor + fxTailFrames
                val nextBoundary = when {
                    frameCursor < leadFramesA -> leadFramesA
                    frameCursor < winEndCursor -> winEndCursor
                    fxTailFrames > 0 && frameCursor < fxEndCursor -> fxEndCursor
                    else -> totalFrames
                }
                val count = min(blockFrames, min(totalFrames - frameCursor, nextBoundary - frameCursor))
                val progress = when {
                    frameCursor < leadFramesA -> 0f
                    frameCursor >= leadFramesA + winFrames -> 1f
                    else -> ((frameCursor - leadFramesA).toFloat() / winFrames.coerceAtLeast(1)).coerceIn(0f, 1f)
                }

                val posA = (aStart - leadFramesA + frameCursor).coerceAtLeast(0)
                val inWindow = frameCursor >= leadFramesA && frameCursor < leadFramesA + winFrames
                val posB = if (frameCursor < leadFramesA) {
                    Int.MAX_VALUE
                } else {
                    bIntro + ((frameCursor - leadFramesA) * tempoB).roundToInt()
                }
                val inFxTail = fxTailFrames > 0 &&
                    frameCursor >= leadFramesA + winFrames &&
                    frameCursor < leadFramesA + winFrames + fxTailFrames
                val fxTailGain = if (!inFxTail || fxTailFrames <= 0) {
                    if (fxTailFrames > 0 && frameCursor >= leadFramesA + winFrames + fxTailFrames) 0f else 1f
                } else {
                    val tailPos = (frameCursor - (leadFramesA + winFrames)).toFloat() / fxTailFrames.toFloat()
                    if (tailPos < 0.8f) 1f else (0.5f * (1f + cos(PI.toFloat() * ((tailPos - 0.8f) / 0.2f)))).coerceIn(0f, 1f)
                }

                TransitionDspKernel.renderMixBlock(
                    bufA = bufA.interleavedStereo44k,
                    bufB = bufB.interleavedStereo44k,
                    framesA = framesA,
                    framesB = framesB,
                    startFrameA = posA,
                    startFrameB = posB,
                    tempoRatioB = tempoB,
                    numFrames = count,
                    progress = progress,
                    st = st,
                    dsp = dsp,
                    outInterleaved = outBlock,
                    loopStartFrameA = if (inWindow && loopSpanA > 0) aStart else -1,
                    loopSpanFramesA = if (inWindow) loopSpanA else 0,
                    loopStartFrameB = if (inWindow && loopSpanB > 0) bIntro else -1,
                    loopSpanFramesB = if (inWindow) loopSpanB else 0,
                    inFxTail = inFxTail,
                    fxTailGain = fxTailGain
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
        (totalFrames.toLong() * 1000L) / TARGET_SAMPLE_RATE
    }

    private suspend fun decodeTrackToBuffer(
        isDeckA: Boolean,
        track: TrackEntity,
        shouldCancel: () -> Boolean = { false },
        region: String = "ID"
    ): DecodedDeckBuffer =
        withContext(Dispatchers.IO) {
            if (shouldCancel()) throw CancellationException("Decode cancelled")
            val cached = dao.getOfflineAsset(track.id)
            val sourcePath: String?
            val sourceUri: Uri?
            var registeredInLock = false

            if (cached != null && cached.status == OfflineStatus.CACHED_VERIFIED && File(cached.localCachePath).exists()) {
                sourcePath = cached.localCachePath
                sourceUri = null
            } else if (track.streamOrUri.startsWith("content://") || track.streamOrUri.startsWith("file://")) {
                sourcePath = null
                sourceUri = Uri.parse(track.streamOrUri)
            } else {
                val safeName = MessageDigest.getInstance("SHA-256")
                    .digest(track.externalId.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                    .take(24)
                val diskFile = File(studioMediaDir, "$safeName.media")
                if (!diskFile.exists() || diskFile.length() < 4_096L) {
                    val partFile = File(studioMediaDir, "$safeName.${UUID.randomUUID()}.part")
                    try {
                        val reused = track.streamOrUri.contains("googlevideo.com") &&
                            YouTubeChunkedDownloader.tryCopyCachedBuffer(track.streamOrUri, partFile) &&
                            partFile.length() >= 4_096L
                        if (!reused) {
                            partFile.delete()
                            var resolved = ytMusicClient.resolveAudioStream(
                                videoIdOrUrl = track.externalId,
                                region = region,
                                preferM4a = true
                            )
                            val firstUrl = resolved.streamUrl
                            if (shouldCancel()) throw CancellationException("Decode cancelled")
                            val bufOk = YouTubeChunkedDownloader.tryCopyCachedBuffer(firstUrl, partFile) &&
                                partFile.length() >= 4_096L
                            if (!bufOk) {
                                partFile.delete()
                                val dlOk = try {
                                    YouTubeChunkedDownloader.downloadToFile(okHttpClient, firstUrl, partFile)
                                    partFile.length() >= 4_096L
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (_: Throwable) {
                                    false
                                }
                                if (!dlOk) {
                                    if (shouldCancel()) throw CancellationException("Decode cancelled")
                                    partFile.delete()
                                    resolved = ytMusicClient.resolveAudioStream(
                                        videoIdOrUrl = track.externalId,
                                        region = region,
                                        preferM4a = false,
                                        forceRefresh = true,
                                        excludeUrl = firstUrl
                                    )
                                    YouTubeChunkedDownloader.downloadToFile(okHttpClient, resolved.streamUrl, partFile)
                                }
                            }
                        }
                        if (partFile.length() < 4_096L) {
                            error("File media Studio terlalu kecil atau korup.")
                        }
                        synchronized(studioMediaLock) {
                            if (!activeDecodePathCounts.containsKey(diskFile.absolutePath)) {
                                if (!partFile.renameTo(diskFile)) {
                                    partFile.copyTo(diskFile, overwrite = true)
                                }
                            }
                            activeDecodePathCounts[diskFile.absolutePath] = (activeDecodePathCounts[diskFile.absolutePath] ?: 0) + 1
                            registeredInLock = true
                        }
                    } finally {
                        if (partFile.exists()) partFile.delete()
                    }
                    trimStudioMediaCache()
                } else {
                    diskFile.setLastModified(System.currentTimeMillis())
                }
                sourcePath = diskFile.absolutePath
                sourceUri = null
            }

            if (sourcePath != null && !registeredInLock) {
                synchronized(studioMediaLock) {
                    activeDecodePathCounts[sourcePath] = (activeDecodePathCounts[sourcePath] ?: 0) + 1
                }
            }
            val pcm44k = try {
                decodeWithMediaCodec(sourcePath, sourceUri, isDeckA = isDeckA, shouldCancel = shouldCancel)
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                if (sourcePath != null && SecurityGuard.isWithinDirectory(studioMediaDir, File(sourcePath))) {
                    synchronized(studioMediaLock) {
                        if ((activeDecodePathCounts[sourcePath] ?: 0) <= 1) {
                            runCatching { File(sourcePath).delete() }
                        }
                    }
                }
                throw err
            } finally {
                if (sourcePath != null) {
                    synchronized(studioMediaLock) {
                        val next = (activeDecodePathCounts[sourcePath] ?: 0) - 1
                        if (next <= 0) {
                            activeDecodePathCounts.remove(sourcePath)
                        } else {
                            activeDecodePathCounts[sourcePath] = next
                        }
                    }
                }
            }
            if (pcm44k.isEmpty()) error("Audio PCM kosong atau format tidak didukung.")
            val durationMs = (pcm44k.size / 2 * 1000L) / TARGET_SAMPLE_RATE
            val mono22 = FloatArray(max(1, pcm44k.size / 4)) { idx ->
                val base = idx * 4
                ((pcm44k[base] + pcm44k[base + 1]) * 0.5f) / 32768f
            }
            val analysis = CuepointBeatAnalyzer.analyze(mono22, durationMs)
            val waveform = extractRgbWaveform(pcm44k, barCount = 72)
            val keyLabel = detectCamelotKeyFromMono(mono22, TARGET_SAMPLE_RATE / 2)
            DecodedDeckBuffer(track, pcm44k, durationMs, analysis, waveform, keyLabel)
        }

    private fun trimStudioMediaCache() {
        synchronized(studioMediaLock) {
            runCatching {
                val files = studioMediaDir.listFiles()
                    ?.filter { !it.name.endsWith(".part") && it.absolutePath !in activeDecodePathCounts.keys }
                    ?.sortedByDescending { it.lastModified() }
                    ?: return
                var totalBytes = 0L
                for ((idx, f) in files.withIndex()) {
                    totalBytes += f.length()
                    if (idx >= 4 || totalBytes > 35L * 1024L * 1024L) {
                        f.delete()
                    }
                }
            }
        }
    }

    private fun extractRgbWaveform(pcm44k: ShortArray, barCount: Int): List<RgbWaveformBin> {
        val totalFrames = pcm44k.size / 2
        if (totalFrames <= 0) return List(barCount) { RgbWaveformBin(0.25f, 0.25f, 0.25f) }
        val step = max(1, totalFrames / barCount)
        val lows = FloatArray(barCount)
        val mids = FloatArray(barCount)
        val highs = FloatArray(barCount)
        var maxEnergy = 0.001f

        val alphaLp = 0.08f
        val alphaHp = 0.45f
        var lpState = 0f
        var hpPrevIn = 0f
        var hpState = 0f

        for (b in 0 until barCount) {
            val start = b * step
            val end = min(totalFrames, start + step)
            var sumLow = 0.0
            var sumMid = 0.0
            var sumHigh = 0.0
            var count = 0
            var idx = start
            while (idx < end) {
                val x = (pcm44k[idx * 2] + pcm44k[idx * 2 + 1]) * 0.5f / 32768f
                lpState += alphaLp * (x - lpState)
                hpState = alphaHp * (hpState + x - hpPrevIn)
                hpPrevIn = x
                val mid = x - lpState - hpState
                sumLow += (lpState * lpState)
                sumMid += (mid * mid)
                sumHigh += (hpState * hpState)
                count++
                idx += 4
            }
            val n = max(1, count)
            val l = sqrt(sumLow / n).toFloat()
            val m = sqrt(sumMid / n).toFloat()
            val h = sqrt(sumHigh / n).toFloat()
            lows[b] = l
            mids[b] = m
            highs[b] = h
            maxEnergy = max(maxEnergy, max(l, max(m, h)))
        }

        return List(barCount) { b ->
            RgbWaveformBin(
                low = ((lows[b] / maxEnergy) * 0.9f + 0.1f).coerceIn(0.1f, 1f),
                mid = ((mids[b] / maxEnergy) * 0.9f + 0.1f).coerceIn(0.1f, 1f),
                high = ((highs[b] / maxEnergy) * 0.9f + 0.1f).coerceIn(0.1f, 1f)
            )
        }
    }

    private fun computeCamelotKeyLabel(track: TrackEntity, bpmTenths: Int): String {
        val camelotCodes = listOf(
            "1A", "2A", "3A", "4A", "5A", "6A", "7A", "8A", "9A", "10A", "11A", "12A",
            "1B", "2B", "3B", "4B", "5B", "6B", "7B", "8B", "9B", "10B", "11B", "12B"
        )
        val seed = (track.externalId.hashCode() * 31 + bpmTenths) and 0x7FFFFFFF
        return camelotCodes[seed % camelotCodes.size]
    }

    private fun decodeWithMediaCodec(
        path: String?,
        uri: Uri?,
        isDeckA: Boolean,
        shouldCancel: () -> Boolean = { false }
    ): ShortArray {
        val startWallNs = System.nanoTime()
        val maxWallNs = MAX_DECODE_WALL_MS * 1_000_000L
        val extractor = MediaExtractor()
        try {
            if (path != null) {
                val targetFile = File(path)
                val fileUri = targetFile.toURI().toString()
                if (!SecurityGuard.isAllowedStreamUri(fileUri, allowedDecodeRoots)) {
                    error("Sumber file audio Studio ditolak oleh kebijakan keamanan.")
                }
                extractor.setDataSource(targetFile.canonicalPath)
            } else if (uri != null) {
                if (!SecurityGuard.isAllowedStreamUri(uri.toString(), allowedDecodeRoots)) {
                    error("Sumber URI audio Studio ditolak oleh kebijakan keamanan.")
                }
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
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: error("Format MIME audio tidak terbaca.")
            var srcSampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
            } else {
                TARGET_SAMPLE_RATE
            }
            var srcChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            } else {
                2
            }
            var pcmEncoding = readPcmEncoding(format)

            // Decode fast 55s transition window (3.3x faster & lower RAM than 180s full track)
            val maxOutputShorts = TARGET_SAMPLE_RATE * 2 * MAX_STUDIO_DECODE_SECONDS
            val outBufPrimitive = PrimitiveShortBuffer(maxOutputShorts)
            val scratch = ShortScratch()

            // For Deck A (outro transition), jump straight near the last 55s when track duration is known
            if (isDeckA && format.containsKey(MediaFormat.KEY_DURATION)) {
                val totalUs = format.getLong(MediaFormat.KEY_DURATION)
                val windowUs = MAX_STUDIO_DECODE_SECONDS * 1_000_000L
                if (totalUs > windowUs + 10_000_000L) {
                    runCatching {
                        extractor.seekTo(totalUs - windowUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    }
                }
            }

            if (mime.equals(MediaFormat.MIMETYPE_AUDIO_RAW, ignoreCase = true)) {
                val maxIn = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceIn(262_144, 4 * 1024 * 1024)
                } else {
                    262_144
                }
                val rawBuf = ByteBuffer.allocateDirect(maxIn).order(ByteOrder.LITTLE_ENDIAN)
                while (outBufPrimitive.size < maxOutputShorts) {
                    if (Thread.currentThread().isInterrupted || shouldCancel()) {
                        throw CancellationException("Decode audio dibatalkan.")
                    }
                    if (System.nanoTime() - startWallNs > maxWallNs) {
                        error("Batas waktu decode audio terlampaui.")
                    }
                    rawBuf.clear()
                    val sampleSize = extractor.readSampleData(rawBuf, 0)
                    if (sampleSize <= 0) break
                    rawBuf.position(0)
                    rawBuf.limit(sampleSize)
                    val count = readRawPcmIntoScratch(rawBuf, sampleSize, pcmEncoding, scratch)
                    if (count > 0) {
                        appendResampledStereo(scratch.data, count, srcChannels, srcSampleRate, outBufPrimitive, maxOutputShorts)
                    }
                    if (!extractor.advance()) break
                }
                return outBufPrimitive.toShortArray()
            }

            val codec = MediaCodec.createDecoderByType(mime)
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var inputEndPending = false
            var sawOutputEos = false
            var stalledLoops = 0

            try {
                codec.configure(format, null, null, 0)
                codec.start()
                while (!sawOutputEos && outBufPrimitive.size < maxOutputShorts) {
                    if (Thread.currentThread().isInterrupted || shouldCancel()) {
                        throw CancellationException("Decode audio dibatalkan.")
                    }
                    if (System.nanoTime() - startWallNs > maxWallNs) {
                        error("Batas waktu decode audio terlampaui.")
                    }
                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(4_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                if (inputEndPending) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEos = true
                                } else {
                                    val sampleSize = extractor.readSampleData(inBuf, 0)
                                    if (sampleSize < 0) {
                                        codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                        sawInputEos = true
                                    } else {
                                        codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                        if (!extractor.advance()) {
                                            inputEndPending = true
                                        }
                                        stalledLoops = 0
                                    }
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 4_000L)
                    if (outIdx >= 0) {
                        stalledLoops = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val count = readRawPcmIntoScratch(outBuf, bufferInfo.size, pcmEncoding, scratch)
                            if (count > 0) {
                                appendResampledStereo(scratch.data, count, srcChannels, srcSampleRate, outBufPrimitive, maxOutputShorts)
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
                            srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                        }
                        pcmEncoding = readPcmEncoding(outFmt)
                    } else {
                        stalledLoops++
                        if (stalledLoops > 220) {
                            if (!sawOutputEos && outBufPrimitive.size == 0) {
                                throw IOException("Decode audio terhenti sebelum menghasilkan data.")
                            }
                            if (!sawOutputEos && !sawInputEos) {
                                throw IOException("Decode audio terhenti sebelum selesai.")
                            }
                            break
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }

            return outBufPrimitive.toShortArray()
        } finally {
            runCatching { extractor.release() }
        }
    }

    private class ShortScratch {
        var data: ShortArray = ShortArray(8_192)
        fun ensureCapacity(needed: Int) {
            if (needed > MAX_SHORT_SCRATCH_SHORTS) {
                error("Buffer PCM sementara melebihi batas keamanan (2 MB).")
            }
            if (needed > data.size) {
                data = ShortArray(min(MAX_SHORT_SCRATCH_SHORTS, max(needed, data.size * 2)))
            }
        }
    }

    private fun readPcmEncoding(format: MediaFormat): Int {
        return if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            format.getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else {
            AudioFormat.ENCODING_PCM_16BIT
        }
    }

    private fun readRawPcmIntoScratch(
        buf: ByteBuffer,
        byteCount: Int,
        pcmEncoding: Int,
        scratch: ShortScratch
    ): Int {
        if (byteCount <= 0) return 0
        buf.order(ByteOrder.LITTLE_ENDIAN)
        return when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_8BIT -> {
                scratch.ensureCapacity(byteCount)
                val out = scratch.data
                for (i in 0 until byteCount) {
                    val unsigned = buf.get().toInt() and 0xFF
                    out[i] = ((unsigned - 128) shl 8).toShort()
                }
                byteCount
            }
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val count = byteCount / 4
                scratch.ensureCapacity(count)
                val out = scratch.data
                val fBuf = buf.asFloatBuffer()
                for (i in 0 until count) {
                    out[i] = (fBuf.get().coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
                count
            }
            21 -> {
                val count = byteCount / 3
                scratch.ensureCapacity(count)
                val out = scratch.data
                for (i in 0 until count) {
                    val b0 = buf.get().toInt() and 0xFF
                    val b1 = buf.get().toInt() and 0xFF
                    val b2 = buf.get().toInt()
                    val sample24 = (b2 shl 16) or (b1 shl 8) or b0
                    out[i] = (sample24 shr 8).toShort()
                }
                count
            }
            22 -> {
                val count = byteCount / 4
                scratch.ensureCapacity(count)
                val out = scratch.data
                val iBuf = buf.asIntBuffer()
                for (i in 0 until count) {
                    out[i] = (iBuf.get() shr 16).toShort()
                }
                count
            }
            else -> {
                val shortBuf = buf.asShortBuffer()
                val count = shortBuf.remaining()
                scratch.ensureCapacity(count)
                shortBuf.get(scratch.data, 0, count)
                count
            }
        }
    }

    private fun appendResampledStereo(
        src: ShortArray,
        srcCount: Int,
        srcChannels: Int,
        srcRate: Int,
        dst: PrimitiveShortBuffer,
        maxOut: Int
    ) {
        val ch = srcChannels.coerceAtLeast(1)
        val srcFrames = srcCount / ch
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
        const val MAX_MIX_RATIO = 0.15f
        const val MIN_VALID_BPM_TENTHS = 600
        const val MAX_VALID_BPM_TENTHS = 2000
        const val FILTER_SAFE_Q = 1.2f
        const val LOOP_CROSSFADE_MIN_SAMPLES = 220 // ~5 ms @ 44.1 kHz
        const val LOOP_CROSSFADE_MAX_SAMPLES = 441 // ~10 ms @ 44.1 kHz
        const val LOOP_CROSSFADE_SAMPLES = 308 // ~7 ms @ 44.1 kHz
        const val FILTER_EQ_CONFLICT_MESSAGE =
            "Filter aktif bersamaan dengan EQ 3-band fade dapat membuat suara terdengar tipis. Redaman mid/high EQ diperhalus otomatis."
        const val DEFAULT_EXPORT_LEAD_SECONDS = 4
        const val DEFAULT_EXPORT_TAIL_SECONDS = 6
        const val MAX_EXPORT_LEAD_SECONDS = 30
        const val MAX_EXPORT_TAIL_SECONDS = 30
        private const val MAX_STUDIO_DECODE_SECONDS = 55
        private const val MAX_DECODE_WALL_MS = 15_000L
        private const val MAX_SHORT_SCRATCH_SHORTS = 1_048_576 // 2 MB cap
        private const val MAX_UNDO_STEPS = 25

        fun allowedTransitionBars(
            state: StudioUiState,
            bufA: DecodedDeckBuffer? = null,
            bufB: DecodedDeckBuffer? = null
        ): List<Int> = TransitionCurveMath.allowedTransitionBars(state, bufA, bufB)

        fun computeDeckOffsetBoundsMs(
            bars: Int,
            durAMs: Long,
            durBMs: Long,
            bpmATenths: Int?,
            bpmBTenths: Int?
        ): DeckOffsetBoundsMs = TransitionCurveMath.computeDeckOffsetBoundsMs(bars, durAMs, durBMs, bpmATenths, bpmBTenths)

        fun encodeEqAndBass(eqStyle: EqTransitionStyle, bassStyle: BassSwapStyle): String =
            TransitionCurveMath.encodeEqAndBass(eqStyle, bassStyle)

        fun decodeEqAndBass(raw: String): Pair<EqTransitionStyle, BassSwapStyle> =
            TransitionCurveMath.decodeEqAndBass(raw)

        fun encodeLoopAndTarget(loopStyle: LoopingTransitionStyle, target: LoopTarget): String =
            TransitionCurveMath.encodeLoopAndTarget(loopStyle, target)

        fun decodeLoopAndTarget(raw: String): Pair<LoopingTransitionStyle, LoopTarget> =
            TransitionCurveMath.decodeLoopAndTarget(raw)

        fun loopRepeatCount(loopStyle: LoopingTransitionStyle, transitionBars: Int): Int =
            TransitionCurveMath.loopRepeatCount(loopStyle, transitionBars)

        fun snapOffsetToBeatGridMs(
            rawMs: Long,
            bpmTenths: Int?,
            minMs: Long,
            maxMs: Long
        ): Long = TransitionCurveMath.snapOffsetToBeatGridMs(rawMs, bpmTenths, minMs, maxMs)

        internal fun computeAuditionEndBehavior(
            previewLoopEnabled: Boolean,
            cursorFrames: Int,
            wrapFrames: Int
        ): AuditionStepAction = when {
            cursorFrames < wrapFrames -> AuditionStepAction.CONTINUE
            previewLoopEnabled -> AuditionStepAction.LOOP_WRAP
            else -> AuditionStepAction.STOP_AND_RESET
        }

        internal fun computeEdgeFadeGain(
            sampleOffsetInBlock: Int,
            cursorFrames: Int,
            wrapFrames: Int,
            tailFadeFrames: Int,
            fadeInRemainingFrames: Int,
            fadeInTotalFrames: Int
        ): Float {
            var gain = 1f
            if (fadeInRemainingFrames > 0 && fadeInTotalFrames > 0) {
                val elapsed = fadeInTotalFrames - fadeInRemainingFrames + sampleOffsetInBlock
                if (elapsed in 0 until fadeInTotalFrames) {
                    val t = elapsed.toFloat() / fadeInTotalFrames.toFloat()
                    gain *= (0.5f * (1f - cos(PI.toFloat() * t))).coerceIn(0f, 1f)
                }
            }
            if (tailFadeFrames > 0) {
                val absPos = cursorFrames + sampleOffsetInBlock
                val fadeStart = wrapFrames - tailFadeFrames
                if (absPos >= fadeStart) {
                    val t = ((absPos - fadeStart).toFloat() / tailFadeFrames.toFloat()).coerceIn(0f, 1f)
                    gain *= (0.5f * (1f + cos(PI.toFloat() * t))).coerceIn(0f, 1f)
                }
            }
            return gain
        }

        private val CAMELOT_CODES = listOf(
            "1A", "2A", "3A", "4A", "5A", "6A", "7A", "8A", "9A", "10A", "11A", "12A",
            "1B", "2B", "3B", "4B", "5B", "6B", "7B", "8B", "9B", "10B", "11B", "12B"
        )

        /**
         * Deterministic BPM (in tenths) & Camelot Key fallback before PCM decode completes,
         * and harmonic ordering helper for Mixed Playlists.
         */
        fun estimateBpmAndCamelotKey(track: TrackEntity): Pair<Int, String> {
            val existingBpm = track.bpmTenths?.takeIf { it in 600..2000 }
            val existingKey = track.camelotKey?.takeIf { it.isNotBlank() }
            if (existingBpm != null && existingKey != null) {
                return existingBpm to existingKey
            }
            val hash = (track.externalId.hashCode() * 31 + track.title.hashCode()) and 0x7FFFFFFF
            val bpm = existingBpm ?: ((92 + (hash % 54)) * 10) // 92..145 BPM
            val keySeed = (track.externalId.hashCode() * 31 + bpm) and 0x7FFFFFFF
            val key = existingKey ?: CAMELOT_CODES[keySeed % CAMELOT_CODES.size]
            return bpm to key
        }

        fun parseCamelotSortScore(key: String?): Int {
            if (key.isNullOrBlank()) return 999
            val trimmed = key.trim().uppercase()
            val letter = trimmed.lastOrNull() ?: return 999
            val num = trimmed.dropLast(1).toIntOrNull() ?: return 999
            val wheelOffset = if (letter == 'B') 12 else 0
            return wheelOffset + num.coerceIn(1, 12)
        }

        // Krumhansl-Schmuckler major/minor key templates (pitch classes C..B)
        private val KS_MAJOR = floatArrayOf(6.35f, 2.23f, 3.48f, 2.33f, 4.38f, 4.09f, 2.52f, 5.19f, 2.39f, 3.66f, 2.29f, 2.88f)
        private val KS_MINOR = floatArrayOf(6.33f, 2.68f, 3.52f, 5.38f, 2.60f, 3.53f, 2.54f, 4.75f, 3.98f, 2.69f, 3.34f, 3.17f)
        private val MAJOR_CAMELOT = arrayOf("8B", "3B", "10B", "5B", "12B", "7B", "2B", "9B", "4B", "11B", "6B", "1B")
        private val MINOR_CAMELOT = arrayOf("5A", "12A", "7A", "2A", "9A", "4A", "11A", "6A", "1A", "8A", "3A", "10A")

        /**
         * Real 12-bin Goertzel chroma key estimator correlated against Krumhansl-Schmuckler
         * templates and mapped onto the Camelot Wheel (1A..12B).
         */
        fun detectCamelotKeyFromMono(mono: FloatArray, sampleRateHz: Int = 22_050): String {
            if (mono.size < 2048 || sampleRateHz < 8000) return "8B"
            val winLen = min(4096, mono.size)
            val chroma = DoubleArray(12)
            val maxOffsets = 6
            val stride = max(winLen, (mono.size - winLen) / maxOffsets)
            var windowsProcessed = 0
            var offset = 0
            val hann = DoubleArray(winLen) { n ->
                0.5 * (1.0 - cos((2.0 * PI * n) / (winLen - 1)))
            }
            while (offset + winLen <= mono.size && windowsProcessed < maxOffsets) {
                for (pc in 0 until 12) {
                    var pcEnergy = 0.0
                    // Sum octaves 3..5 (C3=130.81 Hz .. B5=987.77 Hz)
                    for (oct in 3..5) {
                        val freq = 130.81278 * 2.0.pow((oct - 3) + pc / 12.0)
                        if (freq >= sampleRateHz * 0.45) continue
                        val omega = (2.0 * PI * freq) / sampleRateHz
                        val coeff = 2.0 * cos(omega)
                        var s0 = 0.0
                        var s1 = 0.0
                        var s2 = 0.0
                        for (n in 0 until winLen) {
                            s0 = mono[offset + n] * hann[n] + coeff * s1 - s2
                            s2 = s1
                            s1 = s0
                        }
                        val power = s1 * s1 + s2 * s2 - coeff * s1 * s2
                        if (power > 0.0) pcEnergy += power
                    }
                    chroma[pc] += pcEnergy
                }
                offset += stride
                windowsProcessed++
            }
            val totalEnergy = chroma.sum()
            if (totalEnergy <= 1e-9) return "8B"
            val norm = DoubleArray(12) { chroma[it] / totalEnergy }
            val meanC = norm.average()

            var bestScore = Double.NEGATIVE_INFINITY
            var bestKey = "8B"
            for (root in 0 until 12) {
                var numMaj = 0.0
                var denCMaj = 0.0
                var denTMaj = 0.0
                var numMin = 0.0
                var denTMin = 0.0
                val meanMaj = KS_MAJOR.average()
                val meanMin = KS_MINOR.average()
                for (i in 0 until 12) {
                    val c = norm[(root + i) % 12] - meanC
                    val tm = KS_MAJOR[i] - meanMaj
                    val tn = KS_MINOR[i] - meanMin
                    numMaj += c * tm
                    denCMaj += c * c
                    denTMaj += tm * tm
                    numMin += c * tn
                    denTMin += tn * tn
                }
                val corrMaj = if (denCMaj * denTMaj > 1e-12) numMaj / sqrt(denCMaj * denTMaj) else -1.0
                val corrMin = if (denCMaj * denTMin > 1e-12) numMin / sqrt(denCMaj * denTMin) else -1.0
                if (corrMaj > bestScore) {
                    bestScore = corrMaj
                    bestKey = MAJOR_CAMELOT[root]
                }
                if (corrMin > bestScore) {
                    bestScore = corrMin
                    bestKey = MINOR_CAMELOT[root]
                }
            }
            return bestKey
        }
    }
}

/**
 * Pure Kotlin real-time & offline Dual-Deck DSP kernel (zero Android dependencies) so live preview,
 * offline WAV export, and JVM unit tests execute the exact same sample-accurate DSP path.
 */
internal object TransitionDspKernel {

    class TransitionDspState(val sampleRate: Int) {
        val bassStateA = FloatArray(4)
        val bassStateB = FloatArray(4)
        val bassStateA2 = FloatArray(4)
        val bassStateB2 = FloatArray(4)
        val filterStateA = FloatArray(4)
        val filterStateB = FloatArray(4)
        val shelfCoeffsA = FloatArray(5)
        val shelfCoeffsB = FloatArray(5)
        val filterCoeffsA = FloatArray(5)
        val filterCoeffsB = FloatArray(5)
        val limiterEnv = FloatArray(1)
        val delayLen = sampleRate * 2 // up to 2s stereo delay line
        val delayLineL = FloatArray(delayLen)
        val delayLineR = FloatArray(delayLen)
        var delayWriteIdx = 0
        // Dedicated short stereo flanger buffer (~23 ms @ 44.1 kHz)
        val flangerLen = 1024
        val flangerBufL = FloatArray(flangerLen)
        val flangerBufR = FloatArray(flangerLen)
        var flangerWriteIdx = 0
        var flangerPhase = 0.0
        var sampleCounter = 0L
        var noiseLp = 0f
        // 4-comb Schroeder reverb tank with LP damping
        val combLengths = intArrayOf(1117, 1327, 1559, 1811)
        val combBufsL = Array(4) { FloatArray(combLengths[it]) }
        val combBufsR = Array(4) { FloatArray(combLengths[it]) }
        val combIdx = IntArray(4)
        val combLpL = FloatArray(4)
        val combLpR = FloatArray(4)
        var prevVolA = 1f
        var prevVolB = 0f
        var wrapSeeded = false
        var lastEffectStyle: EffectTransitionStyle = EffectTransitionStyle.NONE

        fun flushFxTailBuffers() {
            delayLineL.fill(0f)
            delayLineR.fill(0f)
            delayWriteIdx = 0
            flangerBufL.fill(0f)
            flangerBufR.fill(0f)
            flangerWriteIdx = 0
            flangerPhase = 0.0
            noiseLp = 0f
            for (c in 0 until 4) {
                combBufsL[c].fill(0f)
                combBufsR[c].fill(0f)
                combIdx[c] = 0
                combLpL[c] = 0f
                combLpR[c] = 0f
            }
        }

        fun resetCrossfadeWrap() {
            wrapSeeded = false
            prevVolA = 1f
            prevVolB = 0f
            bassStateA.fill(0f)
            bassStateB.fill(0f)
            bassStateA2.fill(0f)
            bassStateB2.fill(0f)
            filterStateA.fill(0f)
            filterStateB.fill(0f)
            shelfCoeffsA.fill(0f)
            shelfCoeffsB.fill(0f)
            filterCoeffsA.fill(0f)
            filterCoeffsB.fill(0f)
            limiterEnv[0] = 0f
            flushFxTailBuffers()
            sampleCounter = 0L
            lastEffectStyle = EffectTransitionStyle.NONE
        }
    }

    fun renderMixBlock(
        bufA: ShortArray?,
        bufB: ShortArray?,
        framesA: Int,
        framesB: Int,
        startFrameA: Int,
        startFrameB: Int,
        tempoRatioB: Float,
        numFrames: Int,
        progress: Float,
        st: StudioUiState,
        dsp: TransitionDspState,
        outInterleaved: FloatArray,
        loopStartFrameA: Int = -1,
        loopSpanFramesA: Int = 0,
        loopStartFrameB: Int = -1,
        loopSpanFramesB: Int = 0,
        inFxTail: Boolean = false,
        fxTailGain: Float = 1f
    ) {
        val sr = dsp.sampleRate.toFloat()
        val p = (if (progress.isFinite()) progress else 0f).coerceIn(0f, 1f)
        val (rawVolA, rawVolB) = TransitionCurveMath.evalVolumeGains(
            style = st.volumeStyle,
            pRaw = p,
            bars = st.transitionBars,
            midpointBias = st.customVolumeMidpoint,
            customVolumeFloorB = st.customVolumeFloorB
        )
        // Dynamic overlap headroom compensation prevents clipping on stacked Overlap/Cut-in drops;
        // ignore Deck A or B when silent (e.g., export lead-in before Deck B enters or tail after Deck A ends).
        val deckAActive = !inFxTail && bufA != null && framesA > 0 && (loopSpanFramesA > 0 || startFrameA < framesA)
        val deckBActive = bufB != null && framesB > 0 && (loopSpanFramesB > 0 || startFrameB < framesB)
        val effectiveVolA = if (deckAActive) rawVolA else 0f
        val effectiveVolB = if (deckBActive) rawVolB else 0f
        val sumVol = effectiveVolA + effectiveVolB
        val overlapScale = if (sumVol > 1.25f) 1f / (1f + 0.35f * (sumVol - 1.25f)) else 1f
        val volA = effectiveVolA * overlapScale
        val volB = effectiveVolB * overlapScale
        val startVolA = if (dsp.wrapSeeded) dsp.prevVolA else volA
        val startVolB = if (dsp.wrapSeeded) dsp.prevVolB else volB
        dsp.prevVolA = volA
        dsp.prevVolB = volB
        dsp.wrapSeeded = true

        val eqEval = TransitionCurveMath.evalEq(
            style = st.eqStyle,
            pRaw = p,
            bars = st.transitionBars,
            swapBias = st.customEqSwapPos,
            bassStyle = st.bassStyle,
            filterStyle = st.filterStyle
        )
        val hasEqOrBass = st.eqStyle != EqTransitionStyle.NONE || st.bassStyle != BassSwapStyle.NONE
        val useLowShelfA = hasEqOrBass && eqEval.curveA < 0.99f
        val useLowShelfB = hasEqOrBass && eqEval.curveB < 0.99f
        val midHighScaleA = 0.5f * (eqEval.midHighOutA + eqEval.highOutA)
        val midHighScaleB = 0.5f * (eqEval.midHighInB + eqEval.highInB)
        val useMidHighA = st.eqStyle != EqTransitionStyle.NONE && midHighScaleA < 0.99f
        val useMidHighB = st.eqStyle != EqTransitionStyle.NONE && midHighScaleB < 0.99f
        // Cascaded 2-stage low-shelf yields ~-42 dB deep bass isolator kill without double-cutting
        if (useLowShelfA) {
            val stageDb = -21f * (1f - eqEval.curveA)
            computeLowShelfInto(190f, sr, stageDb, dsp.shelfCoeffsA)
        }
        if (useLowShelfB) {
            val stageDb = -21f * (1f - eqEval.curveB)
            computeLowShelfInto(190f, sr, stageDb, dsp.shelfCoeffsB)
        }

        val fltEval = TransitionCurveMath.evalFilter(st.filterStyle, p, st.customFilterIntensity)
        val useFltA = !inFxTail && fltEval.modeA != FilterBandMode.NONE && fltEval.normA > 0.02f
        val useFltB = fltEval.modeB != FilterBandMode.NONE && fltEval.normB > 0.02f
        if (useFltA) {
            when (fltEval.modeA) {
                FilterBandMode.LOW_PASS -> computeLowPassInto(
                    (18_000f * (1f - fltEval.normA * 0.94f)).coerceIn(320f, 18_000f),
                    sr,
                    dsp.filterCoeffsA,
                    q = DualDeckStudioEngine.FILTER_SAFE_Q
                )
                FilterBandMode.HIGH_PASS -> computeHighPassInto(
                    (40f + 4_200f * fltEval.normA * fltEval.normA).coerceIn(40f, 6_000f),
                    sr,
                    dsp.filterCoeffsA,
                    q = DualDeckStudioEngine.FILTER_SAFE_Q
                )
                FilterBandMode.NONE -> Unit
            }
        }
        if (useFltB) {
            when (fltEval.modeB) {
                FilterBandMode.LOW_PASS -> computeLowPassInto(
                    (18_000f * (1f - fltEval.normB * 0.94f)).coerceIn(320f, 18_000f),
                    sr,
                    dsp.filterCoeffsB,
                    q = DualDeckStudioEngine.FILTER_SAFE_Q
                )
                FilterBandMode.HIGH_PASS -> computeHighPassInto(
                    (40f + 4_200f * fltEval.normB * fltEval.normB).coerceIn(40f, 6_000f),
                    sr,
                    dsp.filterCoeffsB,
                    q = DualDeckStudioEngine.FILTER_SAFE_Q
                )
                FilterBandMode.NONE -> Unit
            }
        }

        // Flush stale FX buffers immediately when disabling effects or switching FX topology
        if (dsp.lastEffectStyle != st.effectStyle) {
            if (st.effectStyle == EffectTransitionStyle.NONE ||
                (dsp.lastEffectStyle != EffectTransitionStyle.NONE &&
                    (dsp.lastEffectStyle.isReverb != st.effectStyle.isReverb ||
                        dsp.lastEffectStyle == EffectTransitionStyle.FLANGER_SWEEP ||
                        st.effectStyle == EffectTransitionStyle.FLANGER_SWEEP ||
                        dsp.lastEffectStyle == EffectTransitionStyle.GATE_STUTTER ||
                        st.effectStyle == EffectTransitionStyle.GATE_STUTTER))
            ) {
                dsp.flushFxTailBuffers()
            }
            dsp.lastEffectStyle = st.effectStyle
        }

        // Rising Dry/Wet curve: 0% -> 40-70% scaled by customEffectMix
        val fxCurveLevel = if (inFxTail) 0f else TransitionCurveMath.evalEffectCurveLevel(st.effectStyle, p)
        val safeEffectMix = (if (st.customEffectMix.isFinite()) st.customEffectMix else 0.65f).coerceIn(0f, 1f)
        val wetMixTarget = 0.40f + 0.30f * safeEffectMix
        val fxSend = fxCurveLevel * wetMixTarget
        val bpm = ((st.deckABpmTenths ?: st.deckBBpmTenths ?: 1200) / 10f).coerceIn(60f, 200f)
        val beatSamples = ((60f / bpm) * sr).toInt().coerceAtLeast(1024)
        val delaySamples = when {
            st.effectStyle.beatFraction > 0f -> (beatSamples * st.effectStyle.beatFraction).toInt().coerceIn(256, dsp.delayLen - 1)
            else -> beatSamples / 2
        }
        val gatePeriod = (beatSamples * st.effectStyle.beatFraction.coerceAtLeast(0.25f)).toInt().coerceAtLeast(512)
        val gateFadeSamples = min(DualDeckStudioEngine.LOOP_CROSSFADE_MIN_SAMPLES, gatePeriod / 6)

        val rawTrimA = 10.0.pow((st.deckATrimTenthsDb / 10.0) / 20.0).toFloat()
        val rawTrimB = 10.0.pow((st.deckBTrimTenthsDb / 10.0) / 20.0).toFloat()
        val trimAGain = if (rawTrimA.isFinite()) rawTrimA else 1f
        val trimBGain = if (rawTrimB.isFinite()) rawTrimB else 1f
        val attackCoeff = kotlin.math.exp(-1f / (0.005f * sr))
        val releaseCoeff = kotlin.math.exp(-1f / (0.100f * sr))
        val vocalAtten = 1f - (st.vocalReductionPct / 100f).coerceIn(0f, 1f)
        val invFrames = if (numFrames > 1) 1f / (numFrames - 1).toFloat() else 1f
        val truePeakCeiling = 0.891f // -1.0 dBTP headroom ceiling
        val safeFxTailGain = (if (fxTailGain.isFinite()) fxTailGain else 0f).coerceIn(0f, 1f)
        val tailCut = when {
            inFxTail -> safeFxTailGain
            st.effectStyle.isCutEnd -> when {
                p < 0.96f -> 1f
                p >= 0.99f -> 0f
                else -> (0.99f - p) / 0.03f
            }
            else -> safeFxTailGain
        }
        val flangerPhaseInc = (2.0 * PI * 0.35) / sr.toDouble()
        val loopFadeMax = DualDeckStudioEngine.LOOP_CROSSFADE_SAMPLES

        for (i in 0 until numFrames) {
            val ramp = i * invFrames
            val curVolA = startVolA + (volA - startVolA) * ramp
            val curVolB = startVolB + (volB - startVolB) * ramp

            // Deck A sample read with seamless 7 ms Equal-Power cosine loop wrap crossfade
            var aL = 0f
            var aR = 0f
            if (!inFxTail && bufA != null && framesA > 0) {
                if (loopSpanFramesA > 0 && loopStartFrameA >= 0) {
                    val fadeLenA = min(loopFadeMax, loopSpanFramesA / 4)
                    val useInternalOverlapA = fadeLenA > 0 && (loopStartFrameA + loopSpanFramesA + fadeLenA > framesA)
                    val effectiveSpanA = if (useInternalOverlapA) {
                        (loopSpanFramesA - fadeLenA).coerceAtLeast(1)
                    } else {
                        loopSpanFramesA
                    }
                    val relA = (startFrameA + i - loopStartFrameA).coerceAtLeast(0)
                    val posInLoopA = relA % effectiveSpanA
                    val fa = (loopStartFrameA + posInLoopA).coerceIn(0, framesA - 1)
                    aL = (bufA[fa * 2] / 32768f) * trimAGain
                    aR = (bufA[fa * 2 + 1] / 32768f) * trimAGain
                    if (fadeLenA > 0 && relA >= effectiveSpanA && posInLoopA < fadeLenA) {
                        val tailFrameA = (loopStartFrameA + effectiveSpanA + posInLoopA).coerceIn(0, framesA - 1)
                        val t = posInLoopA.toFloat() / fadeLenA.toFloat()
                        val wHead = sin(t * (PI.toFloat() * 0.5f))
                        val wTail = cos(t * (PI.toFloat() * 0.5f))
                        val tailL = (bufA[tailFrameA * 2] / 32768f) * trimAGain
                        val tailR = (bufA[tailFrameA * 2 + 1] / 32768f) * trimAGain
                        aL = aL * wHead + tailL * wTail
                        aR = aR * wHead + tailR * wTail
                    }
                } else {
                    val fa = startFrameA + i
                    if (fa in 0 until framesA) {
                        aL = (bufA[fa * 2] / 32768f) * trimAGain
                        aR = (bufA[fa * 2 + 1] / 32768f) * trimAGain
                    }
                }
            }

            // Linear-interpolated Deck B resampling with seamless 7 ms Equal-Power cosine loop wrap crossfade
            val fbFloat = startFrameB + i * tempoRatioB
            var bL = 0f
            var bR = 0f
            if (bufB != null && framesB > 0) {
                if (loopSpanFramesB > 0 && loopStartFrameB >= 0 && fbFloat >= loopStartFrameB.toFloat()) {
                    val fadeLenB = min(loopFadeMax, loopSpanFramesB / 4)
                    val useInternalOverlapB = fadeLenB > 0 && (loopStartFrameB + loopSpanFramesB + fadeLenB >= framesB)
                    val spanF = if (useInternalOverlapB) {
                        (loopSpanFramesB - fadeLenB).coerceAtLeast(1).toFloat()
                    } else {
                        loopSpanFramesB.toFloat()
                    }
                    val relB = (fbFloat - loopStartFrameB).coerceAtLeast(0f)
                    val posInLoopB = relB % spanF
                    val samplePosB = loopStartFrameB + posInLoopB
                    val fb0 = samplePosB.toInt().coerceIn(0, framesB - 1)
                    val fb1 = min(framesB - 1, fb0 + 1)
                    val frac = samplePosB - fb0
                    bL = ((bufB[fb0 * 2] / 32768f) + frac * ((bufB[fb1 * 2] - bufB[fb0 * 2]) / 32768f)) * trimBGain
                    bR = ((bufB[fb0 * 2 + 1] / 32768f) + frac * ((bufB[fb1 * 2 + 1] - bufB[fb0 * 2 + 1]) / 32768f)) * trimBGain
                    if (fadeLenB > 0 && relB >= spanF && posInLoopB < fadeLenB.toFloat()) {
                        val tailPosF = (loopStartFrameB + spanF + posInLoopB).coerceIn(0f, (framesB - 1).toFloat())
                        val tb0 = tailPosF.toInt().coerceIn(0, framesB - 1)
                        val tb1 = min(framesB - 1, tb0 + 1)
                        val tFrac = tailPosF - tb0
                        val tailL = ((bufB[tb0 * 2] / 32768f) + tFrac * ((bufB[tb1 * 2] - bufB[tb0 * 2]) / 32768f)) * trimBGain
                        val tailR = ((bufB[tb0 * 2 + 1] / 32768f) + tFrac * ((bufB[tb1 * 2 + 1] - bufB[tb0 * 2 + 1]) / 32768f)) * trimBGain
                        val t = posInLoopB / fadeLenB.toFloat()
                        val wHead = sin(t * (PI.toFloat() * 0.5f))
                        val wTail = cos(t * (PI.toFloat() * 0.5f))
                        bL = bL * wHead + tailL * wTail
                        bR = bR * wHead + tailR * wTail
                    }
                } else {
                    val fb0 = fbFloat.toInt()
                    if (fb0 >= 0 && fb0 < framesB) {
                        val frac = fbFloat - fb0
                        val fb1 = min(framesB - 1, fb0 + 1)
                        val l0 = bufB[fb0 * 2] / 32768f
                        val r0 = bufB[fb0 * 2 + 1] / 32768f
                        val l1 = bufB[fb1 * 2] / 32768f
                        val r1 = bufB[fb1 * 2 + 1] / 32768f
                        bL = (l0 + frac * (l1 - l0)) * trimBGain
                        bR = (r0 + frac * (r1 - r0)) * trimBGain
                    }
                }
            }

            if (!inFxTail) {
                if (useLowShelfA) {
                    aL = processBiquad(aL, dsp.shelfCoeffsA, dsp.bassStateA, 0)
                    aR = processBiquad(aR, dsp.shelfCoeffsA, dsp.bassStateA, 2)
                    aL = processBiquad(aL, dsp.shelfCoeffsA, dsp.bassStateA2, 0)
                    aR = processBiquad(aR, dsp.shelfCoeffsA, dsp.bassStateA2, 2)
                }
                if (useMidHighA) {
                    aL *= midHighScaleA
                    aR *= midHighScaleA
                }
                if (useFltA) {
                    aL = processBiquad(aL, dsp.filterCoeffsA, dsp.filterStateA, 0)
                    aR = processBiquad(aR, dsp.filterCoeffsA, dsp.filterStateA, 2)
                }
                if (fltEval.noiseGain > 0.005f) {
                    val white = (Random.nextFloat() * 2f - 1f) * 0.25f
                    dsp.noiseLp = dsp.noiseLp * 0.65f + white * 0.35f
                    aL += dsp.noiseLp * fltEval.noiseGain
                    aR += dsp.noiseLp * fltEval.noiseGain
                }
            }

            if (useLowShelfB) {
                bL = processBiquad(bL, dsp.shelfCoeffsB, dsp.bassStateB, 0)
                bR = processBiquad(bR, dsp.shelfCoeffsB, dsp.bassStateB, 2)
                bL = processBiquad(bL, dsp.shelfCoeffsB, dsp.bassStateB2, 0)
                bR = processBiquad(bR, dsp.shelfCoeffsB, dsp.bassStateB2, 2)
            }
            if (useMidHighB) {
                bL *= midHighScaleB
                bR *= midHighScaleB
            }
            if (useFltB) {
                bL = processBiquad(bL, dsp.filterCoeffsB, dsp.filterStateB, 0)
                bR = processBiquad(bR, dsp.filterCoeffsB, dsp.filterStateB, 2)
            }

            var dryAL = aL * curVolA
            var dryAR = aR * curVolA
            val fxActive = !inFxTail && st.effectStyle != EffectTransitionStyle.NONE && fxSend > 0.01f
            var wetL = 0f
            var wetR = 0f

            when {
                st.effectStyle == EffectTransitionStyle.NONE -> {
                    // Skip FX/delay read-write path completely when effects are disabled
                }
                st.effectStyle == EffectTransitionStyle.FLANGER_SWEEP -> {
                    val lfo = 0.5 + 0.5 * sin(dsp.flangerPhase)
                    dsp.flangerPhase += flangerPhaseInc
                    if (dsp.flangerPhase >= 2.0 * PI) dsp.flangerPhase -= 2.0 * PI
                    val delaySampF = 44.0 + lfo * 265.0 // 1.0 ms..7.0 ms sweep @ 44.1 kHz
                    val dInt = delaySampF.toInt()
                    val dFrac = (delaySampF - dInt).toFloat()
                    val rIdx0 = (dsp.flangerWriteIdx - dInt + dsp.flangerLen) % dsp.flangerLen
                    val rIdx1 = (rIdx0 - 1 + dsp.flangerLen) % dsp.flangerLen
                    val flL = dsp.flangerBufL[rIdx0] + dFrac * (dsp.flangerBufL[rIdx1] - dsp.flangerBufL[rIdx0])
                    val flR = dsp.flangerBufR[rIdx0] + dFrac * (dsp.flangerBufR[rIdx1] - dsp.flangerBufR[rIdx0])
                    if (fxActive) {
                        dsp.flangerBufL[dsp.flangerWriteIdx] = (dryAL + flL * 0.45f).coerceIn(-1f, 1f)
                        dsp.flangerBufR[dsp.flangerWriteIdx] = (dryAR + flR * 0.45f).coerceIn(-1f, 1f)
                        wetL = flL * fxSend
                        wetR = flR * fxSend
                        val dryKeep = 1f - 0.35f * fxSend
                        dryAL *= dryKeep
                        dryAR *= dryKeep
                    } else {
                        dsp.flangerBufL[dsp.flangerWriteIdx] = flL * 0.2f
                        dsp.flangerBufR[dsp.flangerWriteIdx] = flR * 0.2f
                    }
                    dsp.flangerWriteIdx = (dsp.flangerWriteIdx + 1) % dsp.flangerLen
                }
                st.effectStyle == EffectTransitionStyle.GATE_STUTTER -> {
                    if (fxActive) {
                        val posInGate = (dsp.sampleCounter % gatePeriod).toInt()
                        val halfGate = gatePeriod / 2
                        val rawGate = when {
                            posInGate < gateFadeSamples -> posInGate.toFloat() / gateFadeSamples.coerceAtLeast(1)
                            posInGate < halfGate - gateFadeSamples -> 1f
                            posInGate < halfGate -> (halfGate - posInGate).toFloat() / gateFadeSamples.coerceAtLeast(1)
                            else -> 0f
                        }.coerceIn(0f, 1f)
                        val gateGain = 1f - fxSend * (1f - rawGate)
                        dryAL *= gateGain
                        dryAR *= gateGain
                    }
                }
                st.effectStyle.isReverb -> {
                    var revSumL = 0f
                    var revSumR = 0f
                    // Post-fader style FX throw feeds pre-fader Deck A during window so tail rings strongly past volA == 0f
                    val sendInL = if (fxActive) aL * fxSend else 0f
                    val sendInR = if (fxActive) aR * fxSend else 0f
                    val fb = if (inFxTail) 0.78f else 0.76f
                    for (c in 0 until 4) {
                        val idx = dsp.combIdx[c]
                        val outL = dsp.combBufsL[c][idx]
                        val outR = dsp.combBufsR[c][idx]
                        dsp.combLpL[c] = dsp.combLpL[c] * 0.35f + outL * 0.65f
                        dsp.combLpR[c] = dsp.combLpR[c] * 0.35f + outR * 0.65f
                        dsp.combBufsL[c][idx] = (sendInL + dsp.combLpL[c] * fb).coerceIn(-1f, 1f)
                        dsp.combBufsR[c][idx] = (sendInR + dsp.combLpR[c] * fb).coerceIn(-1f, 1f)
                        dsp.combIdx[c] = (idx + 1) % dsp.combLengths[c]
                        revSumL += outL
                        revSumR += outR
                    }
                    wetL = revSumL * 0.24f
                    wetR = revSumR * 0.24f
                }
                else -> {
                    val readIdx = (dsp.delayWriteIdx - delaySamples + dsp.delayLen) % dsp.delayLen
                    val delayedL = dsp.delayLineL[readIdx]
                    val delayedR = dsp.delayLineR[readIdx]
                    if (fxActive) {
                        dsp.delayLineL[dsp.delayWriteIdx] = (aL * fxSend + delayedR * 0.48f).coerceIn(-1f, 1f)
                        dsp.delayLineR[dsp.delayWriteIdx] = (aR * fxSend + delayedL * 0.48f).coerceIn(-1f, 1f)
                    } else if (inFxTail) {
                        dsp.delayLineL[dsp.delayWriteIdx] = (delayedR * 0.48f).coerceIn(-1f, 1f)
                        dsp.delayLineR[dsp.delayWriteIdx] = (delayedL * 0.48f).coerceIn(-1f, 1f)
                    } else {
                        dsp.delayLineL[dsp.delayWriteIdx] = delayedL * 0.25f
                        dsp.delayLineR[dsp.delayWriteIdx] = delayedR * 0.25f
                    }
                    dsp.delayWriteIdx = (dsp.delayWriteIdx + 1) % dsp.delayLen
                    wetL = delayedL * 0.55f
                    wetR = delayedR * 0.55f
                }
            }
            dsp.sampleCounter++

            var l = dryAL + bL * curVolB + wetL * tailCut
            var r = dryAR + bR * curVolB + wetR * tailCut

            if (st.vocalReductionPct > 0) {
                val mid = (l + r) * 0.5f * vocalAtten
                val side = (l - r) * 0.5f
                l = mid + side
                r = mid - side
            }

            val rawPeak = max(abs(l), abs(r))
            val peak = if (rawPeak.isFinite()) rawPeak else 0f
            if (!dsp.limiterEnv[0].isFinite()) dsp.limiterEnv[0] = 0f
            dsp.limiterEnv[0] = if (peak > dsp.limiterEnv[0]) {
                attackCoeff * dsp.limiterEnv[0] + (1f - attackCoeff) * peak
            } else {
                releaseCoeff * dsp.limiterEnv[0] + (1f - releaseCoeff) * peak
            }
            if (!dsp.limiterEnv[0].isFinite()) dsp.limiterEnv[0] = 0f
            val limGain = if (dsp.limiterEnv[0] > truePeakCeiling) {
                truePeakCeiling / dsp.limiterEnv[0]
            } else {
                1f
            }

            val outL = l * limGain
            val outR = r * limGain
            outInterleaved[i * 2] = (if (outL.isFinite()) outL else 0f).coerceIn(-truePeakCeiling, truePeakCeiling)
            outInterleaved[i * 2 + 1] = (if (outR.isFinite()) outR else 0f).coerceIn(-truePeakCeiling, truePeakCeiling)
        }
    }

    private fun processBiquad(x: Float, c: FloatArray, state: FloatArray, offset: Int): Float {
        val y = c[0] * x + state[offset]
        if (!y.isFinite()) {
            state[offset] = 0f
            state[offset + 1] = 0f
            return 0f
        }
        val nextZ1 = c[1] * x - c[3] * y + state[offset + 1]
        val nextZ2 = c[2] * x - c[4] * y
        state[offset] = if (nextZ1.isFinite()) nextZ1 else 0f
        state[offset + 1] = if (nextZ2.isFinite()) nextZ2 else 0f
        return y
    }

    private fun computeLowPassInto(
        freqHz: Float,
        sr: Float,
        out: FloatArray,
        q: Float = DualDeckStudioEngine.FILTER_SAFE_Q
    ) {
        val safeQ = q.coerceIn(0.5f, DualDeckStudioEngine.FILTER_SAFE_Q).toDouble()
        val w0 = 2.0 * PI * freqHz.coerceIn(120f, sr * 0.45f) / sr
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * safeQ)
        val b0 = (1.0 - cosW0) * 0.5
        val b1 = 1.0 - cosW0
        val b2 = (1.0 - cosW0) * 0.5
        val a0 = 1.0 + alpha
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha
        out[0] = (b0 / a0).toFloat()
        out[1] = (b1 / a0).toFloat()
        out[2] = (b2 / a0).toFloat()
        out[3] = (a1 / a0).toFloat()
        out[4] = (a2 / a0).toFloat()
    }

    private fun computeHighPassInto(
        freqHz: Float,
        sr: Float,
        out: FloatArray,
        q: Float = DualDeckStudioEngine.FILTER_SAFE_Q
    ) {
        val safeQ = q.coerceIn(0.5f, DualDeckStudioEngine.FILTER_SAFE_Q).toDouble()
        val w0 = 2.0 * PI * freqHz.coerceIn(40f, sr * 0.45f) / sr
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * safeQ)
        val b0 = (1.0 + cosW0) * 0.5
        val b1 = -(1.0 + cosW0)
        val b2 = (1.0 + cosW0) * 0.5
        val a0 = 1.0 + alpha
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha
        out[0] = (b0 / a0).toFloat()
        out[1] = (b1 / a0).toFloat()
        out[2] = (b2 / a0).toFloat()
        out[3] = (a1 / a0).toFloat()
        out[4] = (a2 / a0).toFloat()
    }

    private fun computeLowShelfInto(freqHz: Float, sr: Float, gainDb: Float, out: FloatArray) {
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

        out[0] = (b0 / a0).toFloat()
        out[1] = (b1 / a0).toFloat()
        out[2] = (b2 / a0).toFloat()
        out[3] = (a1 / a0).toFloat()
        out[4] = (a2 / a0).toFloat()
    }
}
