package com.spofy.app.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class PersonalTopRow(
    val trackId: String,
    val title: String,
    val artist: String,
    val playCount: Int,
    val totalListenMs: Long
)

data class PlaylistTrackRow(
    val entryId: String,
    val playlistId: String,
    val sortOrder: Int,
    @Embedded val track: TrackEntity
)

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
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getTrackById(id: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE source_type = :sourceType AND is_available = 1 ORDER BY updated_at_ms DESC")
    fun observeTracksBySource(sourceType: SourceType): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE is_available = 1 ORDER BY updated_at_ms DESC LIMIT 200")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("UPDATE tracks SET is_available = 0 WHERE id = :trackId")
    suspend fun markTrackUnavailable(trackId: String)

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
               COUNT(h.id) AS playCount, SUM(h.listen_duration_ms) AS totalListenMs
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
               COUNT(h.id) AS playCount, SUM(h.listen_duration_ms) AS totalListenMs
        FROM playback_history h
        INNER JOIN tracks t ON t.id = h.track_id
        WHERE h.completed_flag = 1 AND h.played_at_ms >= :sinceMs
        GROUP BY t.id
        ORDER BY playCount DESC, totalListenMs DESC
        LIMIT 50
        """
    )
    fun observePersonalTopSongs(sinceMs: Long): Flow<List<PersonalTopRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Query("SELECT * FROM playlists ORDER BY updated_at_ms DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTrack(entry: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE id = :entryId")
    suspend fun deletePlaylistTrack(entryId: String)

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

    @Query("UPDATE playlist_tracks SET sort_order = :newOrder WHERE id = :entryId")
    suspend fun updatePlaylistSortOrder(entryId: String, newOrder: Int)

    @Transaction
    suspend fun reorderPlaylistAtomic(orderedEntryIds: List<String>) {
        // Assign negative temporary sort orders first to avoid UNIQUE(playlist_id, sort_order) collisions
        orderedEntryIds.forEachIndexed { index, entryId ->
            updatePlaylistSortOrder(entryId, -(index + 1))
        }
        orderedEntryIds.forEachIndexed { index, entryId ->
            updatePlaylistSortOrder(entryId, index)
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLyric(doc: LyricDocumentEntity)

    @Query("SELECT * FROM lyric_documents WHERE track_id = :trackId LIMIT 1")
    suspend fun getLyric(trackId: String): LyricDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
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

    @Query("SELECT COALESCE(SUM(file_size_bytes), 0) FROM offline_assets WHERE status = 'CACHED_VERIFIED'")
    suspend fun getTotalCacheBytes(): Long

    @Query("DELETE FROM offline_assets WHERE track_id = :trackId")
    suspend fun deleteOfflineAsset(trackId: String)

    @Query("DELETE FROM offline_assets WHERE is_pinned = 0")
    suspend fun deleteUnpinnedOfflineAssets()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMixProject(project: MixProjectEntity)

    @Query("SELECT * FROM mix_projects WHERE id = :id LIMIT 1")
    suspend fun getMixProject(id: String): MixProjectEntity?

    @Query("SELECT * FROM mix_projects ORDER BY updated_at_ms DESC")
    fun observeMixProjects(): Flow<List<MixProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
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
        MixProjectEntity::class,
        PlaybackHistoryEntity::class,
        OfflineAssetEntity::class,
        BluetoothOffsetEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SpofyDatabase : RoomDatabase() {
    abstract fun dao(): SpofyDao
}
