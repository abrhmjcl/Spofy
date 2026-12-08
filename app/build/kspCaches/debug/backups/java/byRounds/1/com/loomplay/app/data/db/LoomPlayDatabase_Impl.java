package com.loomplay.app.data.db;

import androidx.annotation.NonNull;
import androidx.room.DatabaseConfiguration;
import androidx.room.InvalidationTracker;
import androidx.room.RoomDatabase;
import androidx.room.RoomOpenHelper;
import androidx.room.migration.AutoMigrationSpec;
import androidx.room.migration.Migration;
import androidx.room.util.DBUtil;
import androidx.room.util.TableInfo;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteOpenHelper;
import java.lang.Class;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.Generated;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class LoomPlayDatabase_Impl extends LoomPlayDatabase {
  private volatile LoomPlayDao _loomPlayDao;

  @Override
  @NonNull
  protected SupportSQLiteOpenHelper createOpenHelper(@NonNull final DatabaseConfiguration config) {
    final SupportSQLiteOpenHelper.Callback _openCallback = new RoomOpenHelper(config, new RoomOpenHelper.Delegate(1) {
      @Override
      public void createAllTables(@NonNull final SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `tracks` (`id` TEXT NOT NULL, `source_type` TEXT NOT NULL, `external_id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `album` TEXT NOT NULL, `duration_ms` INTEGER NOT NULL, `codec` TEXT NOT NULL, `sample_rate_hz` INTEGER NOT NULL, `bit_depth` INTEGER NOT NULL, `bitrate_kbps` INTEGER NOT NULL, `is_lossless` INTEGER NOT NULL, `stream_or_uri` TEXT NOT NULL, `artwork_uri` TEXT, `bpm_tenths` INTEGER, `is_available` INTEGER NOT NULL, `updated_at_ms` INTEGER NOT NULL, PRIMARY KEY(`id`))");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tracks_source_type_external_id` ON `tracks` (`source_type`, `external_id`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_title_artist` ON `tracks` (`title`, `artist`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_is_lossless` ON `tracks` (`is_lossless`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `lyric_documents` (`track_id` TEXT NOT NULL, `sync_tier` TEXT NOT NULL, `raw_lrc_content` TEXT NOT NULL, `source_origin` TEXT NOT NULL, `sync_offset_ms` INTEGER NOT NULL, `fetched_at_ms` INTEGER NOT NULL, PRIMARY KEY(`track_id`), FOREIGN KEY(`track_id`) REFERENCES `tracks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE TABLE IF NOT EXISTS `playlists` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `automix_enabled` INTEGER NOT NULL, `blend_duration_sec` INTEGER NOT NULL, `created_at_ms` INTEGER NOT NULL, `updated_at_ms` INTEGER NOT NULL, PRIMARY KEY(`id`))");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlists_updated_at_ms` ON `playlists` (`updated_at_ms`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `playlist_tracks` (`id` TEXT NOT NULL, `playlist_id` TEXT NOT NULL, `track_id` TEXT NOT NULL, `sort_order` INTEGER NOT NULL, `added_at_ms` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`playlist_id`) REFERENCES `playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`track_id`) REFERENCES `tracks`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_playlist_tracks_playlist_id_sort_order` ON `playlist_tracks` (`playlist_id`, `sort_order`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_tracks_playlist_id` ON `playlist_tracks` (`playlist_id`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_tracks_track_id` ON `playlist_tracks` (`track_id`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `mix_projects` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `deck_a_track_id` TEXT NOT NULL, `deck_b_track_id` TEXT NOT NULL, `deck_a_cue_out_ms` INTEGER NOT NULL, `deck_b_cue_in_ms` INTEGER NOT NULL, `blend_duration_ms` INTEGER NOT NULL, `crossfade_curve` TEXT NOT NULL, `bpm_sync_enabled` INTEGER NOT NULL, `deck_a_trim_tenths_db` INTEGER NOT NULL, `deck_b_trim_tenths_db` INTEGER NOT NULL, `automation_events_json` TEXT NOT NULL, `status` TEXT NOT NULL, `exported_track_id` TEXT, `updated_at_ms` INTEGER NOT NULL, PRIMARY KEY(`id`))");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_mix_projects_updated_at_ms_status` ON `mix_projects` (`updated_at_ms`, `status`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `playback_history` (`id` TEXT NOT NULL, `track_id` TEXT NOT NULL, `played_at_ms` INTEGER NOT NULL, `listen_duration_ms` INTEGER NOT NULL, `completed_flag` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`track_id`) REFERENCES `tracks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playback_history_track_id_played_at_ms` ON `playback_history` (`track_id`, `played_at_ms`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `offline_assets` (`track_id` TEXT NOT NULL, `local_cache_path` TEXT NOT NULL, `file_size_bytes` INTEGER NOT NULL, `sha256_or_probe_ok` INTEGER NOT NULL, `is_pinned` INTEGER NOT NULL, `status` TEXT NOT NULL, `last_accessed_ms` INTEGER NOT NULL, PRIMARY KEY(`track_id`), FOREIGN KEY(`track_id`) REFERENCES `tracks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_offline_assets_is_pinned_last_accessed_ms` ON `offline_assets` (`is_pinned`, `last_accessed_ms`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)");
        db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '6bcf3702adc3db8b29d019a190b93540')");
      }

      @Override
      public void dropAllTables(@NonNull final SupportSQLiteDatabase db) {
        db.execSQL("DROP TABLE IF EXISTS `tracks`");
        db.execSQL("DROP TABLE IF EXISTS `lyric_documents`");
        db.execSQL("DROP TABLE IF EXISTS `playlists`");
        db.execSQL("DROP TABLE IF EXISTS `playlist_tracks`");
        db.execSQL("DROP TABLE IF EXISTS `mix_projects`");
        db.execSQL("DROP TABLE IF EXISTS `playback_history`");
        db.execSQL("DROP TABLE IF EXISTS `offline_assets`");
        final List<? extends RoomDatabase.Callback> _callbacks = mCallbacks;
        if (_callbacks != null) {
          for (RoomDatabase.Callback _callback : _callbacks) {
            _callback.onDestructiveMigration(db);
          }
        }
      }

      @Override
      public void onCreate(@NonNull final SupportSQLiteDatabase db) {
        final List<? extends RoomDatabase.Callback> _callbacks = mCallbacks;
        if (_callbacks != null) {
          for (RoomDatabase.Callback _callback : _callbacks) {
            _callback.onCreate(db);
          }
        }
      }

      @Override
      public void onOpen(@NonNull final SupportSQLiteDatabase db) {
        mDatabase = db;
        db.execSQL("PRAGMA foreign_keys = ON");
        internalInitInvalidationTracker(db);
        final List<? extends RoomDatabase.Callback> _callbacks = mCallbacks;
        if (_callbacks != null) {
          for (RoomDatabase.Callback _callback : _callbacks) {
            _callback.onOpen(db);
          }
        }
      }

      @Override
      public void onPreMigrate(@NonNull final SupportSQLiteDatabase db) {
        DBUtil.dropFtsSyncTriggers(db);
      }

      @Override
      public void onPostMigrate(@NonNull final SupportSQLiteDatabase db) {
      }

      @Override
      @NonNull
      public RoomOpenHelper.ValidationResult onValidateSchema(
          @NonNull final SupportSQLiteDatabase db) {
        final HashMap<String, TableInfo.Column> _columnsTracks = new HashMap<String, TableInfo.Column>(17);
        _columnsTracks.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("source_type", new TableInfo.Column("source_type", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("external_id", new TableInfo.Column("external_id", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("title", new TableInfo.Column("title", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("artist", new TableInfo.Column("artist", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("album", new TableInfo.Column("album", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("duration_ms", new TableInfo.Column("duration_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("codec", new TableInfo.Column("codec", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("sample_rate_hz", new TableInfo.Column("sample_rate_hz", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("bit_depth", new TableInfo.Column("bit_depth", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("bitrate_kbps", new TableInfo.Column("bitrate_kbps", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("is_lossless", new TableInfo.Column("is_lossless", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("stream_or_uri", new TableInfo.Column("stream_or_uri", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("artwork_uri", new TableInfo.Column("artwork_uri", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("bpm_tenths", new TableInfo.Column("bpm_tenths", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("is_available", new TableInfo.Column("is_available", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTracks.put("updated_at_ms", new TableInfo.Column("updated_at_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysTracks = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesTracks = new HashSet<TableInfo.Index>(3);
        _indicesTracks.add(new TableInfo.Index("index_tracks_source_type_external_id", true, Arrays.asList("source_type", "external_id"), Arrays.asList("ASC", "ASC")));
        _indicesTracks.add(new TableInfo.Index("index_tracks_title_artist", false, Arrays.asList("title", "artist"), Arrays.asList("ASC", "ASC")));
        _indicesTracks.add(new TableInfo.Index("index_tracks_is_lossless", false, Arrays.asList("is_lossless"), Arrays.asList("ASC")));
        final TableInfo _infoTracks = new TableInfo("tracks", _columnsTracks, _foreignKeysTracks, _indicesTracks);
        final TableInfo _existingTracks = TableInfo.read(db, "tracks");
        if (!_infoTracks.equals(_existingTracks)) {
          return new RoomOpenHelper.ValidationResult(false, "tracks(com.loomplay.app.data.db.TrackEntity).\n"
                  + " Expected:\n" + _infoTracks + "\n"
                  + " Found:\n" + _existingTracks);
        }
        final HashMap<String, TableInfo.Column> _columnsLyricDocuments = new HashMap<String, TableInfo.Column>(6);
        _columnsLyricDocuments.put("track_id", new TableInfo.Column("track_id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsLyricDocuments.put("sync_tier", new TableInfo.Column("sync_tier", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsLyricDocuments.put("raw_lrc_content", new TableInfo.Column("raw_lrc_content", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsLyricDocuments.put("source_origin", new TableInfo.Column("source_origin", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsLyricDocuments.put("sync_offset_ms", new TableInfo.Column("sync_offset_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsLyricDocuments.put("fetched_at_ms", new TableInfo.Column("fetched_at_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysLyricDocuments = new HashSet<TableInfo.ForeignKey>(1);
        _foreignKeysLyricDocuments.add(new TableInfo.ForeignKey("tracks", "CASCADE", "NO ACTION", Arrays.asList("track_id"), Arrays.asList("id")));
        final HashSet<TableInfo.Index> _indicesLyricDocuments = new HashSet<TableInfo.Index>(0);
        final TableInfo _infoLyricDocuments = new TableInfo("lyric_documents", _columnsLyricDocuments, _foreignKeysLyricDocuments, _indicesLyricDocuments);
        final TableInfo _existingLyricDocuments = TableInfo.read(db, "lyric_documents");
        if (!_infoLyricDocuments.equals(_existingLyricDocuments)) {
          return new RoomOpenHelper.ValidationResult(false, "lyric_documents(com.loomplay.app.data.db.LyricDocumentEntity).\n"
                  + " Expected:\n" + _infoLyricDocuments + "\n"
                  + " Found:\n" + _existingLyricDocuments);
        }
        final HashMap<String, TableInfo.Column> _columnsPlaylists = new HashMap<String, TableInfo.Column>(7);
        _columnsPlaylists.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaylists.put("name", new TableInfo.Column("name", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaylists.put("description", new TableInfo.Column("description", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaylists.put("automix_enabled", new TableInfo.Column("automix_enabled", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaylists.put("blend_duration_sec", new TableInfo.Column("blend_duration_sec", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaylists.put("created_at_ms", new TableInfo.Column("created_at_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaylists.put("updated_at_ms", new TableInfo.Column("updated_at_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysPlaylists = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesPlaylists = new HashSet<TableInfo.Index>(1);
        _indicesPlaylists.add(new TableInfo.Index("index_playlists_updated_at_ms", false, Arrays.asList("updated_at_ms"), Arrays.asList("ASC")));
        final TableInfo _infoPlaylists = new TableInfo("playlists", _columnsPlaylists, _foreignKeysPlaylists, _indicesPlaylists);
        final TableInfo _existingPlaylists = TableInfo.read(db, "playlists");
        if (!_infoPlaylists.equals(_existingPlaylists)) {
          return new RoomOpenHelper.ValidationResult(false, "playlists(com.loomplay.app.data.db.PlaylistEntity).\n"
                  + " Expected:\n" + _infoPlaylists + "\n"
                  + " Found:\n" + _existingPlaylists);
        }
        final HashMap<String, TableInfo.Column> _columnsPlaylistTracks = new HashMap<String, TableInfo.Column>(5);
        _columnsPlaylistTracks.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaylistTracks.put("playlist_id", new TableInfo.Column("playlist_id", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaylistTracks.put("track_id", new TableInfo.Column("track_id", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaylistTracks.put("sort_order", new TableInfo.Column("sort_order", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaylistTracks.put("added_at_ms", new TableInfo.Column("added_at_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysPlaylistTracks = new HashSet<TableInfo.ForeignKey>(2);
        _foreignKeysPlaylistTracks.add(new TableInfo.ForeignKey("playlists", "CASCADE", "NO ACTION", Arrays.asList("playlist_id"), Arrays.asList("id")));
        _foreignKeysPlaylistTracks.add(new TableInfo.ForeignKey("tracks", "RESTRICT", "NO ACTION", Arrays.asList("track_id"), Arrays.asList("id")));
        final HashSet<TableInfo.Index> _indicesPlaylistTracks = new HashSet<TableInfo.Index>(3);
        _indicesPlaylistTracks.add(new TableInfo.Index("index_playlist_tracks_playlist_id_sort_order", true, Arrays.asList("playlist_id", "sort_order"), Arrays.asList("ASC", "ASC")));
        _indicesPlaylistTracks.add(new TableInfo.Index("index_playlist_tracks_playlist_id", false, Arrays.asList("playlist_id"), Arrays.asList("ASC")));
        _indicesPlaylistTracks.add(new TableInfo.Index("index_playlist_tracks_track_id", false, Arrays.asList("track_id"), Arrays.asList("ASC")));
        final TableInfo _infoPlaylistTracks = new TableInfo("playlist_tracks", _columnsPlaylistTracks, _foreignKeysPlaylistTracks, _indicesPlaylistTracks);
        final TableInfo _existingPlaylistTracks = TableInfo.read(db, "playlist_tracks");
        if (!_infoPlaylistTracks.equals(_existingPlaylistTracks)) {
          return new RoomOpenHelper.ValidationResult(false, "playlist_tracks(com.loomplay.app.data.db.PlaylistTrackEntity).\n"
                  + " Expected:\n" + _infoPlaylistTracks + "\n"
                  + " Found:\n" + _existingPlaylistTracks);
        }
        final HashMap<String, TableInfo.Column> _columnsMixProjects = new HashMap<String, TableInfo.Column>(15);
        _columnsMixProjects.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("title", new TableInfo.Column("title", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("deck_a_track_id", new TableInfo.Column("deck_a_track_id", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("deck_b_track_id", new TableInfo.Column("deck_b_track_id", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("deck_a_cue_out_ms", new TableInfo.Column("deck_a_cue_out_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("deck_b_cue_in_ms", new TableInfo.Column("deck_b_cue_in_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("blend_duration_ms", new TableInfo.Column("blend_duration_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("crossfade_curve", new TableInfo.Column("crossfade_curve", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("bpm_sync_enabled", new TableInfo.Column("bpm_sync_enabled", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("deck_a_trim_tenths_db", new TableInfo.Column("deck_a_trim_tenths_db", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("deck_b_trim_tenths_db", new TableInfo.Column("deck_b_trim_tenths_db", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("automation_events_json", new TableInfo.Column("automation_events_json", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("status", new TableInfo.Column("status", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("exported_track_id", new TableInfo.Column("exported_track_id", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMixProjects.put("updated_at_ms", new TableInfo.Column("updated_at_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysMixProjects = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesMixProjects = new HashSet<TableInfo.Index>(1);
        _indicesMixProjects.add(new TableInfo.Index("index_mix_projects_updated_at_ms_status", false, Arrays.asList("updated_at_ms", "status"), Arrays.asList("ASC", "ASC")));
        final TableInfo _infoMixProjects = new TableInfo("mix_projects", _columnsMixProjects, _foreignKeysMixProjects, _indicesMixProjects);
        final TableInfo _existingMixProjects = TableInfo.read(db, "mix_projects");
        if (!_infoMixProjects.equals(_existingMixProjects)) {
          return new RoomOpenHelper.ValidationResult(false, "mix_projects(com.loomplay.app.data.db.MixProjectEntity).\n"
                  + " Expected:\n" + _infoMixProjects + "\n"
                  + " Found:\n" + _existingMixProjects);
        }
        final HashMap<String, TableInfo.Column> _columnsPlaybackHistory = new HashMap<String, TableInfo.Column>(5);
        _columnsPlaybackHistory.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaybackHistory.put("track_id", new TableInfo.Column("track_id", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaybackHistory.put("played_at_ms", new TableInfo.Column("played_at_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaybackHistory.put("listen_duration_ms", new TableInfo.Column("listen_duration_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPlaybackHistory.put("completed_flag", new TableInfo.Column("completed_flag", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysPlaybackHistory = new HashSet<TableInfo.ForeignKey>(1);
        _foreignKeysPlaybackHistory.add(new TableInfo.ForeignKey("tracks", "CASCADE", "NO ACTION", Arrays.asList("track_id"), Arrays.asList("id")));
        final HashSet<TableInfo.Index> _indicesPlaybackHistory = new HashSet<TableInfo.Index>(1);
        _indicesPlaybackHistory.add(new TableInfo.Index("index_playback_history_track_id_played_at_ms", false, Arrays.asList("track_id", "played_at_ms"), Arrays.asList("ASC", "ASC")));
        final TableInfo _infoPlaybackHistory = new TableInfo("playback_history", _columnsPlaybackHistory, _foreignKeysPlaybackHistory, _indicesPlaybackHistory);
        final TableInfo _existingPlaybackHistory = TableInfo.read(db, "playback_history");
        if (!_infoPlaybackHistory.equals(_existingPlaybackHistory)) {
          return new RoomOpenHelper.ValidationResult(false, "playback_history(com.loomplay.app.data.db.PlaybackHistoryEntity).\n"
                  + " Expected:\n" + _infoPlaybackHistory + "\n"
                  + " Found:\n" + _existingPlaybackHistory);
        }
        final HashMap<String, TableInfo.Column> _columnsOfflineAssets = new HashMap<String, TableInfo.Column>(7);
        _columnsOfflineAssets.put("track_id", new TableInfo.Column("track_id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsOfflineAssets.put("local_cache_path", new TableInfo.Column("local_cache_path", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsOfflineAssets.put("file_size_bytes", new TableInfo.Column("file_size_bytes", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsOfflineAssets.put("sha256_or_probe_ok", new TableInfo.Column("sha256_or_probe_ok", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsOfflineAssets.put("is_pinned", new TableInfo.Column("is_pinned", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsOfflineAssets.put("status", new TableInfo.Column("status", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsOfflineAssets.put("last_accessed_ms", new TableInfo.Column("last_accessed_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysOfflineAssets = new HashSet<TableInfo.ForeignKey>(1);
        _foreignKeysOfflineAssets.add(new TableInfo.ForeignKey("tracks", "CASCADE", "NO ACTION", Arrays.asList("track_id"), Arrays.asList("id")));
        final HashSet<TableInfo.Index> _indicesOfflineAssets = new HashSet<TableInfo.Index>(1);
        _indicesOfflineAssets.add(new TableInfo.Index("index_offline_assets_is_pinned_last_accessed_ms", false, Arrays.asList("is_pinned", "last_accessed_ms"), Arrays.asList("ASC", "ASC")));
        final TableInfo _infoOfflineAssets = new TableInfo("offline_assets", _columnsOfflineAssets, _foreignKeysOfflineAssets, _indicesOfflineAssets);
        final TableInfo _existingOfflineAssets = TableInfo.read(db, "offline_assets");
        if (!_infoOfflineAssets.equals(_existingOfflineAssets)) {
          return new RoomOpenHelper.ValidationResult(false, "offline_assets(com.loomplay.app.data.db.OfflineAssetEntity).\n"
                  + " Expected:\n" + _infoOfflineAssets + "\n"
                  + " Found:\n" + _existingOfflineAssets);
        }
        return new RoomOpenHelper.ValidationResult(true, null);
      }
    }, "6bcf3702adc3db8b29d019a190b93540", "cdb1ef892bf46f902118384bde05bacd");
    final SupportSQLiteOpenHelper.Configuration _sqliteConfig = SupportSQLiteOpenHelper.Configuration.builder(config.context).name(config.name).callback(_openCallback).build();
    final SupportSQLiteOpenHelper _helper = config.sqliteOpenHelperFactory.create(_sqliteConfig);
    return _helper;
  }

  @Override
  @NonNull
  protected InvalidationTracker createInvalidationTracker() {
    final HashMap<String, String> _shadowTablesMap = new HashMap<String, String>(0);
    final HashMap<String, Set<String>> _viewTables = new HashMap<String, Set<String>>(0);
    return new InvalidationTracker(this, _shadowTablesMap, _viewTables, "tracks","lyric_documents","playlists","playlist_tracks","mix_projects","playback_history","offline_assets");
  }

  @Override
  public void clearAllTables() {
    super.assertNotMainThread();
    final SupportSQLiteDatabase _db = super.getOpenHelper().getWritableDatabase();
    final boolean _supportsDeferForeignKeys = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP;
    try {
      if (!_supportsDeferForeignKeys) {
        _db.execSQL("PRAGMA foreign_keys = FALSE");
      }
      super.beginTransaction();
      if (_supportsDeferForeignKeys) {
        _db.execSQL("PRAGMA defer_foreign_keys = TRUE");
      }
      _db.execSQL("DELETE FROM `tracks`");
      _db.execSQL("DELETE FROM `lyric_documents`");
      _db.execSQL("DELETE FROM `playlists`");
      _db.execSQL("DELETE FROM `playlist_tracks`");
      _db.execSQL("DELETE FROM `mix_projects`");
      _db.execSQL("DELETE FROM `playback_history`");
      _db.execSQL("DELETE FROM `offline_assets`");
      super.setTransactionSuccessful();
    } finally {
      super.endTransaction();
      if (!_supportsDeferForeignKeys) {
        _db.execSQL("PRAGMA foreign_keys = TRUE");
      }
      _db.query("PRAGMA wal_checkpoint(FULL)").close();
      if (!_db.inTransaction()) {
        _db.execSQL("VACUUM");
      }
    }
  }

  @Override
  @NonNull
  protected Map<Class<?>, List<Class<?>>> getRequiredTypeConverters() {
    final HashMap<Class<?>, List<Class<?>>> _typeConvertersMap = new HashMap<Class<?>, List<Class<?>>>();
    _typeConvertersMap.put(LoomPlayDao.class, LoomPlayDao_Impl.getRequiredConverters());
    return _typeConvertersMap;
  }

  @Override
  @NonNull
  public Set<Class<? extends AutoMigrationSpec>> getRequiredAutoMigrationSpecs() {
    final HashSet<Class<? extends AutoMigrationSpec>> _autoMigrationSpecsSet = new HashSet<Class<? extends AutoMigrationSpec>>();
    return _autoMigrationSpecsSet;
  }

  @Override
  @NonNull
  public List<Migration> getAutoMigrations(
      @NonNull final Map<Class<? extends AutoMigrationSpec>, AutoMigrationSpec> autoMigrationSpecs) {
    final List<Migration> _autoMigrations = new ArrayList<Migration>();
    return _autoMigrations;
  }

  @Override
  public LoomPlayDao dao() {
    if (_loomPlayDao != null) {
      return _loomPlayDao;
    } else {
      synchronized(this) {
        if(_loomPlayDao == null) {
          _loomPlayDao = new LoomPlayDao_Impl(this);
        }
        return _loomPlayDao;
      }
    }
  }
}
