package com.spofy.app.core.state

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Pure unidirectional state transition result (Mobius pattern). */
data class Next<M, F>(
    val model: M,
    val effects: Set<F> = emptySet()
)

fun interface Update<M, E, F> {
    fun update(model: M, event: E): Next<M, F>
}

fun interface EffectHandler<F, E> {
    suspend fun handle(effect: F, dispatch: (E) -> Unit)
}

/**
 * Lifecycle-safe Mobius loop runner backed by StateFlow.
 */
class MobiusStore<M, E, F>(
    initialModel: M,
    private val update: Update<M, E, F>,
    private val effectHandler: EffectHandler<F, E>,
    private val scope: CoroutineScope,
    private val onEffectError: ((F, Throwable) -> Unit)? = null
) {
    private val _model = MutableStateFlow(initialModel)
    val model: StateFlow<M> = _model.asStateFlow()

    @Synchronized
    fun dispatch(event: E) {
        val next = update.update(_model.value, event)
        _model.value = next.model
        for (effect in next.effects) {
            scope.launch {
                try {
                    effectHandler.handle(effect, ::dispatch)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    onEffectError?.invoke(effect, t)
                }
            }
        }
    }
}

enum class PlaybackLifecycleState {
    IDLE, BUFFERING, PLAYING, PAUSED, ENDED, ERROR
}

enum class PlaybackMode {
    SEQUENTIAL, SHUFFLE, REPEAT_ALL, REPEAT_ONE
}

data class PlaybackSessionModel(
    val state: PlaybackLifecycleState = PlaybackLifecycleState.IDLE,
    val activeTrackId: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackMode: PlaybackMode = PlaybackMode.SEQUENTIAL,
    val automixEnabled: Boolean = false,
    val errorCode: String? = null,
    val errorMessage: String? = null
)

sealed interface PlaybackEvent {
    data class SelectTrackAndPlay(val trackId: String, val durationMs: Long) : PlaybackEvent
    data object DecoderReady : PlaybackEvent
    data class PlaybackFailed(val code: String, val message: String) : PlaybackEvent
    data object Pause : PlaybackEvent
    data object Resume : PlaybackEvent
    data class Seek(val targetMs: Long) : PlaybackEvent
    data class ProgressTick(val positionMs: Long, val durationMs: Long = 0L) : PlaybackEvent
    data class EndOfTrack(val nextTrackId: String?, val nextDurationMs: Long) : PlaybackEvent
    data class SeamlessTrackHandoff(
        val fromTrackId: String?,
        val fromDurationMs: Long,
        val nextTrackId: String,
        val nextDurationMs: Long,
        val positionMs: Long
    ) : PlaybackEvent
    data class SetPlaybackMode(val mode: PlaybackMode) : PlaybackEvent
    data class RestorePaused(val trackId: String, val positionMs: Long, val durationMs: Long) : PlaybackEvent
    data class RestoreLive(
        val trackId: String,
        val positionMs: Long,
        val durationMs: Long,
        val isPlaying: Boolean
    ) : PlaybackEvent
}

sealed interface PlaybackEffect {
    data class PrepareAudioSource(val trackId: String) : PlaybackEffect
    data class StartPlayback(val trackId: String, val positionMs: Long) : PlaybackEffect
    data object PausePlayback : PlaybackEffect
    data class SeekPlayback(val positionMs: Long) : PlaybackEffect
    data class RecordHistoryIfValid(val trackId: String, val listenedMs: Long, val durationMs: Long) : PlaybackEffect
    data object StopForegroundService : PlaybackEffect
}

/**
 * Pure Update enforcing Section 7.1 PlaybackSession state machine and forbidden transitions:
 * - IDLE -> PLAYING forbidden (must pass through BUFFERING)
 * - ERROR -> PLAYING forbidden (must re-validate source via BUFFERING)
 * - ENDED -> PAUSED forbidden
 */
object PlaybackSessionUpdate : Update<PlaybackSessionModel, PlaybackEvent, PlaybackEffect> {
    override fun update(
        model: PlaybackSessionModel,
        event: PlaybackEvent
    ): Next<PlaybackSessionModel, PlaybackEffect> = when (event) {
        is PlaybackEvent.SelectTrackAndPlay -> {
            if (event.trackId.isBlank() || event.trackId.length > 128) {
                Next(
                    model.copy(
                        state = PlaybackLifecycleState.ERROR,
                        errorCode = "404_TRACK_NOT_FOUND",
                        errorMessage = "Track ID tidak valid."
                    ),
                    setOf(PlaybackEffect.PausePlayback)
                )
            } else {
                Next(
                    model.copy(
                        state = PlaybackLifecycleState.BUFFERING,
                        activeTrackId = event.trackId,
                        positionMs = 0L,
                        durationMs = event.durationMs.coerceAtLeast(0L),
                        errorCode = null,
                        errorMessage = null
                    ),
                    setOf(PlaybackEffect.PrepareAudioSource(event.trackId))
                )
            }
        }

        PlaybackEvent.DecoderReady -> {
            if (model.state != PlaybackLifecycleState.BUFFERING || model.activeTrackId == null) {
                Next(model) // Guard against forbidden IDLE/ERROR -> PLAYING
            } else {
                Next(
                    model.copy(state = PlaybackLifecycleState.PLAYING),
                    setOf(PlaybackEffect.StartPlayback(model.activeTrackId, model.positionMs))
                )
            }
        }

        is PlaybackEvent.PlaybackFailed -> Next(
            model.copy(
                state = PlaybackLifecycleState.ERROR,
                errorCode = event.code,
                errorMessage = event.message
            ),
            setOf(PlaybackEffect.PausePlayback)
        )

        PlaybackEvent.Pause -> {
            if (model.state != PlaybackLifecycleState.PLAYING && model.state != PlaybackLifecycleState.BUFFERING) {
                Next(model) // Forbids ENDED -> PAUSED and IDLE -> PAUSED
            } else {
                Next(
                    model.copy(state = PlaybackLifecycleState.PAUSED),
                    setOf(PlaybackEffect.PausePlayback)
                )
            }
        }

        PlaybackEvent.Resume -> {
            if ((model.state != PlaybackLifecycleState.PAUSED && model.state != PlaybackLifecycleState.BUFFERING) ||
                model.activeTrackId == null
            ) {
                Next(model) // Forbids ERROR/IDLE -> PLAYING without BUFFERING
            } else {
                Next(
                    model.copy(state = PlaybackLifecycleState.PLAYING),
                    setOf(PlaybackEffect.StartPlayback(model.activeTrackId, model.positionMs))
                )
            }
        }

        is PlaybackEvent.Seek -> {
            val clamped = if (model.durationMs > 0L) {
                event.targetMs.coerceIn(0L, model.durationMs)
            } else {
                event.targetMs.coerceAtLeast(0L)
            }
            Next(
                model.copy(positionMs = clamped),
                setOf(PlaybackEffect.SeekPlayback(clamped))
            )
        }

        is PlaybackEvent.ProgressTick -> {
            if (model.state == PlaybackLifecycleState.PLAYING) {
                val nextDuration = if (event.durationMs > 0L) event.durationMs else model.durationMs
                val clampedPos = if (nextDuration > 0L) {
                    event.positionMs.coerceIn(0L, nextDuration)
                } else {
                    event.positionMs.coerceAtLeast(0L)
                }
                Next(model.copy(positionMs = clampedPos, durationMs = nextDuration))
            } else {
                Next(model)
            }
        }

        is PlaybackEvent.EndOfTrack -> {
            if (model.state != PlaybackLifecycleState.PLAYING && model.state != PlaybackLifecycleState.BUFFERING) {
                Next(model)
            } else {
                val historyEffect = model.activeTrackId?.let {
                    setOf(PlaybackEffect.RecordHistoryIfValid(it, model.positionMs, model.durationMs))
                } ?: emptySet()

                if (event.nextTrackId != null) {
                    Next(
                        model.copy(
                            state = PlaybackLifecycleState.BUFFERING,
                            activeTrackId = event.nextTrackId,
                            positionMs = 0L,
                            durationMs = event.nextDurationMs.coerceAtLeast(0L)
                        ),
                        historyEffect + PlaybackEffect.PrepareAudioSource(event.nextTrackId)
                    )
                } else {
                    Next(
                        model.copy(state = PlaybackLifecycleState.ENDED, positionMs = model.durationMs),
                        historyEffect + PlaybackEffect.StopForegroundService
                    )
                }
            }
        }

        is PlaybackEvent.SeamlessTrackHandoff -> {
            val historyEffect = event.fromTrackId?.let {
                setOf(PlaybackEffect.RecordHistoryIfValid(it, event.fromDurationMs, event.fromDurationMs))
            } ?: emptySet()
            val safeDur = event.nextDurationMs.coerceAtLeast(0L)
            val safePos = if (safeDur > 0L) event.positionMs.coerceIn(0L, safeDur) else event.positionMs.coerceAtLeast(0L)
            Next(
                model.copy(
                    state = PlaybackLifecycleState.PLAYING,
                    activeTrackId = event.nextTrackId,
                    positionMs = safePos,
                    durationMs = safeDur,
                    errorCode = null,
                    errorMessage = null
                ),
                historyEffect
            )
        }

        is PlaybackEvent.SetPlaybackMode -> Next(model.copy(playbackMode = event.mode))

        is PlaybackEvent.RestorePaused -> {
            if (event.trackId.isBlank() || event.trackId.length > 128) {
                Next(model)
            } else {
                Next(
                    model.copy(
                        state = PlaybackLifecycleState.PAUSED,
                        activeTrackId = event.trackId,
                        positionMs = event.positionMs.coerceAtLeast(0L),
                        durationMs = event.durationMs.coerceAtLeast(0L),
                        errorCode = null,
                        errorMessage = null
                    )
                )
            }
        }

        is PlaybackEvent.RestoreLive -> {
            if (event.trackId.isBlank() || event.trackId.length > 128) {
                Next(model)
            } else {
                val safeDur = event.durationMs.coerceAtLeast(0L)
                val safePos = if (safeDur > 0L) {
                    event.positionMs.coerceIn(0L, safeDur)
                } else {
                    event.positionMs.coerceAtLeast(0L)
                }
                Next(
                    model.copy(
                        state = if (event.isPlaying) PlaybackLifecycleState.PLAYING else PlaybackLifecycleState.PAUSED,
                        activeTrackId = event.trackId,
                        positionMs = safePos,
                        durationMs = safeDur,
                        errorCode = null,
                        errorMessage = null
                    )
                )
            }
        }
    }
}
