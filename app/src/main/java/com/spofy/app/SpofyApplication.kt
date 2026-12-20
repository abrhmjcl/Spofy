package com.spofy.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.spofy.app.audio.dsp.SpofyAudioProcessor
import com.spofy.app.audio.service.AudioDeviceRouteMonitor
import com.spofy.app.audio.studio.DualDeckStudioEngine
import com.spofy.app.data.cache.OfflineDownloadManager
import com.spofy.app.data.db.SpofyDatabase
import com.spofy.app.data.local.LocalMediaScanner
import com.spofy.app.data.preferences.PreferencesRepository
import com.spofy.app.data.remote.LrclibClient
import com.spofy.app.data.remote.YouTubeMusicClient
import com.spofy.app.core.security.SecurityGuard
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

class SpofyContainer(context: Context) {
    private val appContext = context.applicationContext

    private val safeRedirectInterceptor = Interceptor { chain ->
        var request = chain.request()
        var response = chain.proceed(request)
        var hops = 0
        while (response.isRedirect && hops < 5) {
            val location = response.header("Location") ?: break
            val resolved = request.url.resolve(location)
                ?: run {
                    response.close()
                    throw IOException("Invalid redirect target")
                }
            val resolvedStr = resolved.toString()
            if (!SecurityGuard.isSafeRemoteHttpsUrl(resolvedStr, resolveDns = true)) {
                response.close()
                throw IOException("Blocked untrusted redirect target")
            }
            val method = when {
                response.code == 303 -> "GET"
                response.code == 301 || response.code == 302 -> if (request.method == "HEAD") "HEAD" else "GET"
                else -> request.method
            }
            val body = if (method == request.method) request.body else null
            val sameHost = request.url.host.equals(resolved.host, ignoreCase = true)
            val nextReqBuilder = request.newBuilder()
                .url(resolved)
                .method(method, body)
            if (!sameHost) {
                nextReqBuilder.removeHeader("Authorization")
                nextReqBuilder.removeHeader("Cookie")
            }
            response.close()
            request = nextReqBuilder.build()
            response = chain.proceed(request)
            hops++
        }
        response
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor(safeRedirectInterceptor)
        .build()

    // Dedicated OkHttp pool for Coil artwork so image bursts never starve audio/API calls
    val imageOkHttpClient: OkHttpClient by lazy {
        val imageDispatcher = Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 12
        }
        okHttpClient.newBuilder()
            .dispatcher(imageDispatcher)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val database: SpofyDatabase = Room.databaseBuilder(
        appContext,
        SpofyDatabase::class.java,
        "spofy.db"
    )
        .addMigrations(MIGRATION_1_2)
        .fallbackToDestructiveMigration()
        .build()

    val dao = database.dao()
    val preferences = PreferencesRepository(appContext)
    val ytMusicClient by lazy { YouTubeMusicClient(okHttpClient) }
    val lrclibClient by lazy { LrclibClient(okHttpClient) }
    val localScanner by lazy { LocalMediaScanner(appContext, dao) }
    val offlineDownloads by lazy {
        OfflineDownloadManager(
            appContext,
            okHttpClient,
            dao,
            ytMusicClient
        )
    }
    val audioProcessor = SpofyAudioProcessor()
    val routeMonitor = AudioDeviceRouteMonitor(appContext)
    val studioEngine by lazy {
        DualDeckStudioEngine(
            appContext,
            dao,
            okHttpClient,
            ytMusicClient
        )
    }

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN camelot_key TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_tracks_source_type_is_available_updated_at_ms " +
                        "ON tracks (source_type, is_available, updated_at_ms)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_tracks_is_available_updated_at_ms " +
                        "ON tracks (is_available, updated_at_ms)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_playback_history_completed_flag_played_at_ms_track_id " +
                        "ON playback_history (completed_flag, played_at_ms, track_id)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_playback_history_played_at_ms " +
                        "ON playback_history (played_at_ms)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlist_transitions (
                        id TEXT NOT NULL PRIMARY KEY,
                        playlist_id TEXT NOT NULL,
                        from_track_id TEXT NOT NULL,
                        to_track_id TEXT NOT NULL,
                        preset_name TEXT NOT NULL DEFAULT 'AUTO',
                        transition_bars INTEGER NOT NULL DEFAULT 4,
                        volume_style TEXT NOT NULL DEFAULT 'SMOOTH_CROSSFADE',
                        eq_style TEXT NOT NULL DEFAULT 'CENTRE_BASS_SWAP',
                        filter_style TEXT NOT NULL DEFAULT 'NONE',
                        effect_style TEXT NOT NULL DEFAULT 'NONE',
                        looping_style TEXT NOT NULL DEFAULT 'NONE',
                        beatmatching_enabled INTEGER NOT NULL DEFAULT 1,
                        deck_a_offset_ms INTEGER NOT NULL DEFAULT 0,
                        deck_b_offset_ms INTEGER NOT NULL DEFAULT 0,
                        is_custom INTEGER NOT NULL DEFAULT 0,
                        updated_at_ms INTEGER NOT NULL,
                        FOREIGN KEY(playlist_id) REFERENCES playlists(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_playlist_transitions_playlist_id_from_track_id_to_track_id " +
                        "ON playlist_transitions (playlist_id, from_track_id, to_track_id)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_playlist_transitions_playlist_id " +
                        "ON playlist_transitions (playlist_id)"
                )
            }
        }
    }
}

class SpofyApplication : Application(), ImageLoaderFactory {
    lateinit var container: SpofyContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = SpofyContainer(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(container.imageOkHttpClient)
        .allowHardware(true)
        .crossfade(false)
        .respectCacheHeaders(false)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.25)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("coil_img_cache"))
                .maxSizeBytes(80L * 1024L * 1024L)
                .build()
        }
        .build()
}
