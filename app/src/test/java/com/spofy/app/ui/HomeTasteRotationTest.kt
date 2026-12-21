package com.spofy.app.ui

import com.spofy.app.data.db.PersonalTopRow
import com.spofy.app.data.db.RecentHistoryRow
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.remote.AlbumSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTasteRotationTest {

    private fun track(id: String, title: String, artist: String) = TrackEntity(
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
    fun pickSeedArtistsFiltersUnknownAndRotatesDeterministicallyBySeed() {
        val topPairs = listOf(
            "Unknown Artist" to null,
            "for Revenge" to "https://img/fr.jpg",
            "Nadhif Basalamah" to "https://img/nb.jpg",
            "Tulus" to "https://img/t.jpg",
            "Last Child" to "https://img/lc.jpg",
            "Hindia" to "https://img/h.jpg"
        )
        val firstOrder = HomeTasteRotation.pickSeedArtists(topPairs, emptyList(), emptyList(), emptyList(), 101L).map { it.first }
        val sameOrder = HomeTasteRotation.pickSeedArtists(topPairs, emptyList(), emptyList(), emptyList(), 101L).map { it.first }
        assertEquals(firstOrder, sameOrder)
        assertFalse("Unknown Artist" in firstOrder)

        val orders = (1L..10L).map { seed ->
            HomeTasteRotation.pickSeedArtists(topPairs, emptyList(), emptyList(), emptyList(), seed).first().first
        }.toSet()
        assertTrue(orders.size > 1)
    }

    @Test
    fun buildRecommendedItemsInterleavesAlbumsAndTracksWithoutUnknownArtist() {
        val albums = listOf(
            AlbumSummary("a1", "Perayaan Patah Hati", "for Revenge", "https://www.youtube.com/playlist?list=OLAK5uy_abc", null, 8),
            AlbumSummary("a2", "Bad Album", "Unknown Artist", "https://music.youtube.com/browse/MPREb_2", null, 5),
            AlbumSummary("a3", "Rock Hari Ini!", "Spofy", "https://music.youtube.com/playlist?list=RDCLAK5uy_xyz", null, 30)
        )
        val tracks = listOf(
            track("ytm:1", "Serana", "for Revenge"),
            track("ytm:2", "Unknown Song", "Unknown Artist"),
            track("ytm:3", "Penjaga Hati", "Nadhif Basalamah")
        )
        val items = HomeTasteRotation.buildRecommendedItems(albums, tracks, emptySet(), sessionSeed = 42L, limit = 10)
        assertEquals(4, items.size)
        assertTrue(items.none { it.subtitle.equals("Unknown Artist", ignoreCase = true) })
        assertEquals("Album", items.first { it.title == "Perayaan Patah Hati" }.typeLabel)
        assertEquals("Playlist", items.first { it.title == "Rock Hari Ini!" }.typeLabel)
    }

    @Test
    fun buildFrequentRecentsPrefersPersonalTopThenRecentsAndDeduplicates() {
        val t1 = track("ytm:1", "Song 1", "A")
        val t2 = track("ytm:2", "Song 2", "B")
        val t3 = track("ytm:3", "Song 3", "C")
        val top = listOf(
            PersonalTopRow("ytm:2", "Song 2", "B", 12, 100_000L, null)
        )
        val recents = listOf(
            RecentHistoryRow("h1", 300L, 120_000L, true, t1),
            RecentHistoryRow("h2", 200L, 120_000L, true, t2),
            RecentHistoryRow("h3", 100L, 120_000L, true, t3)
        )
        val frequent = HomeTasteRotation.buildFrequentRecents(
            personalTop = top,
            recentHistory = recents,
            tracksById = mapOf(t1.id to t1, t2.id to t2, t3.id to t3),
            fallbackTracks = emptyList(),
            limit = 3
        )
        assertEquals(listOf("ytm:2", "ytm:1", "ytm:3"), frequent.map { it.id })
    }
}
