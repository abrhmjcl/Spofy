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
import com.spofy.app.data.remote.StreamForbiddenException
import com.spofy.app.data.remote.YouTubeChunkedDataSourceFactory

/**
 * Media3 MediaSessionService for lockscreen controls, AudioFocus, noisy-audio pause,
 * and foregroundServiceType="mediaPlayback" compliance (CON-02, FR-03).
 */
@OptIn(UnstableApi::class)
class SpofyMediaSessionService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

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
                    coordinator.onSpliceFinishedMain?.invoke(plan)
                }
            }
        )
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

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                livePlayWhenReady.set(playWhenReady)
                if (!playWhenReady) {
                    bridgeSink.pauseForExplicitUserStop()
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
                    coordinator.onAutoTransitionToSplice?.invoke(plan)
                } else if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                    // Only reset clip offset if the active item is not a splice item.
                    if (!isSpliceItem) {
                        coordinator.activeClipOffsetMs = 0L
                    }
                }
            }
        })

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
        if (container?.isPlaylistMixBridging == true) {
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
        (application as? SpofyApplication)?.container?.let { c ->
            c.onQueueNavAvailabilityChanged = null
            c.mixBridgeCoordinator.onArmRequested = null
            c.mixBridgeCoordinator.onCancelRequested = null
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
