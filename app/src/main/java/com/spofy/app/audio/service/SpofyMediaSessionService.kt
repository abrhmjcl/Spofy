package com.spofy.app.audio.service

import android.content.Context
import android.content.Intent
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.spofy.app.MediaNavCommand
import com.spofy.app.SpofyApplication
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

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(container.audioProcessor))
                    .build()
            }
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
                25_000, // minBufferMs
                90_000, // maxBufferMs
                1_200,  // bufferForPlaybackMs (fast initial audio)
                2_500   // bufferForPlaybackAfterRebufferMs (steady resume)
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

        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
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
        (application as? SpofyApplication)?.container?.onQueueNavAvailabilityChanged = null
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
