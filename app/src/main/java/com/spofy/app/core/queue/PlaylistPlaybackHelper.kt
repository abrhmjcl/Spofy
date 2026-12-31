package com.spofy.app.core.queue

import com.spofy.app.core.state.PlaybackMode
import com.spofy.app.data.db.TrackEntity

/**
 * Pure playlist queue rules shared by ViewModel foreground playback and
 * MediaSessionService background playback/Mix orchestration.
 */
object PlaylistPlaybackHelper {

    fun shouldAllowSmartAutoQueue(
        playlistId: String?,
        playlistAutoplayEnabled: Boolean
    ): Boolean = playlistId == null || playlistAutoplayEnabled

    fun resolveNextTrack(
        queue: List<TrackEntity>,
        curTrackId: String,
        mode: PlaybackMode,
        playlistId: String?,
        playlistAutoplayEnabled: Boolean
    ): TrackEntity? {
        if (queue.isEmpty()) return null
        val curIdx = queue.indexOfFirst { it.id == curTrackId }
        val lockToPlaylist = playlistId != null && !playlistAutoplayEnabled
        if (curIdx < 0) return if (lockToPlaylist) queue.first() else null
        return when (mode) {
            PlaybackMode.REPEAT_ONE -> queue[curIdx]
            PlaybackMode.REPEAT_ALL -> queue[(curIdx + 1) % queue.size]
            PlaybackMode.SEQUENTIAL -> queue.getOrNull(curIdx + 1) ?: if (lockToPlaylist) queue.first() else null
            PlaybackMode.SHUFFLE -> queue.getOrNull(curIdx + 1) ?: if (lockToPlaylist) queue.first() else null
        }
    }

    fun resolvePreviousTrack(
        queue: List<TrackEntity>,
        curTrackId: String,
        mode: PlaybackMode,
        playlistId: String?,
        playlistAutoplayEnabled: Boolean
    ): TrackEntity? {
        if (queue.isEmpty()) return null
        val curIdx = queue.indexOfFirst { it.id == curTrackId }
        val lockToPlaylist = playlistId != null && !playlistAutoplayEnabled
        if (curIdx < 0) return if (lockToPlaylist) queue.last() else null
        return when (mode) {
            PlaybackMode.REPEAT_ONE -> queue[curIdx]
            PlaybackMode.REPEAT_ALL -> queue[(curIdx - 1 + queue.size) % queue.size]
            PlaybackMode.SEQUENTIAL,
            PlaybackMode.SHUFFLE -> queue.getOrNull(curIdx - 1) ?: if (lockToPlaylist) queue.last() else null
        }
    }

    fun shouldResetCompletedEdgesOnWrap(curIdx: Int, nextIdx: Int): Boolean =
        curIdx >= 0 && nextIdx in 0..curIdx

    enum class MixedFabAction {
        TOGGLE_PLAY_PAUSE,
        ATTACH_MIX_LIVE,
        PLAY_FROM_START
    }

    fun resolveMixedFabAction(
        isPlaylistActive: Boolean,
        isMixModeEnabled: Boolean,
        isMixContextActive: Boolean
    ): MixedFabAction = when {
        !isPlaylistActive -> MixedFabAction.PLAY_FROM_START
        isMixModeEnabled && !isMixContextActive -> MixedFabAction.ATTACH_MIX_LIVE
        else -> MixedFabAction.TOGGLE_PLAY_PAUSE
    }

    fun filterQueueToPlaylist(
        currentQueue: List<TrackEntity>,
        playlistTracks: List<TrackEntity>,
        autoQueuedIds: Set<String>
    ): List<TrackEntity> {
        if (playlistTracks.isEmpty()) {
            return currentQueue.filterNot { it.id in autoQueuedIds }
        }
        val allowedIds = playlistTracks.mapTo(HashSet()) { it.id }
        val filtered = currentQueue.filter { it.id in allowedIds && it.id !in autoQueuedIds }
        return if (filtered.isNotEmpty()) filtered.distinctBy { it.id } else playlistTracks.distinctBy { it.id }
    }
}
