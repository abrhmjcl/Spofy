package com.spofy.app.data.db

import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import com.spofy.app.audio.studio.MixTransitionKeys
import kotlinx.coroutines.flow.Flow

@Immutable
data class PersonalTopRow(
    val trackId: String,
    val title: String,
    val artist: String,
    val playCount: Int,
    val totalListenMs: Long,
    val artworkUri: String? = null
)

@Immutable
data class RecentHistoryRow(
    val historyId: String,
    val playedAtMs: Long,
    val listenDurationMs: Long,
    val completedFlag: Boolean,
    @Embedded val track: TrackEntity
)

@Immutable
data class ListeningStatsRow(
    val totalPlays: Int = 0,
    val totalListenMs: Long = 0L,
    val uniqueTracks: Int = 0,
    val uniqueArtists: Int = 0
)

@Immutable
data class TopArtistRow(
    val artist: String,
    val playCount: Int,
    val totalListenMs: Long,
    val sampleArtworkUri: String? = null
)

@Immutable
data class PlaylistTrackRow(
    val entryId: String,
    val playlistId: String,
    val sortOrder: Int,
    @Embedded val track: TrackEntity
)

@Immutable
data class OfflineAssetRow(
    @Embedded val asset: OfflineAssetEntity,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val codec: String,
    val bitrateKbps: Int,
    val artworkUri: String?
)

@Dao
interface SpofyDao {
    @Upsert
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getTrackById(id: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun getTracksByIds(ids: List<String>): List<TrackEntity>

    @Transaction
    suspend fun getTracksByIdsChunked(ids: List<String>): List<TrackEntity> {
        if (ids.size <= 900) return getTracksByIds(ids)
        return ids.chunked(900).flatMap { getTracksByIds(it) }
    }

    @Transaction
    suspend fun upsertTracksPreservingMeta(incoming: List<TrackEntity>) {
        if (incoming.isEmpty()) return
        val existingById = getTracksByIdsChunked(incoming.map { it.id }).associateBy { it.id }
        val now = System.currentTimeMillis()
        val merged = incoming.map { fresh ->
            val old = existingById[fresh.id] ?: return@map fresh
            val keepOldStream = old.streamOrUri.contains("googlevideo.com") &&
                (old.streamExpiresAtMs ?: 0L) > now + 60_000L &&
                !fresh.streamOrUri.contains("googlevideo.com")
            val freshArtistValid = fresh.artist.isNotBlank() &&
                !fresh.artist.trim().equals("Unknown Artist", ignoreCase = true)
            val oldArtistValid = old.artist.isNotBlank() &&
                !old.artist.trim().equals("Unknown Artist", ignoreCase = true)
            fresh.copy(
                artist = if (!freshArtistValid && oldArtistValid) old.artist else fresh.artist,
                durationMs = if (fresh.durationMs > 0L) fresh.durationMs else old.durationMs,
                bpmTenths = fresh.bpmTenths ?: old.bpmTenths,
                camelotKey = fresh.camelotKey ?: old.camelotKey,
                streamOrUri = if (keepOldStream) old.streamOrUri else fresh.streamOrUri,
                streamExpiresAtMs = if (keepOldStream) old.streamExpiresAtMs else fresh.streamExpiresAtMs,
                codec = if (keepOldStream) old.codec else fresh.codec,
                bitrateKbps = if (keepOldStream && old.bitrateKbps > 0) old.bitrateKbps else fresh.bitrateKbps,
                sampleRateHz = if (keepOldStream && old.sampleRateHz > 0) old.sampleRateHz else fresh.sampleRateHz
            )
        }
        upsertTracks(merged)
    }

    @Query("SELECT * FROM tracks WHERE source_type = :sourceType AND is_available = 1 ORDER BY updated_at_ms DESC")
    fun observeTracksBySource(sourceType: SourceType): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE source_type = :sourceType AND is_available = 1 ORDER BY updated_at_ms DESC LIMIT :limit")
    suspend fun getRecentTracksBySource(sourceType: SourceType, limit: Int): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE is_available = 1 ORDER BY updated_at_ms DESC LIMIT 200")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("UPDATE tracks SET is_available = 0 WHERE id = :trackId")
    suspend fun markTrackUnavailable(trackId: String)

    @Query("UPDATE tracks SET bpm_tenths = :bpmTenths, camelot_key = :camelotKey WHERE id = :trackId")
    suspend fun updateTrackBpmAndKey(trackId: String, bpmTenths: Int?, camelotKey: String?)

    @Query("UPDATE tracks SET stream_or_uri = :streamOrUri, stream_expires_at_ms = :expiresAtMs WHERE id = :trackId")
    suspend fun updateTrackStreamInfo(trackId: String, streamOrUri: String, expiresAtMs: Long)

    /**
     * Parameterized search escaping LIKE wildcards ('%', '_', '\') per FR-02.
     */
    @Query(
        """
        SELECT * FROM tracks
        WHERE is_available = 1
          AND (:losslessOnly = 0 OR is_lossless = 1)
          AND (title LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR artist LIKE '%' || :escapedQuery || '%' ESCAPE '\')
        ORDER BY is_lossless DESC, title ASC
        LIMIT 50
        """
    )
    suspend fun searchLocalTracksRaw(escapedQuery: String, losslessOnly: Boolean): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: PlaybackHistoryEntity)

    @Query(
        """
        SELECT t.id AS trackId, t.title AS title, t.artist AS artist,
               COUNT(h.id) AS playCount, SUM(h.listen_duration_ms) AS totalListenMs,
               MAX(t.artwork_uri) AS artworkUri
        FROM playback_history h
        INNER JOIN tracks t ON t.id = h.track_id
        WHERE h.completed_flag = 1 AND h.played_at_ms >= :sinceMs
        GROUP BY t.id
        ORDER BY playCount DESC, totalListenMs DESC
        LIMIT 50
        """
    )
    suspend fun getPersonalTopSongs(sinceMs: Long): List<PersonalTopRow>

    @Query(
        """
        SELECT t.id AS trackId, t.title AS title, t.artist AS artist,
               COUNT(h.id) AS playCount, SUM(h.listen_duration_ms) AS totalListenMs,
               MAX(t.artwork_uri) AS artworkUri
        FROM playback_history h
        INNER JOIN tracks t ON t.id = h.track_id
        WHERE h.completed_flag = 1 AND h.played_at_ms >= :sinceMs
        GROUP BY t.id
        ORDER BY playCount DESC, totalListenMs DESC
        LIMIT 50
        """
    )
    fun observePersonalTopSongs(sinceMs: Long): Flow<List<PersonalTopRow>>

    @Query(
        """
        SELECT h.id AS historyId, h.played_at_ms AS playedAtMs,
               h.listen_duration_ms AS listenDurationMs, h.completed_flag AS completedFlag,
               t.*
        FROM playback_history h
        INNER JOIN tracks t ON t.id = h.track_id
        ORDER BY h.played_at_ms DESC
        LIMIT :limit
        """
    )
    fun observeRecentHistory(limit: Int = 100): Flow<List<RecentHistoryRow>>

    @Query(
        """
        SELECT COUNT(h.id) AS totalPlays,
               COALESCE(SUM(h.listen_duration_ms), 0) AS totalListenMs,
               COUNT(DISTINCT h.track_id) AS uniqueTracks,
               COUNT(DISTINCT t.artist) AS uniqueArtists
        FROM playback_history h
        INNER JOIN tracks t ON t.id = h.track_id
        WHERE h.played_at_ms >= :sinceMs
        """
    )
    fun observeListeningStats(sinceMs: Long): Flow<ListeningStatsRow>

    @Query(
        """
        SELECT t.artist AS artist,
               COUNT(h.id) AS playCount,
               COALESCE(SUM(h.listen_duration_ms), 0) AS totalListenMs,
               MAX(t.artwork_uri) AS sampleArtworkUri
        FROM playback_history h
        INNER JOIN tracks t ON t.id = h.track_id
        WHERE h.played_at_ms >= :sinceMs
          AND TRIM(t.artist) != ''
          AND LOWER(TRIM(t.artist)) NOT IN ('unknown artist', '<unknown>')
        GROUP BY LOWER(TRIM(t.artist))
        ORDER BY playCount DESC, totalListenMs DESC
        LIMIT :limit
        """
    )
    fun observeTopArtists(sinceMs: Long, limit: Int = 20): Flow<List<TopArtistRow>>

    @Upsert
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Query("SELECT * FROM playlists ORDER BY updated_at_ms DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Query(
        """
        UPDATE playlists
        SET automix_enabled = :automixEnabled, blend_duration_sec = :blendDurationSec, updated_at_ms = :updatedAtMs
        WHERE id = :playlistId
        """
    )
    suspend fun updatePlaylistMixMode(
        playlistId: String,
        automixEnabled: Boolean,
        blendDurationSec: Int,
        updatedAtMs: Long
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTrack(entry: PlaylistTrackEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlaylistTrackStrict(entry: PlaylistTrackEntity)

    @Query("UPDATE playlists SET updated_at_ms = :updatedAtMs WHERE id = :playlistId")
    suspend fun touchPlaylistUpdatedAt(playlistId: String, updatedAtMs: Long)

    @Transaction
    suspend fun addTrackToPlaylistAtomic(
        playlistId: String,
        track: TrackEntity,
        entryId: String,
        addedAtMs: Long
    ): Boolean {
        if (existsInPlaylist(playlistId, track.id)) return false
        upsertTracksPreservingMeta(listOf(track))
        val nextOrder = getNextPlaylistSortOrder(playlistId)
        insertPlaylistTrackStrict(
            PlaylistTrackEntity(
                id = entryId,
                playlistId = playlistId,
                trackId = track.id,
                sortOrder = nextOrder,
                addedAtMs = addedAtMs
            )
        )
        touchPlaylistUpdatedAt(playlistId, addedAtMs)
        return true
    }

    @Transaction
    suspend fun createPlaylistWithTracksAtomic(
        playlist: PlaylistEntity,
        tracks: List<TrackEntity>,
        entryIds: List<String>,
        addedAtMs: Long
    ) {
        val uniqueTracks = tracks.distinctBy { it.id }
        require(entryIds.size == uniqueTracks.size) { "entryIds size must match unique tracks size" }
        if (uniqueTracks.isNotEmpty()) {
            upsertTracksPreservingMeta(uniqueTracks)
        }
        upsertPlaylist(playlist)
        uniqueTracks.forEachIndexed { idx, track ->
            insertPlaylistTrackStrict(
                PlaylistTrackEntity(
                    id = entryIds[idx],
                    playlistId = playlist.id,
                    trackId = track.id,
                    sortOrder = idx,
                    addedAtMs = addedAtMs + idx
                )
            )
        }
    }

    @Query("SELECT EXISTS(SELECT 1 FROM playlist_tracks WHERE playlist_id = :playlistId AND track_id = :trackId)")
    suspend fun existsInPlaylist(playlistId: String, trackId: String): Boolean

    @Query("SELECT * FROM tracks WHERE is_available = 1 ORDER BY RANDOM() LIMIT :limit")
    suspend fun getRandomAvailableTracks(limit: Int = 50): List<TrackEntity>

    @Query("DELETE FROM playlist_tracks WHERE id = :entryId")
    suspend fun deletePlaylistTrack(entryId: String)

    @Query("SELECT playlist_id FROM playlist_tracks WHERE id = :entryId LIMIT 1")
    suspend fun getPlaylistIdByEntryId(entryId: String): String?

    @Query("SELECT track_id FROM playlist_tracks WHERE id = :entryId LIMIT 1")
    suspend fun getPlaylistTrackIdByEntryId(entryId: String): String?

    @Query("SELECT id FROM playlist_tracks WHERE playlist_id = :playlistId ORDER BY sort_order ASC")
    suspend fun getPlaylistEntryIdsOrdered(playlistId: String): List<String>

    @Query("SELECT COUNT(*) FROM playlist_tracks WHERE playlist_id = :playlistId AND track_id = :trackId")
    suspend fun countTrackInPlaylist(playlistId: String, trackId: String): Int

    @Query("DELETE FROM playlist_transitions WHERE playlist_id = :playlistId AND (from_track_id = :trackId OR to_track_id = :trackId)")
    suspend fun deleteTransitionsForTrack(playlistId: String, trackId: String)

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM playlist_tracks WHERE playlist_id = :playlistId")
    suspend fun getNextPlaylistSortOrder(playlistId: String): Int

    @Query(
        """
        SELECT pt.id AS entryId, pt.playlist_id AS playlistId, pt.sort_order AS sortOrder, t.*
        FROM playlist_tracks pt
        INNER JOIN tracks t ON t.id = pt.track_id
        WHERE pt.playlist_id = :playlistId
        ORDER BY pt.sort_order ASC
        """
    )
    fun observePlaylistTracks(playlistId: String): Flow<List<PlaylistTrackRow>>

    @Query(
        """
        SELECT pt.id AS entryId, pt.playlist_id AS playlistId, pt.sort_order AS sortOrder, t.*
        FROM playlist_tracks pt
        INNER JOIN tracks t ON t.id = pt.track_id
        ORDER BY pt.playlist_id ASC, pt.sort_order ASC
        """
    )
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackRow>>

    @Query("UPDATE playlist_tracks SET sort_order = :newOrder WHERE id = :entryId")
    suspend fun updatePlaylistSortOrder(entryId: String, newOrder: Int)

    @Transaction
    suspend fun reorderPlaylistAtomic(orderedEntryIds: List<String>) {
        if (orderedEntryIds.isEmpty()) return
        val playlistId = orderedEntryIds.firstNotNullOfOrNull { getPlaylistIdByEntryId(it) }
        val fullOrder = if (playlistId != null) {
            val allExisting = getPlaylistEntryIdsOrdered(playlistId)
            val existingSet = allExisting.toSet()
            val requested = orderedEntryIds.distinct().filter { it in existingSet }
            val requestedSet = requested.toSet()
            requested + allExisting.filterNot { it in requestedSet }
        } else {
            orderedEntryIds.distinct()
        }
        // Assign negative temporary sort orders first to avoid UNIQUE(playlist_id, sort_order) collisions
        fullOrder.forEachIndexed { index, entryId ->
            updatePlaylistSortOrder(entryId, -(index + 1))
        }
        fullOrder.forEachIndexed { index, entryId ->
            updatePlaylistSortOrder(entryId, index)
        }
        if (playlistId != null) {
            touchPlaylistUpdatedAt(playlistId, System.currentTimeMillis())
        }
    }

    @Transaction
    suspend fun removePlaylistEntryAtomic(playlistId: String?, entryId: String, updatedAtMs: Long) {
        // Always resolve the entry's actual owning playlist_id before deleting so cross-playlist removals never touch the wrong playlist.
        val resolvedPlaylistId = getPlaylistIdByEntryId(entryId)
            ?: playlistId?.takeIf { it.isNotBlank() }
        val trackId = getPlaylistTrackIdByEntryId(entryId)
        deletePlaylistTrack(entryId)
        if (resolvedPlaylistId != null) {
            if (trackId != null && countTrackInPlaylist(resolvedPlaylistId, trackId) == 0) {
                deleteTransitionsForTrack(resolvedPlaylistId, trackId)
            }
            touchPlaylistUpdatedAt(resolvedPlaylistId, updatedAtMs)
        }
    }

    @Transaction
    suspend fun commitPlaylistEditsAtomic(
        playlistId: String?,
        removedEntryIds: List<String>,
        orderedEntryIds: List<String>,
        updatedAtMs: Long
    ) {
        val resolvedPlaylistId = playlistId?.takeIf { it.isNotBlank() }
            ?: removedEntryIds.firstNotNullOfOrNull { getPlaylistIdByEntryId(it) }
            ?: orderedEntryIds.firstNotNullOfOrNull { getPlaylistIdByEntryId(it) }
        val removedTracks = mutableSetOf<String>()
        for (entryId in removedEntryIds.distinct()) {
            getPlaylistTrackIdByEntryId(entryId)?.let { removedTracks.add(it) }
            deletePlaylistTrack(entryId)
        }
        if (resolvedPlaylistId != null) {
            for (trackId in removedTracks) {
                if (countTrackInPlaylist(resolvedPlaylistId, trackId) == 0) {
                    deleteTransitionsForTrack(resolvedPlaylistId, trackId)
                }
            }
            val remaining = getPlaylistEntryIdsOrdered(resolvedPlaylistId)
            val remainingSet = remaining.toSet()
            val requested = orderedEntryIds.distinct().filter { it in remainingSet }
            val requestedSet = requested.toSet()
            val fullOrder = requested + remaining.filterNot { it in requestedSet }
            fullOrder.forEachIndexed { index, entryId ->
                updatePlaylistSortOrder(entryId, -(index + 1))
            }
            fullOrder.forEachIndexed { index, entryId ->
                updatePlaylistSortOrder(entryId, index)
            }
            touchPlaylistUpdatedAt(resolvedPlaylistId, updatedAtMs)
        } else if (orderedEntryIds.isNotEmpty()) {
            reorderPlaylistAtomic(orderedEntryIds)
        }
    }

    @Transaction
    suspend fun savePlaylistTransitionAtomic(entity: PlaylistTransitionEntity) {
        val existingById = getPlaylistTransitionById(entity.id)
        if (existingById == null && MixTransitionKeys.isItemScopedEdgeId(entity.id, entity.playlistId)) {
            val legacy = getPlaylistTransition(entity.playlistId, entity.fromTrackId, entity.toTrackId)
            if (legacy != null && !MixTransitionKeys.isItemScopedEdgeId(legacy.id, legacy.playlistId)) {
                deletePlaylistTransitionById(legacy.id)
            }
        }
        upsertPlaylistTransition(entity)
        touchPlaylistUpdatedAt(entity.playlistId, entity.updatedAtMs)
    }

    @Upsert
    suspend fun upsertPlaylistTransition(transition: PlaylistTransitionEntity)

    @Query("SELECT * FROM playlist_transitions WHERE id = :id LIMIT 1")
    suspend fun getPlaylistTransitionById(id: String): PlaylistTransitionEntity?

    @Query("DELETE FROM playlist_transitions WHERE id = :id")
    suspend fun deletePlaylistTransitionById(id: String)

    @Query("SELECT * FROM playlist_transitions WHERE playlist_id = :playlistId")
    fun observePlaylistTransitions(playlistId: String): Flow<List<PlaylistTransitionEntity>>

    @Query(
        """
        SELECT * FROM playlist_transitions
        WHERE playlist_id = :playlistId AND from_track_id = :fromTrackId AND to_track_id = :toTrackId
        LIMIT 1
        """
    )
    suspend fun getPlaylistTransition(
        playlistId: String,
        fromTrackId: String,
        toTrackId: String
    ): PlaylistTransitionEntity?

    @Query(
        """
        DELETE FROM playlist_transitions
        WHERE playlist_id = :playlistId AND from_track_id = :fromTrackId AND to_track_id = :toTrackId
        """
    )
    suspend fun deletePlaylistTransition(
        playlistId: String,
        fromTrackId: String,
        toTrackId: String
    )

    @Upsert
    suspend fun upsertLyric(doc: LyricDocumentEntity)

    @Query("SELECT * FROM lyric_documents WHERE track_id = :trackId LIMIT 1")
    suspend fun getLyric(trackId: String): LyricDocumentEntity?

    @Upsert
    suspend fun upsertOfflineAsset(asset: OfflineAssetEntity)

    @Query("SELECT * FROM offline_assets WHERE track_id = :trackId LIMIT 1")
    suspend fun getOfflineAsset(trackId: String): OfflineAssetEntity?

    @Query(
        """
        SELECT oa.*, t.title AS title, t.artist AS artist, t.album AS album,
               t.duration_ms AS durationMs, t.codec AS codec,
               t.bitrate_kbps AS bitrateKbps, t.artwork_uri AS artworkUri
        FROM offline_assets oa
        INNER JOIN tracks t ON t.id = oa.track_id
        ORDER BY oa.is_pinned DESC, oa.last_accessed_ms DESC
        """
    )
    fun observeOfflineAssets(): Flow<List<OfflineAssetRow>>

    @Query("SELECT * FROM offline_assets WHERE is_pinned = 0 AND status = 'CACHED_VERIFIED' ORDER BY last_accessed_ms ASC")
    suspend fun getEvictableLruAssets(): List<OfflineAssetEntity>

    @Query("SELECT * FROM offline_assets WHERE is_pinned = 0 AND status NOT IN ('DOWNLOADING', 'QUEUED')")
    suspend fun getNonPinnedRemovableAssets(): List<OfflineAssetEntity>

    @Query("SELECT COALESCE(SUM(file_size_bytes), 0) FROM offline_assets WHERE status = 'CACHED_VERIFIED'")
    suspend fun getTotalCacheBytes(): Long

    @Query("DELETE FROM offline_assets WHERE track_id = :trackId")
    suspend fun deleteOfflineAsset(trackId: String)

    @Query("DELETE FROM offline_assets WHERE is_pinned = 0 AND status NOT IN ('DOWNLOADING', 'QUEUED')")
    suspend fun deleteUnpinnedOfflineAssets()

    @Query("UPDATE offline_assets SET is_pinned = :isPinned WHERE track_id = :trackId")
    suspend fun setOfflineAssetPinned(trackId: String, isPinned: Boolean)

    @Upsert
    suspend fun upsertMixProject(project: MixProjectEntity)

    @Query("SELECT * FROM mix_projects WHERE id = :id LIMIT 1")
    suspend fun getMixProject(id: String): MixProjectEntity?

    @Query("SELECT * FROM mix_projects ORDER BY updated_at_ms DESC")
    fun observeMixProjects(): Flow<List<MixProjectEntity>>

    @Upsert
    suspend fun upsertBluetoothOffset(offset: BluetoothOffsetEntity)

    @Query("SELECT * FROM bt_device_offsets WHERE device_key = :deviceKey LIMIT 1")
    suspend fun getBluetoothOffset(deviceKey: String): BluetoothOffsetEntity?

    @Query("SELECT * FROM bt_device_offsets ORDER BY updated_at_ms DESC")
    fun observeBluetoothOffsets(): Flow<List<BluetoothOffsetEntity>>

    @Query("DELETE FROM bt_device_offsets")
    suspend fun clearBluetoothOffsets()
}

fun escapeSqlLike(raw: String): String = raw
    .replace("\\", "\\\\")
    .replace("%", "\\%")
    .replace("_", "\\_")

@Database(
    entities = [
        TrackEntity::class,
        LyricDocumentEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        PlaylistTransitionEntity::class,
        MixProjectEntity::class,
        PlaybackHistoryEntity::class,
        OfflineAssetEntity::class,
        BluetoothOffsetEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class SpofyDatabase : RoomDatabase() {
    abstract fun dao(): SpofyDao
}
