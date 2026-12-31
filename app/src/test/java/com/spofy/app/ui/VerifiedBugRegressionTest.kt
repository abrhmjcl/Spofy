package com.spofy.app.ui

import com.spofy.app.data.db.PersonalTopRow
import com.spofy.app.data.db.RecentHistoryRow
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class VerifiedBugRegressionTest {

    private fun track(id: String, title: String = "Title $id", artist: String = "Artist $id") = TrackEntity(
        id = id,
        sourceType = SourceType.YT_MUSIC,
        externalId = id.removePrefix("ytm:"),
        title = title,
        artist = artist,
        album = "",
        durationMs = 200_000L,
        codec = "OPUS",
        sampleRateHz = 48_000,
        bitDepth = 16,
        bitrateKbps = 160,
        isLossless = false,
        streamOrUri = "https://music.youtube.com/watch?v=${id.removePrefix("ytm:")}",
        artworkUri = "https://example.com/$id.jpg",
        updatedAtMs = 0L
    )

    @Test
    fun buildFrequentRecentsFiltersUnknownAndBlankArtistsAcrossAllSources() {
        val unknownTop = track("ytm:u1", "Unknown Top", "Unknown Artist")
        val blankTop = track("ytm:b1", "Blank Top", "   ")
        val validTop = track("ytm:v1", "Valid Top", "Hindia")
        val unknownRecent = track("ytm:u2", "Unknown Recent", "<unknown>")
        val lowerUnknownRecent = track("ytm:u3", "Lower Unknown", "unknown artist")
        val validRecent = track("ytm:v2", "Valid Recent", "Tulus")
        val blankFallback = track("ytm:b2", "Blank Fallback", "")
        val unknownFallback = track("ytm:u4", "Unknown Fallback", "Unknown Artist")
        val validFallback = track("ytm:v3", "Valid Fallback", "Nadhif Basalamah")

        val result = HomeTasteRotation.buildFrequentRecents(
            personalTop = listOf(
                PersonalTopRow(unknownTop.id, unknownTop.title, unknownTop.artist, 20, 200_000L),
                PersonalTopRow(blankTop.id, blankTop.title, blankTop.artist, 15, 150_000L),
                PersonalTopRow(validTop.id, validTop.title, validTop.artist, 10, 100_000L)
            ),
            recentHistory = listOf(
                RecentHistoryRow("h1", 500L, 120_000L, true, unknownRecent),
                RecentHistoryRow("h2", 400L, 120_000L, true, lowerUnknownRecent),
                RecentHistoryRow("h3", 300L, 120_000L, true, validRecent)
            ),
            tracksById = mapOf(
                unknownTop.id to unknownTop,
                blankTop.id to blankTop,
                validTop.id to validTop
            ),
            fallbackTracks = listOf(blankFallback, unknownFallback, validFallback),
            limit = 3
        )

        assertEquals(listOf("ytm:v1", "ytm:v2", "ytm:v3"), result.map { it.id })
        assertTrue(result.none { it.artist.isBlank() || it.artist.equals("Unknown Artist", ignoreCase = true) })
    }

    @Test
    fun buildFrequentRecentsFallsBackToRecentHistoryWhenTracksByIdArtistIsUnknown() {
        val staleUnknown = track("ytm:1", "Serana", "Unknown Artist")
        val enrichedRecent = track("ytm:1", "Serana", "for Revenge")

        val result = HomeTasteRotation.buildFrequentRecents(
            personalTop = listOf(PersonalTopRow("ytm:1", "Serana", "Unknown Artist", 8, 120_000L)),
            recentHistory = listOf(RecentHistoryRow("h1", 100L, 120_000L, true, enrichedRecent)),
            tracksById = mapOf("ytm:1" to staleUnknown),
            fallbackTracks = emptyList(),
            limit = 3
        )

        assertEquals(1, result.size)
        assertEquals("for Revenge", result.first().artist)
    }

    @Test
    fun moveQueueItemByIdActiveTrackCannotMove() {
        val queue = listOf(track("t1"), track("t2"), track("t3"))

        val beforeTarget = QueueReorderHelper.moveQueueItemById(queue, "t1", "t3", activeTrackId = "t1")
        val toEnd = QueueReorderHelper.moveQueueItemById(queue, "t1", null, activeTrackId = "t1")

        assertSame(queue, beforeTarget)
        assertSame(queue, toEnd)
    }

    @Test
    fun moveQueueItemByIdSameMovedAndBeforeIdIsNoOp() {
        val queue = listOf(track("t1"), track("t2"), track("t3"))

        val result = QueueReorderHelper.moveQueueItemById(queue, "t2", "t2", activeTrackId = "t1")

        assertSame(queue, result)
    }

    @Test
    fun moveQueueItemByIdMissingMovedIdIsNoOp() {
        val queue = listOf(track("t1"), track("t2"), track("t3"))

        val result = QueueReorderHelper.moveQueueItemById(queue, "missing", "t3", activeTrackId = "t1")

        assertSame(queue, result)
    }

    @Test
    fun moveQueueItemByIdCannotInsertBeforeActiveTrack() {
        val queue = listOf(track("t0"), track("t1"), track("t2"), track("t3"))

        val result = QueueReorderHelper.moveQueueItemById(queue, "t3", "t0", activeTrackId = "t1")

        assertEquals(listOf("t0", "t1", "t3", "t2"), result.map { it.id })
    }

    @Test
    fun moveQueueItemByIdMovesToEndWhenInsertBeforeIsNull() {
        val queue = listOf(track("t1"), track("t2"), track("t3"), track("t4"))

        val result = QueueReorderHelper.moveQueueItemById(queue, "t2", null, activeTrackId = "t1")

        assertEquals(listOf("t1", "t3", "t4", "t2"), result.map { it.id })
    }

    @Test
    fun moveQueueItemActiveTrackCannotMoveOrBeDisplaced() {
        val queue = listOf(track("t1"), track("t2"), track("t3"))

        val dragActive = QueueReorderHelper.moveQueueItem(queue, fromIndex = 0, toIndex = 2, activeTrackId = "t1")
        assertSame(queue, dragActive)

        val dragOntoActive = QueueReorderHelper.moveQueueItem(queue, fromIndex = 2, toIndex = 0, activeTrackId = "t1")
        assertEquals(listOf("t1", "t3", "t2"), dragOntoActive.map { it.id })
    }

    @Test
    fun moveQueueItemResolvesRawCallerIndicesBeforeDistinctBy() {
        val rawQueue = listOf(track("t1"), track("t1"), track("t2"), track("t3"), track("t4"))

        val movedUp = QueueReorderHelper.moveQueueItem(rawQueue, fromIndex = 4, toIndex = 3, activeTrackId = "t2")
        assertEquals(listOf("t1", "t2", "t4", "t3"), movedUp.map { it.id })

        val movedDown = QueueReorderHelper.moveQueueItem(rawQueue, fromIndex = 3, toIndex = 4, activeTrackId = "t2")
        assertEquals(listOf("t1", "t2", "t4", "t3"), movedDown.map { it.id })
    }

    @Test
    fun moveQueueItemDuplicateSameTrackMoveIsNoOp() {
        val rawQueue = listOf(track("t1"), track("t2"), track("t2"), track("t3"))

        val result = QueueReorderHelper.moveQueueItem(rawQueue, fromIndex = 1, toIndex = 2, activeTrackId = "t1")

        assertSame(rawQueue, result)
    }

    @Test
    fun moveQueueItemAndByIdBlockMovingPlayedTracksPastActiveTrack() {
        val queue = listOf(track("t0"), track("t1"), track("t2"), track("t3"))

        val byIdx = QueueReorderHelper.moveQueueItem(queue, fromIndex = 0, toIndex = 3, activeTrackId = "t1")
        val byId = QueueReorderHelper.moveQueueItemById(queue, "t0", null, activeTrackId = "t1")
        val byIdBefore = QueueReorderHelper.moveQueueItemById(queue, "t0", "t3", activeTrackId = "t1")

        assertSame(queue, byIdx)
        assertSame(queue, byId)
        assertSame(queue, byIdBefore)
    }

    @Test
    fun moveQueueItemDuplicateDirectionUsesDeduplicatedIndices() {
        val rawQueue = listOf(track("t1"), track("t2"), track("t3"), track("t2"), track("t4"))

        val result = QueueReorderHelper.moveQueueItem(rawQueue, fromIndex = 3, toIndex = 2, activeTrackId = null)

        assertEquals(listOf("t1", "t3", "t2", "t4"), result.map { it.id })
    }

    @Test
    fun homeTasteRotationFiltersUnknownPlaceholderAcrossAllHelpers() {
        val seeds = HomeTasteRotation.pickSeedArtists(
            topArtistNames = listOf("<unknown>" to null, "Unknown Artist" to null, "Various Artists" to null, "Tulus" to "https://a"),
            recentTracks = listOf(track("r1", "Song", "<unknown>")),
            favoriteTracks = emptyList(),
            fallbackTracks = emptyList(),
            sessionSeed = 7L
        )
        assertEquals(listOf("Tulus"), seeds.map { it.first })

        val recs = HomeTasteRotation.buildRecommendedItems(
            albums = emptyList(),
            tracks = listOf(track("a1", "Bad", "<unknown>"), track("a2", "Good", "Hindia")),
            excludeTrackIds = emptySet(),
            sessionSeed = 7L
        )
        assertEquals(listOf("tr:a2"), recs.map { it.id })
    }

    @Test
    fun seekGuardDoesNotLeakPreviousTrackTargetAfterTrackSwitch() {
        val resolved = PlaybackPositionGuard.resolveSeekAwarePositionMs(
            rawPosMs = 0L,
            maxKnownDurationMs = 254_000L,
            activeTrackId = "ytm:robbers",
            lastSeekTrackId = "ytm:about_you",
            nowElapsedMs = 10_500L,
            lastSeekWallMs = 10_000L,
            lastSeekTargetMs = 305_000L
        )
        assertEquals(0L, resolved)
        assertFalse(
            PlaybackPositionGuard.isUserSeekGuardActive(
                activeTrackId = "ytm:robbers",
                lastSeekTrackId = "ytm:about_you",
                nowElapsedMs = 10_500L,
                lastSeekWallMs = 10_000L
            )
        )
    }

    @Test
    fun seekGuardHoldsSameTrackTargetUntilWindowExpiresAndClampsToDuration() {
        val held = PlaybackPositionGuard.resolveSeekAwarePositionMs(
            rawPosMs = 20_000L,
            maxKnownDurationMs = 326_000L,
            activeTrackId = "ytm:about_you",
            lastSeekTrackId = "ytm:about_you",
            nowElapsedMs = 10_600L,
            lastSeekWallMs = 10_000L,
            lastSeekTargetMs = 305_000L
        )
        assertEquals(305_000L, held)

        val clamped = PlaybackPositionGuard.resolveSeekAwarePositionMs(
            rawPosMs = 10_000L,
            maxKnownDurationMs = 254_000L,
            activeTrackId = "ytm:about_you",
            lastSeekTrackId = "ytm:about_you",
            nowElapsedMs = 10_400L,
            lastSeekWallMs = 10_000L,
            lastSeekTargetMs = 305_000L
        )
        assertEquals(254_000L, clamped)

        val expired = PlaybackPositionGuard.resolveSeekAwarePositionMs(
            rawPosMs = 1_000L,
            maxKnownDurationMs = 254_000L,
            activeTrackId = "ytm:about_you",
            lastSeekTrackId = "ytm:about_you",
            nowElapsedMs = 11_200L,
            lastSeekWallMs = 10_000L,
            lastSeekTargetMs = 305_000L
        )
        assertEquals(1_000L, expired)

        assertFalse(
            PlaybackPositionGuard.isUserSeekGuardActive(
                activeTrackId = "ytm:about_you",
                lastSeekTrackId = "ytm:about_you",
                nowElapsedMs = 9_900L,
                lastSeekWallMs = 10_000L
            )
        )
    }

    @Test
    fun userPreferencesDefaultsToClassicNavbarAndNullablePlaylistContext() {
        val prefs = com.spofy.app.data.preferences.UserPreferences()
        assertEquals(com.spofy.app.data.preferences.UserPreferences.NAVBAR_STYLE_CLASSIC, prefs.navbarStyle)
        assertEquals(0, com.spofy.app.data.preferences.UserPreferences.NAVBAR_STYLE_CLASSIC)
        assertEquals(1, com.spofy.app.data.preferences.UserPreferences.NAVBAR_STYLE_COMPACT_DOCK)
        assertEquals(null, prefs.lastPlayedPlaylistId)
        assertEquals(null, prefs.lastPlayedAutomixPlaylistId)
    }

    @Test
    fun mixedFabAttachesMixLiveWhenActiveSongIsUnbound() {
        assertEquals(
            com.spofy.app.core.queue.PlaylistPlaybackHelper.MixedFabAction.PLAY_FROM_START,
            com.spofy.app.core.queue.PlaylistPlaybackHelper.resolveMixedFabAction(
                isPlaylistActive = false,
                isMixModeEnabled = true,
                isMixContextActive = false
            )
        )
        assertEquals(
            com.spofy.app.core.queue.PlaylistPlaybackHelper.MixedFabAction.ATTACH_MIX_LIVE,
            com.spofy.app.core.queue.PlaylistPlaybackHelper.resolveMixedFabAction(
                isPlaylistActive = true,
                isMixModeEnabled = true,
                isMixContextActive = false
            )
        )
        assertEquals(
            com.spofy.app.core.queue.PlaylistPlaybackHelper.MixedFabAction.TOGGLE_PLAY_PAUSE,
            com.spofy.app.core.queue.PlaylistPlaybackHelper.resolveMixedFabAction(
                isPlaylistActive = true,
                isMixModeEnabled = true,
                isMixContextActive = true
            )
        )
        assertEquals(
            com.spofy.app.core.queue.PlaylistPlaybackHelper.MixedFabAction.TOGGLE_PLAY_PAUSE,
            com.spofy.app.core.queue.PlaylistPlaybackHelper.resolveMixedFabAction(
                isPlaylistActive = true,
                isMixModeEnabled = false,
                isMixContextActive = false
            )
        )
    }

    @Test
    fun compactDockMotionSlidesHomeAndSearchMonotonicallyBetweenSlots() {
        val fullW = 380f
        val circle = 62f
        val pad = 6f
        val exp = com.spofy.app.core.design.CompactDockMotion.evaluate(1f, fullW, circle, pad)
        val midIcons = com.spofy.app.core.design.CompactDockMotion.evaluate(0.70f, fullW, circle, pad)
        val seated = com.spofy.app.core.design.CompactDockMotion.evaluate(0.44f, fullW, circle, pad)
        val col = com.spofy.app.core.design.CompactDockMotion.evaluate(0f, fullW, circle, pad)

        // Expanded endpoints match 3-tab navbar centers; collapsed endpoints match 62dp side circles.
        assertEquals(pad + (fullW - pad * 2f) / 6f, exp.homeCenterX, 0.01f)
        assertEquals(fullW / 2f, exp.searchCenterX, 0.01f)
        assertEquals(circle / 2f, col.homeCenterX, 0.01f)
        assertEquals(fullW - circle / 2f, col.searchCenterX, 0.01f)

        // Home glides monotonically left and Search glides monotonically right ahead of mini-player drop.
        assertTrue(exp.homeCenterX > midIcons.homeCenterX && midIcons.homeCenterX > seated.homeCenterX)
        assertTrue(exp.searchCenterX < midIcons.searchCenterX && midIcons.searchCenterX < seated.searchCenterX)
        assertEquals(col.homeCenterX, seated.homeCenterX, 0.01f)
        assertEquals(col.searchCenterX, seated.searchCenterX, 0.01f)

        // Koleksi/labels exit early and side circles don't collide with mini-player descent.
        assertEquals(1f, exp.earlyOutAlpha, 0.001f)
        assertEquals(0f, midIcons.earlyOutAlpha, 0.001f)
        assertEquals(0f, exp.miniCollapseT, 0.001f)
        assertTrue(seated.miniCollapseT < 0.25f)
        assertEquals(1f, col.miniCollapseT, 0.001f)
    }
}
