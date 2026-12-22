package com.spofy.app.data.db

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class SourceType {
    YT_MUSIC, LOCAL_SAF, MIX_EXPORT
}

enum class SyncTier {
    WORD, LINE, PLAIN, NONE
}

enum class LyricOrigin {
    EMBEDDED, SIDECAR, YTMUSIC, LRCLIB
}

enum class CrossfadeCurve {
    EQUAL_POWER, LINEAR, EQ_BASS_SWAP, HARD_CUT
}

enum class MixJobStatus {
    DRAFT, ANALYZING, READY, RENDERING, COMPLETED, CANCELLED, FAILED
}

enum class OfflineStatus {
    REMOTE_ONLY, QUEUED, DOWNLOADING, CACHED_VERIFIED, FAILED, EVICTED
}

/**
 * Core Track entity using integer-only audio/time units (Section 9.2).
 */
@Immutable
@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["source_type", "external_id"], unique = true),
        Index(value = ["source_type", "is_available", "updated_at_ms"]),
        Index(value = ["is_available", "updated_at_ms"]),
        Index(value = ["title", "artist"]),
        Index(value = ["is_lossless"])
    ]
)
data class TrackEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "source_type") val sourceType: SourceType,
    @ColumnInfo(name = "external_id") val externalId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    val codec: String,
    @ColumnInfo(name = "sample_rate_hz") val sampleRateHz: Int,
    @ColumnInfo(name = "bit_depth") val bitDepth: Int,
    @ColumnInfo(name = "bitrate_kbps") val bitrateKbps: Int,
    @ColumnInfo(name = "is_lossless") val isLossless: Boolean,
    @ColumnInfo(name = "stream_or_uri") val streamOrUri: String,
    @ColumnInfo(name = "stream_expires_at_ms") val streamExpiresAtMs: Long? = null,
    @ColumnInfo(name = "artwork_uri") val artworkUri: String? = null,
    @ColumnInfo(name = "bpm_tenths") val bpmTenths: Int? = null,
    @ColumnInfo(name = "camelot_key") val camelotKey: String? = null,
    @ColumnInfo(name = "is_available") val isAvailable: Boolean = true,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long
)

@Immutable
@Entity(
    tableName = "lyric_documents",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class LyricDocumentEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: String,
    @ColumnInfo(name = "sync_tier") val syncTier: SyncTier,
    @ColumnInfo(name = "raw_lrc_content") val rawLrcContent: String,
    @ColumnInfo(name = "source_origin") val sourceOrigin: LyricOrigin,
    @ColumnInfo(name = "sync_offset_ms") val syncOffsetMs: Int = 0,
    @ColumnInfo(name = "fetched_at_ms") val fetchedAtMs: Long
)

@Immutable
@Entity(
    tableName = "playlists",
    indices = [Index(value = ["updated_at_ms"])]
)
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    @ColumnInfo(name = "automix_enabled") val automixEnabled: Boolean = false,
    @ColumnInfo(name = "blend_duration_sec") val blendDurationSec: Int = 12,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long
)

@Immutable
@Entity(
    tableName = "playlist_tracks",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlist_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["playlist_id", "sort_order"], unique = true),
        Index(value = ["playlist_id", "track_id"], unique = true),
        Index(value = ["playlist_id"]),
        Index(value = ["track_id"])
    ]
)
data class PlaylistTrackEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "playlist_id") val playlistId: String,
    @ColumnInfo(name = "track_id") val trackId: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "added_at_ms") val addedAtMs: Long
)

@Immutable
@Entity(
    tableName = "playlist_transitions",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlist_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["playlist_id", "from_track_id", "to_track_id"], unique = true),
        Index(value = ["playlist_id"])
    ]
)
data class PlaylistTransitionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "playlist_id") val playlistId: String,
    @ColumnInfo(name = "from_track_id") val fromTrackId: String,
    @ColumnInfo(name = "to_track_id") val toTrackId: String,
    @ColumnInfo(name = "preset_name") val presetName: String = "AUTO",
    @ColumnInfo(name = "transition_bars") val transitionBars: Int = 4,
    @ColumnInfo(name = "volume_style") val volumeStyle: String = "SMOOTH_CROSSFADE",
    @ColumnInfo(name = "eq_style") val eqStyle: String = "CENTRE_BASS_SWAP",
    @ColumnInfo(name = "filter_style") val filterStyle: String = "NONE",
    @ColumnInfo(name = "effect_style") val effectStyle: String = "NONE",
    @ColumnInfo(name = "looping_style") val loopingStyle: String = "NONE",
    @ColumnInfo(name = "beatmatching_enabled") val beatmatchingEnabled: Boolean = true,
    @ColumnInfo(name = "deck_a_offset_ms") val deckAOffsetMs: Long = 0L,
    @ColumnInfo(name = "deck_b_offset_ms") val deckBOffsetMs: Long = 0L,
    @ColumnInfo(name = "custom_volume_midpoint", defaultValue = "0.5") val customVolumeMidpoint: Float = 0.5f,
    @ColumnInfo(name = "custom_volume_floor_b", defaultValue = "0.0") val customVolumeFloorB: Float = 0f,
    @ColumnInfo(name = "custom_eq_swap_pos", defaultValue = "0.5") val customEqSwapPos: Float = 0.5f,
    @ColumnInfo(name = "custom_filter_intensity", defaultValue = "1.0") val customFilterIntensity: Float = 1.0f,
    @ColumnInfo(name = "custom_effect_mix", defaultValue = "0.65") val customEffectMix: Float = 0.65f,
    @ColumnInfo(name = "is_custom") val isCustom: Boolean = false,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long
)

@Immutable
@Entity(
    tableName = "mix_projects",
    indices = [Index(value = ["updated_at_ms", "status"])]
)
data class MixProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "deck_a_track_id") val deckATrackId: String,
    @ColumnInfo(name = "deck_b_track_id") val deckBTrackId: String,
    @ColumnInfo(name = "deck_a_cue_out_ms") val deckACueOutMs: Long,
    @ColumnInfo(name = "deck_b_cue_in_ms") val deckBCueInMs: Long,
    @ColumnInfo(name = "blend_duration_ms") val blendDurationMs: Long,
    @ColumnInfo(name = "crossfade_curve") val crossfadeCurve: CrossfadeCurve = CrossfadeCurve.EQUAL_POWER,
    @ColumnInfo(name = "bpm_sync_enabled") val bpmSyncEnabled: Boolean = true,
    @ColumnInfo(name = "deck_a_trim_tenths_db") val deckATrimTenthsDb: Int = 0,
    @ColumnInfo(name = "deck_b_trim_tenths_db") val deckBTrimTenthsDb: Int = 0,
    @ColumnInfo(name = "automation_events_json") val automationEventsJson: String = "[]",
    val status: MixJobStatus = MixJobStatus.DRAFT,
    @ColumnInfo(name = "exported_track_id") val exportedTrackId: String? = null,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long
)

@Immutable
@Entity(
    tableName = "playback_history",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["track_id", "played_at_ms"]),
        Index(value = ["completed_flag", "played_at_ms", "track_id"]),
        Index(value = ["played_at_ms"])
    ]
)
data class PlaybackHistoryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "track_id") val trackId: String,
    @ColumnInfo(name = "played_at_ms") val playedAtMs: Long,
    @ColumnInfo(name = "listen_duration_ms") val listenDurationMs: Long,
    @ColumnInfo(name = "completed_flag") val completedFlag: Boolean
)

@Immutable
@Entity(
    tableName = "offline_assets",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["is_pinned", "last_accessed_ms"])]
)
data class OfflineAssetEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: String,
    @ColumnInfo(name = "local_cache_path") val localCachePath: String,
    @ColumnInfo(name = "file_size_bytes") val fileSizeBytes: Long,
    @ColumnInfo(name = "sha256_or_probe_ok") val probeOk: Boolean,
    @ColumnInfo(name = "is_pinned") val isPinned: Boolean,
    val status: OfflineStatus,
    @ColumnInfo(name = "last_accessed_ms") val lastAccessedMs: Long
)

@Immutable
@Entity(tableName = "bt_device_offsets")
data class BluetoothOffsetEntity(
    @PrimaryKey @ColumnInfo(name = "device_key") val deviceKey: String,
    @ColumnInfo(name = "device_name") val deviceName: String,
    @ColumnInfo(name = "latency_offset_ms") val latencyOffsetMs: Int,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long
)
