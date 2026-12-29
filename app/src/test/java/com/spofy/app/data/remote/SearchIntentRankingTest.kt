package com.spofy.app.data.remote

import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.TrackEntity
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchIntentRankingTest {

    private val client = YouTubeMusicClient(OkHttpClient())

    private fun sampleTrack(id: String, title: String, artist: String) = TrackEntity(
        id = "ytm:$id",
        sourceType = SourceType.YT_MUSIC,
        externalId = id,
        title = title,
        artist = artist,
        album = "",
        durationMs = 200_000L,
        codec = "OPUS",
        sampleRateHz = 48_000,
        bitDepth = 16,
        bitrateKbps = 160,
        isLossless = false,
        streamOrUri = "https://music.youtube.com/watch?v=$id",
        artworkUri = null,
        updatedAtMs = 0L
    )

    @Test
    fun artistQueryPrioritizesMatchingArtistAndFiltersNoise() {
        val bundle = SearchBundle(
            tracks = listOf(
                sampleTrack("1", "Random Cover", "Someone Else"),
                sampleTrack("2", "Serana", "for Revenge"),
                sampleTrack("3", "Untuk Siapa?", "for Revenge")
            ),
            artists = listOf(
                ArtistSummary("u1", "Jack Kraton", "https://example.com/1", null, 500),
                ArtistSummary("u2", "for Revenge", "https://example.com/2", null, 2_000_000)
            )
        )

        val ranked = client.rankSearchBundle("for revenge", bundle, SearchFilterMode.SONGS)

        assertTrue(client.isArtistIntentQuery("for revenge", ranked.artists, ranked.tracks))
        assertEquals(listOf("for Revenge"), ranked.artists.map { it.name })
        assertEquals("for Revenge", ranked.tracks.first().artist)
    }

    @Test
    fun songTitleQueryPrioritizesMatchingTrackOverIncidentalArtist() {
        val bundle = SearchBundle(
            tracks = listOf(
                sampleTrack("1", "Lunch", "Billie Eilish"),
                sampleTrack("2", "BIRDS OF A FEATHER", "Billie Eilish")
            ),
            artists = listOf(
                ArtistSummary("u1", "Billie Eilish", "https://example.com/1", null, 50_000_000),
                ArtistSummary("u2", "Birds Club", "https://example.com/2", null, 1_000)
            )
        )

        val ranked = client.rankSearchBundle("birds of a feather", bundle, SearchFilterMode.SONGS)

        assertFalse(client.isArtistIntentQuery("birds of a feather", ranked.artists, ranked.tracks))
        assertEquals("BIRDS OF A FEATHER", ranked.tracks.first().title)
        assertTrue(ranked.artists.isEmpty())
    }

    @Test
    fun filtersOutUserProfileChannelsAndAcceptsRealArtists() {
        assertFalse(client.isLikelyArtistChannel("MUSIC_PAGE_TYPE_USER_CHANNEL", "UC123", "Profile • @vareshhh"))
        assertFalse(client.isLikelyArtistChannel("", "UC123", "Profile • @Jorgy-12"))
        assertFalse(client.isLikelyArtistChannel("", "UC123", "Profil • @kejujuuu"))
        assertFalse(client.isLikelyArtistChannel("", "UC123", "1.2K subscribers"))
        assertTrue(client.isLikelyArtistChannel("MUSIC_PAGE_TYPE_ARTIST", "UC123", "Artist • 1.2M monthly audience"))
        assertTrue(client.isLikelyArtistChannel("", "UC123", "Artist • 200K subscribers"))
        assertTrue(client.isLikelyArtistChannel("", "UC123", "Artis • 50 rb pendengar"))
    }

    @Test
    fun extractsBrowseIdsFromAlbumAndPlaylistUrls() {
        assertEquals(
            "MPREb_abc123",
            client.extractInnerTubeBrowseIdFromUrl("https://music.youtube.com/browse/MPREb_abc123")
        )
        assertEquals(
            "VLRDCLAK5uy_test",
            client.extractInnerTubeBrowseIdFromUrl("https://music.youtube.com/playlist?list=RDCLAK5uy_test")
        )
        assertEquals(
            "VLPL999",
            client.extractInnerTubeBrowseIdFromUrl("https://www.youtube.com/playlist?list=VLPL999")
        )
        assertEquals(null, client.extractInnerTubeBrowseIdFromUrl("https://music.youtube.com/watch?v=abc"))
    }

    @Test
    fun myMemoryTranslationUrlPassesSecurityGuard() {
        assertTrue(
            com.spofy.app.core.security.SecurityGuard.isSafeRemoteHttpsUrl(
                "https://api.mymemory.translated.net/get?q=hello+world&langpair=Autodetect%7Cid"
            )
        )
    }

    @Test
    fun ageRestrictedErrorDoesNotTriggerGlobalRateLimitAndFindsOfficialAudio() {
        val ageErr = org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException(
            "This video may be inappropriate for some users."
        )
        assertTrue(client.isSingleVideoUnavailableOrAgeRestricted(ageErr))
        assertFalse(client.isRateLimitOrLoginError(ageErr))

        val botErr = org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException(
            "Sign in to confirm you're not a bot"
        )
        assertFalse(client.isSingleVideoUnavailableOrAgeRestricted(botErr))
        assertTrue(client.isRateLimitOrLoginError(botErr))

        val candidates = listOf(
            sampleTrack("Iyy3YOpxL2k", "Robbers (Official Video)", "The1975VEVO").copy(durationMs = 271_000L),
            sampleTrack("U5gw9LrNA_I", "Robbers", "Nazish").copy(durationMs = 312_000L),
            sampleTrack("live9999999", "Robbers (Live at MSG)", "The 1975").copy(durationMs = 260_000L),
            sampleTrack("X9c8momlvA8", "Robbers", "The 1975").copy(durationMs = 255_000L)
        )
        val picked = client.pickAlternateAudioCandidates(
            originalVideoId = "Iyy3YOpxL2k",
            targetTitle = "Robbers",
            targetArtist = "The 1975",
            targetDurationMs = 271_000L,
            candidates = candidates
        )
        assertEquals(listOf("X9c8momlvA8"), picked.map { it.externalId })

        val ageJson = """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm your age"}}"""
        val botJson = """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you're not a bot"}}"""
        assertFalse(NewPipeDownloaderImpl.shouldThrowRateLimitForBody(ageJson))
        assertTrue(NewPipeDownloaderImpl.shouldThrowRateLimitForBody(botJson))
    }

    @Test
    fun songSearchPrioritizesOfficialAudioOverMusicVideo() {
        val bundle = SearchBundle(
            tracks = listOf(
                sampleTrack("omv12345678", "Robbers", "The 1975"),
                sampleTrack("atv87654321", "Robbers", "The 1975")
            )
        )
        val ranked = client.rankSearchBundle(
            query = "Robbers The 1975",
            bundle = bundle,
            filter = SearchFilterMode.SONGS,
            musicVideoTypes = mapOf(
                "omv12345678" to "MUSIC_VIDEO_TYPE_OMV",
                "atv87654321" to "MUSIC_VIDEO_TYPE_ATV"
            )
        )
        assertEquals(listOf("atv87654321", "omv12345678"), ranked.tracks.map { it.externalId })
    }

    @Test
    fun cleanArtistEmptyDoesNotMatchAnyTargetArtist() {
        val candidates = listOf(
            sampleTrack("bad12345678", "Style", "VEVO"),
            sampleTrack("bad87654321", "Style", " - Topic"),
            sampleTrack("good1234567", "Style", "Taylor Swift")
        )
        val picked = client.pickAlternateAudioCandidates(
            originalVideoId = "orig1234567",
            targetTitle = "Style",
            targetArtist = "Taylor Swift",
            targetDurationMs = 200_000L,
            candidates = candidates
        )
        assertEquals(listOf("good1234567"), picked.map { it.externalId })
    }

    @Test
    fun altVersionRejectWordsUsesWordBoundaries() {
        val candidates = listOf(
            sampleTrack("okAlive1234", "Alive (Official Audio)", "Sia"),
            sampleTrack("okDiscover1", "Discover (Official Audio)", "Sia"),
            sampleTrack("badLive1234", "Alive (Live)", "Sia"),
            sampleTrack("badCover123", "Discover Cover", "Sia")
        )
        val pickedAlive = client.pickAlternateAudioCandidates(
            originalVideoId = "origAlive12",
            targetTitle = "Alive",
            targetArtist = "Sia",
            targetDurationMs = 200_000L,
            candidates = candidates
        )
        assertEquals(listOf("okAlive1234"), pickedAlive.map { it.externalId })

        val pickedDiscover = client.pickAlternateAudioCandidates(
            originalVideoId = "origDisc123",
            targetTitle = "Discover",
            targetArtist = "Sia",
            targetDurationMs = 200_000L,
            candidates = candidates
        )
        assertEquals(listOf("okDiscover1"), pickedDiscover.map { it.externalId })
    }
}
