package com.spofy.app.audio.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.spofy.app.MediaNavCommand
import com.spofy.app.SpofyApplication
import com.spofy.app.audio.dsp.ContinuousBridgeAudioSink
import com.spofy.app.audio.dsp.MixBridgeCoordinator
import com.spofy.app.audio.studio.DualDeckStudioEngine
import com.spofy.app.audio.studio.MixEdgeKey
import com.spofy.app.audio.studio.MixTransitionKeys
import com.spofy.app.audio.studio.PreparedPlaylistTransition
import com.spofy.app.audio.studio.TransitionPreset
import com.spofy.app.core.queue.PlaylistPlaybackHelper
import com.spofy.app.data.db.PlaylistTrackRow
import com.spofy.app.data.db.PlaylistTransitionEntity
import com.spofy.app.data.remote.StreamForbiddenException
import com.spofy.app.data.remote.YouTubeChunkedDataSourceFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Media3 MediaSessionService for lockscreen controls, AudioFocus, noisy-audio pause,
 * and foregroundServiceType="mediaPlayback" compliance (CON-02, FR-03).
 */
@OptIn(UnstableApi::class)
class SpofyMediaSessionService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var bgMixJob: Job? = null
    private var bgStageJob: Job? = null
    private var bgArmJob: Job? = null
    private var bgAdvanceJob: Job? = null
    private var bgBridgeSink: ContinuousBridgeAudioSink? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as SpofyApplication
        val container = app.container

        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        val coordinator = container.mixBridgeCoordinator
        val mixProcessor = container.mixBridgeProcessor
        val livePlayWhenReady = java.util.concurrent.atomic.AtomicBoolean(true)
        val bridgeSink = ContinuousBridgeAudioSink(
            mixBridgeProcessor = mixProcessor,
            outputResampler = container.outputResampler,
            dspProcessor = container.audioProcessor,
            isPlayWhenReadyProvider = { livePlayWhenReady.get() },
            onBridgeFinished = { plan ->
                mainHandler.post {
                    if (!container.activePlaybackContext.hasActiveUi) {
                        Log.d(
                            "SpofyMixAudit",
                            "bgBridgeFinished pairKey=${plan.edgeKey.pairKey} to=${plan.toTrack.id}"
                        )
                    }
                    coordinator.onSpliceFinishedMain?.invoke(plan)
                }
            }
        )
        bgBridgeSink = bridgeSink
        coordinator.externalProgressProvider = { bridgeSink.getBridgeProgressSnapshot() }
        coordinator.externalActiveCheck = { bridgeSink.isBridgeActive() }
        coordinator.onCancelBridgeSink = { bridgeSink.cancelBridge() }

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = bridgeSink
        }

        val dataSourceFactory = YouTubeChunkedDataSourceFactory(this, container.okHttpClient)
        val noForbiddenRetryPolicy = object : DefaultLoadErrorHandlingPolicy() {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val ex = loadErrorInfo.exception
                if (ex is StreamForbiddenException || ex.cause is StreamForbiddenException) {
                    return C.TIME_UNSET
                }
                return super.getRetryDelayMsFor(loadErrorInfo)
            }
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(noForbiddenRetryPolicy)

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                50_000, // minBufferMs (steady cushion against flaky connections)
                120_000, // maxBufferMs
                2_500,  // bufferForPlaybackMs (smooth start without instant stutter)
                5_000   // bufferForPlaybackAfterRebufferMs (prevent rapid rebuffer loops)
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        fun removePendingSpliceItems() {
            val curIdx = exoPlayer.currentMediaItemIndex
            for (i in exoPlayer.mediaItemCount - 1 downTo 0) {
                if (i == curIdx) continue
                val item = exoPlayer.getMediaItemAt(i)
                if (item.localConfiguration?.tag == MixBridgeCoordinator.SPLICE_TAG) {
                    exoPlayer.removeMediaItem(i)
                }
            }
        }

        mixProcessor.setCallbacks(
            started = { plan ->
                mainHandler.post {
                    Log.d(
                        "SpofyMixAudit",
                        "singleSinkSpliceStart pairKey=${plan.edgeKey.pairKey} preset=${plan.presetName} " +
                            "bars=${plan.transitionBars} triggerPosAMs=${plan.triggerPosAMs} " +
                            "clipStartBMs=${plan.clipStartBMs} overshootMs=${plan.overshootMs} " +
                            "mixTotalFrames=${plan.mixTotalFrames44k} totalFrames=${plan.totalFrames44k}"
                    )
                    coordinator.onSpliceStartedMain?.invoke(plan)
                }
            },
            finished = { plan ->
                mainHandler.post {
                    Log.d(
                        "SpofyMixAudit",
                        "singleSinkSpliceFinished pairKey=${plan.edgeKey.pairKey} clipStartBMs=${plan.clipStartBMs}"
                    )
                    coordinator.onSpliceFinishedMain?.invoke(plan)
                }
            }
        )
        mixProcessor.setDiagnosticCallback { event, detail ->
            mainHandler.post {
                Log.w("SpofyMixAudit", "$event $detail")
            }
        }

        coordinator.onArmRequested = { plan ->
            if (exoPlayer.currentMediaItem?.mediaId != plan.fromTrackId) {
                false
            } else {
                removePendingSpliceItems()
                val clippedMeta = MediaMetadata.Builder()
                    .setTitle(plan.toTrack.title)
                    .setArtist(plan.toTrack.artist)
                    .setAlbumTitle(plan.toTrack.album)
                    .setArtworkUri(plan.toTrack.artworkUri?.let { Uri.parse(it) })
                    .build()
                val clippedItem = MediaItem.Builder()
                    .setMediaId(plan.toTrack.id)
                    .setUri(plan.toMediaUri)
                    .setMediaMetadata(clippedMeta)
                    .setTag(MixBridgeCoordinator.SPLICE_TAG)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(plan.clipStartBMs.coerceAtLeast(0L))
                            .build()
                    )
                    .build()
                val insertIndex = (exoPlayer.currentMediaItemIndex + 1).coerceIn(0, exoPlayer.mediaItemCount)
                exoPlayer.addMediaItem(insertIndex, clippedItem)
                mixProcessor.armPlan(plan, currentFallbackPosMs = exoPlayer.currentPosition.coerceAtLeast(0L))
                Log.d(
                    "SpofyMixAudit",
                    "singleSinkSpliceArmed pairKey=${plan.edgeKey.pairKey} triggerPosAMs=${plan.triggerPosAMs} " +
                        "mixEndInAMs=${plan.mixEndInAMs} fullDurAMs=${plan.fullDurAMs} " +
                        "handoffPosBMs=${plan.handoffPosBMs} clipStartBMs=${plan.clipStartBMs} " +
                        "overshootMs=${plan.overshootMs} activeClipOffsetMsA=${plan.activeClipOffsetMsA}"
                )
                true
            }
        }

        coordinator.onCancelRequested = { removeQueuedItem ->
            if (removeQueuedItem) {
                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                    removePendingSpliceItems()
                } else {
                    mainHandler.post { removePendingSpliceItems() }
                }
            }
        }

        var bgStaged: PreparedPlaylistTransition? = null
        var bgStagingEdgeKey: MixEdgeKey? = null
        var bgFailedEdgeKey: MixEdgeKey? = null
        var bgFailedAtWallMs: Long = 0L
        var bgArmEdgeKey: MixEdgeKey? = null
        val bgCompletedEdges = HashSet<String>()
        var bgCachedPlaylistId: String? = null
        var bgCachedForTrackId: String? = null
        var bgCachedRows: List<PlaylistTrackRow> = emptyList()
        var bgCachedTransitions: Map<String, PlaylistTransitionEntity> = emptyMap()

        fun clearBgMixPending() {
            bgStageJob?.cancel()
            bgStageJob = null
            bgArmJob?.cancel()
            bgArmJob = null
            bgStaged = null
            bgStagingEdgeKey = null
            bgArmEdgeKey = null
        }

        coordinator.onServiceAutoTransition = { plan ->
            val ctx = container.activePlaybackContext
            val nextIdx = ctx.queue.indexOfFirst { it.id == plan.toTrack.id }
            val curIdx = ctx.queue.indexOfFirst { it.id == plan.fromTrackId }
            container.activePlaybackContext = ctx.copy(activeTrackId = plan.toTrack.id)
            if (!ctx.hasActiveUi) {
                DualDeckStudioEngine.promotePreloadedPinToActive()
                if (curIdx >= 0 && nextIdx in 0..curIdx) {
                    bgCompletedEdges.clear()
                } else {
                    bgCompletedEdges.add(plan.edgeKey.itemEdgeKey)
                }
                bgStaged = null
                bgStagingEdgeKey = null
                bgArmEdgeKey = null
                if (bgFailedEdgeKey == plan.edgeKey) bgFailedEdgeKey = null
                val posB = plan.clipStartBMs.coerceAtLeast(0L)
                serviceScope.launch(Dispatchers.IO) {
                    runCatching { container.preferences.saveLastPlayedState(plan.toTrack.id, posB) }
                }
                Log.d(
                    "SpofyMixAudit",
                    "bgAutoTransitionDone pairKey=${plan.edgeKey.pairKey} to=${plan.toTrack.id} clipStartBMs=$posB"
                )
            }
        }

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                livePlayWhenReady.set(playWhenReady)
                if (!playWhenReady) {
                    bridgeSink.pauseForExplicitUserStop()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState != Player.STATE_ENDED) return
                val ctx = container.activePlaybackContext
                if (ctx.hasActiveUi || bgAdvanceJob?.isActive == true) return
                val curMediaId = exoPlayer.currentMediaItem?.mediaId ?: return
                val nextTrack = PlaylistPlaybackHelper.resolveNextTrack(
                    queue = ctx.queue,
                    curTrackId = curMediaId,
                    mode = ctx.playbackMode,
                    playlistId = ctx.playlistId,
                    playlistAutoplayEnabled = ctx.playlistAutoplayEnabled
                ) ?: return
                bgAdvanceJob = serviceScope.launch {
                    val resolved = container.resolvePlayableTrack(
                        trackId = nextTrack.id,
                        region = ctx.chartRegion,
                        fallbackTrack = nextTrack,
                        fallbackQueue = ctx.queue
                    ).getOrNull() ?: return@launch
                    val liveCtx = container.activePlaybackContext
                    if (liveCtx.hasActiveUi) return@launch
                    val item = MediaItem.Builder()
                        .setMediaId(resolved.track.id)
                        .setUri(resolved.uri)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(resolved.track.title)
                                .setArtist(resolved.track.artist)
                                .setAlbumTitle(resolved.track.album)
                                .setArtworkUri(resolved.track.artworkUri?.let { Uri.parse(it) })
                                .build()
                        )
                        .build()
                    coordinator.armedPlan = null
                    coordinator.activeClipOffsetMs = 0L
                    mixProcessor.onNewMediaItem(0L)
                    exoPlayer.setMediaItem(item)
                    exoPlayer.prepare()
                    exoPlayer.play()
                    container.activePlaybackContext = liveCtx.copy(activeTrackId = resolved.track.id)
                    withContext(Dispatchers.IO) {
                        runCatching { container.preferences.saveLastPlayedState(resolved.track.id, 0L) }
                    }
                    Log.d("SpofyMixAudit", "bgEndedAdvance to=${resolved.track.id}")
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (kotlin.math.abs(newPosition.positionMs - oldPosition.positionMs) > 2_000L ||
                    oldPosition.mediaItemIndex != newPosition.mediaItemIndex
                ) {
                    Log.w(
                        "SpofyPosAudit",
                        "discontinuity reason=$reason oldIdx=${oldPosition.mediaItemIndex} oldMs=${oldPosition.positionMs} " +
                            "newIdx=${newPosition.mediaItemIndex} newMs=${newPosition.positionMs} " +
                            "clipOff=${coordinator.activeClipOffsetMs} phase=${mixProcessor.getCurrentPhase()} " +
                            "mediaId=${newPosition.mediaItem?.mediaId}"
                    )
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val plan = coordinator.armedPlan
                val isSpliceItem = mediaItem?.localConfiguration?.tag == MixBridgeCoordinator.SPLICE_TAG
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                    plan != null &&
                    isSpliceItem &&
                    mediaItem?.mediaId == plan.toTrack.id
                ) {
                    coordinator.armedPlan = null
                    coordinator.activeClipOffsetMs = plan.clipStartBMs
                    mixProcessor.onAutoTransitionIntoNextItem()
                    Log.d(
                        "SpofyMixAudit",
                        "singleSinkAutoTransition pairKey=${plan.edgeKey.pairKey} to=${plan.toTrack.id} " +
                            "clipStartBMs=${plan.clipStartBMs} handoffPosBMs=${plan.handoffPosBMs}"
                    )
                    coordinator.onServiceAutoTransition?.invoke(plan)
                    coordinator.onAutoTransitionToSplice?.invoke(plan)
                } else if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                    // Only reset clip offset if the active item is not a splice item.
                    if (!isSpliceItem) {
                        coordinator.activeClipOffsetMs = 0L
                    }
                }
            }
        })

        // Background Mix staging & arming loop: runs only when the UI Activity is gone
        // so mixed playlist transitions keep playing seamlessly after the app is closed.
        bgMixJob = serviceScope.launch {
            while (isActive) {
                val ctx = container.activePlaybackContext
                val mixPlId = ctx.automixPlaylistId
                if (ctx.hasActiveUi) {
                    if (bgStaged != null || bgStageJob?.isActive == true || bgArmJob?.isActive == true) {
                        clearBgMixPending()
                        bgCachedPlaylistId = null
                        bgCachedForTrackId = null
                    }
                    delay(500L)
                    continue
                }
                if (mixPlId == null || !exoPlayer.playWhenReady || exoPlayer.playbackState != Player.STATE_READY) {
                    delay(450L)
                    continue
                }
                if (bridgeSink.isBridgeActive() || mixProcessor.isSplicingNow()) {
                    delay(150L)
                    continue
                }
                val curMediaId = exoPlayer.currentMediaItem?.mediaId
                val curTrack = ctx.queue.firstOrNull { it.id == curMediaId }
                if (curMediaId == null || curTrack == null || ctx.queue.size <= 1) {
                    delay(500L)
                    continue
                }
                if (ctx.activeTrackId != curMediaId) {
                    container.activePlaybackContext = ctx.copy(activeTrackId = curMediaId)
                }
                val nextTr = PlaylistPlaybackHelper.resolveNextTrack(
                    queue = ctx.queue,
                    curTrackId = curMediaId,
                    mode = ctx.playbackMode,
                    playlistId = ctx.playlistId,
                    playlistAutoplayEnabled = ctx.playlistAutoplayEnabled
                )
                if (nextTr == null || nextTr.id == curTrack.id) {
                    delay(500L)
                    continue
                }
                if (bgCachedPlaylistId != mixPlId || bgCachedForTrackId != curTrack.id) {
                    bgCachedPlaylistId = mixPlId
                    bgCachedForTrackId = curTrack.id
                    val loaded = withContext(Dispatchers.IO) {
                        val rows = runCatching { container.dao.observePlaylistTracks(mixPlId).first() }.getOrDefault(emptyList())
                        val transList = runCatching { container.dao.observePlaylistTransitions(mixPlId).first() }.getOrDefault(emptyList())
                        val transMap = LinkedHashMap<String, PlaylistTransitionEntity>(transList.size * 3)
                        for (entity in transList) {
                            transMap[entity.id] = entity
                            MixTransitionKeys.extractItemEdgeKey(entity.playlistId, entity.id)?.let { key ->
                                transMap[key] = entity
                            }
                        }
                        rows to transMap
                    }
                    bgCachedRows = loaded.first
                    bgCachedTransitions = loaded.second
                }
                val matchIdx = bgCachedRows.indices.firstOrNull { i ->
                    bgCachedRows[i].track.id == curTrack.id &&
                        bgCachedRows.getOrNull(i + 1)?.track?.id == nextTr.id
                }
                val fromEntryId = matchIdx?.let { bgCachedRows[it].entryId }
                val toEntryId = matchIdx?.let { bgCachedRows[it + 1].entryId }
                val edgeKey = MixEdgeKey(
                    playlistId = mixPlId,
                    outgoingItemId = fromEntryId ?: curTrack.id,
                    incomingItemId = toEntryId ?: nextTr.id
                )
                val pairTrans = MixTransitionKeys.lookupTransition(
                    transitions = bgCachedTransitions,
                    playlistId = mixPlId,
                    outgoingItemId = fromEntryId,
                    incomingItemId = toEntryId,
                    fromTrackId = curTrack.id,
                    toTrackId = nextTr.id
                ) ?: bgCachedTransitions.values
                    .asSequence()
                    .filter {
                        it.playlistId == mixPlId &&
                            it.fromTrackId == curTrack.id &&
                            it.toTrackId == nextTr.id
                    }
                    .maxByOrNull { it.updatedAtMs }
                if (pairTrans?.presetName == TransitionPreset.NO_TRANSITION.name ||
                    bgCompletedEdges.contains(edgeKey.itemEdgeKey)
                ) {
                    delay(450L)
                    continue
                }
                val clipOffset = coordinator.activeClipOffsetMs
                val rawDur = exoPlayer.duration
                if (rawDur <= 8_000L) {
                    delay(350L)
                    continue
                }
                val fullDurA = clipOffset + rawDur
                val pos = clipOffset + exoPlayer.currentPosition.coerceAtLeast(0L)
                val remainingMs = (fullDurA - pos).coerceAtLeast(0L)
                val alreadyArmed = coordinator.isArmedFor(edgeKey)
                val currentStaged = bgStaged?.takeIf {
                    it.edgeKey == edgeKey && it.fromTrack.id == curTrack.id && it.toTrack.id == nextTr.id
                }
                val allowRetry = bgFailedEdgeKey == edgeKey &&
                    remainingMs > 18_000L &&
                    (android.os.SystemClock.elapsedRealtime() - bgFailedAtWallMs) >= 8_000L

                if (currentStaged == null &&
                    !alreadyArmed &&
                    bgStagingEdgeKey != edgeKey &&
                    (bgFailedEdgeKey != edgeKey || allowRetry) &&
                    (pos >= 2_500L || remainingMs <= 45_000L)
                ) {
                    bgStagingEdgeKey = edgeKey
                    val trackACopy = curTrack.copy(durationMs = fullDurA)
                    val region = ctx.chartRegion
                    Log.d("SpofyMixAudit", "bgMixStageStart pairKey=${edgeKey.pairKey} from=${curTrack.id} to=${nextTr.id}")
                    bgStageJob?.cancel()
                    bgStageJob = serviceScope.launch {
                        val prepared = try {
                            container.playlistMixEngine.preparePlaylistTransition(
                                edgeKey = edgeKey,
                                fromTrack = trackACopy,
                                toTrack = nextTr,
                                savedEntity = pairTrans,
                                region = region
                            )
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            null
                        }
                        if (bgStagingEdgeKey == edgeKey) {
                            if (prepared != null) {
                                bgStaged = prepared
                                bgFailedEdgeKey = null
                            } else {
                                bgFailedEdgeKey = edgeKey
                                bgFailedAtWallMs = android.os.SystemClock.elapsedRealtime()
                            }
                            bgStagingEdgeKey = null
                        }
                    }
                } else if (currentStaged != null &&
                    !currentStaged.skipTransition &&
                    !alreadyArmed &&
                    bgArmEdgeKey != edgeKey &&
                    pos < currentStaged.triggerPosAMs - 180L
                ) {
                    bgArmEdgeKey = edgeKey
                    val region = ctx.chartRegion
                    bgArmJob?.cancel()
                    bgArmJob = serviceScope.launch {
                        var pinnedPath: String? = null
                        try {
                            val resolved = container.resolvePlayableTrack(
                                trackId = nextTr.id,
                                region = region,
                                fallbackTrack = nextTr,
                                fallbackQueue = ctx.queue,
                                isPreload = true
                            ).getOrNull()
                            if (resolved == null) {
                                bgFailedEdgeKey = edgeKey
                                bgFailedAtWallMs = android.os.SystemClock.elapsedRealtime()
                                return@launch
                            }
                            pinnedPath = resolved.studioMediaPath
                            val plan = withContext(Dispatchers.Default) {
                                container.playlistMixEngine.renderPlaylistTransitionSplice(
                                    edgeKey = edgeKey,
                                    toMediaUri = resolved.uri,
                                    fullDurAMs = fullDurA,
                                    activeClipOffsetMsA = clipOffset,
                                    pinnedMediaPath = pinnedPath
                                )
                            }
                            if (plan == null) {
                                DualDeckStudioEngine.clearPreloadedPinnedPlaybackMediaPathIfMatches(pinnedPath)
                                bgFailedEdgeKey = edgeKey
                                bgFailedAtWallMs = android.os.SystemClock.elapsedRealtime()
                                return@launch
                            }
                            val liveClip = coordinator.activeClipOffsetMs
                            val livePos = liveClip + exoPlayer.currentPosition.coerceAtLeast(0L)
                            val liveCtx = container.activePlaybackContext
                            val stillValid = !liveCtx.hasActiveUi &&
                                exoPlayer.currentMediaItem?.mediaId == curTrack.id &&
                                liveCtx.automixPlaylistId == mixPlId &&
                                livePos < plan.triggerPosAMs - 150L
                            if (!stillValid || !coordinator.arm(plan)) {
                                DualDeckStudioEngine.clearPreloadedPinnedPlaybackMediaPathIfMatches(pinnedPath)
                                if (stillValid) {
                                    bgFailedEdgeKey = edgeKey
                                    bgFailedAtWallMs = android.os.SystemClock.elapsedRealtime()
                                }
                            } else {
                                Log.d(
                                    "SpofyMixAudit",
                                    "bgMixSpliceArmed pairKey=${plan.edgeKey.pairKey} triggerPosAMs=${plan.triggerPosAMs}"
                                )
                            }
                        } catch (ce: CancellationException) {
                            DualDeckStudioEngine.clearPreloadedPinnedPlaybackMediaPathIfMatches(pinnedPath)
                            throw ce
                        } finally {
                            if (bgArmEdgeKey == edgeKey) bgArmEdgeKey = null
                        }
                    }
                }
                delay(250L)
            }
        }

        val navListeners = java.util.concurrent.CopyOnWriteArraySet<Player.Listener>()
        // Expose Next/Previous controls in the Media3 notification & lockscreen because queue management lives in SpofyViewModel.
        val navForwardingPlayer = object : ForwardingPlayer(exoPlayer) {
            override fun addListener(listener: Player.Listener) {
                navListeners.add(listener)
                super.addListener(listener)
            }

            override fun removeListener(listener: Player.Listener) {
                navListeners.remove(listener)
                super.removeListener(listener)
            }

            override fun getAvailableCommands(): Player.Commands {
                val builder = super.getAvailableCommands().buildUpon()
                if (container.canSkipNext) {
                    builder
                        .add(Player.COMMAND_SEEK_TO_NEXT)
                        .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                } else {
                    builder
                        .remove(Player.COMMAND_SEEK_TO_NEXT)
                        .remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                }
                if (container.canSkipPrevious) {
                    builder
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                } else {
                    builder
                        .remove(Player.COMMAND_SEEK_TO_PREVIOUS)
                        .remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                }
                return builder.build()
            }

            override fun isCommandAvailable(command: Int): Boolean = when (command) {
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> container.canSkipNext
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> container.canSkipPrevious
                else -> super.isCommandAvailable(command)
            }

            override fun hasNextMediaItem(): Boolean = container.canSkipNext
            override fun hasPreviousMediaItem(): Boolean = container.canSkipPrevious

            override fun seekTo(positionMs: Long) {
                coordinator.lastExternalSeekWallMs = android.os.SystemClock.elapsedRealtime()
                bridgeSink.cancelBridge()
                val cancelled = mixProcessor.onUserSeek(positionMs, isSameItem = true)
                if (cancelled) {
                    coordinator.armedPlan = null
                    removePendingSpliceItems()
                }
                super.seekTo(positionMs)
            }

            override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
                coordinator.lastExternalSeekWallMs = android.os.SystemClock.elapsedRealtime()
                bridgeSink.cancelBridge()
                val sameItem = mediaItemIndex == exoPlayer.currentMediaItemIndex
                val cancelled = mixProcessor.onUserSeek(positionMs, isSameItem = sameItem)
                if (cancelled || !sameItem) {
                    coordinator.armedPlan = null
                    removePendingSpliceItems()
                }
                super.seekTo(mediaItemIndex, positionMs)
            }

            override fun setMediaItem(mediaItem: MediaItem) {
                bridgeSink.cancelBridge()
                coordinator.armedPlan = null
                coordinator.activeClipOffsetMs = 0L
                mixProcessor.onNewMediaItem(0L)
                super.setMediaItem(mediaItem)
            }

            override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
                bridgeSink.cancelBridge()
                coordinator.armedPlan = null
                coordinator.activeClipOffsetMs = 0L
                mixProcessor.onNewMediaItem(startPositionMs)
                super.setMediaItem(mediaItem, startPositionMs)
            }

            override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
                bridgeSink.cancelBridge()
                coordinator.armedPlan = null
                coordinator.activeClipOffsetMs = 0L
                mixProcessor.onNewMediaItem(if (resetPosition) 0L else exoPlayer.currentPosition)
                super.setMediaItem(mediaItem, resetPosition)
            }

            override fun setMediaItems(mediaItems: MutableList<MediaItem>) {
                bridgeSink.cancelBridge()
                coordinator.armedPlan = null
                coordinator.activeClipOffsetMs = 0L
                mixProcessor.onNewMediaItem(0L)
                super.setMediaItems(mediaItems)
            }

            override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
                bridgeSink.cancelBridge()
                coordinator.armedPlan = null
                coordinator.activeClipOffsetMs = 0L
                mixProcessor.onNewMediaItem(if (resetPosition) 0L else exoPlayer.currentPosition)
                super.setMediaItems(mediaItems, resetPosition)
            }

            override fun setMediaItems(
                mediaItems: MutableList<MediaItem>,
                startIndex: Int,
                startPositionMs: Long
            ) {
                bridgeSink.cancelBridge()
                coordinator.armedPlan = null
                coordinator.activeClipOffsetMs = 0L
                mixProcessor.onNewMediaItem(startPositionMs)
                super.setMediaItems(mediaItems, startIndex, startPositionMs)
            }

            override fun seekToNext() {
                container.mediaNavCommands.tryEmit(MediaNavCommand.NEXT)
            }

            override fun seekToNextMediaItem() {
                container.mediaNavCommands.tryEmit(MediaNavCommand.NEXT)
            }

            override fun pause() {
                if (container.isPlaylistMixBridging &&
                    mediaSession?.controllerForCurrentRequest?.let { it.uid != Process.myUid() } == true
                ) {
                    container.onBridgePauseRequested?.invoke()
                    return
                }
                super.pause()
            }

            override fun setPlayWhenReady(playWhenReady: Boolean) {
                if (!playWhenReady &&
                    container.isPlaylistMixBridging &&
                    mediaSession?.controllerForCurrentRequest?.let { it.uid != Process.myUid() } == true
                ) {
                    container.onBridgePauseRequested?.invoke()
                    return
                }
                super.setPlayWhenReady(playWhenReady)
            }

            override fun seekToPrevious() {
                container.mediaNavCommands.tryEmit(MediaNavCommand.PREVIOUS)
            }

            override fun seekToPreviousMediaItem() {
                container.mediaNavCommands.tryEmit(MediaNavCommand.PREVIOUS)
            }
        }

        container.onQueueNavAvailabilityChanged = {
            mainHandler.post {
                val cmds = navForwardingPlayer.availableCommands
                navListeners.forEach { listener ->
                    runCatching { listener.onAvailableCommandsChanged(cmds) }
                }
            }
        }
        mediaSession = MediaSession.Builder(this, navForwardingPlayer).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        val isTrustedCaller = controllerInfo.packageName == packageName ||
            controllerInfo.uid == Process.myUid() ||
            controllerInfo.uid == Process.SYSTEM_UID ||
            controllerInfo.isTrusted
        return if (isTrustedCaller) mediaSession else null
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val container = (application as? SpofyApplication)?.container
        val bridgeActive = bgBridgeSink?.isBridgeActive() == true
        val spliceArmed = container?.mixBridgeCoordinator?.armedPlan != null
        if (container?.isPlaylistMixBridging == true || bridgeActive || spliceArmed) {
            super.onTaskRemoved(rootIntent)
            return
        }
        val player = mediaSession?.player
        if (player == null ||
            !player.playWhenReady ||
            player.playbackState == Player.STATE_IDLE ||
            player.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
            return
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        bgMixJob?.cancel()
        bgStageJob?.cancel()
        bgArmJob?.cancel()
        bgAdvanceJob?.cancel()
        serviceScope.cancel()
        bgBridgeSink = null
        (application as? SpofyApplication)?.container?.let { c ->
            c.onQueueNavAvailabilityChanged = null
            c.mixBridgeCoordinator.onArmRequested = null
            c.mixBridgeCoordinator.onCancelRequested = null
            c.mixBridgeCoordinator.onServiceAutoTransition = null
            c.mixBridgeCoordinator.externalProgressProvider = null
            c.mixBridgeCoordinator.externalActiveCheck = null
            c.mixBridgeCoordinator.onCancelBridgeSink = null
            c.mixBridgeProcessor.setCallbacks(null, null)
            c.mixBridgeProcessor.setDiagnosticCallback(null)
            c.mixBridgeCoordinator.cancel(removeQueuedItem = false)
        }
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
