package com.spofy.app.ui

import com.spofy.app.core.queue.AutoQueueRecommender
import com.spofy.app.data.db.OfflineAssetRow
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.data.preferences.SavedAlbum
import com.spofy.app.data.remote.AlbumSummary
import java.util.Locale

internal object LibraryCollectionLogic {

    private val LIST_PARAM_REGEX = Regex("""[?&]list=([^&#]+)""", RegexOption.IGNORE_CASE)
    private val BROWSE_PATH_REGEX = Regex("""/browse/([^/?#]+)""", RegexOption.IGNORE_CASE)
    private val RELEASE_PREFIX_REGEX = Regex("""^(Album|Single|EP|Kompilasi|Compilation|Playlist)\s*[•·]\s*""", RegexOption.IGNORE_CASE)
    private val YT_SUFFIX_REGEX = Regex("""\s*[•·]\s*YouTube\s+Music""", RegexOption.IGNORE_CASE)
    private val YEAR_ONLY_REGEX = Regex("""^\d{4}$""")
    private val TRAILING_YEAR_REGEX = Regex("""\s*[•·]\s*\d{4}$""")
    private val GENERIC_ALBUM_TITLES = setOf("album", "single", "ep", "playlist", "&")
    private val GENERIC_ARTIST_NAMES = setOf("various artists", "unknown artist")

    fun canonicalAlbumKey(id: String, url: String, title: String, artist: String): String {
        val cleanUrl = url.trim()
        val listParam = LIST_PARAM_REGEX.find(cleanUrl)?.groupValues?.getOrNull(1)?.trim()
        if (!listParam.isNullOrBlank()) {
            return "list:${listParam.lowercase(Locale.ROOT)}"
        }
        val browseSeg = BROWSE_PATH_REGEX.find(cleanUrl)?.groupValues?.getOrNull(1)?.trim()
        if (!browseSeg.isNullOrBlank()) {
            return "browse:${browseSeg.lowercase(Locale.ROOT)}"
        }
        if (cleanUrl.isNotBlank()) {
            return "url:${cleanUrl.lowercase(Locale.ROOT)}"
        }
        val cleanId = id.trim()
        if (cleanId.isNotBlank()) {
            return "id:${cleanId.lowercase(Locale.ROOT)}"
        }
        return "meta:${title.trim().lowercase(Locale.ROOT)}|${normalizePrimaryArtist(artist).lowercase(Locale.ROOT)}"
    }

    private fun normalizePrimaryArtist(rawArtist: String): String =
        AutoQueueRecommender.primaryArtist(rawArtist).trim()

    private fun normalizedMetaKey(title: String, artist: String): String? {
        val t = title.trim().lowercase(Locale.ROOT)
        val a = normalizePrimaryArtist(sanitizeAlbumArtist(artist)).lowercase(Locale.ROOT)
        if (t.isBlank() || t in GENERIC_ALBUM_TITLES) return null
        if (a.isBlank() || a in GENERIC_ARTIST_NAMES) return null
        return "$t|$a"
    }

    private fun sameAlbumIdentity(
        idA: String,
        urlA: String,
        titleA: String,
        artistA: String,
        idB: String,
        urlB: String,
        titleB: String,
        artistB: String
    ): Boolean {
        if (canonicalAlbumKey(idA, urlA, titleA, artistA) == canonicalAlbumKey(idB, urlB, titleB, artistB)) {
            return true
        }
        val metaA = normalizedMetaKey(titleA, artistA) ?: return false
        val metaB = normalizedMetaKey(titleB, artistB) ?: return false
        return metaA == metaB
    }

    fun normalizeSavedAlbums(albums: List<SavedAlbum>, maxCount: Int = 200): List<SavedAlbum> {
        val limit = maxCount.coerceAtLeast(1)
        val out = ArrayList<SavedAlbum>(minOf(albums.size, limit))
        val seenCanonical = HashSet<String>()
        val seenMeta = HashSet<String>()
        for (raw in albums) {
            val cleanTitle = raw.title.trim().take(200)
            val cleanId = raw.id.trim().take(300)
            val cleanUrl = raw.url.trim().take(1024)
            if (cleanTitle.isBlank() || (cleanId.isBlank() && cleanUrl.isBlank())) continue
            val cleanArtist = raw.artist.trim().take(200)
            val canonical = canonicalAlbumKey(cleanId, cleanUrl, cleanTitle, cleanArtist)
            val meta = normalizedMetaKey(cleanTitle, cleanArtist)
            if (canonical in seenCanonical || (meta != null && meta in seenMeta)) continue
            seenCanonical.add(canonical)
            if (meta != null) seenMeta.add(meta)
            out.add(
                raw.copy(
                    id = cleanId.ifBlank { cleanUrl },
                    title = cleanTitle,
                    artist = cleanArtist,
                    url = cleanUrl,
                    artworkUri = raw.artworkUri?.trim()?.takeIf { it.isNotBlank() && it.length <= 1024 },
                    trackCount = raw.trackCount.coerceAtLeast(0L),
                    category = raw.category.trim().ifBlank { "ALBUM" }.take(32),
                    year = if (raw.year in 1900..2100) raw.year else 0,
                    savedAtMs = raw.savedAtMs.coerceAtLeast(0L)
                )
            )
            if (out.size >= limit) break
        }
        return out
    }

    fun isAlbumSaved(savedAlbums: List<SavedAlbum>, album: AlbumSummary?): Boolean {
        if (album == null) return false
        return savedAlbums.any {
            sameAlbumIdentity(
                it.id, it.url, it.title, it.artist,
                album.id, album.url, album.title, album.artist
            )
        }
    }

    fun toggleSavedAlbum(
        savedAlbums: List<SavedAlbum>,
        album: AlbumSummary,
        nowMs: Long
    ): Pair<List<SavedAlbum>, Boolean> {
        val candidate = normalizeSavedAlbums(
            listOf(
                SavedAlbum(
                    id = album.id,
                    title = album.title,
                    artist = album.artist,
                    url = album.url,
                    artworkUri = album.artworkUri,
                    trackCount = album.trackCount,
                    category = album.category,
                    year = album.year,
                    savedAtMs = nowMs
                )
            ),
            maxCount = 1
        ).firstOrNull() ?: return normalizeSavedAlbums(savedAlbums) to false

        val alreadySaved = savedAlbums.any {
            sameAlbumIdentity(
                it.id, it.url, it.title, it.artist,
                candidate.id, candidate.url, candidate.title, candidate.artist
            )
        }
        return if (alreadySaved) {
            val remaining = savedAlbums.filterNot {
                sameAlbumIdentity(
                    it.id, it.url, it.title, it.artist,
                    candidate.id, candidate.url, candidate.title, candidate.artist
                )
            }
            normalizeSavedAlbums(remaining) to false
        } else {
            normalizeSavedAlbums(listOf(candidate) + savedAlbums) to true
        }
    }

    fun removeSavedAlbum(savedAlbums: List<SavedAlbum>, album: SavedAlbum): List<SavedAlbum> =
        normalizeSavedAlbums(
            savedAlbums.filterNot {
                sameAlbumIdentity(
                    it.id, it.url, it.title, it.artist,
                    album.id, album.url, album.title, album.artist
                )
            }
        )

    fun toAlbumSummary(saved: SavedAlbum): AlbumSummary = AlbumSummary(
        id = saved.id,
        title = saved.title,
        artist = saved.artist,
        url = saved.url.ifBlank { saved.id },
        artworkUri = saved.artworkUri,
        trackCount = saved.trackCount,
        category = saved.category,
        year = saved.year
    )

    fun filterAndSortSavedAlbums(
        albums: List<SavedAlbum>,
        query: String,
        sortAlpha: Boolean
    ): List<SavedAlbum> {
        val q = query.trim()
        val filtered = if (q.isBlank()) {
            albums
        } else {
            albums.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true)
            }
        }
        return if (sortAlpha) {
            filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
        } else {
            filtered.sortedByDescending { it.savedAtMs }
        }
    }

    fun filterAndSortOfflineRows(
        rows: List<OfflineAssetRow>,
        query: String,
        sortAlpha: Boolean
    ): List<OfflineAssetRow> {
        val q = query.trim()
        val filtered = if (q.isBlank()) {
            rows
        } else {
            rows.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
        }
        return if (sortAlpha) {
            filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
        } else {
            filtered
        }
    }

    fun filterAndSortLocalTracks(
        tracks: List<TrackEntity>,
        query: String,
        sortAlpha: Boolean
    ): List<TrackEntity> {
        val q = query.trim()
        val filtered = if (q.isBlank()) {
            tracks
        } else {
            tracks.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
        }
        return if (sortAlpha) {
            filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
        } else {
            filtered
        }
    }

    fun canDragReorderOffline(query: String, sortAlpha: Boolean): Boolean =
        query.isBlank() && !sortAlpha

    fun buildLikedAlbumTarget(track: TrackEntity): Pair<String, String>? {
        val cleanArtist = normalizePrimaryArtist(track.artist)
        if (cleanArtist.isBlank() || cleanArtist.lowercase(Locale.ROOT) in GENERIC_ARTIST_NAMES) return null
        val cleanAlbum = track.album.trim()
        if (cleanAlbum.isBlank() || cleanAlbum.lowercase(Locale.ROOT) in GENERIC_ALBUM_TITLES) return null
        return cleanAlbum to cleanArtist
    }

    fun findMatchingSavedAlbum(
        savedAlbums: List<SavedAlbum>,
        albumTitle: String,
        artistName: String
    ): SavedAlbum? {
        val targetMeta = normalizedMetaKey(albumTitle, artistName) ?: return null
        return savedAlbums.firstOrNull { normalizedMetaKey(it.title, it.artist) == targetMeta }
    }

    fun sanitizeAlbumArtist(rawArtist: String): String {
        val cleaned = rawArtist
            .replace(RELEASE_PREFIX_REGEX, "")
            .replace(YT_SUFFIX_REGEX, "")
            .replace(Regex("""YouTube\s+Music""", RegexOption.IGNORE_CASE), "")
            .replace(TRAILING_YEAR_REGEX, "")
            .trim()
        val lower = cleaned.lowercase(Locale.ROOT)
        if (cleaned.isBlank() || YEAR_ONLY_REGEX.matches(cleaned) || lower in GENERIC_ALBUM_TITLES || lower == "unknown artist") {
            return ""
        }
        return cleaned
    }

    fun resolveAlbumArtistForSave(
        album: AlbumSummary,
        parentArtistName: String? = null,
        tracks: List<TrackEntity> = emptyList()
    ): String {
        val fromAlbum = sanitizeAlbumArtist(album.artist)
        if (fromAlbum.isNotBlank()) return fromAlbum
        val fromParent = parentArtistName?.let(::sanitizeAlbumArtist).orEmpty()
        if (fromParent.isNotBlank()) return fromParent
        val fromTrack = tracks.firstNotNullOfOrNull { tr ->
            sanitizeAlbumArtist(tr.artist).takeIf { it.isNotBlank() }
        }
        return fromTrack.orEmpty()
    }

    fun formatSavedAlbumSubtitle(album: SavedAlbum): String = buildString {
        append("Album")
        val cleanArtist = sanitizeAlbumArtist(album.artist)
        if (cleanArtist.isNotBlank()) {
            append(" • ")
            append(cleanArtist)
        }
        if (album.year in 1900..2100) {
            append(" • ")
            append(album.year)
        }
    }

    fun pickBestAlbumMatch(
        albums: List<AlbumSummary>,
        albumTitle: String,
        artistName: String
    ): AlbumSummary? {
        if (albums.isEmpty()) return null
        val targetTitle = albumTitle.trim().lowercase(Locale.ROOT)
        val targetArtist = normalizePrimaryArtist(sanitizeAlbumArtist(artistName)).lowercase(Locale.ROOT)
        if (targetTitle.isBlank() || targetTitle in GENERIC_ALBUM_TITLES) return null

        fun matchesArtist(candidate: AlbumSummary): Boolean {
            if (targetArtist.isBlank()) return false
            val candArtist = normalizePrimaryArtist(sanitizeAlbumArtist(candidate.artist)).lowercase(Locale.ROOT)
            return candArtist.isNotBlank() && candArtist == targetArtist
        }

        val exactTitleAndArtist = albums.firstOrNull {
            it.title.trim().lowercase(Locale.ROOT) == targetTitle && matchesArtist(it)
        }
        if (exactTitleAndArtist != null) return exactTitleAndArtist

        val partialTitleAndArtist = albums.firstOrNull {
            val candTitle = it.title.trim().lowercase(Locale.ROOT)
            candTitle.isNotBlank() && (candTitle.contains(targetTitle) || targetTitle.contains(candTitle)) && matchesArtist(it)
        }
        if (partialTitleAndArtist != null) return partialTitleAndArtist

        return albums.firstOrNull {
            it.title.trim().lowercase(Locale.ROOT) == targetTitle && sanitizeAlbumArtist(it.artist).isBlank()
        }
    }
}
