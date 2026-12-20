package com.spofy.app.core.queue

import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoQueueRecommenderTest {

    private fun track(
        id: String,
        title: String,
        artist: String,
        album: String = ""
    ) = TrackEntity(
        id = id,
        sourceType = SourceType.YT_MUSIC,
        externalId = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = 210_000L,
        codec = "OPUS",
        sampleRateHz = 48_000,
        bitDepth = 16,
        bitrateKbps = 160,
        isLossless = false,
        streamOrUri = "https://music.youtube.com/watch?v=$id",
        artworkUri = null,
        updatedAtMs = 1_000L
    )

    @Test
    fun indonesianSeedFiltersOutEnglishTracks() {
        val seed = track("seed_id", "Untuk Siapa?", "for Revenge")
        assertEquals(QueueLocale.INDONESIAN, AutoQueueRecommender.inferLocale(seed))

        val candidates = listOf(
            track("id1", "Serana", "for Revenge"),
            track("id2", "Ini Abadi", "Perunggu"),
            track("en1", "What If I Call", "Alex Crichton"),
            track("id3", "Saat Kubenci Dunia dan Seisinya", "for Revenge"),
            track("id4", "Teh Hijau", "Tulus"),
            track("en2", "Just the Way You Are", "Bruno Mars")
        )

        val picked = AutoQueueRecommender.rankAndFilterRecommendations(
            seed = seed,
            targetLocale = QueueLocale.INDONESIAN,
            candidates = candidates,
            existingIds = setOf(seed.id),
            existingKeys = setOf(AutoQueueRecommender.normalizedTrackKey(seed)),
            recentlyPlayedIds = emptySet(),
            preferredArtists = emptySet(),
            allowAmbiguous = false,
            limit = 10,
            randomSeed = 42L
        )

        assertEquals(4, picked.size)
        assertTrue(picked.any { it.id == "id1" })
        assertTrue(picked.any { it.id == "id2" })
        assertTrue(picked.any { it.id == "id4" })
        assertFalse(picked.any { it.id == "en1" })
        assertFalse(picked.any { it.id == "en2" })
    }

    @Test
    fun nonIndonesianSeedFiltersOutIndonesianTracks() {
        val seed = track("seed_en", "What If I Call", "Alex Crichton")
        assertEquals(QueueLocale.NON_INDONESIAN, AutoQueueRecommender.inferLocale(seed))

        val candidates = listOf(
            track("id1", "Serana", "for Revenge"),
            track("id2", "Negoro Angin", "Denny Caknan"),
            track("en1", "The Night We Met", "Lord Huron"),
            track("en2", "In the Name of Love", "Martin Garrix, Bebe Rexha"),
            track("kr1", "봄날 (Spring Day)", "BTS")
        )

        val picked = AutoQueueRecommender.rankAndFilterRecommendations(
            seed = seed,
            targetLocale = QueueLocale.NON_INDONESIAN,
            candidates = candidates,
            existingIds = setOf(seed.id),
            existingKeys = setOf(AutoQueueRecommender.normalizedTrackKey(seed)),
            recentlyPlayedIds = emptySet(),
            preferredArtists = emptySet(),
            allowAmbiguous = false,
            limit = 10,
            randomSeed = 7L
        )

        assertEquals(2, picked.size)
        assertTrue(picked.any { it.id == "en1" })
        assertTrue(picked.any { it.id == "en2" })
        assertFalse(picked.any { it.id == "kr1" })
        assertFalse(picked.any { it.id == "id1" })
        assertFalse(picked.any { it.id == "id2" })
    }

    @Test
    fun preserveInputOrderKeepsRadioRanking() {
        val seed = track("seed_en", "All I Want for Christmas Is You", "Mariah Carey")
        val candidates = listOf(
            track("r1", "Rockin' Around The Christmas Tree", "Brenda Lee"),
            track("r2", "This Christmas", "Chris Brown"),
            track("r3", "Last Christmas", "Wham!")
        )
        val picked = AutoQueueRecommender.rankAndFilterRecommendations(
            seed = seed,
            targetLocale = QueueLocale.NON_INDONESIAN,
            candidates = candidates,
            existingIds = emptySet(),
            existingKeys = emptySet(),
            recentlyPlayedIds = emptySet(),
            preferredArtists = emptySet(),
            allowAmbiguous = true,
            preserveInputOrder = true,
            limit = 10
        )
        assertEquals(listOf("r1", "r2", "r3"), picked.map { it.id })
    }

    @Test
    fun artistHintsDoNotFalseMatchForeignSubstrings() {
        assertEquals(
            QueueLocale.NON_INDONESIAN,
            AutoQueueRecommender.inferLocaleOrNull(track("1", "Perfect", "Ed Sheeran"))
        )
        assertEquals(
            QueueLocale.NON_INDONESIAN,
            AutoQueueRecommender.inferLocaleOrNull(track("2", "Pink + White", "Frank Ocean"))
        )
        assertEquals(
            QueueLocale.NON_INDONESIAN,
            AutoQueueRecommender.inferLocaleOrNull(track("3", "Sailor Song", "Gigi Perez"))
        )
        assertEquals(
            QueueLocale.NON_INDONESIAN,
            AutoQueueRecommender.inferLocaleOrNull(track("4", "Stick Season", "Noah Kahan"))
        )
        assertEquals(
            QueueLocale.NON_INDONESIAN,
            AutoQueueRecommender.inferLocaleOrNull(track("5", "Seven", "Jungkook"))
        )
        assertEquals(
            QueueLocale.INDONESIAN,
            AutoQueueRecommender.inferLocaleOrNull(track("6", "Separuh Aku", "NOAH"))
        )
        assertEquals(
            QueueLocale.INDONESIAN,
            AutoQueueRecommender.inferLocaleOrNull(track("7", "Dekat di Hati", "RAN"))
        )
    }

    @Test
    fun allowAmbiguousControlsShortTitlesWhileRejectingOppositeLocale() {
        val seed = track("seed_en", "Just the Way You Are", "Bruno Mars")
        val ambiguous = track("amb", "Sunsetz", "Unknown Indie")
        val idTrack = track("id1", "Kenangan Terindah", "Samsons")

        assertNull(AutoQueueRecommender.inferLocaleOrNull(ambiguous))

        val strict = AutoQueueRecommender.rankAndFilterRecommendations(
            seed = seed,
            targetLocale = QueueLocale.NON_INDONESIAN,
            candidates = listOf(ambiguous, idTrack),
            existingIds = emptySet(),
            existingKeys = emptySet(),
            recentlyPlayedIds = emptySet(),
            preferredArtists = emptySet(),
            allowAmbiguous = false,
            limit = 10,
            randomSeed = 1L
        )
        assertTrue(strict.isEmpty())

        val radio = AutoQueueRecommender.rankAndFilterRecommendations(
            seed = seed,
            targetLocale = QueueLocale.NON_INDONESIAN,
            candidates = listOf(ambiguous, idTrack),
            existingIds = emptySet(),
            existingKeys = emptySet(),
            recentlyPlayedIds = emptySet(),
            preferredArtists = emptySet(),
            allowAmbiguous = true,
            limit = 10,
            randomSeed = 1L
        )
        assertEquals(listOf("amb"), radio.map { it.id })
    }

    @Test
    fun deduplicatesKeysExcludesRecentAndCapsPerArtist() {
        val seed = track("seed", "Untuk Siapa?", "for Revenge")
        val candidates = listOf(
            track("a1", "Serana", "for Revenge"),
            track("a2", "Serana (Official Lyric Video)", "for Revenge"),
            track("a3", "Jakarta Hari Ini", "for Revenge"),
            track("a4", "Derana", "for Revenge"),
            track("recent", "Ini Abadi", "Perunggu"),
            track("ok", "Monokrom", "Tulus")
        )

        val picked = AutoQueueRecommender.rankAndFilterRecommendations(
            seed = seed,
            targetLocale = QueueLocale.INDONESIAN,
            candidates = candidates,
            existingIds = emptySet(),
            existingKeys = emptySet(),
            recentlyPlayedIds = setOf("recent"),
            preferredArtists = emptySet(),
            allowAmbiguous = true,
            limit = 10,
            randomSeed = 99L
        )

        val ids = picked.map { it.id }
        assertFalse("recent" in ids)
        assertFalse("a1" in ids && "a2" in ids)
        val forRevengeCount = picked.count { AutoQueueRecommender.primaryArtist(it.artist).equals("for Revenge", ignoreCase = true) }
        assertTrue("Expected <= 2 tracks from same artist, got $forRevengeCount", forRevengeCount <= 2)
        assertTrue("ok" in ids)
    }

    @Test
    fun lyricsRefineAmbiguousTrackLocale() {
        val amb = track("e1", "EGO", "Mystery Artist")
        assertNull(AutoQueueRecommender.inferLocaleOrNull(amb))
        assertEquals(
            QueueLocale.INDONESIAN,
            AutoQueueRecommender.inferLocaleOrNull(amb, "karena kamu selalu pergi meninggalkan luka di hati aku")
        )
        assertEquals(
            QueueLocale.NON_INDONESIAN,
            AutoQueueRecommender.inferLocaleOrNull(amb, "when you leave me alone in the night without your love")
        )
    }
}
