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
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Immutable
import com.spofy.app.audio.analysis.CuepointAnalysis
import com.spofy.app.audio.analysis.CuepointBeatAnalyzer
import com.spofy.app.audio.dsp.DspMathEngine
import com.spofy.app.audio.dsp.MixSplicePlan
import com.spofy.app.audio.dsp.PitchPreservingTimeStretcher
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.roundToLong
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
    CONTINUE_DECK_B,
    STOP_AND_RESET
}

@Immutable
data class MixEdgeKey(
    val playlistId: String,
    val outgoingItemId: String,
    val incomingItemId: String
) {
    val pairKey: String get() = MixTransitionKeys.pairKey(outgoingItemId, incomingItemId)
    val itemEdgeKey: String get() = MixTransitionKeys.itemEdgeKey(outgoingItemId, incomingItemId)
    val edgeId: String get() = MixTransitionKeys.edgeId(this)
    val stageKey: String get() = MixTransitionKeys.stageKey(this)
}

@Immutable
data class CachedTrackMeta(
    val durationMs: Long,
    val bpmTenths: Int,
    val keyLabel: String,
    val waveformPeaks: List<RgbWaveformBin>,
    val sourceDurationMs: Long = 0L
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
    val keyLabel: String,
    val sourceDurationMs: Long = 0L,
    val outroReachedEof: Boolean = true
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
    val errorMessage: String? = null,
    val deckADecodedDurationMs: Long = 0L,
    val deckBDecodedDurationMs: Long = 0L,
    val effectiveMaxZoneMs: Long = 0L,
    val maxTransitionWindowMs: Long = 8_000L,
    val maxScrollZoneAMs: Long = 0L,
    val maxScrollZoneBMs: Long = 0L,
    val targetMaxScrollZoneAMs: Long = 0L,
    val targetMaxScrollZoneBMs: Long = 0L,
    val barLockReason: String? = null,
    val beatmatchAvailable: Boolean = true,
    val beatmatchAdvisory: String? = null,
    val isDirty: Boolean = false
)

data class PlaylistTransitionTiming(
    val triggerPosAMs: Long,
    val transitionWindowMs: Long,
    val fxTailMs: Long,
    val handoffPosBMs: Long,
    val deckAOffsetMs: Long,
    val deckBOffsetMs: Long,
    val skipTransition: Boolean
)

data class PreparedPlaylistTransition(
    val edgeKey: MixEdgeKey,
    val fromTrack: TrackEntity,
    val toTrack: TrackEntity,
    val triggerPosAMs: Long,
    val transitionWindowMs: Long,
    val fxTailMs: Long,
    val handoffPosBMs: Long,
    val deckAOffsetMs: Long,
    val deckBOffsetMs: Long,
    val skipTransition: Boolean,
    val presetName: String,
    val transitionBars: Int,
    val artworkPromoteFrac: Float = 0.62f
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
    val windowMs: Long,
    val maxTransitionWindowMs: Long = 0L,
    val maxScrollZoneAMs: Long = 0L,
    val maxScrollZoneBMs: Long = 0L,
    val targetMaxScrollZoneAMs: Long = 0L,
    val targetMaxScrollZoneBMs: Long = 0L
)

/**
 * Shared pure automation curve evaluator driving BOTH real-time Canvas curves and PCM Audio DSP
 * so visual envelopes and actual rendered audio remain strictly identical.
 */
object TransitionCurveMath {

    val ALL_BAR_OPTIONS: List<Int> = listOf(2, 4, 8, 16)
    val SHORT_BAR_OPTIONS: List<Int> = listOf(2, 4)

    internal fun shouldHandoffPreviewDeckBToExo(posBMs: Long, durBMs: Long): Boolean =
        durBMs > 0L && posBMs + 500L < durBMs

    data class BarAvailability(
        val allowedBars: List<Int>,
        val lockReason: String?,
        val beatmatchAvailable: Boolean = true,
        val beatmatchAdvisory: String? = null
    )

    fun staticFallbackRatioForBars(bars: Int): Float = when {
        bars <= 2 -> 0.03f
        bars <= 4 -> 0.06f
        bars <= 8 -> 0.09f
        else -> DualDeckStudioEngine.MAX_MIX_RATIO
    }

    fun computeMaxTransitionWindowMs(
        durAMs: Long,
        durBMs: Long,
        minDecodedWindowLimitMs: Long = Long.MAX_VALUE
    ): Long {
        val shorterDurMs = when {
            durAMs > 0L && durBMs > 0L -> min(durAMs, durBMs)
            durAMs > 0L -> durAMs
            durBMs > 0L -> durBMs
            else -> 0L
        }
        val rawCap = if (shorterDurMs > 0L) {
            min(
                DualDeckStudioEngine.MAX_TRANSITION_WINDOW_CAP_MS,
                (shorterDurMs * DualDeckStudioEngine.MAX_MIX_RATIO).toLong()
            )
        } else {
            DualDeckStudioEngine.MAX_TRANSITION_WINDOW_CAP_MS
        }
        return if (minDecodedWindowLimitMs in 1L until Long.MAX_VALUE) {
            min(rawCap, minDecodedWindowLimitMs)
        } else {
            rawCap
        }
    }

    fun computeTargetMaxScrollZoneMs(durMs: Long): Long = if (durMs <= 0L) {
        0L
    } else {
        val halfDur = (durMs * DualDeckStudioEngine.MAX_SCROLL_ZONE_RATIO).toLong()
        val minMainBodyMs = min(DualDeckStudioEngine.MIN_MAIN_BODY_MS, halfDur)
        min(halfDur, max(0L, durMs - minMainBodyMs))
    }

    fun computeEffectiveScrollZoneMs(
        durMs: Long,
        decodedDurMs: Long = Long.MAX_VALUE
    ): Long {
        val target = computeTargetMaxScrollZoneMs(durMs)
        return if (decodedDurMs in 1L until Long.MAX_VALUE) min(target, decodedDurMs) else target
    }

    fun computeTrackPercentOfDuration(windowMs: Long, trackDurMs: Long): Float? =
        if (trackDurMs <= 0L) {
            null
        } else {
            ((windowMs.toFloat() / trackDurMs.toFloat()) * 100f).coerceIn(0f, 100f)
        }

    fun computeTransitionWindowMs(
        bars: Int,
        durAMs: Long,
        durBMs: Long,
        bpmATenths: Int?,
        bpmBTenths: Int?,
        maxUsableZoneMs: Long = Long.MAX_VALUE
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

        val maxCapMs = computeMaxTransitionWindowMs(durAMs, durBMs, maxUsableZoneMs)
        val rawMs = if (bpm != null) {
            (safeBars * 4f * 60_000f / bpm).toLong()
        } else if (minDurMs > 0L) {
            (minDurMs * staticFallbackRatioForBars(safeBars)).toLong()
        } else {
            (safeBars * 4f * 60_000f / 120f).toLong()
        }

        val bounded = rawMs.coerceIn(2_000L, DualDeckStudioEngine.MAX_TRANSITION_WINDOW_CAP_MS)
        if (minDurMs <= 0L && maxUsableZoneMs == Long.MAX_VALUE) {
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
        val snapped = (round(clamped.toDouble() / beatMs) * beatMs).roundToLong()
        return snapped.coerceIn(minMs, maxMs)
    }

    fun evaluateBarAvailability(
        state: StudioUiState,
        bufA: DecodedDeckBuffer? = null,
        bufB: DecodedDeckBuffer? = null
    ): BarAvailability {
        val bpmATenths = state.deckABpmTenths ?: bufA?.analysis?.estimatedBpmTenths
        val bpmBTenths = state.deckBBpmTenths ?: bufB?.analysis?.estimatedBpmTenths
        val validA = bpmATenths != null && bpmATenths in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
        val validB = bpmBTenths != null && bpmBTenths in DualDeckStudioEngine.MIN_VALID_BPM_TENTHS..DualDeckStudioEngine.MAX_VALID_BPM_TENTHS
        val lowConfidence =
            (bufA != null && bufA.analysis.beatGridConfidence < CuepointBeatAnalyzer.MIN_CONFIDENT_BEATGRID) ||
                (bufB != null && bufB.analysis.beatGridConfidence < CuepointBeatAnalyzer.MIN_CONFIDENT_BEATGRID)
        val beatmatchAvailable: Boolean
        val beatmatchAdvisory: String?
        if (!validA || !validB) {
            beatmatchAvailable = false
            beatmatchAdvisory = "BPM belum terdeteksi — mode blend tanpa beatmatch (gunakan EQ/Filter)"
        } else if (lowConfidence) {
            beatmatchAvailable = false
            beatmatchAdvisory = "Beatgrid belum stabil — mode blend tanpa beatmatch (gunakan EQ/Filter)"
        } else {
            val ratio = bpmATenths!!.toFloat() / bpmBTenths!!.toFloat()
            if (ratio !in DspMathEngine.MIN_AUTOMIX_TEMPO_RATIO..DspMathEngine.MAX_AUTOMIX_TEMPO_RATIO) {
                val fmtA = if (bpmATenths % 10 == 0) "${bpmATenths / 10}" else "${bpmATenths / 10}.${bpmATenths % 10}"
                val fmtB = if (bpmBTenths % 10 == 0) "${bpmBTenths / 10}" else "${bpmBTenths / 10}.${bpmBTenths % 10}"
                beatmatchAvailable = false
                beatmatchAdvisory = "Selisih BPM terlalu jauh ($fmtA vs $fmtB BPM) — mode blend tanpa beatmatch (gunakan EQ/Filter)"
            } else {
                beatmatchAvailable = true
                beatmatchAdvisory = null
            }
        }
        val durAMs = DualDeckStudioEngine.resolvePreferredDurationMs(bufA?.sourceDurationMs ?: 0L, bufA?.track?.durationMs ?: 0L, state.deckATrack?.durationMs ?: 0L, bufA?.durationMs ?: 0L)
        val durBMs = DualDeckStudioEngine.resolvePreferredDurationMs(bufB?.sourceDurationMs ?: 0L, bufB?.track?.durationMs ?: 0L, state.deckBTrack?.durationMs ?: 0L, bufB?.durationMs ?: 0L)
        val decodedAMs = bufA?.durationMs?.takeIf { it > 0L } ?: state.deckADecodedDurationMs.coerceAtLeast(0L)
        val decodedBMs = bufB?.durationMs?.takeIf { it > 0L } ?: state.deckBDecodedDurationMs.coerceAtLeast(0L)
        val maxUsableA = decodedAMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val maxUsableB = decodedBMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val maxUsableBoth = min(maxUsableA, maxUsableB)
        val maxWinMs = computeMaxTransitionWindowMs(durAMs, durBMs, maxUsableBoth)

        if ((durAMs > 0L || durBMs > 0L) && maxWinMs > 0L) {
            val bpm = (if (validA) bpmATenths!! else if (validB) bpmBTenths!! else 1200) / 10f
            val allowed = ArrayList<Int>(ALL_BAR_OPTIONS.size)
            var prevRawMs = 0L
            for (b in ALL_BAR_OPTIONS) {
                if (b <= 2 || prevRawMs < maxWinMs) {
                    allowed.add(b)
                }
                prevRawMs = (b * 4f * 60_000f / bpm).toLong()
            }
            if (allowed.size < ALL_BAR_OPTIONS.size) {
                val roundedTenths = (maxWinMs + 50L) / 100L
                val secText = "${roundedTenths / 10L}.${roundedTenths % 10L}"
                return BarAvailability(
                    allowedBars = allowed,
                    lockReason = "Durasi lagu/buffer membatasi jendela maks $secText dtk — bar lebih panjang terkunci",
                    beatmatchAvailable = beatmatchAvailable,
                    beatmatchAdvisory = beatmatchAdvisory
                )
            }
        }
        return BarAvailability(
            allowedBars = ALL_BAR_OPTIONS,
            lockReason = null,
            beatmatchAvailable = beatmatchAvailable,
            beatmatchAdvisory = beatmatchAdvisory
        )
    }

    fun allowedTransitionBars(
        state: StudioUiState,
        bufA: DecodedDeckBuffer? = null,
        bufB: DecodedDeckBuffer? = null
    ): List<Int> = evaluateBarAvailability(state, bufA, bufB).allowedBars

    fun computeDeckOffsetBoundsMs(
        bars: Int,
        durAMs: Long,
        durBMs: Long,
        bpmATenths: Int?,
        bpmBTenths: Int?,
        maxUsableZoneAMs: Long = Long.MAX_VALUE,
        maxUsableZoneBMs: Long = Long.MAX_VALUE
    ): DeckOffsetBoundsMs {
        val maxUsableBoth = min(maxUsableZoneAMs, maxUsableZoneBMs)
        val maxWinMs = computeMaxTransitionWindowMs(durAMs, durBMs, maxUsableBoth)
        val windowMs = computeTransitionWindowMs(bars, durAMs, durBMs, bpmATenths, bpmBTenths, maxUsableBoth)
        val targetScrollA = computeTargetMaxScrollZoneMs(durAMs)
        val targetScrollB = computeTargetMaxScrollZoneMs(durBMs)
        val scrollZoneA = computeEffectiveScrollZoneMs(durAMs, maxUsableZoneAMs)
        val scrollZoneB = computeEffectiveScrollZoneMs(durBMs, maxUsableZoneBMs)
        val effectiveScrollA = if (durAMs > 0L) {
            max(scrollZoneA, windowMs).let {
                if (maxUsableZoneAMs in 1L until Long.MAX_VALUE) min(it, maxUsableZoneAMs) else it
            }
        } else 0L
        val effectiveScrollB = if (durBMs > 0L) {
            max(scrollZoneB, windowMs).let {
                if (maxUsableZoneBMs in 1L until Long.MAX_VALUE) min(it, maxUsableZoneBMs) else it
            }
        } else 0L
        val deckAMin = -(effectiveScrollA - windowMs).coerceAtLeast(0L)
        val deckBMax = (effectiveScrollB - windowMs).coerceAtLeast(0L)
        return DeckOffsetBoundsMs(
            deckAMinOffsetMs = deckAMin,
            deckAMaxOffsetMs = 0L,
            deckBMinOffsetMs = 0L,
            deckBMaxOffsetMs = deckBMax,
            windowMs = windowMs,
            maxTransitionWindowMs = maxWinMs,
            maxScrollZoneAMs = effectiveScrollA,
            maxScrollZoneBMs = effectiveScrollB,
            targetMaxScrollZoneAMs = targetScrollA,
            targetMaxScrollZoneBMs = targetScrollB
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
    ): String? = if (
        (eqStyle == EqTransitionStyle.THREE_BAND_FADE || eqStyle == EqTransitionStyle.VOCAL_MID_DUCK) &&
        filterStyle != FilterTransitionStyle.NONE
    ) {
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

    private fun smoothOut(t: Float): Float =
        (0.5f * (1f + cos(PI.toFloat() * t.coerceIn(0f, 1f)))).coerceIn(0f, 1f)

    private fun smoothIn(t: Float): Float =
        (0.5f * (1f - cos(PI.toFloat() * t.coerceIn(0f, 1f)))).coerceIn(0f, 1f)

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
                val outEndCut = if (p >= 0.96f) smoothOut((p - 0.96f) / 0.04f) else 1f
                outEndCut to 1f
            }
            VolumeTransitionStyle.FADE_IN_FADE_OUT -> {
                val gA = if (p <= mid) 1f else smoothOut((p - mid) / (1f - mid))
                val rawIn = if (p >= mid) 1f else smoothIn(p / mid)
                val gB = if (p >= mid) 1f else (floorB + (1f - floorB) * rawIn).coerceIn(0f, 1f)
                gA to gB
            }
            VolumeTransitionStyle.CUT_IN_FADE_OUT -> {
                val gA = if (p <= mid) 1f else smoothOut((p - mid) / (1f - mid))
                gA to 1f
            }
            VolumeTransitionStyle.FADE_IN_CUT_OUT -> {
                val gA = if (p >= 0.97f) smoothOut((p - 0.97f) / 0.03f) else 1f
                val rawIn = if (p >= mid) 1f else smoothIn(p / mid)
                val gB = if (p >= mid) 1f else (floorB + (1f - floorB) * rawIn).coerceIn(0f, 1f)
                gA to gB
            }
            VolumeTransitionStyle.CENTRE_CUT -> {
                if (p < mid) (1f to 0f) else (0f to 1f)
            }
            VolumeTransitionStyle.CROSSFADE -> {
                val s = smoothIn(p)
                sqrt((1f - s).coerceAtLeast(0f)) to sqrt(s.coerceAtLeast(0f))
            }
            VolumeTransitionStyle.FADE_IN_FAST_OUT -> {
                val dropStart = (1f - oneBarFrac * 1.15f).coerceIn(0.65f, 0.92f)
                val gA = if (p < dropStart) 1f else smoothOut((p - dropStart) / (1f - dropStart))
                val rawIn = if (p >= mid) 1f else smoothIn(p / mid)
                val gB = if (p >= mid) 1f else (floorB + (1f - floorB) * rawIn).coerceIn(0f, 1f)
                gA to gB
            }
            VolumeTransitionStyle.FADE_IN_1_BAR_CUT_OUT -> {
                val cutX = (1f - oneBarFrac).coerceIn(0.55f, 0.94f)
                val gA = if (p < cutX) 1f else 0f
                val rawIn = if (p >= mid) 1f else smoothIn(p / mid)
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
                val rawMidA = (0.5f * (1f + cos(PI.toFloat() * midT))).coerceIn(0f, 1f)
                val rawMidB = (0.5f * (1f - cos(PI.toFloat() * midT))).coerceIn(0f, 1f)
                val rawHiA = (1f - p * 0.4f).coerceIn(0f, 1f)
                val rawHiB = (0.6f + p * 0.4f).coerceIn(0f, 1f)
                val soften = filterStyle != FilterTransitionStyle.NONE
                val midA = if (soften) 0.30f + 0.70f * rawMidA else rawMidA
                val midB = if (soften) 0.30f + 0.70f * rawMidB else rawMidB
                val hiA = if (soften) 0.30f + 0.70f * rawHiA else rawHiA
                val hiB = if (soften) 0.30f + 0.70f * rawHiB else rawHiB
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
        val allowed = if (current.deckABpmTenths != null && current.deckBBpmTenths != null) {
            allowedTransitionBars(current)
        } else {
            ALL_BAR_OPTIONS
        }
        val bars = if (current.transitionBars in allowed) {
            current.transitionBars
        } else if (current.transitionBars in ALL_BAR_OPTIONS) {
            allowed.filter { it <= current.transitionBars }.maxOrNull() ?: allowed.first()
        } else {
            if (8 in allowed) 8 else allowed.first()
        }
        val keepOffsetA = current.deckAOffsetMs
        val keepOffsetB = current.deckBOffsetMs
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
                        transitionBars = bars,
                        volumeStyle = VolumeTransitionStyle.SMOOTH_CROSSFADE,
                        deckAOffsetMs = keepOffsetA,
                        deckBOffsetMs = keepOffsetB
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
                deckAOffsetMs = keepOffsetA,
                deckBOffsetMs = keepOffsetB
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
                beatmatchingEnabled = current.beatmatchingEnabled,
                deckAOffsetMs = keepOffsetA,
                deckBOffsetMs = keepOffsetB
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
                beatmatchingEnabled = current.beatmatchingEnabled,
                deckAOffsetMs = keepOffsetA,
                deckBOffsetMs = keepOffsetB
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
                beatmatchingEnabled = current.beatmatchingEnabled,
                deckAOffsetMs = keepOffsetA,
                deckBOffsetMs = keepOffsetB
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
                beatmatchingEnabled = current.beatmatchingEnabled,
                deckAOffsetMs = keepOffsetA,
                deckBOffsetMs = keepOffsetB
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
                beatmatchingEnabled = current.beatmatchingEnabled,
                deckAOffsetMs = keepOffsetA,
                deckBOffsetMs = keepOffsetB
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
                beatmatchingEnabled = current.beatmatchingEnabled,
                deckAOffsetMs = keepOffsetA,
                deckBOffsetMs = keepOffsetB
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
                beatmatchingEnabled = current.beatmatchingEnabled,
                deckAOffsetMs = keepOffsetA,
                deckBOffsetMs = keepOffsetB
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
                beatmatchingEnabled = current.beatmatchingEnabled,
                deckAOffsetMs = keepOffsetA,
                deckBOffsetMs = keepOffsetB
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
                beatmatchingEnabled = current.beatmatchingEnabled,
                deckAOffsetMs = keepOffsetA,
                deckBOffsetMs = keepOffsetB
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
                customVolumeMidpoint = 0.8f,
                deckAOffsetMs = keepOffsetA,
                deckBOffsetMs = keepOffsetB
            )
        }
    }
}

internal interface ShortSink {
    val size: Int
    val totalWritten: Long
    val isFull: Boolean
    fun addStereoFrame(left: Short, right: Short)
    fun toShortArray(): ShortArray
}

/**
 * Primitive chunked Short buffer to avoid ArrayList<Short> object boxing OOM crashes (~12x less RAM).
 */
internal class PrimitiveShortBuffer(maxCapacityShorts: Int) : ShortSink {
    private val capacity = maxCapacityShorts.coerceAtLeast(2) and 1.inv()
    private val chunkSize = 65_536
    private val chunks = ArrayList<ShortArray>()
    private var tailOffset = 0
    override var size: Int = 0
        private set
    override var totalWritten: Long = 0L
        private set
    override val isFull: Boolean get() = size >= capacity

    fun add(sample: Short) {
        if (size >= capacity) return
        if (chunks.isEmpty() || tailOffset >= chunkSize) {
            chunks.add(ShortArray(chunkSize))
            tailOffset = 0
        }
        chunks[chunks.lastIndex][tailOffset++] = sample
        size++
        totalWritten++
    }

    override fun addStereoFrame(left: Short, right: Short) {
        if (size + 2 > capacity) return
        add(left)
        add(right)
    }

    override fun toShortArray(): ShortArray {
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

/**
 * Stereo-aligned trailing ring buffer retaining the LAST [maxCapacityShorts] samples so an early
 * SEEK_TO_PREVIOUS_SYNC on Deck A's outro never truncates the final seconds of the track.
 */
internal class TrailingShortRingBuffer(maxCapacityShorts: Int) : ShortSink {
    private val capacity = maxCapacityShorts.coerceAtLeast(2) and 1.inv()
    private val chunkSize = 65_536 // 1 shl 16
    private val chunks = ArrayList<ShortArray>()
    private var writePos = 0
    override var size: Int = 0
        private set
    override var totalWritten: Long = 0L
        private set
    override val isFull: Boolean get() = false // Never stops early; always retains trailing window

    private fun ensureSlot(slot: Int) {
        val chunkIdx = slot ushr 16
        while (chunks.size <= chunkIdx) {
            chunks.add(ShortArray(chunkSize))
        }
    }

    override fun addStereoFrame(left: Short, right: Short) {
        ensureSlot(writePos)
        // capacity and chunkSize (65_536) are both even, so writePos and writePos + 1 always share one chunk.
        val chunk = chunks[writePos ushr 16]
        val off = writePos and 0xFFFF
        chunk[off] = left
        chunk[off + 1] = right
        writePos += 2
        if (writePos >= capacity) writePos = 0

        totalWritten += 2L
        if (size < capacity) {
            size = min(capacity, size + 2)
        }
    }

    override fun toShortArray(): ShortArray {
        val out = ShortArray(size)
        if (size == 0) return out
        val start = if (size < capacity) 0 else writePos
        var readPos = start
        for (i in 0 until size) {
            out[i] = chunks[readPos ushr 16][readPos and 0xFFFF]
            readPos++
            if (readPos >= capacity) readPos = 0
        }
        return out
    }
}

/**
 * Seamless chunk-aware 24-tap Blackman-windowed sinc polyphase stereo resampler (128 phases).
 * Suppresses 48 kHz -> 44.1 kHz aliasing spurs far below -35 dB while preserving exact unity gain
 * and continuity across consecutive decoded codec output buffers.
 */
internal class StereoResampler(
    private val targetRate: Int = DualDeckStudioEngine.TARGET_SAMPLE_RATE
) {
    private var cachedSrcRate: Int = -1
    private var cachedSrcChannels: Int = -1
    private var table: FloatArray = FloatArray(0)
    private var histL: FloatArray = FloatArray(TAPS)
    private var histR: FloatArray = FloatArray(TAPS)
    private var histFill: Int = 0
    private var srcPos: Double = HALF_TAPS.toDouble()
    private var workL: FloatArray = FloatArray(4_096)
    private var workR: FloatArray = FloatArray(4_096)

    fun reset() {
        histL.fill(0f)
        histR.fill(0f)
        histFill = 0
        srcPos = HALF_TAPS.toDouble()
    }

    private fun ensureConfig(srcRate: Int, srcChannels: Int) {
        val safeRate = srcRate.coerceAtLeast(8_000)
        val safeCh = srcChannels.coerceAtLeast(1)
        if (safeRate != cachedSrcRate || safeCh != cachedSrcChannels) {
            cachedSrcRate = safeRate
            cachedSrcChannels = safeCh
            reset()
            if (safeRate != targetRate) {
                table = buildPolyphaseTable(safeRate, targetRate)
            } else {
                table = FloatArray(0)
            }
        }
    }

    fun processChunk(
        src: ShortArray,
        srcCount: Int,
        srcChannels: Int,
        srcRate: Int,
        dst: ShortSink
    ) {
        val ch = srcChannels.coerceAtLeast(1)
        val srcFrames = srcCount / ch
        if (srcFrames <= 0) return
        ensureConfig(srcRate, ch)

        if (cachedSrcRate == targetRate) {
            for (i in 0 until srcFrames) {
                if (dst.isFull) break
                val base = i * ch
                val l = src[base]
                val r = if (ch > 1) src[base + 1] else l
                dst.addStereoFrame(l, r)
            }
            return
        }

        val totalLen = TAPS + srcFrames
        if (workL.size < totalLen) {
            val nextCap = max(totalLen, workL.size * 2)
            workL = FloatArray(nextCap)
            workR = FloatArray(nextCap)
        }
        histL.copyInto(workL, destinationOffset = 0, startIndex = 0, endIndex = TAPS)
        histR.copyInto(workR, destinationOffset = 0, startIndex = 0, endIndex = TAPS)
        for (i in 0 until srcFrames) {
            val base = i * ch
            val l = src[base].toFloat()
            val r = if (ch > 1) src[base + 1].toFloat() else l
            workL[TAPS + i] = l
            workR[TAPS + i] = r
        }

        val ratio = cachedSrcRate.toDouble() / targetRate.toDouble()
        val maxReadable = (totalLen - HALF_TAPS - 1).toDouble()
        var pos = srcPos
        val poly = table
        val centerIdx = HALF_TAPS - 1

        while (pos <= maxReadable && !dst.isFull) {
            val idx0 = floor(pos).toInt()
            val frac = pos - idx0
            val phase = (frac * PHASES).roundToInt().coerceIn(0, PHASES - 1)
            val baseTap = phase * TAPS
            val startIdx = idx0 - centerIdx
            if (startIdx >= 0 && startIdx + TAPS <= totalLen) {
                var sumL = 0f
                var sumR = 0f
                for (k in 0 until TAPS) {
                    val w = poly[baseTap + k]
                    sumL += workL[startIdx + k] * w
                    sumR += workR[startIdx + k] * w
                }
                val sL = sumL.roundToInt().coerceIn(-32_767, 32_767).toShort()
                val sR = sumR.roundToInt().coerceIn(-32_767, 32_767).toShort()
                dst.addStereoFrame(sL, sR)
            }
            pos += ratio
        }

        // Keep last TAPS frames for seamless next chunk continuity
        val histStart = totalLen - TAPS
        workL.copyInto(histL, destinationOffset = 0, startIndex = histStart, endIndex = totalLen)
        workR.copyInto(histR, destinationOffset = 0, startIndex = histStart, endIndex = totalLen)
        srcPos = (pos - srcFrames).coerceAtLeast(HALF_TAPS.toDouble() - 1.0)
        histFill = min(TAPS, histFill + srcFrames)
    }

    fun flushTail(dst: ShortSink) {
        if (cachedSrcRate <= 0 || cachedSrcRate == targetRate || histFill == 0 || dst.isFull) return
        val zeros = ShortArray(TAPS * cachedSrcChannels)
        processChunk(zeros, zeros.size, cachedSrcChannels, cachedSrcRate, dst)
    }

    companion object {
        const val TAPS = 24
        const val HALF_TAPS = TAPS / 2
        const val PHASES = 128

        private fun buildPolyphaseTable(srcRate: Int, dstRate: Int): FloatArray {
            val fc = min(19_000.0, 0.43 * min(srcRate, dstRate).toDouble())
            val wcNorm = (2.0 * fc) / srcRate.toDouble()
            val tbl = FloatArray(PHASES * TAPS)
            val center = (HALF_TAPS - 1).toDouble()
            val halfD = HALF_TAPS.toDouble()
            for (p in 0 until PHASES) {
                val frac = p.toDouble() / PHASES.toDouble()
                val rowOff = p * TAPS
                var wSum = 0.0
                for (k in 0 until TAPS) {
                    val u = k.toDouble() - center - frac
                    val xNorm = (u / halfD).coerceIn(-1.0, 1.0)
                    val win = 0.42 + 0.5 * cos(PI * xNorm) + 0.08 * cos(2.0 * PI * xNorm)
                    val sincArg = PI * wcNorm * u
                    val sincVal = if (abs(sincArg) < 1e-9) 1.0 else sin(sincArg) / sincArg
                    val coeff = wcNorm * sincVal * win
                    tbl[rowOff + k] = coeff.toFloat()
                    wSum += coeff
                }
                if (wSum > 1e-9) {
                    val invSum = (1.0 / wSum).toFloat()
                    for (k in 0 until TAPS) {
                        tbl[rowOff + k] *= invSum
                    }
                }
            }
            return tbl
        }
    }
}

class DualDeckStudioEngine(
    private val context: Context,
    private val dao: SpofyDao,
    private val okHttpClient: OkHttpClient,
    private val ytMusicClient: YouTubeMusicClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val startStopLock = Any()
    private val playbackLock = Any()

    private val _state = MutableStateFlow(StudioUiState())
    val state: StateFlow<StudioUiState> = _state.asStateFlow()

    private val _playheadState = MutableStateFlow(StudioPlayheadState())
    val playheadState: StateFlow<StudioPlayheadState> = _playheadState.asStateFlow()

    private var playThread: Thread? = null

    private val undoStack = ArrayDeque<TransitionConfigSnapshot>()
    private val redoStack = ArrayDeque<TransitionConfigSnapshot>()
    private var initialConfigSnapshot: TransitionConfigSnapshot? = null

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
    private val pendingFadeOutState = AtomicReference<StudioUiState?>(null)
    private val pendingSeekFraction = AtomicReference<Float?>(null)
    private val pendingFxFlush = AtomicBoolean(false)
    private var pendingSavedTransitionEntity: PlaylistTransitionEntity? = null
    private var pendingSavedEdgeKey: MixEdgeKey? = null
    private var pendingAutoReevalEdgeKey: MixEdgeKey? = null
    @Volatile
    private var pendingAutoPlayEdgeKey: MixEdgeKey? = null
    @Volatile
    private var previewContinuousMode: Boolean = false
    @Volatile
    var onPreviewDeckBExhausted: ((TrackEntity, Long) -> Unit)? = null
    @Volatile
    var onPreviewRestartRequested: (() -> Unit)? = null
    private var preferredDeckAOffsetMs: Long? = null
    private var preferredDeckBOffsetMs: Long? = null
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
    @Volatile
    private var focusOwnerToken: Long = 0L
    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            val token = synchronized(audioFocusLock) {
                if (hasAudioFocus) focusOwnerToken else 0L
            }
            if (token != 0L && playTokenSeq.get() == token) {
                stopRequested = true
                scope.launch { stopPlaybackInternal(expectedToken = token) }
            }
        }
    }
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                val token = synchronized(audioFocusLock) {
                    if (hasAudioFocus) focusOwnerToken else 0L
                }
                if (token != 0L && playTokenSeq.get() == token) {
                    stopRequested = true
                    scope.launch { stopPlaybackInternal(expectedToken = token) }
                }
            }
        }
    }

    private val studioMediaDir: File by lazy {
        File(context.cacheDir, "studio_media").apply { mkdirs() }
    }
    private val studioMetaDir: File by lazy {
        File(context.filesDir, "studio_meta_cache").apply { mkdirs() }
    }
    private fun studioMetaFileFor(trackId: String, isDeckA: Boolean): File {
        val key = MixTransitionKeys.deckCacheKey(trackId, isDeckA)
        val safeName = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(28)
        return File(studioMetaDir, "$safeName.meta")
    }

    private fun saveMetaToDisk(trackId: String, isDeckA: Boolean, buf: DecodedDeckBuffer) {
        if (buf.waveformPeaks.isEmpty()) return
        if (isDeckA && !buf.outroReachedEof && buf.sourceDurationMs > 65_000L) return
        runCatching {
            val target = studioMetaFileFor(trackId, isDeckA)
            val tmp = File(studioMetaDir, "${target.name}.${UUID.randomUUID()}.tmp")
            java.io.DataOutputStream(java.io.BufferedOutputStream(tmp.outputStream(), 4096)).use { dos ->
                dos.writeInt(STUDIO_META_MAGIC)
                dos.writeInt(STUDIO_META_VERSION)
                dos.writeLong(buf.durationMs)
                dos.writeLong(buf.sourceDurationMs)
                dos.writeInt(buf.analysis.estimatedBpmTenths)
                dos.writeUTF(buf.keyLabel)
                dos.writeInt(buf.waveformPeaks.size)
                for (bin in buf.waveformPeaks) {
                    dos.writeFloat(bin.low)
                    dos.writeFloat(bin.mid)
                    dos.writeFloat(bin.high)
                }
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            trimStudioMetaCache()
        }
    }

    private fun loadMetaFromDisk(trackId: String, isDeckA: Boolean): CachedTrackMeta? {
        return runCatching {
            val f = studioMetaFileFor(trackId, isDeckA)
            if (!f.exists() || f.length() < 32L) return null
            val meta = java.io.DataInputStream(java.io.BufferedInputStream(f.inputStream(), 4096)).use { dis ->
                val magic = dis.readInt()
                val version = dis.readInt()
                if (magic != STUDIO_META_MAGIC || version != STUDIO_META_VERSION) return null
                val durationMs = dis.readLong()
                val sourceDurationMs = dis.readLong()
                val bpmTenths = dis.readInt()
                val keyLabel = dis.readUTF()
                val count = dis.readInt()
                if (count !in 1..1_024) return null
                val peaks = ArrayList<RgbWaveformBin>(count)
                for (i in 0 until count) {
                    peaks.add(
                        RgbWaveformBin(
                            low = dis.readFloat().coerceIn(0f, 1f),
                            mid = dis.readFloat().coerceIn(0f, 1f),
                            high = dis.readFloat().coerceIn(0f, 1f)
                        )
                    )
                }
                CachedTrackMeta(
                    durationMs = durationMs,
                    bpmTenths = bpmTenths,
                    keyLabel = keyLabel,
                    waveformPeaks = peaks,
                    sourceDurationMs = sourceDurationMs
                )
            }
            f.setLastModified(System.currentTimeMillis())
            synchronized(cacheLock) {
                deckMetaCache[MixTransitionKeys.deckCacheKey(trackId, isDeckA)] = meta
                trackMetaCache[trackId] = meta
            }
            meta
        }.getOrNull()
    }

    private fun trimStudioMetaCache() {
        runCatching {
            val files = studioMetaDir.listFiles()
                ?.filter { !it.name.endsWith(".tmp") }
                ?.sortedByDescending { it.lastModified() }
                ?: return
            if (files.size > MAX_STUDIO_META_FILES) {
                for (i in MAX_STUDIO_META_FILES until files.size) {
                    files[i].delete()
                }
            }
        }
    }
    private fun studioMediaFileFor(externalId: String): File {
        val safeName = MessageDigest.getInstance("SHA-256")
            .digest(externalId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(studioMediaDir, "$safeName.media")
    }

    fun getCachedStudioMediaFile(externalId: String): File? = synchronized(studioMediaLock) {
        val f = studioMediaFileFor(externalId)
        if (f.exists() && f.length() >= 4_096L) {
            f.setLastModified(System.currentTimeMillis())
            f
        } else {
            null
        }
    }

    fun getAndPinStudioMediaFile(externalId: String, isPreload: Boolean): File? = synchronized(studioMediaLock) {
        val f = studioMediaFileFor(externalId)
        if (f.exists() && f.length() >= 4_096L) {
            f.setLastModified(System.currentTimeMillis())
            if (isPreload) {
                preloadedPinnedPlaybackMediaPath = f.absolutePath
            } else {
                activePinnedPlaybackMediaPath = f.absolutePath
            }
            f
        } else {
            if (isPreload) {
                preloadedPinnedPlaybackMediaPath = null
            } else {
                activePinnedPlaybackMediaPath = null
            }
            null
        }
    }

    fun removeCachedStudioMediaFile(externalId: String): Boolean = synchronized(studioMediaLock) {
        val f = studioMediaFileFor(externalId)
        val path = f.absolutePath
        if (activeDecodePathCounts.containsKey(path)) {
            return@synchronized false
        }
        if (activePinnedPlaybackMediaPath == path) activePinnedPlaybackMediaPath = null
        if (preloadedPinnedPlaybackMediaPath == path) preloadedPinnedPlaybackMediaPath = null
        if (f.exists()) f.delete() else false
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

    private fun captureSnapshotLocked(st: StudioUiState): TransitionConfigSnapshot =
        currentSnapshot(st)

    private fun computeIsDirtyLocked(st: StudioUiState): Boolean =
        initialConfigSnapshot?.let { captureSnapshotLocked(st) != it } ?: undoStack.isNotEmpty()

    private fun clearPendingAutoOrSavedLocked() {
        pendingSavedTransitionEntity = null
        pendingSavedEdgeKey = null
        pendingAutoReevalEdgeKey = null
    }

    internal fun normalizeStateForBuffers(
        cur: StudioUiState,
        bufA: DecodedDeckBuffer?,
        bufB: DecodedDeckBuffer?
    ): StudioUiState {
        val barAvailability = TransitionCurveMath.evaluateBarAvailability(cur, bufA, bufB)
        val allowed = barAvailability.allowedBars
        val clampedBars = if (cur.transitionBars in allowed) {
            cur.transitionBars
        } else {
            allowed.filter { it <= cur.transitionBars }.maxOrNull() ?: allowed.first()
        }
        val durAMs = resolvePreferredDurationMs(bufA?.sourceDurationMs ?: 0L, bufA?.track?.durationMs ?: 0L, cur.deckATrack?.durationMs ?: 0L, bufA?.durationMs ?: 0L)
        val durBMs = resolvePreferredDurationMs(bufB?.sourceDurationMs ?: 0L, bufB?.track?.durationMs ?: 0L, cur.deckBTrack?.durationMs ?: 0L, bufB?.durationMs ?: 0L)
        val decodedAMs = bufA?.durationMs?.takeIf { it > 0L } ?: cur.deckADecodedDurationMs.coerceAtLeast(0L)
        val decodedBMs = bufB?.durationMs?.takeIf { it > 0L } ?: cur.deckBDecodedDurationMs.coerceAtLeast(0L)
        val maxUsableA = decodedAMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val maxUsableB = decodedBMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val bpmA = cur.deckABpmTenths ?: bufA?.analysis?.estimatedBpmTenths
        val bpmB = cur.deckBBpmTenths ?: bufB?.analysis?.estimatedBpmTenths
        val bounds = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = clampedBars,
            durAMs = durAMs,
            durBMs = durBMs,
            bpmATenths = bpmA,
            bpmBTenths = bpmB,
            maxUsableZoneAMs = maxUsableA,
            maxUsableZoneBMs = maxUsableB
        )
        val effectiveMaxZone = when {
            bounds.maxScrollZoneAMs > 0L && bounds.maxScrollZoneBMs > 0L -> min(bounds.maxScrollZoneAMs, bounds.maxScrollZoneBMs)
            bounds.maxScrollZoneAMs > 0L -> bounds.maxScrollZoneAMs
            else -> bounds.maxScrollZoneBMs
        }
        val safeOffsetA = if (cur.deckAOffsetMs in bounds.deckAMinOffsetMs..0L) {
            cur.deckAOffsetMs
        } else {
            TransitionCurveMath.snapOffsetToBeatGridMs(cur.deckAOffsetMs, bpmA, bounds.deckAMinOffsetMs, 0L)
        }
        val safeOffsetB = if (cur.deckBOffsetMs in 0L..bounds.deckBMaxOffsetMs) {
            cur.deckBOffsetMs
        } else {
            TransitionCurveMath.snapOffsetToBeatGridMs(cur.deckBOffsetMs, bpmB, 0L, bounds.deckBMaxOffsetMs)
        }
        val safeLoop = TransitionCurveMath.sanitizeLoopingStyle(
            style = cur.loopingStyle,
            transitionBars = clampedBars,
            loopTarget = cur.loopTarget,
            bpmATenths = bpmA,
            bpmBTenths = bpmB
        )
        val conflict = TransitionCurveMath.computeFilterEqConflictWarning(cur.eqStyle, cur.filterStyle)
        val safeMid = (if (cur.customVolumeMidpoint.isFinite()) cur.customVolumeMidpoint else 0.5f).coerceIn(0.2f, 0.8f)
        val safeFloorB = (if (cur.customVolumeFloorB.isFinite()) cur.customVolumeFloorB else 0f).coerceIn(0f, 0.35f)
        val safeEqSwap = (if (cur.customEqSwapPos.isFinite()) cur.customEqSwapPos else 0.5f).coerceIn(0.25f, 0.75f)
        val safeFilterInt = (if (cur.customFilterIntensity.isFinite()) cur.customFilterIntensity else 1f).coerceIn(0.2f, 1f)
        val safeEffectMix = (if (cur.customEffectMix.isFinite()) cur.customEffectMix else 0.65f).coerceIn(0.15f, 1f)
        val safePlayhead = (if (cur.playheadFraction.isFinite()) cur.playheadFraction else 0f).coerceIn(0f, 1f)
        val safeCrossfader = (if (cur.crossfaderPos.isFinite()) cur.crossfaderPos else 0f).coerceIn(0f, 1f)
        return cur.copy(
            transitionBars = clampedBars,
            loopingStyle = safeLoop,
            customVolumeMidpoint = safeMid,
            customVolumeFloorB = safeFloorB,
            customEqSwapPos = safeEqSwap,
            customFilterIntensity = safeFilterInt,
            customEffectMix = safeEffectMix,
            playheadFraction = safePlayhead,
            crossfaderPos = safeCrossfader,
            deckAOffsetMs = safeOffsetA,
            deckBOffsetMs = safeOffsetB,
            allowedBars = allowed,
            deckAMinOffsetMs = bounds.deckAMinOffsetMs,
            deckBMaxOffsetMs = bounds.deckBMaxOffsetMs,
            transitionWindowMs = bounds.windowMs,
            filterEqConflictWarning = conflict,
            deckADecodedDurationMs = decodedAMs,
            deckBDecodedDurationMs = decodedBMs,
            effectiveMaxZoneMs = effectiveMaxZone,
            maxTransitionWindowMs = bounds.maxTransitionWindowMs,
            maxScrollZoneAMs = bounds.maxScrollZoneAMs,
            maxScrollZoneBMs = bounds.maxScrollZoneBMs,
            targetMaxScrollZoneAMs = bounds.targetMaxScrollZoneAMs,
            targetMaxScrollZoneBMs = bounds.targetMaxScrollZoneBMs,
            barLockReason = barAvailability.lockReason,
            beatmatchAvailable = barAvailability.beatmatchAvailable,
            beatmatchAdvisory = barAvailability.beatmatchAdvisory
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
                canRedo = redoStack.isNotEmpty(),
                isDirty = computeIsDirtyLocked(normalizedState)
            )
        }
    }

    fun applyTransitionEntity(entity: PlaylistTransitionEntity?) {
        if (entity == null) {
            synchronized(playbackLock) {
                val autoSnap = TransitionCurveMath.presetDefaults(TransitionPreset.AUTO, _state.value).copy(
                    deckAOffsetMs = 0L,
                    deckBOffsetMs = 0L
                )
                applySnapshotWithHistory(autoSnap, recordHistory = false)
                initialConfigSnapshot = captureSnapshotLocked(_state.value)
                _state.value = _state.value.copy(isDirty = false)
            }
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
        fun safeFloat(v: Float, fallback: Float, minV: Float, maxV: Float): Float =
            (if (v.isFinite()) v else fallback).coerceIn(minV, maxV)
        synchronized(playbackLock) {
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
                    customVolumeMidpoint = safeFloat(entity.customVolumeMidpoint, 0.5f, 0.2f, 0.8f),
                    customVolumeFloorB = safeFloat(entity.customVolumeFloorB, 0f, 0f, 0.35f),
                    customEqSwapPos = safeFloat(entity.customEqSwapPos, 0.5f, 0.25f, 0.75f),
                    customFilterIntensity = safeFloat(entity.customFilterIntensity, 1f, 0.2f, 1f),
                    customEffectMix = safeFloat(entity.customEffectMix, 0.65f, 0.15f, 1f),
                    deckAOffsetMs = entity.deckAOffsetMs,
                    deckBOffsetMs = entity.deckBOffsetMs
                ),
                recordHistory = false
            )
            initialConfigSnapshot = captureSnapshotLocked(_state.value)
            _state.value = _state.value.copy(isDirty = false)
        }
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
        fun safeFloat(v: Float, fallback: Float, minV: Float, maxV: Float): Float =
            (if (v.isFinite()) v else fallback).coerceIn(minV, maxV)
        return PlaylistTransitionEntity(
            id = MixTransitionKeys.legacyEntityId(playlistId, fromTrackId, toTrackId),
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
            customVolumeMidpoint = safeFloat(st.customVolumeMidpoint, 0.5f, 0.2f, 0.8f),
            customVolumeFloorB = safeFloat(st.customVolumeFloorB, 0f, 0f, 0.35f),
            customEqSwapPos = safeFloat(st.customEqSwapPos, 0.5f, 0.25f, 0.75f),
            customFilterIntensity = safeFloat(st.customFilterIntensity, 1f, 0.2f, 1f),
            customEffectMix = safeFloat(st.customEffectMix, 0.65f, 0.15f, 1f),
            isCustom = isCustom || effectivePreset != TransitionPreset.AUTO,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun undo() {
        val frac: Float
        val playing: Boolean
        synchronized(playbackLock) {
            val prev = undoStack.removeLastOrNull() ?: return
            clearPendingAutoOrSavedLocked()
            redoStack.addLast(currentSnapshot())
            applySnapshotWithHistory(prev, recordHistory = false)
            preferredDeckAOffsetMs = _state.value.deckAOffsetMs
            preferredDeckBOffsetMs = _state.value.deckBOffsetMs
            frac = _state.value.playheadFraction
            playing = _state.value.isPlaying
        }
        if (playing) {
            pendingSeekFraction.set(frac)
        } else {
            positionDecksForTransitionFraction(frac)
            val posAMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE
            val posBMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE
            _state.update { it.copy(deckAPositionMs = posAMs, deckBPositionMs = posBMs) }
            _playheadState.update { it.copy(deckAPositionMs = posAMs, deckBPositionMs = posBMs) }
        }
    }

    fun redo() {
        val frac: Float
        val playing: Boolean
        synchronized(playbackLock) {
            val next = redoStack.removeLastOrNull() ?: return
            clearPendingAutoOrSavedLocked()
            undoStack.addLast(currentSnapshot())
            applySnapshotWithHistory(next, recordHistory = false)
            preferredDeckAOffsetMs = _state.value.deckAOffsetMs
            preferredDeckBOffsetMs = _state.value.deckBOffsetMs
            frac = _state.value.playheadFraction
            playing = _state.value.isPlaying
        }
        if (playing) {
            pendingSeekFraction.set(frac)
        } else {
            positionDecksForTransitionFraction(frac)
            val posAMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE
            val posBMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE
            _state.update { it.copy(deckAPositionMs = posAMs, deckBPositionMs = posBMs) }
            _playheadState.update { it.copy(deckAPositionMs = posAMs, deckBPositionMs = posBMs) }
        }
    }

    fun setPreviewLoopEnabled(enabled: Boolean) {
        _state.update { it.copy(previewLoopEnabled = enabled) }
    }

    private fun requestPreviewRestartFromLeadInLocked(prevState: StudioUiState) {
        if (prevState.isPlaying) {
            // Capture OLD preset BEFORE mutating _state so 22 ms fade-out never bursts the new preset
            pendingFadeOutState.compareAndSet(null, prevState)
            restartSeq.incrementAndGet()
            _state.update { it.copy(playheadFraction = 0f, crossfaderPos = 0f) }
            _playheadState.update { it.copy(playheadFraction = 0f) }
        }
    }

    fun selectPreset(preset: TransitionPreset) {
        val wasPlaying: Boolean
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            val prevState = _state.value
            wasPlaying = prevState.isPlaying
            val snap = TransitionCurveMath.presetDefaults(preset, prevState).copy(
                deckAOffsetMs = prevState.deckAOffsetMs,
                deckBOffsetMs = prevState.deckBOffsetMs
            )
            requestPreviewRestartFromLeadInLocked(prevState)
            applySnapshotWithHistory(snap)
        }
        if (!wasPlaying && previewContinuousMode) {
            onPreviewRestartRequested?.invoke()
        }
    }

    fun applyPreset(preset: TransitionPreset) {
        selectPreset(preset)
    }

    fun setTransitionBars(bars: Int) {
        if (bars !in TransitionCurveMath.ALL_BAR_OPTIONS) return
        val frac: Float
        val playing: Boolean
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            val cur = _state.value
            val allowed = TransitionCurveMath.allowedTransitionBars(cur, deckABuffer, deckBBuffer)
            val clampedBars = if (bars in allowed) {
                bars
            } else {
                allowed.filter { it <= bars }.maxOrNull() ?: allowed.first()
            }
            // Preserve last user-preferred valid offset across 2 -> 16 -> 2 bar switches
            val prefA = preferredDeckAOffsetMs ?: cur.deckAOffsetMs
            val prefB = preferredDeckBOffsetMs ?: cur.deckBOffsetMs
            preferredDeckAOffsetMs = prefA
            preferredDeckBOffsetMs = prefB

            val durAMs = resolvePreferredDurationMs(deckABuffer?.sourceDurationMs ?: 0L, deckABuffer?.track?.durationMs ?: 0L, cur.deckATrack?.durationMs ?: 0L, deckABuffer?.durationMs ?: 0L)
            val durBMs = resolvePreferredDurationMs(deckBBuffer?.sourceDurationMs ?: 0L, deckBBuffer?.track?.durationMs ?: 0L, cur.deckBTrack?.durationMs ?: 0L, deckBBuffer?.durationMs ?: 0L)
            val maxUsableA = deckABuffer?.durationMs?.takeIf { it > 0L } ?: cur.deckADecodedDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
            val maxUsableB = deckBBuffer?.durationMs?.takeIf { it > 0L } ?: cur.deckBDecodedDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
            val bpmA = cur.deckABpmTenths ?: deckABuffer?.analysis?.estimatedBpmTenths
            val bpmB = cur.deckBBpmTenths ?: deckBBuffer?.analysis?.estimatedBpmTenths
            val nextBounds = TransitionCurveMath.computeDeckOffsetBoundsMs(
                bars = clampedBars,
                durAMs = durAMs,
                durBMs = durBMs,
                bpmATenths = bpmA,
                bpmBTenths = bpmB,
                maxUsableZoneAMs = maxUsableA,
                maxUsableZoneBMs = maxUsableB
            )
            val restoredA = if (prefA in nextBounds.deckAMinOffsetMs..0L) {
                prefA
            } else {
                TransitionCurveMath.snapOffsetToBeatGridMs(prefA, bpmA, nextBounds.deckAMinOffsetMs, 0L)
            }
            val restoredB = if (prefB in 0L..nextBounds.deckBMaxOffsetMs) {
                prefB
            } else {
                TransitionCurveMath.snapOffsetToBeatGridMs(prefB, bpmB, 0L, nextBounds.deckBMaxOffsetMs)
            }
            requestPreviewRestartFromLeadInLocked(cur)
            applySnapshotWithHistory(
                currentSnapshot(cur).copy(
                    transitionBars = clampedBars,
                    deckAOffsetMs = restoredA,
                    deckBOffsetMs = restoredB
                )
            )
            frac = _state.value.playheadFraction
            playing = cur.isPlaying
        }
        if (!playing) {
            positionDecksForTransitionFraction(frac)
            if (previewContinuousMode) {
                onPreviewRestartRequested?.invoke()
            }
        }
    }

    fun cycleTransitionBars() {
        val options = TransitionCurveMath.allowedTransitionBars(_state.value, deckABuffer, deckBBuffer)
        val idx = options.indexOf(_state.value.transitionBars)
        setTransitionBars(options[(idx + 1) % options.size])
    }

    fun selectVolumeStyle(style: VolumeTransitionStyle) {
        val wasPlaying: Boolean
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            val prev = _state.value
            wasPlaying = prev.isPlaying
            requestPreviewRestartFromLeadInLocked(prev)
            applySnapshotWithHistory(currentSnapshot(prev).copy(preset = TransitionPreset.CUSTOM, volumeStyle = style))
        }
        if (!wasPlaying && previewContinuousMode) onPreviewRestartRequested?.invoke()
    }

    fun selectBassStyle(style: BassSwapStyle) {
        val wasPlaying: Boolean
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            val prev = _state.value
            wasPlaying = prev.isPlaying
            requestPreviewRestartFromLeadInLocked(prev)
            applySnapshotWithHistory(currentSnapshot(prev).copy(preset = TransitionPreset.CUSTOM, bassStyle = style))
        }
        if (!wasPlaying && previewContinuousMode) onPreviewRestartRequested?.invoke()
    }

    fun selectEqStyle(style: EqTransitionStyle) {
        val wasPlaying: Boolean
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            val prev = _state.value
            wasPlaying = prev.isPlaying
            requestPreviewRestartFromLeadInLocked(prev)
            applySnapshotWithHistory(currentSnapshot(prev).copy(preset = TransitionPreset.CUSTOM, eqStyle = style))
        }
        if (!wasPlaying && previewContinuousMode) onPreviewRestartRequested?.invoke()
    }

    fun selectFilterStyle(style: FilterTransitionStyle) {
        val wasPlaying: Boolean
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            val prev = _state.value
            wasPlaying = prev.isPlaying
            requestPreviewRestartFromLeadInLocked(prev)
            applySnapshotWithHistory(currentSnapshot(prev).copy(preset = TransitionPreset.CUSTOM, filterStyle = style))
        }
        if (!wasPlaying && previewContinuousMode) onPreviewRestartRequested?.invoke()
    }

    fun selectEffectStyle(style: EffectTransitionStyle) {
        val wasPlaying: Boolean
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            val prev = _state.value
            wasPlaying = prev.isPlaying
            requestPreviewRestartFromLeadInLocked(prev)
            applySnapshotWithHistory(currentSnapshot(prev).copy(preset = TransitionPreset.CUSTOM, effectStyle = style))
        }
        if (style == EffectTransitionStyle.NONE) {
            pendingFxFlush.set(true)
        }
        if (!wasPlaying && previewContinuousMode) onPreviewRestartRequested?.invoke()
    }

    fun selectLoopingStyle(style: LoopingTransitionStyle) {
        val wasPlaying: Boolean
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            val prev = _state.value
            wasPlaying = prev.isPlaying
            requestPreviewRestartFromLeadInLocked(prev)
            applySnapshotWithHistory(currentSnapshot(prev).copy(preset = TransitionPreset.CUSTOM, loopingStyle = style))
        }
        if (!wasPlaying && previewContinuousMode) onPreviewRestartRequested?.invoke()
    }

    fun selectLoopTarget(target: LoopTarget) {
        val wasPlaying: Boolean
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            val prev = _state.value
            wasPlaying = prev.isPlaying
            requestPreviewRestartFromLeadInLocked(prev)
            applySnapshotWithHistory(currentSnapshot(prev).copy(preset = TransitionPreset.CUSTOM, loopTarget = target))
        }
        if (!wasPlaying && previewContinuousMode) onPreviewRestartRequested?.invoke()
    }

    fun setBeatmatchingEnabled(enabled: Boolean) {
        val wasPlaying: Boolean
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            val prev = _state.value
            wasPlaying = prev.isPlaying
            requestPreviewRestartFromLeadInLocked(prev)
            applySnapshotWithHistory(currentSnapshot(prev).copy(beatmatchingEnabled = enabled))
        }
        if (!wasPlaying && previewContinuousMode) onPreviewRestartRequested?.invoke()
    }

    fun setCustomVolumeMidpoint(midpoint: Float) {
        synchronized(playbackLock) { clearPendingAutoOrSavedLocked() }
        val safe = (if (midpoint.isFinite()) midpoint else 0.5f).coerceIn(0.2f, 0.8f)
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customVolumeMidpoint = safe
            )
        )
    }

    fun setCustomVolumeFloorB(floor: Float) {
        synchronized(playbackLock) { clearPendingAutoOrSavedLocked() }
        val safe = (if (floor.isFinite()) floor else 0f).coerceIn(0f, 0.35f)
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customVolumeFloorB = safe
            )
        )
    }

    fun setCustomEqSwapPos(pos: Float) {
        synchronized(playbackLock) { clearPendingAutoOrSavedLocked() }
        val safe = (if (pos.isFinite()) pos else 0.5f).coerceIn(0.25f, 0.75f)
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customEqSwapPos = safe
            )
        )
    }

    fun setCustomFilterIntensity(intensity: Float) {
        synchronized(playbackLock) { clearPendingAutoOrSavedLocked() }
        val safe = (if (intensity.isFinite()) intensity else 1f).coerceIn(0.2f, 1.0f)
        applySnapshotWithHistory(
            currentSnapshot().copy(
                preset = TransitionPreset.CUSTOM,
                customFilterIntensity = safe
            )
        )
    }

    fun setCustomEffectMix(mix: Float) {
        synchronized(playbackLock) { clearPendingAutoOrSavedLocked() }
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
        val durAMs = resolvePreferredDurationMs(deckABuffer?.sourceDurationMs ?: 0L, deckABuffer?.track?.durationMs ?: 0L, st.deckATrack?.durationMs ?: 0L, deckABuffer?.durationMs ?: 0L)
        val durBMs = resolvePreferredDurationMs(deckBBuffer?.sourceDurationMs ?: 0L, deckBBuffer?.track?.durationMs ?: 0L, st.deckBTrack?.durationMs ?: 0L, deckBBuffer?.durationMs ?: 0L)
        val maxUsableA = deckABuffer?.durationMs?.takeIf { it > 0L } ?: st.deckADecodedDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val maxUsableB = deckBBuffer?.durationMs?.takeIf { it > 0L } ?: st.deckBDecodedDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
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
        val prevOffset = if (isDeckA) st.deckAOffsetMs else st.deckBOffsetMs
        if (snappedOffset == prevOffset) {
            // Zero-delta drag commit: keep current playhead/position without forcing a hard reset
            if (resumeIfWasPlaying) {
                startPlayback()
            }
            return
        }
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            if (isDeckA) {
                preferredDeckAOffsetMs = snappedOffset
            } else {
                preferredDeckBOffsetMs = snappedOffset
            }
        }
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
        } else if (previewContinuousMode) {
            onPreviewRestartRequested?.invoke()
        }
    }

    fun shiftDeckOffset(isDeckA: Boolean, deltaMs: Long) {
        val st = _state.value
        val durAMs = resolvePreferredDurationMs(deckABuffer?.sourceDurationMs ?: 0L, deckABuffer?.track?.durationMs ?: 0L, st.deckATrack?.durationMs ?: 0L, deckABuffer?.durationMs ?: 0L)
        val durBMs = resolvePreferredDurationMs(deckBBuffer?.sourceDurationMs ?: 0L, deckBBuffer?.track?.durationMs ?: 0L, st.deckBTrack?.durationMs ?: 0L, deckBBuffer?.durationMs ?: 0L)
        val maxUsableA = deckABuffer?.durationMs?.takeIf { it > 0L } ?: st.deckADecodedDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val maxUsableB = deckBBuffer?.durationMs?.takeIf { it > 0L } ?: st.deckBDecodedDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val bpmA = st.deckABpmTenths ?: deckABuffer?.analysis?.estimatedBpmTenths
        val bpmB = st.deckBBpmTenths ?: deckBBuffer?.analysis?.estimatedBpmTenths
        val bounds = TransitionCurveMath.computeDeckOffsetBoundsMs(
            bars = st.transitionBars,
            durAMs = durAMs,
            durBMs = durBMs,
            bpmATenths = bpmA,
            bpmBTenths = bpmB,
            maxUsableZoneAMs = maxUsableA,
            maxUsableZoneBMs = maxUsableB
        )
        val snap = currentSnapshot(st)
        val updated = if (isDeckA) {
            val snapped = TransitionCurveMath.snapOffsetToBeatGridMs(
                rawMs = st.deckAOffsetMs + deltaMs,
                bpmTenths = bpmA,
                minMs = bounds.deckAMinOffsetMs,
                maxMs = 0L
            )
            synchronized(playbackLock) {
                clearPendingAutoOrSavedLocked()
                preferredDeckAOffsetMs = snapped
            }
            snap.copy(deckAOffsetMs = snapped)
        } else {
            val snapped = TransitionCurveMath.snapOffsetToBeatGridMs(
                rawMs = st.deckBOffsetMs + deltaMs,
                bpmTenths = bpmB,
                minMs = 0L,
                maxMs = bounds.deckBMaxOffsetMs
            )
            synchronized(playbackLock) {
                clearPendingAutoOrSavedLocked()
                preferredDeckBOffsetMs = snapped
            }
            snap.copy(deckBOffsetMs = snapped)
        }
        val wasPlaying: Boolean
        synchronized(playbackLock) {
            wasPlaying = _state.value.isPlaying
            requestPreviewRestartFromLeadInLocked(_state.value)
            applySnapshotWithHistory(updated)
        }
        val frac = _state.value.playheadFraction
        if (!wasPlaying) {
            positionDecksForTransitionFraction(frac)
            if (previewContinuousMode) onPreviewRestartRequested?.invoke()
        }
    }

    fun resetDeckOffsets() {
        val st = _state.value
        val wasPlaying: Boolean
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            preferredDeckAOffsetMs = 0L
            preferredDeckBOffsetMs = 0L
            wasPlaying = st.isPlaying
            requestPreviewRestartFromLeadInLocked(st)
            applySnapshotWithHistory(currentSnapshot(st).copy(deckAOffsetMs = 0L, deckBOffsetMs = 0L))
        }
        val frac = _state.value.playheadFraction
        if (!wasPlaying) {
            positionDecksForTransitionFraction(frac)
            if (previewContinuousMode) onPreviewRestartRequested?.invoke()
        }
    }

    fun resetTransition() {
        stopPlayback()
        synchronized(playbackLock) {
            clearPendingAutoOrSavedLocked()
            preferredDeckAOffsetMs = 0L
            preferredDeckBOffsetMs = 0L
            undoStack.clear()
            redoStack.clear()
            pendingSeekFraction.set(null)
            pendingFadeOutState.set(null)
        }
        val def = TransitionCurveMath.presetDefaults(TransitionPreset.RISE, _state.value.copy(transitionBars = 8))
            .copy(deckAOffsetMs = 0L, deckBOffsetMs = 0L)
        applySnapshotWithHistory(def, recordHistory = false)
        _state.update { it.copy(playheadFraction = 0f, crossfaderPos = 0f, errorMessage = null) }
        _playheadState.update { it.copy(isPlaying = false, playheadFraction = 0f) }
        positionDecksForTransitionFraction(0f)
    }

    internal fun resolveEffectiveTrackDurationMs(track: TrackEntity, decoded: DecodedDeckBuffer, dbDurationMs: Long = 0L): Long =
        decoded.sourceDurationMs.takeIf { it > 0L }
            ?: track.durationMs.takeIf { it > 0L }
            ?: dbDurationMs.takeIf { it > 0L }
            ?: decoded.track.durationMs.takeIf { it > 0L }
            ?: decoded.durationMs

    private fun resolveTrackWithDecoded(
        track: TrackEntity,
        decoded: DecodedDeckBuffer,
        dbDurationMs: Long = 0L
    ): TrackEntity {
        val resolvedDurMs = resolveEffectiveTrackDurationMs(track, decoded, dbDurationMs)
        return track.copy(
            durationMs = if (resolvedDurMs > 0L) resolvedDurMs else track.durationMs,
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
        region: String = "ID",
        autoPlay: Boolean = false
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

        val cachedBufA = getCachedDeckBuffer(fromTrack.id, isDeckA = true)
        val cachedBufB = getCachedDeckBuffer(toTrack.id, isDeckA = false)
        val metaA: CachedTrackMeta?
        val metaB: CachedTrackMeta?
        synchronized(cacheLock) {
            metaA = deckMetaCache[MixTransitionKeys.deckCacheKey(fromTrack.id, isDeckA = true)]
            metaB = deckMetaCache[MixTransitionKeys.deckCacheKey(toTrack.id, isDeckA = false)]
        }

        val resolvedTrackA = when {
            cachedBufA != null -> resolveTrackWithDecoded(fromTrack, cachedBufA)
            metaA != null -> fromTrack.copy(
                durationMs = resolvePreferredDurationMs(
                    sourceDurationMs = metaA.sourceDurationMs,
                    trackDurationMs = fromTrack.durationMs,
                    decodedDurationMs = metaA.durationMs
                ),
                bpmTenths = metaA.bpmTenths,
                camelotKey = metaA.keyLabel
            )
            else -> fromTrack
        }
        val resolvedTrackB = when {
            cachedBufB != null -> resolveTrackWithDecoded(toTrack, cachedBufB)
            metaB != null -> toTrack.copy(
                durationMs = resolvePreferredDurationMs(
                    sourceDurationMs = metaB.sourceDurationMs,
                    trackDurationMs = toTrack.durationMs,
                    decodedDurationMs = metaB.durationMs
                ),
                bpmTenths = metaB.bpmTenths,
                camelotKey = metaB.keyLabel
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
            preferredDeckAOffsetMs = savedEntity?.deckAOffsetMs ?: 0L
            preferredDeckBOffsetMs = savedEntity?.deckBOffsetMs ?: 0L
            if (savedEntity != null) {
                pendingSavedTransitionEntity = savedEntity
                pendingSavedEdgeKey = edgeKey
                pendingAutoReevalEdgeKey = if (savedEntity.presetName == TransitionPreset.AUTO.name) edgeKey else null
            } else {
                pendingSavedTransitionEntity = null
                pendingSavedEdgeKey = null
                pendingAutoReevalEdgeKey = edgeKey
            }
            previewContinuousMode = autoPlay
            pendingAutoPlayEdgeKey = if (autoPlay && (cachedBufA == null || cachedBufB == null)) edgeKey else null
            val cur = _state.value
            _state.value = normalizeStateForBuffers(
                cur.copy(
                    activeEdgeKey = edgeKey,
                    deckATrack = resolvedTrackA,
                    deckBTrack = resolvedTrackB,
                    deckABpmTenths = cachedBufA?.analysis?.estimatedBpmTenths ?: metaA?.bpmTenths ?: fromTrack.bpmTenths,
                    deckBBpmTenths = cachedBufB?.analysis?.estimatedBpmTenths ?: metaB?.bpmTenths ?: toTrack.bpmTenths,
                    deckAKeyLabel = cachedBufA?.keyLabel ?: metaA?.keyLabel ?: fromTrack.camelotKey.orEmpty(),
                    deckBKeyLabel = cachedBufB?.keyLabel ?: metaB?.keyLabel ?: toTrack.camelotKey.orEmpty(),
                    deckAWaveform = cachedBufA?.waveformPeaks ?: metaA?.waveformPeaks ?: emptyList(),
                    deckBWaveform = cachedBufB?.waveformPeaks ?: metaB?.waveformPeaks ?: emptyList(),
                    deckADecodedDurationMs = cachedBufA?.durationMs ?: metaA?.durationMs ?: 0L,
                    deckBDecodedDurationMs = cachedBufB?.durationMs ?: metaB?.durationMs ?: 0L,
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
            if (cachedBufA != null && cachedBufB != null) {
                applyPendingPostDecodeStateLocked(edgeKey)
            } else {
                _state.value = _state.value.copy(isDirty = false)
            }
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
            if (autoPlay) {
                startPlayback(withLeadIn = true)
            }
            return
        }

        // Decode Deck A and Deck B in parallel so Studio opens nearly 2x faster and Deck B never stalls behind Deck A.
        val job = scope.launch {
            coroutineScope {
                if (cachedBufA == null) {
                    launch {
                        try {
                            if (metaA == null) {
                                val diskMetaA = withContext(Dispatchers.IO) {
                                    loadMetaFromDisk(fromTrack.id, isDeckA = true)
                                }
                                if (diskMetaA != null && pairSessionSeq.get() == sessionSeq && deckALoadSeq.get() == reqSeqA) {
                                    synchronized(playbackLock) {
                                        if (pairSessionSeq.get() == sessionSeq && deckALoadSeq.get() == reqSeqA && deckABuffer == null) {
                                            val cur = _state.value
                                            if (cur.activeEdgeKey == edgeKey) {
                                                _state.value = cur.copy(
                                                    deckATrack = (cur.deckATrack ?: fromTrack).copy(
                                                        durationMs = resolvePreferredDurationMs(
                                                            sourceDurationMs = diskMetaA.sourceDurationMs,
                                                            trackDurationMs = fromTrack.durationMs,
                                                            decodedDurationMs = diskMetaA.durationMs
                                                        ),
                                                        bpmTenths = diskMetaA.bpmTenths,
                                                        camelotKey = diskMetaA.keyLabel
                                                    ),
                                                    deckABpmTenths = diskMetaA.bpmTenths,
                                                    deckAKeyLabel = diskMetaA.keyLabel,
                                                    deckAWaveform = diskMetaA.waveformPeaks,
                                                    deckADecodedDurationMs = diskMetaA.durationMs
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            val freshA = decodeTrackToBuffer(
                                isDeckA = true,
                                track = fromTrack,
                                shouldCancel = { pairSessionSeq.get() != sessionSeq || deckALoadSeq.get() != reqSeqA },
                                region = region
                            )
                            if (pairSessionSeq.get() != sessionSeq || deckALoadSeq.get() != reqSeqA) return@launch
                            val outroCompleteA = freshA.outroReachedEof || freshA.sourceDurationMs <= 65_000L
                            if (outroCompleteA) {
                                cacheDecodedBuffer(fromTrack.id, isDeckA = true, buf = freshA)
                                saveMetaToDisk(fromTrack.id, isDeckA = true, buf = freshA)
                            }
                            val finalTrackA = resolveTrackWithDecoded(fromTrack, freshA)
                            if (outroCompleteA) {
                                try {
                                    dao.updateTrackBpmAndKey(fromTrack.id, freshA.analysis.estimatedBpmTenths, freshA.keyLabel)
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (_: Throwable) {
                                }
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
                                            deckADecodedDurationMs = freshA.durationMs,
                                            deckALoading = false,
                                            errorMessage = null
                                        ),
                                        freshA,
                                        deckBBuffer
                                    )
                                    if (deckBBuffer != null) {
                                        applyPendingPostDecodeStateLocked(edgeKey)
                                    }
                                    positionDecksForTransitionFraction(_state.value.playheadFraction)
                                    _state.value = _state.value.copy(
                                        deckAPositionMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE,
                                        deckBPositionMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE
                                    )
                                    val shouldStartAuto = deckBBuffer != null && pendingAutoPlayEdgeKey == edgeKey
                                    if (shouldStartAuto) {
                                        pendingAutoPlayEdgeKey = null
                                    }
                                    shouldStartAuto
                                } else {
                                    false
                                }
                            }.let { shouldStartAuto ->
                                if (shouldStartAuto) {
                                    startPlayback(withLeadIn = true)
                                }
                            }
                        } catch (ce: CancellationException) {
                            if (deckALoadSeq.get() == reqSeqA) {
                                _state.update { cur -> if (cur.activeEdgeKey == edgeKey) cur.copy(deckALoading = false) else cur }
                            }
                            throw ce
                        } catch (err: Throwable) {
                            if (pairSessionSeq.get() != sessionSeq || deckALoadSeq.get() != reqSeqA) return@launch
                            _state.update { cur ->
                                if (cur.activeEdgeKey != edgeKey) cur else cur.copy(
                                    deckALoading = false,
                                    errorMessage = "Gagal memuat Deck A: ${err.message ?: "Error tidak diketahui"}"
                                )
                            }
                        } finally {
                            if (deckALoadSeq.get() == reqSeqA) {
                                _state.update { cur -> if (cur.activeEdgeKey == edgeKey && cur.deckALoading) cur.copy(deckALoading = false) else cur }
                            }
                        }
                    }
                }
                if (cachedBufB == null) {
                    launch {
                        try {
                            if (metaB == null) {
                                val diskMetaB = withContext(Dispatchers.IO) {
                                    loadMetaFromDisk(toTrack.id, isDeckA = false)
                                }
                                if (diskMetaB != null && pairSessionSeq.get() == sessionSeq && deckBLoadSeq.get() == reqSeqB) {
                                    synchronized(playbackLock) {
                                        if (pairSessionSeq.get() == sessionSeq && deckBLoadSeq.get() == reqSeqB && deckBBuffer == null) {
                                            val cur = _state.value
                                            if (cur.activeEdgeKey == edgeKey) {
                                                _state.value = cur.copy(
                                                    deckBTrack = (cur.deckBTrack ?: toTrack).copy(
                                                        durationMs = resolvePreferredDurationMs(
                                                            sourceDurationMs = diskMetaB.sourceDurationMs,
                                                            trackDurationMs = toTrack.durationMs,
                                                            decodedDurationMs = diskMetaB.durationMs
                                                        ),
                                                        bpmTenths = diskMetaB.bpmTenths,
                                                        camelotKey = diskMetaB.keyLabel
                                                    ),
                                                    deckBBpmTenths = diskMetaB.bpmTenths,
                                                    deckBKeyLabel = diskMetaB.keyLabel,
                                                    deckBWaveform = diskMetaB.waveformPeaks,
                                                    deckBDecodedDurationMs = diskMetaB.durationMs
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            val freshB = decodeTrackToBuffer(
                                isDeckA = false,
                                track = toTrack,
                                shouldCancel = { pairSessionSeq.get() != sessionSeq || deckBLoadSeq.get() != reqSeqB },
                                region = region
                            )
                            if (pairSessionSeq.get() != sessionSeq || deckBLoadSeq.get() != reqSeqB) return@launch
                            cacheDecodedBuffer(toTrack.id, isDeckA = false, buf = freshB)
                            saveMetaToDisk(toTrack.id, isDeckA = false, buf = freshB)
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
                                            deckBDecodedDurationMs = freshB.durationMs,
                                            deckBLoading = false,
                                            errorMessage = null
                                        ),
                                        deckABuffer,
                                        freshB
                                    )
                                    if (deckABuffer != null) {
                                        applyPendingPostDecodeStateLocked(edgeKey)
                                    }
                                    positionDecksForTransitionFraction(_state.value.playheadFraction)
                                    _state.value = _state.value.copy(
                                        deckAPositionMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE,
                                        deckBPositionMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE
                                    )
                                    val shouldStartAuto = deckABuffer != null && pendingAutoPlayEdgeKey == edgeKey
                                    if (shouldStartAuto) {
                                        pendingAutoPlayEdgeKey = null
                                    }
                                    shouldStartAuto
                                } else {
                                    false
                                }
                            }.let { shouldStartAuto ->
                                if (shouldStartAuto) {
                                    startPlayback(withLeadIn = true)
                                }
                            }
                        } catch (ce: CancellationException) {
                            if (deckBLoadSeq.get() == reqSeqB) {
                                _state.update { cur -> if (cur.activeEdgeKey == edgeKey) cur.copy(deckBLoading = false) else cur }
                            }
                            throw ce
                        } catch (err: Throwable) {
                            if (pairSessionSeq.get() != sessionSeq || deckBLoadSeq.get() != reqSeqB) return@launch
                            _state.update { cur ->
                                if (cur.activeEdgeKey != edgeKey) cur else cur.copy(
                                    deckBLoading = false,
                                    errorMessage = "Gagal memuat Deck B: ${err.message ?: "Error tidak diketahui"}"
                                )
                            }
                        } finally {
                            if (deckBLoadSeq.get() == reqSeqB) {
                                _state.update { cur -> if (cur.activeEdgeKey == edgeKey && cur.deckBLoading) cur.copy(deckBLoading = false) else cur }
                            }
                        }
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

    private fun applyPendingPostDecodeStateLocked(edgeKey: MixEdgeKey) {
        val saved = if (pendingSavedEdgeKey == edgeKey) pendingSavedTransitionEntity else null
        val shouldAutoReeval = pendingAutoReevalEdgeKey == edgeKey
        clearPendingAutoOrSavedLocked()
        if (saved != null) {
            // Re-apply full saved settings now that real BPM & decoded durations are available
            applyTransitionEntity(saved)
            preferredDeckAOffsetMs = _state.value.deckAOffsetMs
            preferredDeckBOffsetMs = _state.value.deckBOffsetMs
            if (shouldAutoReeval) {
                val reeval = TransitionCurveMath.presetDefaults(TransitionPreset.AUTO, _state.value)
                    .copy(
                        deckAOffsetMs = _state.value.deckAOffsetMs,
                        deckBOffsetMs = _state.value.deckBOffsetMs
                    )
                applySnapshotWithHistory(reeval, recordHistory = false)
            }
            initialConfigSnapshot = captureSnapshotLocked(_state.value)
            _state.value = _state.value.copy(isDirty = false)
        } else if (shouldAutoReeval) {
            val reeval = TransitionCurveMath.presetDefaults(TransitionPreset.AUTO, _state.value)
                .copy(
                    deckAOffsetMs = 0L,
                    deckBOffsetMs = 0L
                )
            applySnapshotWithHistory(reeval, recordHistory = false)
            initialConfigSnapshot = captureSnapshotLocked(_state.value)
            _state.value = _state.value.copy(isDirty = false)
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
        val cachedDecoded = getCachedDeckBuffer(track.id, isDeckA)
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
                if (!isDeckA || fresh.outroReachedEof || fresh.sourceDurationMs <= 65_000L) {
                    cacheDecodedBuffer(track.id, isDeckA, fresh)
                    saveMetaToDisk(track.id, isDeckA, fresh)
                }
            }
            val latestSeq = if (isDeckA) deckALoadSeq.get() else deckBLoadSeq.get()
            if (latestSeq != reqSeq) return

            val cachedDbDurMs = if (cachedDecoded != null && track.durationMs <= 0L && cachedDecoded.sourceDurationMs <= cachedDecoded.durationMs) {
                try {
                    dao.getTrackById(track.id)?.durationMs ?: 0L
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    0L
                }
            } else {
                0L
            }
            val resolvedTrack = resolveTrackWithDecoded(track, decoded, cachedDbDurMs)
            // Persist real analyzed BPM + Camelot key only when Deck A wasn't truncated mid-song.
            val canPersistMeta = !isDeckA || decoded.outroReachedEof || decoded.sourceDurationMs <= 65_000L
            if (canPersistMeta) {
                try {
                    dao.updateTrackBpmAndKey(track.id, decoded.analysis.estimatedBpmTenths, decoded.keyLabel)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // Non-fatal metadata persistence error
                }
            }
            synchronized(playbackLock) {
                val curSeq = if (isDeckA) deckALoadSeq.get() else deckBLoadSeq.get()
                if (curSeq != reqSeq) return
                val cur = _state.value
                if (isDeckA) {
                    val trackChanged = cur.deckATrack?.id != resolvedTrack.id
                    if (trackChanged) {
                        preferredDeckAOffsetMs = 0L
                    }
                    deckABuffer = decoded
                    _state.value = normalizeStateForBuffers(
                        cur.copy(
                            deckATrack = resolvedTrack,
                            deckABpmTenths = decoded.analysis.estimatedBpmTenths,
                            deckAKeyLabel = decoded.keyLabel,
                            deckAWaveform = decoded.waveformPeaks,
                            deckADecodedDurationMs = decoded.durationMs,
                            deckAOffsetMs = if (trackChanged) 0L else cur.deckAOffsetMs,
                            deckALoading = false,
                            errorMessage = null
                        ),
                        decoded,
                        deckBBuffer
                    )
                } else {
                    val trackChanged = cur.deckBTrack?.id != resolvedTrack.id
                    if (trackChanged) {
                        preferredDeckBOffsetMs = 0L
                    }
                    deckBBuffer = decoded
                    _state.value = normalizeStateForBuffers(
                        cur.copy(
                            deckBTrack = resolvedTrack,
                            deckBBpmTenths = decoded.analysis.estimatedBpmTenths,
                            deckBKeyLabel = decoded.keyLabel,
                            deckBWaveform = decoded.waveformPeaks,
                            deckBDecodedDurationMs = decoded.durationMs,
                            deckBOffsetMs = if (trackChanged) 0L else cur.deckBOffsetMs,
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
        } finally {
            val latestSeq = if (isDeckA) deckALoadSeq.get() else deckBLoadSeq.get()
            if (latestSeq == reqSeq) {
                _state.update { cur ->
                    cur.copy(
                        deckALoading = if (isDeckA) false else cur.deckALoading,
                        deckBLoading = if (!isDeckA) false else cur.deckBLoading
                    )
                }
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
            pendingFadeOutState.set(null)
            pendingAutoPlayEdgeKey = null
            previewContinuousMode = false
            clearPendingAutoOrSavedLocked()
            preferredDeckAOffsetMs = null
            preferredDeckBOffsetMs = null
        }
        jobToCancel?.cancel()
        stopPlayback()
        positionDecksForTransitionFraction(0f)
        _state.update {
            it.copy(
                deckALoading = false,
                deckBLoading = false,
                isPlaying = false,
                playheadFraction = 0f,
                crossfaderPos = 0f
            )
        }
        _playheadState.update { it.copy(isPlaying = false, playheadFraction = 0f) }
    }

    internal fun currentRestartSeqForTest(): Long = restartSeq.get()

    internal fun peekPendingFadeOutStateForTest(): StudioUiState? = pendingFadeOutState.get()

    internal fun setPlayingStateForTest(playing: Boolean) {
        _state.update { it.copy(isPlaying = playing) }
    }

    internal fun seedDeckCacheForTest(trackId: String, buf: DecodedDeckBuffer, isDeckA: Boolean? = null) {
        if (isDeckA == null) {
            cacheDecodedBuffer(trackId, isDeckA = true, buf = buf)
            cacheDecodedBuffer(trackId, isDeckA = false, buf = buf)
        } else {
            cacheDecodedBuffer(trackId, isDeckA = isDeckA, buf = buf)
        }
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

    private fun releaseAudioTrackSafely(
        track: AudioTrack,
        releasedFlag: AtomicBoolean,
        flushFirst: Boolean = true
    ) {
        if (releasedFlag.compareAndSet(false, true)) {
            synchronized(track) {
                runCatching {
                    if (flushFirst && track.state == AudioTrack.STATE_INITIALIZED) {
                        track.pause()
                        track.flush()
                    }
                    track.release()
                }
            }
        }
    }

    private fun createPlaybackAudioTrack(): Pair<AudioTrack, Boolean>? {
        val attrs = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .build()
        val floatMinBuf = AudioTrack.getMinBufferSize(
            TARGET_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        if (floatMinBuf > 0) {
            val floatTrack = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(TARGET_SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(floatMinBuf.coerceAtLeast(4096 * 4) * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()
            if (floatTrack != null && floatTrack.state == AudioTrack.STATE_INITIALIZED) {
                return floatTrack to true
            }
            runCatching { floatTrack?.release() }
        }
        val pcm16MinBuf = AudioTrack.getMinBufferSize(
            TARGET_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (pcm16MinBuf <= 0) return null
        val pcm16Track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(TARGET_SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(pcm16MinBuf.coerceAtLeast(4096 * 2) * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()
        if (pcm16Track != null && pcm16Track.state == AudioTrack.STATE_INITIALIZED) {
            runCatching {
                Log.w("SpofyMixAudit", "audioTrackFallback encoding=PCM_16BIT")
            }
            return pcm16Track to false
        }
        runCatching { pcm16Track?.release() }
        return null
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
        stopPlaybackInternal(expectedToken = null)
    }

    private fun stopPlaybackInternal(expectedToken: Long?) {
        val threadToJoin: Thread?
        val trackToUnblock: AudioTrack?
        val capturedToken: Long
        val shouldGracefulFade: Boolean
        synchronized(playbackLock) {
            if (expectedToken != null && playTokenSeq.get() != expectedToken) {
                return
            }
            capturedToken = playTokenSeq.get()
            shouldGracefulFade = playThread?.isAlive == true && !stopRequested
            stopRequested = true
            if (expectedToken == null) {
                pendingAutoPlayEdgeKey = null
            }
            playJob?.cancel()
            playJob = null
            threadToJoin = playThread
            playThread = null
            trackToUnblock = activeAudioTrack
        }
        // Allow worker thread up to ~70 ms to finish a clean 22 ms cosine fade-out before hard pause/flush
        if (shouldGracefulFade && threadToJoin != null && Thread.currentThread() !== threadToJoin) {
            runCatching { threadToJoin.join(70L) }
        }
        if (threadToJoin == null || threadToJoin.isAlive) {
            // Hard fallback: unblock AudioTrack.WRITE_BLOCKING if worker stalled past fade-out budget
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
                runCatching { threadToJoin.join(80L) }
            }
        }
        val trackToRelease: AudioTrack?
        val releaseFlag: AtomicBoolean?
        val isStillOwner: Boolean
        synchronized(playbackLock) {
            isStillOwner = expectedToken == null || playTokenSeq.get() == capturedToken
            if (isStillOwner && (threadToJoin == null || !threadToJoin.isAlive)) {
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
        if (isStillOwner) {
            releaseAudioFocusAndNoisyReceiver(capturedToken)
            _state.update { it.copy(isPlaying = false) }
            _playheadState.update { it.copy(isPlaying = false) }
        }
    }

    internal fun computeTransitionWindowFrames(
        st: StudioUiState,
        bufA: DecodedDeckBuffer?,
        bufB: DecodedDeckBuffer?
    ): Pair<Int, Int> {
        val durAMs = resolvePreferredDurationMs(bufA?.sourceDurationMs ?: 0L, bufA?.track?.durationMs ?: 0L, st.deckATrack?.durationMs ?: 0L, bufA?.durationMs ?: 0L)
        val durBMs = resolvePreferredDurationMs(bufB?.sourceDurationMs ?: 0L, bufB?.track?.durationMs ?: 0L, st.deckBTrack?.durationMs ?: 0L, bufB?.durationMs ?: 0L)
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
            // Default window ends at durA (100% end); sliding left pulls more of Deck A's scroll zone into the box.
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
        val durAMs = resolvePreferredDurationMs(bufA?.sourceDurationMs ?: 0L, bufA?.track?.durationMs ?: 0L, st.deckATrack?.durationMs ?: 0L, bufA?.durationMs ?: 0L)
        val durBMs = resolvePreferredDurationMs(bufB?.sourceDurationMs ?: 0L, bufB?.track?.durationMs ?: 0L, st.deckBTrack?.durationMs ?: 0L, bufB?.durationMs ?: 0L)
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
        // Default window starts at 0ms (00:00); sliding right moves deeper into Deck B's scroll zone.
        val clampedOffsetMs = st.deckBOffsetMs.coerceIn(0L, bounds.deckBMaxOffsetMs)
        return ((clampedOffsetMs * TARGET_SAMPLE_RATE) / 1000L).toInt().coerceIn(0, max(0, framesB - 1))
    }

    internal fun computeDeckBTempoRatio(
        st: StudioUiState,
        bufA: DecodedDeckBuffer? = null,
        bufB: DecodedDeckBuffer? = null
    ): Float {
        if (!st.beatmatchingEnabled) return 1.0f
        if ((bufA != null && bufA.analysis.beatGridConfidence < CuepointBeatAnalyzer.MIN_CONFIDENT_BEATGRID) ||
            (bufB != null && bufB.analysis.beatGridConfidence < CuepointBeatAnalyzer.MIN_CONFIDENT_BEATGRID)
        ) {
            return 1.0f
        }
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
        val targetDurMs = resolvePreferredDurationMs(targetBuf?.sourceDurationMs ?: 0L, targetBuf?.track?.durationMs ?: 0L, targetTrack?.durationMs ?: 0L, targetBuf?.durationMs ?: 0L)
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

    internal fun resolvePendingPostDecodeForTest(
        edgeKey: MixEdgeKey,
        bufA: DecodedDeckBuffer,
        bufB: DecodedDeckBuffer
    ) {
        synchronized(playbackLock) {
            deckABuffer = bufA
            deckBBuffer = bufB
            val cur = _state.value
            _state.value = normalizeStateForBuffers(
                cur.copy(
                    deckATrack = resolveTrackWithDecoded(cur.deckATrack ?: bufA.track, bufA),
                    deckBTrack = resolveTrackWithDecoded(cur.deckBTrack ?: bufB.track, bufB),
                    deckABpmTenths = bufA.analysis.estimatedBpmTenths,
                    deckBBpmTenths = bufB.analysis.estimatedBpmTenths,
                    deckAKeyLabel = bufA.keyLabel,
                    deckBKeyLabel = bufB.keyLabel,
                    deckAWaveform = bufA.waveformPeaks,
                    deckBWaveform = bufB.waveformPeaks,
                    deckADecodedDurationMs = bufA.durationMs,
                    deckBDecodedDurationMs = bufB.durationMs,
                    deckALoading = false,
                    deckBLoading = false
                ),
                bufA,
                bufB
            )
            applyPendingPostDecodeStateLocked(edgeKey)
            positionDecksForTransitionFraction(_state.value.playheadFraction)
        }
    }

    internal fun startPlayback(withLeadIn: Boolean = previewContinuousMode) = synchronized(startStopLock) {
        if (deckABuffer == null && deckBBuffer == null) {
            _state.value = _state.value.copy(errorMessage = "Pilih minimal 1 track di Deck A atau B terlebih dahulu.")
            return@synchronized
        }
        stopPlaybackInternal(expectedToken = null)
        val myToken = synchronized(playbackLock) {
            stopRequested = false
            pendingFadeOutState.set(null)
            pendingSeekFraction.set(null)
            playTokenSeq.incrementAndGet()
        }
        if (!acquireAudioFocusAndNoisyReceiver(myToken)) {
            _state.value = _state.value.copy(
                isPlaying = false,
                errorMessage = "Tidak dapat memutar preview saat audio lain sedang aktif."
            )
            return@synchronized
        }

        if (stopRequested || playTokenSeq.get() != myToken) {
            releaseAudioFocusAndNoisyReceiver(myToken)
            return@synchronized
        }

        val startState = _state.value
        val (initialAWinStart, initialWinFrames) = computeTransitionWindowFrames(startState, deckABuffer, deckBBuffer)
        val initialFraction = if (startState.playheadFraction >= 0.98f) 0f else startState.playheadFraction
        val hasInitialBoth = deckABuffer != null && deckBBuffer != null
        val initialLeadFrames = if (withLeadIn && hasInitialBoth && initialFraction <= 0.001f) {
            min(initialAWinStart, ((PREVIEW_LEAD_IN_MS * TARGET_SAMPLE_RATE) / 1000L).toInt())
        } else {
            0
        }
        positionDecksForTransitionFraction(initialFraction)
        if (initialLeadFrames > 0) {
            deckAFrameIdx = (initialAWinStart - initialLeadFrames).coerceAtLeast(0)
        }

        val audioOut = createPlaybackAudioTrack()
        if (audioOut == null) {
            releaseAudioFocusAndNoisyReceiver(myToken)
            _state.value = _state.value.copy(
                isPlaying = false,
                errorMessage = "Audio output tidak dapat diinisialisasi. Coba tutup sheet lalu putar ulang."
            )
            return@synchronized
        }
        val (track, isFloat) = audioOut

        val trackReleased = AtomicBoolean(false)
        var abortedDuringSetup = false
        val startPlayOk = runCatching {
            synchronized(playbackLock) {
                if (stopRequested || playTokenSeq.get() != myToken) {
                    abortedDuringSetup = true
                    false
                } else {
                    activeAudioTrack = track
                    activeTrackReleased = trackReleased
                    track.play()
                    true
                }
            }
        }.getOrDefault(false)

        if (!startPlayOk) {
            releaseAudioTrackSafely(track, trackReleased)
            synchronized(playbackLock) {
                if (activeAudioTrack === track) {
                    activeAudioTrack = null
                    activeTrackReleased = null
                }
            }
            releaseAudioFocusAndNoisyReceiver(myToken)
            if (!abortedDuringSetup) {
                _state.value = _state.value.copy(isPlaying = false, errorMessage = "Gagal memulai AudioTrack.")
            }
            return@synchronized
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
            val blockFrames = AUDIO_BLOCK_FRAMES
            val outBlock = FloatArray(blockFrames * 2)
            val pcm16Block = if (!isFloat) ShortArray(blockFrames * 2) else null
            val dspState = TransitionDspKernel.TransitionDspState(TARGET_SAMPLE_RATE)
            fun writeAudioOut(
                totalSamples: Int,
                shouldAbort: () -> Boolean,
                onPartialWrite: (Int, Int, Int) -> Unit = { _, _, _ -> }
            ): Int = if (isFloat || pcm16Block == null) {
                writeFloatsWithRetry(
                    totalFloats = totalSamples,
                    shouldAbort = shouldAbort,
                    writeFn = { off, count ->
                        runCatching {
                            track.write(outBlock, off, count, AudioTrack.WRITE_BLOCKING)
                        }.getOrElse { -1 }
                    },
                    onPartialWrite = onPartialWrite
                )
            } else {
                convertFloatsToPcm16(outBlock, pcm16Block, totalSamples)
                writeShortsWithRetry(
                    totalShorts = totalSamples,
                    shouldAbort = shouldAbort,
                    writeFn = { off, count ->
                        runCatching {
                            track.write(pcm16Block, off, count, AudioTrack.WRITE_BLOCKING)
                        }.getOrElse { -1 }
                    },
                    onPartialWrite = onPartialWrite
                )
            }
            val endFadeOnceFrames = (TARGET_SAMPLE_RATE * 0.030f).toInt()
            val wrapFadeLoopFrames = (TARGET_SAMPLE_RATE * 0.040f).toInt()
            val presetFadeOutFrames = (TARGET_SAMPLE_RATE * 0.022f).toInt()
            val presetFadeInFrames = (TARGET_SAMPLE_RATE * 0.022f).toInt()
            val seamFadeTotalFrames = (TARGET_SAMPLE_RATE * 0.008f).toInt().coerceAtLeast(1)
            val mainHandler = Handler(Looper.getMainLooper())
            var cursorFrames = if (initialLeadFrames > 0) -initialLeadFrames else (initialWinFrames * initialFraction).toInt()
            var deckBPhasePos = deckBFrameIdx.toDouble()
            var lastRestartSeen = restartSeq.get()
            var fadeInRemaining = presetFadeInFrames
            var inDeckBContinuation = false
            var contHandoffFrameB = 0
            var contOffsetB = 0
            var lastMixSampleL = 0f
            var lastMixSampleR = 0f
            var cachedDecBRef: DecodedDeckBuffer? = null
            var cachedBIntro = -1
            var cachedTempoB = Float.NaN
            var cachedLoopSpanB = -1
            var cachedWrapFrames = -1
            var cachedFxTailFrames = -1
            var cachedStretchedB: PitchPreservingTimeStretcher.StretchedDeckBSlice? = null
            var stretchedBPos = 0

            fun ensureStretchedB(
                decB: DecodedDeckBuffer,
                bufB: ShortArray,
                bIntroStart: Int,
                wrapFrames: Int,
                tempoB: Float,
                rawLoopSpanB: Int,
                fxTailFrames: Int
            ): PitchPreservingTimeStretcher.StretchedDeckBSlice {
                val existing = cachedStretchedB
                if (existing != null &&
                    cachedDecBRef === decB &&
                    cachedBIntro == bIntroStart &&
                    abs(cachedTempoB - tempoB) < 0.0005f &&
                    cachedLoopSpanB == rawLoopSpanB &&
                    (rawLoopSpanB == 0 || fxTailFrames <= cachedFxTailFrames) &&
                    (rawLoopSpanB > 0 || wrapFrames <= cachedWrapFrames)
                ) {
                    return existing
                }
                val slice = PitchPreservingTimeStretcher.prepareStretchedDeckBSlice(
                    bufB = bufB,
                    bIntroStart = bIntroStart,
                    neededOutputFrames = wrapFrames,
                    tempoRatioB = tempoB,
                    rawLoopSpanB = rawLoopSpanB,
                    loopFadeMargin = LOOP_CROSSFADE_SAMPLES,
                    sampleRateHz = TARGET_SAMPLE_RATE,
                    fxTailFrames = fxTailFrames
                )
                cachedDecBRef = decB
                cachedBIntro = bIntroStart
                cachedTempoB = tempoB
                cachedLoopSpanB = rawLoopSpanB
                cachedWrapFrames = wrapFrames
                cachedFxTailFrames = fxTailFrames
                cachedStretchedB = slice
                return slice
            }

            var lastEmitNs = 0L
            val startWallNs = System.nanoTime()
            var writtenTotalFloats = 0L
            var blocksWritten = 0
            var partialWriteCount = 0
            var loggedFirstPartial = false
            var firstBlockReq = 0
            var firstBlockWritten = 0
            var lastWinFrames = initialWinFrames
            var lastWrapFrames = initialWinFrames
            var exitReason = "loop_exit"
            runCatching {
                Log.d("SpofyMixAudit", "playbackStart bars=${startState.transitionBars} winFrames=$initialWinFrames initFrac=$initialFraction leadFrames=$initialLeadFrames")
            }

            fun renderAndWriteFadeOut(
                fadeState: StudioUiState,
                decA: DecodedDeckBuffer?,
                decB: DecodedDeckBuffer?,
                curFrames: Int,
                winF: Int,
                fxTailF: Int,
                hasBothDecks: Boolean
            ) {
                val bA = decA?.interleavedStereo44k
                val bB = decB?.interleavedStereo44k
                val fA = (bA?.size ?: 0) / 2
                val fB = (bB?.size ?: 0) / 2
                val fadeFrames = min(blockFrames, presetFadeOutFrames)
                val prevProgress = if (winF > 0) (curFrames.toFloat() / winF.toFloat()).coerceIn(0f, 1f) else 0f
                val prevTempoB = computeDeckBTempoRatio(fadeState, decA, decB)
                val bInt = deckBPhasePos.toInt()
                val bFrac = (deckBPhasePos - bInt).toFloat()
                TransitionDspKernel.renderMixBlock(
                    bufA = bA,
                    bufB = bB,
                    framesA = fA,
                    framesB = fB,
                    startFrameA = deckAFrameIdx,
                    startFrameB = bInt,
                    tempoRatioB = prevTempoB,
                    numFrames = fadeFrames,
                    progress = prevProgress,
                    st = fadeState,
                    dsp = dspState,
                    outInterleaved = outBlock,
                    inFxTail = hasBothDecks && fxTailF > 0 && curFrames >= winF && curFrames < winF + fxTailF,
                    fxTailGain = 1f,
                    startFrameBFrac = bFrac
                )
                val fadeDenom = max(1, fadeFrames - 1).toFloat()
                for (i in 0 until fadeFrames) {
                    val g = (0.5f * (1f + cos(PI.toFloat() * (i.toFloat() / fadeDenom)))).coerceIn(0f, 1f)
                    outBlock[i * 2] *= g
                    outBlock[i * 2 + 1] *= g
                }
                if (!Thread.currentThread().isInterrupted) {
                    val writtenFade = writeAudioOut(
                        totalSamples = fadeFrames * 2,
                        shouldAbort = { Thread.currentThread().isInterrupted || playTokenSeq.get() != myToken }
                    )
                    if (writtenFade > 0) {
                        writtenTotalFloats += writtenFade.toLong()
                    }
                }
            }

            try {
                while (!Thread.currentThread().isInterrupted && playTokenSeq.get() == myToken) {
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
                    val wrapFrames = winFrames + fxTailFrames
                    lastWinFrames = winFrames
                    lastWrapFrames = wrapFrames

                    if (stopRequested) {
                        // Graceful ~22 ms cosine fade-out to digital zero before exiting
                        exitReason = "stop_requested"
                        renderAndWriteFadeOut(st, decA, decB, cursorFrames, winFrames, fxTailFrames, hasBoth)
                        break
                    }

                    val seenSeq = restartSeq.get()
                    if (seenSeq != lastRestartSeen) {
                        lastRestartSeen = seenSeq
                        pendingSeekFraction.set(null)
                        // Render 22 ms fade-out using the OLD preset (never leaking new preset before flush)
                        val oldState = pendingFadeOutState.getAndSet(null) ?: st
                        val (_, oldWinFrames) = computeTransitionWindowFrames(oldState, decA, decB)
                        val oldFxTail = if (hasBoth) computeFxTailFrames(oldState, decA, decB) else 0
                        if (!inDeckBContinuation && cursorFrames >= 0) {
                            renderAndWriteFadeOut(oldState, decA, decB, cursorFrames, oldWinFrames, oldFxTail, hasBoth)
                        }
                        dspState.resetCrossfadeWrap()
                        inDeckBContinuation = false
                        contOffsetB = 0
                        val leadNow = if (previewContinuousMode && hasBoth) {
                            min(aWinStart, ((PREVIEW_LEAD_IN_MS * TARGET_SAMPLE_RATE) / 1000L).toInt())
                        } else {
                            0
                        }
                        cursorFrames = -leadNow
                        positionDecksForTransitionFraction(0f)
                        if (leadNow > 0) {
                            deckAFrameIdx = (aWinStart - leadNow).coerceAtLeast(0)
                        }
                        deckBPhasePos = deckBFrameIdx.toDouble()
                        stretchedBPos = 0
                        cachedStretchedB = null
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
                        if (!inDeckBContinuation && cursorFrames >= 0) {
                            renderAndWriteFadeOut(st, decA, decB, cursorFrames, winFrames, fxTailFrames, hasBoth)
                        }
                        inDeckBContinuation = false
                        contOffsetB = 0
                        val safeF = (if (seekFrac.isFinite()) seekFrac else 0f).coerceIn(0f, 1f)
                        cursorFrames = (winFrames * safeF).roundToInt().coerceIn(0, winFrames)
                        positionDecksForTransitionFraction(safeF)
                        deckBPhasePos = deckBFrameIdx.toDouble()
                        stretchedBPos = -1
                        dspState.resetCrossfadeWrap()
                        fadeInRemaining = presetFadeInFrames
                        lastEmitNs = 0L
                        continue
                    }

                    if (pendingFxFlush.getAndSet(false)) {
                        dspState.flushFxTailBuffers()
                    }

                    // Phase 1: Dry Deck A lead-in (X seconds before transition start)
                    if (hasBoth && !inDeckBContinuation && cursorFrames < 0) {
                        val leadCount = min(blockFrames, -cursorFrames)
                        val rawTrimA = 10.0.pow((st.deckATrimTenthsDb / 10.0) / 20.0).toFloat()
                        val trimAGain = if (rawTrimA.isFinite()) rawTrimA else 1f
                        for (i in 0 until leadCount) {
                            val fa = (aWinStart + cursorFrames + i).coerceIn(0, max(0, framesA - 1))
                            var aL = (bufA[fa * 2] / 32768f) * trimAGain
                            var aR = (bufA[fa * 2 + 1] / 32768f) * trimAGain
                            if (fadeInRemaining > 0) {
                                val elapsed = presetFadeInFrames - fadeInRemaining + i
                                if (elapsed in 0 until presetFadeInFrames) {
                                    val t = elapsed.toFloat() / presetFadeInFrames.toFloat()
                                    val g = (0.5f * (1f - cos(PI.toFloat() * t))).coerceIn(0f, 1f)
                                    aL *= g
                                    aR *= g
                                }
                            }
                            outBlock[i * 2] = aL.coerceIn(-1f, 1f)
                            outBlock[i * 2 + 1] = aR.coerceIn(-1f, 1f)
                        }
                        if (fadeInRemaining > 0) {
                            fadeInRemaining = (fadeInRemaining - leadCount).coerceAtLeast(0)
                        }
                        cursorFrames += leadCount
                        deckAFrameIdx = (aWinStart + cursorFrames).coerceIn(0, max(0, framesA - 1))
                        val reqFloats = leadCount * 2
                        val writtenLead = writeAudioOut(
                            totalSamples = reqFloats,
                            shouldAbort = { stopRequested || Thread.currentThread().isInterrupted || playTokenSeq.get() != myToken }
                        )
                        if (writtenLead < 0 || Thread.currentThread().isInterrupted) {
                            exitReason = if (writtenLead < 0) "write_error_$writtenLead" else "interrupted"
                            break
                        }
                        blocksWritten++
                        writtenTotalFloats += writtenLead.toLong()
                        val nowNs = System.nanoTime()
                        if (nowNs - lastEmitNs >= 33_000_000L) {
                            lastEmitNs = nowNs
                            _playheadState.value = StudioPlayheadState(
                                isPlaying = true,
                                playheadFraction = 0f,
                                deckAPositionMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE,
                                deckBPositionMs = (bIntroStart * 1000L) / TARGET_SAMPLE_RATE
                            )
                        }
                        continue
                    }

                    // Phase 3: Seamless dry Deck B continuation after Mix window completes
                    if (inDeckBContinuation && bufB != null) {
                        val remainingB = framesB - (contHandoffFrameB + contOffsetB)
                        if (remainingB <= 0) {
                            val posBMs = (framesB.toLong() * 1000L) / TARGET_SAMPLE_RATE
                            val durBMs = resolvePreferredDurationMs(
                                decB.sourceDurationMs,
                                decB.track.durationMs,
                                st.deckBTrack?.durationMs ?: 0L,
                                decB.durationMs
                            )
                            if (TransitionCurveMath.shouldHandoffPreviewDeckBToExo(posBMs, durBMs)) {
                                exitReason = "preview_handoff_exo"
                                val targetTrack = st.deckBTrack ?: decB.track
                                mainHandler.post { onPreviewDeckBExhausted?.invoke(targetTrack, posBMs) }
                            } else {
                                exitReason = "preview_deck_b_complete"
                            }
                            break
                        }
                        val contCount = min(blockFrames, remainingB)
                        val rawTrimB = 10.0.pow((st.deckBTrimTenthsDb / 10.0) / 20.0).toFloat()
                        val trimBGain = if (rawTrimB.isFinite()) rawTrimB else 1f
                        for (i in 0 until contCount) {
                            val fb = (contHandoffFrameB + contOffsetB + i).coerceIn(0, max(0, framesB - 1))
                            var bL = (bufB[fb * 2] / 32768f) * trimBGain
                            var bR = (bufB[fb * 2 + 1] / 32768f) * trimBGain
                            val seamIdx = contOffsetB + i
                            if (seamIdx < seamFadeTotalFrames) {
                                val t = seamIdx.toFloat() / seamFadeTotalFrames.toFloat()
                                val wOld = cos(t * (PI.toFloat() * 0.5f))
                                val wNew = sin(t * (PI.toFloat() * 0.5f))
                                bL = lastMixSampleL * wOld + bL * wNew
                                bR = lastMixSampleR * wOld + bR * wNew
                            }
                            outBlock[i * 2] = bL.coerceIn(-1f, 1f)
                            outBlock[i * 2 + 1] = bR.coerceIn(-1f, 1f)
                        }
                        contOffsetB += contCount
                        deckBFrameIdx = (contHandoffFrameB + contOffsetB).coerceIn(0, max(0, framesB - 1))
                        val reqFloats = contCount * 2
                        val writtenCont = writeAudioOut(
                            totalSamples = reqFloats,
                            shouldAbort = { stopRequested || Thread.currentThread().isInterrupted || playTokenSeq.get() != myToken }
                        )
                        if (writtenCont < 0 || Thread.currentThread().isInterrupted) {
                            exitReason = if (writtenCont < 0) "write_error_$writtenCont" else "interrupted"
                            break
                        }
                        blocksWritten++
                        writtenTotalFloats += writtenCont.toLong()
                        val nowNs = System.nanoTime()
                        if (nowNs - lastEmitNs >= 33_000_000L) {
                            lastEmitNs = nowNs
                            _playheadState.value = StudioPlayheadState(
                                isPlaying = true,
                                playheadFraction = 1f,
                                deckAPositionMs = (deckAFrameIdx * 1000L) / TARGET_SAMPLE_RATE,
                                deckBPositionMs = (deckBFrameIdx * 1000L) / TARGET_SAMPLE_RATE
                            )
                        }
                        continue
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
                    val bExhausted = bufB == null || (preLoopSpanB <= 0 && deckBPhasePos >= framesB.toDouble())

                    if (!inFxTail && aExhausted && bExhausted) {
                        exitReason = "exhausted"
                        dspState.resetCrossfadeWrap()
                        positionDecksForTransitionFraction(0f)
                        deckBPhasePos = deckBFrameIdx.toDouble()
                        _playheadState.value = _playheadState.value.copy(isPlaying = false, playheadFraction = 0f)
                        _state.value = _state.value.copy(isPlaying = false, playheadFraction = 0f, crossfaderPos = 0f)
                        break
                    }

                    val renderFrames = if (hasBoth) {
                        val nextBoundary = if (cursorFrames < winFrames) winFrames else wrapFrames
                        min(
                            blockFrames,
                            min((wrapFrames - cursorFrames).coerceAtLeast(1), (nextBoundary - cursorFrames).coerceAtLeast(1))
                        )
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
                    val effSpanA = if (loopSpanA > 0) TransitionDspKernel.computeEffectiveLoopSpan(aWinStart, loopSpanA, framesA, isDeckB = false) else 0
                    val effSpanB = if (loopSpanB > 0) TransitionDspKernel.computeEffectiveLoopSpan(bIntroStart, loopSpanB, framesB, isDeckB = true) else 0
                    val tempoB = computeDeckBTempoRatio(st, decA, decB)
                    val stretchedB = if (hasBoth) {
                        ensureStretchedB(decB, bufB, bIntroStart, wrapFrames, tempoB, loopSpanB, fxTailFrames)
                    } else {
                        null
                    }
                    val activeLoopBStretched = if (!inFxTail && stretchedB != null) stretchedB.loopSpanFrames else 0
                    val effStretchedSpanB = if (activeLoopBStretched > 0 && stretchedB != null) {
                        TransitionDspKernel.computeEffectiveLoopSpan(stretchedB.introStartFrame, activeLoopBStretched, stretchedB.frames, isDeckB = true)
                    } else 0
                    if (stretchedB != null && (stretchedBPos < 0 || cursorFrames == 0)) {
                        stretchedBPos = if (effStretchedSpanB > 0) {
                            stretchedB.introStartFrame + (cursorFrames.coerceAtLeast(0) % effStretchedSpanB)
                        } else {
                            (stretchedB.introStartFrame + cursorFrames.coerceAtLeast(0)).coerceIn(0, max(0, stretchedB.frames - 1))
                        }
                    }
                    val fxTailGain = if (!inFxTail || fxTailFrames <= 0) {
                        if (fxTailFrames > 0 && hasBoth && cursorFrames >= winFrames + fxTailFrames) 0f else 1f
                    } else {
                        val tailPos = (cursorFrames - winFrames).toFloat() / fxTailFrames.toFloat()
                        if (tailPos < 0.8f) 1f else (0.5f * (1f + cos(PI.toFloat() * ((tailPos - 0.8f) / 0.2f)))).coerceIn(0f, 1f)
                    }

                    val bInt = stretchedB?.let { stretchedBPos } ?: deckBPhasePos.toInt()
                    val bFrac = if (stretchedB != null) 0f else (deckBPhasePos - bInt).toFloat()
                    TransitionDspKernel.renderMixBlock(
                        bufA = bufA,
                        bufB = stretchedB?.pcm44kStereo ?: bufB,
                        framesA = stretchedB?.let { framesA } ?: framesA,
                        framesB = stretchedB?.frames ?: framesB,
                        startFrameA = deckAFrameIdx,
                        startFrameB = bInt,
                        tempoRatioB = if (stretchedB != null) 1.0f else tempoB,
                        numFrames = renderFrames,
                        progress = progress,
                        st = st,
                        dsp = dspState,
                        outInterleaved = outBlock,
                        loopStartFrameA = if (loopSpanA > 0) aWinStart else -1,
                        loopSpanFramesA = loopSpanA,
                        loopStartFrameB = if (activeLoopBStretched > 0 && stretchedB != null) stretchedB.introStartFrame else if (loopSpanB > 0) bIntroStart else -1,
                        loopSpanFramesB = if (stretchedB != null) activeLoopBStretched else loopSpanB,
                        inFxTail = inFxTail,
                        fxTailGain = fxTailGain,
                        startFrameBFrac = bFrac
                    )

                    val tailFadeFrames = when {
                        previewContinuousMode && !st.previewLoopEnabled -> 0
                        st.previewLoopEnabled -> wrapFadeLoopFrames
                        else -> endFadeOnceFrames
                    }
                    val applyFadeIn = fadeInRemaining > 0
                    val applyFadeOut = hasBoth && tailFadeFrames > 0 && (cursorFrames + renderFrames >= wrapFrames - tailFadeFrames)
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
                    if (renderFrames > 0) {
                        lastMixSampleL = outBlock[(renderFrames - 1) * 2]
                        lastMixSampleR = outBlock[(renderFrames - 1) * 2 + 1]
                    }

                    if (bufA != null && !inFxTail && (effSpanA > 0 || deckAFrameIdx < framesA)) {
                        deckAFrameIdx = if (effSpanA > 0) {
                            val rel = (deckAFrameIdx - aWinStart).coerceAtLeast(0) + renderFrames
                            aWinStart + (rel % effSpanA)
                        } else {
                            min(framesA, deckAFrameIdx + renderFrames)
                        }
                    }
                    val prevCursor = cursorFrames
                    if (bufB != null && (effSpanB > 0 || deckBPhasePos < framesB.toDouble())) {
                        val advB = renderFrames.toDouble() * tempoB.toDouble()
                        deckBPhasePos = if (effSpanB > 0) {
                            val relB = (deckBPhasePos - bIntroStart.toDouble()).coerceAtLeast(0.0) + advB
                            bIntroStart.toDouble() + (relB % effSpanB.toDouble())
                        } else {
                            min(framesB.toDouble(), deckBPhasePos + advB)
                        }
                        deckBFrameIdx = deckBPhasePos.toInt().coerceIn(0, max(0, framesB - 1))
                    }
                    cursorFrames += renderFrames
                    if (stretchedB != null) {
                        stretchedBPos = if (prevCursor < winFrames && cursorFrames >= winFrames && stretchedB.loopSpanFrames > 0 && fxTailFrames > 0) {
                            (stretchedB.introStartFrame + stretchedB.loopSpanFrames).coerceAtMost(stretchedB.frames)
                        } else if (effStretchedSpanB > 0) {
                            stretchedB.introStartFrame + (((stretchedBPos - stretchedB.introStartFrame) + renderFrames).coerceAtLeast(0) % effStretchedSpanB)
                        } else {
                            (stretchedBPos + renderFrames).coerceAtMost(stretchedB.frames)
                        }
                    }

                    if (stopRequested) {
                        // Avoid writing stale un-faded block after stop requested; loop top runs 22 ms fade-out
                        continue
                    }
                    if (Thread.currentThread().isInterrupted) {
                        exitReason = "interrupted"
                        break
                    }
                    val reqFloats = renderFrames * 2
                    val writtenFloats = writeAudioOut(
                        totalSamples = reqFloats,
                        shouldAbort = { stopRequested || Thread.currentThread().isInterrupted || playTokenSeq.get() != myToken },
                        onPartialWrite = { off, req, w ->
                            partialWriteCount++
                            if (!loggedFirstPartial) {
                                loggedFirstPartial = true
                                runCatching {
                                    Log.d("SpofyMixAudit", "partialWrite offset=$off req=$req written=$w block=$blocksWritten")
                                }
                            }
                        }
                    )
                    if (writtenFloats < 0 || Thread.currentThread().isInterrupted) {
                        exitReason = if (writtenFloats < 0) "write_error_$writtenFloats" else "interrupted"
                        break
                    }
                    if (blocksWritten == 0) {
                        firstBlockReq = reqFloats
                        firstBlockWritten = writtenFloats
                    }
                    blocksWritten++
                    writtenTotalFloats += writtenFloats.toLong()
                    if (writtenFloats < reqFloats) {
                        if (stopRequested) continue
                        exitReason = "short_write_stall"
                        break
                    }

                    // Throttle playhead StateFlow to ~30 Hz without touching root StudioUiState
                    val nowNs = System.nanoTime()
                    if (nowNs - lastEmitNs >= 33_000_000L) {
                        lastEmitNs = nowNs
                        val effectiveFrameA = if (effSpanA > 0) {
                            aWinStart + ((deckAFrameIdx - aWinStart).coerceAtLeast(0) % effSpanA)
                        } else {
                            deckAFrameIdx
                        }
                        val effectiveFrameB = if (effSpanB > 0) {
                            bIntroStart + (((deckBPhasePos - bIntroStart.toDouble()).coerceAtLeast(0.0) % effSpanB.toDouble()).toInt())
                        } else {
                            deckBFrameIdx
                        }
                        val clampedProg = if (hasBoth && winFrames > 0) {
                            (cursorFrames.toFloat() / winFrames.toFloat()).coerceIn(0f, 1f)
                        } else {
                            progress.coerceIn(0f, 1f)
                        }
                        _playheadState.value = StudioPlayheadState(
                            isPlaying = true,
                            playheadFraction = clampedProg,
                            deckAPositionMs = (effectiveFrameA * 1000L) / TARGET_SAMPLE_RATE,
                            deckBPositionMs = (effectiveFrameB * 1000L) / TARGET_SAMPLE_RATE
                        )
                    }

                    if (hasBoth) {
                        when (computeAuditionEndBehavior(st.previewLoopEnabled, cursorFrames, wrapFrames, continueSongB = previewContinuousMode)) {
                            AuditionStepAction.CONTINUE -> Unit
                            AuditionStepAction.LOOP_WRAP -> {
                                cursorFrames = 0
                                positionDecksForTransitionFraction(0f)
                                deckBPhasePos = deckBFrameIdx.toDouble()
                                stretchedBPos = cachedStretchedB?.introStartFrame ?: 0
                                dspState.resetCrossfadeWrap()
                                fadeInRemaining = presetFadeInFrames
                                _playheadState.value = _playheadState.value.copy(playheadFraction = 0f)
                                continue
                            }
                            AuditionStepAction.CONTINUE_DECK_B -> {
                                val durBMs = decB?.let {
                                    resolvePreferredDurationMs(it.sourceDurationMs, it.track.durationMs, st.deckBTrack?.durationMs ?: 0L, it.durationMs)
                                } ?: 0L
                                val handoffMs = computePlaylistHandoffPosBMs(
                                    initialBFrame = bIntroStart,
                                    playedFrames = wrapFrames.toLong(),
                                    tempoB = tempoB,
                                    durBMs = durBMs,
                                    isIntroBLoopCleanComplete = loopSpanB > 0,
                                    bIntroStart = bIntroStart,
                                    rawLoopSpanB = loopSpanB,
                                    fxTailFrames = fxTailFrames
                                )
                                contHandoffFrameB = ((handoffMs * TARGET_SAMPLE_RATE) / 1000L).toInt().coerceIn(0, max(0, framesB))
                                contOffsetB = 0
                                inDeckBContinuation = true
                                continue
                            }
                            AuditionStepAction.STOP_AND_RESET -> {
                                exitReason = "stop_and_reset"
                                dspState.resetCrossfadeWrap()
                                positionDecksForTransitionFraction(0f)
                                deckBPhasePos = deckBFrameIdx.toDouble()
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
                val elapsedMs = (System.nanoTime() - startWallNs) / 1_000_000L
                val winMs = (lastWinFrames.toLong() * 1000L) / TARGET_SAMPLE_RATE
                runCatching {
                    Log.d(
                        "SpofyMixAudit",
                        "playbackDone exit=$exitReason winMs=$winMs winFrames=$lastWinFrames wrapFrames=$lastWrapFrames " +
                            "cursorFrames=$cursorFrames writtenTotalFrames=${writtenTotalFloats / 2} " +
                            "blocks=$blocksWritten partialWrites=$partialWriteCount " +
                            "firstReq=$firstBlockReq firstWritten=$firstBlockWritten elapsedMs=$elapsedMs"
                    )
                }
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
            if (stopRequested || playTokenSeq.get() != myToken) {
                if (activeAudioTrack === track) {
                    activeAudioTrack = null
                    activeTrackReleased = null
                }
                abortedDuringSetup = true
            } else {
                playThread = worker
            }
        }
        if (abortedDuringSetup) {
            releaseAudioTrackSafely(track, trackReleased)
            releaseAudioFocusAndNoisyReceiver(myToken)
        } else {
            worker.start()
        }
    }

    internal fun computePlaylistTransitionTiming(
        st: StudioUiState,
        bufA: DecodedDeckBuffer?,
        bufB: DecodedDeckBuffer?
    ): PlaylistTransitionTiming {
        val durAMs = resolvePreferredDurationMs(bufA?.sourceDurationMs ?: 0L, bufA?.track?.durationMs ?: 0L, st.deckATrack?.durationMs ?: 0L, bufA?.durationMs ?: 0L)
        val durBMs = resolvePreferredDurationMs(bufB?.sourceDurationMs ?: 0L, bufB?.track?.durationMs ?: 0L, st.deckBTrack?.durationMs ?: 0L, bufB?.durationMs ?: 0L)
        val (_, winFrames) = computeTransitionWindowFrames(st, bufA, bufB)
        val winMs = (winFrames.toLong() * 1000L) / TARGET_SAMPLE_RATE
        val fxTailFrames = computeFxTailFrames(st, bufA, bufB)
        val fxTailMs = (fxTailFrames.toLong() * 1000L) / TARGET_SAMPLE_RATE
        val safeOffA = st.deckAOffsetMs.coerceAtMost(0L)
        val safeOffB = st.deckBOffsetMs.coerceAtLeast(0L)
        val triggerPosAMs = if (durAMs > 0L) {
            (durAMs - winMs + safeOffA).coerceIn(1_000L, max(1_000L, durAMs - 500L))
        } else {
            1_000L
        }
        val bIntroStartFrame = computeDeckBIntroStartFrame(st, bufA, bufB)
        val tempoB = computeDeckBTempoRatio(st, bufA, bufB)
        val loopSpan = if (st.loopingStyle != LoopingTransitionStyle.NONE && st.loopTarget == LoopTarget.INTRO_B) {
            computeLoopSpanFrames(st, bufA, bufB)
        } else {
            0
        }
        val handoffFrameB = if (loopSpan > 0) {
            bIntroStartFrame.toLong() + loopSpan.toLong() + (fxTailFrames.toDouble() * tempoB.toDouble()).roundToLong()
        } else {
            bIntroStartFrame.toLong() + ((winFrames.toLong() + fxTailFrames.toLong()).toDouble() * tempoB.toDouble()).roundToLong()
        }
        val rawHandoffMs = (handoffFrameB * 1000L) / TARGET_SAMPLE_RATE
        val handoffPosBMs = if (durBMs > 0L) {
            rawHandoffMs.coerceIn(0L, max(0L, durBMs - 500L))
        } else {
            rawHandoffMs.coerceAtLeast(0L)
        }
        return PlaylistTransitionTiming(
            triggerPosAMs = triggerPosAMs,
            transitionWindowMs = winMs,
            fxTailMs = fxTailMs,
            handoffPosBMs = handoffPosBMs,
            deckAOffsetMs = safeOffA,
            deckBOffsetMs = safeOffB,
            skipTransition = st.preset == TransitionPreset.NO_TRANSITION
        )
    }

    suspend fun preparePlaylistTransition(
        edgeKey: MixEdgeKey,
        fromTrack: TrackEntity,
        toTrack: TrackEntity,
        savedEntity: PlaylistTransitionEntity?,
        region: String = "ID"
    ): PreparedPlaylistTransition? {
        runCatching {
            Log.d(
                "SpofyMixAudit",
                "playlistStageStart pairKey=${edgeKey.pairKey} from=${fromTrack.id} to=${toTrack.id} savedPreset=${savedEntity?.presetName ?: "AUTO"} bars=${savedEntity?.transitionBars ?: -1}"
            )
        }
        val cachedA = getCachedDeckBuffer(fromTrack.id, isDeckA = true)
        val cachedB = getCachedDeckBuffer(toTrack.id, isDeckA = false)
        val pair = try {
            coroutineScope {
                val aDef = async(Dispatchers.IO) {
                    cachedA ?: decodeTrackToBuffer(isDeckA = true, track = fromTrack, region = region)
                        .also { fresh ->
                            if (fresh.outroReachedEof || fresh.sourceDurationMs <= 65_000L) {
                                cacheDecodedBuffer(fromTrack.id, isDeckA = true, buf = fresh)
                                saveMetaToDisk(fromTrack.id, isDeckA = true, buf = fresh)
                                runCatching { dao.updateTrackBpmAndKey(fromTrack.id, fresh.analysis.estimatedBpmTenths, fresh.keyLabel) }
                            }
                        }
                }
                val bDef = async(Dispatchers.IO) {
                    cachedB ?: decodeTrackToBuffer(isDeckA = false, track = toTrack, region = region)
                        .also { fresh ->
                            cacheDecodedBuffer(toTrack.id, isDeckA = false, buf = fresh)
                            saveMetaToDisk(toTrack.id, isDeckA = false, buf = fresh)
                            runCatching { dao.updateTrackBpmAndKey(toTrack.id, fresh.analysis.estimatedBpmTenths, fresh.keyLabel) }
                        }
                }
                aDef.await() to bDef.await()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            runCatching {
                Log.w("SpofyMixAudit", "playlistStageFailed pairKey=${edgeKey.pairKey}: ${err.message}")
            }
            return null
        }
        val (bufA, bufB) = pair
        if (!bufA.outroReachedEof && bufA.sourceDurationMs > 65_000L) {
            runCatching {
                Log.w(
                    "SpofyMixAudit",
                    "truncatedDeckAOutro pairKey=${edgeKey.pairKey} from=${fromTrack.id} " +
                        "srcDurMs=${bufA.sourceDurationMs} decodedMs=${bufA.durationMs}"
                )
            }
            return null
        }
        val resolvedA = resolveTrackWithDecoded(fromTrack, bufA)
        val resolvedB = resolveTrackWithDecoded(toTrack, bufB)
        val timing = synchronized(playbackLock) {
            deckABuffer = bufA
            deckBBuffer = bufB
            pendingSavedTransitionEntity = null
            pendingSavedEdgeKey = null
            pendingAutoReevalEdgeKey = null
            preferredDeckAOffsetMs = savedEntity?.deckAOffsetMs ?: 0L
            preferredDeckBOffsetMs = savedEntity?.deckBOffsetMs ?: 0L
            val seed = StudioUiState(
                deckATrack = resolvedA,
                deckBTrack = resolvedB,
                deckABpmTenths = bufA.analysis.estimatedBpmTenths,
                deckBBpmTenths = bufB.analysis.estimatedBpmTenths,
                deckAKeyLabel = bufA.keyLabel,
                deckBKeyLabel = bufB.keyLabel,
                deckAWaveform = bufA.waveformPeaks,
                deckBWaveform = bufB.waveformPeaks,
                deckADecodedDurationMs = bufA.durationMs,
                deckBDecodedDurationMs = bufB.durationMs,
                activeEdgeKey = edgeKey,
                previewLoopEnabled = false
            )
            _state.value = normalizeStateForBuffers(seed, bufA, bufB)
            applyTransitionEntity(savedEntity)
            val finalState = normalizeStateForBuffers(_state.value.copy(previewLoopEnabled = false), bufA, bufB)
            _state.value = finalState
            computePlaylistTransitionTiming(finalState, bufA, bufB)
        }
        val stNow = _state.value
        val (aWinStartPrep, winFramesPrep) = computeTransitionWindowFrames(stNow, bufA, bufB)
        val bIntroStartPrep = computeDeckBIntroStartFrame(stNow, bufA, bufB)
        val tempoBPrep = computeDeckBTempoRatio(stNow, bufA, bufB)
        val loopSpanPrep = computeLoopSpanFrames(stNow, bufA, bufB)
        val rawLoopSpanBPrep = if (stNow.loopTarget == LoopTarget.INTRO_B && loopSpanPrep > 0) {
            min(loopSpanPrep, max(0, bufB.interleavedStereo44k.size / 2 - bIntroStartPrep))
        } else 0
        val artworkPromoteFrac = computeWaveformPromoteFraction(
            pcmA = bufA.interleavedStereo44k,
            pcmB = bufB.interleavedStereo44k,
            aWinStartFrame = aWinStartPrep,
            bIntroStartFrame = bIntroStartPrep,
            winFrames = winFramesPrep,
            tempoRatioB = tempoBPrep,
            rawLoopSpanB = rawLoopSpanBPrep,
            volumeStyle = stNow.volumeStyle,
            bars = stNow.transitionBars,
            midpointBias = stNow.customVolumeMidpoint,
            customVolumeFloorB = stNow.customVolumeFloorB
        )
        val prepared = PreparedPlaylistTransition(
            edgeKey = edgeKey,
            fromTrack = resolvedA,
            toTrack = resolvedB,
            triggerPosAMs = timing.triggerPosAMs,
            transitionWindowMs = timing.transitionWindowMs,
            fxTailMs = timing.fxTailMs,
            handoffPosBMs = timing.handoffPosBMs,
            deckAOffsetMs = timing.deckAOffsetMs,
            deckBOffsetMs = timing.deckBOffsetMs,
            skipTransition = timing.skipTransition,
            presetName = stNow.preset.name,
            transitionBars = stNow.transitionBars,
            artworkPromoteFrac = artworkPromoteFrac
        )
        runCatching {
            Log.d(
                "SpofyMixAudit",
                "playlistStageReady pairKey=${edgeKey.pairKey} preset=${prepared.presetName} bars=${prepared.transitionBars} " +
                    "triggerPosAMs=${prepared.triggerPosAMs} winMs=${prepared.transitionWindowMs} fxTailMs=${prepared.fxTailMs} " +
                    "handoffPosBMs=${prepared.handoffPosBMs} offA=${prepared.deckAOffsetMs} offB=${prepared.deckBOffsetMs} skip=${prepared.skipTransition}"
            )
        }
        return prepared
    }

    /**
     * Pre-renders the staged playlist transition (plus any dry Deck B tail needed to reach
     * ExoPlayer's natural end of Song A) into a single contiguous 44.1 kHz stereo PCM buffer
     * for sample-accurate single-sink playback inside [MixBridgeAudioProcessor].
     *
     * Reuses [TransitionDspKernel.renderMixBlock] verbatim without changing Studio DSP math.
     */
    fun renderPlaylistTransitionSplice(
        edgeKey: MixEdgeKey,
        toMediaUri: String,
        fullDurAMs: Long,
        activeClipOffsetMsA: Long = 0L,
        pinnedMediaPath: String? = null
    ): MixSplicePlan? {
        if (fullDurAMs <= 2_000L || toMediaUri.isBlank()) return null
        val (st, decA, decB) = synchronized(playbackLock) {
            val curSt = _state.value
            val curA = deckABuffer
            val curB = deckBBuffer
            if (curA == null || curB == null || curSt.preset == TransitionPreset.NO_TRANSITION) {
                return null
            }
            if (curSt.activeEdgeKey != null && curSt.activeEdgeKey != edgeKey) {
                return null
            }
            Triple(curSt, curA, curB)
        }

        val (aWinStart, winFrames) = computeTransitionWindowFrames(st, decA, decB)
        val bIntroStart = computeDeckBIntroStartFrame(st, decA, decB)
        val fxTailFrames = computeFxTailFrames(st, decA, decB)
        val wrapFrames = winFrames + fxTailFrames
        if (winFrames <= 0 || wrapFrames <= 0) return null

        val timing = computePlaylistTransitionTiming(st, decA, decB)
        // Re-anchor triggerPosAMs onto ExoPlayer's live duration for Song A so the splice aligns to EOF.
        val winMs = (winFrames.toLong() * 1000L) / TARGET_SAMPLE_RATE
        val safeOffA = st.deckAOffsetMs.coerceAtMost(0L)
        val minTriggerMs = (activeClipOffsetMsA + 500L).coerceAtLeast(1_000L)
        val maxTriggerMs = (fullDurAMs - 500L).coerceAtLeast(minTriggerMs)
        val triggerPosAMs = (fullDurAMs - winMs + safeOffA).coerceIn(minTriggerMs, maxTriggerMs)
        val mixTotalMs = (wrapFrames.toLong() * 1000L) / TARGET_SAMPLE_RATE
        val mixEndInAMs = triggerPosAMs + mixTotalMs
        val bridgeTailInAMs = (fullDurAMs - mixEndInAMs).coerceAtLeast(0L)
        val overshootMs = (mixEndInAMs - fullDurAMs).coerceAtLeast(0L)

        val bufA = decA.interleavedStereo44k
        val bufB = decB.interleavedStereo44k
        val framesA = bufA.size / 2
        val framesB = bufB.size / 2
        if (framesA <= 0 || framesB <= 0) return null

        val tempoB = computeDeckBTempoRatio(st, decA, decB)
        val loopSpan = computeLoopSpanFrames(st, decA, decB)
        val rawLoopSpanA = if (st.loopTarget == LoopTarget.OUTRO_A && loopSpan > 0 && framesA > aWinStart) {
            min(loopSpan, framesA - aWinStart)
        } else 0
        val rawLoopSpanB = if (st.loopTarget == LoopTarget.INTRO_B && loopSpan > 0 && framesB > bIntroStart) {
            min(loopSpan, framesB - bIntroStart)
        } else 0
        val seamOverlapFrames = if (fxTailFrames == 0 && rawLoopSpanB == 0) {
            (TARGET_SAMPLE_RATE * 0.030f).toInt().coerceAtLeast(1)
        } else 0
        val stretchedB = PitchPreservingTimeStretcher.prepareStretchedDeckBSlice(
            bufB = bufB,
            bIntroStart = bIntroStart,
            neededOutputFrames = wrapFrames + seamOverlapFrames,
            tempoRatioB = tempoB,
            rawLoopSpanB = rawLoopSpanB,
            loopFadeMargin = LOOP_CROSSFADE_SAMPLES,
            sampleRateHz = TARGET_SAMPLE_RATE,
            fxTailFrames = fxTailFrames
        )

        val isIntroBLoopCleanComplete = rawLoopSpanB > 0
        val durBMs = decB.sourceDurationMs.takeIf { it > 0L }
            ?: st.deckBTrack?.durationMs?.takeIf { it > 0L }
            ?: decB.track.durationMs.takeIf { it > 0L }
            ?: decB.durationMs
        val handoffPosBMs = computePlaylistHandoffPosBMs(
            initialBFrame = bIntroStart,
            playedFrames = wrapFrames.toLong(),
            tempoB = tempoB,
            durBMs = durBMs,
            isIntroBLoopCleanComplete = isIntroBLoopCleanComplete,
            bIntroStart = bIntroStart,
            rawLoopSpanB = rawLoopSpanB,
            fxTailFrames = fxTailFrames
        )
        val handoffFrameB = ((handoffPosBMs * TARGET_SAMPLE_RATE) / 1000L).toInt().coerceIn(0, max(0, framesB - 1))

        val clipStartBMs: Long
        val tailFrames44k: Int
        val extraSafetyFrames44k: Int
        val clipStartFrame44k: Int
        if (overshootMs > 0L) {
            if (overshootMs > handoffPosBMs) return null
            clipStartBMs = (handoffPosBMs - overshootMs).coerceAtLeast(0L)
            tailFrames44k = 0
            // Keep up to 5.0 s of dry Deck B safety frames so ContinuousBridgeAudioSink covers codec swaps seamlessly.
            val maxSafety = (framesB - 1) - handoffFrameB
            extraSafetyFrames44k = min(TARGET_SAMPLE_RATE * 5, maxSafety.coerceAtLeast(0))
            val overshootFrames = ((overshootMs * TARGET_SAMPLE_RATE) / 1000L).toInt()
            clipStartFrame44k = (wrapFrames - overshootFrames).coerceAtLeast(0)
        } else {
            val neededTailFrames = ((bridgeTailInAMs * TARGET_SAMPLE_RATE) / 1000L).toInt().coerceAtLeast(0)
            if (handoffFrameB + neededTailFrames >= framesB - 441) {
                // Extreme deck offset pushes continuation past the 55s decoded buffer; caller uses fallback.
                return null
            }
            clipStartBMs = handoffPosBMs + bridgeTailInAMs
            if (durBMs > 0L && clipStartBMs >= durBMs - 500L) return null
            tailFrames44k = neededTailFrames
            val maxSafety = (framesB - 1) - (handoffFrameB + neededTailFrames)
            extraSafetyFrames44k = min(TARGET_SAMPLE_RATE * 5, maxSafety.coerceAtLeast(0))
            clipStartFrame44k = wrapFrames + neededTailFrames
        }

        val totalFrames44k = wrapFrames + tailFrames44k + extraSafetyFrames44k
        val pcmOut = ShortArray(totalFrames44k * 2)
        val dspState = TransitionDspKernel.TransitionDspState(TARGET_SAMPLE_RATE)
        val blockFrames = AUDIO_BLOCK_FRAMES
        val outBlock = FloatArray(blockFrames * 2)
        var cursorFrames = 0
        var deckAIdx = aWinStart.coerceIn(0, max(0, framesA - 1))
        var stretchedBPos = stretchedB.introStartFrame

        while (cursorFrames < wrapFrames) {
            val inFxTail = fxTailFrames > 0 && cursorFrames >= winFrames && cursorFrames < wrapFrames
            val nextBoundary = if (cursorFrames < winFrames) winFrames else wrapFrames
            val renderFrames = min(
                blockFrames,
                min((wrapFrames - cursorFrames).coerceAtLeast(1), (nextBoundary - cursorFrames).coerceAtLeast(1))
            )
            val progress = (cursorFrames.toFloat() / winFrames.toFloat()).coerceIn(0f, 1f)
            val fxTailGain = if (inFxTail) {
                val tailProg = ((cursorFrames - winFrames).toFloat() / fxTailFrames.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                (1f - tailProg * tailProg).coerceIn(0f, 1f)
            } else 1f
            val activeLoopA = if (!inFxTail) rawLoopSpanA else 0
            val activeLoopB = if (!inFxTail) stretchedB.loopSpanFrames else 0
            val effSpanA = if (activeLoopA > 0) TransitionDspKernel.computeEffectiveLoopSpan(aWinStart, activeLoopA, framesA, isDeckB = false) else 0
            val effSpanB = if (activeLoopB > 0) TransitionDspKernel.computeEffectiveLoopSpan(stretchedB.introStartFrame, activeLoopB, stretchedB.frames, isDeckB = true) else 0

            TransitionDspKernel.renderMixBlock(
                bufA = bufA,
                bufB = stretchedB.pcm44kStereo,
                framesA = framesA,
                framesB = stretchedB.frames,
                startFrameA = deckAIdx,
                startFrameB = stretchedBPos,
                tempoRatioB = 1.0f,
                numFrames = renderFrames,
                progress = progress,
                st = st,
                dsp = dspState,
                outInterleaved = outBlock,
                loopStartFrameA = if (activeLoopA > 0) aWinStart else -1,
                loopSpanFramesA = activeLoopA,
                loopStartFrameB = if (activeLoopB > 0) stretchedB.introStartFrame else -1,
                loopSpanFramesB = activeLoopB,
                inFxTail = inFxTail,
                fxTailGain = fxTailGain,
                startFrameBFrac = 0f
            )

            convertFloatsToPcm16Into(outBlock, pcmOut, cursorFrames * 2, renderFrames * 2)

            val prevCursor = cursorFrames
            cursorFrames += renderFrames
            deckAIdx = if (effSpanA > 0) {
                aWinStart + (((deckAIdx - aWinStart) + renderFrames).coerceAtLeast(0) % effSpanA)
            } else {
                (deckAIdx + renderFrames).coerceAtMost(framesA)
            }
            stretchedBPos = if (prevCursor < winFrames && cursorFrames >= winFrames && stretchedB.loopSpanFrames > 0 && fxTailFrames > 0) {
                (stretchedB.introStartFrame + stretchedB.loopSpanFrames).coerceAtMost(stretchedB.frames)
            } else if (effSpanB > 0) {
                stretchedB.introStartFrame + (((stretchedBPos - stretchedB.introStartFrame) + renderFrames).coerceAtLeast(0) % effSpanB)
            } else {
                (stretchedBPos + renderFrames).coerceAtMost(stretchedB.frames)
            }
        }

        // Append seamless dry Deck B continuation (plus safety tail) so Mix flows uninterrupted into Song B EOF.
        val contFrames = tailFrames44k + extraSafetyFrames44k
        if (contFrames > 0) {
            val rawTrimB = 10.0.pow((st.deckBTrimTenthsDb / 10.0) / 20.0).toFloat()
            val trimBGain = if (rawTrimB.isFinite()) rawTrimB else 1f
            val useLiveStretchedSeam = seamOverlapFrames > 0 && stretchedBPos < stretchedB.frames
            val seamFadeFrames = if (useLiveStretchedSeam) {
                min(contFrames, min(seamOverlapFrames, stretchedB.frames - stretchedBPos))
            } else {
                min(contFrames, (TARGET_SAMPLE_RATE * 0.008f).toInt().coerceAtLeast(1))
            }
            val lastMixL = if (wrapFrames > 0) pcmOut[(wrapFrames - 1) * 2].toFloat() else 0f
            val lastMixR = if (wrapFrames > 0) pcmOut[(wrapFrames - 1) * 2 + 1].toFloat() else 0f
            for (i in 0 until contFrames) {
                val fb = (handoffFrameB + i).coerceIn(0, framesB - 1)
                var sL = bufB[fb * 2].toFloat() * trimBGain
                var sR = bufB[fb * 2 + 1].toFloat() * trimBGain
                if (i < seamFadeFrames) {
                    val t = (i.toFloat() / seamFadeFrames.toFloat()).coerceIn(0f, 1f)
                    val wOld = cos(t * (PI.toFloat() * 0.5f))
                    val wNew = sin(t * (PI.toFloat() * 0.5f))
                    val oldL: Float
                    val oldR: Float
                    if (useLiveStretchedSeam) {
                        val sbIdx = (stretchedBPos + i).coerceIn(0, stretchedB.frames - 1)
                        oldL = stretchedB.pcm44kStereo[sbIdx * 2].toFloat() * trimBGain
                        oldR = stretchedB.pcm44kStereo[sbIdx * 2 + 1].toFloat() * trimBGain
                    } else {
                        oldL = lastMixL
                        oldR = lastMixR
                    }
                    sL = oldL * wOld + sL * wNew
                    sR = oldR * wOld + sR * wNew
                }
                val dst = (wrapFrames + i) * 2
                pcmOut[dst] = sL.roundToInt().coerceIn(-32768, 32767).toShort()
                pcmOut[dst + 1] = sR.roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }

        val toTrack = st.deckBTrack ?: decB.track
        val fromTrack = st.deckATrack ?: decA.track
        val uiTakeoverFrac = computeUiTakeoverFraction(st)
        val deckBStartPosMs = (bIntroStart.toLong() * 1000L) / TARGET_SAMPLE_RATE
        val artworkPromoteFrac = computeWaveformPromoteFraction(
            pcmA = bufA,
            pcmB = bufB,
            aWinStartFrame = aWinStart,
            bIntroStartFrame = bIntroStart,
            winFrames = winFrames,
            tempoRatioB = tempoB,
            rawLoopSpanB = rawLoopSpanB,
            volumeStyle = st.volumeStyle,
            bars = st.transitionBars,
            midpointBias = st.customVolumeMidpoint,
            customVolumeFloorB = st.customVolumeFloorB
        )

        return MixSplicePlan(
            edgeKey = edgeKey,
            fromTrackId = fromTrack.id,
            toTrack = toTrack,
            toMediaUri = toMediaUri,
            pcm44kStereo = pcmOut,
            mixTotalFrames44k = wrapFrames,
            winFrames44k = winFrames,
            totalFrames44k = totalFrames44k,
            triggerPosAMs = triggerPosAMs,
            mixEndInAMs = mixEndInAMs,
            fullDurAMs = fullDurAMs,
            overshootMs = overshootMs,
            handoffPosBMs = handoffPosBMs,
            clipStartBMs = clipStartBMs,
            deckBStartPosMs = deckBStartPosMs,
            deckBTempoRatio = tempoB,
            uiTakeoverFrac = uiTakeoverFrac,
            activeClipOffsetMsA = activeClipOffsetMsA,
            fromDurationMs = fullDurAMs,
            presetName = st.preset.name,
            transitionBars = st.transitionBars,
            isIntroBLoopCleanComplete = isIntroBLoopCleanComplete,
            bIntroStartFrame44k = bIntroStart,
            rawLoopSpanB44k = rawLoopSpanB,
            fxTailFrames44k = fxTailFrames,
            pinnedMediaPath = pinnedMediaPath,
            artworkPromoteFrac = artworkPromoteFrac,
            clipStartFrame44k = clipStartFrame44k.coerceIn(0, max(0, totalFrames44k - 1))
        )
    }

    private fun convertFloatsToPcm16Into(src: FloatArray, dst: ShortArray, dstOffset: Int, count: Int) {
        for (i in 0 until count) {
            val s = src[i]
            val clamped = if (s.isFinite()) s.coerceIn(-1f, 1f) else 0f
            dst[dstOffset + i] = (clamped * 32768f).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }

    fun startPlaylistTransitionPlayback(
        startOffsetMs: Long = 0L,
        wakeLeadMs: Long = 0L,
        onAudioStarted: () -> Unit = {},
        onWakeExoPlayer: () -> Unit = {},
        onProgress: (progress: Float, deckBPosMs: Long) -> Unit = { _, _ -> },
        onUiTakeover: (deckBPosMs: Long) -> Unit = {},
        onComplete: (handoffPosBMs: Long) -> Unit,
        onAborted: () -> Unit = {}
    ): Boolean = synchronized(startStopLock) {
        val mainHandler = Handler(Looper.getMainLooper())
        val callbackFired = AtomicBoolean(false)
        val audioStartedFired = AtomicBoolean(false)
        val wakeExoFired = AtomicBoolean(false)
        val uiTakeoverFired = AtomicBoolean(false)
        fun fireAudioStarted() {
            if (audioStartedFired.compareAndSet(false, true)) {
                mainHandler.post { onAudioStarted() }
            }
        }
        fun fireWakeExo() {
            if (wakeExoFired.compareAndSet(false, true)) {
                mainHandler.post { onWakeExoPlayer() }
            }
        }
        fun fireComplete(handoffMs: Long) {
            if (callbackFired.compareAndSet(false, true)) {
                mainHandler.post { onComplete(handoffMs) }
            }
        }
        fun fireAborted() {
            if (callbackFired.compareAndSet(false, true)) {
                mainHandler.post { onAborted() }
            }
        }

        data class BridgeSetup(
            val st: StudioUiState,
            val decA: DecodedDeckBuffer,
            val decB: DecodedDeckBuffer,
            val token: Long
        )
        val setup = synchronized(playbackLock) {
            val curSt = _state.value
            val curA = deckABuffer
            val curB = deckBBuffer
            if (curA == null || curB == null || curSt.preset == TransitionPreset.NO_TRANSITION) {
                null
            } else {
                stopRequested = false
                pendingSeekFraction.set(null)
                pendingFadeOutState.set(null)
                BridgeSetup(curSt, curA, curB, playTokenSeq.incrementAndGet())
            }
        } ?: return@synchronized false
        val st = setup.st
        val decA = setup.decA
        val decB = setup.decB
        val myToken = setup.token

        val (aWinStart, winFrames) = computeTransitionWindowFrames(st, decA, decB)
        val bIntroStart = computeDeckBIntroStartFrame(st, decA, decB)
        val fxTailFrames = computeFxTailFrames(st, decA, decB)
        val wrapFrames = winFrames + fxTailFrames
        if (wrapFrames <= 0 || winFrames <= 0) return@synchronized false

        val timing = computePlaylistTransitionTiming(st, decA, decB)
        if (startOffsetMs > (timing.transitionWindowMs * 0.35f).toLong()) {
            runCatching {
                Log.d(
                    "SpofyMixAudit",
                    "playlistBridgeSkippedLate startOffMs=$startOffsetMs winMs=${timing.transitionWindowMs}"
                )
            }
            return@synchronized false
        }
        val initialCursorFrames = ((startOffsetMs.coerceAtLeast(0L) * TARGET_SAMPLE_RATE) / 1000L)
            .toInt()
            .coerceIn(0, max(0, winFrames - 1))
        val initialFrac = (initialCursorFrames.toFloat() / winFrames.toFloat()).coerceIn(0f, 1f)
        positionDecksForTransitionFraction(initialFrac)
        val initialBFrame = deckBFrameIdx
        val uiTakeoverFrac = computeUiTakeoverFraction(st)
        fun maybeFireUiTakeover(prog: Float, currentBPosMs: Long) {
            if (prog >= uiTakeoverFrac && uiTakeoverFired.compareAndSet(false, true)) {
                mainHandler.post { onUiTakeover(currentBPosMs) }
            }
        }

        val audioOut = createPlaybackAudioTrack() ?: return@synchronized false
        val (track, isFloat) = audioOut

        val trackReleased = AtomicBoolean(false)
        var abortedDuringSetup = false
        val registeredOk = runCatching {
            synchronized(playbackLock) {
                if (stopRequested || playTokenSeq.get() != myToken) {
                    abortedDuringSetup = true
                    false
                } else {
                    activeAudioTrack = track
                    activeTrackReleased = trackReleased
                    true
                }
            }
        }.getOrDefault(false)

        if (!registeredOk) {
            releaseAudioTrackSafely(track, trackReleased)
            synchronized(playbackLock) {
                if (activeAudioTrack === track) {
                    activeAudioTrack = null
                    activeTrackReleased = null
                }
            }
            if (abortedDuringSetup) fireAborted()
            return@synchronized false
        }

        val wakeLeadFrames = ((wakeLeadMs.coerceAtLeast(0L) * TARGET_SAMPLE_RATE) / 1000L)
            .toInt()
            .coerceIn(0, max(0, wrapFrames / 2))

        val worker = Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
            val blockFrames = AUDIO_BLOCK_FRAMES
            val outBlock = FloatArray(blockFrames * 2)
            val pcm16Block = if (!isFloat) ShortArray(blockFrames * 2) else null
            val dspState = TransitionDspKernel.TransitionDspState(TARGET_SAMPLE_RATE)
            fun writeAudioOut(
                totalSamples: Int,
                shouldAbort: () -> Boolean
            ): Int = if (isFloat || pcm16Block == null) {
                writeFloatsWithRetry(
                    totalFloats = totalSamples,
                    shouldAbort = shouldAbort,
                    writeFn = { off, count ->
                        runCatching { track.write(outBlock, off, count, AudioTrack.WRITE_BLOCKING) }.getOrElse { -1 }
                    }
                )
            } else {
                convertFloatsToPcm16(outBlock, pcm16Block, totalSamples)
                writeShortsWithRetry(
                    totalShorts = totalSamples,
                    shouldAbort = shouldAbort,
                    writeFn = { off, count ->
                        runCatching { track.write(pcm16Block, off, count, AudioTrack.WRITE_BLOCKING) }.getOrElse { -1 }
                    }
                )
            }
            val fadeInTotal = (TARGET_SAMPLE_RATE * 0.008f).toInt().coerceAtLeast(1)
            val fadeOutAbortFrames = (TARGET_SAMPLE_RATE * 0.020f).toInt().coerceAtLeast(1)
            val handoffRampFrames = (TARGET_SAMPLE_RATE * 0.065f).toInt().coerceAtLeast(1)
            var fadeInRemaining = fadeInTotal
            var cursorFrames = initialCursorFrames
            var deckBPhasePos = deckBFrameIdx.toDouble()
            var lastEmitNs = 0L
            var completedCleanly = false
            var totalWrittenFrames = 0L
            var trackPlayStarted = false
            var preRollBlocks = 0
            val bufA = decA.interleavedStereo44k
            val bufB = decB.interleavedStereo44k
            val framesA = bufA.size / 2
            val framesB = bufB.size / 2
            val tempoB = computeDeckBTempoRatio(st, decA, decB)
            val loopSpan = computeLoopSpanFrames(st, decA, decB)
            val rawLoopSpanA = if (st.loopTarget == LoopTarget.OUTRO_A && loopSpan > 0 && framesA > aWinStart) {
                min(loopSpan, framesA - aWinStart)
            } else 0
            val rawLoopSpanB = if (st.loopTarget == LoopTarget.INTRO_B && loopSpan > 0 && framesB > bIntroStart) {
                min(loopSpan, framesB - bIntroStart)
            } else 0
            val stretchedB = PitchPreservingTimeStretcher.prepareStretchedDeckBSlice(
                bufB = bufB,
                bIntroStart = bIntroStart,
                neededOutputFrames = wrapFrames,
                tempoRatioB = tempoB,
                rawLoopSpanB = rawLoopSpanB,
                loopFadeMargin = LOOP_CROSSFADE_SAMPLES,
                sampleRateHz = TARGET_SAMPLE_RATE,
                fxTailFrames = fxTailFrames
            )
            val initEffLoopB = if (stretchedB.loopSpanFrames > 0) {
                TransitionDspKernel.computeEffectiveLoopSpan(stretchedB.introStartFrame, stretchedB.loopSpanFrames, stretchedB.frames, isDeckB = true)
            } else 0
            var stretchedBPos = if (initEffLoopB > 0) {
                stretchedB.introStartFrame + (initialCursorFrames.coerceAtLeast(0) % initEffLoopB)
            } else {
                (stretchedB.introStartFrame + initialCursorFrames.coerceAtLeast(0)).coerceIn(0, max(0, stretchedB.frames - 1))
            }

            fun ensureTrackStartedAndNotify() {
                if (trackPlayStarted) return
                val startedNow = runCatching {
                    track.play()
                    track.playState == AudioTrack.PLAYSTATE_PLAYING
                }.getOrDefault(false)
                trackPlayStarted = startedNow
                if (startedNow) {
                    val waitDeadline = SystemClock.elapsedRealtime() + 55L
                    while (!stopRequested &&
                        !Thread.currentThread().isInterrupted &&
                        playTokenSeq.get() == myToken &&
                        SystemClock.elapsedRealtime() < waitDeadline
                    ) {
                        val head = runCatching { track.playbackHeadPosition.toLong() and 0xFFFFFFFFL }.getOrDefault(0L)
                        if (head > 0L) break
                        try {
                            Thread.sleep(3)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                            break
                        }
                    }
                    fireAudioStarted()
                }
            }

            runCatching {
                Log.d(
                    "SpofyMixAudit",
                    "playlistBridgeStart preset=${st.preset.name} bars=${st.transitionBars} winMs=${timing.transitionWindowMs} " +
                        "fxTailMs=${timing.fxTailMs} handoffPosBMs=${timing.handoffPosBMs} offA=${timing.deckAOffsetMs} offB=${timing.deckBOffsetMs} startOffMs=$startOffsetMs wakeLeadMs=$wakeLeadMs takeoverFrac=$uiTakeoverFrac"
                )
            }
            if (initialFrac >= uiTakeoverFrac) {
                val startBMs = (initialBFrame.toLong() * 1000L) / TARGET_SAMPLE_RATE
                maybeFireUiTakeover(initialFrac, startBMs)
            }

            try {
                while (!Thread.currentThread().isInterrupted && playTokenSeq.get() == myToken) {
                    if (stopRequested) {
                        val fadeFrames = min(blockFrames, fadeOutAbortFrames)
                        val progressNow = (cursorFrames.toFloat() / winFrames.toFloat()).coerceIn(0f, 1f)
                        val bInt = deckBPhasePos.toInt()
                        val bFrac = (deckBPhasePos - bInt).toFloat()
                        TransitionDspKernel.renderMixBlock(
                            bufA = bufA,
                            bufB = bufB,
                            framesA = framesA,
                            framesB = framesB,
                            startFrameA = deckAFrameIdx,
                            startFrameB = bInt,
                            tempoRatioB = tempoB,
                            numFrames = fadeFrames,
                            progress = progressNow,
                            st = st,
                            dsp = dspState,
                            outInterleaved = outBlock,
                            inFxTail = fxTailFrames > 0 && cursorFrames >= winFrames && cursorFrames < wrapFrames,
                            fxTailGain = 1f,
                            startFrameBFrac = bFrac
                        )
                        val denom = max(1, fadeFrames - 1).toFloat()
                        for (i in 0 until fadeFrames) {
                            val g = (0.5f * (1f + cos(PI.toFloat() * (i.toFloat() / denom)))).coerceIn(0f, 1f)
                            outBlock[i * 2] *= g
                            outBlock[i * 2 + 1] *= g
                        }
                        writeAudioOut(
                            totalSamples = fadeFrames * 2,
                            shouldAbort = { Thread.currentThread().isInterrupted || playTokenSeq.get() != myToken }
                        )
                        break
                    }

                    val inFxTail = fxTailFrames > 0 && cursorFrames >= winFrames && cursorFrames < wrapFrames
                    val nextBoundary = if (cursorFrames < winFrames) winFrames else wrapFrames
                    val renderFrames = min(
                        blockFrames,
                        min((wrapFrames - cursorFrames).coerceAtLeast(1), (nextBoundary - cursorFrames).coerceAtLeast(1))
                    )
                    val progress = (cursorFrames.toFloat() / winFrames.toFloat()).coerceIn(0f, 1f)
                    val fxTailGain = if (inFxTail) {
                        val tailProg = ((cursorFrames - winFrames).toFloat() / fxTailFrames.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        (1f - tailProg * tailProg).coerceIn(0f, 1f)
                    } else 1f
                    val activeLoopA = if (!inFxTail) rawLoopSpanA else 0
                    val activeLoopB = if (!inFxTail) stretchedB.loopSpanFrames else 0
                    val effSpanA = if (activeLoopA > 0) TransitionDspKernel.computeEffectiveLoopSpan(aWinStart, activeLoopA, framesA, isDeckB = false) else 0
                    val effSpanB = if (activeLoopB > 0) TransitionDspKernel.computeEffectiveLoopSpan(stretchedB.introStartFrame, activeLoopB, stretchedB.frames, isDeckB = true) else 0

                    TransitionDspKernel.renderMixBlock(
                        bufA = bufA,
                        bufB = stretchedB.pcm44kStereo,
                        framesA = framesA,
                        framesB = stretchedB.frames,
                        startFrameA = deckAFrameIdx,
                        startFrameB = stretchedBPos,
                        tempoRatioB = 1.0f,
                        numFrames = renderFrames,
                        progress = progress,
                        st = st,
                        dsp = dspState,
                        outInterleaved = outBlock,
                        loopStartFrameA = if (activeLoopA > 0) aWinStart else -1,
                        loopSpanFramesA = activeLoopA,
                        loopStartFrameB = if (activeLoopB > 0) stretchedB.introStartFrame else -1,
                        loopSpanFramesB = activeLoopB,
                        inFxTail = inFxTail,
                        fxTailGain = fxTailGain,
                        startFrameBFrac = 0f
                    )

                    if (fadeInRemaining > 0) {
                        val n = min(renderFrames, fadeInRemaining)
                        for (i in 0 until n) {
                            val done = (fadeInTotal - fadeInRemaining + i).toFloat() / fadeInTotal.toFloat()
                            val g = (0.5f * (1f - cos(PI.toFloat() * done.coerceIn(0f, 1f)))).coerceIn(0f, 1f)
                            outBlock[i * 2] *= g
                            outBlock[i * 2 + 1] *= g
                        }
                        fadeInRemaining -= n
                    }
                    if (cursorFrames + renderFrames >= wrapFrames) {
                        val rampN = min(renderFrames, handoffRampFrames)
                        val startIdx = renderFrames - rampN
                        val denom = max(1, rampN - 1).toFloat()
                        for (i in 0 until rampN) {
                            val g = (0.5f * (1f + cos(PI.toFloat() * (i.toFloat() / denom)))).coerceIn(0f, 1f)
                            outBlock[(startIdx + i) * 2] *= g
                            outBlock[(startIdx + i) * 2 + 1] *= g
                        }
                    }

                    val reqFloats = renderFrames * 2
                    val written = writeAudioOut(
                        totalSamples = reqFloats,
                        shouldAbort = { stopRequested || Thread.currentThread().isInterrupted || playTokenSeq.get() != myToken }
                    )
                    if (written > 0) {
                        totalWrittenFrames += (written / 2).toLong()
                        preRollBlocks++
                        // Pre-fill 2 blocks (~46ms) before track.play() so AudioFlinger emits audio instantly.
                        if (!trackPlayStarted && (preRollBlocks >= 2 || cursorFrames + renderFrames >= wrapFrames)) {
                            ensureTrackStartedAndNotify()
                        }
                    }
                    if (written < 0 || Thread.currentThread().isInterrupted) break
                    if (written < reqFloats) {
                        if (stopRequested) continue
                        break
                    }

                    val prevCursor = cursorFrames
                    cursorFrames += renderFrames
                    deckAFrameIdx = if (effSpanA > 0) {
                        aWinStart + (((deckAFrameIdx - aWinStart) + renderFrames).coerceAtLeast(0) % effSpanA)
                    } else {
                        (deckAFrameIdx + renderFrames).coerceAtMost(framesA)
                    }
                    val advB = renderFrames.toDouble() * tempoB.toDouble()
                    val rawEffSpanB = if (activeLoopB > 0 && rawLoopSpanB > 0) {
                        TransitionDspKernel.computeEffectiveLoopSpan(bIntroStart, rawLoopSpanB, framesB, isDeckB = true)
                    } else 0
                    deckBPhasePos = if (prevCursor < winFrames && cursorFrames >= winFrames && rawLoopSpanB > 0 && fxTailFrames > 0) {
                        (bIntroStart + rawLoopSpanB).toDouble().coerceAtMost(framesB.toDouble())
                    } else if (rawEffSpanB > 0) {
                        bIntroStart.toDouble() + (((deckBPhasePos - bIntroStart.toDouble()) + advB).coerceAtLeast(0.0) % rawEffSpanB.toDouble())
                    } else {
                        (deckBPhasePos + advB).coerceAtMost(framesB.toDouble())
                    }
                    stretchedBPos = if (prevCursor < winFrames && cursorFrames >= winFrames && stretchedB.loopSpanFrames > 0 && fxTailFrames > 0) {
                        (stretchedB.introStartFrame + stretchedB.loopSpanFrames).coerceAtMost(stretchedB.frames)
                    } else if (effSpanB > 0) {
                        stretchedB.introStartFrame + (((stretchedBPos - stretchedB.introStartFrame) + renderFrames).coerceAtLeast(0) % effSpanB)
                    } else {
                        (stretchedBPos + renderFrames).coerceAtMost(stretchedB.frames)
                    }
                    deckBFrameIdx = deckBPhasePos.toInt().coerceIn(0, max(0, framesB - 1))

                    val progOut = (cursorFrames.toFloat() / winFrames.toFloat()).coerceIn(0f, 1f)
                    val currentBMs = (deckBPhasePos.roundToLong() * 1000L) / TARGET_SAMPLE_RATE
                    maybeFireUiTakeover(progOut, currentBMs)

                    // Wake paused ExoPlayer silently while Mix keeps playing the exact same beat window.
                    if (wakeLeadFrames > 0 && (wrapFrames - cursorFrames) <= wakeLeadFrames) {
                        fireWakeExo()
                    }

                    val nowNs = System.nanoTime()
                    if (nowNs - lastEmitNs >= 80_000_000L) {
                        lastEmitNs = nowNs
                        mainHandler.post { onProgress(progOut, currentBMs) }
                    }

                    if (cursorFrames >= wrapFrames) {
                        ensureTrackStartedAndNotify()
                        completedCleanly = !stopRequested && playTokenSeq.get() == myToken
                        break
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
                    }
                }
                if (completedCleanly) {
                    runCatching {
                        if (track.state == AudioTrack.STATE_INITIALIZED) {
                            track.stop()
                        }
                    }
                    // Mix ramps down smoothly over final 65ms while already-woken ExoPlayer ramps up 0 -> 1.
                    val overlapLeadFrames = (TARGET_SAMPLE_RATE * 0.065f).toLong()
                    val deadline = SystemClock.elapsedRealtime() + 400L
                    while (!stopRequested &&
                        !Thread.currentThread().isInterrupted &&
                        playTokenSeq.get() == myToken &&
                        SystemClock.elapsedRealtime() < deadline
                    ) {
                        val head = runCatching { track.playbackHeadPosition.toLong() and 0xFFFFFFFFL }.getOrDefault(0L)
                        if (head + overlapLeadFrames >= totalWrittenFrames) break
                        try {
                            Thread.sleep(6)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                            break
                        }
                    }
                    val durBMs = decB.sourceDurationMs.takeIf { it > 0L }
                        ?: st.deckBTrack?.durationMs?.takeIf { it > 0L }
                        ?: decB.track.durationMs.takeIf { it > 0L }
                        ?: decB.durationMs
                    val isIntroBLoopCleanComplete = rawLoopSpanB > 0 && !stopRequested && cursorFrames >= wrapFrames
                    val actualHandoffMs = computePlaylistHandoffPosBMs(
                        initialBFrame = initialBFrame,
                        playedFrames = totalWrittenFrames,
                        tempoB = tempoB,
                        durBMs = durBMs,
                        isIntroBLoopCleanComplete = isIntroBLoopCleanComplete,
                        bIntroStart = bIntroStart,
                        rawLoopSpanB = rawLoopSpanB,
                        fxTailFrames = fxTailFrames
                    )
                    runCatching {
                        Log.d(
                            "SpofyMixAudit",
                            "playlistBridgeDone writtenFrames=$totalWrittenFrames " +
                                "handoffMs=$actualHandoffMs timedHandoffMs=${timing.handoffPosBMs} introLoopClean=$isIntroBLoopCleanComplete"
                        )
                    }
                    fireComplete(actualHandoffMs)
                    val drainDeadline = SystemClock.elapsedRealtime() + 140L
                    while (!stopRequested &&
                        !Thread.currentThread().isInterrupted &&
                        playTokenSeq.get() == myToken &&
                        SystemClock.elapsedRealtime() < drainDeadline
                    ) {
                        val head = runCatching { track.playbackHeadPosition.toLong() and 0xFFFFFFFFL }.getOrDefault(0L)
                        if (head >= totalWrittenFrames) break
                        try {
                            Thread.sleep(6)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                            break
                        }
                    }
                    releaseAudioTrackSafely(track, trackReleased, flushFirst = false)
                    releasePlaylistTransitionBuffers()
                } else {
                    releaseAudioTrackSafely(track, trackReleased, flushFirst = true)
                    fireAborted()
                }
            }
        }, "spofy-playlist-mix").apply { isDaemon = true }

        synchronized(playbackLock) {
            if (stopRequested || playTokenSeq.get() != myToken) {
                if (activeAudioTrack === track) {
                    activeAudioTrack = null
                    activeTrackReleased = null
                }
                abortedDuringSetup = true
            } else {
                playThread = worker
            }
        }
        if (abortedDuringSetup) {
            releaseAudioTrackSafely(track, trackReleased)
            fireAborted()
            return@synchronized false
        }
        worker.start()
        true
    }

    fun stopPlaylistTransition() {
        stopPlaybackInternal(expectedToken = null)
    }

    fun releasePlaylistTransitionBuffers() {
        synchronized(playbackLock) {
            deckABuffer = null
            deckBBuffer = null
        }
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

        val blockFrames = AUDIO_BLOCK_FRAMES
        val outBlock = FloatArray(blockFrames * 2)
        val pcm16Bytes = ByteArray(blockFrames * 4)
        val dsp = TransitionDspKernel.TransitionDspState(TARGET_SAMPLE_RATE)
        val exportStretchedB = PitchPreservingTimeStretcher.prepareStretchedDeckBSlice(
            bufB = bufB.interleavedStereo44k,
            bIntroStart = bIntro,
            neededOutputFrames = winFrames + fxTailFrames,
            tempoRatioB = tempoB,
            rawLoopSpanB = loopSpanB,
            loopFadeMargin = LOOP_CROSSFADE_SAMPLES,
            sampleRateHz = TARGET_SAMPLE_RATE,
            fxTailFrames = fxTailFrames
        )
        val exportEndFadeFrames = (TARGET_SAMPLE_RATE * 0.022f).toInt()
        val exportFadeInFrames = (TARGET_SAMPLE_RATE * 0.015f).toInt()
        val exportHandoffMs = computePlaylistHandoffPosBMs(
            initialBFrame = bIntro,
            playedFrames = (winFrames + fxTailFrames).toLong(),
            tempoB = tempoB,
            durBMs = bufB.sourceDurationMs.takeIf { it > 0L } ?: bufB.durationMs,
            isIntroBLoopCleanComplete = loopSpanB > 0,
            bIntroStart = bIntro,
            rawLoopSpanB = loopSpanB,
            fxTailFrames = fxTailFrames
        )
        val exportTailBaseB = ((exportHandoffMs * TARGET_SAMPLE_RATE) / 1000L).toInt().coerceIn(0, max(0, framesB - 1))
        val fxEndCursorTotal = leadFramesA + winFrames + fxTailFrames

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
                val inDryTailB = frameCursor >= fxEndCursorTotal
                val inFxTail = fxTailFrames > 0 &&
                    frameCursor >= leadFramesA + winFrames &&
                    frameCursor < leadFramesA + winFrames + fxTailFrames
                val fxTailGain = if (!inFxTail || fxTailFrames <= 0) {
                    if (fxTailFrames > 0 && frameCursor >= leadFramesA + winFrames + fxTailFrames) 0f else 1f
                } else {
                    val tailPos = (frameCursor - (leadFramesA + winFrames)).toFloat() / fxTailFrames.toFloat()
                    if (tailPos < 0.8f) 1f else (0.5f * (1f + cos(PI.toFloat() * ((tailPos - 0.8f) / 0.2f)))).coerceIn(0f, 1f)
                }

                if (inDryTailB) {
                    TransitionDspKernel.renderMixBlock(
                        bufA = bufA.interleavedStereo44k,
                        bufB = bufB.interleavedStereo44k,
                        framesA = framesA,
                        framesB = framesB,
                        startFrameA = posA,
                        startFrameB = exportTailBaseB + (frameCursor - fxEndCursorTotal),
                        tempoRatioB = 1.0f,
                        numFrames = count,
                        progress = 1f,
                        st = st,
                        dsp = dsp,
                        outInterleaved = outBlock,
                        loopStartFrameA = -1,
                        loopSpanFramesA = 0,
                        loopStartFrameB = -1,
                        loopSpanFramesB = 0,
                        inFxTail = false,
                        fxTailGain = 0f,
                        startFrameBFrac = 0f
                    )
                } else {
                    val useStretched = frameCursor >= leadFramesA
                    val stretchedPosB = if (!useStretched) {
                        Int.MAX_VALUE
                    } else if (!inWindow && exportStretchedB.loopSpanFrames > 0) {
                        exportStretchedB.introStartFrame + exportStretchedB.loopSpanFrames + (frameCursor - winEndCursor)
                    } else {
                        exportStretchedB.introStartFrame + (frameCursor - leadFramesA)
                    }
                    TransitionDspKernel.renderMixBlock(
                        bufA = bufA.interleavedStereo44k,
                        bufB = if (useStretched) exportStretchedB.pcm44kStereo else bufB.interleavedStereo44k,
                        framesA = framesA,
                        framesB = if (useStretched) exportStretchedB.frames else framesB,
                        startFrameA = posA,
                        startFrameB = stretchedPosB,
                        tempoRatioB = 1.0f,
                        numFrames = count,
                        progress = progress,
                        st = st,
                        dsp = dsp,
                        outInterleaved = outBlock,
                        loopStartFrameA = if (inWindow && loopSpanA > 0) aStart else -1,
                        loopSpanFramesA = if (inWindow) loopSpanA else 0,
                        loopStartFrameB = if (inWindow && exportStretchedB.loopSpanFrames > 0) exportStretchedB.introStartFrame else -1,
                        loopSpanFramesB = if (inWindow) exportStretchedB.loopSpanFrames else 0,
                        inFxTail = inFxTail,
                        fxTailGain = fxTailGain,
                        startFrameBFrac = 0f
                    )
                }
                val fadeInRem = (exportFadeInFrames - frameCursor).coerceAtLeast(0)
                if (fadeInRem > 0 || frameCursor + count >= totalFrames - exportEndFadeFrames) {
                    for (i in 0 until count) {
                        val g = computeEdgeFadeGain(
                            sampleOffsetInBlock = i,
                            cursorFrames = frameCursor,
                            wrapFrames = totalFrames,
                            tailFadeFrames = exportEndFadeFrames,
                            fadeInRemainingFrames = fadeInRem,
                            fadeInTotalFrames = exportFadeInFrames
                        )
                        outBlock[i * 2] *= g
                        outBlock[i * 2 + 1] *= g
                    }
                }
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
                val diskFile = studioMediaFileFor(track.externalId)
                val safeName = diskFile.name.removeSuffix(".media")
                // Atomic cache-hit check + refcount registration prevents trimStudioMediaCache TOCTOU deletion
                val cacheHit = synchronized(studioMediaLock) {
                    if (diskFile.exists() && diskFile.length() >= 4_096L) {
                        diskFile.setLastModified(System.currentTimeMillis())
                        activeDecodePathCounts[diskFile.absolutePath] = (activeDecodePathCounts[diskFile.absolutePath] ?: 0) + 1
                        registeredInLock = true
                        true
                    } else {
                        false
                    }
                }
                if (!cacheHit) {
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
                                preferM4a = true,
                                fallbackTitle = track.title,
                                fallbackArtist = track.artist,
                                fallbackDurationMs = track.durationMs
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
                                        excludeUrl = firstUrl,
                                        fallbackTitle = track.title,
                                        fallbackArtist = track.artist,
                                        fallbackDurationMs = track.durationMs
                                    )
                                    YouTubeChunkedDownloader.downloadToFile(okHttpClient, resolved.streamUrl, partFile)
                                }
                            }
                        }
                        if (partFile.length() < 4_096L) {
                            error("File media Studio terlalu kecil atau korup.")
                        }
                        synchronized(studioMediaLock) {
                            if (!activeDecodePathCounts.containsKey(diskFile.absolutePath) &&
                                diskFile.absolutePath != activePinnedPlaybackMediaPath &&
                                diskFile.absolutePath != preloadedPinnedPlaybackMediaPath
                            ) {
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
                }
                sourcePath = diskFile.absolutePath
                sourceUri = null
            }

            if (sourcePath != null && !registeredInLock) {
                synchronized(studioMediaLock) {
                    activeDecodePathCounts[sourcePath] = (activeDecodePathCounts[sourcePath] ?: 0) + 1
                }
            }
            val decodedPcm = try {
                decodeWithMediaCodec(sourcePath, sourceUri, isDeckA = isDeckA, shouldCancel = shouldCancel)
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                if (sourcePath != null && SecurityGuard.isWithinDirectory(studioMediaDir, File(sourcePath))) {
                    synchronized(studioMediaLock) {
                        if ((activeDecodePathCounts[sourcePath] ?: 0) <= 1 &&
                            sourcePath != activePinnedPlaybackMediaPath &&
                            sourcePath != preloadedPinnedPlaybackMediaPath
                        ) {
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
            val pcm44k = decodedPcm.pcm44k
            if (pcm44k.isEmpty()) error("Audio PCM kosong atau format tidak didukung.")
            val durationMs = (pcm44k.size / 2 * 1000L) / TARGET_SAMPLE_RATE
            val dbDurMs = try {
                dao.getTrackById(track.id)?.durationMs ?: 0L
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                0L
            }
            val sourceDurationMs = decodedPcm.sourceDurationMs.takeIf { it > 0L }
                ?: track.durationMs.takeIf { it > 0L }
                ?: dbDurMs.takeIf { it > 0L }
                ?: durationMs
            val mono22 = CuepointBeatAnalyzer.downmixPcm16StereoToMono22050(pcm44k)
            val diag = CuepointBeatAnalyzer.analyzeWithDiagnostics(mono22, sourceDurationMs)
            val analysis = diag.analysis
            val waveform = extractRgbWaveform(pcm44k, barCount = 720)
            val keyLabel = detectCamelotKeyFromMono(mono22, TARGET_SAMPLE_RATE / 2)
            runCatching {
                Log.d(
                    "SpofyMixAudit",
                    "decodeDone deck=${if (isDeckA) "A" else "B"} id=${track.id} " +
                        "passedDurMs=${track.durationMs} dbDurMs=$dbDurMs containerDurMs=${decodedPcm.sourceDurationMs} " +
                        "sourceDurMs=$sourceDurationMs decodedDurMs=$durationMs bpm=${analysis.estimatedBpmTenths} " +
                        "conf=${analysis.beatGridConfidence} r=${diag.acPeakCorr} nf=${diag.acNoiseFloor} " +
                        "acSig=${diag.acSignal} ioiD=${diag.ioiDensity} clar=${diag.acPeakClarity} onsets=${diag.onsetCount}"
                )
            }
            DecodedDeckBuffer(
                track = track.copy(durationMs = sourceDurationMs),
                interleavedStereo44k = pcm44k,
                durationMs = durationMs,
                analysis = analysis,
                waveformPeaks = waveform,
                keyLabel = keyLabel,
                sourceDurationMs = sourceDurationMs,
                outroReachedEof = decodedPcm.reachedEof
            )
        }

    private fun trimStudioMediaCache() {
        synchronized(studioMediaLock) {
            runCatching {
                val files = studioMediaDir.listFiles()
                    ?.filter {
                        !it.name.endsWith(".part") &&
                            it.absolutePath !in activeDecodePathCounts.keys &&
                            it.absolutePath != activePinnedPlaybackMediaPath &&
                            it.absolutePath != preloadedPinnedPlaybackMediaPath
                    }
                    ?.sortedByDescending { it.lastModified() }
                    ?: return
                var totalBytes = 0L
                for ((idx, f) in files.withIndex()) {
                    totalBytes += f.length()
                    if (idx >= 8 || totalBytes > 64L * 1024L * 1024L) {
                        f.delete()
                    }
                }
            }
        }
    }

    /**
     * Full-rate (stride = 1, anti-aliased) complementary 3-band RMS waveform extractor mapped
     * proportionally 1:1 across 100% of [pcm44k] frames (no 4x decimation, no subtraction comb error).
     */
    internal fun extractRgbWaveform(
        pcm44k: ShortArray,
        barCount: Int,
        sampleRate: Int = TARGET_SAMPLE_RATE
    ): List<RgbWaveformBin> {
        val totalFrames = pcm44k.size / 2
        if (totalFrames <= 0 || barCount <= 0) return List(barCount.coerceAtLeast(1)) { RgbWaveformBin(0.25f, 0.25f, 0.25f) }
        val lows = FloatArray(barCount)
        val mids = FloatArray(barCount)
        val highs = FloatArray(barCount)
        var maxEnergy = 0.001f

        val sr = sampleRate.coerceAtLeast(8_000).toFloat()
        val alphaLow = (1.0 - exp(-2.0 * PI * 220.0 / sr)).toFloat().coerceIn(0.001f, 0.5f)
        val alphaHigh = (1.0 - exp(-2.0 * PI * 2_200.0 / sr)).toFloat().coerceIn(0.05f, 0.9f)
        var lpLow = 0f
        var lpHigh = 0f

        for (b in 0 until barCount) {
            val start = ((b.toLong() * totalFrames) / barCount).toInt()
            val end = (((b + 1).toLong() * totalFrames) / barCount).toInt().coerceAtLeast(start + 1).coerceAtMost(totalFrames)
            var sumLow = 0.0
            var sumMid = 0.0
            var sumHigh = 0.0
            var count = 0
            for (idx in start until end) {
                val x = (pcm44k[idx * 2] + pcm44k[idx * 2 + 1]) * 0.5f / 32768f
                lpLow += alphaLow * (x - lpLow)
                lpHigh += alphaHigh * (x - lpHigh)
                val low = lpLow
                val mid = lpHigh - lpLow
                val high = x - lpHigh
                sumLow += (low * low).toDouble()
                sumMid += (mid * mid).toDouble()
                sumHigh += (high * high).toDouble()
                count++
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

        val floor = if (barCount >= 200) 0.04f else 0.1f
        val span = 1f - floor
        return List(barCount) { b ->
            RgbWaveformBin(
                low = ((lows[b] / maxEnergy) * span + floor).coerceIn(floor, 1f),
                mid = ((mids[b] / maxEnergy) * span + floor).coerceIn(floor, 1f),
                high = ((highs[b] / maxEnergy) * span + floor).coerceIn(floor, 1f)
            )
        }
    }

    private data class DecodedPcmResult(
        val pcm44k: ShortArray,
        val sourceDurationMs: Long,
        val reachedEof: Boolean = true
    )

    private fun decodeWithMediaCodec(
        path: String?,
        uri: Uri?,
        isDeckA: Boolean,
        shouldCancel: () -> Boolean = { false }
    ): DecodedPcmResult {
        val startWallNs = System.nanoTime()
        val maxWallNs = (if (isDeckA) MAX_OUTRO_DECODE_WALL_MS else MAX_DECODE_WALL_MS) * 1_000_000L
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

            // Decode fast 55s transition window (3.3x faster & lower RAM than 180s full track).
            // For Deck A (outro tail), TrailingShortRingBuffer retains the LAST 55s with fixed RAM,
            // so allow scanning up to ~12.8 min so long tracks never stop mid-song.
            val maxOutputShorts = TARGET_SAMPLE_RATE * 2 * MAX_STUDIO_DECODE_SECONDS
            val maxOutroScanShorts = maxOutputShorts.toLong() * 14L
            val outSink: ShortSink = if (isDeckA) {
                TrailingShortRingBuffer(maxOutputShorts)
            } else {
                PrimitiveShortBuffer(maxOutputShorts)
            }
            val resampler = StereoResampler(TARGET_SAMPLE_RATE)
            val scratch = ShortScratch()

            // Extract real container duration for both decks (never confuse 55s PCM slice with full track duration)
            var containerDurationMs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                (format.getLong(MediaFormat.KEY_DURATION) / 1_000L).coerceAtLeast(0L)
            } else {
                0L
            }

            // For Deck A (outro transition), jump straight near the last 55s when track duration is known,
            // then verify sampleTime so overshot/unindexed seeks never leave Deck A mid-song or empty.
            if (isDeckA && format.containsKey(MediaFormat.KEY_DURATION)) {
                val totalUs = format.getLong(MediaFormat.KEY_DURATION)
                val windowUs = MAX_STUDIO_DECODE_SECONDS * 1_000_000L
                if (totalUs > windowUs + 10_000_000L) {
                    val primaryTargetUs = (totalUs - windowUs).coerceAtLeast(0L)
                    runCatching {
                        extractor.seekTo(primaryTargetUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    }
                    val landedUs = extractor.sampleTime
                    if (landedUs < 0L || landedUs >= totalUs - 5_000_000L) {
                        val earlierTargetUs = (totalUs - windowUs - 15_000_000L).coerceAtLeast(0L)
                        runCatching {
                            extractor.seekTo(earlierTargetUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                        }
                        val retryUs = extractor.sampleTime
                        if (retryUs < 0L || retryUs >= totalUs - 5_000_000L) {
                            runCatching { extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC) }
                        }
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
                while (!outSink.isFull && (!isDeckA || outSink.totalWritten < maxOutroScanShorts)) {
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
                        resampler.processChunk(scratch.data, count, srcChannels, srcSampleRate, outSink)
                    }
                    if (!extractor.advance()) break
                }
                resampler.flushTail(outSink)
                return DecodedPcmResult(outSink.toShortArray(), containerDurationMs)
            }

            val codec = MediaCodec.createDecoderByType(mime)
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var inputEndPending = false
            var sawOutputEos = false
            var stalledLoops = 0
            var lastValidSampleUs = 0L

            try {
                codec.configure(format, null, null, 0)
                codec.start()
                while (!sawOutputEos && !outSink.isFull && (!isDeckA || outSink.totalWritten < maxOutroScanShorts)) {
                    if (Thread.currentThread().isInterrupted || shouldCancel()) {
                        throw CancellationException("Decode audio dibatalkan.")
                    }
                    if (System.nanoTime() - startWallNs > maxWallNs) {
                        if (outSink.size > 0) break
                        error("Batas waktu decode audio terlampaui.")
                    }
                    var madeProgress = false

                    // Burst-feed ready input buffers to avoid per-frame 4ms ping-pong stalls.
                    var fedCount = 0
                    while (!sawInputEos && fedCount < 8) {
                        val inIdx = codec.dequeueInputBuffer(0L)
                        if (inIdx < 0) break
                        val inBuf = codec.getInputBuffer(inIdx) ?: break
                        if (inputEndPending) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEos = true
                            madeProgress = true
                            break
                        }
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEos = true
                            madeProgress = true
                            break
                        }
                        val sampleTimeUs = extractor.sampleTime
                        if (sampleTimeUs > lastValidSampleUs) {
                            lastValidSampleUs = sampleTimeUs
                        }
                        codec.queueInputBuffer(inIdx, 0, sampleSize, sampleTimeUs, 0)
                        if (!extractor.advance()) {
                            inputEndPending = true
                        }
                        fedCount++
                        madeProgress = true
                    }

                    // Drain all ready output buffers; only block briefly when neither side progressed.
                    var outWaitUs = if (madeProgress) 0L else 2_000L
                    while (!sawOutputEos && !outSink.isFull && (!isDeckA || outSink.totalWritten < maxOutroScanShorts)) {
                        val outIdx = codec.dequeueOutputBuffer(bufferInfo, outWaitUs)
                        outWaitUs = 0L
                        if (outIdx >= 0) {
                            madeProgress = true
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val count = readRawPcmIntoScratch(outBuf, bufferInfo.size, pcmEncoding, scratch)
                                if (count > 0) {
                                    resampler.processChunk(scratch.data, count, srcChannels, srcSampleRate, outSink)
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEos = true
                            }
                        } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            madeProgress = true
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_DURATION)) {
                                val outDurMs = (outFmt.getLong(MediaFormat.KEY_DURATION) / 1_000L).coerceAtLeast(0L)
                                if (outDurMs > containerDurationMs) {
                                    containerDurationMs = outDurMs
                                }
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                            }
                            pcmEncoding = readPcmEncoding(outFmt)
                            resampler.reset()
                        } else {
                            break
                        }
                    }

                    if (madeProgress) {
                        stalledLoops = 0
                    } else {
                        stalledLoops++
                        if (stalledLoops > MAX_CODEC_STALL_LOOPS) {
                            if (outSink.size == 0) {
                                throw IOException("Decode audio terhenti sebelum menghasilkan data.")
                            }
                            // On slow emulators, return the clean partial decoded buffer instead of failing abruptly
                            break
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }

            resampler.flushTail(outSink)
            val lastSampleMs = (lastValidSampleUs / 1_000L).coerceAtLeast(0L)
            val reachedEof = !isDeckA || sawOutputEos || containerDurationMs <= 65_000L ||
                (lastSampleMs >= containerDurationMs - 8_000L)
            if (isDeckA && !reachedEof) {
                runCatching {
                    Log.w("SpofyMixAudit", "outroTruncated durMs=$containerDurationMs lastSampleMs=$lastSampleMs sawEos=$sawOutputEos")
                }
            }
            return DecodedPcmResult(outSink.toShortArray(), containerDurationMs, reachedEof = reachedEof)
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
        const val AUDIO_BLOCK_FRAMES = 256
        const val PREVIEW_LEAD_IN_MS = 3_000L
        const val MAX_MIX_RATIO = 0.25f
        const val MAX_TRANSITION_WINDOW_CAP_MS = 35_000L
        const val MAX_SCROLL_ZONE_RATIO = 0.40f
        const val MIN_MAIN_BODY_MS = 30_000L
        const val MIN_VALID_BPM_TENTHS = 600
        const val MAX_VALID_BPM_TENTHS = 2000
        const val FILTER_SAFE_Q = 0.85f
        const val LOOP_CROSSFADE_MIN_SAMPLES = 220 // ~5 ms @ 44.1 kHz
        const val LOOP_CROSSFADE_MAX_SAMPLES = 441 // ~10 ms @ 44.1 kHz
        const val LOOP_CROSSFADE_SAMPLES = 308 // ~7 ms @ 44.1 kHz
        const val FILTER_EQ_CONFLICT_MESSAGE =
            "Filter aktif bersamaan dengan EQ 3-band fade atau Vocal/Mid duck dapat membuat suara terdengar tipis. Redaman mid/high EQ diperhalus otomatis."
        const val DEFAULT_EXPORT_LEAD_SECONDS = 4
        const val DEFAULT_EXPORT_TAIL_SECONDS = 6
        const val MAX_EXPORT_LEAD_SECONDS = 30
        const val MAX_EXPORT_TAIL_SECONDS = 30
        private const val MAX_STUDIO_DECODE_SECONDS = 55
        private const val MAX_DECODE_WALL_MS = 28_000L
        private const val MAX_OUTRO_DECODE_WALL_MS = 45_000L
        private const val STUDIO_META_MAGIC = 0x53504657 // "SPFW"
        private const val STUDIO_META_VERSION = 1
        private const val MAX_STUDIO_META_FILES = 120
        private const val MAX_CODEC_STALL_LOOPS = 1_500
        private const val MAX_SHORT_SCRATCH_SHORTS = 1_048_576 // 2 MB cap
        private const val MAX_UNDO_STEPS = 25

        private val studioMediaLock = Any()
        private val activeDecodePathCounts = HashMap<String, Int>()
        @Volatile private var activePinnedPlaybackMediaPath: String? = null
        @Volatile private var preloadedPinnedPlaybackMediaPath: String? = null

        fun setPinnedPlaybackMediaPath(path: String?) {
            synchronized(studioMediaLock) {
                activePinnedPlaybackMediaPath = path
            }
        }

        fun clearPinnedPlaybackMediaPathIfMatches(path: String?) {
            if (path == null) return
            synchronized(studioMediaLock) {
                if (activePinnedPlaybackMediaPath == path) activePinnedPlaybackMediaPath = null
            }
        }

        fun setPreloadedPinnedPlaybackMediaPath(path: String?) {
            synchronized(studioMediaLock) {
                preloadedPinnedPlaybackMediaPath = path
            }
        }

        fun clearPreloadedPinnedPlaybackMediaPathIfMatches(path: String?) {
            if (path == null) return
            synchronized(studioMediaLock) {
                if (preloadedPinnedPlaybackMediaPath == path) preloadedPinnedPlaybackMediaPath = null
            }
        }

        fun promotePreloadedPinToActive() {
            synchronized(studioMediaLock) {
                activePinnedPlaybackMediaPath = preloadedPinnedPlaybackMediaPath
                preloadedPinnedPlaybackMediaPath = null
            }
        }

        internal fun resolvePreferredDurationMs(
            sourceDurationMs: Long,
            trackDurationMs: Long,
            fallbackTrackDurationMs: Long = 0L,
            decodedDurationMs: Long = 0L
        ): Long =
            sourceDurationMs.takeIf { it > 0L }
                ?: trackDurationMs.takeIf { it > 0L }
                ?: fallbackTrackDurationMs.takeIf { it > 0L }
                ?: decodedDurationMs.coerceAtLeast(0L)

        internal fun computeUiTakeoverFraction(st: StudioUiState): Float {
            if (st.preset == TransitionPreset.NO_TRANSITION) return 1f
            if (st.bassStyle == BassSwapStyle.START_BASS_SWAP) return 0f
            return when (st.volumeStyle) {
                VolumeTransitionStyle.OVERLAP,
                VolumeTransitionStyle.CUT_IN_FADE_OUT,
                VolumeTransitionStyle.OVERLAP_1_BAR_CUT_OUT -> 0f
                VolumeTransitionStyle.CENTRE_CUT,
                VolumeTransitionStyle.FADE_IN_FADE_OUT,
                VolumeTransitionStyle.FADE_IN_CUT_OUT,
                VolumeTransitionStyle.FADE_IN_FAST_OUT,
                VolumeTransitionStyle.FADE_IN_1_BAR_CUT_OUT -> {
                    val mid = if (st.customVolumeMidpoint.isFinite()) st.customVolumeMidpoint else 0.45f
                    mid.coerceIn(0.20f, 0.50f)
                }
                VolumeTransitionStyle.SMOOTH_CROSSFADE,
                VolumeTransitionStyle.CROSSFADE -> 0.40f
            }
        }

        private val cacheLock = Any()
        private val deckBufferCache = object : LinkedHashMap<String, DecodedDeckBuffer>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DecodedDeckBuffer>?): Boolean = size > 8
        }
        private val deckMetaCache = object : LinkedHashMap<String, CachedTrackMeta>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedTrackMeta>?): Boolean = size > 128
        }
        private val trackMetaCache = object : LinkedHashMap<String, CachedTrackMeta>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedTrackMeta>?): Boolean = size > 64
        }

        internal fun getCachedDeckBuffer(trackId: String, isDeckA: Boolean): DecodedDeckBuffer? =
            synchronized(cacheLock) {
                deckBufferCache[MixTransitionKeys.deckCacheKey(trackId, isDeckA)]?.let { return it }
                val other = deckBufferCache[MixTransitionKeys.deckCacheKey(trackId, !isDeckA)]
                val maxMs = MAX_STUDIO_DECODE_SECONDS * 1000L
                if (other != null &&
                    other.sourceDurationMs in 1L..maxMs &&
                    other.durationMs in 1L..maxMs &&
                    kotlin.math.abs(other.sourceDurationMs - other.durationMs) <= 2_500L &&
                    (other.track.durationMs <= 0L || other.track.durationMs <= maxMs)
                ) {
                    other
                } else {
                    null
                }
            }

        internal fun cacheDecodedBuffer(trackId: String, isDeckA: Boolean, buf: DecodedDeckBuffer) {
            val meta = CachedTrackMeta(
                durationMs = buf.durationMs,
                bpmTenths = buf.analysis.estimatedBpmTenths,
                keyLabel = buf.keyLabel,
                waveformPeaks = buf.waveformPeaks,
                sourceDurationMs = buf.sourceDurationMs.takeIf { it > 0L }
                    ?: buf.track.durationMs.takeIf { it > 0L }
                    ?: buf.durationMs
            )
            synchronized(cacheLock) {
                val deckKey = MixTransitionKeys.deckCacheKey(trackId, isDeckA)
                deckBufferCache[deckKey] = buf
                deckMetaCache[deckKey] = meta
                trackMetaCache[trackId] = meta
            }
        }

        internal fun clearSharedDeckCacheForTest() {
            synchronized(cacheLock) {
                deckBufferCache.clear()
                deckMetaCache.clear()
                trackMetaCache.clear()
            }
        }

        /**
         * Analyses the weighted RMS waveform envelope across the real Studio transition window
         * and returns the normalized progress fraction [0.22f..0.85f] where Track 2's waveform
         * energy genuinely takes over from Track 1 (with EMA smoothing + 3-bin hysteresis to
         * ignore single-beat transients). Falls back cleanly to 0.62f on flat/silent audio.
         */
        internal fun computeWaveformPromoteFraction(
            pcmA: ShortArray,
            pcmB: ShortArray,
            aWinStartFrame: Int,
            bIntroStartFrame: Int,
            winFrames: Int,
            tempoRatioB: Float,
            rawLoopSpanB: Int,
            volumeStyle: VolumeTransitionStyle,
            bars: Int,
            midpointBias: Float = 0.5f,
            customVolumeFloorB: Float = 0f,
            bins: Int = 64
        ): Float {
            val framesA = pcmA.size / 2
            val framesB = pcmB.size / 2
            if (framesA <= 0 || framesB <= 0 || winFrames <= 0 || bins < 8) return 0.62f
            val safeTempoB = if (tempoRatioB.isFinite() && tempoRatioB > 0.25f) tempoRatioB else 1f
            val envA = FloatArray(bins)
            val envB = FloatArray(bins)
            var peakA = 0f
            var peakB = 0f

            for (b in 0 until bins) {
                val p0 = b.toFloat() / bins.toFloat()
                val p1 = (b + 1).toFloat() / bins.toFloat()
                val pMid = (p0 + p1) * 0.5f
                val (gA, gB) = TransitionCurveMath.evalVolumeGains(volumeStyle, pMid, bars, midpointBias, customVolumeFloorB)

                val fA0 = (aWinStartFrame + (winFrames * p0).toInt()).coerceIn(0, framesA - 1)
                val fA1 = (aWinStartFrame + (winFrames * p1).toInt()).coerceIn(fA0 + 1, framesA)
                val stepA = max(1, (fA1 - fA0) / 256)
                var sumA = 0.0
                var cntA = 0
                var i = fA0
                while (i < fA1) {
                    val s = (pcmA[i * 2] + pcmA[i * 2 + 1]) * (0.5f / 32768f)
                    sumA += (s * s).toDouble()
                    cntA++
                    i += stepA
                }
                val rmsA = if (cntA > 0) sqrt(sumA / cntA).toFloat() * gA else 0f
                envA[b] = rmsA
                if (rmsA > peakA) peakA = rmsA

                val rawB0 = (winFrames * p0 * safeTempoB).toLong()
                val rawB1 = (winFrames * p1 * safeTempoB).toLong().coerceAtLeast(rawB0 + 1L)
                val spanB = (rawB1 - rawB0).toInt()
                val stepB = max(1, spanB / 256)
                var sumB = 0.0
                var cntB = 0
                var off = 0
                while (off < spanB) {
                    val rel = rawB0 + off.toLong()
                    val fB = if (rawLoopSpanB > 0) {
                        (bIntroStartFrame + (rel % rawLoopSpanB.toLong()).toInt()).coerceIn(0, framesB - 1)
                    } else {
                        (bIntroStartFrame + rel).coerceIn(0L, (framesB - 1).toLong()).toInt()
                    }
                    val s = (pcmB[fB * 2] + pcmB[fB * 2 + 1]) * (0.5f / 32768f)
                    sumB += (s * s).toDouble()
                    cntB++
                    off += stepB
                }
                val rmsB = if (cntB > 0) sqrt(sumB / cntB).toFloat() * gB else 0f
                envB[b] = rmsB
                if (rmsB > peakB) peakB = rmsB
            }

            if (peakA < 0.005f && peakB < 0.005f) return 0.62f

            // Mild EMA smoothing to suppress single-transient spikes (hi-hats, rimshots)
            val smoothA = FloatArray(bins)
            val smoothB = FloatArray(bins)
            smoothA[0] = envA[0]
            smoothB[0] = envB[0]
            val alpha = 0.35f
            for (b in 1 until bins) {
                smoothA[b] = alpha * envA[b] + (1f - alpha) * smoothA[b - 1]
                smoothB[b] = alpha * envB[b] + (1f - alpha) * smoothB[b - 1]
            }

            val minBin = (bins * 0.22f).toInt().coerceAtLeast(1)
            val maxBin = (bins * 0.85f).toInt().coerceAtMost(bins - 1)
            var sustained = 0
            for (b in minBin..maxBin) {
                if (smoothB[b] >= smoothA[b] * 1.05f && smoothB[b] > 0.004f) {
                    sustained++
                    if (sustained >= 3) {
                        val startBin = (b - 2).coerceAtLeast(minBin)
                        return (startBin.toFloat() / (bins - 1).toFloat()).coerceIn(0.22f, 0.85f)
                    }
                } else {
                    sustained = 0
                }
            }
            // Fallback: sustained 2-bin crossing (ignores isolated single-bin transients)
            var fallbackRun = 0
            for (b in minBin..maxBin) {
                if (smoothB[b] >= smoothA[b] && smoothB[b] > 0.004f) {
                    fallbackRun++
                    if (fallbackRun >= 2) {
                        val startBin = (b - 1).coerceAtLeast(minBin)
                        return (startBin.toFloat() / (bins - 1).toFloat()).coerceIn(0.22f, 0.85f)
                    }
                } else {
                    fallbackRun = 0
                }
            }
            // Track 2 stayed softer throughout (e.g. ambient intro): stay side-by-side until near end.
            return 0.78f
        }

        internal fun computePlaylistHandoffPosBMs(
            initialBFrame: Int,
            playedFrames: Long,
            tempoB: Float,
            durBMs: Long,
            isIntroBLoopCleanComplete: Boolean,
            bIntroStart: Int,
            rawLoopSpanB: Int,
            fxTailFrames: Int
        ): Long {
            val safePlayed = playedFrames.coerceAtLeast(0L)
            val safeTempoB = if (tempoB.isFinite() && tempoB > 0f) tempoB else 1f
            val handoffFrame = if (isIntroBLoopCleanComplete && rawLoopSpanB > 0) {
                bIntroStart.toLong() + rawLoopSpanB.toLong() + (fxTailFrames.toDouble() * safeTempoB.toDouble()).roundToLong()
            } else {
                initialBFrame.toLong() + (safePlayed.toDouble() * safeTempoB.toDouble()).roundToLong()
            }
            val rawMs = (handoffFrame * 1000L) / TARGET_SAMPLE_RATE
            return if (durBMs > 0L) {
                rawMs.coerceIn(0L, max(0L, durBMs - 500L))
            } else {
                rawMs.coerceAtLeast(0L)
            }
        }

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

        internal fun writeFloatsWithRetry(
            totalFloats: Int,
            shouldAbort: () -> Boolean,
            writeFn: (offsetInFloats: Int, sizeInFloats: Int) -> Int,
            onPartialWrite: (offsetInFloats: Int, requestedFloats: Int, writtenFloats: Int) -> Unit = { _, _, _ -> }
        ): Int {
            if (totalFloats <= 0) return 0
            var offset = 0
            var zeroRetries = 0
            while (offset < totalFloats) {
                if (shouldAbort()) return offset
                val req = totalFloats - offset
                val written = writeFn(offset, req)
                if (written < 0) return written
                if (written == 0) {
                    zeroRetries++
                    if (zeroRetries > 16) return offset
                    Thread.yield()
                    continue
                }
                zeroRetries = 0
                if (written < req) {
                    onPartialWrite(offset, req, written)
                }
                offset += min(written, req)
            }
            return offset
        }

        internal fun convertFloatsToPcm16(
            src: FloatArray,
            dst: ShortArray,
            count: Int
        ) {
            val n = min(count, min(src.size, dst.size))
            for (i in 0 until n) {
                val s = src[i]
                val clamped = if (s.isFinite()) s.coerceIn(-1f, 1f) else 0f
                dst[i] = (clamped * 32767f).roundToInt().toShort()
            }
        }

        internal fun writeShortsWithRetry(
            totalShorts: Int,
            shouldAbort: () -> Boolean,
            writeFn: (offsetInShorts: Int, sizeInShorts: Int) -> Int,
            onPartialWrite: (offsetInShorts: Int, requestedShorts: Int, writtenShorts: Int) -> Unit = { _, _, _ -> }
        ): Int {
            if (totalShorts <= 0) return 0
            var offset = 0
            var zeroRetries = 0
            while (offset < totalShorts) {
                if (shouldAbort()) return offset
                val req = totalShorts - offset
                val written = writeFn(offset, req)
                if (written < 0) return written
                if (written == 0) {
                    zeroRetries++
                    if (zeroRetries > 16) return offset
                    Thread.yield()
                    continue
                }
                zeroRetries = 0
                if (written < req) {
                    onPartialWrite(offset, req, written)
                }
                offset += min(written, req)
            }
            return offset
        }

        internal fun computeAuditionEndBehavior(
            previewLoopEnabled: Boolean,
            cursorFrames: Int,
            wrapFrames: Int,
            continueSongB: Boolean = false
        ): AuditionStepAction = when {
            cursorFrames < wrapFrames -> AuditionStepAction.CONTINUE
            previewLoopEnabled -> AuditionStepAction.LOOP_WRAP
            continueSongB -> AuditionStepAction.CONTINUE_DECK_B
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

    /**
     * Returns the exact repeating period in frames for a loop region.
     * When [loopStart] + [loopSpan] approaches EOF, pre-head crossfade keeps the full musical
     * [loopSpan] period (0.00 ms drift!) whenever [loopStart] >= fadeLen; only full-buffer loops
     * shorten the span to avoid reading past EOF.
     */
    fun computeEffectiveLoopSpan(loopStart: Int, loopSpan: Int, totalFrames: Int, isDeckB: Boolean = false): Int {
        if (loopSpan <= 0 || totalFrames <= 0) return 0
        val fadeLen = min(DualDeckStudioEngine.LOOP_CROSSFADE_SAMPLES, loopSpan / 4)
        val hasPostTail = if (isDeckB) {
            loopStart + loopSpan + fadeLen < totalFrames
        } else {
            loopStart + loopSpan + fadeLen <= totalFrames
        }
        val hasPreHead = loopStart >= fadeLen
        return if (fadeLen > 0 && !hasPostTail && !hasPreHead) {
            (loopSpan - fadeLen).coerceAtLeast(1)
        } else {
            loopSpan
        }
    }

    fun computeLowPassCutoffHz(norm: Float): Float {
        val safeNorm = (if (norm.isFinite()) norm else 0f).coerceIn(0f, 1f)
        return (18_000.0 * (250.0 / 18_000.0).pow(safeNorm.toDouble())).toFloat().coerceIn(250f, 18_000f)
    }

    fun computeHighPassCutoffHz(norm: Float): Float {
        val safeNorm = (if (norm.isFinite()) norm else 0f).coerceIn(0f, 1f)
        return (40.0 * (4_240.0 / 40.0).pow(safeNorm.toDouble())).toFloat().coerceIn(40f, 6_000f)
    }

    class TransitionDspState(val sampleRate: Int) {
        val bassStateA = FloatArray(4)
        val bassStateB = FloatArray(4)
        val bassStateA2 = FloatArray(4)
        val bassStateB2 = FloatArray(4)
        val midHighStateA = FloatArray(4)
        val midHighStateB = FloatArray(4)
        val filterStateA = FloatArray(4)
        val filterStateB = FloatArray(4)
        val shelfCoeffsA = FloatArray(5)
        val shelfCoeffsB = FloatArray(5)
        val prevShelfCoeffsA = FloatArray(5)
        val prevShelfCoeffsB = FloatArray(5)
        val midHighCoeffsA = FloatArray(5)
        val midHighCoeffsB = FloatArray(5)
        val prevMidHighCoeffsA = FloatArray(5)
        val prevMidHighCoeffsB = FloatArray(5)
        val filterCoeffsA = FloatArray(5)
        val filterCoeffsB = FloatArray(5)
        val prevFilterCoeffsA = FloatArray(5)
        val prevFilterCoeffsB = FloatArray(5)
        val interpCoeffs = FloatArray(5)
        var shelfSeededA = false
        var shelfSeededB = false
        var midHighSeededA = false
        var midHighSeededB = false
        var filterSeededA = false
        var filterSeededB = false
        var smoothedBassA = 1f
        var smoothedBassB = 0f
        var bassSeeded = false
        var smoothedOverlapScale = 1f
        var echoFeedback = 0.48f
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
            echoFeedback = 0.48f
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
            smoothedOverlapScale = 1f
            smoothedBassA = 1f
            smoothedBassB = 0f
            bassSeeded = false
            bassStateA.fill(0f)
            bassStateB.fill(0f)
            bassStateA2.fill(0f)
            bassStateB2.fill(0f)
            midHighStateA.fill(0f)
            midHighStateB.fill(0f)
            filterStateA.fill(0f)
            filterStateB.fill(0f)
            shelfCoeffsA.fill(0f)
            shelfCoeffsB.fill(0f)
            prevShelfCoeffsA.fill(0f)
            prevShelfCoeffsB.fill(0f)
            midHighCoeffsA.fill(0f)
            midHighCoeffsB.fill(0f)
            prevMidHighCoeffsA.fill(0f)
            prevMidHighCoeffsB.fill(0f)
            filterCoeffsA.fill(0f)
            filterCoeffsB.fill(0f)
            prevFilterCoeffsA.fill(0f)
            prevFilterCoeffsB.fill(0f)
            shelfSeededA = false
            shelfSeededB = false
            midHighSeededA = false
            midHighSeededB = false
            filterSeededA = false
            filterSeededB = false
            limiterEnv[0] = 0f
            flushFxTailBuffers()
            sampleCounter = 0L
            lastEffectStyle = EffectTransitionStyle.NONE
        }
    }

    private fun lerpCoeffs(prev: FloatArray, target: FloatArray, t: Float, out: FloatArray) {
        out[0] = prev[0] + (target[0] - prev[0]) * t
        out[1] = prev[1] + (target[1] - prev[1]) * t
        out[2] = prev[2] + (target[2] - prev[2]) * t
        out[3] = prev[3] + (target[3] - prev[3]) * t
        out[4] = prev[4] + (target[4] - prev[4]) * t
    }

    private fun setUnityCoeffs(out: FloatArray) {
        out[0] = 1f
        out[1] = 0f
        out[2] = 0f
        out[3] = 0f
        out[4] = 0f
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
        fxTailGain: Float = 1f,
        startFrameBFrac: Float = 0f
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
        // Dynamic overlap headroom compensation prevents clipping on stacked Overlap/Cut-in drops,
        // ramped smoothly (25 ms attack / 150 ms release) to avoid abrupt -2.02 dB steps or exit pumps.
        val deckAActive = !inFxTail && bufA != null && framesA > 0 && (loopSpanFramesA > 0 || startFrameA < framesA)
        val deckBActive = bufB != null && framesB > 0 && (loopSpanFramesB > 0 || startFrameB < framesB)
        val effectiveVolA = if (deckAActive) rawVolA else 0f
        val effectiveVolB = if (deckBActive) rawVolB else 0f
        val sumVol = effectiveVolA + effectiveVolB
        val targetOverlapScale = if (sumVol > 1.25f) 1f / (1f + 0.35f * (sumVol - 1.25f)) else 1f
        val startOverlap = dsp.smoothedOverlapScale
        val overlapTauSec = if (targetOverlapScale < startOverlap) 0.025f else 0.150f
        val overlapAlpha = (1f - exp(-(numFrames / sr) / overlapTauSec)).coerceIn(0.01f, 1f)
        val endOverlap = startOverlap + (targetOverlapScale - startOverlap) * overlapAlpha
        dsp.smoothedOverlapScale = if (abs(targetOverlapScale - endOverlap) < 1e-4f) targetOverlapScale else endOverlap

        val startVolA = if (dsp.wrapSeeded) dsp.prevVolA else effectiveVolA
        val startVolB = if (dsp.wrapSeeded) dsp.prevVolB else effectiveVolB
        dsp.prevVolA = effectiveVolA
        dsp.prevVolB = effectiveVolB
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
        val targetBassA = if (hasEqOrBass) eqEval.curveA else 1f
        val targetBassB = if (hasEqOrBass) eqEval.curveB else 1f
        if (!dsp.bassSeeded) {
            dsp.smoothedBassA = targetBassA
            dsp.smoothedBassB = targetBassB
            dsp.bassSeeded = true
        }
        // Smooth 22 ms micro-crossfade around downbeat bass swaps (eliminates abrupt 1->0 binary cliff)
        val bassAlpha = (1f - exp(-(numFrames / sr) / 0.008f)).coerceIn(0.05f, 1f)
        val nextBassA = dsp.smoothedBassA + (targetBassA - dsp.smoothedBassA) * bassAlpha
        val nextBassB = dsp.smoothedBassB + (targetBassB - dsp.smoothedBassB) * bassAlpha
        dsp.smoothedBassA = if (abs(targetBassA - nextBassA) < 0.002f) targetBassA else nextBassA
        dsp.smoothedBassB = if (abs(targetBassB - nextBassB) < 0.002f) targetBassB else nextBassB

        val useLowShelfA = hasEqOrBass && (dsp.smoothedBassA < 0.995f || targetBassA < 0.995f)
        val useLowShelfB = hasEqOrBass && (dsp.smoothedBassB < 0.995f || targetBassB < 0.995f)
        val midHighScaleA = 0.5f * (eqEval.midHighOutA + eqEval.highOutA)
        val midHighScaleB = 0.5f * (eqEval.midHighInB + eqEval.highInB)
        val useMidHighA = st.eqStyle != EqTransitionStyle.NONE && midHighScaleA < 0.99f
        val useMidHighB = st.eqStyle != EqTransitionStyle.NONE && midHighScaleB < 0.99f

        // Cascaded 2-stage low-shelf yields ~-42 dB deep bass isolator kill with smooth interpolated coeffs
        if (useLowShelfA) {
            if (!dsp.shelfSeededA) {
                setUnityCoeffs(dsp.prevShelfCoeffsA)
                dsp.shelfSeededA = true
            } else {
                dsp.shelfCoeffsA.copyInto(dsp.prevShelfCoeffsA)
            }
            val stageDb = -21f * (1f - dsp.smoothedBassA)
            computeLowShelfInto(190f, sr, stageDb, dsp.shelfCoeffsA)
        } else {
            dsp.bassStateA.fill(0f)
            dsp.bassStateA2.fill(0f)
            dsp.shelfCoeffsA.fill(0f)
            dsp.prevShelfCoeffsA.fill(0f)
            dsp.shelfSeededA = false
        }
        if (useLowShelfB) {
            if (!dsp.shelfSeededB) {
                setUnityCoeffs(dsp.prevShelfCoeffsB)
                dsp.shelfSeededB = true
            } else {
                dsp.shelfCoeffsB.copyInto(dsp.prevShelfCoeffsB)
            }
            val stageDb = -21f * (1f - dsp.smoothedBassB)
            computeLowShelfInto(190f, sr, stageDb, dsp.shelfCoeffsB)
        } else {
            dsp.bassStateB.fill(0f)
            dsp.bassStateB2.fill(0f)
            dsp.shelfCoeffsB.fill(0f)
            dsp.prevShelfCoeffsB.fill(0f)
            dsp.shelfSeededB = false
        }

        // High-shelf @ 280 Hz keeps bass strictly controlled by the Bass module (no -7 dB BLEND bass hole!)
        if (useMidHighA) {
            if (!dsp.midHighSeededA) {
                setUnityCoeffs(dsp.prevMidHighCoeffsA)
                dsp.midHighSeededA = true
            } else {
                dsp.midHighCoeffsA.copyInto(dsp.prevMidHighCoeffsA)
            }
            val midHighDbA = (20.0 * log10(midHighScaleA.coerceAtLeast(0.05f).toDouble())).toFloat().coerceIn(-24f, 0f)
            computeHighShelfInto(280f, sr, midHighDbA, dsp.midHighCoeffsA)
        } else {
            dsp.midHighStateA.fill(0f)
            dsp.midHighCoeffsA.fill(0f)
            dsp.prevMidHighCoeffsA.fill(0f)
            dsp.midHighSeededA = false
        }
        if (useMidHighB) {
            if (!dsp.midHighSeededB) {
                setUnityCoeffs(dsp.prevMidHighCoeffsB)
                dsp.midHighSeededB = true
            } else {
                dsp.midHighCoeffsB.copyInto(dsp.prevMidHighCoeffsB)
            }
            val midHighDbB = (20.0 * log10(midHighScaleB.coerceAtLeast(0.05f).toDouble())).toFloat().coerceIn(-24f, 0f)
            computeHighShelfInto(280f, sr, midHighDbB, dsp.midHighCoeffsB)
        } else {
            dsp.midHighStateB.fill(0f)
            dsp.midHighCoeffsB.fill(0f)
            dsp.prevMidHighCoeffsB.fill(0f)
            dsp.midHighSeededB = false
        }

        val fltEval = TransitionCurveMath.evalFilter(st.filterStyle, p, st.customFilterIntensity)
        val useFltA = !inFxTail && fltEval.modeA != FilterBandMode.NONE && fltEval.normA > 0.02f
        val useFltB = fltEval.modeB != FilterBandMode.NONE && fltEval.normB > 0.02f
        if (useFltA) {
            if (dsp.filterSeededA) {
                dsp.filterCoeffsA.copyInto(dsp.prevFilterCoeffsA)
            }
            when (fltEval.modeA) {
                FilterBandMode.LOW_PASS -> computeLowPassInto(
                    computeLowPassCutoffHz(fltEval.normA),
                    sr,
                    dsp.filterCoeffsA,
                    q = DualDeckStudioEngine.FILTER_SAFE_Q
                )
                FilterBandMode.HIGH_PASS -> computeHighPassInto(
                    computeHighPassCutoffHz(fltEval.normA),
                    sr,
                    dsp.filterCoeffsA,
                    q = DualDeckStudioEngine.FILTER_SAFE_Q
                )
                FilterBandMode.NONE -> Unit
            }
            if (!dsp.filterSeededA) {
                dsp.filterCoeffsA.copyInto(dsp.prevFilterCoeffsA)
                dsp.filterSeededA = true
            }
        } else {
            dsp.filterStateA.fill(0f)
            dsp.filterCoeffsA.fill(0f)
            dsp.prevFilterCoeffsA.fill(0f)
            dsp.filterSeededA = false
        }
        if (useFltB) {
            if (dsp.filterSeededB) {
                dsp.filterCoeffsB.copyInto(dsp.prevFilterCoeffsB)
            }
            when (fltEval.modeB) {
                FilterBandMode.LOW_PASS -> computeLowPassInto(
                    computeLowPassCutoffHz(fltEval.normB),
                    sr,
                    dsp.filterCoeffsB,
                    q = DualDeckStudioEngine.FILTER_SAFE_Q
                )
                FilterBandMode.HIGH_PASS -> computeHighPassInto(
                    computeHighPassCutoffHz(fltEval.normB),
                    sr,
                    dsp.filterCoeffsB,
                    q = DualDeckStudioEngine.FILTER_SAFE_Q
                )
                FilterBandMode.NONE -> Unit
            }
            if (!dsp.filterSeededB) {
                dsp.filterCoeffsB.copyInto(dsp.prevFilterCoeffsB)
                dsp.filterSeededB = true
            }
        } else {
            dsp.filterStateB.fill(0f)
            dsp.filterCoeffsB.fill(0f)
            dsp.prevFilterCoeffsB.fill(0f)
            dsp.filterSeededB = false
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
        val attackCoeff = exp(-1f / (0.005f * sr))
        val releaseCoeff = exp(-1f / (0.100f * sr))
        val echoFbCoeff = 1f - exp(-1f / (0.015f * sr))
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
        val safeStartBFrac = (if (startFrameBFrac.isFinite()) startFrameBFrac else 0f).coerceIn(0f, 0.9999f)
        val flangerPhaseInc = (2.0 * PI * 0.35) / sr.toDouble()
        val loopFadeMax = DualDeckStudioEngine.LOOP_CROSSFADE_SAMPLES
        val interp = dsp.interpCoeffs

        for (i in 0 until numFrames) {
            val ramp = i * invFrames
            val curOverlap = startOverlap + (dsp.smoothedOverlapScale - startOverlap) * ramp
            val curVolA = (startVolA + (effectiveVolA - startVolA) * ramp) * curOverlap
            val curVolB = (startVolB + (effectiveVolB - startVolB) * ramp) * curOverlap

            // Deck A sample read with zero-drift 7 ms Equal-Power cosine loop wrap crossfade
            var aL = 0f
            var aR = 0f
            if (!inFxTail && bufA != null && framesA > 0) {
                if (loopSpanFramesA > 0 && loopStartFrameA >= 0) {
                    val fadeLenA = min(loopFadeMax, loopSpanFramesA / 4)
                    val hasPostTailA = fadeLenA > 0 && (loopStartFrameA + loopSpanFramesA + fadeLenA <= framesA)
                    val hasPreHeadA = fadeLenA > 0 && (loopStartFrameA >= fadeLenA)
                    val effectiveSpanA = if (fadeLenA > 0 && !hasPostTailA && !hasPreHeadA) {
                        (loopSpanFramesA - fadeLenA).coerceAtLeast(1)
                    } else {
                        loopSpanFramesA
                    }
                    val relA = (startFrameA + i - loopStartFrameA).coerceAtLeast(0)
                    val posInLoopA = relA % effectiveSpanA
                    val fa = (loopStartFrameA + posInLoopA).coerceIn(0, framesA - 1)
                    aL = (bufA[fa * 2] / 32768f) * trimAGain
                    aR = (bufA[fa * 2 + 1] / 32768f) * trimAGain
                    if (fadeLenA > 0 && !hasPostTailA && hasPreHeadA && posInLoopA >= effectiveSpanA - fadeLenA) {
                        // Pre-head crossfade into loopStart preserves exact musical period (0.00 ms drift)
                        val fadePos = posInLoopA - (effectiveSpanA - fadeLenA)
                        val preHeadFrame = (loopStartFrameA - fadeLenA + fadePos).coerceIn(0, framesA - 1)
                        val t = fadePos.toFloat() / fadeLenA.toFloat()
                        val wHead = sin(t * (PI.toFloat() * 0.5f))
                        val wTail = cos(t * (PI.toFloat() * 0.5f))
                        val headL = (bufA[preHeadFrame * 2] / 32768f) * trimAGain
                        val headR = (bufA[preHeadFrame * 2 + 1] / 32768f) * trimAGain
                        aL = aL * wTail + headL * wHead
                        aR = aR * wTail + headR * wHead
                    } else if (fadeLenA > 0 && (hasPostTailA || !hasPreHeadA) && relA >= effectiveSpanA && posInLoopA < fadeLenA) {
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

            // Sub-sample linear-interpolated Deck B resampling with zero-drift 7 ms cosine loop wrap crossfade
            val fbDouble = startFrameB.toDouble() + safeStartBFrac.toDouble() + i.toDouble() * tempoRatioB.toDouble()
            val fbFloat = fbDouble.toFloat()
            var bL = 0f
            var bR = 0f
            if (bufB != null && framesB > 0) {
                if (loopSpanFramesB > 0 && loopStartFrameB >= 0 && fbFloat >= loopStartFrameB.toFloat()) {
                    val fadeLenB = min(loopFadeMax, loopSpanFramesB / 4)
                    val hasPostTailB = fadeLenB > 0 && (loopStartFrameB + loopSpanFramesB + fadeLenB < framesB)
                    val hasPreHeadB = fadeLenB > 0 && (loopStartFrameB >= fadeLenB)
                    val spanF = if (fadeLenB > 0 && !hasPostTailB && !hasPreHeadB) {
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
                    if (fadeLenB > 0 && !hasPostTailB && hasPreHeadB && posInLoopB >= spanF - fadeLenB.toFloat()) {
                        val fadePos = posInLoopB - (spanF - fadeLenB.toFloat())
                        val headPosF = (loopStartFrameB - fadeLenB + fadePos).coerceIn(0f, (framesB - 1).toFloat())
                        val hb0 = headPosF.toInt().coerceIn(0, framesB - 1)
                        val hb1 = min(framesB - 1, hb0 + 1)
                        val hFrac = headPosF - hb0
                        val headL = ((bufB[hb0 * 2] / 32768f) + hFrac * ((bufB[hb1 * 2] - bufB[hb0 * 2]) / 32768f)) * trimBGain
                        val headR = ((bufB[hb0 * 2 + 1] / 32768f) + hFrac * ((bufB[hb1 * 2 + 1] - bufB[hb0 * 2 + 1]) / 32768f)) * trimBGain
                        val t = (fadePos / fadeLenB.toFloat()).coerceIn(0f, 1f)
                        val wHead = sin(t * (PI.toFloat() * 0.5f))
                        val wTail = cos(t * (PI.toFloat() * 0.5f))
                        bL = bL * wTail + headL * wHead
                        bR = bR * wTail + headR * wHead
                    } else if (fadeLenB > 0 && (hasPostTailB || !hasPreHeadB) && relB >= spanF && posInLoopB < fadeLenB.toFloat()) {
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
                    val fb0 = fbDouble.toInt()
                    if (fb0 >= 0 && fb0 < framesB) {
                        val frac = (fbDouble - fb0).toFloat()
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
                    lerpCoeffs(dsp.prevShelfCoeffsA, dsp.shelfCoeffsA, ramp, interp)
                    aL = processBiquad(aL, interp, dsp.bassStateA, 0)
                    aR = processBiquad(aR, interp, dsp.bassStateA, 2)
                    aL = processBiquad(aL, interp, dsp.bassStateA2, 0)
                    aR = processBiquad(aR, interp, dsp.bassStateA2, 2)
                }
                if (useMidHighA) {
                    lerpCoeffs(dsp.prevMidHighCoeffsA, dsp.midHighCoeffsA, ramp, interp)
                    aL = processBiquad(aL, interp, dsp.midHighStateA, 0)
                    aR = processBiquad(aR, interp, dsp.midHighStateA, 2)
                }
                if (useFltA) {
                    lerpCoeffs(dsp.prevFilterCoeffsA, dsp.filterCoeffsA, ramp, interp)
                    aL = processBiquad(aL, interp, dsp.filterStateA, 0)
                    aR = processBiquad(aR, interp, dsp.filterStateA, 2)
                }
                if (fltEval.noiseGain > 0.005f) {
                    val white = (Random.nextFloat() * 2f - 1f) * 0.25f
                    dsp.noiseLp = dsp.noiseLp * 0.65f + white * 0.35f
                    aL += dsp.noiseLp * fltEval.noiseGain
                    aR += dsp.noiseLp * fltEval.noiseGain
                }
            }

            if (useLowShelfB) {
                lerpCoeffs(dsp.prevShelfCoeffsB, dsp.shelfCoeffsB, ramp, interp)
                bL = processBiquad(bL, interp, dsp.bassStateB, 0)
                bR = processBiquad(bR, interp, dsp.bassStateB, 2)
                bL = processBiquad(bL, interp, dsp.bassStateB2, 0)
                bR = processBiquad(bR, interp, dsp.bassStateB2, 2)
            }
            if (useMidHighB) {
                lerpCoeffs(dsp.prevMidHighCoeffsB, dsp.midHighCoeffsB, ramp, interp)
                bL = processBiquad(bL, interp, dsp.midHighStateB, 0)
                bR = processBiquad(bR, interp, dsp.midHighStateB, 2)
            }
            if (useFltB) {
                lerpCoeffs(dsp.prevFilterCoeffsB, dsp.filterCoeffsB, ramp, interp)
                bL = processBiquad(bL, interp, dsp.filterStateB, 0)
                bR = processBiquad(bR, interp, dsp.filterStateB, 2)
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
                    val targetFb = when {
                        fxActive || inFxTail -> 0.48f
                        st.effectStyle.isCutEnd -> 0.25f
                        else -> 0.25f
                    }
                    // Smooth ~15 ms feedback ramp avoids abrupt 0.48 -> 0.25 step at p = 0.97 on cut-end echo
                    dsp.echoFeedback += echoFbCoeff * (targetFb - dsp.echoFeedback)
                    val fb = dsp.echoFeedback
                    if (fxActive) {
                        dsp.delayLineL[dsp.delayWriteIdx] = (aL * fxSend + delayedR * fb).coerceIn(-1f, 1f)
                        dsp.delayLineR[dsp.delayWriteIdx] = (aR * fxSend + delayedL * fb).coerceIn(-1f, 1f)
                    } else if (inFxTail) {
                        dsp.delayLineL[dsp.delayWriteIdx] = (delayedR * fb).coerceIn(-1f, 1f)
                        dsp.delayLineR[dsp.delayWriteIdx] = (delayedL * fb).coerceIn(-1f, 1f)
                    } else {
                        dsp.delayLineL[dsp.delayWriteIdx] = delayedL * fb
                        dsp.delayLineR[dsp.delayWriteIdx] = delayedR * fb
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

    private fun computeHighShelfInto(freqHz: Float, sr: Float, gainDb: Float, out: FloatArray) {
        val a = 10.0.pow(gainDb.coerceIn(-30f, 12f) / 40.0)
        val w0 = 2.0 * PI * freqHz / sr
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / sqrt(2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
        val b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
        val b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
        val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
        val a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
        val a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha

        out[0] = (b0 / a0).toFloat()
        out[1] = (b1 / a0).toFloat()
        out[2] = (b2 / a0).toFloat()
        out[3] = (a1 / a0).toFloat()
        out[4] = (a2 / a0).toFloat()
    }
}
