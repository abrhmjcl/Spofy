package com.spofy.app.ui

import com.spofy.app.data.db.OfflineAssetEntity
import com.spofy.app.data.db.OfflineAssetRow
import com.spofy.app.data.db.OfflineStatus
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.preferences.SavedAlbum
import com.spofy.app.data.remote.AlbumSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryCollectionLogicTest {

    private fun track(
        id: String,
        title: String,
        artist: String,
        album: String
    ) = TrackEntity(
        id = id,
        sourceType = SourceType.YT_MUSIC,
        externalId = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = 180_000L,
        codec = "OPUS",
        sampleRateHz = 48_000,
        bitDepth = 16,
        bitrateKbps = 128,
        isLossless = false,
        streamOrUri = "https://music.youtube.com/watch?v=$id",
        streamExpiresAtMs = null,
        artworkUri = null,
        bpmTenths = null,
        camelotKey = null,
        updatedAtMs = 1_000L
    )

    private fun offlineRow(
        id: String,
        title: String,
        artist: String,
        album: String
    ) = OfflineAssetRow(
        asset = OfflineAssetEntity(
            trackId = id,
            localCachePath = "/tmp/$id.m4a",
            fileSizeBytes = 1024L,
            probeOk = true,
            isPinned = false,
            status = OfflineStatus.CACHED_VERIFIED,
            lastAccessedMs = 100L
        ),
        title = title,
        artist = artist,
        album = album,
        durationMs = 180_000L,
        codec = "M4A",
        bitrateKbps = 128,
        artworkUri = null
    )

    private fun album(
        id: String = "MPREb_123",
        title: String = "Being Funny in a Foreign Language",
        artist: String = "The 1975",
        url: String = "https://music.youtube.com/browse/MPREb_123",
        year: Int = 2022,
        trackCount: Long = 11L,
        category: String = "ALBUM",
        artworkUri: String? = "https://lh3.googleusercontent.com/art"
    ) = AlbumSummary(
        id = id,
        title = title,
        artist = artist,
        url = url,
        artworkUri = artworkUri,
        trackCount = trackCount,
        category = category,
        year = year
    )

    @Test
    fun `toggleSavedAlbum adds to front and removes idempotently on second toggle`() {
        val existing = SavedAlbum(
            id = "MPREb_old",
            title = "Older Album",
            artist = "Artist A",
            url = "https://music.youtube.com/browse/MPREb_old",
            savedAtMs = 100L
        )
        val target = album()

        val (afterAdd, wasAdded) = LibraryCollectionLogic.toggleSavedAlbum(listOf(existing), target, nowMs = 500L)
        assertTrue(wasAdded)
        assertEquals(2, afterAdd.size)
        assertEquals(target.title, afterAdd.first().title)
        assertEquals(500L, afterAdd.first().savedAtMs)
        assertTrue(LibraryCollectionLogic.isAlbumSaved(afterAdd, target))

        val (afterRemove, wasAddedAgain) = LibraryCollectionLogic.toggleSavedAlbum(afterAdd, target, nowMs = 600L)
        assertFalse(wasAddedAgain)
        assertEquals(1, afterRemove.size)
        assertEquals("Older Album", afterRemove.single().title)
        assertFalse(LibraryCollectionLogic.isAlbumSaved(afterRemove, target))
    }

    @Test
    fun `canonicalAlbumKey and isAlbumSaved unify youtube hosts and artist browse vs search playlist URLs`() {
        val keyMusic = LibraryCollectionLogic.canonicalAlbumKey(
            id = "a",
            url = "https://music.youtube.com/playlist?list=OLAK5uy_abc123&feature=share",
            title = "Midnights",
            artist = "Taylor Swift"
        )
        val keyWww = LibraryCollectionLogic.canonicalAlbumKey(
            id = "b",
            url = "https://www.youtube.com/playlist?list=OLAK5uy_ABC123#top",
            title = "Midnights",
            artist = "Taylor Swift"
        )
        assertEquals(keyMusic, keyWww)

        val savedFromArtist = SavedAlbum(
            id = "MPREb_midnights",
            title = "Midnights",
            artist = "Taylor Swift",
            url = "https://music.youtube.com/browse/MPREb_midnights",
            savedAtMs = 1_000L
        )
        val searchResultSameAlbum = AlbumSummary(
            id = "https://www.youtube.com/playlist?list=OLAK5uy_xyz",
            title = "midnights",
            artist = "Taylor Swift feat. Lana Del Rey",
            url = "https://www.youtube.com/playlist?list=OLAK5uy_xyz",
            artworkUri = null,
            trackCount = 13L
        )
        assertTrue(LibraryCollectionLogic.isAlbumSaved(listOf(savedFromArtist), searchResultSameAlbum))

        val genericTitleAlbum = AlbumSummary(
            id = "MPREb_other_single",
            title = "Single",
            artist = "Various Artists",
            url = "https://music.youtube.com/browse/MPREb_other_single",
            artworkUri = null,
            trackCount = 1L
        )
        val savedGeneric = SavedAlbum(
            id = "MPREb_first_single",
            title = "Single",
            artist = "Various Artists",
            url = "https://music.youtube.com/browse/MPREb_first_single",
            savedAtMs = 1_000L
        )
        assertFalse(LibraryCollectionLogic.isAlbumSaved(listOf(savedGeneric), genericTitleAlbum))
    }

    @Test
    fun `normalizeSavedAlbums drops blank entries trims clamps deduplicates and caps at maxCount`() {
        val raw = buildList {
            add(SavedAlbum(id = "", title = "No Id Or Url", artist = "A", url = ""))
            add(SavedAlbum(id = "ok1", title = "   ", artist = "A", url = "https://music.youtube.com/browse/ok1"))
            add(
                SavedAlbum(
                    id = "dup1",
                    title = "  Echoes  ",
                    artist = "  Pink Floyd  ",
                    url = "https://music.youtube.com/browse/MPREb_dup1",
                    year = 9999,
                    trackCount = -5L,
                    savedAtMs = 200L
                )
            )
            add(
                SavedAlbum(
                    id = "dup2",
                    title = "Echoes",
                    artist = "Pink Floyd",
                    url = "https://www.youtube.com/browse/MPREb_dup1",
                    savedAtMs = 100L
                )
            )
            for (i in 1..205) {
                add(
                    SavedAlbum(
                        id = "alb_$i",
                        title = "Album $i",
                        artist = "Artist $i",
                        url = "https://music.youtube.com/browse/MPREb_$i",
                        savedAtMs = i.toLong()
                    )
                )
            }
        }
        val normalized = LibraryCollectionLogic.normalizeSavedAlbums(raw, maxCount = 200)
        assertEquals(200, normalized.size)
        assertEquals("Echoes", normalized.first().title)
        assertEquals("Pink Floyd", normalized.first().artist)
        assertEquals(0L, normalized.first().trackCount)
        assertTrue(normalized.none { it.title.isBlank() || (it.id.isBlank() && it.url.isBlank()) })
        assertEquals(1, normalized.count { it.title == "Echoes" })
    }

    @Test
    fun `toAlbumSummary preserves metadata fields`() {
        val saved = SavedAlbum(
            id = "MPREb_42",
            title = "Galaksi",
            artist = "Nadin Amizah",
            url = "https://music.youtube.com/browse/MPREb_42",
            artworkUri = "https://lh3.googleusercontent.com/galaksi",
            trackCount = 9L,
            category = "ALBUM",
            year = 2024,
            savedAtMs = 999L
        )
        val summary = LibraryCollectionLogic.toAlbumSummary(saved)
        assertEquals(saved.id, summary.id)
        assertEquals(saved.title, summary.title)
        assertEquals(saved.artist, summary.artist)
        assertEquals(saved.url, summary.url)
        assertEquals(saved.artworkUri, summary.artworkUri)
        assertEquals(saved.trackCount, summary.trackCount)
        assertEquals(saved.category, summary.category)
        assertEquals(saved.year, summary.year)
    }

    @Test
    fun `filterAndSortSavedAlbums filters by title or artist and respects sortAlpha vs savedAtMs`() {
        val albums = listOf(
            SavedAlbum("1", "Zebra", "Hindia", "https://music.youtube.com/browse/1", savedAtMs = 100L),
            SavedAlbum("2", "Alpha", "Tulus", "https://music.youtube.com/browse/2", savedAtMs = 300L),
            SavedAlbum("3", "Menari", "Hindia", "https://music.youtube.com/browse/3", savedAtMs = 200L)
        )
        val recentAll = LibraryCollectionLogic.filterAndSortSavedAlbums(albums, query = "", sortAlpha = false)
        assertEquals(listOf("2", "3", "1"), recentAll.map { it.id })

        val alphaHindia = LibraryCollectionLogic.filterAndSortSavedAlbums(albums, query = "hindia", sortAlpha = true)
        assertEquals(listOf("3", "1"), alphaHindia.map { it.id })

        val recentTitle = LibraryCollectionLogic.filterAndSortSavedAlbums(albums, query = "zeb", sortAlpha = false)
        assertEquals(listOf("1"), recentTitle.map { it.id })
    }

    @Test
    fun `filterAndSortOfflineRows and LocalTracks filter across title artist album and guard drag reorder`() {
        val offline = listOf(
            offlineRow("2", "Evaluasi", "Hindia", "Menari dengan Bayangan"),
            offlineRow("1", "About You", "The 1975", "Being Funny"),
            offlineRow("3", "Cincin", "Hindia", "Lagipula Hidup Akan Berakhir")
        )
        assertEquals(listOf("2", "1", "3"), LibraryCollectionLogic.filterAndSortOfflineRows(offline, "", false).map { it.asset.trackId })
        assertEquals(listOf("1", "3", "2"), LibraryCollectionLogic.filterAndSortOfflineRows(offline, "", true).map { it.asset.trackId })
        assertEquals(listOf("1"), LibraryCollectionLogic.filterAndSortOfflineRows(offline, "funny", false).map { it.asset.trackId })

        val locals = listOf(
            track("b", "Zzz", "Beta", "Sun Album"),
            track("a", "Aaa", "Alpha", "Moon Album")
        )
        assertEquals(listOf("b", "a"), LibraryCollectionLogic.filterAndSortLocalTracks(locals, "", false).map { it.id })
        assertEquals(listOf("a", "b"), LibraryCollectionLogic.filterAndSortLocalTracks(locals, "", true).map { it.id })
        assertEquals(listOf("b"), LibraryCollectionLogic.filterAndSortLocalTracks(locals, "sun", false).map { it.id })

        assertTrue(LibraryCollectionLogic.canDragReorderOffline("", sortAlpha = false))
        assertTrue(LibraryCollectionLogic.canDragReorderOffline("   ", sortAlpha = false))
        assertFalse(LibraryCollectionLogic.canDragReorderOffline("hindia", sortAlpha = false))
        assertFalse(LibraryCollectionLogic.canDragReorderOffline("", sortAlpha = true))
    }

    @Test
    fun `buildLikedAlbumTarget validates metadata and findMatchingSavedAlbum ignores case`() {
        assertNull(LibraryCollectionLogic.buildLikedAlbumTarget(track("1", "T", "Unknown Artist", "Real Album")))
        assertNull(LibraryCollectionLogic.buildLikedAlbumTarget(track("2", "T", "Hindia", "Single")))
        assertNull(LibraryCollectionLogic.buildLikedAlbumTarget(track("3", "T", "Hindia", "&")))
        assertNull(LibraryCollectionLogic.buildLikedAlbumTarget(track("4", "T", "Hindia", "   ")))

        val target = LibraryCollectionLogic.buildLikedAlbumTarget(
            track("5", "About You", "The 1975 feat. Carly Holt", " Being Funny ")
        )
        assertNotNull(target)
        assertEquals("Being Funny", target!!.first)
        assertEquals("The 1975", target.second)

        val saved = listOf(
            SavedAlbum("MPREb_1", "Being Funny", "The 1975", "https://music.youtube.com/browse/MPREb_1", savedAtMs = 50L)
        )
        val matched = LibraryCollectionLogic.findMatchingSavedAlbum(saved, "being funny", "the 1975")
        assertNotNull(matched)
        assertEquals("MPREb_1", matched!!.id)
        assertNull(LibraryCollectionLogic.findMatchingSavedAlbum(saved, "Other Album", "The 1975"))
    }

    @Test
    fun `sanitizeAlbumArtist and resolveAlbumArtistForSave strip YouTube release metadata strings`() {
        assertEquals("", LibraryCollectionLogic.sanitizeAlbumArtist("2022"))
        assertEquals("", LibraryCollectionLogic.sanitizeAlbumArtist("Album • 2022"))
        assertEquals("", LibraryCollectionLogic.sanitizeAlbumArtist("Single • 2024"))
        assertEquals("", LibraryCollectionLogic.sanitizeAlbumArtist("Kompilasi • 2023"))
        assertEquals("", LibraryCollectionLogic.sanitizeAlbumArtist("Playlist • YouTube Music"))
        assertEquals("Taylor Swift", LibraryCollectionLogic.sanitizeAlbumArtist("Taylor Swift"))

        val artistPageAlbum = album(artist = "Album • 2022", year = 2022)
        assertEquals(
            "Taylor Swift",
            LibraryCollectionLogic.resolveAlbumArtistForSave(artistPageAlbum, parentArtistName = "Taylor Swift")
        )
        assertEquals(
            "The 1975",
            LibraryCollectionLogic.resolveAlbumArtistForSave(
                artistPageAlbum,
                parentArtistName = null,
                tracks = listOf(track("1", "About You", "The 1975", "Being Funny"))
            )
        )
        assertEquals(
            "Album • 2022",
            LibraryCollectionLogic.formatSavedAlbumSubtitle(
                SavedAlbum("id1", "Midnights", "2022", "https://music.youtube.com/browse/id1", year = 2022)
            )
        )
        assertEquals(
            "Album • Taylor Swift • 2022",
            LibraryCollectionLogic.formatSavedAlbumSubtitle(
                SavedAlbum("id1", "Midnights", "Taylor Swift", "https://music.youtube.com/browse/id1", year = 2022)
            )
        )
    }

    @Test
    fun `pickBestAlbumMatch rejects unrelated search results and prefers exact title plus artist`() {
        val unrelated = album(id = "u1", title = "Completely Different", artist = "Random Band")
        val wrongArtistSameTitle = album(id = "w1", title = "Echoes", artist = "Other Singer")
        val exactMatch = album(id = "e1", title = "Echoes", artist = "Pink Floyd feat. Guest")

        assertNull(LibraryCollectionLogic.pickBestAlbumMatch(listOf(unrelated), "Echoes", "Pink Floyd"))
        assertEquals(
            "e1",
            LibraryCollectionLogic.pickBestAlbumMatch(
                listOf(unrelated, wrongArtistSameTitle, exactMatch),
                "Echoes",
                "Pink Floyd"
            )?.id
        )
        assertEquals(
            "e1",
            LibraryCollectionLogic.pickBestAlbumMatch(
                listOf(wrongArtistSameTitle, exactMatch),
                "echoes",
                "pink floyd"
            )?.id
        )
    }
}
