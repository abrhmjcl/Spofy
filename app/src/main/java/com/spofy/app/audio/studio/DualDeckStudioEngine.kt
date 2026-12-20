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
import android.os.Process
import androidx.compose.runtime.Immutable
import com.spofy.app.audio.analysis.CuepointAnalysis
import com.spofy.app.audio.analysis.CuepointBeatAnalyzer
import com.spofy.app.audio.dsp.DspMathEngine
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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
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
    EQ("EQ", isBeta = false, hasCustomise = true),
    FILTER("Filter", isBeta = false, hasCustomise = true),
    EFFECTS("Effects", isBeta = true, hasCustomise = true),
    LOOPING("Looping", isBeta = true, hasCustomise = false)
}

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
    DELAY_3_4_CUT_END("Delay ¾ cut end", 0.75f, false, true)
}

enum class LoopingTransitionStyle(val label: String, val beats: Int) {
    NONE("None", 0),
    BEAT_1("1-beat loop", 1),
    BEAT_2("2-beat loop", 2),
    BEAT_4("4-beat loop", 4),
    BEAT_8("8-beat loop", 8)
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
    val eqStyle: EqTransitionStyle = EqTransitionStyle.END_BASS_SWAP,
    val filterStyle: FilterTransitionStyle = FilterTransitionStyle.LPF_IN_HPF_OUT,
    val effectStyle: EffectTransitionStyle = EffectTransitionStyle.NONE,
    val loopingStyle: LoopingTransitionStyle = LoopingTransitionStyle.NONE,
    val beatmatchingEnabled: Boolean = true,
    val customVolumeMidpoint: Float = 0.5f,
    val customEqSwapPos: Float = 0.5f,
    val customFilterIntensity: Float = 1.0f,
    val customEffectMix: Float = 0.65f,
    val deckAOffsetMs: Long = 0L,
    val deckBOffsetMs: Long = 0L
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
    val eqStyle: EqTransitionStyle = EqTransitionStyle.END_BASS_SWAP,
    val filterStyle: FilterTransitionStyle = FilterTransitionStyle.LPF_IN_HPF_OUT,
    val effectStyle: EffectTransitionStyle = EffectTransitionStyle.NONE,
    val loopingStyle: LoopingTransitionStyle = LoopingTransitionStyle.NONE,
    val beatmatchingEnabled: Boolean = true,
    val customVolumeMidpoint: Float = 0.5f,
    val customEqSwapPos: Float = 0.5f,
    val customFilterIntensity: Float = 1.0f,
    val customEffectMix: Float = 0.65f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val playheadFraction: Float = 0f,
    val deckAOffsetMs: Long = 0L,
    val deckBOffsetMs: Long = 0L,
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

/**
 * Shared pure automation curve evaluator driving BOTH real-time Canvas curves and PCM Audio DSP
 * so visual envelopes and actual rendered audio remain strictly identical.
 */
object TransitionCurveMath {

    fun evalVolumeGains(
        style: VolumeTransitionStyle,
        pRaw: Float,
        bars: Int,
        midpointBias: Float = 0.5f
    ): Pair<Float, Float> {
        val p = pRaw.coerceIn(0f, 1f)
        val oneBarFrac = (1f / bars.coerceAtLeast(2).toFloat()).coerceIn(0.06f, 0.45f)
        val mid = midpointBias.coerceIn(0.2f, 0.8f)
        return when (style) {
            VolumeTransitionStyle.SMOOTH_CROSSFADE -> {
                val gA = (0.5f * (1f + cos(PI.toFloat() * p))).coerceIn(0f, 1f)
                val gB = (0.5f * (1f - cos(PI.toFloat() * p))).coerceIn(0f, 1f)
                gA to gB
            }
            VolumeTransitionStyle.OVERLAP -> {
                val outEndCut = if (p >= 0.96f) 1f - (p - 0.96f) / 0.04f else 1f
                val inStartCut = if (p <= 0.02f) p / 0.02f else 1f
                outEndCut.coerceIn(0f, 1f) to inStartCut.coerceIn(0f, 1f)
            }
            VolumeTransitionStyle.FADE_IN_FADE_OUT -> {
                val gA = if (p <= mid) 1f else 1f - ((p - mid) / (1f - mid)).coerceIn(0f, 1f)
                val gB = if (p >= mid) 1f else (p / mid).coerceIn(0f, 1f)
                gA to gB
            }
            VolumeTransitionStyle.CUT_IN_FADE_OUT -> {
                val gA = if (p <= mid) 1f else 1f - ((p - mid) / (1f - mid)).coerceIn(0f, 1f)
                val gB = if (p <= 0.02f) p / 0.02f else 1f
                gA to gB
            }
            VolumeTransitionStyle.FADE_IN_CUT_OUT -> {
                val gA = if (p >= 0.97f) 1f - (p - 0.97f) / 0.03f else 1f
                val gB = if (p >= mid) 1f else (p / mid).coerceIn(0f, 1f)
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
                val gB = if (p >= mid) 1f else (p / mid).coerceIn(0f, 1f)
                gA to gB
            }
            VolumeTransitionStyle.FADE_IN_1_BAR_CUT_OUT -> {
                val cutX = (1f - oneBarFrac).coerceIn(0.55f, 0.94f)
                val gA = if (p < cutX) 1f else 0f
                val gB = if (p >= mid) 1f else (p / mid).coerceIn(0f, 1f)
                gA to gB
            }
            VolumeTransitionStyle.OVERLAP_1_BAR_CUT_OUT -> {
                val cutX = (1f - oneBarFrac).coerceIn(0.55f, 0.94f)
                val gA = if (p < cutX) 1f else 0f
                val gB = if (p <= 0.02f) p / 0.02f else 1f
                gA to gB
            }
        }
    }

    fun evalEq(
        style: EqTransitionStyle,
        pRaw: Float,
        bars: Int,
        swapBias: Float = 0.5f
    ): EvaluatedEqPoint {
        val p = pRaw.coerceIn(0f, 1f)
        val oneBarFrac = (1f / bars.coerceAtLeast(2).toFloat()).coerceIn(0.06f, 0.4f)
        val swapX = swapBias.coerceIn(0.25f, 0.75f)
        return when (style) {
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
                val midA = (0.5f * (1f + cos(PI.toFloat() * p))).coerceIn(0f, 1f)
                val midB = (0.5f * (1f - cos(PI.toFloat() * p))).coerceIn(0f, 1f)
                val hiA = (1f - p).coerceIn(0f, 1f)
                val hiB = p.coerceIn(0f, 1f)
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
    }

    fun evalFilter(
        style: FilterTransitionStyle,
        pRaw: Float,
        intensity: Float = 1.0f
    ): EvaluatedFilterPoint {
        val p = pRaw.coerceIn(0f, 1f)
        val amt = intensity.coerceIn(0.2f, 1.0f)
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
        val p = pRaw.coerceIn(0f, 1f)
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
            EffectTransitionStyle.NONE -> 0f
        }
    }

    fun presetDefaults(preset: TransitionPreset, current: StudioUiState): TransitionConfigSnapshot {
        val bars = if (current.transitionBars in listOf(2, 4, 8, 16)) current.transitionBars else 8
        return when (preset) {
            TransitionPreset.AUTO -> {
                val bpmDiff = if (current.deckABpmTenths != null && current.deckBBpmTenths != null) {
                    abs(current.deckABpmTenths - current.deckBBpmTenths) / 10f
                } else 0f
                if (bpmDiff > 15f) {
                    presetDefaults(TransitionPreset.FADE, current).copy(preset = TransitionPreset.AUTO)
                } else {
                    presetDefaults(TransitionPreset.RISE, current).copy(preset = TransitionPreset.AUTO, transitionBars = 8)
                }
            }
            TransitionPreset.CUSTOM -> TransitionConfigSnapshot(
                preset = TransitionPreset.CUSTOM,
                transitionBars = bars,
                volumeStyle = current.volumeStyle,
                eqStyle = current.eqStyle,
                filterStyle = current.filterStyle,
                effectStyle = current.effectStyle,
                loopingStyle = current.loopingStyle,
                beatmatchingEnabled = current.beatmatchingEnabled,
                customVolumeMidpoint = current.customVolumeMidpoint,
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
                eqStyle = EqTransitionStyle.END_BASS_SWAP,
                filterStyle = FilterTransitionStyle.LPF_IN_HPF_OUT,
                effectStyle = EffectTransitionStyle.NONE,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.BLEND -> TransitionConfigSnapshot(
                preset = TransitionPreset.BLEND,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.OVERLAP,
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
                eqStyle = EqTransitionStyle.CENTRE_BASS_SWAP,
                filterStyle = FilterTransitionStyle.LPF_IN_LPF_OUT,
                effectStyle = EffectTransitionStyle.NONE,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.MELT -> TransitionConfigSnapshot(
                preset = TransitionPreset.MELT,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.FADE_IN_FADE_OUT,
                eqStyle = EqTransitionStyle.CENTRE_BASS_SWAP,
                filterStyle = FilterTransitionStyle.HPF_IN_HPF_OUT,
                effectStyle = EffectTransitionStyle.NONE,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.SLAM -> TransitionConfigSnapshot(
                preset = TransitionPreset.SLAM,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.CENTRE_CUT,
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
                eqStyle = EqTransitionStyle.END_BASS_SWAP,
                filterStyle = FilterTransitionStyle.HIGH_PASS_HALF_OUT,
                effectStyle = EffectTransitionStyle.ECHO_HALF_OUT_END,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.SURGE -> TransitionConfigSnapshot(
                preset = TransitionPreset.SURGE,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.FADE_IN_CUT_OUT,
                eqStyle = EqTransitionStyle.END_BASS_SWAP,
                filterStyle = FilterTransitionStyle.HIGH_PASS_HALF_OUT,
                effectStyle = EffectTransitionStyle.REVERB_OUT_END,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.AFTERGLOW -> TransitionConfigSnapshot(
                preset = TransitionPreset.AFTERGLOW,
                transitionBars = bars,
                volumeStyle = VolumeTransitionStyle.SMOOTH_CROSSFADE,
                eqStyle = EqTransitionStyle.CENTRE_BASS_SWAP,
                filterStyle = FilterTransitionStyle.NONE,
                effectStyle = EffectTransitionStyle.REVERB_OUT_CENTRE,
                loopingStyle = LoopingTransitionStyle.NONE,
                beatmatchingEnabled = current.beatmatchingEnabled
            )
            TransitionPreset.NO_TRANSITION -> TransitionConfigSnapshot(
                preset = TransitionPreset.NO_TRANSITION,
                transitionBars = 2,
                volumeStyle = VolumeTransitionStyle.CENTRE_CUT,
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
    private val deckALoadSeq = AtomicLong(0L)
    private val deckBLoadSeq = AtomicLong(0L)
    private var playJob: Job? = null
    private var activeAudioTrack: AudioTrack? = null

    private val cacheLock = Any()
    private val deckBufferCache = object : LinkedHashMap<String, DecodedDeckBuffer>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DecodedDeckBuffer>?): Boolean = size > 2
    }
    private val studioMediaDir: File by lazy {
        File(context.cacheDir, "studio_media").apply { mkdirs() }
    }

    private fun currentSnapshot(s: StudioUiState = _state.value) = TransitionConfigSnapshot(
        preset = s.preset,
        transitionBars = s.transitionBars,
        volumeStyle = s.volumeStyle,
        eqStyle = s.eqStyle,
        filterStyle = s.filterStyle,
        effectStyle = s.effectStyle,
        loopingStyle = s.loopingStyle,
        beatmatchingEnabled = s.beatmatchingEnabled,
        customVolumeMidpoint = s.customVolumeMidpoint,
        customEqSwapPos = s.customEqSwapPos,
        customFilterIntensity = s.customFilterIntensity,
        customEffectMix = s.customEffectMix,
        deckAOffsetMs = s.deckAOffsetMs,
        deckBOffsetMs = s.deckBOffsetMs
    )

    private fun applySnapshotWithHistory(next: TransitionConfigSnapshot, recordHistory: Boolean = true) {
        synchronized(playbackLock) {
            val cur = _state.value
            if (recordHistory) {
                val prev = currentSnapshot(cur)
                if (prev != next) {
                    undoStack.addLast(prev)
                    while (undoStack.size > MAX_UNDO_STEPS) undoStack.removeFirst()
                    redoStack.clear()
                }
            }
            val legacyCurve = when {
                next.volumeStyle == VolumeTransitionStyle.CENTRE_CUT -> CrossfadeCurve.HARD_CUT
                next.eqStyle != EqTransitionStyle.NONE -> CrossfadeCurve.EQ_BASS_SWAP
                next.volumeStyle == VolumeTransitionStyle.CROSSFADE -> CrossfadeCurve.LINEAR
                else -> CrossfadeCurve.EQUAL_POWER
            }
            _state.value = cur.copy(
                preset = next.preset,
                transitionBars = next.transitionBars,
                volumeStyle = next.volumeStyle,
                eqStyle = next.eqStyle,
                filterStyle = next.filterStyle,
                effectStyle = next.effectStyle,
                loopingStyle = next.loopingStyle,
                beatmatchingEnabled = next.beatmatchingEnabled,
                customVolumeMidpoint = next.customVolumeMidpoint,
                customEqSwapPos = next.customEqSwapPos,
                customFilterIntensity = next.customFilterIntensity,
                customEffectMix = next.customEffectMix,
                deckAOffsetMs = next.deckAOffsetMs,
                deckBOffsetMs = next.deckBOffsetMs,
                curve = legacyCurve,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun applyTransitionEntity(entity: PlaylistTransitionEntity?) {
        if (entity == null) {
            applyPreset(TransitionPreset.AUTO)
            return
        }
        val preset = TransitionPreset.entries.firstOrNull { it.name == entity.presetName }
            ?: TransitionPreset.AUTO
        val vol = VolumeTransitionStyle.entries.firstOrNull { it.name == entity.volumeStyle }
            ?: VolumeTransitionStyle.SMOOTH_CROSSFADE
        val eq = EqTransitionStyle.entries.firstOrNull { it.name == entity.eqStyle }
            ?: EqTransitionStyle.CENTRE_BASS_SWAP
        val flt = FilterTransitionStyle.entries.firstOrNull { it.name == entity.filterStyle }
            ?: FilterTransitionStyle.NONE
        val fx = EffectTransitionStyle.entries.firstOrNull { it.name == entity.effectStyle }
            ?: EffectTransitionStyle.NONE
        val loop = LoopingTransitionStyle.entries.firstOrNull { it.name == entity.loopingStyle }
            ?: LoopingTransitionStyle.NONE
        applySnapshotWithHistory(
            TransitionConfigSnapshot(
                preset = preset,
                transitionBars = entity.transitionBars.coerceIn(2, 16),
                volumeStyle = vol,
                eqStyle = eq,
                filterStyle = flt,
                effectStyle = fx,
                loopingStyle = loop,
                beatmatchingEnabled = entity.beatmatchingEnabled,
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
            eqStyle = st.eqStyle.name,
            filterStyle = st.filterStyle.name,
            effectStyle = st.effectStyle.name,
            loopingStyle = st.loopingStyle.name,
            beatmatchingEnabled = st.beatmatchingEnabled,
            deckAOffsetMs = st.deckAOffsetMs,
            deckBOffsetMs = st.deckBOffsetMs,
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

    fun applyPreset(preset: TransitionPreset) {
        val snap = TransitionCurveMath.presetDefaults(preset, _state.value).copy(
            deckAOffsetMs = _state.value.deckAOffsetMs,
            deckBOffsetMs = _state.value.deckBOffsetMs
        )
        applySnapshotWithHistory(snap)
    }

    fun setTransitionBars(bars: Int) {
        if (bars !in listOf(2, 4, 8, 16)) return
        applySnapshotWithHistory(currentSnapshot().copy(transitionBars = bars))
    }

    fun cycleTransitionBars() {
        val options = listOf(2, 4, 8, 16)
        val idx = options.indexOf(_state.value.transitionBars)
        setTransitionBars(options[(idx + 1) % options.size])
    }

    fun selectVolumeStyle(style: VolumeTransitionStyle) {
        applySnapshotWithHistory(currentSnapshot().copy(preset = TransitionPreset.CUSTOM, volumeStyle = style))
    }

    fun selectEqStyle(style: EqTransitionStyle) {
        applySnapshotWithHistory(currentSnapshot().copy(preset = TransitionPreset.CUSTOM, eqStyle = style))
    }

    fun selectFilterStyle(style: FilterTransitionStyle) {
        applySnapshotWithHistory(currentSnapshot().copy(preset = TransitionPreset.CUSTOM, filterStyle = style))
    }

    fun selectEffectStyle(style: EffectTransitionStyle) {
        applySnapshotWithHistory(currentSnapshot().copy(preset = TransitionPreset.CUSTOM, effectStyle = style))
    }

    fun selectLoopingStyle(style: LoopingTransitionStyle) {
        applySnapshotWithHistory(currentSnapshot().copy(preset = TransitionPreset.CUSTOM, loopingStyle = style))
    }

    fun setBeatmatchingEnabled(enabled: Boolean) {
        applySnapshotWithHistory(currentSnapshot().copy(beatmatchingEnabled = enabled))
    }

    fun setCustomVolumeMidpoint(midpoint: Float) {
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customVolumeMidpoint = midpoint.coerceIn(0.2f, 0.8f)
            )
        )
    }

    fun setCustomEqSwapPos(pos: Float) {
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customEqSwapPos = pos.coerceIn(0.25f, 0.75f)
            )
        )
    }

    fun setCustomFilterIntensity(intensity: Float) {
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customFilterIntensity = intensity.coerceIn(0.2f, 1.0f)
            )
        )
    }

    fun setCustomEffectMix(mix: Float) {
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customEffectMix = mix.coerceIn(0.15f, 1.0f)
            )
        )
    }

    fun scrubPlayhead(fraction: Float) {
        val f = fraction.coerceIn(0f, 1f)
        _state.update { it.copy(playheadFraction = f, crossfaderPos = f) }
        positionDecksForTransitionFraction(f)
    }

    fun shiftDeckOffset(isDeckA: Boolean, deltaMs: Long) {
        val st = _state.value
        val snap = currentSnapshot(st)
        val updated = if (isDeckA) {
            snap.copy(deckAOffsetMs = (st.deckAOffsetMs + deltaMs).coerceIn(-30_000L, 30_000L))
        } else {
            snap.copy(deckBOffsetMs = (st.deckBOffsetMs + deltaMs).coerceIn(-30_000L, 30_000L))
        }
        applySnapshotWithHistory(updated)
        positionDecksForTransitionFraction(_state.value.playheadFraction)
    }

    fun resetDeckOffsets() {
        val st = _state.value
        applySnapshotWithHistory(currentSnapshot(st).copy(deckAOffsetMs = 0L, deckBOffsetMs = 0L))
        positionDecksForTransitionFraction(_state.value.playheadFraction)
    }

    fun resetTransition() {
        stopPlayback()
        synchronized(playbackLock) {
            undoStack.clear()
            redoStack.clear()
        }
        val def = TransitionCurveMath.presetDefaults(TransitionPreset.RISE, _state.value.copy(transitionBars = 8))
            .copy(deckAOffsetMs = 0L, deckBOffsetMs = 0L)
        applySnapshotWithHistory(def, recordHistory = false)
        _state.update { it.copy(playheadFraction = 0f, crossfaderPos = 0f, errorMessage = null) }
        positionDecksForTransitionFraction(0f)
    }

    suspend fun loadTrackToDeck(isDeckA: Boolean, track: TrackEntity) {
        val reqSeq = if (isDeckA) deckALoadSeq.incrementAndGet() else deckBLoadSeq.incrementAndGet()
        _state.update { cur ->
            cur.copy(
                deckALoading = if (isDeckA) true else cur.deckALoading,
                deckBLoading = if (!isDeckA) true else cur.deckBLoading,
                errorMessage = null
            )
        }
        val cacheKey = "${track.id}|$isDeckA"
        val cachedDecoded = synchronized(cacheLock) { deckBufferCache[cacheKey] }

        try {
            val decoded = cachedDecoded ?: decodeTrackToBuffer(isDeckA, track).also { fresh ->
                synchronized(cacheLock) {
                    deckBufferCache[cacheKey] = fresh
                }
            }
            val latestSeq = if (isDeckA) deckALoadSeq.get() else deckBLoadSeq.get()
            if (latestSeq != reqSeq) return

            val resolvedTrack = if (track.durationMs <= 0L && decoded.durationMs > 0L) {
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
            // Persist real analyzed BPM + Camelot key for Mixed Playlist badges
            runCatching {
                dao.updateTrackBpmAndKey(track.id, decoded.analysis.estimatedBpmTenths, decoded.keyLabel)
            }
            if (isDeckA) {
                deckABuffer = decoded
                deckAFrameIdx = ((decoded.analysis.introCueInMs * TARGET_SAMPLE_RATE) / 1000L).toInt()
                    .coerceIn(0, max(0, decoded.interleavedStereo44k.size / 2 - 1))
                _state.update {
                    it.copy(
                        deckATrack = resolvedTrack,
                        deckABpmTenths = decoded.analysis.estimatedBpmTenths,
                        deckAKeyLabel = decoded.keyLabel,
                        deckAWaveform = decoded.waveformPeaks,
                        deckAPositionMs = decoded.analysis.introCueInMs,
                        deckALoading = false,
                        errorMessage = null
                    )
                }
            } else {
                deckBBuffer = decoded
                deckBFrameIdx = ((decoded.analysis.introCueInMs * TARGET_SAMPLE_RATE) / 1000L).toInt()
                    .coerceIn(0, max(0, decoded.interleavedStereo44k.size / 2 - 1))
                _state.update {
                    it.copy(
                        deckBTrack = resolvedTrack,
                        deckBBpmTenths = decoded.analysis.estimatedBpmTenths,
                        deckBKeyLabel = decoded.keyLabel,
                        deckBWaveform = decoded.waveformPeaks,
                        deckBPositionMs = decoded.analysis.introCueInMs,
                        deckBLoading = false,
                        errorMessage = null
                    )
                }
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

    fun togglePlayPause() {
        if (_state.value.isPlaying) {
            stopPlayback()
        } else {
            startPlayback()
        }
    }

    fun stopPlayback() {
        val threadToJoin: Thread?
        synchronized(playbackLock) {
            stopRequested = true
            playJob?.cancel()
            playJob = null
            threadToJoin = playThread
            playThread = null
        }
        runCatching { threadToJoin?.interrupt() }
        if (threadToJoin != null && Thread.currentThread() !== threadToJoin) {
            runCatching { threadToJoin.join(350L) }
        }
        synchronized(playbackLock) {
            if (threadToJoin == null || !threadToJoin.isAlive) {
                val track = activeAudioTrack
                if (track != null) {
                    activeAudioTrack = null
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
        _state.update { it.copy(isPlaying = false) }
        _playheadState.update { it.copy(isPlaying = false) }
    }

    private fun computeTransitionWindowFrames(): Pair<Int, Int> {
        val st = _state.value
        val bpm = (st.deckABpmTenths ?: st.deckBBpmTenths ?: 1200) / 10f
        val beats = st.transitionBars.coerceIn(2, 16) * 4f
        val windowMs = ((beats * 60_000f) / bpm.coerceIn(70f, 180f)).toLong().coerceIn(3_000L, 28_000L)
        val windowFrames = ((windowMs * TARGET_SAMPLE_RATE) / 1000L).toInt()

        val framesA = (deckABuffer?.interleavedStereo44k?.size ?: 0) / 2
        val slipFramesA = ((st.deckAOffsetMs * TARGET_SAMPLE_RATE) / 1000L).toInt()
        val aOutroStart = if (framesA > 0) {
            val analysisOutroFrame = (((deckABuffer?.analysis?.outroCueOutMs ?: 0L) * TARGET_SAMPLE_RATE) / 1000L).toInt()
            val candidate = if (analysisOutroFrame > windowFrames) {
                analysisOutroFrame - windowFrames
            } else {
                max(0, framesA - windowFrames)
            }
            (candidate + slipFramesA).coerceIn(0, max(0, framesA - min(framesA, windowFrames / 2)))
        } else 0
        return aOutroStart to windowFrames
    }

    private fun computeDeckBTempoRatio(): Float {
        val st = _state.value
        if (!st.beatmatchingEnabled) return 1.0f
        val bpmA = st.deckABpmTenths?.toFloat() ?: return 1.0f
        val bpmB = st.deckBBpmTenths?.toFloat() ?: return 1.0f
        if (bpmA <= 0f || bpmB <= 0f) return 1.0f
        val ratio = bpmA / bpmB
        return if (ratio in DspMathEngine.MIN_AUTOMIX_TEMPO_RATIO..DspMathEngine.MAX_AUTOMIX_TEMPO_RATIO) {
            ratio
        } else {
            1.0f
        }
    }

    private fun computeLoopSpanFrames(): Int {
        val beats = _state.value.loopingStyle.beats
        if (beats <= 0) return 0
        val bpm = ((_state.value.deckABpmTenths ?: _state.value.deckBBpmTenths ?: 1200) / 10f).coerceIn(70f, 180f)
        val beatSec = 60f / bpm
        return (beats * beatSec * TARGET_SAMPLE_RATE).toInt().coerceAtLeast(TARGET_SAMPLE_RATE / 4)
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
            val bSlipFrames = ((_state.value.deckBOffsetMs * TARGET_SAMPLE_RATE) / 1000L).toInt()
            val bIntroStart = (((deckBBuffer?.analysis?.introCueInMs ?: 0L) * TARGET_SAMPLE_RATE) / 1000L).toInt()
                .plus(bSlipFrames)
                .coerceIn(0, max(0, framesB - 1))
            val tempoB = computeDeckBTempoRatio()
            deckBFrameIdx = (bIntroStart + (offsetFrames * tempoB).roundToInt()).coerceIn(0, framesB - 1)
        }
    }

    private fun startPlayback() {
        if (deckABuffer == null && deckBBuffer == null) {
            _state.value = _state.value.copy(errorMessage = "Pilih minimal 1 track di Deck A atau B terlebih dahulu.")
            return
        }
        stopPlayback()

        val (aWinStart, winFrames) = computeTransitionWindowFrames()
        val initialFraction = if (_state.value.playheadFraction >= 0.98f) 0f else _state.value.playheadFraction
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
            _state.value = _state.value.copy(
                isPlaying = false,
                errorMessage = "Audio output tidak dapat diinisialisasi. Coba tutup sheet lalu putar ulang."
            )
            return
        }

        val myToken = playTokenSeq.incrementAndGet()
        val startPlayOk = runCatching {
            synchronized(playbackLock) {
                stopRequested = false
                activeAudioTrack = track
                track.play()
            }
        }.isSuccess

        if (!startPlayOk) {
            runCatching { track.release() }
            synchronized(playbackLock) {
                if (activeAudioTrack === track) activeAudioTrack = null
            }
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
            val dspState = TransitionDspState(TARGET_SAMPLE_RATE)
            var cursorFrames = (winFrames * initialFraction).toInt()
            var lastEmitNs = 0L

            try {
                while (!Thread.currentThread().isInterrupted && !stopRequested && playTokenSeq.get() == myToken) {
                    val st = _state.value
                    val bufA = deckABuffer?.interleavedStereo44k
                    val bufB = deckBBuffer?.interleavedStereo44k
                    val framesA = (bufA?.size ?: 0) / 2
                    val framesB = (bufB?.size ?: 0) / 2

                    if ((bufA == null || deckAFrameIdx >= framesA) &&
                        (bufB == null || deckBFrameIdx >= framesB)
                    ) {
                        _playheadState.value = _playheadState.value.copy(playheadFraction = 1f)
                        _state.value = _state.value.copy(playheadFraction = 1f, crossfaderPos = 1f)
                        break
                    }

                    val hasBoth = bufA != null && bufB != null
                    val progress = when {
                        hasBoth && winFrames > 0 -> (cursorFrames.toFloat() / winFrames.toFloat()).coerceIn(0f, 1f)
                        bufB != null && bufA == null -> 1f
                        else -> (cursorFrames.toFloat() / winFrames.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    }

                    val loopSpan = computeLoopSpanFrames()
                    val effectiveFrameA = if (loopSpan > 0 && framesA > aWinStart + loopSpan) {
                        aWinStart + ((deckAFrameIdx - aWinStart).coerceAtLeast(0) % loopSpan)
                    } else {
                        deckAFrameIdx
                    }
                    val tempoB = computeDeckBTempoRatio()

                    renderMixBlock(
                        bufA = bufA,
                        bufB = bufB,
                        framesA = framesA,
                        framesB = framesB,
                        startFrameA = effectiveFrameA,
                        startFrameB = deckBFrameIdx,
                        tempoRatioB = tempoB,
                        numFrames = blockFrames,
                        progress = progress,
                        st = st,
                        dsp = dspState,
                        outInterleaved = outBlock
                    )

                    if (bufA != null && deckAFrameIdx < framesA) {
                        deckAFrameIdx = min(framesA, deckAFrameIdx + blockFrames)
                    }
                    if (bufB != null && deckBFrameIdx < framesB) {
                        val advB = (blockFrames * tempoB).roundToInt().coerceAtLeast(1)
                        deckBFrameIdx = min(framesB, deckBFrameIdx + advB)
                    }
                    cursorFrames += blockFrames

                    if (stopRequested || Thread.currentThread().isInterrupted) break
                    val written = runCatching {
                        track.write(outBlock, 0, outBlock.size, AudioTrack.WRITE_BLOCKING)
                    }.getOrElse { -1 }
                    if (written < 0 || stopRequested || Thread.currentThread().isInterrupted) break

                    // Throttle playhead StateFlow to ~30 Hz without touching root StudioUiState
                    val nowNs = System.nanoTime()
                    if (nowNs - lastEmitNs >= 33_000_000L) {
                        lastEmitNs = nowNs
                        _playheadState.value = StudioPlayheadState(
                            isPlaying = true,
                            playheadFraction = progress.coerceIn(0f, 1f),
                            deckAPositionMs = (effectiveFrameA * 1000L) / TARGET_SAMPLE_RATE,
                            deckBPositionMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE
                        )
                    }

                    if (hasBoth && cursorFrames >= winFrames + TARGET_SAMPLE_RATE * 2) {
                        // Zero-gap continuous preview wrap-around (beats Spotify's ~650 ms restart gap)
                        cursorFrames = 0
                        positionDecksForTransitionFraction(0f)
                        dspState.resetCrossfadeWrap()
                        _playheadState.value = _playheadState.value.copy(playheadFraction = 0f)
                        continue
                    }
                }
            } finally {
                runCatching {
                    if (track.state == AudioTrack.STATE_INITIALIZED) {
                        track.pause()
                        track.flush()
                    }
                    track.release()
                }
                synchronized(playbackLock) {
                    if (activeAudioTrack === track) {
                        activeAudioTrack = null
                    }
                    if (playTokenSeq.get() == myToken) {
                        playThread = null
                        _state.value = _state.value.copy(isPlaying = false)
                        _playheadState.value = _playheadState.value.copy(isPlaying = false)
                    }
                }
            }
        }, "spofy-studio-audio").apply { isDaemon = true }
        synchronized(playbackLock) {
            playThread = worker
        }
        worker.start()
    }

    fun estimateExportDurationMs(leadSeconds: Int = DEFAULT_EXPORT_LEAD_SECONDS, tailSeconds: Int = DEFAULT_EXPORT_TAIL_SECONDS): Long {
        val bufA = deckABuffer ?: return 0L
        val bufB = deckBBuffer ?: return 0L
        val spec = computeExportRenderSpec(bufA, bufB, leadSeconds, tailSeconds)
        return (spec.totalFrames.toLong() * 1000L) / TARGET_SAMPLE_RATE
    }

    private data class ExportRenderSpec(
        val aStart: Int,
        val winFrames: Int,
        val bIntro: Int,
        val leadFramesA: Int,
        val tailFramesB: Int,
        val totalFrames: Int,
        val tempoB: Float
    )

    private fun computeExportRenderSpec(
        bufA: DecodedDeckBuffer,
        bufB: DecodedDeckBuffer,
        leadSeconds: Int,
        tailSeconds: Int
    ): ExportRenderSpec {
        val st = _state.value
        val (aStart, winFrames) = computeTransitionWindowFrames()
        val framesB = bufB.interleavedStereo44k.size / 2
        val bSlipFrames = ((st.deckBOffsetMs * TARGET_SAMPLE_RATE) / 1000L).toInt()
        val bIntro = ((((bufB.analysis.introCueInMs) * TARGET_SAMPLE_RATE) / 1000L).toInt() + bSlipFrames)
            .coerceIn(0, max(0, framesB - 1))
        val safeLeadSec = leadSeconds.coerceIn(0, MAX_EXPORT_LEAD_SECONDS)
        val safeTailSec = tailSeconds.coerceIn(0, MAX_EXPORT_TAIL_SECONDS)
        val leadFramesA = min(aStart, TARGET_SAMPLE_RATE * safeLeadSec)
        val tempoB = computeDeckBTempoRatio()
        val consumedFramesB = (winFrames * tempoB).roundToInt()
        val tailFramesB = min(max(0, framesB - bIntro - consumedFramesB), TARGET_SAMPLE_RATE * safeTailSec)
        val totalFrames = (leadFramesA + winFrames + tailFramesB).coerceAtLeast(winFrames)
        return ExportRenderSpec(aStart, winFrames, bIntro, leadFramesA, tailFramesB, totalFrames, tempoB)
    }

    data class OfflineRenderSnapshot(
        val bufA: DecodedDeckBuffer,
        val bufB: DecodedDeckBuffer,
        val uiState: StudioUiState
    )

    fun captureRenderSnapshot(): OfflineRenderSnapshot? {
        val a = deckABuffer ?: return null
        val b = deckBBuffer ?: return null
        return OfflineRenderSnapshot(a, b, _state.value)
    }

    suspend fun decodeTrackForWorker(isDeckA: Boolean, track: TrackEntity): DecodedDeckBuffer =
        decodeTrackToBuffer(isDeckA, track)

    suspend fun renderOfflineMixToWav(
        targetWavFile: File,
        leadSeconds: Int = DEFAULT_EXPORT_LEAD_SECONDS,
        tailSeconds: Int = DEFAULT_EXPORT_TAIL_SECONDS,
        snapshot: OfflineRenderSnapshot? = null,
        isCancelled: () -> Boolean = { false },
        onProgress: suspend (Float) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val bufA = snapshot?.bufA ?: deckABuffer ?: error("Track A kosong")
        val bufB = snapshot?.bufB ?: deckBBuffer ?: error("Track B kosong")
        val st = snapshot?.uiState ?: _state.value

        val spec = computeExportRenderSpec(bufA, bufB, leadSeconds, tailSeconds)
        val aStart = spec.aStart
        val winFrames = spec.winFrames
        val bIntro = spec.bIntro
        val leadFramesA = spec.leadFramesA
        val totalFrames = spec.totalFrames
        val tempoB = spec.tempoB
        val loopSpan = computeLoopSpanFrames()

        val blockFrames = 2048
        val outBlock = FloatArray(blockFrames * 2)
        val pcm16Bytes = ByteArray(blockFrames * 4)
        val dsp = TransitionDspState(TARGET_SAMPLE_RATE)

        FileOutputStream(targetWavFile).use { fos ->
            fos.write(ByteArray(44))
            var frameCursor = 0
            var totalDataBytes = 0L

            while (frameCursor < totalFrames) {
                if (isCancelled() || !isActive) {
                    throw CancellationException("Mix render cancelled")
                }
                val count = min(blockFrames, totalFrames - frameCursor)
                val progress = when {
                    frameCursor < leadFramesA -> 0f
                    frameCursor >= leadFramesA + winFrames -> 1f
                    else -> ((frameCursor - leadFramesA).toFloat() / winFrames.coerceAtLeast(1)).coerceIn(0f, 1f)
                }

                val rawPosA = (aStart - leadFramesA + frameCursor).coerceAtLeast(0)
                val posA = if (loopSpan > 0 && frameCursor >= leadFramesA) {
                    aStart + ((rawPosA - aStart).coerceAtLeast(0) % loopSpan)
                } else rawPosA
                val posB = if (frameCursor < leadFramesA) {
                    Int.MAX_VALUE
                } else {
                    bIntro + ((frameCursor - leadFramesA) * tempoB).roundToInt()
                }

                renderMixBlock(
                    bufA = bufA.interleavedStereo44k,
                    bufB = bufB.interleavedStereo44k,
                    framesA = bufA.interleavedStereo44k.size / 2,
                    framesB = bufB.interleavedStereo44k.size / 2,
                    startFrameA = posA,
                    startFrameB = posB,
                    tempoRatioB = tempoB,
                    numFrames = count,
                    progress = progress,
                    st = st,
                    dsp = dsp,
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
        (totalFrames.toLong() * 1000L) / TARGET_SAMPLE_RATE
    }

    private suspend fun decodeTrackToBuffer(isDeckA: Boolean, track: TrackEntity): DecodedDeckBuffer =
        withContext(Dispatchers.IO) {
            val cached = dao.getOfflineAsset(track.id)
            val sourcePath: String?
            val sourceUri: Uri?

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
                    val partFile = File(studioMediaDir, "$safeName.${System.nanoTime()}.part")
                    try {
                        val reused = track.streamOrUri.contains("googlevideo.com") &&
                            YouTubeChunkedDownloader.tryCopyCachedBuffer(track.streamOrUri, partFile) &&
                            partFile.length() >= 4_096L
                        if (!reused) {
                            partFile.delete()
                            var resolved = ytMusicClient.resolveAudioStream(track.externalId, preferM4a = true)
                            val bufOk = YouTubeChunkedDownloader.tryCopyCachedBuffer(resolved.streamUrl, partFile) &&
                                partFile.length() >= 4_096L
                            if (!bufOk) {
                                partFile.delete()
                                val dlOk = runCatching {
                                    YouTubeChunkedDownloader.downloadToFile(okHttpClient, resolved.streamUrl, partFile)
                                    partFile.length() >= 4_096L
                                }.isSuccess
                                if (!dlOk) {
                                    partFile.delete()
                                    resolved = ytMusicClient.resolveAudioStream(track.externalId, preferM4a = false)
                                    YouTubeChunkedDownloader.downloadToFile(okHttpClient, resolved.streamUrl, partFile)
                                }
                            }
                        }
                        if (partFile.length() < 4_096L) {
                            error("File media Studio terlalu kecil atau korup.")
                        }
                        if (!partFile.renameTo(diskFile)) {
                            partFile.copyTo(diskFile, overwrite = true)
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

            val pcm44k = try {
                decodeWithMediaCodec(sourcePath, sourceUri, isDeckA = isDeckA)
            } catch (err: Throwable) {
                if (sourcePath != null && sourcePath.startsWith(studioMediaDir.absolutePath)) {
                    runCatching { File(sourcePath).delete() }
                }
                throw err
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
        runCatching {
            val files = studioMediaDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
            var totalBytes = 0L
            for ((idx, f) in files.withIndex()) {
                totalBytes += f.length()
                if (idx >= 4 || totalBytes > 35L * 1024L * 1024L) {
                    f.delete()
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

    private fun decodeWithMediaCodec(path: String?, uri: Uri?, isDeckA: Boolean): ShortArray {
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
            var sawOutputEos = false
            var stalledLoops = 0

            try {
                codec.configure(format, null, null, 0)
                codec.start()
                while (!sawOutputEos && outBufPrimitive.size < maxOutputShorts) {
                    if (Thread.currentThread().isInterrupted) break
                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(4_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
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
                        if (stalledLoops > 220) break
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
            if (needed > data.size) {
                data = ShortArray(max(needed, data.size * 2))
            }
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

    private class TransitionDspState(sampleRate: Int) {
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
        }
    }

    private fun renderMixBlock(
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
        outInterleaved: FloatArray
    ) {
        val p = progress.coerceIn(0f, 1f)
        val (rawVolA, rawVolB) = TransitionCurveMath.evalVolumeGains(
            st.volumeStyle,
            p,
            st.transitionBars,
            st.customVolumeMidpoint
        )
        // Dynamic overlap headroom compensation prevents clipping on stacked Overlap/Cut-in drops
        val sumVol = rawVolA + rawVolB
        val overlapScale = if (sumVol > 1.25f) 1f / (1f + 0.35f * (sumVol - 1.25f)) else 1f
        val volA = rawVolA * overlapScale
        val volB = rawVolB * overlapScale
        val startVolA = if (dsp.wrapSeeded) dsp.prevVolA else volA
        val startVolB = if (dsp.wrapSeeded) dsp.prevVolB else volB
        dsp.prevVolA = volA
        dsp.prevVolB = volB
        dsp.wrapSeeded = true

        val eqEval = TransitionCurveMath.evalEq(st.eqStyle, p, st.transitionBars, st.customEqSwapPos)
        val useEqA = st.eqStyle != EqTransitionStyle.NONE && eqEval.curveA < 0.99f
        val useEqB = st.eqStyle != EqTransitionStyle.NONE && eqEval.curveB < 0.99f
        // Cascaded 2-stage low-shelf yields ~-42 dB deep bass isolator kill matching Spotify
        if (useEqA) {
            val stageDb = -21f * (1f - eqEval.curveA)
            computeLowShelfInto(190f, TARGET_SAMPLE_RATE.toFloat(), stageDb, dsp.shelfCoeffsA)
        }
        if (useEqB) {
            val stageDb = -21f * (1f - eqEval.curveB)
            computeLowShelfInto(190f, TARGET_SAMPLE_RATE.toFloat(), stageDb, dsp.shelfCoeffsB)
        }

        val fltEval = TransitionCurveMath.evalFilter(st.filterStyle, p, st.customFilterIntensity)
        val useFltA = fltEval.modeA != FilterBandMode.NONE && fltEval.normA > 0.02f
        val useFltB = fltEval.modeB != FilterBandMode.NONE && fltEval.normB > 0.02f
        if (useFltA) {
            when (fltEval.modeA) {
                FilterBandMode.LOW_PASS -> computeLowPassInto(
                    (18_000f * (1f - fltEval.normA * 0.94f)).coerceIn(320f, 18_000f),
                    TARGET_SAMPLE_RATE.toFloat(),
                    dsp.filterCoeffsA
                )
                FilterBandMode.HIGH_PASS -> computeHighPassInto(
                    (40f + 4_200f * fltEval.normA * fltEval.normA).coerceIn(40f, 6_000f),
                    TARGET_SAMPLE_RATE.toFloat(),
                    dsp.filterCoeffsA
                )
                FilterBandMode.NONE -> Unit
            }
        }
        if (useFltB) {
            when (fltEval.modeB) {
                FilterBandMode.LOW_PASS -> computeLowPassInto(
                    (18_000f * (1f - fltEval.normB * 0.94f)).coerceIn(320f, 18_000f),
                    TARGET_SAMPLE_RATE.toFloat(),
                    dsp.filterCoeffsB
                )
                FilterBandMode.HIGH_PASS -> computeHighPassInto(
                    (40f + 4_200f * fltEval.normB * fltEval.normB).coerceIn(40f, 6_000f),
                    TARGET_SAMPLE_RATE.toFloat(),
                    dsp.filterCoeffsB
                )
                FilterBandMode.NONE -> Unit
            }
        }

        val fxSend = TransitionCurveMath.evalEffectCurveLevel(st.effectStyle, p) * st.customEffectMix
        val bpm = ((st.deckABpmTenths ?: st.deckBBpmTenths ?: 1200) / 10f).coerceIn(70f, 180f)
        val beatSamples = ((60f / bpm) * TARGET_SAMPLE_RATE).toInt()
        val delaySamples = when {
            st.effectStyle.beatFraction > 0f -> (beatSamples * st.effectStyle.beatFraction).toInt().coerceIn(256, dsp.delayLen - 1)
            else -> beatSamples / 2
        }

        val trimAGain = 10.0.pow((st.deckATrimTenthsDb / 10.0) / 20.0).toFloat()
        val trimBGain = 10.0.pow((st.deckBTrimTenthsDb / 10.0) / 20.0).toFloat()
        val attackCoeff = kotlin.math.exp(-1f / (0.005f * TARGET_SAMPLE_RATE))
        val releaseCoeff = kotlin.math.exp(-1f / (0.100f * TARGET_SAMPLE_RATE))
        val vocalAtten = 1f - (st.vocalReductionPct / 100f).coerceIn(0f, 1f)
        val invFrames = if (numFrames > 1) 1f / (numFrames - 1).toFloat() else 1f
        val truePeakCeiling = 0.891f // -1.0 dBTP headroom ceiling (zero clipping!)
        val midHighScaleA = 0.5f * (eqEval.midHighOutA + eqEval.highOutA)
        val midHighScaleB = 0.5f * (eqEval.midHighInB + eqEval.highInB)
        val tailCut = if (st.effectStyle.isCutEnd) {
            when {
                p < 0.96f -> 1f
                p >= 0.99f -> 0f
                else -> (0.99f - p) / 0.03f
            }
        } else {
            1f
        }

        for (i in 0 until numFrames) {
            val ramp = i * invFrames
            val curVolA = startVolA + (volA - startVolA) * ramp
            val curVolB = startVolB + (volB - startVolB) * ramp

            val fa = startFrameA + i
            var aL = if (bufA != null && fa in 0 until framesA) (bufA[fa * 2] / 32768f) * trimAGain else 0f
            var aR = if (bufA != null && fa in 0 until framesA) (bufA[fa * 2 + 1] / 32768f) * trimAGain else 0f

            // Linear-interpolated Deck B resampling eliminates nearest-neighbor aliasing
            val fbFloat = startFrameB + i * tempoRatioB
            val fb0 = fbFloat.toInt()
            var bL = 0f
            var bR = 0f
            if (bufB != null && fb0 >= 0 && fb0 < framesB) {
                val frac = fbFloat - fb0
                val fb1 = min(framesB - 1, fb0 + 1)
                val l0 = bufB[fb0 * 2] / 32768f
                val r0 = bufB[fb0 * 2 + 1] / 32768f
                val l1 = bufB[fb1 * 2] / 32768f
                val r1 = bufB[fb1 * 2 + 1] / 32768f
                bL = (l0 + frac * (l1 - l0)) * trimBGain
                bR = (r0 + frac * (r1 - r0)) * trimBGain
            }

            if (useEqA) {
                aL = processBiquad(aL, dsp.shelfCoeffsA, dsp.bassStateA, 0)
                aR = processBiquad(aR, dsp.shelfCoeffsA, dsp.bassStateA, 2)
                aL = processBiquad(aL, dsp.shelfCoeffsA, dsp.bassStateA2, 0) * midHighScaleA
                aR = processBiquad(aR, dsp.shelfCoeffsA, dsp.bassStateA2, 2) * midHighScaleA
            }
            if (useEqB) {
                bL = processBiquad(bL, dsp.shelfCoeffsB, dsp.bassStateB, 0)
                bR = processBiquad(bR, dsp.shelfCoeffsB, dsp.bassStateB, 2)
                bL = processBiquad(bL, dsp.shelfCoeffsB, dsp.bassStateB2, 0) * midHighScaleB
                bR = processBiquad(bR, dsp.shelfCoeffsB, dsp.bassStateB2, 2) * midHighScaleB
            }
            if (useFltA) {
                aL = processBiquad(aL, dsp.filterCoeffsA, dsp.filterStateA, 0)
                aR = processBiquad(aR, dsp.filterCoeffsA, dsp.filterStateA, 2)
            }
            if (useFltB) {
                bL = processBiquad(bL, dsp.filterCoeffsB, dsp.filterStateB, 0)
                bR = processBiquad(bR, dsp.filterCoeffsB, dsp.filterStateB, 2)
            }

            if (fltEval.noiseGain > 0.005f) {
                val white = (Random.nextFloat() * 2f - 1f) * 0.25f
                dsp.noiseLp = dsp.noiseLp * 0.65f + white * 0.35f
                aL += dsp.noiseLp * fltEval.noiseGain
                aR += dsp.noiseLp * fltEval.noiseGain
            }

            val dryAL = aL * curVolA
            val dryAR = aR * curVolA
            val fxActive = st.effectStyle != EffectTransitionStyle.NONE && fxSend > 0.01f
            var wetL = 0f
            var wetR = 0f
            if (st.effectStyle.isReverb) {
                var revSumL = 0f
                var revSumR = 0f
                val sendInL = if (fxActive) dryAL * fxSend else 0f
                val sendInR = if (fxActive) dryAR * fxSend else 0f
                for (c in 0 until 4) {
                    val idx = dsp.combIdx[c]
                    val outL = dsp.combBufsL[c][idx]
                    val outR = dsp.combBufsR[c][idx]
                    dsp.combLpL[c] = dsp.combLpL[c] * 0.35f + outL * 0.65f
                    dsp.combLpR[c] = dsp.combLpR[c] * 0.35f + outR * 0.65f
                    dsp.combBufsL[c][idx] = (sendInL + dsp.combLpL[c] * 0.72f).coerceIn(-1f, 1f)
                    dsp.combBufsR[c][idx] = (sendInR + dsp.combLpR[c] * 0.72f).coerceIn(-1f, 1f)
                    dsp.combIdx[c] = (idx + 1) % dsp.combLengths[c]
                    revSumL += outL
                    revSumR += outR
                }
                wetL = revSumL * 0.22f
                wetR = revSumR * 0.22f
            } else {
                val readIdx = (dsp.delayWriteIdx - delaySamples + dsp.delayLen) % dsp.delayLen
                val delayedL = dsp.delayLineL[readIdx]
                val delayedR = dsp.delayLineR[readIdx]
                if (fxActive) {
                    dsp.delayLineL[dsp.delayWriteIdx] = (dryAL * fxSend + delayedR * 0.44f).coerceIn(-1f, 1f)
                    dsp.delayLineR[dsp.delayWriteIdx] = (dryAR * fxSend + delayedL * 0.44f).coerceIn(-1f, 1f)
                } else {
                    dsp.delayLineL[dsp.delayWriteIdx] = delayedL * 0.25f
                    dsp.delayLineR[dsp.delayWriteIdx] = delayedR * 0.25f
                }
                dsp.delayWriteIdx = (dsp.delayWriteIdx + 1) % dsp.delayLen
                wetL = delayedL * 0.45f
                wetR = delayedR * 0.45f
            }

            var l = dryAL + bL * curVolB + wetL * tailCut
            var r = dryAR + bR * curVolB + wetR * tailCut

            if (st.vocalReductionPct > 0) {
                val mid = (l + r) * 0.5f * vocalAtten
                val side = (l - r) * 0.5f
                l = mid + side
                r = mid - side
            }

            val peak = max(abs(l), abs(r))
            dsp.limiterEnv[0] = if (peak > dsp.limiterEnv[0]) {
                attackCoeff * dsp.limiterEnv[0] + (1f - attackCoeff) * peak
            } else {
                releaseCoeff * dsp.limiterEnv[0] + (1f - releaseCoeff) * peak
            }
            val limGain = if (dsp.limiterEnv[0] > truePeakCeiling) {
                truePeakCeiling / dsp.limiterEnv[0]
            } else {
                1f
            }

            outInterleaved[i * 2] = (l * limGain).coerceIn(-truePeakCeiling, truePeakCeiling)
            outInterleaved[i * 2 + 1] = (r * limGain).coerceIn(-truePeakCeiling, truePeakCeiling)
        }
    }

    private fun processBiquad(x: Float, c: FloatArray, state: FloatArray, offset: Int): Float {
        val y = c[0] * x + state[offset]
        state[offset] = c[1] * x - c[3] * y + state[offset + 1]
        state[offset + 1] = c[2] * x - c[4] * y
        return y
    }

    private fun computeLowPassInto(freqHz: Float, sr: Float, out: FloatArray) {
        val w0 = 2.0 * PI * freqHz.coerceIn(120f, sr * 0.45f) / sr
        val cosW0 = cos(w0)
        val alpha = sin(w0) / sqrt(2.0)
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

    private fun computeHighPassInto(freqHz: Float, sr: Float, out: FloatArray) {
        val w0 = 2.0 * PI * freqHz.coerceIn(40f, sr * 0.45f) / sr
        val cosW0 = cos(w0)
        val alpha = sin(w0) / sqrt(2.0)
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
        const val DEFAULT_EXPORT_LEAD_SECONDS = 4
        const val DEFAULT_EXPORT_TAIL_SECONDS = 6
        const val MAX_EXPORT_LEAD_SECONDS = 30
        const val MAX_EXPORT_TAIL_SECONDS = 30
        private const val MAX_STUDIO_DECODE_SECONDS = 55
        private const val MAX_UNDO_STEPS = 25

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
