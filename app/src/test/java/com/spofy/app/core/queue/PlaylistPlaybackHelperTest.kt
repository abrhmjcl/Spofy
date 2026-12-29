package com.spofy.app.core.queue

import com.spofy.app.core.state.PlaybackMode
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistPlaybackHelperTest {

    private fun track(id: String) = TrackEntity(
        id = id,
        sourceType = SourceType.YT_MUSIC,
        externalId = id,
        title = "Title $id",
        artist = "Artist",
        album = "Album",
        durationMs = 180_000L,
        codec = "aac",
        bitrateKbps = 128,
        sampleRateHz = 44_100,
        bitDepth = 16,
        isLossless = false,
        streamOrUri = "https://example.com/$id",
        updatedAtMs = 1L
    )

    @Test
    fun shouldAllowSmartAutoQueueOnlyOutsideOrWhenAutoplayOn() {
        assertTrue(PlaylistPlaybackHelper.shouldAllowSmartAutoQueue(playlistId = null, playlistAutoplayEnabled = false))
        assertTrue(PlaylistPlaybackHelper.shouldAllowSmartAutoQueue(playlistId = "pl1", playlistAutoplayEnabled = true))
        assertFalse(PlaylistPlaybackHelper.shouldAllowSmartAutoQueue(playlistId = "pl1", playlistAutoplayEnabled = false))
    }

    @Test
    fun sequentialWrapsToFirstWhenPlaylistAutoplayDisabled() {
        val q = listOf(track("t1"), track("t2"), track("t3"))
        val wrapped = PlaylistPlaybackHelper.resolveNextTrack(
            queue = q,
            curTrackId = "t3",
            mode = PlaybackMode.SEQUENTIAL,
            playlistId = "pl1",
            playlistAutoplayEnabled = false
        )
        assertEquals("t1", wrapped?.id)

        val noWrapWhenOn = PlaylistPlaybackHelper.resolveNextTrack(
            queue = q,
            curTrackId = "t3",
            mode = PlaybackMode.SEQUENTIAL,
            playlistId = "pl1",
            playlistAutoplayEnabled = true
        )
        assertNull(noWrapWhenOn)

        val noWrapOutsidePlaylist = PlaylistPlaybackHelper.resolveNextTrack(
            queue = q,
            curTrackId = "t3",
            mode = PlaybackMode.SEQUENTIAL,
            playlistId = null,
            playlistAutoplayEnabled = false
        )
        assertNull(noWrapOutsidePlaylist)
    }

    @Test
    fun filterQueueToPlaylistRemovesOutsideAndAutoQueuedTracks() {
        val t1 = track("t1")
        val t2 = track("t2")
        val auto1 = track("auto1")
        val outside = track("outside")

        val filtered = PlaylistPlaybackHelper.filterQueueToPlaylist(
            currentQueue = listOf(t2, auto1, outside, t1),
            playlistTracks = listOf(t1, t2),
            autoQueuedIds = setOf("auto1")
        )
        assertEquals(listOf("t2", "t1"), filtered.map { it.id })

        val fallback = PlaylistPlaybackHelper.filterQueueToPlaylist(
            currentQueue = listOf(auto1, outside),
            playlistTracks = listOf(t1, t2),
            autoQueuedIds = setOf("auto1")
        )
        assertEquals(listOf("t1", "t2"), fallback.map { it.id })
    }

    @Test
    fun shuffleWrapsToFirstTrackWhenPlaylistAutoplayDisabled() {
        val q = listOf(track("t1"), track("t2"), track("t3"))
        val wrapped = PlaylistPlaybackHelper.resolveNextTrack(
            queue = q,
            curTrackId = "t3",
            mode = PlaybackMode.SHUFFLE,
            playlistId = "pl1",
            playlistAutoplayEnabled = false
        )
        assertEquals("t1", wrapped?.id)
    }

    @Test
    fun orphanedActiveTrackNotInQueueWrapsToFirstWhenAutoplayDisabled() {
        val q = listOf(track("t1"), track("t2"))
        val wrapped = PlaylistPlaybackHelper.resolveNextTrack(
            queue = q,
            curTrackId = "auto_ext",
            mode = PlaybackMode.SEQUENTIAL,
            playlistId = "pl1",
            playlistAutoplayEnabled = false
        )
        assertEquals("t1", wrapped?.id)
    }

    @Test
    fun resolvePreviousTrackAndWrapResetWorkForAutoplayOff() {
        val q = listOf(track("t1"), track("t2"), track("t3"))
        assertEquals(
            "t3",
            PlaylistPlaybackHelper.resolvePreviousTrack(q, "t1", PlaybackMode.SEQUENTIAL, "pl1", false)?.id
        )
        assertEquals(
            "t2",
            PlaylistPlaybackHelper.resolvePreviousTrack(q, "t3", PlaybackMode.SHUFFLE, "pl1", false)?.id
        )
        assertNull(
            PlaylistPlaybackHelper.resolvePreviousTrack(q, "t1", PlaybackMode.SEQUENTIAL, "pl1", true)
        )
        assertTrue(PlaylistPlaybackHelper.shouldResetCompletedEdgesOnWrap(curIdx = 2, nextIdx = 0))
        assertFalse(PlaylistPlaybackHelper.shouldResetCompletedEdgesOnWrap(curIdx = 0, nextIdx = 1))
    }
}
