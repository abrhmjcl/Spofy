package com.loomplay.app.data.db;

import android.database.Cursor;
import android.os.CancellationSignal;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.CoroutinesRoom;
import androidx.room.EntityInsertionAdapter;
import androidx.room.RoomDatabase;
import androidx.room.RoomDatabaseKt;
import androidx.room.RoomSQLiteQuery;
import androidx.room.SharedSQLiteStatement;
import androidx.room.util.CursorUtil;
import androidx.room.util.DBUtil;
import androidx.sqlite.db.SupportSQLiteStatement;
import java.lang.Class;
import java.lang.Exception;
import java.lang.IllegalArgumentException;
import java.lang.Integer;
import java.lang.Long;
import java.lang.Object;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import javax.annotation.processing.Generated;
import kotlin.Unit;
import kotlin.coroutines.Continuation;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class LoomPlayDao_Impl implements LoomPlayDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<TrackEntity> __insertionAdapterOfTrackEntity;

  private final EntityInsertionAdapter<PlaybackHistoryEntity> __insertionAdapterOfPlaybackHistoryEntity;

  private final EntityInsertionAdapter<PlaylistEntity> __insertionAdapterOfPlaylistEntity;

  private final EntityInsertionAdapter<LyricDocumentEntity> __insertionAdapterOfLyricDocumentEntity;

  private final EntityInsertionAdapter<OfflineAssetEntity> __insertionAdapterOfOfflineAssetEntity;

  private final EntityInsertionAdapter<MixProjectEntity> __insertionAdapterOfMixProjectEntity;

  private final SharedSQLiteStatement __preparedStmtOfDeletePlaylist;

  private final SharedSQLiteStatement __preparedStmtOfUpdatePlaylistSortOrder;

  private final SharedSQLiteStatement __preparedStmtOfDeleteOfflineAsset;

  public LoomPlayDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfTrackEntity = new EntityInsertionAdapter<TrackEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `tracks` (`id`,`source_type`,`external_id`,`title`,`artist`,`album`,`duration_ms`,`codec`,`sample_rate_hz`,`bit_depth`,`bitrate_kbps`,`is_lossless`,`stream_or_uri`,`artwork_uri`,`bpm_tenths`,`is_available`,`updated_at_ms`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final TrackEntity entity) {
        statement.bindString(1, entity.getId());
        statement.bindString(2, __SourceType_enumToString(entity.getSourceType()));
        statement.bindString(3, entity.getExternalId());
        statement.bindString(4, entity.getTitle());
        statement.bindString(5, entity.getArtist());
        statement.bindString(6, entity.getAlbum());
        statement.bindLong(7, entity.getDurationMs());
        statement.bindString(8, entity.getCodec());
        statement.bindLong(9, entity.getSampleRateHz());
        statement.bindLong(10, entity.getBitDepth());
        statement.bindLong(11, entity.getBitrateKbps());
        final int _tmp = entity.isLossless() ? 1 : 0;
        statement.bindLong(12, _tmp);
        statement.bindString(13, entity.getStreamOrUri());
        if (entity.getArtworkUri() == null) {
          statement.bindNull(14);
        } else {
          statement.bindString(14, entity.getArtworkUri());
        }
        if (entity.getBpmTenths() == null) {
          statement.bindNull(15);
        } else {
          statement.bindLong(15, entity.getBpmTenths());
        }
        final int _tmp_1 = entity.isAvailable() ? 1 : 0;
        statement.bindLong(16, _tmp_1);
        statement.bindLong(17, entity.getUpdatedAtMs());
      }
    };
    this.__insertionAdapterOfPlaybackHistoryEntity = new EntityInsertionAdapter<PlaybackHistoryEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `playback_history` (`id`,`track_id`,`played_at_ms`,`listen_duration_ms`,`completed_flag`) VALUES (?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final PlaybackHistoryEntity entity) {
        statement.bindString(1, entity.getId());
        statement.bindString(2, entity.getTrackId());
        statement.bindLong(3, entity.getPlayedAtMs());
        statement.bindLong(4, entity.getListenDurationMs());
        final int _tmp = entity.getCompletedFlag() ? 1 : 0;
        statement.bindLong(5, _tmp);
      }
    };
    this.__insertionAdapterOfPlaylistEntity = new EntityInsertionAdapter<PlaylistEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `playlists` (`id`,`name`,`description`,`automix_enabled`,`blend_duration_sec`,`created_at_ms`,`updated_at_ms`) VALUES (?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final PlaylistEntity entity) {
        statement.bindString(1, entity.getId());
        statement.bindString(2, entity.getName());
        statement.bindString(3, entity.getDescription());
        final int _tmp = entity.getAutomixEnabled() ? 1 : 0;
        statement.bindLong(4, _tmp);
        statement.bindLong(5, entity.getBlendDurationSec());
        statement.bindLong(6, entity.getCreatedAtMs());
        statement.bindLong(7, entity.getUpdatedAtMs());
      }
    };
    this.__insertionAdapterOfLyricDocumentEntity = new EntityInsertionAdapter<LyricDocumentEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `lyric_documents` (`track_id`,`sync_tier`,`raw_lrc_content`,`source_origin`,`sync_offset_ms`,`fetched_at_ms`) VALUES (?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final LyricDocumentEntity entity) {
        statement.bindString(1, entity.getTrackId());
        statement.bindString(2, __SyncTier_enumToString(entity.getSyncTier()));
        statement.bindString(3, entity.getRawLrcContent());
        statement.bindString(4, __LyricOrigin_enumToString(entity.getSourceOrigin()));
        statement.bindLong(5, entity.getSyncOffsetMs());
        statement.bindLong(6, entity.getFetchedAtMs());
      }
    };
    this.__insertionAdapterOfOfflineAssetEntity = new EntityInsertionAdapter<OfflineAssetEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `offline_assets` (`track_id`,`local_cache_path`,`file_size_bytes`,`sha256_or_probe_ok`,`is_pinned`,`status`,`last_accessed_ms`) VALUES (?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final OfflineAssetEntity entity) {
        statement.bindString(1, entity.getTrackId());
        statement.bindString(2, entity.getLocalCachePath());
        statement.bindLong(3, entity.getFileSizeBytes());
        final int _tmp = entity.getProbeOk() ? 1 : 0;
        statement.bindLong(4, _tmp);
        final int _tmp_1 = entity.isPinned() ? 1 : 0;
        statement.bindLong(5, _tmp_1);
        statement.bindString(6, __OfflineStatus_enumToString(entity.getStatus()));
        statement.bindLong(7, entity.getLastAccessedMs());
      }
    };
    this.__insertionAdapterOfMixProjectEntity = new EntityInsertionAdapter<MixProjectEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `mix_projects` (`id`,`title`,`deck_a_track_id`,`deck_b_track_id`,`deck_a_cue_out_ms`,`deck_b_cue_in_ms`,`blend_duration_ms`,`crossfade_curve`,`bpm_sync_enabled`,`deck_a_trim_tenths_db`,`deck_b_trim_tenths_db`,`automation_events_json`,`status`,`exported_track_id`,`updated_at_ms`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final MixProjectEntity entity) {
        statement.bindString(1, entity.getId());
        statement.bindString(2, entity.getTitle());
        statement.bindString(3, entity.getDeckATrackId());
        statement.bindString(4, entity.getDeckBTrackId());
        statement.bindLong(5, entity.getDeckACueOutMs());
        statement.bindLong(6, entity.getDeckBCueInMs());
        statement.bindLong(7, entity.getBlendDurationMs());
        statement.bindString(8, __CrossfadeCurve_enumToString(entity.getCrossfadeCurve()));
        final int _tmp = entity.getBpmSyncEnabled() ? 1 : 0;
        statement.bindLong(9, _tmp);
        statement.bindLong(10, entity.getDeckATrimTenthsDb());
        statement.bindLong(11, entity.getDeckBTrimTenthsDb());
        statement.bindString(12, entity.getAutomationEventsJson());
        statement.bindString(13, __MixJobStatus_enumToString(entity.getStatus()));
        if (entity.getExportedTrackId() == null) {
          statement.bindNull(14);
        } else {
          statement.bindString(14, entity.getExportedTrackId());
        }
        statement.bindLong(15, entity.getUpdatedAtMs());
      }
    };
    this.__preparedStmtOfDeletePlaylist = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM playlists WHERE id = ?";
        return _query;
      }
    };
    this.__preparedStmtOfUpdatePlaylistSortOrder = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "UPDATE playlist_tracks SET sort_order = ? WHERE id = ?";
        return _query;
      }
    };
    this.__preparedStmtOfDeleteOfflineAsset = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM offline_assets WHERE track_id = ?";
        return _query;
      }
    };
  }

  @Override
  public Object upsertTracks(final List<TrackEntity> tracks,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfTrackEntity.insert(tracks);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object insertHistory(final PlaybackHistoryEntity entry,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfPlaybackHistoryEntity.insert(entry);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object upsertPlaylist(final PlaylistEntity playlist,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfPlaylistEntity.insert(playlist);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object upsertLyric(final LyricDocumentEntity doc,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfLyricDocumentEntity.insert(doc);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object upsertOfflineAsset(final OfflineAssetEntity asset,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfOfflineAssetEntity.insert(asset);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object upsertMixProject(final MixProjectEntity project,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfMixProjectEntity.insert(project);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object reorderPlaylistAtomic(final List<String> orderedEntryIds,
      final Continuation<? super Unit> $completion) {
    return RoomDatabaseKt.withTransaction(__db, (__cont) -> LoomPlayDao.DefaultImpls.reorderPlaylistAtomic(LoomPlayDao_Impl.this, orderedEntryIds, __cont), $completion);
  }

  @Override
  public Object deletePlaylist(final String playlistId,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfDeletePlaylist.acquire();
        int _argIndex = 1;
        _stmt.bindString(_argIndex, playlistId);
        try {
          __db.beginTransaction();
          try {
            _stmt.executeUpdateDelete();
            __db.setTransactionSuccessful();
            return Unit.INSTANCE;
          } finally {
            __db.endTransaction();
          }
        } finally {
          __preparedStmtOfDeletePlaylist.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Object updatePlaylistSortOrder(final String entryId, final int newOrder,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfUpdatePlaylistSortOrder.acquire();
        int _argIndex = 1;
        _stmt.bindLong(_argIndex, newOrder);
        _argIndex = 2;
        _stmt.bindString(_argIndex, entryId);
        try {
          __db.beginTransaction();
          try {
            _stmt.executeUpdateDelete();
            __db.setTransactionSuccessful();
            return Unit.INSTANCE;
          } finally {
            __db.endTransaction();
          }
        } finally {
          __preparedStmtOfUpdatePlaylistSortOrder.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Object deleteOfflineAsset(final String trackId,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfDeleteOfflineAsset.acquire();
        int _argIndex = 1;
        _stmt.bindString(_argIndex, trackId);
        try {
          __db.beginTransaction();
          try {
            _stmt.executeUpdateDelete();
            __db.setTransactionSuccessful();
            return Unit.INSTANCE;
          } finally {
            __db.endTransaction();
          }
        } finally {
          __preparedStmtOfDeleteOfflineAsset.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Object getTrackById(final String id, final Continuation<? super TrackEntity> $completion) {
    final String _sql = "SELECT * FROM tracks WHERE id = ? LIMIT 1";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, id);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<TrackEntity>() {
      @Override
      @Nullable
      public TrackEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfSourceType = CursorUtil.getColumnIndexOrThrow(_cursor, "source_type");
          final int _cursorIndexOfExternalId = CursorUtil.getColumnIndexOrThrow(_cursor, "external_id");
          final int _cursorIndexOfTitle = CursorUtil.getColumnIndexOrThrow(_cursor, "title");
          final int _cursorIndexOfArtist = CursorUtil.getColumnIndexOrThrow(_cursor, "artist");
          final int _cursorIndexOfAlbum = CursorUtil.getColumnIndexOrThrow(_cursor, "album");
          final int _cursorIndexOfDurationMs = CursorUtil.getColumnIndexOrThrow(_cursor, "duration_ms");
          final int _cursorIndexOfCodec = CursorUtil.getColumnIndexOrThrow(_cursor, "codec");
          final int _cursorIndexOfSampleRateHz = CursorUtil.getColumnIndexOrThrow(_cursor, "sample_rate_hz");
          final int _cursorIndexOfBitDepth = CursorUtil.getColumnIndexOrThrow(_cursor, "bit_depth");
          final int _cursorIndexOfBitrateKbps = CursorUtil.getColumnIndexOrThrow(_cursor, "bitrate_kbps");
          final int _cursorIndexOfIsLossless = CursorUtil.getColumnIndexOrThrow(_cursor, "is_lossless");
          final int _cursorIndexOfStreamOrUri = CursorUtil.getColumnIndexOrThrow(_cursor, "stream_or_uri");
          final int _cursorIndexOfArtworkUri = CursorUtil.getColumnIndexOrThrow(_cursor, "artwork_uri");
          final int _cursorIndexOfBpmTenths = CursorUtil.getColumnIndexOrThrow(_cursor, "bpm_tenths");
          final int _cursorIndexOfIsAvailable = CursorUtil.getColumnIndexOrThrow(_cursor, "is_available");
          final int _cursorIndexOfUpdatedAtMs = CursorUtil.getColumnIndexOrThrow(_cursor, "updated_at_ms");
          final TrackEntity _result;
          if (_cursor.moveToFirst()) {
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final SourceType _tmpSourceType;
            _tmpSourceType = __SourceType_stringToEnum(_cursor.getString(_cursorIndexOfSourceType));
            final String _tmpExternalId;
            _tmpExternalId = _cursor.getString(_cursorIndexOfExternalId);
            final String _tmpTitle;
            _tmpTitle = _cursor.getString(_cursorIndexOfTitle);
            final String _tmpArtist;
            _tmpArtist = _cursor.getString(_cursorIndexOfArtist);
            final String _tmpAlbum;
            _tmpAlbum = _cursor.getString(_cursorIndexOfAlbum);
            final long _tmpDurationMs;
            _tmpDurationMs = _cursor.getLong(_cursorIndexOfDurationMs);
            final String _tmpCodec;
            _tmpCodec = _cursor.getString(_cursorIndexOfCodec);
            final int _tmpSampleRateHz;
            _tmpSampleRateHz = _cursor.getInt(_cursorIndexOfSampleRateHz);
            final int _tmpBitDepth;
            _tmpBitDepth = _cursor.getInt(_cursorIndexOfBitDepth);
            final int _tmpBitrateKbps;
            _tmpBitrateKbps = _cursor.getInt(_cursorIndexOfBitrateKbps);
            final boolean _tmpIsLossless;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsLossless);
            _tmpIsLossless = _tmp != 0;
            final String _tmpStreamOrUri;
            _tmpStreamOrUri = _cursor.getString(_cursorIndexOfStreamOrUri);
            final String _tmpArtworkUri;
            if (_cursor.isNull(_cursorIndexOfArtworkUri)) {
              _tmpArtworkUri = null;
            } else {
              _tmpArtworkUri = _cursor.getString(_cursorIndexOfArtworkUri);
            }
            final Integer _tmpBpmTenths;
            if (_cursor.isNull(_cursorIndexOfBpmTenths)) {
              _tmpBpmTenths = null;
            } else {
              _tmpBpmTenths = _cursor.getInt(_cursorIndexOfBpmTenths);
            }
            final boolean _tmpIsAvailable;
            final int _tmp_1;
            _tmp_1 = _cursor.getInt(_cursorIndexOfIsAvailable);
            _tmpIsAvailable = _tmp_1 != 0;
            final long _tmpUpdatedAtMs;
            _tmpUpdatedAtMs = _cursor.getLong(_cursorIndexOfUpdatedAtMs);
            _result = new TrackEntity(_tmpId,_tmpSourceType,_tmpExternalId,_tmpTitle,_tmpArtist,_tmpAlbum,_tmpDurationMs,_tmpCodec,_tmpSampleRateHz,_tmpBitDepth,_tmpBitrateKbps,_tmpIsLossless,_tmpStreamOrUri,_tmpArtworkUri,_tmpBpmTenths,_tmpIsAvailable,_tmpUpdatedAtMs);
          } else {
            _result = null;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object searchLocalTracksRaw(final String escapedQuery, final boolean losslessOnly,
      final Continuation<? super List<TrackEntity>> $completion) {
    final String _sql = "\n"
            + "        SELECT * FROM tracks\n"
            + "        WHERE is_available = 1\n"
            + "          AND (? = 0 OR is_lossless = 1)\n"
            + "          AND (title LIKE '%' || ? || '%' ESCAPE '\\'\n"
            + "               OR artist LIKE '%' || ? || '%' ESCAPE '\\')\n"
            + "        ORDER BY is_lossless DESC, title ASC\n"
            + "        LIMIT 50\n"
            + "        ";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 3);
    int _argIndex = 1;
    final int _tmp = losslessOnly ? 1 : 0;
    _statement.bindLong(_argIndex, _tmp);
    _argIndex = 2;
    _statement.bindString(_argIndex, escapedQuery);
    _argIndex = 3;
    _statement.bindString(_argIndex, escapedQuery);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<TrackEntity>>() {
      @Override
      @NonNull
      public List<TrackEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfSourceType = CursorUtil.getColumnIndexOrThrow(_cursor, "source_type");
          final int _cursorIndexOfExternalId = CursorUtil.getColumnIndexOrThrow(_cursor, "external_id");
          final int _cursorIndexOfTitle = CursorUtil.getColumnIndexOrThrow(_cursor, "title");
          final int _cursorIndexOfArtist = CursorUtil.getColumnIndexOrThrow(_cursor, "artist");
          final int _cursorIndexOfAlbum = CursorUtil.getColumnIndexOrThrow(_cursor, "album");
          final int _cursorIndexOfDurationMs = CursorUtil.getColumnIndexOrThrow(_cursor, "duration_ms");
          final int _cursorIndexOfCodec = CursorUtil.getColumnIndexOrThrow(_cursor, "codec");
          final int _cursorIndexOfSampleRateHz = CursorUtil.getColumnIndexOrThrow(_cursor, "sample_rate_hz");
          final int _cursorIndexOfBitDepth = CursorUtil.getColumnIndexOrThrow(_cursor, "bit_depth");
          final int _cursorIndexOfBitrateKbps = CursorUtil.getColumnIndexOrThrow(_cursor, "bitrate_kbps");
          final int _cursorIndexOfIsLossless = CursorUtil.getColumnIndexOrThrow(_cursor, "is_lossless");
          final int _cursorIndexOfStreamOrUri = CursorUtil.getColumnIndexOrThrow(_cursor, "stream_or_uri");
          final int _cursorIndexOfArtworkUri = CursorUtil.getColumnIndexOrThrow(_cursor, "artwork_uri");
          final int _cursorIndexOfBpmTenths = CursorUtil.getColumnIndexOrThrow(_cursor, "bpm_tenths");
          final int _cursorIndexOfIsAvailable = CursorUtil.getColumnIndexOrThrow(_cursor, "is_available");
          final int _cursorIndexOfUpdatedAtMs = CursorUtil.getColumnIndexOrThrow(_cursor, "updated_at_ms");
          final List<TrackEntity> _result = new ArrayList<TrackEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final TrackEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final SourceType _tmpSourceType;
            _tmpSourceType = __SourceType_stringToEnum(_cursor.getString(_cursorIndexOfSourceType));
            final String _tmpExternalId;
            _tmpExternalId = _cursor.getString(_cursorIndexOfExternalId);
            final String _tmpTitle;
            _tmpTitle = _cursor.getString(_cursorIndexOfTitle);
            final String _tmpArtist;
            _tmpArtist = _cursor.getString(_cursorIndexOfArtist);
            final String _tmpAlbum;
            _tmpAlbum = _cursor.getString(_cursorIndexOfAlbum);
            final long _tmpDurationMs;
            _tmpDurationMs = _cursor.getLong(_cursorIndexOfDurationMs);
            final String _tmpCodec;
            _tmpCodec = _cursor.getString(_cursorIndexOfCodec);
            final int _tmpSampleRateHz;
            _tmpSampleRateHz = _cursor.getInt(_cursorIndexOfSampleRateHz);
            final int _tmpBitDepth;
            _tmpBitDepth = _cursor.getInt(_cursorIndexOfBitDepth);
            final int _tmpBitrateKbps;
            _tmpBitrateKbps = _cursor.getInt(_cursorIndexOfBitrateKbps);
            final boolean _tmpIsLossless;
            final int _tmp_1;
            _tmp_1 = _cursor.getInt(_cursorIndexOfIsLossless);
            _tmpIsLossless = _tmp_1 != 0;
            final String _tmpStreamOrUri;
            _tmpStreamOrUri = _cursor.getString(_cursorIndexOfStreamOrUri);
            final String _tmpArtworkUri;
            if (_cursor.isNull(_cursorIndexOfArtworkUri)) {
              _tmpArtworkUri = null;
            } else {
              _tmpArtworkUri = _cursor.getString(_cursorIndexOfArtworkUri);
            }
            final Integer _tmpBpmTenths;
            if (_cursor.isNull(_cursorIndexOfBpmTenths)) {
              _tmpBpmTenths = null;
            } else {
              _tmpBpmTenths = _cursor.getInt(_cursorIndexOfBpmTenths);
            }
            final boolean _tmpIsAvailable;
            final int _tmp_2;
            _tmp_2 = _cursor.getInt(_cursorIndexOfIsAvailable);
            _tmpIsAvailable = _tmp_2 != 0;
            final long _tmpUpdatedAtMs;
            _tmpUpdatedAtMs = _cursor.getLong(_cursorIndexOfUpdatedAtMs);
            _item = new TrackEntity(_tmpId,_tmpSourceType,_tmpExternalId,_tmpTitle,_tmpArtist,_tmpAlbum,_tmpDurationMs,_tmpCodec,_tmpSampleRateHz,_tmpBitDepth,_tmpBitrateKbps,_tmpIsLossless,_tmpStreamOrUri,_tmpArtworkUri,_tmpBpmTenths,_tmpIsAvailable,_tmpUpdatedAtMs);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getPersonalTopSongs(final long sinceMs,
      final Continuation<? super List<PersonalTopRow>> $completion) {
    final String _sql = "\n"
            + "        SELECT t.id AS trackId, t.title AS title, t.artist AS artist,\n"
            + "               COUNT(h.id) AS playCount, SUM(h.listen_duration_ms) AS totalListenMs\n"
            + "        FROM playback_history h\n"
            + "        INNER JOIN tracks t ON t.id = h.track_id\n"
            + "        WHERE h.completed_flag = 1 AND h.played_at_ms >= ?\n"
            + "        GROUP BY t.id\n"
            + "        ORDER BY playCount DESC, totalListenMs DESC\n"
            + "        LIMIT 50\n"
            + "        ";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindLong(_argIndex, sinceMs);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<PersonalTopRow>>() {
      @Override
      @NonNull
      public List<PersonalTopRow> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfTrackId = 0;
          final int _cursorIndexOfTitle = 1;
          final int _cursorIndexOfArtist = 2;
          final int _cursorIndexOfPlayCount = 3;
          final int _cursorIndexOfTotalListenMs = 4;
          final List<PersonalTopRow> _result = new ArrayList<PersonalTopRow>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final PersonalTopRow _item;
            final String _tmpTrackId;
            _tmpTrackId = _cursor.getString(_cursorIndexOfTrackId);
            final String _tmpTitle;
            _tmpTitle = _cursor.getString(_cursorIndexOfTitle);
            final String _tmpArtist;
            _tmpArtist = _cursor.getString(_cursorIndexOfArtist);
            final int _tmpPlayCount;
            _tmpPlayCount = _cursor.getInt(_cursorIndexOfPlayCount);
            final long _tmpTotalListenMs;
            _tmpTotalListenMs = _cursor.getLong(_cursorIndexOfTotalListenMs);
            _item = new PersonalTopRow(_tmpTrackId,_tmpTitle,_tmpArtist,_tmpPlayCount,_tmpTotalListenMs);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getLyric(final String trackId,
      final Continuation<? super LyricDocumentEntity> $completion) {
    final String _sql = "SELECT * FROM lyric_documents WHERE track_id = ? LIMIT 1";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, trackId);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<LyricDocumentEntity>() {
      @Override
      @Nullable
      public LyricDocumentEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfTrackId = CursorUtil.getColumnIndexOrThrow(_cursor, "track_id");
          final int _cursorIndexOfSyncTier = CursorUtil.getColumnIndexOrThrow(_cursor, "sync_tier");
          final int _cursorIndexOfRawLrcContent = CursorUtil.getColumnIndexOrThrow(_cursor, "raw_lrc_content");
          final int _cursorIndexOfSourceOrigin = CursorUtil.getColumnIndexOrThrow(_cursor, "source_origin");
          final int _cursorIndexOfSyncOffsetMs = CursorUtil.getColumnIndexOrThrow(_cursor, "sync_offset_ms");
          final int _cursorIndexOfFetchedAtMs = CursorUtil.getColumnIndexOrThrow(_cursor, "fetched_at_ms");
          final LyricDocumentEntity _result;
          if (_cursor.moveToFirst()) {
            final String _tmpTrackId;
            _tmpTrackId = _cursor.getString(_cursorIndexOfTrackId);
            final SyncTier _tmpSyncTier;
            _tmpSyncTier = __SyncTier_stringToEnum(_cursor.getString(_cursorIndexOfSyncTier));
            final String _tmpRawLrcContent;
            _tmpRawLrcContent = _cursor.getString(_cursorIndexOfRawLrcContent);
            final LyricOrigin _tmpSourceOrigin;
            _tmpSourceOrigin = __LyricOrigin_stringToEnum(_cursor.getString(_cursorIndexOfSourceOrigin));
            final int _tmpSyncOffsetMs;
            _tmpSyncOffsetMs = _cursor.getInt(_cursorIndexOfSyncOffsetMs);
            final long _tmpFetchedAtMs;
            _tmpFetchedAtMs = _cursor.getLong(_cursorIndexOfFetchedAtMs);
            _result = new LyricDocumentEntity(_tmpTrackId,_tmpSyncTier,_tmpRawLrcContent,_tmpSourceOrigin,_tmpSyncOffsetMs,_tmpFetchedAtMs);
          } else {
            _result = null;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getEvictableLruAssets(
      final Continuation<? super List<OfflineAssetEntity>> $completion) {
    final String _sql = "SELECT * FROM offline_assets WHERE is_pinned = 0 AND status = 'CACHED_VERIFIED' ORDER BY last_accessed_ms ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<OfflineAssetEntity>>() {
      @Override
      @NonNull
      public List<OfflineAssetEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfTrackId = CursorUtil.getColumnIndexOrThrow(_cursor, "track_id");
          final int _cursorIndexOfLocalCachePath = CursorUtil.getColumnIndexOrThrow(_cursor, "local_cache_path");
          final int _cursorIndexOfFileSizeBytes = CursorUtil.getColumnIndexOrThrow(_cursor, "file_size_bytes");
          final int _cursorIndexOfProbeOk = CursorUtil.getColumnIndexOrThrow(_cursor, "sha256_or_probe_ok");
          final int _cursorIndexOfIsPinned = CursorUtil.getColumnIndexOrThrow(_cursor, "is_pinned");
          final int _cursorIndexOfStatus = CursorUtil.getColumnIndexOrThrow(_cursor, "status");
          final int _cursorIndexOfLastAccessedMs = CursorUtil.getColumnIndexOrThrow(_cursor, "last_accessed_ms");
          final List<OfflineAssetEntity> _result = new ArrayList<OfflineAssetEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final OfflineAssetEntity _item;
            final String _tmpTrackId;
            _tmpTrackId = _cursor.getString(_cursorIndexOfTrackId);
            final String _tmpLocalCachePath;
            _tmpLocalCachePath = _cursor.getString(_cursorIndexOfLocalCachePath);
            final long _tmpFileSizeBytes;
            _tmpFileSizeBytes = _cursor.getLong(_cursorIndexOfFileSizeBytes);
            final boolean _tmpProbeOk;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfProbeOk);
            _tmpProbeOk = _tmp != 0;
            final boolean _tmpIsPinned;
            final int _tmp_1;
            _tmp_1 = _cursor.getInt(_cursorIndexOfIsPinned);
            _tmpIsPinned = _tmp_1 != 0;
            final OfflineStatus _tmpStatus;
            _tmpStatus = __OfflineStatus_stringToEnum(_cursor.getString(_cursorIndexOfStatus));
            final long _tmpLastAccessedMs;
            _tmpLastAccessedMs = _cursor.getLong(_cursorIndexOfLastAccessedMs);
            _item = new OfflineAssetEntity(_tmpTrackId,_tmpLocalCachePath,_tmpFileSizeBytes,_tmpProbeOk,_tmpIsPinned,_tmpStatus,_tmpLastAccessedMs);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getTotalCacheBytes(final Continuation<? super Long> $completion) {
    final String _sql = "SELECT COALESCE(SUM(file_size_bytes), 0) FROM offline_assets WHERE status = 'CACHED_VERIFIED'";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<Long>() {
      @Override
      @NonNull
      public Long call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final Long _result;
          if (_cursor.moveToFirst()) {
            final long _tmp;
            _tmp = _cursor.getLong(0);
            _result = _tmp;
          } else {
            _result = 0L;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getMixProject(final String id,
      final Continuation<? super MixProjectEntity> $completion) {
    final String _sql = "SELECT * FROM mix_projects WHERE id = ? LIMIT 1";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, id);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<MixProjectEntity>() {
      @Override
      @Nullable
      public MixProjectEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfTitle = CursorUtil.getColumnIndexOrThrow(_cursor, "title");
          final int _cursorIndexOfDeckATrackId = CursorUtil.getColumnIndexOrThrow(_cursor, "deck_a_track_id");
          final int _cursorIndexOfDeckBTrackId = CursorUtil.getColumnIndexOrThrow(_cursor, "deck_b_track_id");
          final int _cursorIndexOfDeckACueOutMs = CursorUtil.getColumnIndexOrThrow(_cursor, "deck_a_cue_out_ms");
          final int _cursorIndexOfDeckBCueInMs = CursorUtil.getColumnIndexOrThrow(_cursor, "deck_b_cue_in_ms");
          final int _cursorIndexOfBlendDurationMs = CursorUtil.getColumnIndexOrThrow(_cursor, "blend_duration_ms");
          final int _cursorIndexOfCrossfadeCurve = CursorUtil.getColumnIndexOrThrow(_cursor, "crossfade_curve");
          final int _cursorIndexOfBpmSyncEnabled = CursorUtil.getColumnIndexOrThrow(_cursor, "bpm_sync_enabled");
          final int _cursorIndexOfDeckATrimTenthsDb = CursorUtil.getColumnIndexOrThrow(_cursor, "deck_a_trim_tenths_db");
          final int _cursorIndexOfDeckBTrimTenthsDb = CursorUtil.getColumnIndexOrThrow(_cursor, "deck_b_trim_tenths_db");
          final int _cursorIndexOfAutomationEventsJson = CursorUtil.getColumnIndexOrThrow(_cursor, "automation_events_json");
          final int _cursorIndexOfStatus = CursorUtil.getColumnIndexOrThrow(_cursor, "status");
          final int _cursorIndexOfExportedTrackId = CursorUtil.getColumnIndexOrThrow(_cursor, "exported_track_id");
          final int _cursorIndexOfUpdatedAtMs = CursorUtil.getColumnIndexOrThrow(_cursor, "updated_at_ms");
          final MixProjectEntity _result;
          if (_cursor.moveToFirst()) {
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpTitle;
            _tmpTitle = _cursor.getString(_cursorIndexOfTitle);
            final String _tmpDeckATrackId;
            _tmpDeckATrackId = _cursor.getString(_cursorIndexOfDeckATrackId);
            final String _tmpDeckBTrackId;
            _tmpDeckBTrackId = _cursor.getString(_cursorIndexOfDeckBTrackId);
            final long _tmpDeckACueOutMs;
            _tmpDeckACueOutMs = _cursor.getLong(_cursorIndexOfDeckACueOutMs);
            final long _tmpDeckBCueInMs;
            _tmpDeckBCueInMs = _cursor.getLong(_cursorIndexOfDeckBCueInMs);
            final long _tmpBlendDurationMs;
            _tmpBlendDurationMs = _cursor.getLong(_cursorIndexOfBlendDurationMs);
            final CrossfadeCurve _tmpCrossfadeCurve;
            _tmpCrossfadeCurve = __CrossfadeCurve_stringToEnum(_cursor.getString(_cursorIndexOfCrossfadeCurve));
            final boolean _tmpBpmSyncEnabled;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfBpmSyncEnabled);
            _tmpBpmSyncEnabled = _tmp != 0;
            final int _tmpDeckATrimTenthsDb;
            _tmpDeckATrimTenthsDb = _cursor.getInt(_cursorIndexOfDeckATrimTenthsDb);
            final int _tmpDeckBTrimTenthsDb;
            _tmpDeckBTrimTenthsDb = _cursor.getInt(_cursorIndexOfDeckBTrimTenthsDb);
            final String _tmpAutomationEventsJson;
            _tmpAutomationEventsJson = _cursor.getString(_cursorIndexOfAutomationEventsJson);
            final MixJobStatus _tmpStatus;
            _tmpStatus = __MixJobStatus_stringToEnum(_cursor.getString(_cursorIndexOfStatus));
            final String _tmpExportedTrackId;
            if (_cursor.isNull(_cursorIndexOfExportedTrackId)) {
              _tmpExportedTrackId = null;
            } else {
              _tmpExportedTrackId = _cursor.getString(_cursorIndexOfExportedTrackId);
            }
            final long _tmpUpdatedAtMs;
            _tmpUpdatedAtMs = _cursor.getLong(_cursorIndexOfUpdatedAtMs);
            _result = new MixProjectEntity(_tmpId,_tmpTitle,_tmpDeckATrackId,_tmpDeckBTrackId,_tmpDeckACueOutMs,_tmpDeckBCueInMs,_tmpBlendDurationMs,_tmpCrossfadeCurve,_tmpBpmSyncEnabled,_tmpDeckATrimTenthsDb,_tmpDeckBTrimTenthsDb,_tmpAutomationEventsJson,_tmpStatus,_tmpExportedTrackId,_tmpUpdatedAtMs);
          } else {
            _result = null;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @NonNull
  public static List<Class<?>> getRequiredConverters() {
    return Collections.emptyList();
  }

  private String __SourceType_enumToString(@NonNull final SourceType _value) {
    switch (_value) {
      case AUDIUS: return "AUDIUS";
      case JAMENDO: return "JAMENDO";
      case ARCHIVE: return "ARCHIVE";
      case LOCAL_SAF: return "LOCAL_SAF";
      case GOOGLE_DRIVE: return "GOOGLE_DRIVE";
      case MIX_EXPORT: return "MIX_EXPORT";
      default: throw new IllegalArgumentException("Can't convert enum to string, unknown enum value: " + _value);
    }
  }

  private String __SyncTier_enumToString(@NonNull final SyncTier _value) {
    switch (_value) {
      case WORD: return "WORD";
      case LINE: return "LINE";
      case PLAIN: return "PLAIN";
      case NONE: return "NONE";
      default: throw new IllegalArgumentException("Can't convert enum to string, unknown enum value: " + _value);
    }
  }

  private String __LyricOrigin_enumToString(@NonNull final LyricOrigin _value) {
    switch (_value) {
      case EMBEDDED: return "EMBEDDED";
      case SIDECAR: return "SIDECAR";
      case LRCLIB: return "LRCLIB";
      default: throw new IllegalArgumentException("Can't convert enum to string, unknown enum value: " + _value);
    }
  }

  private String __OfflineStatus_enumToString(@NonNull final OfflineStatus _value) {
    switch (_value) {
      case REMOTE_ONLY: return "REMOTE_ONLY";
      case QUEUED: return "QUEUED";
      case DOWNLOADING: return "DOWNLOADING";
      case CACHED_VERIFIED: return "CACHED_VERIFIED";
      case FAILED: return "FAILED";
      case EVICTED: return "EVICTED";
      default: throw new IllegalArgumentException("Can't convert enum to string, unknown enum value: " + _value);
    }
  }

  private String __CrossfadeCurve_enumToString(@NonNull final CrossfadeCurve _value) {
    switch (_value) {
      case EQUAL_POWER: return "EQUAL_POWER";
      case LINEAR: return "LINEAR";
      case EQ_BASS_SWAP: return "EQ_BASS_SWAP";
      case HARD_CUT: return "HARD_CUT";
      default: throw new IllegalArgumentException("Can't convert enum to string, unknown enum value: " + _value);
    }
  }

  private String __MixJobStatus_enumToString(@NonNull final MixJobStatus _value) {
    switch (_value) {
      case DRAFT: return "DRAFT";
      case ANALYZING: return "ANALYZING";
      case READY: return "READY";
      case RENDERING: return "RENDERING";
      case COMPLETED: return "COMPLETED";
      case CANCELLED: return "CANCELLED";
      case FAILED: return "FAILED";
      default: throw new IllegalArgumentException("Can't convert enum to string, unknown enum value: " + _value);
    }
  }

  private SourceType __SourceType_stringToEnum(@NonNull final String _value) {
    switch (_value) {
      case "AUDIUS": return SourceType.AUDIUS;
      case "JAMENDO": return SourceType.JAMENDO;
      case "ARCHIVE": return SourceType.ARCHIVE;
      case "LOCAL_SAF": return SourceType.LOCAL_SAF;
      case "GOOGLE_DRIVE": return SourceType.GOOGLE_DRIVE;
      case "MIX_EXPORT": return SourceType.MIX_EXPORT;
      default: throw new IllegalArgumentException("Can't convert value to enum, unknown value: " + _value);
    }
  }

  private SyncTier __SyncTier_stringToEnum(@NonNull final String _value) {
    switch (_value) {
      case "WORD": return SyncTier.WORD;
      case "LINE": return SyncTier.LINE;
      case "PLAIN": return SyncTier.PLAIN;
      case "NONE": return SyncTier.NONE;
      default: throw new IllegalArgumentException("Can't convert value to enum, unknown value: " + _value);
    }
  }

  private LyricOrigin __LyricOrigin_stringToEnum(@NonNull final String _value) {
    switch (_value) {
      case "EMBEDDED": return LyricOrigin.EMBEDDED;
      case "SIDECAR": return LyricOrigin.SIDECAR;
      case "LRCLIB": return LyricOrigin.LRCLIB;
      default: throw new IllegalArgumentException("Can't convert value to enum, unknown value: " + _value);
    }
  }

  private OfflineStatus __OfflineStatus_stringToEnum(@NonNull final String _value) {
    switch (_value) {
      case "REMOTE_ONLY": return OfflineStatus.REMOTE_ONLY;
      case "QUEUED": return OfflineStatus.QUEUED;
      case "DOWNLOADING": return OfflineStatus.DOWNLOADING;
      case "CACHED_VERIFIED": return OfflineStatus.CACHED_VERIFIED;
      case "FAILED": return OfflineStatus.FAILED;
      case "EVICTED": return OfflineStatus.EVICTED;
      default: throw new IllegalArgumentException("Can't convert value to enum, unknown value: " + _value);
    }
  }

  private CrossfadeCurve __CrossfadeCurve_stringToEnum(@NonNull final String _value) {
    switch (_value) {
      case "EQUAL_POWER": return CrossfadeCurve.EQUAL_POWER;
      case "LINEAR": return CrossfadeCurve.LINEAR;
      case "EQ_BASS_SWAP": return CrossfadeCurve.EQ_BASS_SWAP;
      case "HARD_CUT": return CrossfadeCurve.HARD_CUT;
      default: throw new IllegalArgumentException("Can't convert value to enum, unknown value: " + _value);
    }
  }

  private MixJobStatus __MixJobStatus_stringToEnum(@NonNull final String _value) {
    switch (_value) {
      case "DRAFT": return MixJobStatus.DRAFT;
      case "ANALYZING": return MixJobStatus.ANALYZING;
      case "READY": return MixJobStatus.READY;
      case "RENDERING": return MixJobStatus.RENDERING;
      case "COMPLETED": return MixJobStatus.COMPLETED;
      case "CANCELLED": return MixJobStatus.CANCELLED;
      case "FAILED": return MixJobStatus.FAILED;
      default: throw new IllegalArgumentException("Can't convert value to enum, unknown value: " + _value);
    }
  }
}
