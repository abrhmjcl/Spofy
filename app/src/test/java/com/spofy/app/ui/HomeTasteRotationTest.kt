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

    @Test
    fun canonicalTrackKeyDeduplicatesVideoAndAudioVariantsWhilePreservingLive() {
        val k1 = HomeTasteRotation.canonicalTrackKey("SPY", "Noriyuki Makihara")
        val k2 = HomeTasteRotation.canonicalTrackKey("SPY (Official Music Video)", "Noriyuki Makihara")
        val k3 = HomeTasteRotation.canonicalTrackKey("SPY [Audio]", "Noriyuki Makihara")
        val kLive = HomeTasteRotation.canonicalTrackKey("SPY (Live)", "Noriyuki Makihara")
        assertEquals(k1, k2)
        assertEquals(k1, k3)
        assertTrue(k1 != kLive)

        val tAudio = track("ytm:spy_a", "SPY", "Noriyuki Makihara")
        val tVideo = track("ytm:spy_v", "SPY (Official Video)", "Noriyuki Makihara")
        val tOther = track("ytm:iqro", "iqro'", "Raim Laode")
        val frequent = HomeTasteRotation.buildFrequentRecents(
            personalTop = emptyList(),
            recentHistory = listOf(
                RecentHistoryRow("h1", 500L, 120_000L, true, tVideo),
                RecentHistoryRow("h2", 400L, 120_000L, true, tAudio),
                RecentHistoryRow("h3", 300L, 120_000L, true, tOther)
            ),
            tracksById = mapOf(tAudio.id to tAudio, tVideo.id to tVideo, tOther.id to tOther),
            fallbackTracks = emptyList(),
            limit = 3
        )
        assertEquals(listOf("ytm:spy_v", "ytm:iqro"), frequent.map { it.id })
    }

    @Test
    fun buildPlayNowTracksPrioritizesTasteDeduplicatesAndRotatesOnRefreshSeed() {
        val taste = listOf(
            track("ytm:t1", "Serana", "for Revenge"),
            track("ytm:t1_vid", "Serana (Official Video)", "for Revenge"),
            track("ytm:t2", "Penjaga Hati", "Nadhif Basalamah"),
            track("ytm:t3", "Bad Karaoke", "Unknown Artist"),
            track("ytm:t4", "Lagu Karaoke Version", "Artist X")
        )
        val charts = (1..25).map { i -> track("ytm:c$i", "Chart $i", "Chart Artist $i") }
        val first = HomeTasteRotation.buildPlayNowTracks(taste, emptyList(), charts, sessionSeed = 11L, limit = 10)
        val refreshed = HomeTasteRotation.buildPlayNowTracks(taste, emptyList(), charts, sessionSeed = 999L, limit = 10)
        assertEquals(10, first.size)
        assertTrue(first.none { it.artist.equals("Unknown Artist", ignoreCase = true) })
        assertTrue(first.none { it.title.contains("karaoke", ignoreCase = true) })
        val seranaMatches = first.count { HomeTasteRotation.canonicalTrackKey(it.title, it.artist) == "serana|for revenge" }
        assertEquals(1, seranaMatches)
        assertTrue(first.map { it.id } != refreshed.map { it.id })
    }
}
