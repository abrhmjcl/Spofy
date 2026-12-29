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
import com.spofy.app.audio.dsp.FixedSampleRateAudioProcessor
import com.spofy.app.audio.dsp.MixBridgeAudioProcessor
import com.spofy.app.audio.dsp.MixBridgeCoordinator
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
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

enum class MediaNavCommand { NEXT, PREVIOUS }

class SpofyContainer(context: Context) {
    private val appContext = context.applicationContext
    @Volatile var canSkipNext: Boolean = false
    @Volatile var canSkipPrevious: Boolean = false
    @Volatile var isPlaylistMixBridging: Boolean = false
    @Volatile var onBridgePauseRequested: (() -> Unit)? = null
    @Volatile var onQueueNavAvailabilityChanged: (() -> Unit)? = null
    val mediaNavCommands = MutableSharedFlow<MediaNavCommand>(
        replay = 0,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private val safeDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            if (hostname.isBlank()) {
                throw UnknownHostException("Empty hostname")
            }
            val addresses = InetAddress.getAllByName(hostname).toList()
            if (addresses.isEmpty()) {
                throw UnknownHostException("No addresses resolved for $hostname")
            }
            if (addresses.any { SecurityGuard.isPrivateOrReservedAddress(it) }) {
                throw UnknownHostException("Blocked private or reserved address for $hostname")
            }
            return addresses
        }
    }

    private val safeRedirectInterceptor = Interceptor { chain ->
        var request = chain.request()
        val initialUrl = request.url.toString()
        if (!SecurityGuard.isSafeRemoteHttpsUrl(initialUrl, resolveDns = false)) {
            throw IOException("Blocked untrusted request target")
        }
        val visitedUrls = HashSet<String>()
        visitedUrls.add(request.url.newBuilder().fragment(null).build().toString())
        var response = chain.proceed(request)
        var hops = 0
        while (response.isRedirect) {
            val location = response.header("Location") ?: break
            if (hops >= MAX_REDIRECT_HOPS) {
                response.close()
                throw IOException("Too many redirects")
            }
            val resolved = request.url.resolve(location)
                ?: run {
                    response.close()
                    throw IOException("Invalid redirect target")
                }
            val resolvedStr = resolved.toString()
            if (!SecurityGuard.isSafeRemoteHttpsUrl(resolvedStr, resolveDns = false)) {
                response.close()
                throw IOException("Blocked untrusted redirect target")
            }
            val normalizedKey = resolved.newBuilder().fragment(null).build().toString()
            if (!visitedUrls.add(normalizedKey)) {
                response.close()
                throw IOException("Redirect loop detected")
            }
            val sameOrigin = request.url.scheme.equals(resolved.scheme, ignoreCase = true) &&
                request.url.host.equals(resolved.host, ignoreCase = true) &&
                request.url.port == resolved.port
            val crossOriginBodyRedirect = !sameOrigin &&
                (response.code == 307 || response.code == 308) &&
                request.body != null
            val method = when {
                crossOriginBodyRedirect -> "GET"
                response.code == 303 -> "GET"
                response.code == 301 || response.code == 302 -> if (request.method == "HEAD") "HEAD" else "GET"
                else -> request.method
            }
            val body = if (method == request.method && sameOrigin) request.body else null
            val nextReqBuilder = request.newBuilder()
                .url(resolved)
                .method(method, body)
            if (!sameOrigin) {
                nextReqBuilder.removeHeader("Authorization")
                nextReqBuilder.removeHeader("Cookie")
                nextReqBuilder.removeHeader("Proxy-Authorization")
            }
            if (body == null && request.body != null) {
                nextReqBuilder.removeHeader("Content-Type")
                nextReqBuilder.removeHeader("Content-Length")
                nextReqBuilder.removeHeader("Content-Encoding")
            }
            response.close()
            request = nextReqBuilder.build()
            response = chain.proceed(request)
            hops++
        }
        response
    }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .dns(safeDns)
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(safeRedirectInterceptor)
            .build()
    }

    // Dedicated OkHttp pool for Coil artwork capped so image bursts never starve audio/UI decoding
    val imageOkHttpClient: OkHttpClient by lazy {
        val imageDispatcher = Dispatcher().apply {
            maxRequests = 24
            maxRequestsPerHost = 8
        }
        okHttpClient.newBuilder()
            .dispatcher(imageDispatcher)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val database: SpofyDatabase = Room.databaseBuilder(
        appContext,
        SpofyDatabase::class.java,
        "spofy.db"
    )
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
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
    val mixBridgeProcessor = MixBridgeAudioProcessor()
    val mixBridgeCoordinator = MixBridgeCoordinator(mixBridgeProcessor)
    val outputResampler = FixedSampleRateAudioProcessor(FixedSampleRateAudioProcessor.DEFAULT_TARGET_SAMPLE_RATE_HZ)
    val audioProcessor = SpofyAudioProcessor()
    val routeMonitor = AudioDeviceRouteMonitor(appContext)
    private val studioEngineDelegate = lazy {
        DualDeckStudioEngine(
            appContext,
            dao,
            okHttpClient,
            ytMusicClient
        )
    }
    val studioEngine: DualDeckStudioEngine
        get() = studioEngineDelegate.value
    val isStudioEngineInitialized: Boolean
        get() = studioEngineDelegate.isInitialized()

    companion object {
        private const val MAX_REDIRECT_HOPS = 5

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

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE playlist_transitions ADD COLUMN custom_volume_midpoint REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE playlist_transitions ADD COLUMN custom_volume_floor_b REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE playlist_transitions ADD COLUMN custom_eq_swap_pos REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE playlist_transitions ADD COLUMN custom_filter_intensity REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE playlist_transitions ADD COLUMN custom_effect_mix REAL NOT NULL DEFAULT 0.65")
                db.execSQL(
                    """
                    DELETE FROM playlist_tracks
                    WHERE EXISTS (
                        SELECT 1 FROM playlist_tracks AS keeper
                        WHERE keeper.playlist_id = playlist_tracks.playlist_id
                          AND keeper.track_id = playlist_tracks.track_id
                          AND (
                              keeper.sort_order < playlist_tracks.sort_order
                              OR (keeper.sort_order = playlist_tracks.sort_order AND keeper.added_at_ms < playlist_tracks.added_at_ms)
                              OR (keeper.sort_order = playlist_tracks.sort_order AND keeper.added_at_ms = playlist_tracks.added_at_ms AND keeper.rowid < playlist_tracks.rowid)
                          )
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    DELETE FROM playlist_transitions
                    WHERE NOT EXISTS (
                        SELECT 1 FROM playlist_tracks pt
                        WHERE pt.playlist_id = playlist_transitions.playlist_id
                          AND pt.track_id = playlist_transitions.from_track_id
                    ) OR NOT EXISTS (
                        SELECT 1 FROM playlist_tracks pt
                        WHERE pt.playlist_id = playlist_transitions.playlist_id
                          AND pt.track_id = playlist_transitions.to_track_id
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_playlist_tracks_playlist_id_track_id " +
                        "ON playlist_tracks (playlist_id, track_id)"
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
        .allowRgb565(true)
        .crossfade(false)
        .respectCacheHeaders(false)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.20)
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
